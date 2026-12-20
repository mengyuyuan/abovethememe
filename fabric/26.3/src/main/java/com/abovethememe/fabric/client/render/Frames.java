package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** RenderPearl transfers shared by portals, the camera and the egg. No framebuffer ids, GL context
 * or screen capture APIs. Keep the HUD stream asynchronous and isolate nested offscreen passes. */
public final class Frames {
    private Frames() {}

    public static TextureTarget target(String label,int width,int height,boolean depth) {
        return new TextureTarget(label,width,height,GpuFormat.RGBA8_UNORM,depth ? GpuFormat.D32_FLOAT : null);
    }

    public static void linear(AbstractTexture tex,boolean repeat) {
        var cache=RenderSystem.getSamplerCache();
        tex.sampler=repeat?cache.getRepeat(FilterMode.LINEAR):cache.getClampToEdge(FilterMode.LINEAR);
    }

    /** The caller owns the underlying render target. */
    public static AbstractTexture texture(RenderTarget surface) {
        return new AbstractTexture() {
            {
                texture=surface.getColorTexture();
                textureView=surface.getColorTextureView();
                linear(this,false);
            }
            @Override public void close() { texture=null;textureView=null; }
        };
    }

    public static void clear(RenderTarget target,int argb) {
        var c=new Vector4f(((argb>>>16)&255)/255f,((argb>>>8)&255)/255f,(argb&255)/255f,(argb>>>24)/255f);
        var encoder=RenderSystem.getDevice().createCommandEncoder();
        if (target.hasDepth()) encoder.clearColorAndDepthTextures(target.getColorTexture(),c,target.getDepthTexture(),0);
        else encoder.clearColorTexture(target.getColorTexture(),c);
    }

    public static boolean zeroToOne() {return RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();}
    public static void project(RenderTarget dest, Matrix4f projection, Runnable body) {
        var old=RenderSystem.getProjectionMatrixBuffer();
        var kind=RenderSystem.getProjectionType();
        var model=RenderSystem.getModelViewStack();
        model.pushMatrix();
        try (var uniforms=new ProjectionMatrixBuffer("OOB capture")) {
            model.identity();
            var type=projection.m33()==0?ProjectionType.PERSPECTIVE:ProjectionType.ORTHOGRAPHIC;
            RenderSystem.setProjectionMatrix(uniforms.getBuffer(projection),type);
            Effects.isolate(dest,body);
        } finally {
            model.popMatrix();
            RenderSystem.setProjectionMatrix(old,kind);
        }
    }

    public static void copy(Object src, RenderTarget dest, float u0,float v0,float u1,float v1,float distance) {
        var fx=ShaderInstance.FILM;
        fx.safeGetUniform("Distance").set(distance);
        blit(src,dest,fx,u0,v0,u1,v1,distance<0?ShaderInstance.Blend.OPAQUE:ShaderInstance.Blend.ALPHA);
    }

    public static void blit(Object src,RenderTarget dest,ShaderInstance fx,
                            float u0,float v0,float u1,float v1,ShaderInstance.Blend blend) {
        project(dest,new Matrix4f(),()->{
            Effects.setShader(()->fx);
            Effects.setShaderTexture(0,TextureRefs.id(src));
            try (var storage=new ByteBufferBuilder(256)) {
                var b=new BufferBuilder(storage,PrimitiveTopology.QUADS,DefaultVertexFormat.POSITION_TEX);
                b.addVertex(-1,-1,.5f).setUv(u0,v0);
                b.addVertex( 1,-1,.5f).setUv(u1,v0);
                b.addVertex( 1, 1,.5f).setUv(u1,v1);
                b.addVertex(-1, 1,.5f).setUv(u0,v1);
                Effects.draw(b.buildOrThrow(),blend,false,false);
            }
        });
    }

    private static GpuBuffer staging(GpuTexture texture) {
        long bytes=(long)texture.getWidth(0)*texture.getHeight(0)*4;
        return RenderSystem.getDevice().createBuffer(()->"OOB film pixels",GpuBuffer.USAGE_MAP_READ|GpuBuffer.USAGE_COPY_DST,bytes);
    }

    /** The consumer must copy any bytes it wants to retain before returning. */
    public static void readLater(RenderTarget surface, Consumer<ByteBuffer> consumer) {
        var source=surface.getColorTexture();
        var buffer=staging(source);
        try {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(source,buffer,0,()->{
                try (buffer;var view=buffer.map(true,false)) { consumer.accept(view.data()); }
            },0);
        } catch (RuntimeException error) {
            buffer.close();
            throw error;
        }
    }

    /** Only the one-shot transparent hull bake and skins need the result in the same call. */
    public static NativeImage read(GpuTexture source,boolean flip) {
        var device=RenderSystem.getDevice();
        int w=source.getWidth(0),h=source.getHeight(0);
        try (var buffer=staging(source)) {
            var encoder=device.createCommandEncoder();
            encoder.copyTextureToBuffer(source,buffer,0,()->{},0);
            try(var fence=encoder.createFence()) {
                encoder.submit();
                if (!fence.awaitCompletion(-1L)) throw new IllegalStateException("Incomplete photo transfer");
            }
            try (var mapped=buffer.map(true,false)) {
                var raw=mapped.data();
                var result=new NativeImage(w,h,false);
                for (int y=0;y<h;y++) for (int x=0;x<w;x++)
                    result.setPixelABGR(x,flip?h-1-y:y,raw.getInt((y*w+x)*4));
                return result;
            }
        }
    }

    public static NativeImage pixels(AbstractTexture tex,int limit) {
        var gpu=tex.getTexture();
        int width=gpu.getWidth(0),height=gpu.getHeight(0);
        if (width<1||height<1||width>limit||height>limit) return null;
        if (tex instanceof DynamicTexture dynamic && dynamic.getPixels()!=null) {
            var result=new NativeImage(width,height,false);
            result.copyFrom(dynamic.getPixels());
            return result;
        }
        if ((gpu.usage()&GpuTexture.USAGE_COPY_SRC)!=0 && gpu.getFormat()==GpuFormat.RGBA8_UNORM)
            return read(gpu,false);
        var tmp=target("OOB material",width,height,false);
        try {
            copy(tex,tmp,0,0,1,1,-2);
            return read(tmp.getColorTexture(),false);
        } finally {
            tmp.destroyBuffers();
        }
    }

    /** Preserve every RGB value and saturate alpha before cutting the desktop window. */
    public static void sealAlpha() {
        project(Effects.target(),new Matrix4f(),()->{
            Effects.setShader(Effects::getPositionColorShader);
            try(var arena=new ByteBufferBuilder(128)) {
                var b=new BufferBuilder(arena,PrimitiveTopology.QUADS,DefaultVertexFormat.POSITION_COLOR);
                b.addVertex(-1,-1,.5f).setColor(-1);
                b.addVertex( 1,-1,.5f).setColor(-1);
                b.addVertex( 1, 1,.5f).setColor(-1);
                b.addVertex(-1, 1,.5f).setColor(-1);
                Effects.draw(b.buildOrThrow(),ShaderInstance.Blend.PORTAL,false,false);
            }
        });
    }

}

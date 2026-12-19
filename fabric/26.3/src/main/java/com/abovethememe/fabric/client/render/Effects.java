package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.abovethememe.fabric.client.render.ShaderInstance.Blend;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/** Mesh uploads occur outside a native render pass. Draw parameters and textures are captured
 * before another event can change them, including during nested entity and photo rendering. */
public final class Effects {
    private Effects() {}
    private static final ThreadLocal<State> LOCAL=ThreadLocal.withInitial(State::new);
    private static final class State {
        ShaderInstance shader;
        final int[] textures=new int[3];
        final Vector4f tint=new Vector4f(1);
        boolean blend,depth=true,write=true;
        Blend mode=Blend.ALPHA;
        List<Runnable> pending;
        RenderTarget target;
    }
    public static void setShader(Supplier<ShaderInstance> program) { LOCAL.get().shader=program.get(); }
    public static ShaderInstance getPositionTexShader() {return ShaderInstance.TEX;}
    public static ShaderInstance getPositionColorShader() {return ShaderInstance.COLOR;}
    public static ShaderInstance getPositionTexColorShader() {return ShaderInstance.INK;}
    public static void setShaderTexture(int slot,int id) { LOCAL.get().textures[slot]=id; }
    public static void setShaderTexture(int slot,Identifier id) { setShaderTexture(slot,TextureRefs.id(id)); }
    public static int getShaderTexture(int slot) { return LOCAL.get().textures[slot]; }
    public static void setShaderColor(float r,float g,float b,float a) { LOCAL.get().tint.set(r,g,b,a); }
    public static void enableBlend() { LOCAL.get().blend=true; }
    public static void disableBlend() { LOCAL.get().blend=false; }
    public static void defaultBlendFunc() { LOCAL.get().mode=Blend.ALPHA; }
    public static void blend(Blend mode) { LOCAL.get().mode=mode; }
    public static void depthMask(boolean write) { LOCAL.get().write=write; }
    public static void enableDepthTest() { LOCAL.get().depth=true; }
    public static void disableDepthTest() { LOCAL.get().depth=false; }
    public static void recordRenderCall(Runnable action) { Minecraft.getInstance().execute(action); }
    public static void defer(List<Runnable> calls) { LOCAL.get().pending=calls; }
    public static void flush(List<Runnable> calls) {
        if (LOCAL.get().pending==calls) LOCAL.get().pending=null;
        var run=new ArrayList<>(calls);
        calls.clear();
        for (var r:run) r.run();
    }
    public static RenderTarget target() {
        var t=LOCAL.get().target;
        return t==null ? Minecraft.getInstance().gameRenderer.mainRenderTarget() : t;
    }
    public static RenderTarget target(RenderTarget next) {
        var s=LOCAL.get();
        var old=s.target;
        s.target=next;
        return old;
    }
    static void isolate(RenderTarget target,Runnable task) {
        State previous=LOCAL.get();
        var state=new State();
        state.target=target;
        LOCAL.set(state);
        try { task.run(); } finally { LOCAL.set(previous); }
    }
    public static ShaderInstance getShader() { return LOCAL.get().shader; }
    public static void submit(Runnable action) {
        var pending=LOCAL.get().pending;
        if (pending==null) action.run(); else pending.add(action);
    }
    private static ShaderInstance defaultShader(VertexFormat fmt) {
        if (fmt==DefaultVertexFormat.POSITION_COLOR) return ShaderInstance.COLOR;
        if (fmt==DefaultVertexFormat.POSITION_TEX) return ShaderInstance.TEX;
        if (fmt==DefaultVertexFormat.POSITION_TEX_COLOR) return ShaderInstance.INK;
        throw new IllegalArgumentException("No pipeline for "+fmt);
    }
    public static void drawWithShader(MeshData mesh) {
        var s=LOCAL.get();
        draw(mesh,s.blend?s.mode:Blend.OPAQUE,s.depth,s.write);
    }
    public static void draw(MeshData mesh,Blend blend,boolean depth,boolean write) {
        if (mesh==null) return;
        var s=LOCAL.get();
        var format=mesh.drawState().format();
        var shader=s.shader!=null && s.shader.format.equals(format) ? s.shader : defaultShader(format);
        var pipeline=shader.pipeline(mesh.drawState().primitiveTopology(),blend,depth,write);
        if (pipeline==null) {
            mesh.close();
            throw new IllegalArgumentException("Unsupported primitive for "+format+" "+blend);
        }
        float[] parameters=shader.snapshot();
        var tint=new Vector4f(s.tint);
        var textures=new Object[3];
        for (int i=0;i<3;i++) if ((shader.samplers&(1<<i))!=0) textures[i]=TextureRefs.lookup(s.textures[i]);
        var dest=target();
        var view=RenderSystem.getModelViewMatrixCopy();
        submit(()->{
            try (mesh; var vertex=vertices(mesh)) {
                drawProgram(vertex,mesh.drawState(),view,pipeline,parameters,tint,shader.samplers,textures,dest);
            }
        });
    }

    private static RenderPass open(RenderTarget target) {
        return RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                ()->"Above the Meme",target.getColorTextureView(),Optional.empty(),target.hasDepth()?target.getDepthTextureView():null,OptionalDouble.empty());
    }
    private static GpuBuffer upload(float[] parameters,MemoryStack frame) {
        if (parameters.length==0) return null;
        var bytes=frame.malloc(parameters.length*4);
        bytes.asFloatBuffer().put(parameters);
        return RenderSystem.getDevice().createBuffer(()->"OOB effect parameters",GpuBuffer.USAGE_UNIFORM,bytes);
    }
    private static GpuBuffer vertices(MeshData mesh) {
        return RenderSystem.getDevice().createBuffer(()->"OOB vertices",GpuBuffer.USAGE_VERTEX,mesh.vertexBuffer());
    }
    /** Large static meshes (the mountain and the two Yulong instruments) upload just once.
     * Snapshot uniforms per visible instance; disposal runs after submitted draws. */
    public static final class StaticMesh implements AutoCloseable {
        private final GpuBuffer vertex;
        private final MeshData.DrawState state;
        private boolean closed;
        public StaticMesh(MeshData mesh) {
            try (mesh) {
                state=mesh.drawState();
                vertex=vertices(mesh);
            }
        }
        public void draw(Matrix4f model,ShaderInstance shader) {
            var s=LOCAL.get();
            draw(model,shader,s.blend?s.mode:Blend.OPAQUE,s.depth,s.write);
        }
        public void drawOpaque(Matrix4f model,ShaderInstance shader) {
            draw(model,shader,Blend.OPAQUE,true,true);
        }
        private void draw(Matrix4f model,ShaderInstance shader,Blend blend,boolean depth,boolean write) {
            if (closed) return;
            var s=LOCAL.get();
            var pipeline=shader.pipeline(state.primitiveTopology(),blend,depth,write);
            var params=shader.snapshot();
            var tint=new Vector4f(s.tint);
            var textures=new Object[3];
            for (int i=0;i<3;i++) if ((shader.samplers&(1<<i))!=0) textures[i]=TextureRefs.lookup(s.textures[i]);
            var dest=target();
            submit(()->drawProgram(vertex,state,model,pipeline,params,tint,shader.samplers,textures,dest));
        }
        @Override public void close() {
            if (closed) return;
            closed=true;
            submit(vertex::close);
        }
    }

    private static void drawProgram(GpuBuffer vertex, MeshData.DrawState state, Matrix4f view,
                                    RenderPipeline pipeline,float[] parameters,Vector4f tint,
                                    int mask,Object[] texture,RenderTarget target) {
        try (var frame=MemoryStack.stackPush(); var data=upload(parameters,frame)) {
            var indices=RenderSystem.getSequentialBuffer(state.primitiveTopology());
            var index=indices.getBuffer(state.indexCount());
            var transform=RenderSystem.getDynamicUniforms().writeTransform(view,tint);
            try (var pass=open(target)) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms",transform);
                if (data!=null) pass.setUniform("OobEffects",data);
                for (int i=0;i<3;i++) if ((mask&(1<<i))!=0) TextureRefs.bind(pass,i,texture[i]);
                pass.setVertexBuffer(0,vertex.slice());
                pass.setIndexBuffer(index,indices.type());
                pass.drawIndexed(state.indexCount(),1,0,0,0);
            }
        }
    }
    static void drawLayer(MeshData mesh,RenderType layer) {
        if (mesh==null) return;
        var dest=target();
        submit(()-> {
            try (mesh; var vertex=vertices(mesh)) {
                var state=mesh.drawState();
                var indices=RenderSystem.getSequentialBuffer(state.primitiveTopology());
                var index=indices.getBuffer(state.indexCount());
                var prepared=layer.prepare();
                var info=new StagedVertexBuffer.ExecuteInfo(vertex,index,indices.type(),0,0,state.indexCount(),state.primitiveTopology());
                try (var pass=open(dest)) {
                    prepared.drawFromBuffer(info,pass);
                }
            }
        });
    }
}

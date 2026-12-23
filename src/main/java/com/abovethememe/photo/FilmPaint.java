package com.abovethememe.photo;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Bake a material into small, isolated swatches. The player's screen is never a texture source. */
record FilmPaint(String pipeline,boolean custom,boolean translucent,boolean additive) {
    private static TextureTarget target;

    static void clear() {
        if (target!=null) target.destroyBuffers();
        target=null;
    }
    static boolean colourEffect(net.minecraft.client.renderer.RenderType type) {
        if (type==net.minecraft.client.renderer.RenderType.lightning()) return true;
        var shader=RenderSystem.getShader();
        return shader!=null && FilmObjects.foreign(net.minecraft.resources.ResourceLocation.tryParse(shader.getName()));
    }
    static FilmPaint current(net.minecraft.client.renderer.RenderType type) {
        var shader=RenderSystem.getShader();
        String name=shader==null?"":shader.getName();
        boolean custom=shader!=null && !name.startsWith("rendertype_") && !name.startsWith("minecraft:");
        boolean blend=GL11.glIsEnabled(GL11.GL_BLEND);
        return new FilmPaint(name,custom,blend,blend && GL11.glGetInteger(GL11.GL_BLEND_DST)==GL11.GL_ONE);
    }

    FilmArt.Ink bake(FilmGeometry source,int[] selected,short[] uv,boolean fx) {
        if (source.stride!=36 || source.uv!=16 || source.colour!=12) return null;
        var shader=RenderSystem.getShader();
        if (shader==null || shader.getVertexFormat()!=DefaultVertexFormat.NEW_ENTITY || GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) return null;
        boolean light=fx && additive();
        int width=fx?96:192,height=width;
        int framebuffer=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport=new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        boolean blend=GL11.glIsEnabled(GL11.GL_BLEND),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        try (var vbo=new VertexBuffer(VertexBuffer.Usage.STATIC)) {
            if (target==null) target=new TextureTarget(192,192,false,Minecraft.ON_OSX);
            target.bindWrite(false);
            RenderSystem.viewport(0,0,width,height);
            GL30.glClearBufferfv(GL11.GL_COLOR,0,new float[4]);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            FilmCanvas.begin();
            for (var tile:FilmSwatches.pack(source,selected,uv,fx)) {
                for (int k=0;k<4;k++) {
                    int x=tile.x()+(k==1 || k==2?tile.width():0);
                    int y=tile.y()+(k>=2?tile.height():0);
                    FilmCanvas.vertex(source,selected[tile.source()*4+k],x,y,fx);
                }
            }
            vbo.bind();
            FilmCanvas.upload(vbo);
            vbo.drawWithShader(new Matrix4f(),new Matrix4f().setOrtho(0,width,0,height,.01f,8),shader);
            int[] pixels=new int[width*height];
            GL11.glReadPixels(0,0,width,height,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
            int visible=0;
            for (int i=0;i<pixels.length;i++) {
                int p=pixels[i];
                int a=p>>>24;
                if (light) {
                    a=Math.max(p&255,Math.max(p>>8&255,p>>16&255));
                    pixels[i]=0xff000000|a*0x10101;
                } else if (fx) {
                    pixels[i]=(a<<24)|0xffffff;
                }
                if (a!=0) visible++;
            }
            return visible==0?null:new FilmArt.Ink(width,height,pixels,true,light);
        } finally {
            VertexBuffer.unbind();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,framebuffer);
            RenderSystem.viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }
}

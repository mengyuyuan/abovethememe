package com.abovethememe.photo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import static org.lwjgl.opengl.GL30.*;

/** A client-local colour attachment. No CPU readback or network transfer. */
final class PhotoPlate implements AutoCloseable {
    private static final Minecraft mc=Minecraft.getInstance();
    ResourceLocation image;
    private int buffer,texture;
    int width,height;

    boolean take(int maxWidth) {
        var target=mc.getMainRenderTarget();
        return take(maxWidth,0,0,target.width,target.height);
    }
    boolean take(int maxWidth,int x,int y,int span,int rows) {
        var target=mc.getMainRenderTarget();
        if (target.width<1 || target.height<1 || target.frameBufferId<0) return false;
        int w=Math.min(maxWidth,span),h=Math.max(1,(int)((long)rows*w/span));
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            if (buffer==0 || w!=width || h!=height) {
                close();
                width=w;height=h;
                var surface=new DynamicTexture(w,h,false);
                image=mc.getTextureManager().register("photo_glass",surface);
                texture=surface.getId();
                surface.setFilter(true,false);
                buffer=glGenFramebuffers();
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER,buffer);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
                if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE) {
                    close();return false;
                }
            }
            glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,buffer);
            glBlitFramebuffer(x,target.height-y-rows,x+span,target.height-y,0,h,w,0,GL_COLOR_BUFFER_BIT,GL_LINEAR);
            // Alpha in the main target may be used for effects. Paper is opaque.
            glColorMask(false,false,false,true);
            glClearBufferfv(GL_COLOR,0,WHITE);
            glColorMask(true,true,true,true);
            return true;
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
        }
    }
    private static final float[] WHITE={1,1,1,1};
    int texture() { return texture; }
    public void close() {
        if (buffer!=0) glDeleteFramebuffers(buffer);
        if (image!=null) {
            // Escape can close the sheet while the GUI still has this plate selected for its next draw.
            if (com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0)==texture)
                com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0,0);
            mc.getTextureManager().release(image);
        }
        image=null;buffer=texture=width=height=0;
    }
}

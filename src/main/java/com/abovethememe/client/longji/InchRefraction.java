package com.abovethememe.client.longji;

import com.abovethememe.client.shader.ShaderCompatBridge;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import static com.abovethememe.client.longji.Cuboids.ease;

/** A depth-tested ripple in a small patch of the existing scene. Never read back a frame
 * or bind over a shader pack's buffers. The mesh shockwave works without this pass. */
final class InchRefraction {
    private static final int SIZE=512, GRID=24, ROW=GRID+1;
    private static TextureTarget patch;
    private static final float[] mesh=new float[ROW*ROW*5];
    private InchRefraction() {}

    static boolean draw(PoseStack stack,Vec3 point,double t,int rank,boolean crit) {
        if(ShaderCompatBridge.isShaderPackActive()) return false;
        var main=Minecraft.getInstance().getMainRenderTarget();
        var projection=RenderSystem.getProjectionMatrix();
        var pv=new Matrix4f(projection).mul(RenderSystem.getModelViewMatrix());
        var hit=point.toVector3f();
        stack.last().pose().transformPosition(hit);
        var center=pv.transform(new Vector4f(hit,1));
        if(center.w<.42f || Math.abs(center.x)>center.w || Math.abs(center.y)>center.w) return false;
        int w=main.width,h=main.height;
        float px=.5f*w*(1+center.x/center.w),py=.5f*h*(1+center.y/center.w);
        float radius=Math.min(SIZE*.49f,Math.abs(projection.m11())*.5f*h*(crit?.53f:.42f)/center.w);
        if(radius<10 || GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)!=main.frameBufferId
                || GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)!=main.frameBufferId) return false;
        int x=Math.max(0,(int)(px-radius)), y=Math.max(0,(int)(py-radius));
        int rw=Math.min(w-x,1+(int)(px+radius)-x),rh=Math.min(h-y,1+(int)(py+radius)-y);
        float z=(center.z-.006f)/center.w;
        pv.invert();
        double wave=.13+.68*ease(t,-.42,5.6);
        double power=(.092+.003*rank+(crit?.033:0))*(1-ease(t,1.75,5.6));
        var v=new Vector4f();
        int index=0;
        for(int j=0;j<=GRID;j++) for(int i=0;i<=GRID;i++) {
            float u=(float)i*rw/GRID,b=(float)j*rh/GRID;
            float dx=x+u-px,dy=y+b-py;
            double r=Math.sqrt(dx*dx+dy*dy)/radius;
            double d=(r-wave)*8.2;
            float warp=(float)(power*(1-ease(r,.77,1))*Math.exp(-d*d));
            pv.transform(v.set(2*(x+u)/w-1,2*(y+b)/h-1,z,1));
            mesh[index++]=v.x/v.w;
            mesh[index++]=v.y/v.w;
            mesh[index++]=v.z/v.w;
            mesh[index++]=(u-warp*dx)/SIZE;
            mesh[index++]=(b-warp*dy)/SIZE;
        }
        if(patch==null) {
            try {
                patch=new TextureTarget(SIZE,SIZE,false,Minecraft.ON_OSX);
                patch.setFilterMode(GL11.GL_LINEAR);
            } finally {
                main.bindWrite(true);
            }
        }
        int texture=RenderSystem.getShaderTexture(0);
        var shader=RenderSystem.getShader();
        try {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,patch.frameBufferId);
            GL30.glBlitFramebuffer(x,y,x+rw,y+rh,0,0,rw,rh,GL11.GL_COLOR_BUFFER_BIT,GL11.GL_NEAREST);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,main.frameBufferId);
        }
        try {
            RenderSystem.setShaderTexture(0,patch.getColorTextureId());
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            SpineRenderer.ripple(mesh,GRID);
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.setShaderTexture(0,texture);
            RenderSystem.setShader(()->shader);
        }
        return true;
    }
}

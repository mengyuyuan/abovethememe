package com.abovethememe.client.yulong;

import com.abovethememe.registry.ModBlocks;
import com.abovethememe.yulong.ModuleType;
import com.abovethememe.yulong.Transit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** An optical instrument in the public rotunda, and a larger twin above the concourse.
 * The moving parts use analytic geometry. There is no entity or network traffic for them. */
final class YulongProjection {
    private YulongProjection() {}
    private static final int N=96;
    private static final float[] C=new float[N+1],S=new float[N+1];
    static { for(int i=0;i<=N;i++) {C[i]=(float)Math.cos(i*Math.PI*2/N);S[i]=(float)Math.sin(i*Math.PI*2/N);} }

    private static void pixel(PoseStack ps,VertexConsumer vc,float x,float y,float z,int rgb,int a) {
        StationDisplay.pixel(ps,vc,x,y,z,rgb,a);
    }

    // Surface of revolution between two radii. Solid edges use the depth buffer.
    private static void rim(PoseStack p,VertexConsumer v,float r0,float y0,float r1,float y1,
                            int tint,int alpha,int gap) {
        for(int i=0;i<N;i++){
            if(gap>0 && i%gap==0)continue;
            pixel(p,v,r0*C[i],y0,r0*S[i],tint,alpha);
            pixel(p,v,r0*C[i+1],y0,r0*S[i+1],tint,alpha);
            pixel(p,v,r1*C[i+1],y1,r1*S[i+1],tint,alpha);
            pixel(p,v,r1*C[i],y1,r1*S[i],tint,alpha);
        }
    }

    private static void gimbal(PoseStack p,VertexConsumer v,float r,float thickness,boolean light) {
        float w=thickness;
        if (light) {
            rim(p,v,r+.004f,-w*.32f,r+.004f,w*.32f,0x79faff,255,16);
            rim(p,v,r+.01f,-w,r+.01f,w,0x39dfff,52,16);
            rim(p,v,r+.09f,0,r+.112f,0,0xc8fbff,210,4);
            return;
        }
        rim(p,v,r-w,-w,r,-w*.64f,0xa2b6c5,255,16);
        rim(p,v,r,-w*.64f,r,w*.45f,0x17364b,255,16);
        rim(p,v,r,w*.45f,r-w*.35f,w,0xefffff,255,16);
        rim(p,v,r-w*.35f,w,r-w*1.6f,w*.6f,0xdbf1fa,255,16);
        rim(p,v,r-w*1.6f,w*.6f,r-w*1.6f,-w*.62f,0x748da3,255,16);
        rim(p,v,r-w*1.6f,-w*.62f,r-w,-w,0xeaf8ff,255,16);
    }

    private static void sphere(PoseStack p,VertexConsumer v,float time){
        p.pushPose();
        p.mulPose(Axis.ZP.rotationDegrees(13));
        p.mulPose(Axis.YP.rotationDegrees(time*.12f));
        for(int i=-12;i<12;i++){
            float a=i*Mth.PI/24,b=(i+1)*Mth.PI/24;
            float y=1.83f*Mth.sin(a),r=1.83f*Mth.cos(a);
            rim(p,v,r,y,1.83f*Mth.cos(b),1.83f*Mth.sin(b),i>6?0x7ff6ff:i<0?0x046ea5:0x20b5e1,59,0);
            if(i%2==0)rim(p,v,r+.009f,y,r+.009f,y+.018f,0x63f6ff,154,0);
        }
        for(int i=0;i<8;i++){
            p.pushPose();
            p.mulPose(Axis.YP.rotationDegrees(i*22.5f));
            p.mulPose(Axis.XP.rotationDegrees(90));
            rim(p,v,1.83f,-.008f,1.83f,.008f,0xb4fcff,138,0);
            p.popPose();
        }
        p.popPose();
        float h=.5f+.5f*Mth.sin(time*.037f);
        rim(p,v,.51f,0,.025f,1.15f,0xd4fffe,215,0);
        rim(p,v,.51f,0,.025f,-1.15f,0x4bceff,200,0);
        for(int i=0;i<3;i++) {
            float t=(time/85+i/3f)%1;
            rim(p,v,.24f+t*.94f,-4.6f+t*2.8f,.26f+t*.94f,-4.6f+t*2.8f,0x67eaff,(int)((1-t)*190),0);
        }
        rim(p,v,.45f,-4.9f,.82f,-.4f,0x5cdbff,42,0);
        rim(p,v,.134f,-4.9f,.07f,-.1f,0x92faff,106,0);
        rim(p,v,.056f,.3f,.04f,8,0x82e9ff,105+(int)(50*h),0);
    }

    private static void instrument(PoseStack ps,Vec3 eye,float time,int z,float size,ResourceLocation white) {
        var mc=Minecraft.getInstance();
        var center=new BlockPos(0,65,z);
        if (eye.distanceToSqr(.5,70,z+.5)>105*105 || !mc.level.hasChunkAt(center)
                || !mc.level.getBlockState(center).is(ModBlocks.station(ModuleType.CORE))) return;
        var buffers=mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(.5-eye.x,66+4.9*size-eye.y,z+.5-eye.z);
        ps.scale(size,size,size);
        for(int pass=0;pass<2;pass++) {
            var layer=pass==0?RenderType.entityCutoutNoCull(white):RenderType.entityTranslucentEmissive(white,false);
            var v=buffers.getBuffer(layer);
            for(int j=0;j<3;j++){
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees((j-1)*time*.21f+40*j));
                ps.mulPose(Axis.XP.rotationDegrees(j==0?62:j==1?-16+6*Mth.sin(time*.018f):103));
                ps.mulPose(Axis.YP.rotationDegrees((j==1?-1:1)*time*.46f));
                gimbal(ps,v,2.44f+j*.64f,.12f+j*.035f,pass>0);
                ps.popPose();
            }
            if(pass>0) sphere(ps,v,time);
            buffers.endBatch(layer);
        }
        ps.popPose();
    }

    private static void nimbus(PoseStack p,VertexConsumer v,float r,int rgb,int gap,float solid) {
        rim(p,v,r,0,r+.024f,0,rgb,(int)(230*solid),gap);
        rim(p,v,r-.025f,0,r+.048f,0,rgb,(int)(61*solid),gap);
        rim(p,v,r-.07f,0,r+.094f,0,rgb,(int)(27*solid),gap);
    }

    private static void iris(PoseStack ps,VertexConsumer v,Vec3 eye,float t,int x,int z,int tint) {
        if(eye.distanceToSqr(x+.5,68,z+.5)>44*44)return;
        var level=Minecraft.getInstance().level;
        if (!(level.getBlockState(new BlockPos(x,68,z)).getBlock() instanceof
                com.abovethememe.yulong.StationBlock b) || !b.type.portal()) return;
        ps.pushPose();
        boolean side=x!=0;
        ps.translate(x+.5-eye.x-(side?Math.signum(x)*.08:0),68.1-eye.y,z+.5-eye.z-(side?0:.08));
        if(side)ps.mulPose(Axis.ZP.rotationDegrees(90));
        else {
            ps.mulPose(Axis.XP.rotationDegrees(90));
            ps.scale(.54f,1,.9f);
        }
        ps.mulPose(Axis.YP.rotationDegrees(t*.21f));
        nimbus(ps,v,2.68f,tint,0,1);
        nimbus(ps,v,2.55f,0xf4ffff,16,.85f);
        for(int i=0;i<4;i++) {
            float pct=(t*.0065f+i*.25f)%1;
            float r=.035f+pct*2.47f;
            float fade=Mth.sin(pct*Mth.PI);
            nimbus(ps,v,r,tint,0,.75f*fade);
            rim(ps,v,r,.012f,r+.34f,.012f,tint,(int)(20*fade),0);
        }
        ps.mulPose(Axis.YP.rotationDegrees(-t*.62f));
        nimbus(ps,v,2.43f,tint,4,1);
        for(int i=0;i<12;i++){
            double a=i*Math.PI/6;
            float c=(float)Math.cos(a),s=(float)Math.sin(a);
            pixel(ps,v,2.68f*c,0,2.68f*s,tint,255);
            pixel(ps,v,2.53f*c-.046f*s,0,2.53f*s+.046f*c,tint,224);
            pixel(ps,v,2.34f*c,0,2.34f*s,tint,255);
            pixel(ps,v,2.53f*c+.046f*s,0,2.53f*s-.046f*c,tint,224);
        }
        ps.popPose();
    }

    private static void optics(PoseStack ps,Vec3 eye,float time,ResourceLocation texture) {
        if(eye.distanceToSqr(.5,70,.5)>70*70 && eye.distanceToSqr(.5,70,96.5)>50*50)return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        var layer=RenderType.entityTranslucentEmissive(texture,false);
        var v=buffers.getBuffer(layer);
        iris(ps,v,eye,time,-19,7,0xffc582);
        iris(ps,v,eye,time,-19,-7,0xd1b4ff);
        iris(ps,v,eye,time,19,7,0x8bfff0);
        iris(ps,v,eye,time,19,-7,0x8bdfff);
        iris(ps,v,eye,time,0,106,0x8bdfff);
        if (eye.distanceToSqr(.5,70,.5)<60*60 &&
                Minecraft.getInstance().level.getBlockState(new BlockPos(0,65,0)).is(ModBlocks.station(ModuleType.CORE))) {
            ps.pushPose();
            ps.translate(.5-eye.x,65.014-eye.y,.5-eye.z);
            rim(ps,v,10.92f,0,11.02f,0,0x2b90bf,164,0);
            rim(ps,v,10.6f,0,10.78f,0,0x267fa8,152,4);
            ps.translate(0,13.62,0);
            ps.mulPose(Axis.YP.rotationDegrees(time*.074f));
            nimbus(ps,v,5.56f,0x85f8ff,12,1);
            rim(ps,v,5.3f,0,5.48f,0,0xddffff,225,16);
            rim(ps,v,5.16f,0,5.25f,0,0x46e0ff,220,0);
            ps.translate(0,2.5,0);
            nimbus(ps,v,8.4f,0x86defc,0,1);
            ps.popPose();
        }
        buffers.endBatch(layer);
    }

    private record Sign(double x,double y,double z,String text,int color) {}
    private static final Sign[] WAYFINDING={
        new Sign(-16.5,6.9,7.5,"01   /   返回现场",0xffffd692),
        new Sign(-16.5,6.9,-6.5,"02   /   空中连廊",0xffd9d3ff),
        new Sign(17.5,6.9,7.5,"03   /   玉龙城",0xff95fff9),
        new Sign(17.5,6.9,-6.5,"04   /   留观区",0xffa9ebff),
        new Sign(.5,6.7,-19.5,"留 观 区     /     D - 0 1 7",0xffc1fdff),
        new Sign(.5,7.4,21,"玉 龙 城     /     出 口",0xffc1fdff),
        new Sign(.5,7.9,105.1,"玉 龙 基 地     /     传 送 厅",0xffcef9ff)
    };

    static void render(PoseStack ps,Vec3 eye,float partial,ResourceLocation white) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.level.dimension()!=Transit.YULONG)return;
        float t=mc.level.getGameTime()%72000 + partial;
        instrument(ps,eye,t,0,1f,white);
        instrument(ps,eye,t,96,1.78f,white);
        optics(ps,eye,t,white);
        if(mc.options.hideGui) return;
        var font=mc.font;
        var buffers=mc.renderBuffers().bufferSource();
        for(var sign:WAYFINDING) {
            if(eye.distanceToSqr(sign.x,64+sign.y,sign.z)>34*34)continue;
            ps.pushPose();
            ps.translate(sign.x-eye.x,64+sign.y-eye.y,sign.z-eye.z);
            ps.mulPose(mc.gameRenderer.getMainCamera().rotation());
            ps.scale(-.053f,-.053f,.053f);
            font.drawInBatch(sign.text,-font.width(sign.text)*.5f,-4,sign.color,false,ps.last().pose(),buffers,
                    Font.DisplayMode.NORMAL,0xc20b2635,LightTexture.FULL_BRIGHT);
            ps.popPose();
        }
        buffers.endBatch();
    }
}

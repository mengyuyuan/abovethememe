package com.abovethememe.client.dayun;

import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A camera-local cutaway, built from the live level. Render into a small depth
 * range in front of the camera so opaque cover does not require chunk rebuilds.
 * The rest of the level (including other people's view of it) is never altered. */
public record SurfaceWindow(Vec3 focus, Vec3 back, float yaw, float pitch, double distance,
                            BlockPos support,Direction face,boolean around,boolean section) {
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("abovethememe","textures/misc/white.png");

    private static void point(VertexConsumer out,PoseStack.Pose pose,Vec3 at,int color) {
        DayunFlatRenderer.point(out,pose,(float)at.x,(float)at.y,(float)at.z,.5f,.5f,color,255);
    }

    static void rect(VertexConsumer out,PoseStack.Pose pose,Vec3 at,Vec3 u,Vec3 v,int a,int b) {
        point(out,pose,at.subtract(u).subtract(v),a);
        point(out,pose,at.add(u).subtract(v),a);
        point(out,pose,at.add(u).add(v),b);
        point(out,pose,at.subtract(u).add(v),b);
    }

    private void shade(PoseStack stack,MultiBufferSource out) {
        var brush=out.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        var right=Vec3.directionFromRotation(0,yaw+90);
        var up=Vec3.directionFromRotation(pitch-90,yaw);
        var sky=Minecraft.getInstance().level.canSeeSky(support.above());
        double half=(distance+6)*.88;
        Vec3 mid=back.scale(-6);
        rect(brush,stack.last(),mid,right.scale(60),up.scale(half),
                sky?(section?0xabcbe5:0x314251):0x090e19,sky?(section?0x497cb5:0x799aaf):0x384e61);
        // Cover the edges of ultra-wide or very high FOV displays.
        int top=sky?(section?0x497cb5:0x799aaf):0x384e61, bottom=sky?(section?0xabcbe5:0x314251):0x090e19;
        rect(brush,stack.last(),mid.add(up.scale(half+15)),right.scale(60),up.scale(15),top,top);
        rect(brush,stack.last(),mid.subtract(up.scale(half+15)),right.scale(60),up.scale(15),bottom,bottom);
    }

    private void block(Minecraft mc,PoseStack stack,MultiBufferSource out,BlockPos b,
                       Vec3 shift,int light,boolean shallow) {
        block(mc,stack,out,b,shift,light,shallow,1);
    }

    private void block(Minecraft mc,PoseStack stack,MultiBufferSource out,BlockPos b,
                       Vec3 shift,int light,boolean shallow,float size) {
        if (!mc.level.isLoaded(b)) return;
        var state=mc.level.getBlockState(b);
        if (state.isAir() || state.getRenderShape()==RenderShape.INVISIBLE) return;
        Vec3 center=Vec3.atCenterOf(b).subtract(focus).add(shift);
        stack.pushPose();
        try {
            stack.translate(center.x,center.y,center.z);
            if (shallow) flatten(stack,.08f);
            if (size!=1) stack.scale(size,size,size);
            stack.translate(-.5,-.5,-.5);
            mc.getBlockRenderer().renderSingleBlock(state,stack,out,light,OverlayTexture.NO_OVERLAY);
        } finally {
            stack.popPose();
        }
    }

    /** Peel away only the foreground. The same world-space neighbours stay
     * in the background through a turn, even if the contact normal changes. */
    private void surround(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 eye) {
        Vec3 shift=eye.scale(-1.6);
        for (int x=-4;x<=4;x++) for (int y=-4;y<=4;y++) for (int z=-4;z<=4;z++) {
            int r=x*x+y*y+z*z;
            if (r==0 || r>20) continue;
            double d=eye.x*x+eye.y*y+eye.z*z;
            if (d>.64 || d<-2.45) continue;
            float size=(float)Math.min(1,Math.min((.64-d)*1.85,(d+2.45)*2));
            if (size<.02f) continue;
            int light=(int)Math.max(2,Math.min(10,9-r*.18+d*1.9));
            block(mc,stack,out,support.offset(x,y,z),shift,(light<<20) | (light<<4),false,size);
        }
    }

    /** Dim a couple of actual layers behind the playable slice. Empty cells
     * still reveal their surroundings, but cannot be targeted through depth. */
    private void scenery(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 n,Vec3 u,Vec3 shift) {
        for (int depth:new int[]{1,4,7}) {
            double z=depth==1?.42:depth==4?1.35:2.5;
            int extent=depth==1?11:depth==4?13:15;
            int light=depth==1?0x800060:depth==4?0x600040:0x400020;
            Vec3 offset=shift.add(n.scale(depth-z));
            var center=support.relative(face.getOpposite(),depth);
            for (int i=-extent;i<=extent;i++) for (int j=-8;j<=8;j++) {
                var b=center.offset((int)u.x*i,j,(int)u.z*i);
                if (!mc.level.isLoaded(b) || mc.level.getBlockState(b).isAir()) continue;
                if (depth==1 && mc.level.getBlockState(b.relative(face)).canOcclude()) continue;
                block(mc,stack,out,b,offset,light,true);
            }
        }
    }

    private void flatten(PoseStack stack,float z) {
        stack.scale(face.getStepX()==0?1:z,face.getStepY()==0?1:z,face.getStepZ()==0?1:z);
    }

    private void actor(Minecraft mc,PoseStack stack,MultiBufferSource out,Entity e,float partial) {
        if (!e.isAlive() || e.isInvisibleTo(mc.player) || e.isSpectator()) return;
        var d=e.getPosition(partial).subtract(focus);
        stack.pushPose();
        try {
            if (section) {
                Vec3 n=SurfaceGrid.normal(face);
                var offset=n.scale(.16);
                stack.translate(offset.x,offset.y,offset.z);
                flatten(stack,.065f);
            }
            mc.getEntityRenderDispatcher().render(e,d.x,d.y,d.z,e.getYRot(),partial,stack,out,0xf000f0);
        } finally {
            stack.popPose();
        }
    }

    public void draw(PoseStack stack,MultiBufferSource out,float partial) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null || mc.player!=mc.getCameraEntity()) return;
        Vec3 n=SurfaceGrid.normal(face),v=FoldMap.vertical(face),u=v.cross(n);
        stack.pushPose();
        try {
            float scale=(float)(.105/distance);
            stack.scale(scale,scale,scale);
            stack.translate(-back.x*distance,-back.y*distance,-back.z*distance);
            shade(stack,out);
            Vec3 eye=back;
            if (around) {
                var cap=com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.existing(mc.player);
                if (cap==null || !SurfaceMotion.wrapping(cap)) return;
                var frame=FoldFrame.sample(mc.player,cap);
                eye=frame.view();
                stack.mulPose(frame.rotation(eye));
                surround(mc,stack,out,eye);
                block(mc,stack,out,support,Vec3.ZERO,0xf000f0,false);
            }
            int x=section?11:8, y=section?7:8;
            Vec3 anchor=Vec3.atCenterOf(support);
            Vec3 shift=section?n.scale(focus.subtract(anchor).dot(n)):Vec3.ZERO;
            if (section) scenery(mc,stack,out,n,u,shift);
            if (!around) for (int i=-x;i<=x;i++) for (int j=-y;j<=y;j++) {
                BlockPos pos=BlockPos.containing(anchor.add(u.scale(i)).add(v.scale(j)));
                int r=Math.max(Math.abs(i),Math.abs(j));
                int light=r>7?0xb000a0:0xf000e0;
                block(mc,stack,out,pos,shift,light,section);
            }
            if (section) {
                Vec3 span=u.scale(x).add(v.scale(y)).add(n.scale(.0001));
                var bounds=new AABB(focus.subtract(span),focus.add(span));
                for (var e:mc.level.getEntities(mc.player,bounds))
                    if (e.getBoundingBox().intersects(bounds)) actor(mc,stack,out,e,partial);
            }
            actor(mc,stack,out,mc.player,partial);
            if (!around) SurfaceCursor.draw(stack,out,focus,section);
        } finally {
            stack.popPose();
        }
    }
}

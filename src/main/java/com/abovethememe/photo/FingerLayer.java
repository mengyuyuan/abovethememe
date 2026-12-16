package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Both views use the actual wrist transform, including swing, crouch and riding poses. */
public final class FingerLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    public FingerLayer(RenderLayerParent<T,M> parent) { super(parent); }
    @Override public void render(PoseStack pose,MultiBufferSource out,int light,T host,float swing,float amount,
                                 float partial,float age,float headYaw,float pitch) {
        if (host instanceof Player player && getParentModel() instanceof HumanoidModel<?> model)
            hand(pose,out,light,player,model.rightArm,partial);
    }

    public static void arm(HumanoidModel<?> model,Player player,float partial) {
        float reach=FingerGesture.reach(player,partial);
        if (reach<=0) return;
        boolean self=FingerGesture.self(player);
        var arm=model.rightArm;
        float pitch=self?-2.82f:-1.46f+model.head.xRot*.64f;
        arm.xRot+=(pitch-arm.xRot)*reach;
        arm.yRot+=((self?-.12f:model.head.yRot*.65f-.19f)-arm.yRot)*reach;
        arm.zRot+=((self?.47f:.06f)-arm.zRot)*reach;
    }

    public static boolean lift(PoseStack pose,Player p,float partial) {
        float u=FingerGesture.reach(p,partial);
        if (u==0) return false;
        pose.pushPose();
        boolean self=FingerGesture.self(p);
        pose.translate((self?-.29:-.26)*u,(self?.27:.09)*u,(self?.04:-.24)*u);
        pose.mulPose(Axis.ZP.rotationDegrees(u*(self?25:6)));
        return true;
    }

    private static ResourceLocation skin;
    private static ResourceLocation skin() {
        if (skin==null) {
            var white=new com.mojang.blaze3d.platform.NativeImage(1,1,false);
            white.setPixelRGBA(0,0,-1);
            skin=net.minecraft.client.Minecraft.getInstance().getTextureManager().register("finger_skin",
                    new net.minecraft.client.renderer.texture.DynamicTexture(white));
        }
        return skin;
    }
    public static void hand(PoseStack pose,MultiBufferSource out,int light,Player host,ModelPart arm,float partial) {
        var replay=AvatarPlayer.gesture(host);
        if (host.isInvisible() || (replay!=null?!replay.joined():!Viewer.fingers.contains(host.getUUID()))) return;
        float age=replay!=null?replay.age():
                Math.max(0,host.level().getGameTime()-Viewer.joins.getOrDefault(host.getUUID(),-40L)+partial);
        float joined=Math.min(1,age/25f);
        float press=FingerGesture.reach(host,partial);
        pose.pushPose();
        arm.translateAndRotate(pose);
        var v=out.getBuffer(RenderType.entityCutoutNoCull(skin()));
        pose.translate(-.011,.59,-.077);
        pose.mulPose(Axis.XP.rotationDegrees(-12-press*26+FingerGesture.recoil(host,partial)*44));
        float r=.025f+.015f*joined;
        float y=(1-joined)*.13f;
        // Three phalanges, dark creases, a narrow nail plate.
        segment(pose,v,light,y-.008f,y+.095f,r,0xc89978);
        segment(pose,v,light,y+.095f,y+.103f,r*.97f,0x784837);
        segment(pose,v,light,y+.103f,y+.177f,r*.94f,0xd5a787);
        segment(pose,v,light,y+.177f,y+.185f,r*.92f,0x885344);
        segment(pose,v,light,y+.185f,y+.25f,r*.86f,0xc48b68);
        pose.pushPose();
        pose.translate(0,0,-r*.84f);
        pose.scale(1,1,.17f);
        segment(pose,v,light,y+.194f,y+.25f,r*.67f,0x71402c);
        pose.popPose();
        if (joined<1) for (int i=0;i<4;i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90*i+age*13));
            pose.translate(r*(1.65-joined),0,0);
            pose.mulPose(Axis.ZP.rotationDegrees(8));
            segment(pose,v,0xf000f0,-.13f+joined*.1f,y+.04f,.0038f,0xfff5e3);
            pose.popPose();
        }
        pose.popPose();
    }
    private static void segment(PoseStack pose,VertexConsumer v,int light,float y0,float y1,float r,int rgb) {
        for (int i=0;i<4;i++) {
            float a=(i==0 || i==3)?-r:r,b=i<2?-r:r;
            float c=i<2?r:-r,d=(i==0 || i==3)?-r:r;
            int color=(i%2==0)?rgb:rgb-0x101010;
            PhotoClient.skin(v,pose,a,y0,b,color,light);
            PhotoClient.skin(v,pose,a,y1,b,color,light);
            PhotoClient.skin(v,pose,c,y1,d,color,light);
            PhotoClient.skin(v,pose,c,y0,d,color,light);
        }
        for (float y:new float[]{y0,y1}) {
            PhotoClient.skin(v,pose,-r,y,-r,rgb,light);
            PhotoClient.skin(v,pose,r,y,-r,rgb,light);
            PhotoClient.skin(v,pose,r,y,r,rgb,light);
            PhotoClient.skin(v,pose,-r,y,r,rgb,light);
        }
    }
}

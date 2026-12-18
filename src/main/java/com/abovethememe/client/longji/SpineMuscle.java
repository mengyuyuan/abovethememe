package com.abovethememe.client.longji;

import com.abovethememe.client.slice.PaperPlayer;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.core.longji.SpineForm;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The lid and the walking player use one skin rig. The live pose is supplied by vanilla,
 * including its walking, swimming, head tracking, hand preference and held items. */
public final class SpineMuscle {
    private static final PlayerModelPart[] PARTS=PlayerModelPart.values();

    private SpineMuscle() {}

    public static void stance(AbstractClientPlayer p,PlayerModel<?> m,float partial) {
        float attack=p.getMainHandItem().isEmpty() ? p.getAttackAnim(partial) : 0;
        for(int side=-1;side<=1;side+=2) {
            boolean left=side>0;
            var leg=left?m.leftLeg:m.rightLeg;
            var arm=left?m.leftArm:m.rightArm;
            leg.x+=side*.98f;
            arm.x*=1.76f;
            arm.z*=1.76f;
            arm.zRot-=side*.126f;
            if(attack>0 && left==(p.getMainArm()==HumanoidArm.LEFT)) {
                float reach=(float)(Cuboids.ease(attack,0,.34)*(1-Cuboids.ease(attack,.52,1)));
                arm.xRot+=(-1.55f+m.head.xRot-arm.xRot)*reach;
                arm.yRot+=(side*.48f-arm.yRot)*reach;
                arm.zRot*=1-reach;
                arm.z-=3.1f*reach;
            }
            (left?m.leftPants:m.rightPants).copyFrom(leg);
            (left?m.leftSleeve:m.rightSleeve).copyFrom(arm);
        }
    }

    private static SkinMesh skin(AbstractClientPlayer p,PoseStack pose,MultiBufferSource buffers,int light) {
        int layers=0;
        for(var part:PARTS) if(p.isModelPartShown(part)) layers|=part.getMask();
        var material=buffers.getBuffer(RenderType.entityCutout(PaperPlayer.surface(p)));
        return new SkinMesh(SpineRenderer.vertices(pose,material,light),PaperPlayer.slim(p),layers);
    }

    private static GhostMesh gold(PoseStack pose,MultiBufferSource buffers) {
        Vector3f eye=new Matrix4f(pose.last().pose()).invert().transformPosition(new Vector3f());
        return new GhostMesh(SpineRenderer.vertices(pose,buffers.getBuffer(
                RenderType.entityTranslucentCull(SpineRenderer.ATLAS))),eye,1);
    }

    static void draw(AbstractClientPlayer p,HumanoidModel<?> model,PoseStack pose,MultiBufferSource buffers,
                     int light,float age) {
        double t=SpineForm.NINE.duration+Math.max(0,age);
        body(model,new RiderRig(skin(p,pose,buffers,light),t),new Cuboids(null));
        body(model,new RiderRig(null,t),new Cuboids(gold(pose,buffers)));
    }

    private static void body(HumanoidModel<?> model,RiderRig rig,Cuboids root) {
        if(model.head.visible) rig.face(joint(root,model.head),0);
        var torso=joint(root,model.body).at(0,-12,0);
        if(model.body.visible) rig.trunk(torso,1);
        for(int s=-1;s<=1;s+=2) {
            if(model.body.visible) rig.torso(torso,s,11.14);
            var leg=s>0?model.leftLeg:model.rightLeg;
            var arm=s>0?model.leftArm:model.rightArm;
            if(leg.visible) rig.thigh(joint(root,leg),s,0);
            if(arm.visible) rig.upper(joint(root,arm),s,0,0);
        }
    }

    /** Keep the real first-person arm and the new wrist cuff on the same hand transform. */
    public static void hand(AbstractClientPlayer p,ModelPart arm,int side,PoseStack pose,MultiBufferSource buffers,int light) {
        if(!SpineBody.giant(p) || p.isInvisible()) return;
        double t=SpineForm.NINE.duration+p.tickCount;
        var joint=joint(new Cuboids(null),arm);
        new RiderRig(skin(p,pose,buffers,light),t).upper(joint,side,0,0);
        var metal=joint(new Cuboids(gold(pose,buffers)),arm);
        new RiderRig(null,t).upper(metal,side,0,0);
    }

    private static Cuboids joint(Cuboids root,ModelPart part) {
        var p=root.at(part.x/16,part.y/16,part.z/16);
        p.m.rotateZYX(part.zRot,part.yRot,part.xRot);
        // Vanilla player joints point down/-Z, the dragon rig points up/+Z.
        return p.pitch(180).size(1.0/16);
    }
}

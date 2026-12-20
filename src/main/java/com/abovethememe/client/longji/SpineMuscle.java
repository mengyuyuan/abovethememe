package com.abovethememe.client.longji;

import com.abovethememe.client.slice.PaperPlayer;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.DragonCarriage;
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
            leg.x=leg.getInitialPose().x+side*.98f;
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
        if(p.isInvisible()) return;
        if(!SpineBody.giant(p)) {
            if(SpineBody.visible(p)) scales(p,arm,side,pose,buffers,InchVfx.handPartial,true);
            return;
        }
        double t=SpineForm.NINE.duration+p.tickCount;
        var joint=joint(new Cuboids(null),arm);
        new RiderRig(skin(p,pose,buffers,light),t).upper(joint,side,0,0);
        var metal=joint(new Cuboids(gold(pose,buffers)),arm);
        new RiderRig(null,t).upper(metal,side,0,0);
    }

    /** Hold only the arm at extension on a confirmed hit. The game and the camera keep moving. */
    public static float hold(AbstractClientPlayer p,float swing,float partial) {
        InchVfx.handPartial=partial;
        return (float)(swing+(.275-swing)*InchVfx.kick(p,partial));
    }

    public static double wind(AbstractClientPlayer p,float partial) {
        if(!p.getMainHandItem().isEmpty() || p.swingingArm==net.minecraft.world.InteractionHand.OFF_HAND) return 0;
        double t=p.getAttackAnim(partial);
        return Math.max(Cuboids.ease(t,0,.29)*(1-Cuboids.ease(t,.4,.97)),InchVfx.kick(p,partial));
    }

    public static void jab(AbstractClientPlayer p,PlayerModel<?> model,double force) {
        boolean left=p.getMainArm()==HumanoidArm.LEFT;
        var arm=left?model.leftArm:model.rightArm;
        int side=left?1:-1;
        arm.xRot+=(-1.54f+model.head.xRot-arm.xRot)*force;
        arm.yRot+=(side*.4f-arm.yRot)*force;
        arm.zRot*=1-force;
        arm.z-=2.15*force;
        (left?model.leftSleeve:model.rightSleeve).copyFrom(arm);
    }

    private static boolean free(AbstractClientPlayer p,boolean left) {
        boolean main=left==(p.getMainArm()==HumanoidArm.LEFT);
        var hand=main?net.minecraft.world.InteractionHand.MAIN_HAND:net.minecraft.world.InteractionHand.OFF_HAND;
        return p.getItemInHand(hand).isEmpty() && (!p.swinging || p.swingingArm!=hand)
                && (!main || InchVfx.kick(p,0)<.01);
    }

    /** Brace on the lid and pull the inside rein. Leave attacks, tools and shields alone. */
    public static void drive(AbstractClientPlayer p,PlayerModel<?> m,DragonCarriage cart,float partial) {
        var f=cart.motion().frame(partial);
        float pace=(float)f.pace(),turn=(float)f.lean();
        float brace=(float)(.119*f.land()+.075*f.surge()-.064*f.lift());
        float pull=.068f+.232f*pace+brace+(float)(.036*Math.sin(f.phase()-.54));
        m.body.xRot+=pull;
        m.body.z-=10*pull;
        m.body.zRot-=turn*.21f;
        m.body.yRot+=turn*.12f;
        m.body.x+=1.36f*turn;
        m.head.zRot-=turn*.074f;
        m.head.z-=10*pull;
        m.head.x+=3.31f*turn;
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        for(int s=-1;s<=1;s+=2) {
            if(!free(p,s>0)) continue;
            var arm=s>0?m.leftArm:m.rightArm;
            arm.z-=9*pull;
            arm.x+=2.59f*turn;
            arm.xRot=-1.04f-.29f*pace+.37f*s*turn-brace+(float)(.089*Math.sin(f.phase()+1.03*s));
            arm.yRot=-s*.25f+.34f*turn;
            arm.zRot=-s*(.07f+brace)-.14f*turn;
            (s>0?m.leftSleeve:m.rightSleeve).copyFrom(arm);
        }
    }

    static void grips(AbstractClientPlayer p,HumanoidModel<?> model,PoseStack stack,MultiBufferSource buffers,float partial) {
        if(!(p.getVehicle() instanceof DragonCarriage cart)) return;
        boolean giant=SpineBody.giant(p);
        double k=giant?1.8:1;
        var base=new Cuboids(gold(stack,buffers));
        float delta=net.minecraft.util.Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot)
                -net.minecraft.util.Mth.rotLerp(partial,cart.yRotO,cart.getYRot());
        for(int side=-1;side<=1;side+=2) {
            if(!free(p,side>0)) continue;
            var arm=side==1?model.leftArm:model.rightArm;
            var hand=joint(base,arm).at("grip",giant?0:side*(PaperPlayer.slim(p)?.5:1),giant?-9.2:-8.6,0);
            hand.box(0,0,0,giant?7.84:5.67,.91,.93,Cuboids.GOLD,Cuboids.METAL);
            hand.light(side*(giant?3.86:2.81),0,0,.81,1.24,1.24,0xffde7e);
            var from=hand.point(side*(giant?3.8:2.74),0,0);
            var to=base.at(0,0,0).yaw(delta).point(side*1.28/k,.94,-.52/k);
            var mid=from.lerp(to,.5f,new Vector3f());
            mid.y+=.12f-.095f*cart.pace(partial);
            base.bar(from,mid,.034/k,Cuboids.GOLD,Cuboids.METAL);
            base.bar(mid,to,.034/k,Cuboids.GOLD,Cuboids.METAL);
        }
    }

    static void scales(AbstractClientPlayer p,ModelPart arm,int side,PoseStack pose,
                       MultiBufferSource buffers,float partial,boolean first) {
        if(!arm.visible || (side==1)!=(p.getMainArm()==HumanoidArm.LEFT)) return;
        double force=wind(p,partial);
        if(force<.015) return;
        var eye=new Matrix4f(pose.last().pose()).invert().transformPosition(new Vector3f());
        if(!eye.isFinite() || eye.lengthSquared()>32*32) return;
        var mesh=new GhostMesh(SpineRenderer.vertices(pose,buffers.getBuffer(
                RenderType.entityTranslucentCull(SpineRenderer.ATLAS))),eye,force,null,first);
        var last=InchVfx.last(p);
        double power=last==null?0:(last.hit().rank()/9.0)*last.charge((net.minecraft.client.multiplayer.ClientLevel)p.level(),partial);
        double width=PaperPlayer.slim(p)?1.5:2;
        double armor=!first && !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()?1.02:.29;
        var root=joint(new Cuboids(mesh),arm).at("fist",side*(width-1),0,0);
        InchScene.gauntlet(root,width,armor,force,power,side);
    }

    private static Cuboids joint(Cuboids root,ModelPart part) {
        var p=root.at(part.x/16,part.y/16,part.z/16);
        p.m.rotateZYX(part.zRot,part.yRot,part.xRot);
        // Vanilla player joints point down/-Z, the dragon rig points up/+Z.
        return p.pitch(180).size(1.0/16);
    }
}

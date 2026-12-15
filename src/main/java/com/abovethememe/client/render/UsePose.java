package com.abovethememe.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.UseAnim;

/** The rendered arm follows its own use clock. It never changes the actor's
 * target, camera angles, use item, shield, active effects or tick countdown. */
public final class UsePose {
    private UsePose() {}
    public static boolean right(LivingEntity actor) {
        return (actor.getMainArm()==HumanoidArm.RIGHT)==(actor.getUsedItemHand()==InteractionHand.MAIN_HAND);
    }
    public static ArmPose arm(UseAnim kind) {
        return switch (kind) {
            case BOW -> ArmPose.BOW_AND_ARROW;
            case CROSSBOW -> ArmPose.CROSSBOW_CHARGE;
            case SPEAR -> ArmPose.THROW_SPEAR;
            case BLOCK -> ArmPose.BLOCK;
            case TOOT_HORN -> ArmPose.TOOT_HORN;
            case SPYGLASS -> ArmPose.SPYGLASS;
            case BRUSH -> ArmPose.BRUSH;
            default -> ArmPose.ITEM;
        };
    }
    private static float time(LivingEntity actor,float partial) {
        return Math.max(0,actor.getTicksUsingItem()+partial);
    }
    // A bite or sip is visible to the other player as well as to the user.
    public static void finish(HumanoidModel<?> model,LivingEntity actor,UseAnim kind,float partial) {
        boolean right=right(actor);
        float side=right ? 1 : -1;
        var arm=right ? model.rightArm : model.leftArm;
        float t=time(actor,partial);
        if (kind==UseAnim.EAT || kind==UseAnim.DRINK) {
            arm.xRot=-1.39f+model.head.xRot*.55f+(kind==UseAnim.DRINK ? -.26f : .11f*Mth.sin(t*1.57f));
            arm.yRot=model.head.yRot-.43f*side;
            arm.zRot=-.13f*side;
        } else if (kind==UseAnim.BRUSH) {
            arm.xRot+=.18f*Mth.sin(t*.63f);
        }
    }

    public static void hand(PoseStack pose,LivingEntity actor,UseAnim kind,float partial,float equip) {
        int side=right(actor) ? 1 : -1;
        float t=time(actor,partial);
        float ease=Mth.clamp(t/4,0,1);
        ease=ease*ease*(3-2*ease);
        pose.translate(.56f*side,-.52f-.6f*equip,-.72f);
        switch(kind) {
            case BOW, CROSSBOW -> {
                boolean bow=kind==UseAnim.BOW;
                float draw=Mth.clamp(t/(bow ? 20f : 25f),0,1);
                if (bow) draw=(draw*draw+2*draw)/3;
                pose.translate((bow ? -.28 : -.46)*side*ease,(bow ? .16 : .09)*ease,
                        (bow ? .15 : .22)*ease+draw*.04f);
                tilt(pose,-13*ease,(bow ? 35 : 64)*side*ease,(bow ? -10 : -9)*side*ease);
                pose.translate(0,draw*.005f*Mth.sin(1.3f*t),0);
                pose.scale(1,1,1+draw*.19f);
            }
            case BLOCK -> {
                pose.translate(-.24f*side*ease,.21f*ease,.06f*ease);
                tilt(pose,-24*ease,32*side*ease,62*side*ease);
            }
            case SPEAR -> {
                float draw=Mth.clamp(t/10,0,1);
                pose.translate(-.16f*side*ease,.22f*ease,.16f*draw);
                tilt(pose,-54*ease,32*side*ease,-12*side*ease);
                pose.scale(1,1,1+draw*.18f);
            }
            case DRINK, EAT -> {
                float wave=kind==UseAnim.DRINK ? 0 : Math.abs(Mth.cos(t*.7854f))*.08f;
                pose.translate(-.43f*side*ease,(.26f+wave)*ease,.31f*ease);
                tilt(pose,(kind==UseAnim.DRINK ? -53 : -13)*ease,35*side*ease,26*side*ease);
            }
            case BRUSH -> {
                float sweep=Mth.sin(t*.6283f);
                pose.translate((-.21f+.16f*sweep)*side*ease,.1f*ease,-.12f*ease);
                tilt(pose,-22*ease,27*side*ease,-31*side*sweep*ease);
            }
            case SPYGLASS, TOOT_HORN -> {
                pose.translate(-.38f*side*ease,(kind==UseAnim.SPYGLASS ? .42f : .24f)*ease,.19f*ease);
                tilt(pose,-35*ease,46*side*ease,23*side*ease);
            }
            default -> {}
        }
    }

    private static void tilt(PoseStack pose,float x,float y,float z) {
        pose.mulPose(Axis.XP.rotationDegrees(x));
        pose.mulPose(Axis.YP.rotationDegrees(y));
        pose.mulPose(Axis.ZP.rotationDegrees(z));
    }
}

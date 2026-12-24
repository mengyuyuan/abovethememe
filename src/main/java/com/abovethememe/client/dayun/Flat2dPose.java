package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.client.gui.TraitSeverScreen;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.photo.Viewer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Animate the original skin and equipment in the tangent plane of the current surface. */
public final class Flat2dPose {
    private Flat2dPose() {}

    public static boolean flatPortrait(net.minecraft.world.entity.LivingEntity living) {
        return living instanceof AbstractClientPlayer && Flat2dCapabilityProvider.get(living)
                .map(IFlat2dCapability::is2d).orElse(false);
    }

    public static boolean active(AbstractClientPlayer player) {
        if (player.isSpectator() || TraitSeverScreen.isRenderingEntityPreview()) return false;
        IFlat2dCapability cap = Viewer.paperPose(player);
        if (cap == null) cap = Flat2dCapabilityProvider.get(player).orElse(null);
        return cap != null && cap.is2d() && cap.getSurfaceMode() != IFlat2dCapability.SurfaceMode.BOUND_BOOK;
    }

    public static void animate(AbstractClientPlayer p, PlayerModel<?> model, float partial) {
        boolean seated = p.getVehicle() instanceof DayunFlatEntity && DayunPlane.visible();
        float climb = Mth.clamp((float)Math.abs(p.getY() - p.yo) * 6, 0, 1);
        float walk = Mth.clamp(p.walkAnimation.speed(partial) * 1.6f, 0, 1);
        float age = p.tickCount + partial;
        float stride = Mth.lerp(climb, Mth.sin(p.walkAnimation.position(partial) * .6662f) * walk,
                Mth.sin(age * .55f));
        float swing = Mth.sin(p.getAttackAnim(partial) * (float)Math.PI);
        float turn = seated ? Mth.clamp(Mth.wrapDegrees(p.getVehicle().getYRot() - p.getVehicle().yRotO)
                * .009f, -.11f, .11f) : 0;
        float tilt = seated ? turn : stride * .045f;
        model.head.setPos(0, 0, 0);
        model.head.setRotation(0, 0, -tilt);
        model.body.setPos(0, 0, 0);
        model.body.setRotation(0, 0, 0);
        for (int side = -1; side <= 1; side += 2) {
            boolean left = side > 0;
            var arm = left ? model.leftArm : model.rightArm;
            var leg = left ? model.leftLeg : model.rightLeg;
            float lift = Math.max(0, stride * side);
            float reach = Math.max(0, -stride * side);
            float attack = left == (p.getMainArm() == HumanoidArm.LEFT) ? swing : 0;
            float spread = .055f + .022f * Mth.sin(age * .1f) + reach * .34f
                    + climb * (.62f + .82f * reach) + attack * 1.45f;
            arm.setPos(side * 5, seated ? 2 : 2 - reach * 1.65f, seated ? -1 : 0);
            arm.setRotation(0, 0, seated ? side * .32f + turn : -side * spread);
            leg.setPos(side * 1.9f, seated ? 12 : 12 - 3.35f * lift, 0);
            leg.setRotation(0, 0, seated ? 0 : -side * (.012f + lift * .25f));
        }
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }
}

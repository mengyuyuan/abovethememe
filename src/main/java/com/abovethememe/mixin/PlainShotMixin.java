package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.FlightImpact;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** Plain entities have no ProjectileImpactEvent. Select a recipient only;
 * an actual effect still has to run in that same entity tick. */
@Mixin(ProjectileUtil.class)
public abstract class PlainShotMixin {
    @Inject(method="getHitResultOnMoveVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Lnet/minecraft/world/phys/HitResult;",
            at=@At("RETURN"))
    private static void above$tracePlain(Entity emitter, Predicate<Entity> filter, CallbackInfoReturnable<HitResult> result) {
        if (!(emitter instanceof Projectile) && result.getReturnValue() instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity victim) FlightImpact.hit(emitter,victim);
    }
}

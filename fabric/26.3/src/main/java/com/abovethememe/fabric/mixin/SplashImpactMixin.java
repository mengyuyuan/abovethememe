package com.abovethememe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.abovethememe.core.conceptknife.FlightImpact;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion.class)
abstract class SplashImpactMixin {
    @WrapOperation(method="onHitAsPotion",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffect;applyInstantaneousEffect(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void above$instantDose(MobEffect effect,net.minecraft.server.level.ServerLevel level,Entity source,Entity owner,LivingEntity target,int amplifier,
                                   double scale,Operation<Void> original) {
        FlightImpact.instant(source,target,()->original.call(effect,level,source,owner,target,amplifier,scale));
    }
}

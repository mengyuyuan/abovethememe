package com.abovethememe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.abovethememe.core.conceptknife.FlightImpact;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ThrownPotion.class)
public abstract class SplashDoseMixin {
    // Only a completed throw makes the level sound and splash. An intercepted impact can still bounce.
    @org.spongepowered.asm.mixin.injection.Inject(method="onHit",at=@At("TAIL"))
    private void above$recordSplash(net.minecraft.world.phys.HitResult hit,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var bottle=(ThrownPotion)(Object)this;
        if (bottle.isRemoved() && bottle.getType()==net.minecraft.world.entity.EntityType.POTION)
            com.abovethememe.photo.PhotoCues.splash(bottle,hit.getLocation());
    }

    @WrapOperation(method="applySplash",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void above$instantDose(MobEffect effect,Entity source,Entity owner,LivingEntity target,int amplifier,
                                   double scale,Operation<Void> original) {
        FlightImpact.instant(source,target,()->original.call(effect,source,owner,target,amplifier,scale));
    }
}

package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntity.class)
abstract class CombatMixin {
    @Inject(method="hurt",at=@At("HEAD"),cancellable=true)
    private void oob$incoming(DamageSource source,float amount,CallbackInfoReturnable<Boolean> cir) {
        var attack=Platform.EVENT_BUS.fire(new LivingAttackEvent((LivingEntity)(Object)this,source,amount));
        if(attack.isCanceled()) cir.setReturnValue(false);
    }

    @Inject(method="jumpFromGround",at=@At("TAIL"))
    private void oob$jump(CallbackInfo ci) {
        Platform.EVENT_BUS.post(new LivingEvent.LivingJumpEvent((LivingEntity)(Object)this));
    }

    @Inject(method="heal",at=@At("HEAD"),cancellable=true)
    private void oob$heal(float amount,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new LivingHealEvent((LivingEntity)(Object)this,amount))) ci.cancel();
    }

    @WrapMethod(method="knockback")
    private void oob$knockback(double amount,double dx,double dz,Operation<Void> next) {
        var event=Platform.EVENT_BUS.fire(new LivingKnockBackEvent((LivingEntity)(Object)this,amount));
        if(!event.isCanceled()) next.call((double)event.getStrength(),dx,dz);
    }

    @WrapMethod(method="causeFallDamage")
    private boolean oob$fall(float distance,float multiplier,DamageSource source,Operation<Boolean> next) {
        var event=Platform.EVENT_BUS.fire(new LivingFallEvent((LivingEntity)(Object)this,distance,multiplier));
        return !event.isCanceled() && next.call(event.getDistance(),event.getDamageMultiplier(),source);
    }
}

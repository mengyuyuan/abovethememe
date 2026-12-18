package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntity.class)
abstract class BreathingMixin {
    @Inject(method="randomTeleport",at=@At("HEAD"),cancellable=true)
    private void oob$blink(double x,double y,double z,boolean particles,CallbackInfoReturnable<Boolean> cir) {
        if(Platform.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity((LivingEntity)(Object)this,x,y,z))) cir.setReturnValue(false);
    }

    @ModifyExpressionValue(method="baseTick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean oob$water(boolean submerged,@Share("air") LocalRef<LivingBreatheEvent> air) {
        if(!submerged || ((LivingEntity)(Object)this).level().isClientSide) return submerged;
        var event=Platform.EVENT_BUS.fire(new LivingBreatheEvent((LivingEntity)(Object)this,false));
        air.set(event);
        return !event.breathe || !event.refill;
    }

    @ModifyExpressionValue(method="baseTick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;canBreatheUnderwater()Z"))
    private boolean oob$aquatic(boolean value,@Share("air") LocalRef<LivingBreatheEvent> air) {
        return air.get()==null || air.get().consume<=1 ? value : air.get().breathe;
    }

    @ModifyExpressionValue(method="baseTick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;decreaseAirSupply(I)I"))
    private int oob$consume(int value,@Share("air") LocalRef<LivingBreatheEvent> air) {
        return air.get()==null ? value : Math.max(-20,value+1-air.get().consume);
    }
}

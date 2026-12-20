package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntity.class)
abstract class EffectsMixin {
    @ModifyReturnValue(method="canBeAffected",at=@At("RETURN"))
    private boolean oob$applicable(boolean original,MobEffectInstance effect) {
        var event=Platform.EVENT_BUS.fire(new MobEffectEvent.Applicable((LivingEntity)(Object)this,effect));
        return switch(event.getResult()) {
            case DENY -> false;
            case ALLOW -> true;
            default -> original && !event.isCanceled();
        };
    }

    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",at=@At("RETURN"))
    private void oob$applied(MobEffectInstance effect,Entity actor,CallbackInfoReturnable<Boolean> cir) {
        if(cir.getReturnValueZ()) Platform.EVENT_BUS.post(new MobEffectEvent.Added((LivingEntity)(Object)this,effect,actor));
    }
}

package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.fabric.GameVersion;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

@Mixin({LivingEntity.class,Player.class})
abstract class DamageMixin {
    @WrapMethod(method="actuallyHurt")
    private void oob$beforeArmor(DamageSource source,float amount,Operation<Void> next) {
        var victim=(LivingEntity)(Object)this;
        if(!GameVersion.MODERN) {
            var event=Platform.EVENT_BUS.fire(new LivingHurtEvent(victim,source,amount));
            if(!event.isCanceled() && event.getAmount()>0) next.call(source,event.getAmount());
        } else {
            float old=victim.getHealth();
            next.call(source,amount);
            float dealt=old-victim.getHealth();
            if(dealt>0) Platform.EVENT_BUS.post(new LivingDamageEvent.Post(victim,source,dealt));
        }
    }

    // The vanilla implementations both store absorbed damage in slot 4 just before
    // awarding absorption stats. Alter only the amount applied to red hearts.
    @ModifyVariable(method="actuallyHurt",at=@At("STORE"),index=4)
    private float oob$afterArmor(float absorbed,DamageSource source,float amount,
            @Local(argsOnly=true) com.llamalad7.mixinextras.sugar.ref.LocalFloatRef remaining) {
        var event=Platform.EVENT_BUS.fire(new LivingDamageEvent((LivingEntity)(Object)this,source,amount));
        remaining.set(event.isCanceled()?0:event.getAmount());
        return absorbed;
    }
}

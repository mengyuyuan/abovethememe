package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

// ServerPlayer overrides die without delegating to LivingEntity.
@Mixin({LivingEntity.class,ServerPlayer.class})
abstract class DeathMixin {
    @Inject(method="die",at=@At("HEAD"),cancellable=true)
    private void oob$dying(DamageSource source,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new LivingDeathEvent((LivingEntity)(Object)this,source))) ci.cancel();
    }
}

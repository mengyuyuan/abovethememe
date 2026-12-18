package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Impacts;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.HitResult;

@Mixin(FishingHook.class)
abstract class HookImpactMixin {
    @Inject(method="checkCollision",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/projectile/FishingHook;onHit(Lnet/minecraft/world/phys/HitResult;)V"),cancellable=true)
    private void oob$impact(CallbackInfo ci,@Local HitResult hit) {
        if(Impacts.skip((FishingHook)(Object)this,hit)) ci.cancel();
    }
}

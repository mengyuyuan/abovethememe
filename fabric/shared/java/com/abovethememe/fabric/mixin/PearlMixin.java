package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

@Mixin(ThrownEnderpearl.class)
abstract class PearlMixin {
    @Inject(method="onHit",at=@At("HEAD"),cancellable=true)
    private void oob$pearl(CallbackInfo ci,@Share("recoil") LocalRef<EntityTeleportEvent.EnderPearl> recoil) {
        var pearl=(ThrownEnderpearl)(Object)this;
        if(pearl.level().isClientSide || pearl.getOwner()==null) return;
        var event=Platform.EVENT_BUS.fire(new EntityTeleportEvent.EnderPearl(pearl.getOwner(),pearl));
        recoil.set(event);
        if(event.isCanceled()) {
            pearl.discard();
            ci.cancel();
        }
    }

    @WrapOperation(method="onHit",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean oob$recoil(Entity owner,DamageSource source,float damage,Operation<Boolean> next,
            @Share("recoil") LocalRef<EntityTeleportEvent.EnderPearl> recoil) {
        float amount=recoil.get()==null?damage:recoil.get().getAttackDamage();
        return amount>0 && next.call(owner,source,amount);
    }
}

package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.fabric.Impacts;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.HitResult;

@Mixin(AbstractArrow.class)
abstract class ArrowImpactMixin {
    @WrapOperation(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/projectile/AbstractArrow;onHit(Lnet/minecraft/world/phys/HitResult;)V"))
    private void oob$hit(AbstractArrow arrow,HitResult hit,Operation<Void> next,
            @Share("skipped") LocalBooleanRef skipped) {
        skipped.set(Impacts.skip(arrow,hit));
        if(!skipped.get()) next.call(arrow,hit);
    }

    // A skipped hit must not make the piercing loop repeatedly raycast the
    // same target this tick. Do not change the stored level on the arrow.
    @ModifyExpressionValue(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/projectile/AbstractArrow;getPierceLevel()B"))
    private byte oob$continue(byte level,@Share("skipped") LocalBooleanRef skipped) {
        return skipped.get()?(byte)0:level;
    }
}

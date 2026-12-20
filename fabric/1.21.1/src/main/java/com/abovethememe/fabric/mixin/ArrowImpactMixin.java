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
            target="Lnet/minecraft/world/entity/projectile/AbstractArrow;hitTargetOrDeflectSelf(Lnet/minecraft/world/phys/HitResult;)Lnet/minecraft/world/entity/projectile/ProjectileDeflection;"))
    private ProjectileDeflection oob$hit(AbstractArrow arrow,HitResult hit,Operation<ProjectileDeflection> next,
            @Share("skipped") LocalBooleanRef skipped) {
        skipped.set(Impacts.skip(arrow,hit));
        return skipped.get()?ProjectileDeflection.NONE:next.call(arrow,hit);
    }

    // A skipped hit must not make the piercing loop repeatedly raycast the
    // same target this tick. Do not change the stored level on the arrow.
    @ModifyExpressionValue(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/projectile/AbstractArrow;getPierceLevel()B"))
    private byte oob$continue(byte level,@Share("skipped") LocalBooleanRef skipped) {
        return skipped.get()?(byte)0:level;
    }
}

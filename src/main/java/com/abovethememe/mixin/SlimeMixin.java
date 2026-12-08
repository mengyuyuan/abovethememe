package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.monster.Slime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Slime.class)
public abstract class SlimeMixin {

    @WrapOperation(
            method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Slime;getSize()I")
    )
    private int abovethememe$severSlimeSplit(Slime instance, Operation<Integer> original) {
        if (NativeMobMechanicEngine.hasSeveredBio(instance, NativeMobMechanicEngine.BIO_SLIME_SPLIT)) {
            return 1;
        }
        return original.call(instance);
    }
}

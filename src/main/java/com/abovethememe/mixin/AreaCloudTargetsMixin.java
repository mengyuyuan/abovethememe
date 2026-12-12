package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.VanillaAndForgeCloud;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reject protected victims before either regular or instant effects consume cloud radius. */
@Mixin(AreaEffectCloud.class)
public abstract class AreaCloudTargetsMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isAffectedByPotions()Z"))
    private boolean abovethememe$cloudRecipient(LivingEntity target, Operation<Boolean> original) {
        return original.call(target) && VanillaAndForgeCloud.canAffect((AreaEffectCloud)(Object)this, target);
    }
}

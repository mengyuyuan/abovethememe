package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WearableRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PowderSnowBlock.class)
public abstract class RuleSnowMixin {
    @ModifyReturnValue(method = "canEntityWalkOnPowderSnow", at = @At("RETURN"))
    private static boolean abovethememe$snowRule(boolean actual, Entity entity) {
        return actual || entity instanceof LivingEntity wearer && WearableRules.snow(wearer);
    }
}

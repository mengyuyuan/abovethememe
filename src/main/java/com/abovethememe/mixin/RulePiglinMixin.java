package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WearableRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PiglinAi.class)
public abstract class RulePiglinMixin {
    @ModifyReturnValue(method = "isWearingGold", at = @At("RETURN"))
    private static boolean abovethememe$piglinRule(boolean actual, LivingEntity wearer) {
        return actual || WearableRules.piglins(wearer);
    }
}

package com.abovethememe.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RangedAttribute.class)
public abstract class RangedAttributeMixin {

    private static final double ABOVETHEMEME_UNLIMITED_HP_BOUND = 1.0E30D;

    @Shadow
    @Final
    private double minValue;

    @Inject(method = "getMaxValue", at = @At("HEAD"), cancellable = true)
    private void abovethememe$uncapMaxHealthUpperBound(CallbackInfoReturnable<Double> cir) {
        if ((Object) this == Attributes.MAX_HEALTH) {
            cir.setReturnValue(ABOVETHEMEME_UNLIMITED_HP_BOUND);
        }
    }

    @Inject(method = "sanitizeValue", at = @At("HEAD"), cancellable = true)
    private void abovethememe$uncapMaxHealthSanitize(double value, CallbackInfoReturnable<Double> cir) {
        if ((Object) this == Attributes.MAX_HEALTH) {
            if (Double.isNaN(value)) {
                cir.setReturnValue(this.minValue);
            } else {
                cir.setReturnValue(Mth.clamp(value, this.minValue, ABOVETHEMEME_UNLIMITED_HP_BOUND));
            }
        }
    }
}

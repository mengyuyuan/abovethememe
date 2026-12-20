package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.QuillPort;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep vanilla modifier arithmetic. Only lift the upper bound of this particular penned attribute. */
@Mixin(AttributeInstance.class)
abstract class AuthoredAttributeMixin {
    @WrapOperation(method = "calculateValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/Attribute;sanitizeValue(D)D"))
    private double oob$authoredRange(Attribute type, double value, Operation<Double> original) {
        if (type instanceof RangedAttribute range && value > range.getMaxValue() && Double.isFinite(value)) {
            AttributeInstance instance = (AttributeInstance)(Object)this;
            if (instance.getBaseValue() > range.getMaxValue() && QuillPort.written(instance)) {
                return Math.min(value, Float.MAX_VALUE);
            }
        }
        return original.call(type, value);
    }
}

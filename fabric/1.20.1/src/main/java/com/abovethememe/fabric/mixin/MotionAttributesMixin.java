package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.abovethememe.fabric.GameAttributes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LivingEntity.class)
abstract class MotionAttributesMixin {
    @ModifyConstant(method="travel",constant=@Constant(doubleValue=0.08D))
    private double oob$gravity(double original) {
        var self=(LivingEntity)(Object)this;
        var attr=self.getAttribute(GameAttributes.ENTITY_GRAVITY.get());
        return attr==null ? original : attr.getValue();
    }

    @ModifyReturnValue(method="maxUpStep",at=@At("RETURN"))
    private float oob$step(float original) {
        var self=(LivingEntity)(Object)this;
        if (self.getAttributes()==null) return original;
        var attr=self.getAttribute(GameAttributes.STEP_HEIGHT_ADDITION.get());
        return attr==null ? original : Math.max(0,original+(float)attr.getValue());
    }
}

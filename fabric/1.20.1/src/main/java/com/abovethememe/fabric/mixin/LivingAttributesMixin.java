package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.GameAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingAttributesMixin {
    @Inject(method="createLivingAttributes",at=@At("RETURN"))
    private static void oob$defaults(CallbackInfoReturnable<AttributeSupplier.Builder> ci) {
        GameAttributes.add(ci.getReturnValue());
    }
}

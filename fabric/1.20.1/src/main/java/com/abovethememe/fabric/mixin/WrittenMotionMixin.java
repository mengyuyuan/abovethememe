package com.abovethememe.fabric.mixin;

import com.abovethememe.core.authorbrush.WrittenMotion;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class WrittenMotionMixin {
    @Inject(method="createAttributes", at=@At("RETURN"))
    private static void oob$motion(CallbackInfoReturnable<AttributeSupplier.Builder> ci) {
        ci.getReturnValue().add(WrittenMotion.SCALE).add(WrittenMotion.JUMP);
    }
}

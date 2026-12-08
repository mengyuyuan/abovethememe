package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.OobTooltipRenderer;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import org.joml.Vector2i;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DefaultTooltipPositioner.class)
public abstract class DefaultTooltipPositionerMixin {

    @Inject(method = "positionTooltip(IIIIII)Lorg/joml/Vector2ic;", at = @At("RETURN"), cancellable = true)
    private void abovethememe$applyTooltipScrollY(
            int screenWidth, int screenHeight, int mouseX, int mouseY, int tooltipWidth, int tooltipHeight,
            CallbackInfoReturnable<Vector2ic> cir) {
        if (OobTooltipRenderer.hasScrolledOverrideY()) {
            Vector2ic orig = cir.getReturnValue();
            if (orig != null) {
                cir.setReturnValue(new Vector2i(orig.x(), OobTooltipRenderer.consumeScrolledY(orig.y())));
            }
        }
    }
}

package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.OobFancyTooltipFrameRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TooltipRenderUtil.class)
public abstract class TooltipRenderUtilMixin {

    @Inject(method = "renderTooltipBackground(Lnet/minecraft/client/gui/GuiGraphics;IIIIIIIII)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abovethememe$renderOobOrnateTooltipFrame(
            GuiGraphics guiGraphics,
            int x, int y, int width, int height, int z,
            int backgroundTop, int backgroundBottom, int borderTop, int borderBottom,
            CallbackInfo ci) {
        if (OobFancyTooltipFrameRenderer.tryRenderCustomFrame(
                guiGraphics, x, y, width, height, z, backgroundTop, backgroundBottom, borderTop, borderBottom)) {
            ci.cancel();
        }
    }
}

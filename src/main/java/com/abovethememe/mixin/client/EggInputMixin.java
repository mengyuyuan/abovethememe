package com.abovethememe.mixin.client;

import com.abovethememe.client.egg.EggLens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class EggInputMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void above$maskSharedInput(GuiGraphics g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        EggLens.input(g,(EditBox)(Object)this);
    }
}

package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.client.Hud;
import net.minecraft.client.gui.GuiGraphics;
import static com.abovethememe.fabric.VanillaGuiOverlay.*;
import net.minecraft.client.gui.Gui;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Gui.class)
abstract class BarsMixin {

    @Inject(method="renderItemHotbar",at=@At("HEAD"),cancellable=true)
    private void oob$hotbar(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,HOTBAR)) ci.cancel();
    }

    @Inject(method="renderItemHotbar",at=@At("RETURN"))
    private void oob$hotbarDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,HOTBAR);
    }

    @Inject(method="renderCrosshair",at=@At("HEAD"),cancellable=true)
    private void oob$aim(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,CROSSHAIR)) ci.cancel();
    }

    @Inject(method="renderCrosshair",at=@At("RETURN"))
    private void oob$aimDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,CROSSHAIR);
    }

    @Inject(method="renderExperienceBar",at=@At("HEAD"),cancellable=true)
    private void oob$xp(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,EXPERIENCE_BAR)) ci.cancel();
    }

    @Inject(method="renderExperienceBar",at=@At("RETURN"))
    private void oob$xpDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,EXPERIENCE_BAR);
    }

    @Inject(method="renderCameraOverlays",at=@At("HEAD"),cancellable=true)
    private void oob$vignette(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,VIGNETTE)) ci.cancel();
    }

    @Inject(method="renderCameraOverlays",at=@At("RETURN"))
    private void oob$vignetteDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,VIGNETTE);
    }

    @Inject(method="renderFood",at=@At("HEAD"),cancellable=true)
    private void oob$food(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,FOOD_LEVEL)) ci.cancel();
    }

    @Inject(method="renderFood",at=@At("RETURN"))
    private void oob$foodDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,FOOD_LEVEL);
    }

    @Inject(method="renderExperienceLevel",at=@At("HEAD"),cancellable=true)
    private void oob$level(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,EXPERIENCE_BAR)) ci.cancel();
    }

    @Inject(method="renderExperienceLevel",at=@At("RETURN"))
    private void oob$levelDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,EXPERIENCE_BAR);
    }

    @Inject(method="renderOverlayMessage",at=@At("HEAD"),cancellable=true)
    private void oob$message(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,RECORD_OVERLAY)) ci.cancel();
    }

    @Inject(method="renderOverlayMessage",at=@At("RETURN"))
    private void oob$messageDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,RECORD_OVERLAY);
    }

    @Unique private boolean oob$noAir;

    @Inject(method="renderPlayerHealth",at=@At("HEAD"))
    private void oob$meters(GuiGraphics gui,CallbackInfo ci) {
        oob$noAir=Hud.hidden(gui,AIR_LEVEL);
    }

    @WrapWithCondition(method="renderPlayerHealth",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"),
            slice=@Slice(from=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Player;getMaxAirSupply()I")))
    private boolean oob$bubbles(GuiGraphics gui,net.minecraft.resources.ResourceLocation id,int x,int y,int width,int height) {
        return !oob$noAir;
    }
}

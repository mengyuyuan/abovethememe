package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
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

    @Inject(method="renderHotbar",at=@At("HEAD"),cancellable=true)
    private void oob$hotbar(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,HOTBAR)) ci.cancel();
    }

    @Inject(method="renderHotbar",at=@At("RETURN"))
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

    @Inject(method="renderVignette",at=@At("HEAD"),cancellable=true)
    private void oob$vignette(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,VIGNETTE)) ci.cancel();
    }

    @Inject(method="renderVignette",at=@At("RETURN"))
    private void oob$vignetteDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,VIGNETTE);
    }

    @ModifyExpressionValue(method="render",at=@At(value="FIELD",target="Lnet/minecraft/client/gui/Gui;overlayMessageTime:I",ordinal=0))
    private int oob$message(int time,GuiGraphics gui,float tick) {
        return time>0 && Hud.hidden(gui,RECORD_OVERLAY)?0:time;
    }

    @Unique private boolean oob$noAir;
    @Unique private boolean oob$noFood;

    @Inject(method="renderPlayerHealth",at=@At("HEAD"))
    private void oob$meters(GuiGraphics gui,CallbackInfo ci) {
        oob$noAir=Hud.hidden(gui,AIR_LEVEL);
        oob$noFood=Hud.hidden(gui,FOOD_LEVEL);
    }

    @WrapWithCondition(method="renderPlayerHealth",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"),
            slice=@Slice(from=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Player;getFoodData()Lnet/minecraft/world/food/FoodData;",ordinal=1),
                    to=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Player;getMaxAirSupply()I")))
    private boolean oob$hunger(GuiGraphics gui,net.minecraft.resources.ResourceLocation id,int x,int y,int u,int v,int width,int height) {
        return !oob$noFood;
    }

    @WrapWithCondition(method="renderPlayerHealth",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"),
            slice=@Slice(from=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Player;getMaxAirSupply()I")))
    private boolean oob$bubbles(GuiGraphics gui,net.minecraft.resources.ResourceLocation id,int x,int y,int u,int v,int width,int height) {
        return !oob$noAir;
    }
}

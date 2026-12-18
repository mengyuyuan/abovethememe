package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.client.Hud;
import net.minecraft.client.gui.GuiGraphics;
import static com.abovethememe.fabric.VanillaGuiOverlay.*;

@Mixin(net.minecraft.client.gui.components.PlayerTabOverlay.class)
abstract class RosterMixin {

    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void oob$Roster(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        if(Hud.hidden(gui,PLAYER_LIST)) ci.cancel();
    }

    @Inject(method="render",at=@At("RETURN"))
    private void oob$RosterDone(CallbackInfo ci,@Local(argsOnly=true) GuiGraphics gui) {
        Hud.done(gui,PLAYER_LIST);
    }
}

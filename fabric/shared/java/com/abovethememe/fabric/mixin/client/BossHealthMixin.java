package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;

@Mixin(BossHealthOverlay.class)
abstract class BossHealthMixin {
    @Inject(method="drawBar(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/world/BossEvent;)V",at=@At("HEAD"),cancellable=true)
    private void oob$bar(GuiGraphics gui,int x,int y,BossEvent boss,CallbackInfo ci) {
        if(boss instanceof LerpingBossEvent progress && Platform.EVENT_BUS.post(new CustomizeGuiOverlayEvent.BossEventProgress(gui,progress,x,y)))
            ci.cancel();
    }
}

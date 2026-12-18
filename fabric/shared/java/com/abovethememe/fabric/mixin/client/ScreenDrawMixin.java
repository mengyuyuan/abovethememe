package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

@Mixin(Screen.class)
abstract class ScreenDrawMixin {
    @Inject(method="renderWithTooltip",at=@At("HEAD"),cancellable=true)
    private void oob$pre(GuiGraphics gui,int x,int y,float tick,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new ScreenEvent.Render.Pre((Screen)(Object)this,gui,x,y,tick))) ci.cancel();
    }

    @Inject(method="renderWithTooltip",at=@At("RETURN"))
    private void oob$post(GuiGraphics gui,int x,int y,float tick,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new ScreenEvent.Render.Post((Screen)(Object)this,gui,x,y,tick));
    }
}

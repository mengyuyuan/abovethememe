package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Events.PlayerInteractEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

@Mixin(net.minecraft.client.gui.Gui.class)
abstract class ScreenChangeMixin {
    @Shadow private Screen screen;
    @Inject(method="setScreen",at=@At("HEAD"),cancellable=true)
    private void oob$change(Screen next,CallbackInfo ci) {
        if(screen==next) return;
        if(next!=null && Platform.EVENT_BUS.post(new ScreenEvent.Opening(next))) {
            ci.cancel();
            return;
        }
        if(screen!=null) Platform.EVENT_BUS.post(new ScreenEvent.Closing(screen));
    }

}

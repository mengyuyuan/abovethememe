package com.abovethememe.fabric.mixin.client;

import com.abovethememe.client.shader.OceanSubmergePostPass;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class LoadingMixin {
    @Inject(method="setScreen",at=@At("HEAD"),cancellable=true)
    private void above$submerge(Screen screen,CallbackInfo ci) {
        if ((screen instanceof LevelLoadingScreen || screen instanceof ProgressScreen || screen instanceof GenericMessageScreen)
                && OceanSubmergePostPass.shouldSuppressLoadingScreen()) ci.cancel();
    }
}

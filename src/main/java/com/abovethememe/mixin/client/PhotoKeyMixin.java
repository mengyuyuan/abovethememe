package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoView;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;

@Mixin(KeyboardHandler.class)
abstract class PhotoKeyMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void above$playback(long window,int key,int scan,int action,int mods,CallbackInfo ci) {
        if (window==Minecraft.getInstance().getWindow().getWindow() && PhotoView.key(key,action)) ci.cancel();
    }
}

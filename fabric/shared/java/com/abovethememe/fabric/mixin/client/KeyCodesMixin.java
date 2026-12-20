package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.KeyboardHandler;

@Mixin(KeyboardHandler.class)
abstract class KeyCodesMixin {
    @Inject(method="keyPress",at=@At("RETURN"))
    private void oob$key(long window,int key,int sc,int action,int mods,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new InputEvent.Key(key,sc,action));
    }
}

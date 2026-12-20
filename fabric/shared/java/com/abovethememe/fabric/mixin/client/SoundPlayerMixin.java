package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

@Mixin(SoundEngine.class)
abstract class SoundPlayerMixin {
    @WrapMethod(method="play")
    private void oob$sound(SoundInstance sound,Operation<Void> next) {
        var event=Platform.EVENT_BUS.fire(new PlaySoundEvent(sound));
        if(!event.isCanceled() && event.getSound()!=null) next.call(event.getSound());
    }
}

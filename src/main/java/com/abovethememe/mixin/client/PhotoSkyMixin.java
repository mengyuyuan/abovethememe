package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoSky;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No level data writes or weather packets. Only the current studio client sees the recorded sky. */
@Mixin(Level.class)
abstract class PhotoSkyMixin {
    @Inject(method="getDayTime",at=@At("HEAD"),cancellable=true)
    private void above$day(CallbackInfoReturnable<Long> ci) {
        var level=(Level)(Object)this;
        if (level.isClientSide && PhotoSky.active(level)) ci.setReturnValue(PhotoSky.day());
    }
    @Inject(method="getRainLevel",at=@At("HEAD"),cancellable=true)
    private void above$rain(float partial,CallbackInfoReturnable<Float> ci) {
        var level=(Level)(Object)this;
        if (level.isClientSide && PhotoSky.active(level)) ci.setReturnValue(PhotoSky.rain());
    }
    @Inject(method="getThunderLevel",at=@At("HEAD"),cancellable=true)
    private void above$thunder(float partial,CallbackInfoReturnable<Float> ci) {
        var level=(Level)(Object)this;
        if (level.isClientSide && PhotoSky.active(level)) ci.setReturnValue(PhotoSky.thunder());
    }
}

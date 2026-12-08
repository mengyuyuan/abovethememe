package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.monster.Spider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Spider.class)
public abstract class SpiderMixin {

    @Inject(method = "isClimbing()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSpiderClimb(CallbackInfoReturnable<Boolean> cir) {
        if (NativeMobMechanicEngine.hasSeveredBio((Spider) (Object) this, NativeMobMechanicEngine.BIO_WALL_CLIMB)) {
            cir.setReturnValue(false);
        }
    }
}

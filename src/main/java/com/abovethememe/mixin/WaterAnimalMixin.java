package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.animal.WaterAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WaterAnimal.class)
public abstract class WaterAnimalMixin {

    @Inject(method = "handleAirSupply(I)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severAquaticAirRefill(int prevAir, CallbackInfo ci) {
        if (NativeMobMechanicEngine.hasSeveredBio((WaterAnimal) (Object) this, NativeMobMechanicEngine.BIO_AQUATIC)) {
            ci.cancel();
        }
    }

    @Inject(method = "canBreatheUnderwater()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severAquaticCanBreathe(CallbackInfoReturnable<Boolean> cir) {
        if (NativeMobMechanicEngine.hasSeveredBio((WaterAnimal) (Object) this, NativeMobMechanicEngine.BIO_AQUATIC)) {
            cir.setReturnValue(false);
        }
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Shulker.class)
public abstract class ShulkerMixin {

    @Inject(method = "isClosed()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severShulkerShell(CallbackInfoReturnable<Boolean> cir) {
        Shulker self = (Shulker) (Object) this;
        if (NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_SHULKER_SHELL)) {
            cir.setReturnValue(false);
        }
    }
}

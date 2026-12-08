package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobMixin {

    @Inject(method = "isSunBurnTick()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severUndeadSunburn(CallbackInfoReturnable<Boolean> cir) {
        Mob self = (Mob) (Object) this;
        if (NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN)) {
            cir.setReturnValue(false);
        }
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Sheep.class)
public abstract class SheepMixin {

    @WrapOperation(
            method = "ate()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/Sheep;setSheared(Z)V")
    )
    private void abovethememe$severSheepRegrowWool(Sheep instance, boolean sheared, Operation<Void> original) {
        if (!sheared && NativeMobMechanicEngine.hasSeveredBio(instance, NativeMobMechanicEngine.BIO_SHEEP_WOOL)) {
            return;
        }
        original.call(instance, sheared);
    }

    @Inject(method = "readyForShearing()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSheepShearable(CallbackInfoReturnable<Boolean> cir) {
        if (NativeMobMechanicEngine.hasSeveredBio((Sheep) (Object) this, NativeMobMechanicEngine.BIO_SHEEP_WOOL)) {
            cir.setReturnValue(false);
        }
    }
}

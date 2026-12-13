package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioQueries;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Also cover mods which request CuriosCapability.ITEM directly. Do not
 * invalidate the provider because the saved stack still owns its state. */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.common.capability.CurioItemCapability$Provider", remap = false)
public abstract class CurioItemProviderMixin {
    @ModifyReturnValue(method = "getCapability", at = @At("RETURN"), require = 0)
    private java.util.Optional<?> abovethememe$inactive(java.util.Optional<?> capability) {
        return CurioQueries.inactive(capability) ? java.util.Optional.empty() : capability;
    }
}

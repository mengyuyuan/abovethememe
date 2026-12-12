package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioQueries;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraftforge.common.util.LazyOptional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Also cover mods which request CuriosCapability.ITEM directly. Do not
 * invalidate the provider because the saved stack still owns its state. */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.common.capability.CurioItemCapability$Provider", remap = false)
public abstract class CurioItemProviderMixin {
    @ModifyReturnValue(method = "getCapability", at = @At("RETURN"), require = 0)
    private LazyOptional<?> abovethememe$inactive(LazyOptional<?> capability) {
        return CurioQueries.inactive(capability) ? LazyOptional.empty() : capability;
    }
}

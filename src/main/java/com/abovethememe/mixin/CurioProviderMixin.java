package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioQueries;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.Capability;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Curios already attaches this provider to every living entity. Expose the
 * existing empty handler to queries on mobs with borrowed accessories. */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.common.capability.CurioInventoryCapability$Provider", remap = false)
public abstract class CurioProviderMixin {
    @Shadow @Final LivingEntity wearer;

    @ModifyExpressionValue(method = "getCapability", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;isEmpty()Z"), require = 0)
    private boolean abovethememe$borrowedSlots(boolean empty, Capability<?> requested) {
        return empty && !CurioQueries.expose(wearer, requested);
    }
}

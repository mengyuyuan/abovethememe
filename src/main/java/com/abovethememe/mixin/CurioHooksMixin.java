package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioInheritance;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** Curios delegates its public API to these hooks. Its tick compares the current
 * stack to an unmodified copy from the last tick. Leave the old copy visible
 * so Curios itself removes old attributes, slot bonuses and calls onUnequip. */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.mixin.CuriosImplMixinHooks", remap = false)
public abstract class CurioHooksMixin {
    @Inject(method = "getCurio", at = @At("HEAD"), cancellable = true, require = 0)
    private static void abovethememe$inactive(ItemStack stack, CallbackInfoReturnable<LazyOptional<?>> cir) {
        if (CurioInheritance.severed(stack)) cir.setReturnValue(LazyOptional.empty());
    }

    // CurioAttributeModifiers NBT and CurioAttributeModifierEvent bypass getCurio.
    @Inject(method = "getAttributeModifiers", at = @At("HEAD"), cancellable = true, require = 0)
    private static void abovethememe$noModifiers(@Coerce Object context, UUID uuid, ItemStack stack,
                                                 CallbackInfoReturnable<Multimap<?, ?>> cir) {
        if (CurioInheritance.severed(stack)) cir.setReturnValue(HashMultimap.create());
    }
}

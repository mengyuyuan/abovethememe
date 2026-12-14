package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CurioInheritance;
import com.abovethememe.core.conceptknife.CurioQueries;
import com.abovethememe.core.conceptknife.WearableRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "top.theillusivec4.curios.mixin.CuriosUtilMixinHooks", remap = false)
public abstract class CurioUtilityMixin {
    @ModifyReturnValue(method = "canWalkOnPowderSnow", at = @At("RETURN"), require = 0)
    private static boolean abovethememe$snow(boolean actual, LivingEntity owner) {
        return actual || CurioQueries.snow(owner);
    }

    @ModifyReturnValue(method = "canNeutralizePiglins", at = @At("RETURN"), require = 0)
    private static boolean abovethememe$piglins(boolean actual, LivingEntity owner) {
        return actual || CurioQueries.piglins(owner);
    }

    // The freeze check reads tags straight from the physical inventory.
    @ModifyExpressionValue(method = "lambda$isFreezeImmune$6", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/items/IItemHandlerModifiable;getStackInSlot(I)Lnet/minecraft/world/item/ItemStack;"),
            require = 0)
    private static ItemStack abovethememe$freezeItem(ItemStack stack) {
        return CurioInheritance.severed(stack) || WearableRules.disabled(stack,WearableRules.Rule.WARMTH) ? ItemStack.EMPTY : stack;
    }

    @ModifyReturnValue(method = "isFreezeImmune", at = @At("RETURN"), require = 0)
    private static boolean abovethememe$freeze(boolean actual, LivingEntity owner) {
        return actual || CurioQueries.first(owner, stack -> stack.is(ItemTags.FREEZE_IMMUNE_WEARABLES)
                && !WearableRules.disabled(stack,WearableRules.Rule.WARMTH)).isPresent();
    }
}

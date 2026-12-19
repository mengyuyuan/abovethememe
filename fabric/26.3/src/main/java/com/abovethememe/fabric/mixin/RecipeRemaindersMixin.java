package com.abovethememe.fabric.mixin;

import com.abovethememe.core.conceptknife.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.world.inventory.ResultSlot.class)
abstract class RecipeRemaindersMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="lambda$getRemainingItems$0",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/item/crafting/CraftingRecipe;getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/core/NonNullList;"))
    private static net.minecraft.core.NonNullList<ItemStack> above$remainders(CraftingRecipe recipe,CraftingInput input,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.core.NonNullList<ItemStack>> original) {
        return original.call(recipe,RecipeProjection.project(recipe,input));
    }
}

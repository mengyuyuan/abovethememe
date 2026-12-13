package com.abovethememe.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.RecipeProjection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.crafting.CraftingRecipe;

@Mixin(CraftingMenu.class)
public abstract class IngredientCraftMixin {
    @WrapOperation(method="slotChangedCraftingGrid",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack abovethememe$assemble(CraftingRecipe recipe, RecipeInput inputs, net.minecraft.core.HolderLookup.Provider access,
                                                  Operation<ItemStack> original) {
        return original.call(recipe,inputs instanceof CraftingInput grid ? RecipeProjection.project(recipe,grid) : inputs,access);
    }
}

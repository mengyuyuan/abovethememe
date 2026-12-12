package com.abovethememe.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.RecipeProjection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.crafting.CraftingRecipe;

@Mixin(CraftingMenu.class)
public abstract class IngredientCraftMixin {
    @WrapOperation(method="slotChangedCraftingGrid",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/Container;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack abovethememe$assemble(CraftingRecipe recipe, Container inputs, RegistryAccess access,
                                                  Operation<ItemStack> original) {
        return original.call(recipe,inputs instanceof CraftingContainer grid ? RecipeProjection.project(recipe,grid) : inputs,access);
    }
}

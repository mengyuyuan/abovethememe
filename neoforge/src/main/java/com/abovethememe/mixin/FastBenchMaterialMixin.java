package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.IngredientPower;
import com.abovethememe.core.conceptknife.MaterialRecipe;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** A cached native crafting recipe must be re-resolved after a player swaps in an imprint. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.fastbench.util.FastBenchUtil", remap = false)
public abstract class FastBenchMaterialMixin {
    @WrapOperation(method = "slotChangedCraftingGrid", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;matches(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Z"))
    private static boolean above$cached(CraftingRecipe recipe, RecipeInput input, Level level, Operation<Boolean> original) {
        if (!(recipe instanceof MaterialRecipe) && input instanceof CraftingInput grid && IngredientPower.changed(grid))
            return false;
        return original.call(recipe, input, level);
    }
}

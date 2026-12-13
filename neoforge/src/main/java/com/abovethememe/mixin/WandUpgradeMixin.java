package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WandUpgradeRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The native custom recipe tests IWandUpgrade directly, without an Ingredient. */
@Pseudo
@Mixin(targets = "thetadev.constructionwand.crafting.RecipeWandUpgrade", remap = false)
public abstract class WandUpgradeMixin {
    @ModifyVariable(method = {
            "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z",
            "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"
    }, at = @At("HEAD"), argsOnly = true, require = 0)
    private CraftingInput abovethememe$wandParts(CraftingInput grid) {
        return WandUpgradeRecipe.project(grid);
    }
}

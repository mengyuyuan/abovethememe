package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WandUpgradeRecipe;
import net.minecraft.world.inventory.CraftingContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The native custom recipe tests IWandUpgrade directly, without an Ingredient. */
@Pseudo
@Mixin(targets = "thetadev.constructionwand.crafting.RecipeWandUpgrade", remap = false)
public abstract class WandUpgradeMixin {
    @ModifyVariable(method = {
            "matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z",
            "assemble(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;"
    }, at = @At("HEAD"), argsOnly = true, require = 0)
    private CraftingContainer abovethememe$wandParts(CraftingContainer grid) {
        return WandUpgradeRecipe.project(grid);
    }
}

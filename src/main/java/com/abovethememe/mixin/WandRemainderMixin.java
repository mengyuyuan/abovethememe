package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WandUpgradeRecipe;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Only this recipe consumes an installed core while returning its physical carrier. */
@Pseudo
@Mixin(targets = "thetadev.constructionwand.crafting.RecipeWandUpgrade", remap = false)
public abstract class WandRemainderMixin extends CustomRecipe {
    protected WandRemainderMixin(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer grid) {
        var projected = WandUpgradeRecipe.project(grid);
        var remaining = super.getRemainingItems(projected);
        if (projected != grid) WandUpgradeRecipe.returnCarriers(grid, projected, remaining);
        return remaining;
    }
}

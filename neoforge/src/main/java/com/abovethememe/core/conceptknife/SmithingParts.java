package com.abovethememe.core.conceptknife;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** Only the template slot participates. Base tags, trims and the actual result belong to the recipe. */
public final class SmithingParts {
    private SmithingParts() {}

    public static ItemStack template(ItemStack host) {
        return UpgradePart.effective(host);
    }

    public static Container inputs(Container grid) {
        if (grid.getContainerSize()<3) return grid;
        var first=grid.getItem(0);
        var template=template(first);
        if (template==first) return grid;
        return new SimpleContainer(template,grid.getItem(1).copy(),grid.getItem(2).copy());
    }
    public static net.minecraft.world.item.crafting.RecipeInput inputs(net.minecraft.world.item.crafting.RecipeInput grid) {
        if (!(grid instanceof net.minecraft.world.item.crafting.SmithingRecipeInput input)) return grid;
        var selected=template(input.template());
        if (selected==input.template()) return grid;
        return new net.minecraft.world.item.crafting.SmithingRecipeInput(selected,input.base().copy(),input.addition().copy());
    }
}

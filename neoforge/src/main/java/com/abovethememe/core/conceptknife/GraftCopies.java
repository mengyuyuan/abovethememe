package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.nbt.Tag;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Native duplication copies whole tags. A severable attachment belongs to just one physical input. */
public final class GraftCopies {
    private GraftCopies() {}

    public static boolean attached(ItemStack stack) {
        return StackData.hasTag(stack) && (ConceptItemGrafting.hasAnyGraft(stack) || ConceptBladeAttachment.isAttached(stack));
    }

    public static boolean attached(RecipeInput grid) {
        for (int slot=0;slot<grid.size();slot++) {
            if (attached(grid.getItem(slot))) return true;
        }
        return false;
    }

    /** The patterned flag returns via getRemainingItems. Only transfer its design to the blank. */
    public static ItemStack print(RecipeInput grid,ItemStack result) {
        if (result.isEmpty() || !attached(grid)) return result;
        var design = result.get(net.minecraft.core.component.DataComponents.BANNER_PATTERNS);
        if (design == null || design.layers().isEmpty()) return ItemStack.EMPTY;
        for (int slot=0;slot<grid.size();slot++) {
            var blank=grid.getItem(slot);
            if (!(blank.getItem() instanceof BannerItem) || blank.getOrDefault(net.minecraft.core.component.DataComponents.BANNER_PATTERNS,net.minecraft.world.level.block.entity.BannerPatternLayers.EMPTY).layers().size()!=0) continue;
            var copy=blank.copyWithCount(1);
            copy.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS, design);
            if (StackData.hasCustomHoverName(result) && !StackData.hasCustomHoverName(copy)) StackData.setHoverName(copy, result.getHoverName().copy());
            return copy;
        }
        return ItemStack.EMPTY;
    }
}

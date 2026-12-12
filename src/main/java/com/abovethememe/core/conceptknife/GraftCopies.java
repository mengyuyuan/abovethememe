package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Native duplication copies whole tags. A severable attachment belongs to just one physical input. */
public final class GraftCopies {
    private GraftCopies() {}

    public static boolean attached(ItemStack stack) {
        return stack.hasTag() && (ConceptItemGrafting.hasAnyGraft(stack) || ConceptBladeAttachment.isAttached(stack));
    }

    public static boolean attached(Container grid) {
        for (int slot=0;slot<grid.getContainerSize();slot++) {
            if (attached(grid.getItem(slot))) return true;
        }
        return false;
    }

    /** The patterned flag returns via getRemainingItems. Only transfer its design to the blank. */
    public static ItemStack print(Container grid,ItemStack result) {
        if (result.isEmpty() || !attached(grid)) return result;
        var design=BlockItem.getBlockEntityData(result);
        if (design==null || !design.contains("Patterns",Tag.TAG_LIST)) return ItemStack.EMPTY;
        for (int slot=0;slot<grid.getContainerSize();slot++) {
            var blank=grid.getItem(slot);
            if (!(blank.getItem() instanceof BannerItem) || BannerBlockEntity.getPatternCount(blank)!=0) continue;
            var copy=blank.copyWithCount(1);
            var data=copy.getOrCreateTagElement("BlockEntityTag");
            data.put("Patterns",design.getList("Patterns",Tag.TAG_COMPOUND).copy());
            BlockItem.setBlockEntityData(copy,BlockEntityType.BANNER,data);
            if (result.hasCustomHoverName() && !copy.hasCustomHoverName()) copy.setHoverName(result.getHoverName().copy());
            return copy;
        }
        return ItemStack.EMPTY;
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

final class BrewRecipe {
    private BrewRecipe() {}

    static boolean valid(BrewingStandBlockEntity be) {
        var ingredient=be.getItem(3);
        if (ingredient.isEmpty()) return false;
        for (int i=0;i<3;i++) if (!be.getItem(i).isEmpty()
                && !net.minecraftforge.common.brewing.BrewingRecipeRegistry.getOutput(be.getItem(i),ingredient).isEmpty()) return true;
        return false;
    }

    // Store only a matching template on the server. No code reconstructs
    // items from this data. The ingredient stack size may vary across stands.
    static CompoundTag inputs(BrewingStandBlockEntity be) {
        var tag=new CompoundTag();
        for (int i=0;i<4;i++) {
            var item=be.getItem(i);
            if (item.isEmpty()) continue;
            var normalized=i==3 ? item.copyWithCount(1) : item;
            tag.put("s"+i,normalized.save(new CompoundTag()));
        }
        return tag;
    }

    static boolean matches(BrewingStandBlockEntity be,CompoundTag batch) {
        var expected=batch.getCompound("Recipe");
        var actual=inputs(be);
        if (expected.equals(actual)) return true;
        if (!expected.getCompound("s3").equals(actual.getCompound("s3"))) return false;
        // Left/centre/right are interchangeable, but bottle count and components matter.
        var bottles=new java.util.ArrayList<CompoundTag>(3);
        for (int i=0;i<3;i++) bottles.add(expected.getCompound("s"+i));
        for (int i=0;i<3;i++) if (!bottles.remove(actual.getCompound("s"+i))) return false;
        return true;
    }
}

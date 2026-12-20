package com.abovethememe.fabric;

import net.minecraft.world.item.ItemStack;

public final class StackAccess {
    public static void copy(ItemStack into, ItemStack from) {
        into.setCount(from.getCount());
        into.setTag(from.hasTag()?from.getTag().copy():null);
    }
    public static Runnable snapshot(net.minecraft.world.level.block.entity.BlockEntity be) {
        var level=be.getLevel();
        var pos=be.getBlockPos();
        var data=be.saveWithFullMetadata();
        return () -> {
            var target=level.getBlockEntity(pos);
            if (target!=null && target.getType()==be.getType()) {
                target.load(data);
                target.setChanged();
            }
        };
    }
}

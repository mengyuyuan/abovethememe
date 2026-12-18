package com.abovethememe.fabric;

import net.minecraft.world.item.ItemStack;

public final class StackAccess {
    public static void copy(ItemStack into,ItemStack from) {
        into.setCount(from.getCount());
        into.components.restorePatch(from.getComponentsPatch());
    }
    public static Runnable snapshot(net.minecraft.world.level.block.entity.BlockEntity be) {
        var level=be.getLevel();
        var pos=be.getBlockPos();
        var data=be.saveWithFullMetadata(level.registryAccess());
        return () -> {
            var target=level.getBlockEntity(pos);
            if (target!=null && target.getType()==be.getType()) {
                target.loadWithComponents(data,level.registryAccess());
                target.setChanged();
            }
        };
    }
}

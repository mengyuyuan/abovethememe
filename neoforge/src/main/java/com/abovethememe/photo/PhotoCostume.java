package com.abovethememe.photo;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.*;

final class PhotoCostume {
    static void capture(ItemStack item,CompoundTag out) {
        var model=item.get(DataComponents.CUSTOM_MODEL_DATA);
        if (model!=null) out.putInt("Model",model.value());
        var dye=item.get(DataComponents.DYED_COLOR);
        if (dye!=null) out.putInt("Dye",dye.rgb()&0xffffff);
    }
    static void copy(CompoundTag from,CompoundTag out) {}
    static void apply(ItemStack item,CompoundTag n) {
        if (n.contains("Model",3)) item.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(n.getInt("Model")));
        if (n.contains("Dye",3)) item.set(DataComponents.DYED_COLOR,new DyedItemColor(n.getInt("Dye")&0xffffff,false));
        if (n.getBoolean("Shine")) item.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
    }
}

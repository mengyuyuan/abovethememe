package com.abovethememe.fabric;

import net.minecraft.world.item.ItemStack;

public interface IItemHandler {
    int getSlots();
    ItemStack getStackInSlot(int slot);
    ItemStack insertItem(int slot,ItemStack stack,boolean simulate);
    ItemStack extractItem(int slot,int count,boolean simulate);
}

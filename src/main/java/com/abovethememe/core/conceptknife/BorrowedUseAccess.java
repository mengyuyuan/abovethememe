package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Swap the item seen by getUseItem without firing extra Forge start/stop notifications. */
public interface BorrowedUseAccess {
    void abovethememe$useStack(ItemStack stack);
    void abovethememe$channel(ItemStack stack, int remaining);
    void abovethememe$advanceChannel();

    static void substitute(LivingEntity user, ItemStack expected, ItemStack substitute) {
        if (user.getUseItem() == expected) ((BorrowedUseAccess) user).abovethememe$useStack(substitute);
    }
}

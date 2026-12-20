package com.abovethememe.fabric;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Native item behaviour which belongs to the stack, including borrowed actions. */
public interface ItemActions {
    default boolean onLeftClickEntity(ItemStack stack,Player player,Entity target) { return false; }
    default boolean onEntitySwing(ItemStack stack,LivingEntity user) { return false; }
    default boolean onDroppedByPlayer(ItemStack stack,Player player) { return true; }
    default boolean onEntityItemUpdate(ItemStack stack,ItemEntity item) { return false; }
    default void onDestroyed(ItemEntity item,DamageSource source) {}
    static boolean left(ItemStack stack,Player user,Entity target) {
        return stack.getItem() instanceof ItemActions item && item.onLeftClickEntity(stack,user,target);
    }
}

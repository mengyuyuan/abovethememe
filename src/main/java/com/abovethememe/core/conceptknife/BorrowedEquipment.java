package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** Present one virtual stack to its own callbacks. Neither a slot swap nor an
 * equipment change is observable after return, even on replacement or failure. */
public final class BorrowedEquipment implements AutoCloseable {
    private static final ThreadLocal<BorrowedEquipment> ACTIVE = new ThreadLocal<>();
    private final BorrowedEquipment previous;
    private final LivingEntity actor;
    private final int index;
    private ItemStack item;

    private BorrowedEquipment(LivingEntity owner, int flatSlot, ItemStack proxy) {
        this.previous = ACTIVE.get();
        this.actor = owner;
        this.index = flatSlot;
        this.item = proxy;
        ACTIVE.set(this);
    }

    public static BorrowedEquipment open(LivingEntity owner, int flatSlot, ItemStack proxy) {
        return new BorrowedEquipment(owner,flatSlot,proxy);
    }

    public static int index(LivingEntity owner, EquipmentSlot slot) {
        if (slot == EquipmentSlot.OFFHAND) return 40;
        if (slot == EquipmentSlot.MAINHAND) return owner instanceof Player p ? p.getInventory().selected : 0;
        return 36 + slot.getIndex();
    }

    public static @Nullable BorrowedEquipment current(LivingEntity owner, int index) {
        var current = ACTIVE.get();
        return current != null && current.actor == owner && current.index == index ? current : null;
    }

    public static @Nullable BorrowedEquipment current(LivingEntity owner, EquipmentSlot slot) {
        var current = ACTIVE.get();
        return current != null && current.actor == owner && current.index == index(owner,slot) ? current : null;
    }

    public static boolean clientCallback() {
        var scope = ACTIVE.get();
        return scope != null && scope.actor.level().isClientSide;
    }

    public ItemStack result() { return item; }

    public void replace(ItemStack replacement) { item = replacement; }

    public ItemStack remove(int count) {
        if (count <= 0) return ItemStack.EMPTY;
        if (count < item.getCount()) return item.split(count);
        var removed = item;
        item = ItemStack.EMPTY;
        return removed;
    }

    @Override public void close() {
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
    }
}

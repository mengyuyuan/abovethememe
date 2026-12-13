package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Execute one real source tick, exposing the proxy only to its own callbacks.
 * Slot is the flat Inventory index (36..39 for armor, 40 for offhand). */
public final class ItemGraftTick {
    private ItemGraftTick() {}

    public static ItemStack run(Level level, LivingEntity user, ItemStack proxy, int slot, boolean selected) {
        if (proxy.isEmpty()) return proxy;
        if (!(user instanceof Player player)) {
            try (var scope = BorrowedEquipment.open(user,slot,proxy)) {
                proxy.inventoryTick(level,user,slot,selected);
                return scope.result();
            }
        }
        var source = proxy.getItem();
        int selectedSlot = player.getInventory().selected;
        boolean worn = slot >= 36 && slot < 40;
        if (ItemCallbacks.armor(source) && (worn || selected || slot == 40)) {
            var part = player.getEquipmentSlotForItem(proxy);
            int armor = part.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                    ? BorrowedEquipment.index(user,part) : worn ? slot : 38;
            // NeoForge ticks worn stacks via inventoryTick too. Dispatch exactly once.
            return forgeTick(level,player,proxy,armor,selectedSlot);
        }
        return forgeTick(level,player,proxy,slot,selectedSlot);
    }

    private static ItemStack forgeTick(Level level, Player player, ItemStack proxy, int slot, int selectedSlot) {
        try (var scope = BorrowedEquipment.open(player,slot,proxy)) {
            proxy.inventoryTick(level,player,slot,slot==selectedSlot);
            return scope.result();
        }
    }
}

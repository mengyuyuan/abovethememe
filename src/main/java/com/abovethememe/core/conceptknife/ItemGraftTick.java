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
            var part = Mob.getEquipmentSlotForItem(proxy);
            int armor = part.getType() == EquipmentSlot.Type.ARMOR
                    ? BorrowedEquipment.index(user,part) : worn ? slot : 38;
            // A custom Forge override owns the full dispatch, including any call to super.
            // The standard Forge implementation calls onArmorTick before inventoryTick.
            if (armor == slot || ItemCallbacks.forgeInventory(source))
                return forgeTick(level,player,proxy,armor,selectedSlot);
            try (var scope = BorrowedEquipment.open(user,armor,proxy)) {
                proxy.onArmorTick(level,player);
                proxy = scope.result();
            }
            if (proxy.isEmpty() || !proxy.is(source) || !ItemCallbacks.vanillaInventory(source)) return proxy;
            // Keep the actual host's inventory index and selected flag for the second callback.
            try (var scope = BorrowedEquipment.open(user,slot,proxy)) {
                proxy.inventoryTick(level,user,worn ? slot - 36 : slot == 40 ? 0 : slot,selected);
                return scope.result();
            }
        }
        return forgeTick(level,player,proxy,slot,selectedSlot);
    }

    private static ItemStack forgeTick(Level level, Player player, ItemStack proxy, int slot, int selectedSlot) {
        try (var scope = BorrowedEquipment.open(player,slot,proxy)) {
            proxy.onInventoryTick(level,player,slot,selectedSlot);
            return scope.result();
        }
    }
}

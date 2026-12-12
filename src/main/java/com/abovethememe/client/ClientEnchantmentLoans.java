package com.abovethememe.client;

import com.abovethememe.core.conceptknife.EquipmentLoans;
import com.abovethememe.network.EnchantmentLoanPacket;
import net.minecraft.client.Minecraft;

public final class ClientEnchantmentLoans {
    private ClientEnchantmentLoans() {}

    public static void receive(com.abovethememe.network.BorrowedItemsPacket msg) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getId() == msg.playerId()
                && player.level().dimension().location().equals(msg.dimension()))
            com.abovethememe.core.conceptknife.BorrowedItemCallbacks.receive(player,msg.items());
    }

    public static void receive(com.abovethememe.network.BorrowedFlightPacket msg) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.dimension().location().equals(msg.dimension())
                && level.getEntity(msg.id()) instanceof net.minecraft.world.entity.LivingEntity entity
                && entity.getUUID().equals(msg.uuid()))
            com.abovethememe.core.conceptknife.FlightInheritance.receive(entity,msg.wings());
    }

    public static void receive(EnchantmentLoanPacket msg) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getId() == msg.playerId()
                && player.level().dimension().location().equals(msg.dimension()))
            EquipmentLoans.receive(player,msg.enchantments());
    }
}

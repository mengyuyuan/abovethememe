package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Only the local player's current effective enchantments for prediction, never a grant request. */
public record EnchantmentLoanPacket(int playerId, ResourceLocation dimension, Map<Enchantment,Integer> enchantments) {
    private static final int MAX_ENTRIES = 256;

    public EnchantmentLoanPacket {
        enchantments = Map.copyOf(enchantments);
    }

    public static void encode(EnchantmentLoanPacket msg, FriendlyByteBuf out) {
        out.writeVarInt(msg.playerId);
        out.writeResourceLocation(msg.dimension);
        out.writeVarInt(Math.min(MAX_ENTRIES,msg.enchantments.size()));
        int count = 0;
        for (var entry : msg.enchantments.entrySet()) {
            if (++count > MAX_ENTRIES) break;
            out.writeResourceLocation(ForgeRegistries.ENCHANTMENTS.getKey(entry.getKey()));
            out.writeVarInt(entry.getValue());
        }
    }

    public static EnchantmentLoanPacket decode(FriendlyByteBuf in) {
        int id = in.readVarInt();
        var dimension = in.readResourceLocation();
        int count = in.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) throw new IllegalArgumentException("Invalid enchantment count");
        Map<Enchantment,Integer> entries = new LinkedHashMap<>();
        for (int i=0; i<count; i++) {
            var enchantment = ForgeRegistries.ENCHANTMENTS.getValue(in.readResourceLocation());
            int level = in.readVarInt();
            if (enchantment != null && level > 0 && level <= 255) entries.merge(enchantment,level,Math::max);
        }
        return new EnchantmentLoanPacket(id,dimension,entries);
    }

    public static void handle(EnchantmentLoanPacket msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT)
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.abovethememe.client.ClientEnchantmentLoans.receive(msg)));
        context.setPacketHandled(true);
    }
}

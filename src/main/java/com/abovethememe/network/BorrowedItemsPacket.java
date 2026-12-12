package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The share tag is what the same physical item would expose in the player's own inventory. */
public record BorrowedItemsPacket(int playerId, ResourceLocation dimension, List<ItemStack> items) {
    private static final int MAX = 8 + 2 * 64 + 32;

    public static void encode(BorrowedItemsPacket packet, FriendlyByteBuf out) {
        out.writeVarInt(packet.playerId);
        out.writeResourceLocation(packet.dimension);
        int marker = out.writerIndex();
        out.writeShort(0);
        int count = 0;
        for (ItemStack stack : packet.items) {
            if (count>=MAX) break;
            int start = out.writerIndex();
            out.writeItem(stack);
            if (out.writerIndex()-marker>1024*1024) {
                out.writerIndex(start);
                continue;
            }
            count++;
        }
        out.setShort(marker,count);
    }

    public static BorrowedItemsPacket decode(FriendlyByteBuf in) {
        int id = in.readVarInt();
        var dimension = in.readResourceLocation();
        int count = in.readUnsignedShort();
        if (count>MAX) throw new IllegalArgumentException("Invalid callback list");
        var items = new ArrayList<ItemStack>(count);
        for (int i=0; i<count; ++i) items.add(in.readItem());
        return new BorrowedItemsPacket(id,dimension,List.copyOf(items));
    }

    public static void handle(BorrowedItemsPacket msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection()==NetworkDirection.PLAY_TO_CLIENT)
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.abovethememe.client.ClientEnchantmentLoans.receive(msg)));
        context.setPacketHandled(true);
    }
}

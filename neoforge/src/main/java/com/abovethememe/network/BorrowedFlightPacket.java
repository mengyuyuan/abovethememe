package com.abovethememe.network;

import com.abovethememe.port.*;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;

import java.util.UUID;
import java.util.function.Supplier;

/** Send the public equipment view, never a paper, host inventory or server binding. */
public record BorrowedFlightPacket(int id, UUID uuid, ResourceLocation dimension, ItemStack wings) {
    public BorrowedFlightPacket(LivingEntity owner, ItemStack wings) {
        this(owner.getId(),owner.getUUID(),owner.level().dimension().location(),wings);
    }

    public static void encode(BorrowedFlightPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.id);
        buf.writeUUID(msg.uuid);
        buf.writeResourceLocation(msg.dimension);
        StackData.write(buf, msg.wings);
    }

    public static BorrowedFlightPacket decode(FriendlyByteBuf buf) {
        return new BorrowedFlightPacket(buf.readVarInt(),buf.readUUID(),buf.readResourceLocation(),StackData.read(buf));
    }

    public static void handle(BorrowedFlightPacket msg, Supplier<Channel.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection()==Channel.PLAY_TO_CLIENT)
            context.enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.abovethememe.client.ClientEnchantmentLoans.receive(msg)));

    }
}

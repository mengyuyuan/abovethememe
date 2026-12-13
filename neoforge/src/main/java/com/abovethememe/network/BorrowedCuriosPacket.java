package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.CurioApiBridge;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** A tracking snapshot of the visible accessories. No server slot, capability or paper is transferred. */
public record BorrowedCuriosPacket(int id, UUID uuid, ResourceLocation dimension, List<Entry> entries) {
    public record Entry(String identifier, int index, ItemStack stack) {
        private boolean matches(Entry other) {
            return index == other.index && identifier.equals(other.identifier) && ItemStack.matches(stack, other.stack);
        }
    }

    public BorrowedCuriosPacket(LivingEntity owner, List<Object> results) {
        this(owner.getId(), owner.getUUID(), owner.level().dimension().location(), snapshot(results));
    }

    private static List<Entry> snapshot(List<Object> results) {
        if (results.isEmpty()) return List.of();
        var entries = new ArrayList<Entry>(results.size());
        for (var result : results) {
            var stack = CurioApiBridge.stack(result);
            if (!stack.isEmpty()) {
                entries.add(new Entry(CurioApiBridge.identifier(result), CurioApiBridge.index(result), stack.copy()));
            }
        }
        return List.copyOf(entries);
    }

    public boolean matches(BorrowedCuriosPacket other) {
        if (other == null || id != other.id || !uuid.equals(other.uuid) || !dimension.equals(other.dimension)
                || entries.size() != other.entries.size()) return false;
        for (int i = 0; i < entries.size(); i++) {
            if (!entries.get(i).matches(other.entries.get(i))) return false;
        }
        return true;
    }

    public static void encode(BorrowedCuriosPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.id);
        buf.writeUUID(msg.uuid);
        buf.writeResourceLocation(msg.dimension);
        buf.writeCollection(msg.entries, (out, entry) -> {
            out.writeUtf(entry.identifier);
            out.writeVarInt(entry.index);
            StackData.write(out, entry.stack);
        });
    }

    public static BorrowedCuriosPacket decode(FriendlyByteBuf buf) {
        return new BorrowedCuriosPacket(buf.readVarInt(), buf.readUUID(), buf.readResourceLocation(),
                buf.readList(in -> new Entry(in.readUtf(), in.readVarInt(), StackData.read(in))));
    }

    public static void handle(BorrowedCuriosPacket msg, Supplier<Channel.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection() == Channel.PLAY_TO_CLIENT) {
            context.enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.abovethememe.client.render.BorrowedCurioLayers.receive(msg)));
        }

    }
}

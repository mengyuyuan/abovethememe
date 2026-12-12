package com.abovethememe.network;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Immutable four-slot appearance. Never serialize arbitrary stack NBT, capabilities or paper data. */
public final class BorrowedArmorPacket {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final int id;
    private final UUID uuid;
    private final ResourceLocation dimension;
    private final Piece[] pieces;

    private record Piece(ArmorItem item, int color, ResourceLocation material, ResourceLocation pattern) {
        static Piece copy(ItemStack stack, EquipmentSlot slot) {
            if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armor)
                    || armor.getEquipmentSlot() != slot) return null;
            var display = stack.getTagElement("display");
            int color = display != null && display.contains("color", Tag.TAG_ANY_NUMERIC)
                    ? display.getInt("color") & 0xFFFFFF : -1;
            var trim = stack.getTagElement("Trim");
            var material = trim == null ? null : ResourceLocation.tryParse(trim.getString("material"));
            var pattern = trim == null ? null : ResourceLocation.tryParse(trim.getString("pattern"));
            return material != null && pattern != null ? new Piece(armor, color, material, pattern)
                    : new Piece(armor, color, null, null);
        }

        ItemStack stack() {
            var stack = new ItemStack(item);
            if (color >= 0) stack.getOrCreateTagElement("display").putInt("color", color);
            if (material != null) {
                var trim = stack.getOrCreateTagElement("Trim");
                trim.putString("material", material.toString());
                trim.putString("pattern", pattern.toString());
            }
            return stack;
        }
    }

    private BorrowedArmorPacket(int id, UUID uuid, ResourceLocation dimension) {
        this.id = id;
        this.uuid = uuid;
        this.dimension = dimension;
        this.pieces = new Piece[SLOTS.length];
    }

    public BorrowedArmorPacket(LivingEntity owner, List<ItemStack> armor) {
        this(owner.getId(), owner.getUUID(), owner.level().dimension().location());
        for (int i = 0; i < SLOTS.length && i < armor.size(); i++) pieces[i] = Piece.copy(armor.get(i), SLOTS[i]);
    }

    public int id() { return id; }
    public UUID uuid() { return uuid; }
    public ResourceLocation dimension() { return dimension; }

    public List<ItemStack> armor() {
        return java.util.Arrays.stream(pieces).map(p -> p == null ? ItemStack.EMPTY : p.stack()).toList();
    }

    public boolean empty() {
        for (var piece : pieces) if (piece != null) return false;
        return true;
    }

    public boolean matches(BorrowedArmorPacket other) {
        return other != null && id == other.id && uuid.equals(other.uuid) && dimension.equals(other.dimension)
                && java.util.Arrays.equals(pieces, other.pieces);
    }

    public static void encode(BorrowedArmorPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.id);
        buf.writeUUID(msg.uuid);
        buf.writeResourceLocation(msg.dimension);
        // Fixed slots preserve holes and avoid any packet-controlled collection size.
        for (var piece : msg.pieces) {
            buf.writeBoolean(piece != null);
            if (piece == null) continue;
            buf.writeId(BuiltInRegistries.ITEM, piece.item);
            buf.writeInt(piece.color);
            buf.writeBoolean(piece.material != null);
            if (piece.material != null) {
                buf.writeResourceLocation(piece.material);
                buf.writeResourceLocation(piece.pattern);
            }
        }
    }

    public static BorrowedArmorPacket decode(FriendlyByteBuf buf) {
        var msg = new BorrowedArmorPacket(buf.readVarInt(), buf.readUUID(), buf.readResourceLocation());
        for (int i = 0; i < SLOTS.length; i++) {
            if (!buf.readBoolean()) continue;
            if (!(buf.readById(BuiltInRegistries.ITEM) instanceof ArmorItem item) || item.getEquipmentSlot() != SLOTS[i])
                throw new DecoderException("Invalid borrowed armor slot " + i);
            int color = buf.readInt();
            if (color < -1 || color > 0xFFFFFF) throw new DecoderException("Invalid armor dye");
            msg.pieces[i] = buf.readBoolean()
                    ? new Piece(item, color, buf.readResourceLocation(), buf.readResourceLocation())
                    : new Piece(item, color, null, null);
        }
        return msg;
    }

    public static void handle(BorrowedArmorPacket msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.abovethememe.client.render.BorrowedArmorLayers.receive(msg)));
        }
        context.setPacketHandled(true);
    }
}

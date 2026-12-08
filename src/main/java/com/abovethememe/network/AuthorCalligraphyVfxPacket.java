package com.abovethememe.network;

import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Broadcasts Author's Brush mid-air calligraphy phases & 3D spell VFX to nearby clients:
 * PHASE_WRITING (0), PHASE_BANISH_RIFT (1), PHASE_FALLING_MOUNTAIN (2), PHASE_MOUNTAIN_IMPACT (3).
 */
public record AuthorCalligraphyVfxPacket(
        int phase,
        int spellOrdinal,
        UUID casterUuid,
        int targetEntityId,
        double x,
        double y,
        double z,
        float lookX,
        float lookY,
        float lookZ,
        int durationTicks,
        long seed
) {
    public static final int PHASE_WRITING = 0;
    public static final int PHASE_BANISH_RIFT = 1;
    public static final int PHASE_FALLING_MOUNTAIN = 2;
    public static final int PHASE_MOUNTAIN_IMPACT = 3;
    public static final int PHASE_BANISH_IMPLODE = 4;

    public static void encode(AuthorCalligraphyVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.phase);
        buf.writeVarInt(msg.spellOrdinal);
        buf.writeUUID(msg.casterUuid);
        buf.writeInt(msg.targetEntityId);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.lookX);
        buf.writeFloat(msg.lookY);
        buf.writeFloat(msg.lookZ);
        buf.writeVarInt(msg.durationTicks);
        buf.writeLong(msg.seed);
    }

    public static AuthorCalligraphyVfxPacket decode(FriendlyByteBuf buf) {
        return new AuthorCalligraphyVfxPacket(
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readUUID(),
                buf.readInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readLong()
        );
    }

    public static void handle(AuthorCalligraphyVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AuthorCalligraphyRenderer.handlePacket(msg)));
        ctx.get().setPacketHandled(true);
    }
}

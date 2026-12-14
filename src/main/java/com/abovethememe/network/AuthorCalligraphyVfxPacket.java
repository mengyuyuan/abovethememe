package com.abovethememe.network;

import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import com.abovethememe.client.vfx.CalligraphyElementalVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Broadcasts Author's Brush mid-air calligraphy phases & 3D spell VFX to nearby clients.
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
        long seed,
        String customText
) {
    public static final int PHASE_WRITING = 0;
    public static final int PHASE_BANISH_RIFT = 1;
    public static final int PHASE_FALLING_MOUNTAIN = 2;
    public static final int PHASE_MOUNTAIN_IMPACT = 3;
    public static final int PHASE_BANISH_IMPLODE = 4;

    public static final int PHASE_OFFHAND_WRITING = 5;

    public boolean isWriting() {
        return phase == PHASE_WRITING || phase == PHASE_OFFHAND_WRITING;
    }

    public static final int PHASE_WATER_SUBMERGE = 10;
    public static final int PHASE_WIND_FLAY = 11;
    public static final int PHASE_FIRE_ASH = 12;
    public static final int PHASE_IMPRISON_SYNC = 13;
    public static final int PHASE_IMPRISON_IMPACT = 14;
    public static final int PHASE_LIGHTNING_DRAGON = 15;
    public static final int PHASE_LIGHTNING_SNAKES = 16;
    public static final int PHASE_DEATH_ENTITY_ASH = 17;
    public static final int PHASE_DEATH_BLOCK_ASH = 18;
    public static final int PHASE_DEATH_SKY_WITHER = 19;
    public static final int PHASE_LIFE_RECONSTRUCT = 20;
    public static final int PHASE_IMPRINT_IMPACT = 21;
    public static final int PHASE_HAMMER_RING = 22;

    public AuthorCalligraphyVfxPacket(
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
        this(phase, spellOrdinal, casterUuid, targetEntityId, x, y, z, lookX, lookY, lookZ, durationTicks, seed, "");
    }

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
        buf.writeUtf(PacketWireUtil.clampUtf(msg.customText, 128), 128);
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
                buf.readLong(),
                buf.readUtf(128)
        );
    }

    public static void handle(AuthorCalligraphyVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                    if (msg.phase >= 10) {
                        CalligraphyElementalVfxRenderer.handlePacket(msg);
                    } else {
                        AuthorCalligraphyRenderer.handlePacket(msg);
                        if (msg.isWriting()) {
                            com.abovethememe.client.vfx.RuleEchoRenderer.onWriting(msg);
                        }
                    }
                }));
        ctx.get().setPacketHandled(true);
    }
}

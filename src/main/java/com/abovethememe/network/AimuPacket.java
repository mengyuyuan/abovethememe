package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** A cosmetic snapshot. No wearer names, chat content or motion are accepted from a client. */
public record AimuPacket(int entityId, UUID uuid, boolean worn, boolean active, int beats,
                         boolean impact, int poseTicks, float poseYaw, boolean intact, int gesture) {
    public AimuPacket(int entityId, UUID uuid, boolean worn, boolean active, int beats,
                      boolean impact, int poseTicks, float poseYaw, boolean intact) {
        this(entityId,uuid,worn,active,beats,impact,poseTicks,poseYaw,intact,0);
    }

    public AimuPacket {
        beats = active ? Mth.clamp(beats, 0, 3) : 0;
        impact = active && impact;
        intact = intact && worn;
        poseTicks = active && intact ? Mth.clamp(poseTicks, 0, 50) : 0;
        gesture = poseTicks == 0 ? 0 : Mth.clamp(gesture,0,3);
        poseYaw = Float.isFinite(poseYaw) ? Mth.wrapDegrees(poseYaw) : 0;
    }

    public static void encode(AimuPacket p, FriendlyByteBuf out) {
        out.writeVarInt(p.entityId);
        out.writeUUID(p.uuid);
        out.writeBoolean(p.worn);
        out.writeBoolean(p.active);
        out.writeByte(p.beats);
        out.writeBoolean(p.impact);
        out.writeByte(p.poseTicks);
        out.writeFloat(p.poseYaw);
        out.writeBoolean(p.intact);
        out.writeByte(p.gesture);
    }

    public static AimuPacket decode(FriendlyByteBuf in) {
        return new AimuPacket(in.readVarInt(), in.readUUID(), in.readBoolean(), in.readBoolean(),
                in.readUnsignedByte(), in.readBoolean(), in.readUnsignedByte(), in.readFloat(), in.readBoolean(), in.readUnsignedByte());
    }

    public static void handle(AimuPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.abovethememe.client.ClientHooks.tattoo(p)));
        ctx.get().setPacketHandled(true);
    }
}

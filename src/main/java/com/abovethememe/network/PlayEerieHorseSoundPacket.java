package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Plays uncanny multi-layered equine vocalizations client-side ONLY for observers other than the badged wearer.
 * variants: 0 = eerie low breathy whinny, 1 = uncanny double-pitch neigh, 2 = hollow gallop/hoofbeat, 3 = distorted triple burst.
 */
public class PlayEerieHorseSoundPacket {
    private final double x;
    private final double y;
    private final double z;
    private final int variant;
    private final float basePitch;
    private final float volume;

    public PlayEerieHorseSoundPacket(double x, double y, double z, int variant, float basePitch, float volume) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.variant = variant;
        this.basePitch = basePitch;
        this.volume = volume;
    }

    public static void encode(PlayEerieHorseSoundPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeVarInt(msg.variant);
        buf.writeFloat(msg.basePitch);
        buf.writeFloat(msg.volume);
    }

    public static PlayEerieHorseSoundPacket decode(FriendlyByteBuf buf) {
        return new PlayEerieHorseSoundPacket(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readVarInt(), buf.readFloat(), buf.readFloat()
        );
    }

    public static void handle(PlayEerieHorseSoundPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.playEerieHorseSound(msg.x, msg.y, msg.z, msg.variant, msg.basePitch, msg.volume)
        ));
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.network;

import com.abovethememe.core.conceptknife.FlightVisuals;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** A zero token only hides particles. A recording token belongs to a single observer. */
public record FlightVisualPacket(int entityId,UUID entityUUID,UUID token,Set<ResourceLocation> hidden) {
    private static final int MAX_HIDDEN=256;
    private static final UUID HIDE_ONLY=new UUID(0,0);

    public FlightVisualPacket {
        if (hidden.size()>MAX_HIDDEN) throw new IllegalArgumentException("Too many hidden particle types");
        hidden=Set.copyOf(hidden);
    }

    public static void encode(FlightVisualPacket packet,FriendlyByteBuf out) {
        out.writeVarInt(packet.entityId);
        out.writeUUID(packet.entityUUID);
        out.writeUUID(packet.token);
        out.writeVarInt(packet.hidden.size());
        for (var type:packet.hidden) out.writeResourceLocation(type);
    }

    public static FlightVisualPacket decode(FriendlyByteBuf in) {
        int id=in.readVarInt();
        var uuid=in.readUUID();
        var token=in.readUUID();
        int count=in.readVarInt();
        if (count<0 || count>MAX_HIDDEN || count>in.readableBytes())
            throw new DecoderException("Invalid hidden particle count");
        var hidden=new HashSet<ResourceLocation>();
        for (int i=0;i<count;i++) hidden.add(in.readResourceLocation());
        return new FlightVisualPacket(id,uuid,token,hidden);
    }

    public static void handle(FlightVisualPacket packet,Supplier<NetworkEvent.Context> context) {
        var ctx=context.get();
        if (ctx.getDirection()==NetworkDirection.PLAY_TO_CLIENT)
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->Client.receive(packet)));
        ctx.setPacketHandled(true);
    }

    private static final class Client {
        static void receive(FlightVisualPacket packet) {
            var level=net.minecraft.client.Minecraft.getInstance().level;
            if (level!=null) FlightVisuals.receive(level,packet);
        }
    }

    /** One particle type per sample. Each frame holds relative position and velocity. */
    public record Sample(UUID token,ResourceLocation particle,float[] frames) {
        private static final int STRIDE=6,MAX_FRAMES=128;

        public Sample {
            if (frames.length==0 || frames.length%STRIDE!=0 || frames.length>MAX_FRAMES*STRIDE)
                throw new IllegalArgumentException("Invalid particle frames");
            frames=frames.clone();
            for (float value:frames) if (!Float.isFinite(value))
                throw new IllegalArgumentException("Non-finite particle frame");
        }

        @Override public float[] frames() { return frames.clone(); }

        public static void encode(Sample sample,FriendlyByteBuf out) {
            out.writeUUID(sample.token);
            out.writeResourceLocation(sample.particle);
            out.writeVarInt(sample.frames.length/STRIDE);
            for (float value:sample.frames) out.writeFloat(value);
        }

        public static Sample decode(FriendlyByteBuf in) {
            var token=in.readUUID();
            var particle=in.readResourceLocation();
            int count=in.readVarInt();
            if (count<1 || count>MAX_FRAMES || count*STRIDE*Float.BYTES>in.readableBytes())
                throw new DecoderException("Invalid particle frame count");
            var frames=new float[count*STRIDE];
            for (int i=0;i<frames.length;i++) frames[i]=in.readFloat();
            return new Sample(token,particle,frames);
        }

        public static void handle(Sample sample,Supplier<NetworkEvent.Context> context) {
            var ctx=context.get();
            if (ctx.getDirection()==NetworkDirection.PLAY_TO_SERVER && !HIDE_ONLY.equals(sample.token)) {
                var player=ctx.getSender();
                if (player!=null) ctx.enqueueWork(()->FlightVisuals.sample(player,sample));
            }
            ctx.setPacketHandled(true);
        }
    }
}

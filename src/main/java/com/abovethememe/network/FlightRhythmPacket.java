package com.abovethememe.network;

import com.abovethememe.core.conceptknife.FlightTrails;
import com.abovethememe.core.conceptknife.FlightVisuals;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import java.util.function.Supplier;

/** Tick counts for a previously sampled particle. A zero in the middle is a pause. */
public record FlightRhythmPacket(UUID token,ResourceLocation particle,byte[] counts) {
    private static final int MAX_TICKS=1200,MAX_FRAMES=128;
    private static final UUID HIDE_ONLY=new UUID(0,0);

    public FlightRhythmPacket {
        counts=copyCounts(counts);
    }

    @Override public byte[] counts() { return counts.clone(); }

    private static byte[] copyCounts(byte[] input) {
        if (input.length<2 || input.length>MAX_TICKS)
            throw new IllegalArgumentException("Invalid particle rhythm length");
        var counts=input.clone();
        // Distinct nonempty endpoints guarantee at least two emission ticks.
        if (counts[0]==0 || counts[counts.length-1]==0)
            throw new IllegalArgumentException("Empty first or last emission");
        for (byte count:counts) if (Byte.toUnsignedInt(count)>MAX_FRAMES)
            throw new IllegalArgumentException("Too many particles per tick");
        return counts;
    }

    private static byte[] readCounts(FriendlyByteBuf in) {
        int ticks=in.readVarInt();
        if (ticks<2 || ticks>MAX_TICKS || ticks>in.readableBytes())
            throw new DecoderException("Invalid particle rhythm length");
        var counts=new byte[ticks];
        in.readBytes(counts);
        return counts;
    }

    public static void encode(FlightRhythmPacket packet,FriendlyByteBuf out) {
        out.writeUUID(packet.token);
        out.writeResourceLocation(packet.particle);
        out.writeByteArray(packet.counts);
    }

    public static FlightRhythmPacket decode(FriendlyByteBuf in) {
        return new FlightRhythmPacket(in.readUUID(),in.readResourceLocation(),readCounts(in));
    }

    public static void handle(FlightRhythmPacket packet,Supplier<NetworkEvent.Context> context) {
        var ctx=context.get();
        if (ctx.getDirection()==NetworkDirection.PLAY_TO_SERVER && !HIDE_ONLY.equals(packet.token)) {
            var player=ctx.getSender();
            if (player!=null) ctx.enqueueWork(()->FlightVisuals.rhythm(player,packet));
        }
        ctx.setPacketHandled(true);
    }

    /** One template of relative positions and velocities, with a tick sequence for playback. */
    public record Trail(int userId,UUID userUUID,int targetId,UUID targetUUID,
                        ResourceLocation particle,float[] frames,byte[] counts,Vec3 anchor) {
        private static final int STRIDE=6;

        public Trail(int userId,UUID userUUID,int targetId,UUID targetUUID,
                     ResourceLocation particle,float[] frames,byte[] counts) {
            this(userId,userUUID,targetId,targetUUID,particle,frames,counts,null);
        }

        public Trail {
            if (anchor!=null && (!Double.isFinite(anchor.x) || !Double.isFinite(anchor.y) || !Double.isFinite(anchor.z)))
                throw new IllegalArgumentException("Invalid particle anchor");
            if (frames.length==0 || frames.length%STRIDE!=0 || frames.length>MAX_FRAMES*STRIDE)
                throw new IllegalArgumentException("Invalid particle frames");
            frames=frames.clone();
            for (float value:frames) if (!Float.isFinite(value))
                throw new IllegalArgumentException("Non-finite particle frame");
            counts=copyCounts(counts);
        }

        @Override public float[] frames() { return frames.clone(); }
        @Override public byte[] counts() { return counts.clone(); }

        public static void encode(Trail packet,FriendlyByteBuf out) {
            out.writeVarInt(packet.userId);
            out.writeUUID(packet.userUUID);
            out.writeVarInt(packet.targetId);
            out.writeUUID(packet.targetUUID);
            out.writeResourceLocation(packet.particle);
            // Zero cannot be a frame count. Ordinary, moving trails keep their wire format.
            if (packet.anchor!=null) {
                out.writeVarInt(0);
                out.writeDouble(packet.anchor.x);
                out.writeDouble(packet.anchor.y);
                out.writeDouble(packet.anchor.z);
            }
            out.writeVarInt(packet.frames.length/STRIDE);
            for (float value:packet.frames) out.writeFloat(value);
            out.writeByteArray(packet.counts);
        }

        public static Trail decode(FriendlyByteBuf in) {
            int userId=in.readVarInt();
            var userUUID=in.readUUID();
            int targetId=in.readVarInt();
            var targetUUID=in.readUUID();
            var particle=in.readResourceLocation();
            int count=in.readVarInt();
            Vec3 anchor=null;
            if (count==0) {
                anchor=new Vec3(in.readDouble(),in.readDouble(),in.readDouble());
                count=in.readVarInt();
            }
            if (count<1 || count>MAX_FRAMES || count*STRIDE*Float.BYTES>in.readableBytes())
                throw new DecoderException("Invalid particle frame count");
            var frames=new float[count*STRIDE];
            for (int i=0;i<frames.length;i++) frames[i]=in.readFloat();
            return new Trail(userId,userUUID,targetId,targetUUID,particle,frames,readCounts(in),anchor);
        }

        public static void handle(Trail packet,Supplier<NetworkEvent.Context> context) {
            var ctx=context.get();
            if (ctx.getDirection()==NetworkDirection.PLAY_TO_CLIENT)
                ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->Client.receive(packet)));
            ctx.setPacketHandled(true);
        }

        private static final class Client {
            static void receive(Trail packet) {
                var level=net.minecraft.client.Minecraft.getInstance().level;
                if (level!=null) FlightTrails.receive(level,packet);
            }
        }
    }
}

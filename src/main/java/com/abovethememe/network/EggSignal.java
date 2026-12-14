package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import com.abovethememe.core.egg.EggFrame;

public record EggSignal(int session, int mode, boolean human, String thought, boolean knock, EggFrame frame,
                        int access, String partner, int distress, Trail trail) {
    // The lower two bits are the existing per-session UI grants. Direction never grants access.
    public static final int SELF_UI = 1, PEER_UI = 2, WATCH_ONLY = 4, PEER_WATCH_ONLY = 8;
    public static final int SAFE = 0, BREATH = 1, WEAK = 2, INJURY = 3;
    public record Trail(String dimension, net.minecraft.core.BlockPos pos) {}

    public EggSignal(int session, int mode, boolean human, String thought, boolean knock, EggFrame frame,
                     int access, String partner) {
        this(session,mode,human,thought,knock,frame,access,partner,-1,null);
    }
    public EggSignal(int session, int mode, boolean human, String thought, boolean knock, EggFrame frame) {
        this(session,mode,human,thought,knock,frame,-1,"");
    }

    public static final int CLEAR = 0, ALONE = 1, ASK = 2, WAITING = 3, OPEN = 4, PENDING = 5, AWAY = 6, SILENT = 7;

    public static void encode(EggSignal p, FriendlyByteBuf out) {
        out.writeInt(p.session);
        out.writeByte(p.mode);
        out.writeBoolean(p.human);
        out.writeUtf(p.thought, 112);
        out.writeBoolean(p.knock);
        out.writeByte(p.access);
        out.writeUtf(p.partner, 64);
        out.writeByte(p.distress);
        out.writeBoolean(p.trail != null);
        if (p.trail != null) {
            out.writeUtf(p.trail.dimension, 256);
            out.writeBlockPos(p.trail.pos);
        }
        out.writeBoolean(p.frame != null);
        if (p.frame != null) p.frame.write(out);
    }

    public static EggSignal decode(FriendlyByteBuf in) {
        int session = in.readInt(), mode = in.readUnsignedByte();
        boolean human = in.readBoolean();
        String line = in.readUtf(112);
        boolean knock = in.readBoolean();
        int access = in.readByte();
        String partner = in.readUtf(64);
        int distress = in.readByte();
        Trail trail = in.readBoolean() ? new Trail(in.readUtf(256),in.readBlockPos()) : null;
        return new EggSignal(session,mode,human,line,knock,in.readBoolean() ? EggFrame.read(in) : null,
                access,partner,distress,trail);
    }

    public static void handle(EggSignal p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.egg.EggHud.receive(p)));
        ctx.get().setPacketHandled(true);
    }
}

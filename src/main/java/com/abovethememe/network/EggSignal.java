package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import com.abovethememe.core.egg.EggFrame;

public record EggSignal(int session, int mode, boolean human, String thought, boolean knock, EggFrame frame,
                        int access, String partner) {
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
        return new EggSignal(session,mode,human,line,knock,in.readBoolean() ? EggFrame.read(in) : null,access,partner);
    }

    public static void handle(EggSignal p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.egg.EggHud.receive(p)));
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import com.abovethememe.core.egg.EggFrame;

public record EggSignal(int session, int mode, boolean human, String thought, boolean knock, EggFrame frame) {
    public static final int CLEAR = 0, ALONE = 1, ASK = 2, WAITING = 3, OPEN = 4, PENDING = 5, AWAY = 6, SILENT = 7;

    public static void encode(EggSignal p, FriendlyByteBuf out) {
        out.writeInt(p.session);
        out.writeByte(p.mode);
        out.writeBoolean(p.human);
        out.writeUtf(p.thought, 112);
        out.writeBoolean(p.knock);
        out.writeBoolean(p.frame != null);
        if (p.frame != null) p.frame.write(out);
    }

    public static EggSignal decode(FriendlyByteBuf in) {
        return new EggSignal(in.readInt(), in.readUnsignedByte(), in.readBoolean(), in.readUtf(112),
                in.readBoolean(), in.readBoolean() ? EggFrame.read(in) : null);
    }

    public static void handle(EggSignal p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.egg.EggHud.receive(p)));
        ctx.get().setPacketHandled(true);
    }
}

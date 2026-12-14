package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import com.abovethememe.core.egg.EggPhoto;

/** The return path carries only the session and the highest frame received. */
public record EggDelivery(int session, int serial, EggPhoto photo) {
    public static void encode(EggDelivery p, FriendlyByteBuf out) {
        out.writeInt(p.serial).writeBoolean(p.photo != null);
        if (p.photo == null) out.writeInt(p.session);
        else p.photo.write(out);
    }

    public static EggDelivery decode(FriendlyByteBuf in) {
        int serial = in.readInt();
        if (!in.readBoolean()) return new EggDelivery(in.readInt(),serial,null);
        var photo = EggPhoto.read(in);
        return new EggDelivery(photo.session(),serial,photo);
    }

    public static void handle(EggDelivery p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.egg.EggHud.picture(p.session,p.serial,p.photo)));
        ctx.get().setPacketHandled(true);
    }
}

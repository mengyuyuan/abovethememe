package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/** Server-owned attachment, with an optional ground impression. A negative host clears it. */
public record ShadowRidePacket(int rider, int host, @Nullable Vec3 print, float heading) {
    public static void encode(ShadowRidePacket p, FriendlyByteBuf out) {
        out.writeVarInt(p.rider);
        out.writeVarInt(p.host);
        out.writeBoolean(p.print!=null);
        if (p.print!=null) {
            out.writeDouble(p.print.x);
            out.writeDouble(p.print.y);
            out.writeDouble(p.print.z);
            out.writeFloat(p.heading);
        }
    }

    public static ShadowRidePacket decode(FriendlyByteBuf in) {
        int rider=in.readVarInt(), host=in.readVarInt();
        return in.readBoolean() ? new ShadowRidePacket(rider,host,
                new Vec3(in.readDouble(),in.readDouble(),in.readDouble()),in.readFloat())
                : new ShadowRidePacket(rider,host,null,0);
    }

    public static void handle(ShadowRidePacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                com.abovethememe.client.dayun.ShadowRideRenderer.accept(p)));
        ctx.get().setPacketHandled(true);
    }
}

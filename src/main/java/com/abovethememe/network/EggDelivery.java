package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import com.abovethememe.core.egg.EggPhoto;

public record EggDelivery(EggPhoto photo) {
    public static void encode(EggDelivery p, FriendlyByteBuf out) { p.photo.write(out); }
    public static EggDelivery decode(FriendlyByteBuf in) { return new EggDelivery(EggPhoto.read(in)); }

    public static void handle(EggDelivery p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.egg.EggHud.picture(p.photo)));
        ctx.get().setPacketHandled(true);
    }
}

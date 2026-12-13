package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import com.abovethememe.port.Channel;
import java.util.function.Supplier;
import net.neoforged.api.distmarker.Dist;
import com.abovethememe.port.Port;

import com.abovethememe.core.egg.EggPhoto;

public record EggDelivery(EggPhoto photo) {
    public static void encode(EggDelivery p, FriendlyByteBuf out) { p.photo.write(out); }
    public static EggDelivery decode(FriendlyByteBuf in) { return new EggDelivery(EggPhoto.read(in)); }

    public static void handle(EggDelivery p, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.egg.EggHud.picture(p.photo)));
    }
}

package com.abovethememe.network;

import com.abovethememe.core.longji.DragonSpine;
import com.abovethememe.core.longji.SpineForm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** The server owns the bond, the aim, the timing and every hit. */
public record SpineAction(boolean nine) {
    public static void encode(SpineAction p,FriendlyByteBuf out) { out.writeBoolean(p.nine); }
    public static SpineAction decode(FriendlyByteBuf in) { return new SpineAction(in.readBoolean()); }
    public static void handle(SpineAction p,Supplier<NetworkEvent.Context> ctx) {
        var player=ctx.get().getSender();
        if(player!=null) ctx.get().enqueueWork(()->DragonSpine.cast(player,
                p.nine ? SpineForm.NINE : SpineForm.DRAGON,player.getLookAngle()));
        ctx.get().setPacketHandled(true);
    }
}

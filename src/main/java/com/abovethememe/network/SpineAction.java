package com.abovethememe.network;

import com.abovethememe.core.longji.DragonSpine;
import com.abovethememe.core.longji.SpineForm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** The server owns the bond, the aim, the timing and every hit. */
public record SpineAction(SpineForm form) {
    public static void encode(SpineAction p,FriendlyByteBuf out) { out.writeEnum(p.form); }
    public static SpineAction decode(FriendlyByteBuf in) { return new SpineAction(in.readEnum(SpineForm.class)); }
    public static void handle(SpineAction p,Supplier<NetworkEvent.Context> ctx) {
        var player=ctx.get().getSender();
        if(player!=null) ctx.get().enqueueWork(()->{
            if(p.form==SpineForm.PUNCH) DragonSpine.punch(player,null);
            else if(p.form==SpineForm.NINE || p.form==SpineForm.DRAGON)
                DragonSpine.cast(player,p.form,player.getLookAngle());
        });
        ctx.get().setPacketHandled(true);
    }
}

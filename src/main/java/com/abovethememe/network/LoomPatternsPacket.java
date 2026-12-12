package com.abovethememe.network;

import com.abovethememe.core.conceptknife.LoomSession;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Send pattern identifiers only, never the NBT of other players, mobs or the floor. */
public record LoomPatternsPacket(int menu,List<ResourceLocation> ids) {
    public static void encode(LoomPatternsPacket msg,FriendlyByteBuf buf) {
        buf.writeVarInt(msg.menu);
        buf.writeVarInt(msg.ids.size());
        msg.ids.forEach(buf::writeResourceLocation);
    }
    public static LoomPatternsPacket decode(FriendlyByteBuf buf) {
        int menu=buf.readVarInt(),count=buf.readVarInt();
        if (count<0 || count>LoomSession.MAX) throw new DecoderException("Invalid loom choice count");
        var parts=new ArrayList<ResourceLocation>(count);
        for (int i=0;i<count;i++) parts.add(buf.readResourceLocation());
        return new LoomPatternsPacket(menu,List.copyOf(parts));
    }
    public static void handle(LoomPatternsPacket msg,Supplier<NetworkEvent.Context> ctx) {
        var context=ctx.get();
        if (context.getDirection()==NetworkDirection.PLAY_TO_CLIENT)
            context.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->com.abovethememe.client.gui.LoomPatternSync.receive(msg)));
        context.setPacketHandled(true);
    }
    public record Choose(int menu,ResourceLocation pattern) {
        public static void encode(Choose msg,FriendlyByteBuf buf) {
            buf.writeVarInt(msg.menu);
            buf.writeResourceLocation(msg.pattern);
        }
        public static Choose decode(FriendlyByteBuf buf) {
            return new Choose(buf.readVarInt(),buf.readResourceLocation());
        }
        public static void handle(Choose msg,Supplier<NetworkEvent.Context> ctx) {
            var context=ctx.get();
            var player=context.getSender();
            if (player!=null && context.getDirection()==NetworkDirection.PLAY_TO_SERVER)
                context.enqueueWork(()->{
                    if (player.containerMenu instanceof LoomMenu loom && loom.containerId==msg.menu)
                        LoomSession.of(loom).select(player,msg.pattern);
                });
            context.setPacketHandled(true);
        }
    }
}

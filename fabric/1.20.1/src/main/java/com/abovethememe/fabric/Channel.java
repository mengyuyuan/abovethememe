package com.abovethememe.fabric;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import java.util.function.*;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.world.entity.Entity;

/** Use the same typed codecs as the gameplay sources. Register only the permitted
 * directions. Client receivers live in a separate linkage unit for dedicated servers. */
public final class Channel {
    public static final PacketFlow PLAY_TO_CLIENT=PacketFlow.CLIENTBOUND;
    public static final PacketFlow PLAY_TO_SERVER=PacketFlow.SERVERBOUND;
    private final List<Runnable> clients=new ArrayList<>();
    public void initClient() { clients.forEach(Runnable::run); clients.clear(); }

    public static final class Context {
        private final ServerPlayer player;
        private boolean handled;
        Context(ServerPlayer player) { this.player=player; }
        public void setPacketHandled(boolean value) { handled=value; }
        public boolean handled() { return handled; }
        public PacketFlow getDirection() { return player==null?PLAY_TO_CLIENT:PLAY_TO_SERVER; }
        public ServerPlayer getSender() { return player; }
        // Fabric receivers dispatch on the owning game thread before entering a handler.
        public void enqueueWork(Runnable action) { action.run(); }
    }

    private record Encoded(ResourceLocation key,FriendlyByteBuf buf) {}
    private final Map<Class<?>,Function<Object,Encoded>> writers=new HashMap<>();
    public <T> void registerMessage(int index,Class<T> message,BiConsumer<T,FriendlyByteBuf> write,
            Function<FriendlyByteBuf,T> read,BiConsumer<T,Supplier<Context>> handle,Optional<PacketFlow> flow) {
        var key=new ResourceLocation("abovethememe","v35/"+index);
        if(flow.isEmpty() || flow.get()==PLAY_TO_SERVER) {
            ServerPlayNetworking.registerGlobalReceiver(key,(server,player,network,buf,reply)->{
                T data=read.apply(buf);
                server.execute(()->{
                    if(player.connection!=network || player.hasDisconnected()) return;
                    Context ctx=new Context(player);
                    handle.accept(data,()->ctx);
                });
            });
        }
        if(flow.isEmpty() || flow.get()==PLAY_TO_CLIENT)
            clients.add(()->Client.receive(key,read,handle));
        if(writers.put(message,obj->{
            var buf=PacketByteBufs.create();
            try { write.accept(message.cast(obj),buf); return new Encoded(key,buf); }
            catch(RuntimeException|Error e) { buf.release(); throw e; }
        })!=null) throw new IllegalArgumentException("Duplicate message "+message);
    }
    private Encoded encode(Object packet) {
        var writer=writers.get(packet.getClass());
        if(writer==null) throw new IllegalArgumentException("Unknown packet "+packet.getClass());
        return writer.apply(packet);
    }
    public void send(ServerPlayer player,Object packet) {
        if(player.connection==null || player instanceof net.fabricmc.fabric.api.entity.FakePlayer) return;
        Encoded e=encode(packet);
        ServerPlayNetworking.send(player,e.key,e.buf);
    }
    public void send(Collection<ServerPlayer> to,Object packet) { for(var p:to) send(p,packet); }
    public void track(Entity target,Object packet) { Delivery.sendToPlayersTrackingEntityAndSelf(target,packet); }
    public void sendToServer(Object packet) { Client.send(encode(packet)); }

    private static final class Client {
        static <T> void receive(ResourceLocation key,Function<FriendlyByteBuf,T> read,BiConsumer<T,Supplier<Context>> handle) {
            ClientPlayNetworking.registerGlobalReceiver(key,(mc,network,buf,reply)->{
                T data=read.apply(buf);
                mc.execute(()->{
                    if(mc.getConnection()!=network) return;
                    Context ctx=new Context(null);
                    handle.accept(data,()->ctx);
                });
            });
        }
        static void send(Encoded e) { ClientPlayNetworking.send(e.key,e.buf); }
    }
}

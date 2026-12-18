package com.abovethememe.fabric;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import java.util.function.*;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** Use the same typed codecs as the gameplay sources. Register only the permitted
 * directions. Client receivers live in a separate linkage unit for dedicated servers. */
public final class Channel {
    public static final PacketFlow PLAY_TO_CLIENT=PacketFlow.CLIENTBOUND;
    public static final PacketFlow PLAY_TO_SERVER=PacketFlow.SERVERBOUND;
    private final List<Runnable> clients=new ArrayList<>();
    public void initClient() { clients.forEach(Runnable::run); clients.clear(); }

    public record Context(ServerPlayer player) {
        public PacketFlow getDirection() { return player==null?PLAY_TO_CLIENT:PLAY_TO_SERVER; }
        public ServerPlayer getSender() { return player; }
        // Fabric receivers dispatch on the owning game thread before entering a handler.
        public void enqueueWork(Runnable action) { action.run(); }
    }

    private record Message<T>(Type<Message<T>> type,T data) implements CustomPacketPayload {}
    private final Map<Class<?>,Function<Object,CustomPacketPayload>> writers=new HashMap<>();
    public <T> void registerMessage(int index,Class<T> message,BiConsumer<T,FriendlyByteBuf> write,
            Function<FriendlyByteBuf,T> read,BiConsumer<T,Supplier<Context>> handle,Optional<PacketFlow> flow) {
        var key=ResourceLocation.fromNamespaceAndPath("abovethememe","v35/"+index);
        var type=new CustomPacketPayload.Type<Message<T>>(key);
        StreamCodec<RegistryFriendlyByteBuf,Message<T>> codec=StreamCodec.of(
                (buf,msg)->write.accept(msg.data,buf),buf->new Message<>(type,read.apply(buf)));
        if(flow.isEmpty() || flow.get()==PLAY_TO_SERVER) {
            PayloadTypeRegistry.playC2S().register(type,codec);
            ServerPlayNetworking.registerGlobalReceiver(type,(msg,ctx)->{
                Context context=new Context(ctx.player());
                handle.accept(msg.data,()->context);
            });
        }
        if(flow.isEmpty() || flow.get()==PLAY_TO_CLIENT) {
            PayloadTypeRegistry.playS2C().register(type,codec);
            clients.add(()->Client.receive(type,handle));
        }
        if(writers.put(message,obj->new Message<>(type,message.cast(obj)))!=null)
            throw new IllegalArgumentException("Duplicate message "+message);
    }
    public CustomPacketPayload wrap(Object packet) {
        if(packet instanceof Message<?> msg) return msg;
        var writer=writers.get(packet.getClass());
        if(writer==null) throw new IllegalArgumentException("Unknown packet "+packet.getClass());
        return writer.apply(packet);
    }
    public void send(ServerPlayer player,Object packet) {
        if(player.connection==null || player instanceof net.fabricmc.fabric.api.entity.FakePlayer) return;
        ServerPlayNetworking.send(player,wrap(packet));
    }
    public void sendToServer(Object packet) { Client.send(wrap(packet)); }
    private static final class Client {
        static <T> void receive(CustomPacketPayload.Type<Message<T>> type,BiConsumer<T,Supplier<Context>> handle) {
            ClientPlayNetworking.registerGlobalReceiver(type,(msg,ctx)->{
                Context context=new Context(null);
                handle.accept(msg.data,()->context);
            });
        }
        static void send(CustomPacketPayload msg) { ClientPlayNetworking.send(msg); }
    }
}

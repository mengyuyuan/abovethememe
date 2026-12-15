package com.abovethememe.port;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.*;
import java.util.function.*;

/** One direction-checked NeoForge payload per message. No opaque client-provided class names. */
public final class Channel {
    public static final PacketFlow PLAY_TO_CLIENT = PacketFlow.CLIENTBOUND;
    public static final PacketFlow PLAY_TO_SERVER = PacketFlow.SERVERBOUND;
    private final Map<Class<?>, Function<Object, CustomPacketPayload>> codecs = new HashMap<>();
    private PayloadRegistrar registrar;

    public record Context(IPayloadContext payload) {
        public PacketFlow getDirection() { return payload.flow(); }
        public ServerPlayer getSender() {
            return payload.flow() == PLAY_TO_SERVER && payload.player() instanceof ServerPlayer p ? p : null;
        }
        public void enqueueWork(Runnable action) { payload.enqueueWork(action); }
    }

    private record Message<T>(Type<Message<T>> type, T data) implements CustomPacketPayload {}

    public void init(RegisterPayloadHandlersEvent event, String version) {
        registrar = event.registrar(version);
        codecs.clear();
    }

    public <T> void registerMessage(int index, Class<T> message, BiConsumer<T, FriendlyByteBuf> write,
            Function<FriendlyByteBuf,T> read, BiConsumer<T, Supplier<Context>> handle, Optional<PacketFlow> flow) {
        var key = ResourceLocation.fromNamespaceAndPath("abovethememe", "network/" + index);
        var type = new CustomPacketPayload.Type<Message<T>>(key);
        StreamCodec<RegistryFriendlyByteBuf,Message<T>> codec = StreamCodec.of(
                (buf, msg) -> write.accept(msg.data,buf), buf -> new Message<>(type,read.apply(buf)));
        net.neoforged.neoforge.network.handling.IPayloadHandler<Message<T>> handler =
                (msg, ctx) -> handle.accept(msg.data, () -> new Context(ctx));
        if (flow.isEmpty()) registrar.playBidirectional(type,codec,handler);
        else if (flow.get() == PLAY_TO_SERVER) registrar.playToServer(type,codec,handler);
        else registrar.playToClient(type,codec,handler);
        if (codecs.put(message, value -> new Message<>(type,message.cast(value))) != null)
            throw new IllegalStateException("Repeated registration " + message);
    }

    public CustomPacketPayload wrap(Object packet) {
        var codec = codecs.get(packet.getClass());
        if (codec == null) throw new IllegalArgumentException("Unknown message " + packet.getClass());
        return codec.apply(packet);
    }

    public void sendToServer(Object packet) {
        PacketDistributor.sendToServer(wrap(packet));
    }
}

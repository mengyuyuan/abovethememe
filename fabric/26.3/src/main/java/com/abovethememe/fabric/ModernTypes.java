package com.abovethememe.fabric;

import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityDataRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.TicketType;

/** Network serializers have stable identifiers and are registered on both sides
 * before the first synced entity class is initialized. */
public final class ModernTypes {
    private ModernTypes() {}
    public static final EntityDataSerializer<Optional<UUID>> TARGET =
            EntityDataSerializer.forValueType(UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs::optional));
    public static final EntityDataSerializer<CompoundTag> SLICE = new EntityDataSerializer<>() {
        @Override public StreamCodec<? super RegistryFriendlyByteBuf,CompoundTag> codec() { return ByteBufCodecs.COMPOUND_TAG; }
        @Override public CompoundTag copy(CompoundTag state) { return state.copy(); }
    };

    public static final TicketType LENS = ticket("photo_view",60);
    public static final TicketType SUBJECT = ticket("photo_subject",20);
    public static final TicketType APPROACH = ticket("photo_approach",30);
    public static final TicketType LISTENING = ticket("egg",65);
    public static final TicketType MENU = ticket("chest_visit",60);
    public static final TicketType ARRIVAL = ticket("arrival",5);

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("abovethememe",path); }
    private static TicketType ticket(String path,int timeout) {
        return Registry.register(BuiltInRegistries.TICKET_TYPE,id(path),
                new TicketType(timeout,TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));
    }
    public static void register() {
        FabricEntityDataRegistry.register(id("dayun_target"),TARGET);
        FabricEntityDataRegistry.register(id("slice_state"),SLICE);
    }
}

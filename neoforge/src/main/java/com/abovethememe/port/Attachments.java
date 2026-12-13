package com.abovethememe.port;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.*;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.*;

public final class Attachments {
    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "abovethememe");

    public static void registerAll(net.neoforged.bus.api.IEventBus bus) {
        // Load each provider before the attachment registry closes.
        java.util.List.of(
                com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.TYPE,
                com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.TYPE,
                com.abovethememe.capability.kindness.KindnessCapabilityProvider.TYPE,
                com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.TYPE,
                com.abovethememe.capability.mimicry.MimicryCapabilityProvider.TYPE,
                com.abovethememe.capability.sever.SeveredCapabilityProvider.TYPE);
        TYPES.register(bus);
    }

    public static <T> Supplier<AttachmentType<T>> register(String name, String mirror,
            Supplier<T> construct, Function<T,CompoundTag> save, BiConsumer<T,CompoundTag> load) {
        return TYPES.register(name, () -> AttachmentType.<T>builder(holder -> {
            T data = construct.get();
            if (holder instanceof Entity entity && entity.getPersistentData().contains(mirror,10)) {
                load.accept(data, entity.getPersistentData().getCompound(mirror));
            }
            return data;
        }).serialize(new IAttachmentSerializer<CompoundTag,T>() {
            public T read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                T data = construct.get();
                load.accept(data, tag);
                return data;
            }
            public CompoundTag write(T value, HolderLookup.Provider provider) { return save.apply(value); }
        }).build());
    }

    private static final java.util.Set<String> LEGACY_KEYS = java.util.Set.of(
            "abovethememe:kindness", "abovethememe:severed", "abovethememe:madubiao",
            "abovethememe:flat2d", "abovethememe:mimicry", "abovethememe:bitter_melancholy");

    /** Import the mod's own Forge data only, without mutating the input snapshot or replacing newer values. */
    public static CompoundTag upgradeEntity(CompoundTag saved) {
        if (!saved.contains("ForgeCaps",10) && !saved.contains("ForgeData",10)) return saved;
        var legacy=saved.getCompound("ForgeCaps");
        var data=saved.getCompound("ForgeData");
        var copy=saved.copy();
        var persistent=copy.getCompound("NeoForgeData");
        var attachments=copy.getCompound("neoforge:attachments");
        for(String key:data.getAllKeys()) {
            if (key.startsWith("abovethememe:") && !persistent.contains(key)) persistent.put(key,data.get(key).copy());
        }
        for(String key:LEGACY_KEYS) {
            if (legacy.contains(key,10) && !attachments.contains(key)) attachments.put(key,legacy.getCompound(key).copy());
        }
        if (!persistent.isEmpty()) copy.put("NeoForgeData",persistent);
        if (!attachments.isEmpty()) copy.put("neoforge:attachments",attachments);
        return copy;
    }
}

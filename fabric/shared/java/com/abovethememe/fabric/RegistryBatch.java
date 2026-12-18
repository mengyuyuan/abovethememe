package com.abovethememe.fabric;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import java.util.function.Supplier;

public final class RegistryBatch<T> {
    private final Registry<T> registry;
    private final String namespace;
    private final List<HolderRef<T,? extends T>> entries=new ArrayList<>();
    public static final class HolderRef<R,T extends R> extends EntryRef<T> {
        HolderRef(ResourceLocation id,Supplier<? extends T> factory) { super(id,factory); }
    }
    private RegistryBatch(Registry<T> registry,String namespace) { this.registry=registry; this.namespace=namespace; }
    public static <R> RegistryBatch<R> create(Registry<R> registry,String id) {
        return new RegistryBatch<>(registry,id);
    }
    @SuppressWarnings("unchecked")
    public static <R> RegistryBatch<R> create(ResourceKey<? extends Registry<R>> key,String id) {
        return create((Registry<R>)Objects.requireNonNull(BuiltInRegistries.REGISTRY.get(key.location())),id);
    }
    public <E extends T> HolderRef<T,E> register(String path,Supplier<? extends E> factory) {
        var ref=new HolderRef<T,E>(ResourceLocation.tryBuild(namespace,path),factory);
        entries.add(ref);
        return ref;
    }
    public void register(Bus bus) { for(var entry:entries) entry.bind(registry); }
    public List<HolderRef<T,? extends T>> getEntries() { return List.copyOf(entries); }
}

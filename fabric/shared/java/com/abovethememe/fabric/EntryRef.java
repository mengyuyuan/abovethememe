package com.abovethememe.fabric;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import java.util.function.Supplier;

/** A pending registry entry. All batches bind in dependency order during onInitialize. */
public class EntryRef<T> implements Supplier<T> {
    private final ResourceLocation id;
    private final Supplier<? extends T> factory;
    private T value;
    EntryRef(ResourceLocation id,Supplier<? extends T> factory) { this.id=id; this.factory=factory; }
    public ResourceLocation getId() { return id; }
    public boolean isPresent() { return value!=null; }
    public T value() { return get(); }
    public T get() {
        if(value==null) throw new IllegalStateException("Unbound entry "+id);
        return value;
    }
    void bind(Registry<? super T> registry) {
        if(value!=null) throw new IllegalStateException("Duplicate binding "+id);
        value=factory.get();
        Registry.register(registry,id,value);
    }
}

package com.abovethememe.fabric;

import net.minecraft.nbt.CompoundTag;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.*;

/** Per-entity, lazily decoded trait storage. The raw tags survive a save even when no
 * mechanic queried the trait this session. Never keyed by entity id or UUID. */
public final class Memory {
    public static final String DATA="abovethememe:data", TRAITS="abovethememe:traits";
    public final CompoundTag data=new CompoundTag();
    private final Map<Slot<?>,Object> live=new IdentityHashMap<>();
    private final CompoundTag encoded=new CompoundTag();

    public record Slot<T>(String key,String mirror,Supplier<T> create,Function<T,CompoundTag> write,
                          BiConsumer<T,CompoundTag> read) {}

    public static <T> Supplier<Slot<T>> register(String name,String mirror,Supplier<T> create,
            Function<T,CompoundTag> write,BiConsumer<T,CompoundTag> read) {
        Slot<T> slot=new Slot<>("abovethememe:"+name,mirror,create,write,read);
        return ()->slot;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Slot<T> slot,boolean create) {
        T value=(T)live.get(slot);
        if(value!=null) return value;
        boolean has=encoded.contains(slot.key,10), mirror=data.contains(slot.mirror,10);
        if(!create && !has && !mirror) return null;
        T next=slot.create.get();
        if(has || mirror) slot.read.accept(next,has?encoded.getCompound(slot.key):data.getCompound(slot.mirror));
        live.put(slot,next);
        return next;
    }

    public static Memory load(CompoundTag root) {
        Memory memory=new Memory();
        for(String key:new String[]{"ForgeData","NeoForgeData"})
            copyOwn(root.getCompound(key),memory.data);
        memory.data.merge(root.getCompound(DATA));
        for(String key:new String[]{"ForgeCaps","neoforge:attachments",TRAITS})
            copyOwn(root.getCompound(key),memory.encoded);
        return memory;
    }

    private static void copyOwn(CompoundTag from,CompoundTag to) {
        for(String key:from.getAllKeys()) if(key.startsWith("abovethememe:") || key.startsWith("oob_"))
            to.put(key,from.get(key).copy());
    }

    private <T> void save(CompoundTag dst,Slot<T> slot) {
        dst.put(slot.key,slot.write.apply(get(slot,false)));
    }

    public void save(CompoundTag root) {
        if(!data.isEmpty()) root.put(DATA,data.copy());
        CompoundTag traits=encoded.copy();
        for(var slot:live.keySet()) save(traits,slot);
        if(!traits.isEmpty()) root.put(TRAITS,traits);
    }
}

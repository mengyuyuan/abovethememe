package com.abovethememe.fabric;

import com.abovethememe.AboveTheMemeMod;
import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;

/** Shared declarations define the keys, defaults and limits on both loaders.
 * UTF-8 JSON is written atomically, with unknown keys left intact. */
public final class Settings {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Map<String,ConfigValue<?>> keys;
    private JsonObject file=new JsonObject();
    private Path path;
    private Settings(Map<String,ConfigValue<?>> keys) { this.keys=keys; }
    public boolean isLoaded() { return path!=null; }
    public synchronized void load(Path path) {
        this.path=null;
        keys.values().forEach(ConfigValue::reset);
        try {
            file=Files.exists(path)?JsonParser.parseString(Files.readString(path)).getAsJsonObject():new JsonObject();
            boolean missing=false;
            for(var e:keys.entrySet()) {
                if(file.has(e.getKey())) e.getValue().read(file.get(e.getKey()));
                else missing=true;
            }
            this.path=path;
            if(missing) save();
        } catch(IOException|RuntimeException ex) {
            keys.values().forEach(ConfigValue::reset);
            AboveTheMemeMod.LOGGER.error("Could not read {}. Keeping defaults, file untouched.",path,ex);
        }
    }
    public synchronized void save() {
        if(path==null) return;
        try {
            keys.forEach((name,value)->file.add(name,GSON.toJsonTree(value.get())));
            Files.createDirectories(path.getParent());
            Path tmp=Files.createTempFile(path.getParent(),path.getFileName().toString(),".tmp");
            try {
                Files.writeString(tmp,GSON.toJson(file)+"\n");
                try { Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
                catch(AtomicMoveNotSupportedException ex) { Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING); }
            } finally { Files.deleteIfExists(tmp); }
        } catch(IOException ex) { AboveTheMemeMod.LOGGER.error("Could not save {}",path,ex); }
    }

    public static class ConfigValue<T> implements Supplier<T> {
        private volatile T current;
        private final T initial;
        private final Predicate<Object> valid;
        private final Function<JsonElement,T> decode;
        ConfigValue(T initial,Predicate<Object> valid,Function<JsonElement,T> decode) {
            this.current=this.initial=initial;
            this.valid=valid;
            this.decode=decode;
        }
        public T get() { return current; }
        public T getDefault() { return initial; }
        public void set(T value) { if(valid.test(value)) current=value; }
        private void read(JsonElement e) { set(decode.apply(e)); }
        private void reset() { current=initial; }
    }
    public static final class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(boolean v) { super(v,o->o instanceof Boolean,JsonElement::getAsBoolean); }
    }
    public static final class IntValue extends ConfigValue<Integer> {
        IntValue(int v,int min,int max) { super(v,o->o instanceof Integer i && i>=min && i<=max,JsonElement::getAsInt); }
    }
    public static final class DoubleValue extends ConfigValue<Double> {
        DoubleValue(double v,double min,double max) { super(v,o->o instanceof Double d && d>=min && d<=max,JsonElement::getAsDouble); }
    }
    public static final class Builder {
        private final Map<String,ConfigValue<?>> keys=new LinkedHashMap<>();
        private final Deque<String> group=new ArrayDeque<>();
        public Builder push(String key) { group.add(key); return this; }
        public Builder pop() { group.removeLast(); return this; }
        public Builder comment(String... help) { return this; }
        private <V extends ConfigValue<?>> V add(String name,V value) {
            String key=group.isEmpty()?name:String.join(".",group)+"."+name;
            if(keys.putIfAbsent(key,value)!=null) throw new IllegalArgumentException("Duplicate setting "+key);
            return value;
        }
        public BooleanValue define(String name,boolean v) { return add(name,new BooleanValue(v)); }
        public ConfigValue<String> define(String name,String v,Predicate<Object> valid) {
            return add(name,new ConfigValue<>(v,valid,JsonElement::getAsString));
        }
        public IntValue defineInRange(String name,int v,int min,int max) { return add(name,new IntValue(v,min,max)); }
        public DoubleValue defineInRange(String name,double v,double min,double max) { return add(name,new DoubleValue(v,min,max)); }
        public Settings build() { return new Settings(keys); }
    }
}

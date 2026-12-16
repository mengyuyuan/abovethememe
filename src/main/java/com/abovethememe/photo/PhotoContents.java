package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import java.util.*;
import java.io.*;
import java.security.*;
import net.minecraft.nbt.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Inspect registry keys without instantiating the items, entities or block entities in a package. */
final class PhotoContents {
    final Map<String,CompoundTag> models=new LinkedHashMap<>();
    final Set<String> mods=new TreeSet<>(), missing=new TreeSet<>();

    private final boolean modelsOnly;
    static Map<String,CompoundTag> models(CompoundTag data) {
        return new PhotoContents(data,true).models;
    }
    PhotoContents(CompoundTag data) { this(data,false); }
    private PhotoContents(CompoundTag data,boolean modelsOnly) {
        this.modelsOnly=modelsOnly;
        for (Tag row:data.getList(data.contains("Live")?"Live":"Creatures",10)) {
            var body=((CompoundTag)row).getCompound("Body");
            registry(body.getString("id"),BuiltInRegistries.ENTITY_TYPE);
            nested(body);
            actor(body.getString("id"),FilmObjects.identity((CompoundTag)row));
        }
        for (Tag row:data.getList("AnimalTracks",10)) {
            var track=(CompoundTag)row;
            registry(track.getString("Mob"),BuiltInRegistries.ENTITY_TYPE);
            for (var raw:track.getList(PhotoLook.KEY,10)) {
                String type=((CompoundTag)raw).getString("View");
                if (type.contains(":")) registry(type,BuiltInRegistries.ENTITY_TYPE);
                var outfit=PhotoMob.read((CompoundTag)raw);
                if (!outfit.isEmpty()) for (var slot:PhotoMob.SLOTS)
                    registry(outfit.getString(PhotoMob.slot(slot)),BuiltInRegistries.ITEM);
            }
            if (track.hasUUID("Key")) actor(track.getString("Mob"),FilmObjects.actorId(track));
        }
        for (Tag row:data.getList("Chunks",10)) {
            var base=((CompoundTag)row).getCompound(((CompoundTag)row).contains("Now")?"Now":"Base");
            for (Tag state:base.getList("Palette",10)) block((CompoundTag)state);
            nested(base.getList("Blocks",10));
        }
        for (Tag row:data.getList("Changes",10)) {
            var event=(CompoundTag)row;
            block(event.getCompound("From"));
            block(event.getCompound("To"));
            nested(event.getCompound("Prev"));
            nested(event.getCompound("Next"));
        }
        for (Tag row:data.getList(PhotoProps.KEY,10)) {
            var prop=(CompoundTag)row;
            registry(prop.getString("Item"),BuiltInRegistries.ITEM);
            if (prop.getInt("Kind")==PhotoProps.FALL) block(prop.getCompound("Falling"));
        }
        for (var source:List.of("Frames","Portrait")) for (Tag row:data.getList(source,10)) {
            var frame=(CompoundTag)row;
            if (frame.contains("Mob")) {
                registry(frame.getString("Mob"),BuiltInRegistries.ENTITY_TYPE);
                if (frame.hasUUID("Key")) actor(frame.getString("Mob"),FilmObjects.actorId(frame));
            }
            for (String key:frame.getAllKeys()) if (key.equals("Hand") || key.equals("Exchange") || key.startsWith("Wear"))
                registry(frame.getString(key),BuiltInRegistries.ITEM);
        }
    }

    private final Map<UUID,String> actors=new HashMap<>();
    private void actor(String type,UUID id) {
        if (models.size()>=FilmArt.COUNT || type.equals(actors.put(id,type)) ||
                !FilmObjects.foreign(ResourceLocation.tryParse(type))) return;
        var spec=new CompoundTag();
        spec.putString("Type",type);
        spec.putUUID("Who",id);
        models.put(FilmObjects.mobKey(type,id),spec);
    }
    private void block(CompoundTag state) {
        String name=state.getString("Name");
        if (modelsOnly && local(name)) return;
        if (!modelsOnly) registry(name,BuiltInRegistries.BLOCK);
        if (FilmObjects.foreign(ResourceLocation.tryParse(name)) && models.size()<FilmArt.COUNT)
            models.putIfAbsent(FilmObjects.blockKey(state),state);
    }
    private static boolean local(String name) {
        return name.startsWith("minecraft:") || name.startsWith("abovethememe:") || name.indexOf(':')<=0;
    }
    private void registry(String value,net.minecraft.core.Registry<?> registry) {
        // The shutter requests artwork only. Export also needs the full dependency manifest.
        if (value.isEmpty() || modelsOnly && (registry!=BuiltInRegistries.ITEM || local(value))) return;
        var id=ResourceLocation.tryParse(value);
        if (id==null) return;
        if (registry==BuiltInRegistries.ITEM && FilmObjects.foreign(id) && models.size()<FilmArt.COUNT)
            models.computeIfAbsent("i/"+id,k->new CompoundTag());
        if (modelsOnly) return;
        mods.add(id.getNamespace());
        if (!registry.containsKey(id)) missing.add(id.toString());
    }
    private void nested(Tag tag) {
        if (tag instanceof ListTag list) {
            for (Tag value:list) nested(value);
        } else if (tag instanceof CompoundTag compound) {
            if (compound.contains("Count") || compound.contains("count") || compound.contains("components",10))
                registry(compound.getString("id"),BuiltInRegistries.ITEM);
            if (!modelsOnly && compound.contains("x") && compound.contains("y") && compound.contains("z") && compound.contains("id"))
                registry(compound.getString("id"),BuiltInRegistries.BLOCK_ENTITY_TYPE);
            for (String key:compound.getAllKeys()) nested(compound.get(key));
        }
    }
    // A bundle may point back into this print. It never grants access to an unrelated
    // album, a real player's membership, or an issued shell from another save.
    static void remap(CompoundTag data,UUID oldId,UUID newId) {
        for (String key:List.of("Chunks","Creatures","Changes")) links(data.get(key),oldId,newId,false);
    }
    // A recording can show a mined player or a filled bucket, never become a second
    // physical handle to the same player. Only visit copies, not the shared buffer or live room.
    static void imprint(Tag value) { links(value,null,null,false); }

    private static void links(Tag value,UUID oldId,UUID newId,boolean paper) {
        if (value instanceof ListTag rows) {
            for (Tag t:rows) links(t,oldId,newId,paper);
        } else if (value instanceof CompoundTag n) {
            if (n.contains("id")) paper=n.getString("id").equals("abovethememe:living_photo");
            if (oldId!=null) for (String key:List.of("Photo",PhotoMounts.WINDOW,"OobWindowId")) if (n.hasUUID(key) && (paper || !key.equals("Photo"))) {
                if (oldId.equals(n.getUUID(key))) n.putUUID(key,newId);
                else n.remove(key);
            }
            if (n.hasUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN)) {
                n.remove(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN);
                n.remove(PlayerBlockCaptivityManager.TAG_LIVE_CAPTURED_PLAYER);
            }
            if (n.hasUUID(LivingLiquefactionHandler.TAG_LIQUID_PLAYER_TOKEN)) {
                n.remove(LivingLiquefactionHandler.TAG_LIQUID_PLAYER_TOKEN);
                n.remove(LivingLiquefactionHandler.TAG_LIQUID_PLAYER_UUID);
                n.remove(LivingLiquefactionHandler.TAG_LIQUID_PLAYER_NAME);
            }
            n.remove("OobGuest");
            n.remove("OobPhotoRoom");
            if (n.hasUUID("abovethememe:shell") || n.hasUUID("abovethememe:egg_case")) {
                n.remove("abovethememe:shell");
                n.remove("abovethememe:egg_case");
                n.remove("abovethememe:entangled_shell");
                n.putBoolean("abovethememe:egg_imprint",true);
                if (n.getString("sealed_anomaly").equals("quantum_eggs")) n.remove("sealed_anomaly");
            }
            for (String k:n.getAllKeys()) links(n.get(k),oldId,newId,paper);
        }
    }

    void manifest(CompoundTag data) {
        var list=new ListTag();
        for (String mod:mods) list.add(StringTag.valueOf(mod));
        data.put("Namespaces",list);
    }
    // The file name and exported copy number do not identify the recording.
    static String digest(CompoundTag data) throws IOException {
        try {
            var hash=MessageDigest.getInstance("SHA-256");
            try (var out=new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(),hash))) {
                CompoundTag body=new CompoundTag();
                for (String key:data.getAllKeys()) if (!key.equals("Id") && !key.equals("Fingerprint"))
                    body.put(key,data.get(key));
                canonical(body,out);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    // CompoundTag has no guaranteed key iteration order after disk or network I/O.
    private static void canonical(Tag value,DataOutput out) throws IOException {
        out.writeByte(value.getId());
        if (value instanceof CompoundTag t) {
            out.writeInt(t.size());
            for (String key:new TreeSet<>(t.getAllKeys())) { out.writeUTF(key); canonical(t.get(key),out); }
        } else if (value instanceof ListTag list) {
            out.writeInt(list.size());
            for (Tag t:list) canonical(t,out);
        } else value.write(out);
    }
    static CompoundTag waiting(CompoundTag data,String reason) {
        var card=new CompoundTag();
        card.putUUID("Id",data.getUUID("Id"));
        for (String key:List.of("Author","Date","DayTime","Taken"))
            if (data.contains(key)) card.put(key,data.get(key).copy());
        card.putBoolean("Ordinary",true);
        card.putString("Waiting",reason.substring(0,Math.min(360,reason.length())));
        var title=data.getString("Title");
        card.putString("Title","[待补齐] "+title.substring(0,Math.min(128,title.length())));
        if (data.getByteArray("Cover").length==PhotoCatalog.BYTES) card.put("Cover",data.get("Cover"));
        return card;
    }
}

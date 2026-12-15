package com.abovethememe.photo;

import java.util.*;
import java.io.*;
import java.security.*;
import net.minecraft.nbt.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Inspect registry keys without instantiating the items, entities or block entities in a package. */
final class PhotoContents {
    final Set<String> mods=new TreeSet<>(), missing=new TreeSet<>();

    PhotoContents(CompoundTag data) {
        for (Tag row:data.getList("Chunks",10)) {
            var base=((CompoundTag)row).getCompound("Base");
            for (Tag state:base.getList("Palette",10)) block((CompoundTag)state);
            nested(base.getList("Blocks",10));
        }
        for (Tag row:data.getList("Creatures",10)) {
            var body=((CompoundTag)row).getCompound("Body");
            registry(body.getString("id"),BuiltInRegistries.ENTITY_TYPE);
            nested(body);
        }
        for (Tag row:data.getList("Changes",10)) {
            var event=(CompoundTag)row;
            block(event.getCompound("From"));
            block(event.getCompound("To"));
            nested(event.getCompound("Prev"));
            nested(event.getCompound("Next"));
        }
        for (Tag row:data.getList("Frames",10)) {
            var frame=(CompoundTag)row;
            for (String key:frame.getAllKeys()) if (key.equals("Hand") || key.startsWith("Wear"))
                registry(frame.getString(key),BuiltInRegistries.ITEM);
        }
    }

    private void block(CompoundTag state) { registry(state.getString("Name"),BuiltInRegistries.BLOCK); }
    private void registry(String value,net.minecraft.core.Registry<?> registry) {
        if (value.isEmpty()) return;
        var id=ResourceLocation.tryParse(value);
        if (id==null) return;
        mods.add(id.getNamespace());
        if (!registry.containsKey(id)) missing.add(id.toString());
    }
    private void nested(Tag tag) {
        if (tag instanceof ListTag list) {
            for (Tag value:list) nested(value);
        } else if (tag instanceof CompoundTag compound) {
            if (compound.contains("Count") || compound.contains("count"))
                registry(compound.getString("id"),BuiltInRegistries.ITEM);
            if (compound.contains("x") && compound.contains("y") && compound.contains("z") && compound.contains("id"))
                registry(compound.getString("id"),BuiltInRegistries.BLOCK_ENTITY_TYPE);
            for (String key:compound.getAllKeys()) nested(compound.get(key));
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
        card.putBoolean("Ordinary",true);
        card.putString("Waiting",reason.substring(0,Math.min(360,reason.length())));
        var title=data.getString("Title");
        card.putString("Title","[待补齐] "+title.substring(0,Math.min(128,title.length())));
        if (data.getByteArray("Cover").length==PhotoCatalog.BYTES) card.put("Cover",data.get("Cover"));
        return card;
    }
}

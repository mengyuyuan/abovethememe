package com.abovethememe.photo;

import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;

/** Request artwork only for the entries on the server's negative. Each reply is single-use. */
final class FilmLink {
    private static final Map<ServerPlayer,Request> pending=new WeakHashMap<>();
    private static final Map<ServerPlayer,Map<UUID,Delivery>> delivered=new WeakHashMap<>();
    private record Delivery(int revision,Set<String> keys) {}

    private static final class Request {
        final UUID token=UUID.randomUUID();
        final Photo photo;
        final Map<String,CompoundTag> wanted;
        final long expiry;
        final Parts parts=new Parts();
        int size;
        boolean export;
        Request(Photo f,Map<String,CompoundTag> keys) {
            photo=f;
            wanted=keys;
            expiry=Photos.current.now()+200;
            size=FilmArt.used(f.film.art());
        }
    }
    static final class Parts {
        private String current="";
        private int part;
        private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] add(String key,CompoundTag tag) {
            int index=tag.getInt("Part");
            byte[] data=tag.getByteArray("Data");
            if (index==0) { current=key; part=0; bytes.reset(); }
            if (index!=part || !current.equals(key) || data.length<1 || data.length>FilmArt.PART ||
                    bytes.size()+data.length>FilmArt.MAX) return null;
            bytes.writeBytes(data);
            part++;
            if (!tag.getBoolean("Last")) return null;
            current="";
            return bytes.toByteArray();
        }
    }
    static void split(UUID id,String key,byte[] data,Consumer<CompoundTag> send) {
        for (int off=0;off<data.length;off+=FilmArt.PART) {
            var tag=new CompoundTag();
            tag.putUUID("Id",id);
            tag.putString("Key",key);
            tag.putInt("Part",off/FilmArt.PART);
            int end=Math.min(off+FilmArt.PART,data.length);
            tag.putBoolean("Last",end==data.length);
            tag.putByteArray("Data",Arrays.copyOfRange(data,off,end));
            send.accept(tag);
        }
    }

    static void ask(ServerPlayer p,Photo f,boolean export) {
        if (f.flat()) { if (export) write(p,f); return; }
        var prev=pending.get(p);
        if (prev!=null && prev.photo==f) { prev.export|=export; return; }
        if (export) Scene.store(f,Photos.current.studio());
        f.props.save(f.data);
        var keys=new PhotoContents(f.data).models;
        keys.keySet().removeIf(k->k.length()>320 || f.film.art().contains(k));
        if (keys.isEmpty()) { if (export) write(p,f); return; }
        if (prev!=null) finish(p,prev);
        var ask=new Request(f,keys);
        ask.export=export;
        pending.put(p,ask);
        var rows=new ListTag();
        for (var e:keys.entrySet()) {
            var row=new CompoundTag();
            row.putString("Key",e.getKey());
            row.put("Spec",e.getValue());
            rows.add(row);
        }
        var packet=new CompoundTag();
        packet.putUUID("Id",ask.token);
        packet.put("Rows",rows);
        PhotoActions.send(p,"filmAsk",packet);
    }
    static void reply(ServerPlayer p,CompoundTag packet) {
        var r=pending.get(p);
        if (r==null || !packet.hasUUID("Id") || !r.token.equals(packet.getUUID("Id"))) return;
        if (packet.getBoolean("Done")) { finish(p,r); return; }
        String key=packet.getString("Key");
        if (!r.wanted.containsKey(key)) return;
        byte[] data=r.parts.add(key,packet);
        if (data==null) return;
        r.wanted.remove(key);
        if (r.size+data.length>FilmArt.TOTAL || r.photo.film.art().size()>=FilmArt.COUNT ||
                FilmArt.read(data)==null || r.photo.film.art().contains(key)) return;
        r.size+=data.length;
        r.photo.film.received(key,data);
        r.photo.lastUse=Photos.current.now();
        r.photo.dirty=true;
    }
    static void tick(ServerPlayer p) {
        var r=pending.get(p);
        if (r==null) return;
        r.photo.lastUse=Photos.current.now();
        if (Photos.current.now()>=r.expiry) finish(p,r);
    }
    static void forget(ServerPlayer p) { pending.remove(p); delivered.remove(p); }
    static void clear() { pending.clear(); delivered.clear(); }
    private static void finish(ServerPlayer p,Request r) {
        pending.remove(p);
        if (r.photo.dirty) Photos.current.album.save(r.photo);
        if (r.export) write(p,r.photo);
    }
    private static void write(ServerPlayer p,Photo f) {
        try {
            var file=Photos.current.album.export(f);
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("已导出到 config/abovethememe/photos/exported/"+file.getFileName()));
        } catch (IOException e) {
            com.abovethememe.AboveTheMemeMod.LOGGER.warn("Unable to export photo {}",f.id,e);
            Photos.message(p,"照片包写入失败，请查看日志");
        }
    }

    static void show(ServerPlayer p,Photo f) {
        AvatarLink.show(p,f);
        var cache=delivered.computeIfAbsent(p,k->new LinkedHashMap<>(8,.75f,true));
        var previous=cache.get(f.id);
        if (previous!=null && previous.revision==f.film.revision) return;
        if (previous==null && cache.size()>=4) cache.remove(cache.keySet().iterator().next());
        Set<String> sent=previous==null?new HashSet<>():previous.keys;
        cache.put(f.id,new Delivery(f.film.revision,sent));
        var tag=new CompoundTag();
        tag.putUUID("Id",f.id);
        tag.put("Slots",f.film.palette());
        PhotoActions.send(p,"filmSlots",tag);
        var art=f.film.art();
        for (String k:art.getAllKeys()) {
            if (k.startsWith("i/") && !FilmObjects.absent(k.substring(2),BuiltInRegistries.ITEM)) continue;
            if (k.startsWith("e/") && !f.film.extras.contains(k) &&
                    !FilmObjects.absent(k.substring(2).split("#",2)[0],BuiltInRegistries.ENTITY_TYPE)) continue;
            if (k.startsWith("b/") && !f.film.hasSlot(k)) continue;
            if (!sent.add(k)) continue;
            split(f.id,k,art.getByteArray(k),part->PhotoActions.send(p,"filmPart",part));
        }
    }
}

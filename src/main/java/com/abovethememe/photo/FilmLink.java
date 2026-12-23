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
    private record Delivery(int revision,Set<String> keys,FilmStream.Sent poses) {}

    private static final class Request {
        final UUID token=UUID.randomUUID();
        final Photo photo;
        final Map<String,CompoundTag> wanted;
        final long expiry;
        final Parts parts=new Parts();
        boolean export;
        Request(Photo f,Map<String,CompoundTag> keys) {
            photo=f;
            wanted=keys;
            expiry=Photos.current.now()+200;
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
        // Put people before scenery, even when the block palette alone fills the artwork limit.
        var keys=new LinkedHashMap<String,CompoundTag>();
        var shot=export || f.takes.isEmpty()?null:f.takes.get(f.takes.size()-1);
        if (shot!=null) {
            // A bystander or the photographer may only have frames in an earlier segment.
            for (var player:p.serverLevel().players()) {
                var who=player.getUUID();
                if (player!=p && !shot.subjects.contains(who) && !shot.owns(shot.mapped(p.serverLevel(),player.chunkPosition().toLong()))) continue;
                var spec=new CompoundTag();
                spec.putUUID("Who",who);
                spec.putString("Type","minecraft:player");
                keys.put("s/"+who,spec);
                keys.put(FilmObjects.mobKey("minecraft:player",who),spec);
                if (keys.size()>=FilmArt.COUNT) break;
            }
            // A vanilla actor can wear an animated mod item. Sample the wearer
            // in its actual pose, independently of the standalone item icon.
            for (var who:shot.subjects) {
                if (keys.size()>=FilmArt.COUNT) break;
                var actor=p.serverLevel().getEntity(who);
                if (actor==null || actor instanceof ServerPlayer || !FilmObjects.foreignEquipment(actor)) continue;
                var type=BuiltInRegistries.ENTITY_TYPE.getKey(actor.getType()).toString();
                var spec=new CompoundTag();
                spec.putUUID("Who",who);
                spec.putString("Type",type);
                keys.putIfAbsent(FilmObjects.mobKey(type,who),spec);
            }
        }
        PhotoContents.models(f.data).forEach((key,spec)->{
            if (keys.size()<FilmArt.COUNT) keys.putIfAbsent(key,spec);
        });
        var watch=new HashSet<String>();
        if (shot!=null && (shot.before>0 || shot.outside && shot.after>0))
            keys.forEach((k,s)->{
                if (k.startsWith("e/") && s.hasUUID("Who") && (s.getString("Type").equals("minecraft:player") || shot.subjects.contains(s.getUUID("Who")) ||
                        f.film.extras.contains(k) && f.frames.getOrDefault(0,List.of()).stream().anyMatch(row->
                                row.getInt("Take")==shot.index && row.getBoolean("FilmObject") &&
                                s.getUUID("Who").equals(FilmObjects.actorId(row))))) watch.add(k);
            });
        if (shot!=null) for (var key:keys.keySet()) if (key.startsWith("s/")) watch.add(key);
        keys.keySet().removeIf(k->k.length()>320 || f.film.art().contains(k) && !watch.contains(k));
        if (keys.isEmpty() && shot==null) { if (export) write(p,f); return; }
        if (prev!=null) finish(p,prev);
        var ask=new Request(f,keys);
        ask.export=export;
        pending.put(p,ask);
        var rows=new ListTag();
        for (var e:keys.entrySet()) {
            var row=new CompoundTag();
            row.putString("Key",e.getKey());
            row.put("Spec",e.getValue());
            if (watch.contains(e.getKey())) {
                row.putBoolean("Observe",true);
                if (f.film.art().contains(e.getKey())) row.putBoolean("Reuse",true);
            }
            rows.add(row);
        }
        var packet=new CompoundTag();
        packet.putUUID("Id",ask.token);
        packet.put("Rows",rows);
        if (shot!=null) FilmStream.open(p,shot,ask.token,watch,packet);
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
        if (FilmArt.used(r.photo.film.art())+data.length>FilmArt.TOTAL || r.photo.film.art().size()>=FilmArt.COUNT ||
                !FilmArt.valid(key,data) || r.photo.film.art().contains(key)) return;
        r.photo.film.received(key,data);
        r.photo.lastUse=Photos.current.now();
        r.photo.dirty=true;
    }
    static void tick(ServerPlayer p) {
        FilmStream.tick(p);
        var r=pending.get(p);
        if (r==null) return;
        r.photo.lastUse=Photos.current.now();
        if (Photos.current.now()>=r.expiry) finish(p,r);
    }
    static void rebind(ServerPlayer old,ServerPlayer next) {
        if (old==next || !old.getUUID().equals(next.getUUID())) return;
        var request=pending.remove(old);
        if (request!=null) pending.put(next,request);
        var cache=delivered.remove(old);
        if (cache!=null) delivered.put(next,cache);
        FilmStream.rebind(old,next);
    }
    static void forget(ServerPlayer p) { pending.remove(p); delivered.remove(p); FilmStream.forget(p); }
    static void clear() { pending.clear(); delivered.clear(); FilmStream.clear(); }
    private static void finish(ServerPlayer p,Request r) {
        pending.remove(p);
        if (r.photo.dirty) Photos.current.album.save(r.photo);
        if (r.export) write(p,r.photo);
    }
    private static void write(ServerPlayer p,Photo f) {
        try {
            var file=Photos.current.album.export(f);
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(exportMessage(file)));
        } catch (IOException e) {
            com.abovethememe.AboveTheMemeMod.LOGGER.warn("Unable to export photo {}",f.id,e);
            Photos.message(p,"照片包写入失败，请查看日志");
        }
    }

    static String exportMessage(java.nio.file.Path file) {
        String path="已导出到 config/abovethememe/photos/exported/"+file.getFileName();
        try {
            return path+"  ·  "+fileSize(java.nio.file.Files.size(file));
        } catch (IOException ignored) {
            return path; // The export has succeeded even if a sync tool has moved it.
        }
    }
    static String fileSize(long bytes) {
        if (bytes<1000) return bytes+" B";
        if (bytes<1_000_000) return String.format(Locale.ROOT,"%.1f KB",bytes/1000d);
        return String.format(Locale.ROOT,"%.2f MB",bytes/1_000_000d);
    }

    static void show(ServerPlayer p,Photo f,CompoundTag message,net.minecraft.world.phys.Vec3 eye) {
        f.film.skins.project(message,f.time);
        var sent=artwork(p,f);
        FilmStream.window(p,f,message,sent);
        sent.dust.send(p,f,message,eye);
    }
    private static FilmStream.Sent artwork(ServerPlayer p,Photo f) {
        AvatarLink.show(p,f);
        var cache=delivered.computeIfAbsent(p,k->new LinkedHashMap<>(8,.75f,true));
        var previous=cache.get(f.id);
        if (previous!=null && previous.revision==f.film.revision) return previous.poses;
        if (previous==null && cache.size()>=4) cache.remove(cache.keySet().iterator().next());
        Set<String> sent=previous==null?new HashSet<>():previous.keys;
        var poses=previous==null?new FilmStream.Sent():previous.poses;
        cache.put(f.id,new Delivery(f.film.revision,sent,poses));
        var tag=new CompoundTag();
        tag.putUUID("Id",f.id);
        tag.put("Slots",f.film.palette());
        PhotoActions.send(p,"filmSlots",tag);
        var art=f.film.art();
        for (String k:art.getAllKeys()) {
            if (k.startsWith("v/")) continue; // Delivered by the pose window at its first appearance.
            if (k.startsWith("i/") && !FilmObjects.absent(k.substring(2),BuiltInRegistries.ITEM)) continue;
            if (k.startsWith("e/") && !k.startsWith("e/minecraft:player#") && !f.film.extras.contains(k) && !f.motion.animated(k) &&
                    !FilmObjects.absent(k.substring(2).split("#",2)[0],BuiltInRegistries.ENTITY_TYPE)) continue;
            if (k.startsWith("b/") && !f.film.needsMesh(k)) continue;
            if (!sent.add(k)) continue;
            split(f.id,k,art.getByteArray(k),part->PhotoActions.send(p,"filmPart",part));
        }
        return poses;
    }
}

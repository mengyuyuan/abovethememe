package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.PhotoPacket;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** One catalog per running server. The original chunks are immutable; working versions live next to them. */
final class Album {
    private final Path root;
    private final Map<UUID,CompoundTag> cards = new LinkedHashMap<>();
    final Map<UUID,Photo> active = new LinkedHashMap<>();
    private final Map<UUID,Integer> slots = new HashMap<>();
    private final Map<Path,java.nio.file.attribute.FileTime> seen = new HashMap<>();
    private final Map<String,UUID> fingerprints=new HashMap<>();
    private final Map<UUID,CompoundTag> priorEditions=new HashMap<>();
    private static final List<String> EDITION=List.of("Portrait","Cuts");
    private final Map<UUID,CompoundTag> waiting=new HashMap<>();

    boolean hasPrints() { return !cards.isEmpty() || !active.isEmpty(); }
    boolean known(UUID id) { return active.containsKey(id) || cards.containsKey(id) && !waiting.containsKey(id); }

    CompoundTag pending(UUID id) { return waiting.get(id); }
    String renamed(UUID id) {
        var card=cards.get(id);
        return card!=null && card.getBoolean("Renamed")?card.getString("Title"):null;
    }
    private final ExecutorService writer = Executors.newSingleThreadExecutor(task -> {
        Thread t = new Thread(task,"OOB photo writer");
        t.setDaemon(true);
        return t;
    });
    Album(Path root) { this.root = root; }

    private Path file(UUID id) { return root.resolve("library").resolve(id+".nbt"); }
    private Path meta(UUID id) { return root.resolve("library").resolve(id+".card"); }
    private int slot(UUID id) { return slots.computeIfAbsent(id,k -> slots.size()); }

    void open() {
        try {
            Files.createDirectories(root.resolve("library"));
            try (var entries=Files.newDirectoryStream(root.resolve("library"),"*.card")) {
                for (Path path : entries) {
                    try {
                        CompoundTag card = PhotoPort.read(path);
                        UUID id = card.getUUID("Id");
                        if (Files.isRegularFile(file(id))) {
                            cards.put(id,card);
                            if (card.contains("Fingerprint")) fingerprints.put(card.getString("Fingerprint"),id);
                        }
                    } catch (Exception e) { warn(path,e); }
                }
            }
        } catch (IOException e) { warn(root,e); }
        scan();
    }

    boolean scan() {
        boolean changed = false;
        try (var entries=Files.newDirectoryStream(root,"*.oobphoto")) {
            for (Path path : entries) {
                if (Files.isSymbolicLink(path) || !Files.isRegularFile(path)) continue;
                try {
                    var modified=Files.getLastModifiedTime(path);
                    if (modified.equals(seen.put(path,modified))) continue;
                    CompoundTag data=PhotoPort.read(path);
                    PhotoBlade.portable(data);
                    if (!"OOB_PHOTO_1".equals(data.getString("Format")) || !data.hasUUID("Id"))
                        throw new IOException("Unrecognised photo format");
                    if (data.contains("Segments")) throw new IOException("Incomplete photo package");
                    String digest=PhotoContents.digest(data);
                    UUID known=fingerprints.get(digest);
                    if (known!=null) {
                        // Older libraries retained the fingerprint but no immutable copy of these two fields.
                        // A matching package can repair the baseline without loading a sleeping photograph.
                        if (!waiting.containsKey(known) && !cards.get(known).getBoolean("EditionSaved")
                                && EDITION.stream().anyMatch(data::contains)) {
                            var prior=new CompoundTag();
                            for (String key:EDITION) if (data.contains(key)) prior.put("Initial"+key,data.get(key));
                            priorEditions.put(known,prior);
                            if (active.containsKey(known)) recover(active.get(known));
                        }
                        continue;
                    }
                    UUID id=data.getUUID("Id");
                    UUID previousId=id;
                    if (cards.containsKey(id)) {
                        id=UUID.nameUUIDFromBytes(HexFormat.of().parseHex(digest));
                        if (cards.containsKey(id)) continue;
                        data.putUUID("Id",id);
                    }
                    String reason="";
                    if (!PhotoPort.VERSION.equals(data.getString("Version"))) reason="需要游戏版本 "+data.getString("Version");
                    else { FilmArt.clean(data); AvatarData.clean(data); }
                    if (!reason.isEmpty()) {
                        var card=PhotoContents.waiting(data,reason);
                        waiting.put(id,card);
                        cards.put(id,card);
                        fingerprints.put(digest,id);
                        changed=true;
                        continue;
                    }
                    PhotoContents.remap(data,previousId,id);
                    data.putString("Fingerprint",digest);
                    data.remove("Origin");
                    data.remove("Takes");
                    data.remove("Developing");
                    for (Tag t:data.getList("Chunks",10)) ((CompoundTag)t).remove("Take");
                    // The recipient resets to this edition, including pre-existing cuts and the last portrait.
                    for (var key:EDITION) {
                        data.remove("Initial"+key);
                        if (data.contains(key)) data.put("Initial"+key,data.get(key).copy());
                    }
                    data.putInt("After",data.getInt("End"));
                    Photo f = new Photo(data,slot(id));
                    if ((!f.flat() && f.terrain.isEmpty()) || data.getByteArray("Cover").length > 20000)
                        throw new IOException("Incomplete photo");
                    Scene.validate(f);
                    f.dirty=true;
                    fingerprints.put(digest,id);
                    active.put(id,f);
                    save(f);
                    changed=true;
                } catch (Exception e) { seen.remove(path); warn(path,e); }
            }
        } catch (IOException e) { warn(root,e); }
        return changed;
    }

    Photo create(CompoundTag tag) {
        UUID id=UUID.randomUUID();
        tag.putUUID("Id",id);
        tag.putString("Format","OOB_PHOTO_1");
        tag.putString("Version",PhotoPort.VERSION);
        Photo f=new Photo(tag,slot(id));
        active.put(id,f);
        f.dirty=true;
        return f;
    }

    private void recover(Photo f) {
        var original=priorEditions.remove(f.id);
        if (original==null) return;
        for (String key:original.getAllKeys()) f.data.put(key,original.get(key));
        f.dirty=true;
    }

    Photo get(UUID id) {
        if (id==null || waiting.containsKey(id)) return null;
        Photo f=active.get(id);
        if (f!=null || !cards.containsKey(id)) return f;
        try {
            CompoundTag data=PhotoPort.read(file(id));
            if (!id.equals(data.getUUID("Id")) || !PhotoPort.VERSION.equals(data.getString("Version"))) return null;
            PhotoSegments.expand(root.resolve("segments"),data);
            FilmArt.clean(data);
            AvatarData.clean(data);
            f=new Photo(data,slot(id));
            PhotoTake.resume(f);
            recover(f);
            active.put(id,f);
            return f;
        } catch (Exception e) { warn(file(id),e); return null; }
    }

    void resume(UUID origin) {
        for (var e: cards.entrySet()) {
            var c=e.getValue();
            if (c.contains("Developing")) {
                for (Tag t:c.getList("Developing",10)) if (origin.equals(((CompoundTag)t).getUUID("Origin"))) get(e.getKey());
            } else if (c.hasUUID("Origin") && c.getUUID("Origin").equals(origin) &&
                    c.getInt("End") < c.getInt("After")) get(e.getKey());
        }
    }

    private static void warn(Path path,Exception e) {
        AboveTheMemeMod.LOGGER.error("Could not read or store photo {}",path,e);
    }
    static void write(Path dest,CompoundTag tag) throws IOException {
        Files.createDirectories(dest.getParent());
        var temp=Files.createTempFile(dest.getParent(),"photo-", ".tmp");
        try {
            PhotoPort.write(tag,temp);
            try { Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
    void save(Photo f) {
        if (!f.dirty) return;
        f.commit();
        var card=f.card();
        if (f.data.hasUUID("Origin")) card.putUUID("Origin", f.data.getUUID("Origin"));
        if (f.data.contains("Developing")) card.put("Developing",f.data.get("Developing").copy());
        if (f.data.contains("Fingerprint")) {
            card.putString("Fingerprint",f.data.getString("Fingerprint"));
            if (EDITION.stream().anyMatch(k->f.data.contains("Initial"+k))) card.putBoolean("EditionSaved",true);
        }
        cards.put(f.id,card);
        var snapshot=PhotoSegments.snapshot(f.data);
        f.dirty=false;
        f.saves.incrementAndGet();
        writer.execute(() -> {
            try {
                PhotoSegments.pack(root.resolve("segments"),snapshot);
                write(file(f.id),snapshot);
                write(meta(f.id),card);
            }
            catch (Exception e) { warn(file(f.id),e); f.dirty=true; }
            finally { f.saves.decrementAndGet(); }
        });
    }

    Path export(Photo f) throws IOException {
        f.commit();
        CompoundTag copy=f.data.copy();
        copy.remove("Fingerprint");
        copy.remove("InitialPortrait");
        copy.remove("InitialCuts");
        copy.remove("Origin");
        copy.remove("StudioOrigin");
        copy.remove("Takes");
        for (var raw:copy.getList("AnimalTracks",10)) {
            var track=(CompoundTag)raw;
            if (track.contains("Take")) track.putInt("CueTake",track.getInt("Take"));
            track.remove("Take");
        }
        copy.remove("Developing");
        copy.remove("VisitSnapshot");
        for (Tag t:copy.getList("Chunks",10)) ((CompoundTag)t).remove("Take");
        copy.putInt("Time",0);
        copy.putInt("After",f.end);
        UUID id=UUID.randomUUID();
        copy.putUUID("Id",id);
        for (Tag t:copy.getList("Chunks",10)) {
            CompoundTag c=(CompoundTag)t;
            if (c.contains("Now")) {
                c.put("Base",c.get("Now"));
                c.putInt("BaseTime",c.getInt("Cursor"));
                c.remove("Now");
                c.remove("Cursor");
            }
        }
        copy.putLongArray("InitialEdits",copy.getLongArray("Edited"));
        if (copy.contains("Live")) {
            copy.put("Creatures",copy.get("Live"));
            copy.remove("Live");
        }
        Path path=root.resolve("exported").resolve("photo-"+id+".oobphoto");
        Scene.makePortable(copy);
        PhotoBlade.portable(copy);
        PhotoContents.remap(copy,f.id,id);
        new PhotoContents(copy).manifest(copy);
        Scene.validate(new Photo(copy,0));
        write(path,copy);
        return path;
    }

    private int checkedAt=-1;
    // Only the local server directory is read. A client opening its creative inventory
    // never sends a file or a file name, even when the server is dedicated.
    void discover(net.minecraft.server.MinecraftServer server) {
        if (checkedAt==server.getTickCount()) return;
        checkedAt=server.getTickCount();
        int before=cards.size();
        if (!scan()) return;
        var additions=cards.values().stream().skip(before).toList();
        for (var player:server.getPlayerList().getPlayers()) {
            for (var card:additions) sendCard(player,card);
            ModNetwork.sendToPlayer(player,new PhotoPacket("refresh",new CompoundTag()));
        }
    }

    private void sendCard(ServerPlayer p,CompoundTag card) {
        var visible=card.copy();
        for (String key:List.of("Origin","Developing","Fingerprint","EditionSaved")) visible.remove(key);
        ModNetwork.sendToPlayer(p,new PhotoPacket("card",visible));
    }

    void sync(ServerPlayer p) {
        FilmLink.forget(p);
        AvatarLink.forget(p);
        ModNetwork.sendToPlayer(p,new PhotoPacket("clear",new CompoundTag()));
        for (var card:cards.values()) sendCard(p,card);
        ModNetwork.sendToPlayer(p,new PhotoPacket("refresh",new CompoundTag()));
    }
    void close() {
        active.values().forEach(this::save);
        writer.shutdown();
        try { writer.awaitTermination(30,TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}

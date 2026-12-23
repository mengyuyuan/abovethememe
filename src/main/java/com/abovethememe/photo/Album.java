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
    private final PhotoVault vault;
    private final Map<UUID,CompoundTag> cards = new LinkedHashMap<>();
    final Map<UUID,Photo> active = new LinkedHashMap<>();
    private final Map<UUID,Integer> slots = new HashMap<>();
    private final Map<Path,java.nio.file.attribute.FileTime> seen = new HashMap<>();
    private final Map<String,UUID> fingerprints=new HashMap<>();
    private final Map<UUID,CompoundTag> priorEditions=new HashMap<>();
    private static final List<String> EDITION=List.of("Portrait","Cuts");
    private final Map<UUID,CompoundTag> waiting=new HashMap<>();
    private final Map<UUID,CompoundTag> bins=new HashMap<>();

    boolean hasPrints() { return !cards.isEmpty() || !active.isEmpty(); }
    boolean known(UUID id) { return active.containsKey(id) || cards.containsKey(id) && !waiting.containsKey(id); }

    CompoundTag pending(UUID id) { return waiting.get(id); }
    String renamed(UUID id) {
        var card=cards.get(id);
        return card!=null && card.getBoolean("Renamed")?card.getString("Title"):null;
    }
    private static ExecutorService worker(String name) {
        return Executors.newSingleThreadExecutor(task -> {
            Thread t = new Thread(task,name);
            t.setDaemon(true);
            return t;
        });
    }
    private final ExecutorService writer=worker("OOB photo writer");
    private final ExecutorService archive=worker("OOB photo backup");
    private final Set<UUID> queued=ConcurrentHashMap.newKeySet();
    private void protect(UUID id) {
        if (queued.add(id)) archive.execute(()->{
            queued.remove(id);
            vault.protect(id);
        });
    }
    Album(Path root) { this.root=root; vault=new PhotoVault(root); }

    private Path file(UUID id) { return vault.film(id); }
    private Path meta(UUID id) { return root.resolve("library").resolve(id+".card"); }
    private int slot(UUID id) { return slots.computeIfAbsent(id,k -> slots.size()); }

    // Even an unreadable or different-version negative owns its filename.
    private boolean occupied(UUID id) {
        return cards.containsKey(id) || active.containsKey(id) ||
                Files.exists(file(id),LinkOption.NOFOLLOW_LINKS) || Files.exists(vault.spare(id),LinkOption.NOFOLLOW_LINKS);
    }

    // Paper is a reference, just like the creative tab. Loading every strip of a
    // long recording on the server thread can wait until somebody actually opens it.
    boolean printable(UUID id) {
        return active.containsKey(id) || known(id) && (PhotoVault.regular(file(id)) || PhotoVault.regular(vault.spare(id)));
    }

    void open() {
        // Enumerate negatives, not just the disposable index. Restore before scanning
        // packages, so a lost .card never gives an imported photograph a second ID.
        var ids=new LinkedHashSet<UUID>();
        try {
            Files.createDirectories(root.resolve("library"));
        } catch (IOException e) { warn(root,e); }
        for (var dir:List.of(root.resolve("library"),vault.backup.resolve("library"))) {
            if (!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)) continue;
            try (var entries=Files.newDirectoryStream(dir,"*.nbt")) {
                for (Path path:entries) {
                    String name=path.getFileName().toString();
                    if (name.length()!=40 || !PhotoVault.regular(path)) continue;
                    try { ids.add(UUID.fromString(name.substring(0,36))); }
                    catch (IllegalArgumentException ignored) { /* Not a negative. */ }
                }
            } catch (IOException e) { warn(dir,e); }
        }
        boolean lostParts=!Files.isDirectory(root.resolve("segments"));
        for (UUID id:ids) try {
            boolean lostFilm=!PhotoVault.regular(file(id));
            var card=index(id);
            if (card==null) continue;
            cards.put(id,card);
            if (card.contains("Fingerprint")) fingerprints.put(card.getString("Fingerprint"),id);
            if (lostFilm || lostParts && Files.isDirectory(vault.backup.resolve("segments")) || vault.needsBackup(id))
                protect(id);
        } catch (Exception e) { warn(file(id),e); }
        scan();
    }

    private CompoundTag index(UUID id) throws IOException {
        Path path=meta(id);
        if (PhotoVault.regular(path) && PhotoVault.regular(file(id))) {
            try {
                var card=PhotoPort.read(path);
                if (card.hasUUID("Id") && id.equals(card.getUUID("Id")) && card.contains("End") &&
                        !card.contains("Waiting") && PhotoPort.VERSION.equals(card.getString("Version")) &&
                        Files.size(file(id))>0 && Files.getLastModifiedTime(path).compareTo(Files.getLastModifiedTime(file(id)))>=0)
                    return card;
            } catch (Exception e) { AboveTheMemeMod.LOGGER.warn("Rebuilding photo index {}",path); }
        }
        var data=vault.load(id);
        if (!PhotoPort.VERSION.equals(data.getString("Version"))) return null;
        var card=libraryCard(data,Photo.header(data,data.getInt("Time"),data.getInt("End"),data.getList("Takes",10).size()));
        try { write(path,card); } catch (IOException e) { warn(path,e); }
        return card;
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
                    if (occupied(id)) {
                        id=UUID.nameUUIDFromBytes(HexFormat.of().parseHex(digest));
                        if (occupied(id)) continue;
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
                    data.remove("Photographer");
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
            CompoundTag data=vault.load(id);
            if (!PhotoPort.VERSION.equals(data.getString("Version"))) return null;
            PhotoSegments.expand(root.resolve("segments"),vault.backup.resolve("segments"),data);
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
            replace(temp,dest);
        } finally { Files.deleteIfExists(temp); }
    }
    // Only serialize publication. Encoding, copying and validation stay off this lock.
    static synchronized boolean publishMissing(Path temp,Path dest) throws IOException {
        if (PhotoVault.regular(dest)) return false;
        replace(temp,dest);
        return true;
    }
    static synchronized void replace(Path temp,Path dest) throws IOException {
        try { Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING); }
    }
    private static CompoundTag libraryCard(CompoundTag data,CompoundTag card) {
        if (data.hasUUID("Photographer")) card.putUUID("Photographer",data.getUUID("Photographer"));
        if (data.hasUUID("Origin")) card.putUUID("Origin",data.getUUID("Origin"));
        if (data.contains("Developing")) card.put("Developing",data.get("Developing").copy());
        if (data.contains("Fingerprint")) {
            card.putString("Fingerprint",data.getString("Fingerprint"));
            if (EDITION.stream().anyMatch(k->data.contains("Initial"+k))) card.putBoolean("EditionSaved",true);
        }
        return card;
    }
    void save(Photo f) {
        if (!f.dirty) return;
        f.commit();
        var card=libraryCard(f.data,f.card());
        cards.put(f.id,card);
        var snapshot=PhotoSegments.snapshot(f.data);
        f.dirty=false;
        f.saves.incrementAndGet();
        writer.execute(() -> {
            try {
                PhotoSegments.pack(root.resolve("segments"),snapshot);
                write(file(f.id),snapshot);
                protect(f.id);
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
        copy.remove("Photographer");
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

    private Path binFile(UUID player) { return root.resolve("recycle").resolve(player+".nbt"); }
    private CompoundTag bin(UUID player) {
        return bins.computeIfAbsent(player,key->{
            Path path=binFile(key);
            if (PhotoVault.regular(path)) try { return PhotoPort.read(path); }
            catch (Exception e) { warn(path,e); }
            return new CompoundTag();
        });
    }

    boolean recycled(UUID player,UUID id) { return bin(player).getBoolean(id.toString()); }

    // A personal deletion only hides a catalog entry. It cannot touch anybody
    // else's paper, issue a recall, pause development, or unlink a live visitor.
    void recycle(UUID player,UUID id,boolean trash) throws IOException {
        if (!cards.containsKey(id)) throw new IOException("Unknown photo "+id);
        if (recycled(player,id)==trash) return;
        var next=bin(player).copy();
        if (trash) next.putBoolean(id.toString(),true);
        else next.remove(id.toString());
        write(binFile(player),next);
        bins.put(player,next);
    }

    // Legacy shutters recorded a name only. Never trust a client-supplied
    // author, filename, item tag or access flag when printing on a server.
    static boolean photographer(CompoundTag card,UUID id,String name) {
        return card.hasUUID("Photographer")?id.equals(card.getUUID("Photographer")):
                !name.isBlank() && name.equals(card.getString("Author"));
    }
    private boolean personal(ServerPlayer p,CompoundTag card) {
        var server=p.getServer();
        return card.contains("Fingerprint") || photographer(card,p.getUUID(),p.getGameProfile().getName())
                || server!=null && !server.isDedicatedServer() && server.isSingleplayerOwner(p.getGameProfile());
    }
    void manage(ServerPlayer p,UUID id,String op) {
        var card=cards.get(id);
        if (card==null || !p.isCreative() && (!PhotoCuts.camera(p.getMainHandItem()) || !personal(p,card))) return;
        UUID player=p.getUUID();
        var result=new CompoundTag();
        result.putUUID("Id",id);
        String message;
        if (op.equals("reprint")) {
            if (recycled(player,id)) message="请先从回收站还原";
            else if (p.getInventory().getFreeSlot()<0) message="背包已满，底片仍在";
            else if (!printable(id)) message="底片暂时无法读取，请检查照片包或备份";
            else if (p.getInventory().add(PhotoCatalog.paper(card))) message="冲洗完成，相纸已放入背包";
            else message="未能放入背包，底片仍在";
        } else {
            boolean trash=op.equals("recycle");
            try {
                recycle(player,id,trash);
                message=trash?"已移入你的回收站":"已还原到你的相册";
            } catch (IOException e) {
                warn(binFile(player),e);
                message="未能保存更改，请检查磁盘空间";
            }
        }
        result.putBoolean("Recycled",recycled(player,id));
        result.putString("Message",message);
        PhotoActions.send(p,"albumResult",result);
    }

    void sendCard(ServerPlayer p,CompoundTag card) {
        var visible=card.copy();
        UUID id=card.getUUID("Id");
        for (String key:List.of("Origin","Developing","Fingerprint","EditionSaved","Photographer")) visible.remove(key);
        visible.putBoolean("Personal",personal(p,cards.getOrDefault(id,card)));
        visible.putBoolean("Recycled",recycled(p.getUUID(),id));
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
        // All pending primary writes may still submit a backup. Finish them first.
        writer.execute(archive::shutdown);
        writer.shutdown();
        try {
            if (writer.awaitTermination(30,TimeUnit.SECONDS)) archive.awaitTermination(30,TimeUnit.SECONDS);
        }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}

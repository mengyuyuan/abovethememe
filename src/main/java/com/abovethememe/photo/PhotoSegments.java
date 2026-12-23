package com.abovethememe.photo;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;

/** Immutable, complete 10-second strips. Local only. Exports always carry the actual rows. */
final class PhotoSegments {
    private static final int LENGTH=200;
    private record Strip(int take,long chunk,long start) {}

    // Runs and silhouettes are published once, then replaced as whole arrays. A cut
    // rebases its own deep copy. Keep containers, block entities and cursors private.
    static CompoundTag column(CompoundTag source) {
        var result=new CompoundTag();
        for (String key:source.getAllKeys()) {
            var value=source.get(key);
            if ((key.equals("Base") || key.equals("Now")) && value instanceof CompoundTag terrain) {
                var copy=new CompoundTag();
                for (String field:terrain.getAllKeys()) {
                    var entry=terrain.get(field);
                    copy.put(field,field.equals("Runs") && entry instanceof IntArrayTag?entry:entry.copy());
                }
                result.put(key,copy);
            } else result.put(key,key.equals("Outline") && value instanceof IntArrayTag?value:value.copy());
        }
        return result;
    }

    static CompoundTag snapshot(CompoundTag data) {
        CompoundTag result=new CompoundTag();
        for (String key:data.getAllKeys()) {
            if (key.equals("Frames") || key.equals("Changes") || key.equals(PhotoCues.KEY) ||
                    key.equals(PhotoProps.KEY) || key.equals(FilmDust.KEY)) {
                // Recorded rows are immutable. The writer owns the list and only edits its own copies.
                var rows=new ListTag();
                rows.addAll(data.getList(key,10));
                result.put(key,rows);
            } else if (key.equals("Chunks")) {
                var chunks=new ListTag();
                for (var entry:data.getList(key,10)) chunks.add(column((CompoundTag)entry));
                result.put(key,chunks);
            } else if (key.equals(FilmDust.ICONS)) {
                var source=data.getCompound(key);
                var palette=new CompoundTag();
                for (String name:source.getAllKeys()) palette.put(name,source.get(name));
                result.put(key,palette);
            } else if (key.equals(FilmMotion.KEY) || key.equals(FilmPixels.KEY)) {
                // FilmMotion publishes a new tree on commit, old snapshots stay immutable.
                result.put(key,data.get(key));
            } else if (key.equals(AvatarData.KEY)) {
                // Bytes are immutable. Only the membership of the clip table can change during an async save.
                var source=data.getCompound(key);
                var library=new CompoundTag();
                for (String id:source.getAllKeys()) {
                    var group=source.getCompound(id);
                    var copy=new CompoundTag();
                    copy.putByteArray("Mesh",group.getByteArray("Mesh"));
                    var clips=group.getCompound("Clips");
                    var table=new CompoundTag();
                    for (String action:clips.getAllKeys()) table.put(action,clips.get(action));
                    copy.put("Clips",table);
                    library.put(id,copy);
                }
                result.put(key,library);
            } else result.put(key,data.get(key).copy());
        }
        return result;
    }

    static void pack(Path dir,CompoundTag data) throws IOException {
        var models=data.getCompound(AvatarData.KEY);
        for (String id:models.getAllKeys()) {
            var group=models.getCompound(id);
            var bytes=group.getByteArray("Mesh");
            if (!id.matches("[0-9a-f]{64}") || bytes.length==0) continue;
            var file=dir.resolve(id+".avatar");
            if (!Files.isRegularFile(file) || Files.size(file)!=bytes.length) {
                if (!id.equals(AvatarData.hash(bytes))) continue;
                Files.createDirectories(dir);
                var temp=Files.createTempFile(dir,"avatar-",".tmp");
                try {
                    Files.write(temp,bytes);
                    Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(temp); }
            }
            group.remove("Mesh");
            group.putBoolean("MeshRef",true);
        }
        var takes=data.getList("Takes",10);
        if (takes.isEmpty()) return;
        var refs=new ListTag();
        for (String key:List.of("Frames","Changes",PhotoCues.KEY,PhotoProps.KEY)) {
            var loose=new ListTag();
            var groups=new LinkedHashMap<Strip,ListTag>();
            for (Tag entry:data.getList(key,10)) {
                var row=(CompoundTag)entry;
                int index=row.getInt("Take");
                var take=takes.getCompound(index);
                long shutter=take.getLong("Taken");
                long tick=shutter+row.getInt("T");
                long start=Math.floorDiv(tick,LENGTH)*LENGTH;
                if (!take.hasUUID("Origin") || start<shutter-take.getInt("Before") ||
                        start+LENGTH-1>shutter+take.getInt("End")) {
                    loose.add(row);
                    continue;
                }
                long chunk=key.equals(PhotoProps.KEY)?row.getLong("Chunk"):
                        key.equals("Changes")?ChunkPos.asLong(BlockPos.of(row.getLong("Pos"))):
                        ChunkPos.asLong(BlockPos.containing(row.getDouble("X"),0,row.getDouble("Z")));
                var copy=row.copy();
                copy.remove("Take");
                copy.putInt("T",(int)(tick-start));
                groups.computeIfAbsent(new Strip(index,chunk,start),k -> new ListTag()).add(copy);
            }
            for (var e:groups.entrySet()) {
                var strip=e.getKey();
                var take=takes.getCompound(strip.take);
                var segment=new CompoundTag();
                segment.putUUID("Origin",take.getUUID("Origin"));
                segment.putLong("Start",strip.start);
                segment.putLong("Chunk",strip.chunk);
                segment.put(key,e.getValue());
                String hash=PhotoContents.digest(segment);
                var target=dir.resolve(hash+".nbt");
                if (!Files.isRegularFile(target)) Album.write(target,segment);
                var ref=new CompoundTag();
                ref.putString("Hash",hash);
                ref.putInt("Take",strip.take);
                ref.putInt("Offset",(int)(strip.start-take.getLong("Taken")));
                refs.add(ref);
            }
            data.put(key,loose);
        }
        if (!refs.isEmpty()) data.put("Segments",refs);
    }

    static byte[] mesh(Path file,String hash,int limit) throws IOException {
        if (Files.size(file)>limit) throw new IOException("Oversized photo avatar");
        try (var stream=Files.newInputStream(file)) {
            byte[] bytes=stream.readNBytes(limit+1);
            if (bytes.length>limit || !hash.equals(AvatarData.hash(bytes)))
                throw new IOException("Damaged photo avatar "+hash);
            return bytes;
        }
    }

    static CompoundTag strip(Path file,String hash) throws IOException {
        var segment=PhotoPort.read(file);
        if (!hash.equals(PhotoContents.digest(segment))) throw new IOException("Photo segment damaged: "+hash);
        return segment;
    }

    static void expand(Path dir,CompoundTag data) throws IOException { expand(dir,null,data); }

    static void expand(Path dir,Path backup,CompoundTag data) throws IOException {
        var models=data.getCompound(AvatarData.KEY);
        int remaining=AvatarData.TOTAL,attempts=0;
        for (String id:models.getAllKeys()) {
            if (++attempts>24) break;
            var group=models.getCompound(id);
            if (!group.getBoolean("MeshRef") || !id.matches("[0-9a-f]{64}")) continue;
            group.remove("MeshRef");
            var file=dir.resolve(id+".avatar");
            try {
                int limit=Math.min(remaining,AvatarData.MAX);
                byte[] bytes=PhotoVault.read(file,backup==null?null:backup.resolve(id+".avatar"),p->mesh(p,id,limit));
                remaining-=bytes.length;
                group.putByteArray("Mesh",bytes);
            } catch (IOException missing) { /* Only this actor reverts to its recorded skin. */ }
        }
        if (!data.contains("Segments")) return;
        for (Tag entry:data.getList("Segments",10)) {
            var ref=(CompoundTag)entry;
            String hash=ref.getString("Hash");
            if (!hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid segment reference");
            var segment=PhotoVault.read(dir.resolve(hash+".nbt"),backup==null?null:backup.resolve(hash+".nbt"),
                    p->strip(p,hash));
            for (String key:List.of("Frames","Changes",PhotoCues.KEY,PhotoProps.KEY)) for (Tag t:segment.getList(key,10)) {
                var row=(CompoundTag)t;
                if (ref.getInt("Take")!=0) row.putInt("Take",ref.getInt("Take"));
                row.putInt("T",row.getInt("T")+ref.getInt("Offset"));
                data.getList(key,10).add(row);
            }
        }
        data.remove("Segments");
    }
}

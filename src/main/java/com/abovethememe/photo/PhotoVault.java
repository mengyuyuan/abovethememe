package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

/** The second copy lives outside photos/. A packed negative is published only after its strips and meshes. */
final class PhotoVault {
    private final Path root;
    final Path backup;

    PhotoVault(Path root) {
        this.root=root;
        backup=root.resolveSibling(root.getFileName()+"-backup");
    }

    Path film(UUID id) { return root.resolve("library").resolve(id+".nbt"); }
    Path spare(UUID id) { return backup.resolve("library").resolve(id+".nbt"); }

    static boolean regular(Path path) { return Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS); }

    private static Path stage(Path source,Path dest) throws IOException {
        if (!regular(source)) throw new IOException("Missing photo file "+source);
        Files.createDirectories(dest.getParent());
        var temp=Files.createTempFile(dest.getParent(),"photo-",".tmp");
        try {
            // Native Windows file copies can deny replacement of the source while the writer
            // publishes a new generation. A shared NIO handle keeps reading the original bytes.
            try (var in=Files.newInputStream(source,LinkOption.NOFOLLOW_LINKS);
                 var out=Files.newOutputStream(temp,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)) {
                in.transferTo(out);
            }
            if (!regular(temp)) throw new IOException("Invalid photo file "+source);
            return temp;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
    }

    private static boolean restoreMissing(Path source,Path dest) throws IOException {
        var temp=stage(source,dest);
        try { return Album.publishMissing(temp,dest); }
        finally { Files.deleteIfExists(temp); }
    }

    @FunctionalInterface
    interface Reader<T> { T read(Path path) throws IOException; }

    // A bad local file cannot overwrite a good backup. Verify the replacement before
    // touching the original and keep damaged bytes for offline recovery.
    static <T> T read(Path source,Path spare,Reader<T> reader) throws IOException {
        try {
            if (!regular(source)) throw new NoSuchFileException(source.toString());
            return reader.read(source);
        } catch (IOException | RuntimeException bad) {
            if (spare==null || !regular(spare)) throw bad;
            T recovered=reader.read(spare);
            if (bad instanceof NoSuchFileException) {
                // A concurrent restore or a new save wins over the old backup.
                if (!restoreMissing(spare,source)) return reader.read(source);
            } else {
                if (regular(source)) {
                    Path damaged=source.resolveSibling(source.getFileName()+"."+UUID.randomUUID()+".damaged");
                    Files.copy(source,damaged,LinkOption.NOFOLLOW_LINKS);
                }
                var temp=stage(spare,source);
                try { Album.replace(temp,source); }
                finally { Files.deleteIfExists(temp); }
            }
            AboveTheMemeMod.LOGGER.debug("Recovered photo file {}",source);
            return recovered;
        }
    }

    private static CompoundTag negative(Path path,UUID id) throws IOException {
        var tag=PhotoPort.read(path);
        if (tag==null || !tag.hasUUID("Id") || !id.equals(tag.getUUID("Id")) ||
                !"OOB_PHOTO_1".equals(tag.getString("Format")) || tag.getString("Version").isEmpty())
            throw new IOException("Invalid photo negative "+path);
        return tag;
    }

    CompoundTag load(UUID id) throws IOException {
        return read(film(id),spare(id),path->negative(path,id));
    }

    boolean needsBackup(UUID id) {
        Path primary=film(id),other=spare(id);
        try {
            return !regular(other) || Files.size(primary)!=Files.size(other)
                    || Files.getLastModifiedTime(primary).compareTo(Files.getLastModifiedTime(other))>0;
        } catch (IOException e) { return true; }
    }

    // Stage one immutable generation on the backup worker. The normal writer
    // can then publish a newer generation without changing this one's references.
    void protect(UUID id) {
        try {
            Path temp=stage(film(id),spare(id));
            try {
                var packed=negative(temp,id);
                for (Tag raw:packed.getList("Segments",10))
                    protectPart(((CompoundTag)raw).getString("Hash"),false);
                var models=packed.getCompound(AvatarData.KEY);
                for (String hash:models.getAllKeys())
                    if (models.getCompound(hash).getBoolean("MeshRef")) protectPart(hash,true);
                Album.replace(temp,spare(id));
            } finally { Files.deleteIfExists(temp); }
        } catch (Exception e) {
            AboveTheMemeMod.LOGGER.warn("Could not back up photo {}. Keeping the previous backup.",id,e);
        }
    }

    private void protectPart(String hash,boolean mesh) throws IOException {
        if (!hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid photo part reference");
        String part=hash+(mesh?".avatar":".nbt");
        Path source=root.resolve("segments").resolve(part),dest=backup.resolve("segments").resolve(part);
        if (regular(dest)) {
            if (regular(source)) return;
            // When the whole album disappeared, also refill the local store for
            // sleeping films. A visitor may already have repaired this part.
            if (mesh) PhotoSegments.mesh(dest,hash,AvatarData.MAX);
            else PhotoSegments.strip(dest,hash);
            if (!regular(source)) restoreMissing(dest,source);
            return;
        }
        if (!regular(source)) throw new IOException("Missing photo part "+part);
        if (mesh) PhotoSegments.mesh(source,hash,AvatarData.MAX);
        else PhotoSegments.strip(source,hash);
        restoreMissing(source,dest);
    }
}

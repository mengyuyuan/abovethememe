package com.abovethememe.photo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class PhotoVaultTest {
    @TempDir Path dir;
    private final UUID id=UUID.randomUUID();
    private Path root() { return dir.resolve("photos"); }
    private Path file(String extension) { return root().resolve("library").resolve(id+"."+extension); }
    private CompoundTag legacy() {
        var data=new CompoundTag();
        data.putUUID("Id",id);
        data.putString("Format","OOB_PHOTO_1");
        data.putString("Version",PhotoPort.VERSION);
        data.putString("Author","MoZhe");
        data.putString("Title","旧照 · 雨夜");
        data.putBoolean("Renamed",true);
        data.putBoolean("Ordinary",true);
        data.putInt("End",140);
        data.putInt("After",140);
        data.putInt("Time",-5);
        data.putInt("Before",20);
        data.put("Frames",new ListTag());
        return data;
    }

    @Test void adoptsOldNegativesAndRepairsIndexWithoutRewritingTheFilm() throws Exception {
        var data=legacy();
        data.putUUID("Origin",UUID.randomUUID());
        data.putString("Fingerprint","old-edition");
        data.put("InitialCuts",new ListTag());
        Album.write(file("nbt"),data);
        var original=Files.readAllBytes(file("nbt"));
        for (int attempt=0;attempt<2;attempt++) {
            if (attempt==1) Files.writeString(file("card"),"broken");
            var album=new Album(root());
            album.open();
            try {
                assertTrue(album.known(id));
                assertTrue(album.printable(id));
                assertTrue(album.active.isEmpty());
                assertEquals("旧照 · 雨夜",album.renamed(id));
                var card=PhotoPort.read(file("card"));
                assertEquals(id,card.getUUID("Id"));
                assertEquals(data.getUUID("Origin"),card.getUUID("Origin"));
                assertEquals("old-edition",card.getString("Fingerprint"));
                assertTrue(card.getBoolean("EditionSaved"));
                assertEquals(-5,card.getInt("Time"));
                assertEquals(140,card.getInt("End"));
            } finally { album.close(); }
            assertArrayEquals(original,Files.readAllBytes(file("nbt")));
            assertArrayEquals(original,Files.readAllBytes(new PhotoVault(root()).spare(id)));
        }
    }

    @Test void survivingBackupReturnsTheSameIdAndStripsEvenAfterLosingWholeAlbum() throws Exception {
        var data=legacy();
        var strip=new CompoundTag();
        var rows=new ListTag();
        var frame=new CompoundTag();
        frame.putInt("T",3);
        rows.add(frame);
        strip.put("Frames",rows);
        String hash=PhotoContents.digest(strip);
        var ref=new CompoundTag();
        ref.putString("Hash",hash);
        ref.putInt("Offset",11);
        var refs=new ListTag();
        refs.add(ref);
        data.put("Segments",refs);
        Path part=root().resolve("segments/"+hash+".nbt");
        Album.write(part,strip);
        Album.write(file("nbt"),data);
        var first=new Album(root());
        first.open();
        first.close();
        Files.move(root(),dir.resolve("lost"));
        var second=new Album(root());
        second.open();
        try {
            assertTrue(second.active.isEmpty());
            assertEquals(id,second.get(id).id);
            assertEquals(1,second.get(id).frames.get(14).size());
            assertEquals(data,PhotoPort.read(file("nbt")));
            assertEquals(strip,PhotoPort.read(part));
        } finally { second.close(); }

        Files.writeString(file("nbt"),"bad primary");
        Album.write(part,new CompoundTag());
        var third=new Album(root());
        third.open();
        try {
            assertTrue(third.get(id).frames.containsKey(14));
            assertEquals(strip,PhotoPort.read(part));
            assertEquals(data,PhotoPort.read(file("nbt")));
        } finally { third.close(); }
    }

    @Test void savePublishedDuringRecoveryWinsOverTheBackup() throws Exception {
        var primary=file("nbt");
        var spare=new PhotoVault(root()).spare(id);
        Album.write(spare,legacy());
        var newer=legacy();
        newer.putString("Title","新底片");
        var recovered=PhotoVault.read(primary,spare,path->{
            var film=PhotoPort.read(path);
            // Simulate the writer committing after the initial miss, before the restore publishes.
            if (path.equals(spare)) Album.write(primary,newer);
            return film;
        });
        assertEquals(newer,recovered);
        assertEquals(newer,PhotoPort.read(primary));
        assertEquals(legacy(),PhotoPort.read(spare));
    }

    @Test void recycleBinPersistsPerPlayerAndNeverDeletesOrRollsBackAWorkingPhoto() throws Exception {
        UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        var album=new Album(root());
        album.open();
        var f=album.create(legacy());
        f.data.putUUID("Photographer",owner);
        album.save(f);
        album.recycle(owner,f.id,true);
        assertTrue(album.recycled(owner,f.id));
        assertFalse(album.recycled(other,f.id));
        assertSame(f,album.get(f.id));
        f.data.putString("Title","在回收站时改名");
        f.dirty=true;
        album.close();

        Files.delete(root().resolve("library/"+f.id+".card"));
        var next=new Album(root());
        next.open();
        try {
            assertTrue(next.recycled(owner,f.id));
            assertEquals("在回收站时改名",next.renamed(f.id));
            assertEquals("在回收站时改名",PhotoPort.read(new PhotoVault(root()).spare(f.id)).getString("Title"));
            assertFalse(next.recycled(other,f.id));
            assertThrows(IOException.class,()->next.recycle(other,UUID.randomUUID(),true));
            next.recycle(owner,f.id,false);
        } finally { next.close(); }
        var last=new Album(root());
        last.open();
        try {
            assertFalse(last.recycled(owner,f.id));
            assertEquals(f.id,last.get(f.id).id);
        } finally { last.close(); }
    }

    @Test void aPackageCannotOverwriteAnUnindexedNegativeFromAnotherVersion() throws Exception {
        var foreign=legacy();
        foreign.putString("Version","older-game");
        Album.write(file("nbt"),foreign);
        var incoming=legacy();
        incoming.putString("Version","other-game");
        Album.write(root().resolve("other.oobphoto"),incoming);
        UUID imported=UUID.nameUUIDFromBytes(java.util.HexFormat.of().parseHex(PhotoContents.digest(incoming)));
        var album=new Album(root());
        album.open();
        try {
            assertNull(album.pending(id));
            assertNotNull(album.pending(imported));
            assertFalse(album.printable(imported));
            assertEquals(foreign,PhotoPort.read(file("nbt")));
        } finally { album.close(); }
    }

    @Test void neverOverwritesDamagedFilesWithAnUnverifiedBackup() throws Exception {
        var vault=new PhotoVault(root());
        Album.write(file("nbt"),legacy());
        var wrong=legacy();
        wrong.putUUID("Id",UUID.randomUUID());
        Album.write(vault.spare(id),wrong);
        assertEquals(id,vault.load(id).getUUID("Id"));
        Files.writeString(file("nbt"),"damaged");
        assertThrows(IOException.class,()->vault.load(id));
        assertEquals("damaged",Files.readString(file("nbt")));
        assertEquals(wrong,PhotoPort.read(vault.spare(id)));
    }

    @Test void recoverAvatarByDigestEvenWhenCorruptMeshHasSameLength() throws Exception {
        byte[] mesh={4,3,2,1};
        String hash=AvatarData.hash(mesh);
        var data=legacy();
        var avatars=new CompoundTag();
        var model=new CompoundTag();
        model.putByteArray("Mesh",mesh);
        avatars.put(hash,model);
        data.put(AvatarData.KEY,avatars);
        var dir=root().resolve("segments");
        PhotoSegments.pack(dir,data);
        Album.write(file("nbt"),data);
        var vault=new PhotoVault(root());
        vault.protect(id);
        Files.write(dir.resolve(hash+".avatar"),new byte[4]);
        PhotoSegments.expand(dir,vault.backup.resolve("segments"),data);
        assertArrayEquals(mesh,model.getByteArray("Mesh"));
        assertArrayEquals(mesh,Files.readAllBytes(dir.resolve(hash+".avatar")));
    }

    @Test void authorNameIsOnlyAFallbackForShuttersWithoutAnAccountId() {
        var old=legacy();
        UUID author=UUID.randomUUID();
        assertTrue(Album.photographer(old,author,"MoZhe"));
        assertFalse(Album.photographer(old,author,"Other"));
        old.putUUID("Photographer",author);
        assertTrue(Album.photographer(old,author,"NewName"));
        assertFalse(Album.photographer(old,UUID.randomUUID(),"MoZhe"));
    }
}

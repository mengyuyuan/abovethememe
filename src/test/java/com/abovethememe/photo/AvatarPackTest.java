package com.abovethememe.photo;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.zip.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class AvatarPackTest {
    @TempDir Path temp;

    private Path fixture() throws IOException {
        var pack=Files.createDirectories(temp.resolve("yes_steve_model/custom/group/actor"));
        Files.writeString(pack.resolve("ysm.json"),"""
                {"properties":{"default_texture":"night"},"files":{"player":{
                "model":{"main":"body.json"},"animation":{"main":"动作.json"},
                "texture":[{"uv":"day.png","normal":"unused.png"},{"path":"night.png"}]}}}
                """);
        Files.writeString(pack.resolve("body.json"),"""
                {"minecraft:geometry":[{"description":{"texture_width":8,"texture_height":8},
                "bones":[{"name":"Head","cubes":[{"size":[1,1,1],"uv":[0,0]}]}]}]}
                """);
        Files.writeString(pack.resolve("动作.json"),"""
                {"animations":{"walk":{"loop":true},"正常_行走":{"loop":true,"animation_length":1,
                "bones":{"Head":{"rotation":{"0.0":[0,"-3",0],"1.0":[0,3,0]}}}}}}
                """);
        var image=new BufferedImage(8,8,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0,0,0xffaa2200);
        ImageIO.write(image,"png",pack.resolve("day.png").toFile());
        image.setRGB(0,0,0xff00aa22);
        ImageIO.write(image,"png",pack.resolve("night.png").toFile());
        return pack;
    }
    @Test void usesNativeFoldersAndWrappedArchivesWithoutAManualCopy() throws Exception {
        var pack=fixture();
        var zip=pack.resolveSibling("costume.zip");
        try (var output=new ZipOutputStream(Files.newOutputStream(zip));var files=Files.list(pack)) {
            for (var file:files.toList()) {
                output.putNextEntry(new ZipEntry("nested/"+file.getFileName()));
                Files.copy(file,output);
                output.closeEntry();
            }
        }
        var catalog=new AvatarCatalog(temp.resolve("abovethememe/photos"));
        var night=catalog.load("group/actor","-",0);
        assertNotNull(night);
        var day=catalog.load("group/costume.zip","day",0);
        assertNotNull(day);
        assertNotEquals(day.id(),night.id());
        assertEquals(day.id(),catalog.load("actor","day.png",1).id());
        assertEquals(night.id(),catalog.load("custom/group/costume","default",1).id());
        assertEquals(0xff0022aa,AvatarData.rig(day.rig()).pixels()[0]);
        var clip=AvatarData.clip(day.clips().get("walk"),1);
        assertTrue(clip.loop());
        assertEquals(2,clip.keyCount());
        assertFalse(Files.exists(temp.resolve("abovethememe/photos/models")));
    }
    @Test void exactSelectionWinsWhenTwoCostumesShareATextureName() throws Exception {
        var original=fixture();
        for (String folder:new String[]{"red","blue"})
            Files.copy(original.resolve("day.png"),Files.createDirectories(original.resolve(folder)).resolve("body.png"));
        Files.writeString(original.resolve("ysm.json"),"""
                {"files":{"player":{"texture":["red/body.png","blue/body.png"]}}}
                """);
        try (var pack=AvatarPack.open(original)) {
            pack.manifest();
            assertEquals("blue/body.png",pack.skin("blue/body.png",""));
            assertThrows(IOException.class,()->pack.skin("body",""));
        }
    }
    @Test void rejectsAmbiguousNamesTraversalAndUnknownSkins() throws Exception {
        var original=fixture();
        var other=Files.createDirectories(temp.resolve("yes_steve_model/custom/other/actor"));
        Files.copy(original.resolve("ysm.json"),other.resolve("ysm.json"));
        var catalog=new AvatarCatalog(temp.resolve("abovethememe/photos"));
        assertNull(catalog.load("actor","day",0));
        assertNull(catalog.load("../group/actor","day",0));
        assertNull(catalog.load("group/actor.ysm","day",0));
        try (var pack=AvatarPack.open(original)) {
            pack.manifest();
            assertFalse(pack.has("../actor/ysm.json"));
            assertFalse(pack.has("C:/test.png"));
            assertThrows(IOException.class,()->pack.skin("../actor/day",""));
            assertThrows(IOException.class,()->pack.skin("missing",""));
        }
    }
}

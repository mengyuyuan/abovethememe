package com.abovethememe.photo;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PhotoAppearanceTest {
    @Test void skinContainsOneMaskAndOneBoundedSquare() {
        String key="s/"+UUID.randomUUID();
        for (int side:new int[]{64,128,256}) {
            byte[] pixels=new byte[1+side*side*4];
            pixels[0]=(byte)255;
            assertTrue(FilmArt.valid(key,pixels));
            assertEquals(side,FilmArt.skinSide(pixels));
            assertFalse(FilmArt.valid("s/unknown",pixels));
            assertFalse(FilmArt.valid(key,new byte[pixels.length-1]));
            assertFalse(FilmArt.valid(key,new byte[pixels.length+1]));
        }
        assertFalse(FilmArt.valid(key,new byte[1+512*512*4]));
    }
    @Test void equipmentTracksTheWearerEvenWhenTheirSkinWasReplaced() {
        var wearer=UUID.randomUUID();
        var row=new CompoundTag();
        row.putUUID("Key",wearer);
        row.putUUID("Skin",UUID.randomUUID());
        row.putInt("Take",3);
        assertEquals(new FilmMotion.Ref("e/minecraft:player#"+wearer,3),FilmMotion.ref(row));
        row.putString("Mob","test:creature");
        assertEquals(new FilmMotion.Ref("e/test:creature#"+wearer,3),FilmMotion.ref(row));
    }
}

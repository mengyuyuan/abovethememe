package com.abovethememe.photo;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
    @Test void cloakAndSkinKeysAddressOnlyTheirOwnPixels() {
        byte[] half=new byte[1+128*64*4];
        String id=AvatarData.hash(half);
        assertTrue(FilmArt.valid("c/"+id,half));
        assertFalse(FilmArt.valid("s/"+id,half));
        half[1]=1;
        assertFalse(FilmArt.valid("c/"+id,half));
        assertEquals(128,FilmArt.layerWidth(half));
        assertEquals(0,FilmArt.layerWidth(new byte[1+96*64*4]));
    }

    private static CompoundTag change(UUID who,int take,int layer,int time,String key) {
        var row=new CompoundTag();
        row.putUUID("Who",who);
        row.putInt("Take",take);
        row.putInt("Part",layer);
        row.putInt("T",time);
        row.putString("Style",key);
        return row;
    }
    private static CompoundTag look(SkinTrack track,UUID who,int take,int time,boolean hidden) {
        var message=new CompoundTag();
        var rows=new ListTag();
        var pose=new CompoundTag();
        pose.putUUID("Skin",who);
        pose.putInt("Take",take);
        pose.putBoolean("MissingSkin",hidden);
        rows.add(pose);
        message.put("Poses",rows);
        track.project(message,time);
        return pose;
    }
    @Test void aReelStartsWithTheOutfitAtItsFirstFrameAndCanChangeBack() {
        var who=UUID.randomUUID();
        var other=UUID.randomUUID();
        var data=new CompoundTag();
        var art=new CompoundTag();
        var base="s/"+who;
        byte[] changed=new byte[1+64*64*4],cape=new byte[1+64*32*4];
        changed[0]=(byte)128;
        var second="s/"+AvatarData.hash(changed);
        var back="c/"+AvatarData.hash(cape);
        art.putByteArray(base,new byte[changed.length]);
        art.putByteArray(second,changed);
        art.putByteArray(back,cape);
        data.put(FilmArt.KEY,art);
        var timeline=new ListTag();
        timeline.add(change(who,2,0,-30,second));
        timeline.add(change(who,2,1,-25,back));
        timeline.add(change(who,2,2,-23,back));
        timeline.add(change(who,2,0,8,base));
        timeline.add(change(who,2,1,10,""));
        timeline.add(change(who,2,2,12,""));
        timeline.add(change(other,2,0,0,base));
        timeline.add(change(who,2,0,0,back));
        data.put("WardrobeChanges",timeline);
        var history=new SkinTrack(data);
        assertFalse(look(history,who,1,0,false).contains("FilmBody"));
        assertFalse(look(history,other,2,0,false).contains("FilmBody"));
        assertFalse(look(history,who,2,0,true).contains("FilmBody"));
        assertEquals(second,look(history,who,2,0,false).getString("FilmBody"));
        var cut=new CompoundTag();
        cut.put(FilmArt.KEY,art.copy());
        history.cut(new SkinTrack(cut),-2,11);
        var loaded=new SkinTrack(cut);
        assertEquals(second,look(loaded,who,2,0,false).getString("FilmBody"));
        assertEquals(back,look(loaded,who,2,0,false).getString("FilmCape"));
        assertEquals(base,look(loaded,who,2,10,false).getString("FilmBody"));
        assertEquals("",look(loaded,who,2,12,false).getString("FilmCape"));
        assertEquals(back,look(loaded,who,2,13,false).getString("FilmWings"));
        assertEquals(5,cut.getList("WardrobeChanges",10).size());
        var tail=new CompoundTag();
        tail.put(FilmArt.KEY,art.copy());
        history.cut(new SkinTrack(tail),13,20);
        assertTrue(tail.getCompound(FilmArt.KEY).contains(base));
        assertFalse(tail.getCompound(FilmArt.KEY).contains(second));
        assertFalse(tail.getCompound(FilmArt.KEY).contains(back));
        assertTrue(art.contains(second) && art.contains(back));
    }
}

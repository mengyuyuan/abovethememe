package com.abovethememe.photo;

import java.util.BitSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PhotoDepthTest {
    private static final int MID=(PhotoDepth.W+1)*(PhotoDepth.H/2)+PhotoDepth.W/2;
    private static final BlockPos BLOCK=new BlockPos(-8,0,-8);

    private static CompoundTag state(String name) {
        var s=new CompoundTag();
        s.putString("Name","minecraft:"+name);
        return s;
    }

    private static Photo sample() {
        var tag=new CompoundTag();
        tag.putUUID("Id",UUID.randomUUID());
        tag.putLong("Center",BLOCK.asLong());
        new PhotoLens(new Vec3(-7.5,.5,-11.5),0,0,.7,16.0/9).save(tag);
        var f=new Photo(tag,3);
        var base=new CompoundTag();
        var palette=new ListTag();
        palette.add(state("air"));
        palette.add(state("stone"));
        base.put("Palette",palette);
        int index=(BLOCK.getY()-Scene.LOW)*256+8*16+8;
        base.putIntArray("Runs",new int[]{0,index,1,1,0,Scene.CELLS-index-1});
        var column=new CompoundTag();
        column.put("Base",base);
        column.put("Now",new CompoundTag());
        f.terrain.put(ChunkPos.asLong(-1,-1),column);
        return f;
    }

    @Test void shutterDepthUsesSourceCoordinatesAndNoLiveTerrain() {
        var f=sample();
        var plate=PhotoDepth.bake(f);
        assertEquals(21,Byte.toUnsignedInt(plate.grid[MID])); // 3.5 blocks, in sixths
        assertEquals(0,plate.grid[0]);
        assertTrue(f.loaded.isEmpty());
        f.terrain.clear();
        assertArrayEquals(new byte[plate.grid.length],PhotoDepth.bake(f).grid);
    }

    private static CompoundTag change(String from,String to) {
        var row=new CompoundTag();
        row.putLong("Pos",BLOCK.asLong());
        row.put("From",state(from));
        row.put("To",state(to));
        return row;
    }

    @Test void forwardAndBackwardSeeksMaskEveryRayOnTheRemovedBlock() {
        var f=sample();
        f.changes.put(-3,List.of(change("air","stone")));
        f.changes.put(5,List.of(change("stone","air")));
        f.changes.put(6,List.of(change("air","dirt"),change("dirt","air")));
        var plate=PhotoDepth.bake(f);
        var exposure=plate.grid.clone();
        for (int tick:new int[]{0,5,6,5,4,-3,-4,7,0}) {
            f.time=tick;
            var holes=BitSet.valueOf(plate.holes());
            boolean gone=tick>=5 || tick< -3;
            assertEquals(gone,holes.get(MID),"tick "+tick);
            for (int i=0;i<exposure.length;i++)
                assertEquals(gone && exposure[i]!=0,holes.get(i));
            assertArrayEquals(exposure,plate.grid);
        }
        assertTrue(f.loaded.isEmpty());
    }
}

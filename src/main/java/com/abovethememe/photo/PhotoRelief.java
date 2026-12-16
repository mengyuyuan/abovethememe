package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Visual relief only. A sample is two bytes, never a registry entry or a block state.
 * The low 3 bits are a tone, 9 bits a height and 4 bits the gap down to the forest floor. */
final class PhotoRelief {
    static final int RAYS=192, BANDS=3;
    static final int WATER=1, LEAVES=2, WOOD=3, ROOF=4, SNOW=5, ROAD=6, ROCK=7;

    static int[] outline(LevelChunk chunk,int fallback) {
        int[] out=new int[128];
        int x=chunk.getPos().getMinBlockX(),z=chunk.getPos().getMinBlockZ();
        var at=new BlockPos.MutableBlockPos();
        for (int i=0;i<256;i++) {
            int u=x+(i&15),v=z+(i>>4);
            int h=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,u,v)+1;
            var top=chunk.getBlockState(at.set(u,h-1,v));
            int kind=!top.getFluidState().isEmpty()?WATER:top.is(BlockTags.LEAVES)?LEAVES:
                    top.is(BlockTags.LOGS)?WOOD:top.is(BlockTags.PLANKS)||top.is(BlockTags.STAIRS)?ROOF:
                    top.is(Blocks.SNOW_BLOCK)||top.is(Blocks.SNOW)?SNOW:
                    top.is(Blocks.DIRT_PATH)||top.is(Blocks.COBBLESTONE)||top.is(Blocks.STONE_BRICKS)?ROAD:
                    top.is(Blocks.STONE)||top.is(Blocks.GRAVEL)?ROCK:0;
            int gap=0;
            if (kind==LEAVES) {
                int floor=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,u,v)+1;
                gap=Math.max(0,Math.min(15,h-floor));
            }
            int sample=(gap<<12) | (Math.min(Scene.HIGH,h<=Scene.LOW?fallback:h)-Scene.LOW)<<3 | kind;
            out[i>>1]|=(sample&65535)<<((i&1)*16);
        }
        return out;
    }

    static boolean valid(int[] surface) {
        return surface.length==128 || surface.length==64 || surface.length==16;
    }

    static int sample(int[] surface,int x,int z) {
        if (surface.length==128) return (surface[z*8+x/2]>>>(16*(x&1)))&65535;
        if (surface.length==64) return surface[z/2*8+x/2]&4095;
        return (Math.max(Scene.LOW,Math.min(Scene.HIGH,surface[z/4*4+x/4]))-Scene.LOW)<<3;
    }
    static int top(int sample) { return Scene.LOW+Math.min(Scene.HIGH-Scene.LOW,(sample>>3)&511); }

    // A single low resolution panorama at the shutter point. Absent regions stay absent.
    // Look up each loaded column once, including misses. No tickets or terrain generation.
    static int[] skyline(ServerLevel sl,BlockPos center) {
        // The farthest ray reaches 176 blocks (11 columns) either side of the eye.
        // A fixed grid also remembers misses without boxing a long for every sample.
        final int radius=11,width=radius*2+1;
        int west=(center.getX()>>4)-radius,north=(center.getZ()>>4)-radius;
        var seen=new boolean[width*width];
        var chunks=new LevelChunk[width*width];
        int[] out=new int[RAYS*BANDS];
        for (int ray=0;ray<RAYS;ray++) {
            double angle=ray*(2*Math.PI/RAYS),dx=Math.cos(angle),dz=Math.sin(angle);
            for (int r=24;r<=176;r+=3) {
                int x=center.getX()+(int)Math.round(dx*r),z=center.getZ()+(int)Math.round(dz*r);
                int slot=((z>>4)-north)*width+(x>>4)-west;
                if (!seen[slot]) {
                    seen[slot]=true;
                    chunks[slot]=sl.getChunkSource().getChunkNow(x>>4,z>>4);
                }
                var chunk=chunks[slot];
                if (chunk==null) continue;
                int h=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z)+1;
                int index=(r<54?0:r<100?1:2)*RAYS+ray;
                out[index]=Math.max(out[index],h-Scene.LOW);
            }
        }
        return out;
    }
}

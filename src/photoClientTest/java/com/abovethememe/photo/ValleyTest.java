package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Optional real terrain variant of TrailTest. A straight boardwalk controls distance while
 * retaining the overworld above and below the path and all the neighbouring hills. */
final class ValleyTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_VALLEY"));
    static final int Y=92,Z=1032;
    private static final Map<Long,int[]> measured=new HashMap<>();
    private static final Set<Long> appeared=new HashSet<>();
    private static UUID walker;
    private static double origin;
    private static int split;
    private static void require(boolean ok,String why) {
        if (!ok) throw new AssertionError(why);
    }
    static void deck(ServerLevel sl,int age) {
        if (age%8!=0 || age>33*8) return;
        int cx=127+age/8;
        sl.getChunk(cx,Z>>4);
        for (int x=cx*16;x<cx*16+16;x++) for (int z=Z-3;z<=Z+3;z++) {
            var floor=new BlockPos(x,Y-1,z);
            sl.setBlock(floor,Blocks.SPRUCE_PLANKS.defaultBlockState(),2);
            if ((x&15)==4 && Math.abs(z-Z)==2) {
                for (int y=Y-2;y>40 && sl.getBlockState(new BlockPos(x,y,z)).getCollisionShape(sl,new BlockPos(x,y,z)).isEmpty();y--)
                    sl.setBlock(new BlockPos(x,y,z),Blocks.SPRUCE_LOG.defaultBlockState(),2);
            }
            for (int h=1;h<=6;h++) sl.setBlock(floor.above(h),Blocks.AIR.defaultBlockState(),2);
            if (Math.abs(z-Z)==3) sl.setBlock(floor.above(),Blocks.SPRUCE_FENCE.defaultBlockState(),2);
        }
        var pos=TrailTest.marker(ChunkPos.asLong(cx,Z>>4));
        sl.setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),2);
        sl.setBlock(pos.above(),Blocks.LAPIS_BLOCK.defaultBlockState(),2);
    }
    static void measure(ServerLevel sl,Pig pig) {
        // Independent samples taken when the actor actually arrives. Do not ticket neighbours.
        var c=pig.chunkPosition();
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            var ch=sl.getChunkSource().getChunkNow(c.x+i,c.z+j);
            long k=ChunkPos.asLong(c.x+i,c.z+j);
            if (ch!=null && !measured.containsKey(k)) measured.put(k,PhotoRelief.outline(ch,Y));
        }
    }
    static void follow(ServerPlayer p,Pig pig,int age,Photo film,boolean returned) {
        if (split==0) {
            if (age%4==0) p.connection.teleport(Math.max(2053.5,pig.getX()-3),Y,Z+.5,-90,0);
        } else if (!returned) {
            // The actual self-timer participant heads west. Only the player receives position commands.
            west(p,film.end);
        } else if (age%4==0) p.connection.teleport(pig.getX()-3,Y,Z+.5,-90,0);
    }
    static PhotoLens timer(ServerPlayer p,Pig pig) {
        walker=p.getUUID();
        origin=pig.getX()-3;
        p.connection.teleport(origin,Y,Z+.5,-90,0);
        split=1;
        return new PhotoLens(new Vec3(pig.getX()-1.5,Y+2.65,Z-2.35),0,32,.64,1.55);
    }
    static void west(ServerPlayer p,int t) {
        p.connection.teleport(origin-Math.min(180,t)*.85,Y,Z+.5,90,0);
    }
    static void verify(Photo f,String label,int end) {
        var rim=f.data.getCompound("Rim");
        var expected=new TreeSet<Long>();
        for (long cell:f.terrain.keySet()) {
            for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++)
                expected.add(ChunkPos.asLong(ChunkPos.getX(cell)+i,ChunkPos.getZ(cell)+j));
        }
        expected.removeAll(f.terrain.keySet());
        int exact=0,water=0,leaves=0,low=320,high=-64,missing=0;
        for (long cell:expected) {
            int[] shape=rim.getIntArray(Long.toString(cell));
            if (!PhotoRelief.valid(shape)) { missing++;continue; }
            if (Arrays.equals(shape,measured.get(cell))) exact++;
            for (int i=0;i<256;i++) {
                int pixel=PhotoRelief.sample(shape,i&15,i>>4);
                if ((pixel&7)==PhotoRelief.WATER) water++;
                if ((pixel&7)==PhotoRelief.LEAVES) leaves++;
                low=Math.min(low,PhotoRelief.top(pixel));
                high=Math.max(high,PhotoRelief.top(pixel));
            }
        }
        double west=0;
        int count=0;
        for (var batch:f.frames.subMap(0,true,end,true).values()) for (var row:batch)
            if (walker.equals(row.getUUID("Key"))) {
                west=Math.max(west,origin-row.getDouble("X"));
                count++;
            }
        System.out.println("VALLEY-"+label+" columns="+f.terrain.size()+" rim="+rim.size()+"/"+expected.size()+
                " missing="+missing+" exact="+exact+" height="+low+".."+high+" water="+water+" leaves="+leaves+
                " west="+west+" playerSamples="+count);
        require(west>=100 && count>=end/2-1,"westbound player missing");
        require(f.terrain.size()==33 && expected.size()==72 && missing==0 && rim.size()==expected.size(),"incomplete perimeter");
        require(exact>0 && high>low,"no measured variation");
        require(f.focus.cast(f).byId.containsKey(walker),"player missing from cast");
    }
    static void inspect(long k,Photo film,CompoundTag packet) {
        for (int j:new int[]{-1,1}) {
            var cp=new ChunkPos(k);
            long world=ChunkPos.asLong(cp.x+(film.dx>>4),cp.z+j+(film.dz>>4));
            var row=packet.getCompound("Rim").getIntArray(Long.toString(world));
            if (row.length==128 && Arrays.equals(row,film.data.getCompound("Rim")
                    .getIntArray(Long.toString(ChunkPos.asLong(cp.x,cp.z+j))))) appeared.add(world);
        }
    }
    static void finish() {
        System.out.println("VALLEY-CLIENT sides="+appeared.size());
        require(appeared.size()==66,"missing side profiles on receiver");
    }
}

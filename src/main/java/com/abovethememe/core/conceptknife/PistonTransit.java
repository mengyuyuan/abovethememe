package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.aimu.AimuCuts;
import com.abovethememe.core.conceptknife.WorldConceptSavedData.PortalPair;
import com.abovethememe.core.conceptknife.WorldConceptSavedData.BlockStormCloud;
import com.abovethememe.core.conceptknife.WorldConceptSavedData.TimeStopZone;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;

/** One resolved vanilla stroke. Nothing in the source cells is changed during preparation. */
public final class PistonTransit {
    private record Load(BlockPos from,String host,Runnable install) {}
    private final ServerLevel level;
    private final Map<BlockPos,Load> loads=new HashMap<>();
    private final WorldConceptSavedData world;
    private final String dimension;

    private PistonTransit(ServerLevel level) {
        this.level=level;
        world=WorldConceptSavedData.get(level.getServer());
        dimension=level.dimension().location().toString();
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
    private boolean attached(BlockPos pos) {
        var data=BlockSeverSavedData.get(level);
        return data.getMask(pos)!=0 || data.getGraft(pos)!=null || data.pistons.bound(pos)
                || BlockUiGraftManager.getServerGraft(level,pos)!=null || PulseRuns.bound(level,pos)
                || AimuCuts.anchored(level,pos) || anchored(pos);
    }

    private boolean anchored(BlockPos pos) {
        long at=pos.asLong();
        for (var cloud:world.getBlockStormClouds())
            if (cloud.pos()==at && dimension.equals(cloud.dim())) return true;
        for (var zone:world.getTimeStopZones())
            if (zone.anchorBlockPos!=null && zone.anchorBlockPos==at && dimension.equals(zone.dim)) return true;
        return !world.getPortalPairs().isEmpty() && world.findPortalPartner(dimension,pos)!=null;
    }

    // Keep both directions of each link, the zone owner and its remaining time.
    private void shiftAnchors(BlockPos from,BlockPos to) {
        AimuCuts.moveFloor(level,from,to);
        if (!anchored(from)) return;
        long at=from.asLong(),dest=to.asLong();
        var pairs=world.getPortalPairs();
        for (int i=0;i<pairs.size();i++) {
            var p=pairs.get(i);
            if (p.posA()==at && dimension.equals(p.dimA()))
                pairs.set(i,new PortalPair(p.id(),dimension,dest,p.dimB(),p.posB()));
            else if (p.posB()==at && dimension.equals(p.dimB()))
                pairs.set(i,new PortalPair(p.id(),p.dimA(),p.posA(),dimension,dest));
        }
        var clouds=world.getBlockStormClouds();
        for (int i=0;i<clouds.size();i++) {
            var cloud=clouds.get(i);
            if (cloud.pos()==at && dimension.equals(cloud.dim()))
                clouds.set(i,new BlockStormCloud(dimension,dest,cloud.thunder()));
        }
        var zones=world.getTimeStopZones();
        for (int i=0;i<zones.size();i++) {
            var z=zones.get(i);
            if (z.anchorBlockPos==null || z.anchorBlockPos!=at || !dimension.equals(z.dim)) continue;
            zones.set(i,new TimeStopZone(z.id,dimension,z.x+to.getX()-from.getX(),
                    z.y+to.getY()-from.getY(),z.z+to.getZ()-from.getZ(),z.radius,z.remainingTicks,z.ownerUuid,dest));
        }
        world.setDirty();
        WorldConceptSavedData.syncToAll(level.getServer());
    }

    public static PistonTransit prepare(ServerLevel level,PistonStructureResolver path,Direction motion) {
        var stroke=new PistonTransit(level);
        for (var pos:path.getToDestroy()) if (stroke.attached(pos)) return null;
        for (var from:path.getToPush()) {
            var to=from.relative(motion);
            if (!path.getToPush().contains(to) && stroke.attached(to)) return null;
            if (!stroke.attached(from)) continue;
            var install=BlockUiGraftManager.stageMove(level,from,to);
            if (install==null) return null;
            stroke.loads.put(to,new Load(from.immutable(),id(level.getBlockState(from)),install));
        }
        return stroke;
    }

    // Vanilla installs each moving block entity farthest first, before reusing its source cell.
    public void move(BlockPos to) {
        var load=loads.remove(to);
        if (load==null) return;
        var data=BlockSeverSavedData.get(level);
        data.pistons.flights.hosts.put(to.asLong(),load.host);
        data.shift(level,load.from,to.immutable());
        shiftAnchors(load.from,to);
        load.install.run();
        data.setDirty();
    }

    static <T> T shift(Map<Long,T> map,BlockPos from,BlockPos to) {
        if (map==null || map.isEmpty()) return null;
        var value=map.remove(from.asLong());
        if (value!=null) map.put(to.asLong(),value);
        return value;
    }

    /** Only the one-cell handheld drive clears the source before installing the destination. */
    boolean clearSource(BlockPos from,int flags) {
        var flights=BlockSeverSavedData.get(level).pistons.flights;
        var previous=flights.clearing;
        flights.clearing=from;
        try {
            return level.setBlock(from,Blocks.AIR.defaultBlockState(),flags);
        } finally {
            flights.clearing=previous;
        }
    }
    public static boolean clearing(ServerLevel level,BlockPos pos) {
        return pos.equals(BlockSeverSavedData.get(level).pistons.flights.clearing);
    }

    // Survives chunk unload between the moving block and its actual host.
    static final class Flights {
        private BlockPos clearing;
        private final Map<Long,String> hosts=new HashMap<>();
        boolean empty() { return hosts.isEmpty(); }
        void save(CompoundTag tag) {
            if (hosts.isEmpty()) return;
            var list=new ListTag();
            hosts.forEach((pos,host)->{
                var entry=new CompoundTag();
                entry.putLong("at",pos);
                entry.putString("host",host);
                list.add(entry);
            });
            tag.put("pistonCargo",list);
        }
        void load(CompoundTag tag) {
            hosts.clear();
            var list=tag.getList("pistonCargo",Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) {
                var entry=list.getCompound(i);
                hosts.put(entry.getLong("at"),entry.getString("host"));
            }
        }
    }
    static boolean moving(ServerLevel level,BlockPos pos) {
        return BlockSeverSavedData.get(level).pistons.flights.hosts.containsKey(pos.asLong());
    }
    public static boolean landing(ServerLevel level,BlockPos pos,BlockState state) {
        var host=BlockSeverSavedData.get(level).pistons.flights.hosts.get(pos.asLong());
        return host!=null && host.equals(id(state));
    }
    public static void arrived(ServerLevel level,BlockPos pos,BlockState state) {
        if (state.is(Blocks.MOVING_PISTON)) return;
        var data=BlockSeverSavedData.get(level);
        if (data.pistons.flights.empty()) return;
        var host=data.pistons.flights.hosts.remove(pos.asLong());
        if (host==null) return;
        data.setDirty();
        if (!host.equals(id(state))) {
            BlockMechanicManager.clearBlockMaskSingle(level,pos,true);
            return;
        }
        PistonSurfaces.changed(level,pos);
        GraftedRedstone.refreshShapes(level,pos,true,true);
        level.updateNeighbourForOutputSignal(pos,state.getBlock());
        level.getChunkSource().getLightEngine().checkBlock(pos);
    }
}

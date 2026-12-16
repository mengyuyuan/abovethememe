package com.abovethememe.photo;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.ticks.*;

/** Save relative delays. A year in the album consumes none of a repeater's remaining ticks. */
final class PhotoTicks {
    // A time jump replaces this cell's history. Leave all neighbouring and edited cells alone.
    static void supersede(ServerLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState old,
                          net.minecraft.world.level.block.state.BlockState next) {
        var blocks=level.getBlockTicks();
        var fluids=level.getFluidTicks();
        if (blocks.hasScheduledTick(pos,old.getBlock()) || blocks.hasScheduledTick(pos,next.getBlock()))
            blocks.clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(pos));
        if (fluids.hasScheduledTick(pos,old.getFluidState().getType()) || fluids.hasScheduledTick(pos,next.getFluidState().getType()))
            fluids.clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(pos));
    }

    static void capture(LevelChunk chunk, CompoundTag out) {
        long now=chunk.getLevel().getGameTime();
        save(chunk.getBlockTicks(),BuiltInRegistries.BLOCK,now,out,"BlockTicks");
        save(chunk.getFluidTicks(),BuiltInRegistries.FLUID,now,out,"FluidTicks");
    }

    private static <T> void save(TickContainerAccess<T> ticks, Registry<T> ids, long now,
                                 CompoundTag out, String key) {
        if (!(ticks instanceof LevelChunkTicks<T> list) || list.count()==0) return;
        var stored=new ListTag();
        list.getAll().sorted(Comparator.comparingLong(ScheduledTick::subTickOrder)).forEach(t -> {
            var data=new CompoundTag();
            data.putString("Type",ids.getKey(t.type()).toString());
            data.putInt("X",t.pos().getX()&15);
            data.putInt("Z",t.pos().getZ()&15);
            data.putInt("Y",t.pos().getY());
            data.putLong("Remaining",Math.max(1,t.triggerTick()-now));
            data.putInt("Priority",t.priority().getValue());
            stored.add(data);
        });
        if (!stored.isEmpty()) out.put(key,stored);
    }

    static void restore(ServerLevel sl, LevelChunk chunk, CompoundTag data) {
        var pos=chunk.getPos().getWorldPosition();
        restore(sl,pos,sl.getBlockTicks(),BuiltInRegistries.BLOCK,data.getList("BlockTicks",10));
        restore(sl,pos,sl.getFluidTicks(),BuiltInRegistries.FLUID,data.getList("FluidTicks",10));
    }

    private static <T> void restore(ServerLevel sl,BlockPos corner,LevelTicks<T> ticks,Registry<T> ids,ListTag entries) {
        for (var raw:entries) {
            var row=(CompoundTag)raw;
            var key=ResourceLocation.tryParse(row.getString("Type"));
            int y=row.getInt("Y");
            if (key==null || !ids.containsKey(key) || y<Scene.LOW || y>=Scene.HIGH) continue;
            var pos=corner.offset(row.getInt("X")&15,y,row.getInt("Z")&15);
            long at=sl.getGameTime()+Math.min(Integer.MAX_VALUE,Math.max(1,row.getLong("Remaining")));
            ticks.schedule(new ScheduledTick<>(ids.get(key),pos,at,TickPriority.byValue(row.getInt("Priority")),sl.nextSubTickCount()));
        }
    }
}

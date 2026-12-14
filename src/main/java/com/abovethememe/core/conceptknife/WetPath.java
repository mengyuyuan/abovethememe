package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** A wave advances across the connected wet surface, visiting a cell at most once.
 * No area scan, chunk loading or recursive neighbour calls. */
final class WetPath {
    private final boolean spread,freeze,firstDye;
    private final ArrayDeque<BlockPos> frontier=new ArrayDeque<>();
    private final Set<Long> seen=new HashSet<>();
    private final DyeColor dye;
    private final DustParticleOptions dust;
    private int remaining, count, dry;

    static void start(ServerLevel level,WetPath path) {
        path.advance(level);
        if (path.more()) ActionSites.get(level).waves.add(path);
    }

    static void tick(ServerLevel level,java.util.List<WetPath> waves) {
        if (waves.isEmpty()) return;
        var active=java.util.List.copyOf(waves);
        waves.clear();
        for (var path:active) start(level,path);
    }

    WetPath(BlockPos start,boolean spread,boolean freeze,DyeColor dye,boolean firstDye) {
        this.spread=spread;
        this.freeze=freeze;
        this.firstDye=firstDye;
        this.dye=dye;
        int rgb=dye==null ? 0 : dye.getFireworkColor();
        dust=new DustParticleOptions(new Vector3f((rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f),1.1f);
        enqueue(start);
    }

    private void enqueue(BlockPos at) {
        if (seen.add(at.asLong())) frontier.add(at);
    }

    static boolean wet(ServerLevel level,BlockPos at) {
        // A previous pass leaves a temporary frozen skin. A repaired branch can
        // reconnect before that ice melts. Ordinary dry ice is not a wet surface.
        return level.isLoaded(at) && (level.getFluidState(at).is(FluidTags.WATER)
                || level.getBlockState(at).is(Blocks.FROSTED_ICE));
    }

    boolean more() { return !frontier.isEmpty(); }
    int count() { return count; }
    int dry() { return dry; }

    // Process one front per tick, slicing wide fronts without truncating the path.
    void advance(ServerLevel level) {
        if (remaining==0) remaining=frontier.size();
        int slice=Math.min(remaining,128);
        for (int i=0;i<slice;i++) {
            var at=frontier.remove();
            remaining--;
            if (!wet(level,at)) { dry++; continue; }
            count++;
            // Both stages belong to this contact, even if the first stage changes its medium.
            if (dye!=null && firstDye) color(level,at);
            if (freeze) freeze(level,at);
            if (dye!=null && !firstDye) color(level,at);
            if (spread) for (Direction dir:Direction.Plane.HORIZONTAL) enqueue(at.relative(dir));
        }
    }

    private static void freeze(ServerLevel level,BlockPos at) {
        BlockState state=level.getBlockState(at);
        FluidState fluid=state.getFluidState();
        // Keep waterlogged stairs, plants and inventory blocks intact.
        if (state.getBlock() instanceof LiquidBlock && !state.hasBlockEntity() && fluid.isSource()
                && fluid.is(FluidTags.WATER) && level.getBlockState(at.above()).isAir()) {
            if (level.setBlockAndUpdate(at,Blocks.FROSTED_ICE.defaultBlockState()))
                level.scheduleTick(at,Blocks.FROSTED_ICE,60+level.random.nextInt(61));
        }
    }

    private void color(ServerLevel level,BlockPos at) {
        int height=level.getBlockState(at).is(Blocks.FROSTED_ICE) ? 1 : 0;
        double y=height==1 ? at.getY()+1.07 : at.getY()+level.getFluidState(at).getHeight(level,at)+.05;
        level.sendParticles(dust,at.getX()+.5,y,at.getZ()+.5,9,.31,.04,.31,0);
        for (var sheep:level.getEntitiesOfClass(Sheep.class,new AABB(at).expandTowards(0,1,0))) {
            if (sheep.blockPosition().getX()==at.getX() && sheep.blockPosition().getZ()==at.getZ()
                    && !sheep.isSheared()) sheep.setColor(dye);
        }
        var floor=at.below();
        var state=level.getBlockState(floor);
        if (state.hasBlockEntity() || !state.getProperties().isEmpty()) return;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        // Only repaint a plain solid within the same registered material family.
        for (var color:DyeColor.values()) {
            String prefix=color.getName()+"_";
            if (!id.getPath().startsWith(prefix)) continue;
            String family=id.getPath().substring(prefix.length());
            if (!family.equals("wool") && !family.equals("terracotta") && !family.equals("concrete")
                    && !family.equals("stained_glass")) continue;
            var target=ResourceLocation.tryParse(id.getNamespace()+":"+dye.getName()+"_"+family);
            if (target==null || id.equals(target)) return;
            BuiltInRegistries.BLOCK.getOptional(target).ifPresent(block->{
                var next=block.defaultBlockState();
                if (!next.hasBlockEntity() && next.getProperties().isEmpty()) level.setBlockAndUpdate(floor,next);
            });
            return;
        }
    }
}

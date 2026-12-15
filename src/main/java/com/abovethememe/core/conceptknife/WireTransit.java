package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/** The only supply node remains the departure dust until the last leg commits. */
public final class WireTransit {
    private final BlockPos from,end;
    private final Direction direction;
    private final int distance;
    private int motion,remaining;

    public WireTransit(BlockPos from,BlockPos end,Direction direction) {
        this.from=from;
        this.end=end;
        this.direction=direction;
        distance=WirePath.bridge(from,end) ? from.distManhattan(end) : 1;
    }

    public boolean valid(ServerLevel level,ServerPlayer player) {
        return end.equals(WirePath.neighbor(level,from,direction,player)) && level.mayInteract(player,end);
    }

    public BlockPos end() { return end; }
    public int remaining() { return remaining; }
    public boolean arrived() { return motion==distance*WirePath.STEP_TICKS; }

    public Vec3 advance(ServerLevel level) {
        if (remaining>0) remaining--;
        else {
            motion++;
            if (!arrived() && motion%WirePath.STEP_TICKS==0) {
                var pos=from.relative(direction,motion/WirePath.STEP_TICKS);
                var state=level.getBlockState(pos);
                remaining=state.is(Blocks.COMPARATOR) ? 2 : CircuitParts.delay(level,pos,2*state.getValue(RepeaterBlock.DELAY));
            }
        }
        if (distance==1) return WirePath.travel(from,end,motion,0);
        double blocks=motion/(double)WirePath.STEP_TICKS;
        double rise=Math.min(1,Math.min(blocks,distance-blocks)*3)*.14;
        return WirePath.point(from,end,blocks/distance).add(0,rise,0);
    }

    /** No recursion through a ring. Releasing the key or changing intent begins a new run. */
    public static final class Run {
        private static final int MAX_STEPS=64;
        private final Set<Long> left=new HashSet<>();
        private Direction intent;
        public void input(Direction next) {
            if (intent!=next) left.clear();
            intent=next;
        }
        public boolean canLeave(BlockPos pos) {
            return left.size()<MAX_STEPS && !left.contains(pos.asLong());
        }
        public void left(BlockPos pos) {
            if (intent!=null) left.add(pos.asLong());
        }
    }
}

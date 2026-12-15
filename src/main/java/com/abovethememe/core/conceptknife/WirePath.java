package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** One edge of a dust network. No chunk loads, graph search or replacement blocks. */
public final class WirePath {
    public static final int STEP_TICKS = 4;

    public static final int MAX_DIODES = 16;

    private WirePath() {}

    public static boolean intact(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.getBlockState(pos).is(Blocks.REDSTONE_WIRE)
                && !BlockMechanicManager.hasFlag(level,pos,BlockMechanicManager.BLOCK_SPECIAL)
                && !GraftedRedstone.cut(level,pos);
    }

    @Nullable public static BlockPos neighbor(Level level, BlockPos from, Direction dir) {
        return neighbor(level,from,dir,null);
    }

    @Nullable public static BlockPos neighbor(Level level, BlockPos from, Direction dir, @Nullable Player rider) {
        if (!dir.getAxis().isHorizontal() || !intact(level,from)) return null;
        var side=level.getBlockState(from).getValue(RedStoneWireBlock.PROPERTY_BY_DIRECTION.get(dir));
        if (side==RedstoneSide.NONE) return null;
        BlockPos across=from.relative(dir);
        if (!level.hasChunkAt(across)) return null;
        var back=RedStoneWireBlock.PROPERTY_BY_DIRECTION.get(dir.getOpposite());
        var middle=level.getBlockState(across);
        if (middle.is(Blocks.REPEATER) || middle.is(Blocks.COMPARATOR)) {
            if (side!=RedstoneSide.SIDE) return null;
            BlockPos end=crossing(level,from,dir,rider);
            return end!=null && level.getBlockState(end).getValue(back)==RedstoneSide.SIDE ? end : null;
        }
        if (intact(level,across)) {
            return level.getBlockState(across).getValue(back)==RedstoneSide.SIDE
                    && side==RedstoneSide.SIDE ? across : null;
        }
        // Slabs can carry dust a level higher without rendering a full UP stripe.
        BlockPos high=across.above();
        if (intact(level,high) && level.getBlockState(high).getValue(back)==RedstoneSide.SIDE
                && !level.getBlockState(from.above()).isRedstoneConductor(level,from.above())
                && level.getBlockState(from.above()).getCollisionShape(level,from.above()).isEmpty())
            return high;
        BlockPos low=across.below();
        if (intact(level,low) && side==RedstoneSide.SIDE
                && level.getBlockState(low).getValue(back)!=RedstoneSide.NONE
                && level.getBlockState(across).getCollisionShape(level,across).isEmpty())
            return low;
        return null;
    }

    // Only evaluate a straight run between two real dust cells. Do not follow forks,
    // request missing chunks, or inject power into intermediate components.
    @Nullable private static BlockPos crossing(Level level,BlockPos from,Direction dir,@Nullable Player rider) {
        int signal=level.getBlockState(from).getValue(RedStoneWireBlock.POWER);
        for (int i=1; i<=MAX_DIODES+1 && signal>0; i++) {
            BlockPos pos=from.relative(dir,i);
            if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || rider!=null && !level.mayInteract(rider,pos)) return null;
            if (intact(level,pos)) return pos;
            var state=level.getBlockState(pos);
            boolean repeater=state.is(Blocks.REPEATER);
            if (i>MAX_DIODES || !(repeater || state.is(Blocks.COMPARATOR))
                    || state.getValue(RepeaterBlock.FACING)!=dir.getOpposite()
                    || BlockMechanicManager.hasFlag(level,pos,BlockMechanicManager.BLOCK_SPECIAL)
                    || GraftedRedstone.cut(level,pos)) return null;
            Direction side=dir.getClockWise(), other=side.getOpposite();
            BlockPos a=pos.relative(side), b=pos.relative(other);
            if (!level.hasChunkAt(a) || !level.hasChunkAt(b)) return null;
            int control=Math.max(level.getControlInputSignal(a,side,repeater),
                    level.getControlInputSignal(b,other,repeater));
            if (repeater) {
                if (!CircuitParts.unlocked(level,pos) && (state.getValue(RepeaterBlock.LOCKED) || control>0)) return null;
                signal=15;
            } else {
                signal=compare(signal,CircuitParts.sideInput(level,pos,state,control),state.getValue(ComparatorBlock.MODE)==ComparatorMode.SUBTRACT);
            }
        }
        return null;
    }

    static int compare(int main,int side,boolean subtract) {
        return subtract ? Math.max(0,main-side) : main<side ? 0 : main;
    }

    /** xxa is positive to the left. Snap to the nearest cardinal before approaching a fork. */
    @Nullable public static Direction intent(float yaw,float strafe,float forward) {
        if (!Float.isFinite(yaw) || !Float.isFinite(strafe) || !Float.isFinite(forward)
                || Math.abs(strafe)>1 || Math.abs(forward)>1
                || strafe*strafe+forward*forward<.01f) return null;
        return Direction.fromYRot(yaw-Math.toDegrees(Math.atan2(strafe,forward)));
    }

    /** Keep moving through an unambiguous elbow. Never guess which branch to take at a T. */
    @Nullable public static Direction choose(Direction input,Direction previous,
                                              boolean continuing, int mask) {
        if (input==null || !input.getAxis().isHorizontal()) return null;
        if ((mask & bit(input))!=0 && !(continuing && input==previous.getOpposite())) return input;
        if (!continuing) return null;
        int exits=mask & ~bit(previous.getOpposite());
        if (Integer.bitCount(exits)!=1) return null;
        return Direction.from2DDataValue(Integer.numberOfTrailingZeros(exits));
    }

    public static int bit(Direction d) { return 1 << d.get2DDataValue(); }

    public static boolean bridge(BlockPos from,BlockPos to) {
        return from.getY()==to.getY() && from.distManhattan(to)>=2;
    }

    /** A repeater samples its delay when the pulse departs. The next edge checks it anew. */
    public static Vec3 travel(BlockPos from,BlockPos to,int elapsed,int wait) {
        if (wait==0) return point(from,to,elapsed/(double)STEP_TICKS);
        int motion=elapsed<=STEP_TICKS ? elapsed : Math.max(STEP_TICKS, elapsed-wait);
        double t=motion/(2.0*STEP_TICKS);
        double rise=Math.min(1,Math.min(t,1-t)*6)*.14;
        return point(from,to,t).add(0,rise,0);
    }

    public static Vec3 point(BlockPos from,BlockPos to,double t) {
        Vec3 start=Vec3.atBottomCenterOf(from).add(0,.06,0);
        double h=t, y=0;
        if (to.getY()!=from.getY()) {
            // Rise along the exposed face before crossing the lip. Reverse this on descent.
            boolean up=to.getY()>from.getY();
            double p=up?t:1-t;
            double x=p<.25 ? p*1.36 : p<.5 ? .34 : .34+(p-.5)*1.32;
            h=up ? x : 1-x;
            double climbed=Math.max(0,Math.min(1,(p-.25)*4));
            y=up ? climbed : climbed-1;
        }
        return start.add((to.getX()-from.getX())*h,y,(to.getZ()-from.getZ())*h);
    }
}

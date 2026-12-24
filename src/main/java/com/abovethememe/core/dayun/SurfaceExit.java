package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Function;

/** F8 is an explicit exit. Never search for a new position on a movement or camera tick. */
final class SurfaceExit {
    private SurfaceExit() {}
    private static final int RANGE=16;

    static Vec3 find(ServerPlayer player,IFlat2dCapability cap) {
        Vec3 origin=player.position(), here=origin;
        if (cap.getSurfaceMode()==IFlat2dCapability.SurfaceMode.SURFACE_CLING
                && !cap.inSection() && cap.getAttachedFace()==Direction.DOWN) {
            var contact=SurfaceMotion.pose(player,cap).point(cap.getAttachedBlockPos(),Direction.DOWN);
            here=new Vec3(origin.x,contact.world().y-1.81,origin.z);
        }
        // Allow an ordinary wall/ceiling release into open air, including
        // over water. Only a displaced landing needs a dry floor.
        if (clear(player,here,false)) return here;
        var level=player.serverLevel();
        var exit=nearest(origin,cell->landing(level,player,cell));
        if (exit==null) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "hint.abovethememe.flat_no_room"),true);
        return exit;
    }

    /** Scan nearby shells once. A full block, slab or stair can put the
     * actual feet up to one block away from the integer search position. */
    static Vec3 nearest(Vec3 origin,Function<BlockPos,Vec3> candidate) {
        var base=BlockPos.containing(origin);
        Vec3 best=null;
        double distance=Double.POSITIVE_INFINITY;
        for (var cell:BlockPos.withinManhattan(base,RANGE,RANGE,RANGE)) {
            int d=base.distManhattan(cell)-3;
            if (d>0 && d*d>3*distance) break;
            var feet=candidate.apply(cell);
            if (feet==null) continue;
            double cost=feet.distanceToSqr(origin);
            if (best==null || cost<distance || cost==distance && feet.y>best.y) {
                best=feet;
                distance=cost;
            }
        }
        return best;
    }

    private static Vec3 landing(ServerLevel level,ServerPlayer player,BlockPos cell) {
        if (!level.isLoaded(cell) || level.isOutsideBuildHeight(cell.below())
                || level.isOutsideBuildHeight(cell.above()) || !level.getWorldBorder().isWithinBounds(cell)) return null;
        var space=level.getBlockState(cell);
        if (!space.getCollisionShape(level,cell).isEmpty() || unsafe(space)) return null;
        var floor=cell.below();
        var ground=level.getBlockState(floor);
        if (ground.isAir() || unsafe(ground) || unsafe(level.getBlockState(cell.above()))) return null;
        var shape=ground.getCollisionShape(level,floor);
        if (shape.isEmpty()) return null;
        double height=shape.max(Direction.Axis.Y);
        if (height>1) return null;
        var feet=new Vec3(cell.getX()+.5,floor.getY()+height,cell.getZ()+.5);
        return clear(player,feet,true)?feet:null;
    }

    private static boolean unsafe(BlockState state) {
        return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || CampfireBlock.isLitCampfire(state)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POINTED_DRIPSTONE)
                || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY);
    }

    private static boolean clear(ServerPlayer player,Vec3 feet,boolean landing) {
        var level=player.serverLevel();
        var box=new AABB(feet.x-.136,feet.y,feet.z-.136,feet.x+.136,feet.y+1.8,feet.z+.136);
        if (box.minY<level.getMinBuildHeight() || box.maxY>level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box)
                || level.getBlockCollisions(player,box).iterator().hasNext()) return false;
        if (landing && !level.getBlockCollisions(player,box.move(0,-.025,0)).iterator().hasNext()) return false;
        var prison=VoidPrisonManager.getPrison(player.getUUID());
        return (prison==null || VoidPrisonManager.isInsidePrison(prison,feet.x,feet.y,feet.z))
                && !VoidPrisonManager.shouldBlockDirectTeleport(player,feet.x,feet.y,feet.z,level.dimension());
    }
}

package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/** Shared by the held brush, the descending mesh and the terrain writer. */
public final class MountainSite {
    private MountainSite() {}

    // The shape is known while aiming. Mineral layers and the cast ID still vary per inscription.
    public static long seed(BlockPos origin, UUID author, long random) {
        long k = origin.asLong() ^ author.getMostSignificantBits() ^ author.getLeastSignificantBits();
        k = (k ^ k >>> 30) * 0xbf58476d1ce4e5b9L;
        k = (k ^ k >>> 27) * 0x94d049bb133111ebL;
        return (random & 0xffffffff00000000L) | ((k ^ k >>> 31) & 0xffffffffL);
    }

    /** Walk intersected cells only. Stop at the first unavailable chunk on both logical sides. */
    public static BlockPos locate(Level level, Player player, Vec3 eye, Vec3 look, double range) {
        Vec3 end = eye.add(look.scale(range));
        Optional<BlockPos> hit = BlockGetter.traverseBlocks(eye, end, level, (world, cell) -> {
            if (!world.hasChunkAt(cell)) return Optional.empty();
            if (world.isOutsideBuildHeight(cell)) return null;
            var state = world.getBlockState(cell);
            if (!state.getCollisionShape(world, cell).isEmpty()) return Optional.of(cell.above());
            if (!state.getFluidState().isEmpty()) return Optional.of(bed(world, cell, 12));
            return null;
        }, world -> Optional.empty());
        if (hit.isPresent()) return hit.get();
        Vec3 projected;
        if (look.y < -.05) {
            double t = Mth.clamp((player.getY() - 2 - eye.y) / look.y, 32, 180);
            projected = eye.add(look.scale(t));
        } else {
            Vec3 horiz = new Vec3(look.x, 0, look.z);
            Vec3 dir = horiz.lengthSqr() > .0001 ? horiz.normalize() : new Vec3(1, 0, 0);
            projected = player.position().add(dir.scale(72));
        }
        BlockPos pos = BlockPos.containing(projected);
        if (!level.hasChunkAt(pos)) {
            Vec3 delta = Vec3.atCenterOf(pos).subtract(player.position());
            Vec3 dir = delta.normalize();
            pos = player.blockPosition();
            for (double d = delta.length() - 12; d >= 12; d -= 12) {
                var step = BlockPos.containing(player.position().add(dir.scale(d)));
                if (level.hasChunkAt(step)) {
                    pos = step;
                    break;
                }
            }
        }
        if (!level.dimensionType().hasCeiling() && level.hasChunkAt(pos)) {
            // MOTION_BLOCKING is present in vanilla client chunk packets.
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            if (y > level.getMinBuildHeight()+1 && y < level.getMaxBuildHeight()-2) {
                return bed(level, new BlockPos(pos.getX(), y, pos.getZ()), 12);
            }
        }
        return bed(level, pos, 64);
    }

    public static BlockPos bed(Level level, BlockPos origin, int drop) {
        if (!level.hasChunkAt(origin)) return origin.immutable();
        BlockPos.MutableBlockPos cell = origin.mutable();
        for (int i=0; i<4 && !level.getBlockState(cell).getCollisionShape(level,cell).isEmpty(); i++) {
            cell.move(0,1,0);
        }
        for (int i=0; i<drop && cell.getY()>level.getMinBuildHeight()+1; i++) {
            var below = cell.below();
            if (!level.getBlockState(below).getCollisionShape(level,below).isEmpty()) return cell.immutable();
            cell.move(0,-1,0);
        }
        return origin.immutable();
    }

    /** Read before terrain replacement. A dry hit uses a zero offset. */
    public static float waterDepth(Level level, BlockPos bed) {
        if (!level.hasChunkAt(bed)) return 0;
        var at = bed.mutable();
        float depth = 0;
        for (int i=0; i<=12; i++) {
            var fluid = level.getFluidState(at);
            if (!fluid.is(FluidTags.WATER)) break;
            depth = i + fluid.getHeight(level, at);
            at.move(0,1,0);
        }
        return depth;
    }
}

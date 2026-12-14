package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** A passenger's own pose and heading, captured before the first vortex impulse. */
public record OceanPassage(Vec3 origin, float yaw, float pitch, Vec3 drift) {
    static OceanPassage capture(LivingEntity target, Vec3 displacement) {
        Vec3 motion = target.getDeltaMovement();
        // Walking players normally send position packets, not a server-side horizontal velocity.
        if (motion.horizontalDistanceSqr() < 1.e-6 && displacement.horizontalDistanceSqr() <= 1) {
            motion = displacement;
        }
        return new OceanPassage(target.position(), target.getYRot(), target.getXRot(), horizontal(motion));
    }

    public static Vec3 horizontal(Vec3 motion) {
        double speed = motion.horizontalDistance();
        if (!Double.isFinite(speed) || speed < 1.e-5) return Vec3.ZERO;
        return new Vec3(motion.x, 0, motion.z).scale(Math.min(1, .6 / speed));
    }

    /** Check the standing body, including headroom, even if the camera is currently swimming. */
    public static Optional<Vec3> landing(ServerLevel level, LivingEntity body, Vec3 origin, float yaw) {
        if (!Double.isFinite(origin.lengthSqr()) || Math.abs(origin.x) >= 30_000_000
                || Math.abs(origin.z) >= 30_000_000) return Optional.empty();
        BlockPos anchor = BlockPos.containing(origin);
        if (!level.getWorldBorder().isWithinBounds(anchor)) return Optional.empty();
        // On login no warmup ticket is guaranteed. Only the anchor chunk may be loaded here.
        level.getChunkAt(anchor);
        AABB shape = body.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.ZERO);
        if (clear(level, body, shape.move(origin))) return Optional.of(origin);

        Vec3 behind = Vec3.directionFromRotation(0, yaw).scale(-2);
        Vec3 nearest = null;
        double best = Double.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                BlockPos column = anchor.offset(dx, 0, dz);
                if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) continue;
                for (int dy = -5; dy <= 3; dy++) {
                    BlockPos floor = column.above(dy);
                    if (level.isOutsideBuildHeight(floor)) continue;
                    var support = level.getBlockState(floor).getCollisionShape(level, floor);
                    if (support.isEmpty()) continue;
                    Vec3 feet = Vec3.atBottomCenterOf(floor).add(0, support.max(Direction.Axis.Y), 0);
                    double distance = feet.distanceToSqr(origin);
                    if (distance < best && clear(level, body, shape.move(feet))) {
                        // Avoid pushing the rear camera into the very wall we escaped.
                        var sight = shape.move(feet).expandTowards(behind);
                        if (!level.noCollision(body, sight)) distance += 4;
                        if (distance < best) {
                            nearest = feet;
                            best = distance;
                        }
                    }
                }
            }
        }
        if (nearest != null) return Optional.of(nearest);
        // A solid rebuild can fill the whole search volume. Never carve an exit.
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, anchor);
        Vec3 top = Vec3.atBottomCenterOf(surface);
        if (surface.getY() > level.getMinBuildHeight() && level.getFluidState(surface.below()).isEmpty()
                && clear(level, body, shape.move(top))) return Optional.of(top);
        return Optional.empty();
    }

    private static boolean clear(ServerLevel level, LivingEntity body, AABB box) {
        if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()) return false;
        BlockPos low = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos high = BlockPos.containing(box.maxX, box.maxY - 1.e-6, box.maxZ);
        if (!level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)
                || !level.hasChunksAt(low, high) || !level.noCollision(body, box)) return false;
        for (BlockPos pos : BlockPos.betweenClosed(low.below(), high)) {
            var state = level.getBlockState(pos);
            if (state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE)
                    || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                    || state.is(Blocks.CACTUS)) return false;
        }
        return true;
    }
}

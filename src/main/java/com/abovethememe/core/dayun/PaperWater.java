package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** The boat, airborne controls and remote renderer all use the height under the hull.
 * Vanilla's water flag can be a tick behind movement, especially on a remote player. */
public final class PaperWater {
    private PaperWater() {}

    static double surface(LivingEntity body) {
        var level=body.level();
        double y=body.getY();
        var pos=BlockPos.containing(body.getX(),y,body.getZ());
        double height=top(level,pos,y);
        if (Double.isFinite(height)) return height;
        // The hull may just have crossed a block boundary while bobbing on a source.
        if (y-pos.getY()<.2 && level.getBlockState(pos).isAir()) return top(level,pos.below(),y);
        return Double.NaN;
    }

    private static double top(Level level,BlockPos pos,double feet) {
        if (!level.hasChunkAt(pos)) return Double.NaN;
        var water=level.getFluidState(pos);
        if (!water.is(FluidTags.WATER)) return Double.NaN;
        double y=pos.getY()+water.getHeight(level,pos);
        return feet<=y+.19 ? y : Double.NaN;
    }

    /** A short climb under normal collision handling. Keep the paddle direction until the
     * feet clear the lip, even when the water surface is no longer under the hull. */
    public record Landing(double top, Vec3 direction, int until) {
        public boolean advance(LivingEntity body, Vec3 input) {
            double rise = top - body.getY();
            if (body.tickCount >= until || body.onGround() || rise < -.04 || rise > 1.36
                    || input.dot(direction) <= 0) return false;
            Vec3 step = input.normalize().scale(.20);
            body.setDeltaMovement(step.x, Mth.clamp(rise+.012,-.04,.35), step.z);
            body.fallDistance = 0;
            return true;
        }
    }

    public static Landing bank(LivingEntity body, Vec3 input) {
        if (input.horizontalDistanceSqr() < 1e-4) return null;
        double surface = surface(body), feet = body.getY();
        if (!Double.isFinite(surface) || feet < surface-.28) return null;
        Vec3 step = input.normalize().scale(.33);
        Level level = body.level();
        AABB box = body.getBoundingBox().deflate(.001);
        AABB ahead = box.move(step);
        if (!level.hasChunkAt(BlockPos.containing(body.position().add(step)))) return null;
        // Use collision surfaces, including slabs and stairs. A full block above
        // a water source is about 1.11 blocks above the visible waterline.
        double limit = Math.min(surface+1.13, feet+1.35);
        AABB probe = new AABB(ahead.minX,feet+.001,ahead.minZ,ahead.maxX,limit+.001,ahead.maxZ);
        double top = feet;
        for (var shape : level.getBlockCollisions(body,probe)) {
            top = Math.max(top,shape.max(Direction.Axis.Y));
        }
        if (top <= feet || top > limit) return null;
        double rise = top-feet+.012;
        if (!level.noCollision(body,box.expandTowards(0,rise,0))
                || !level.noCollision(body,box.move(0,rise,0).expandTowards(step))) return null;
        return new Landing(top,step,body.tickCount+7);
    }

    static void floatAt(LivingEntity body,double surface) {
        if (!Double.isFinite(surface)) return;
        body.fallDistance=0;
        var v=body.getDeltaMovement();
        // Restore a small draft instead of continually pushing the hull out of the water.
        // A submerged column has water above the current block, including at its very top.
        var pos=body.blockPosition();
        boolean deep=body.level().getFluidState(pos.above()).is(FluidTags.WATER);
        double lift=deep ? .17 : Mth.clamp((surface-.07-body.getY())*.48,-.12,.17);
        body.setDeltaMovement(v.x,lift,v.z);
    }
}

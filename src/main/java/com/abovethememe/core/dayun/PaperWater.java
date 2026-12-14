package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** The boat, airborne controls and remote renderer all use the height under the hull.
 * Vanilla's water flag can be a tick behind movement, especially on a remote player. */
final class PaperWater {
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

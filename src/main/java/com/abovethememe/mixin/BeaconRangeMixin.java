package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BatchPlan;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(BeaconBlockEntity.class)
public abstract class BeaconRangeMixin implements BatchPlan.BeaconLevels {
    @Shadow private int levels;

    @Override public int above$levels() { return levels; }

    @ModifyArg(method="applyEffects",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/phys/AABB;inflate(D)Lnet/minecraft/world/phys/AABB;"),index=0)
    private static double above$range(double radius,@Local(argsOnly=true) Level level,
                                      @Local(argsOnly=true) BlockPos pos) {
        return BatchPlan.beaconRadius(level,pos,radius);
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BasePressurePlateBlock.class)
public abstract class SeveredPlateMixin {
    @Inject(method = "checkPressed", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severedPlate(Entity trigger, Level level, BlockPos pos, BlockState state, int signal, CallbackInfo ci) {
        if (GraftedRedstone.cut(level, pos)) ci.cancel();
    }

    // Shift the vanilla detection volume onto slabs, chests and other partial blocks only while
    // measuring a graft. Native sensitivity, ignoreBlockTriggers and weighted thresholds remain intact.
    @ModifyVariable(method = "getEntityCount", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static AABB abovethememe$hostSurface(AABB box) {
        return GraftedRedstone.plateBounds(box);
    }
}

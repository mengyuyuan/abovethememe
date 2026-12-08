package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.util.LightLevelAccessor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.BlockLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockLightEngine.class)
public abstract class BlockLightEngineMixin {

    @Inject(method = "getEmission", at = @At("HEAD"), cancellable = true, require = 0)
    private void abovethememe$severBlockLight(long packedPos, BlockState state, CallbackInfoReturnable<Integer> cir) {
        BlockGetter level = this instanceof LightLevelAccessor accessor ? accessor.abovethememe$getLightLevel() : null;
        int graftedLight = BlockMechanicManager.getGraftedLightByPackedPos(level, packedPos);
        if (graftedLight > 0) {
            cir.setReturnValue(graftedLight);
            return;
        }
        if (BlockMechanicManager.hasAnyFlagByPackedPos(level, packedPos, BlockMechanicManager.BLOCK_LIGHT)) {
            cir.setReturnValue(0);
            return;
        }
        int dyn = BlockMechanicManager.getDynamicLightByPackedPos(level, packedPos);
        if (dyn > 0) {
            cir.setReturnValue(dyn);
        }
    }
}

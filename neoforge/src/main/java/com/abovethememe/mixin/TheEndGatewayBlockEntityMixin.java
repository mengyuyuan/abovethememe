package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.world.level.block.EndGatewayBlock.class)
public abstract class TheEndGatewayBlockEntityMixin {
    @Inject(method="entityInside",at=@At("HEAD"),cancellable=true)
    private void abovethememe$severEndGatewayPortal(BlockState state,Level level,BlockPos pos,Entity entity,CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_PORTAL)) {
            ci.cancel();
        }
    }
}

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

@Mixin(TheEndGatewayBlockEntity.class)
public abstract class TheEndGatewayBlockEntityMixin {

    @Inject(method = "teleportEntity", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$severEndGatewayPortal(Level level, BlockPos pos, BlockState state,
                                                             Entity entity, TheEndGatewayBlockEntity gateway,
                                                             CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_PORTAL)) {
            ci.cancel();
        }
    }
}

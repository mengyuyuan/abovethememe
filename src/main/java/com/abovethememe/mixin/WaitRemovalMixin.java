package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineWait;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({HopperBlock.class,BrewingStandBlock.class})
public abstract class WaitRemovalMixin {
    @Inject(method="onRemove",at=@At("HEAD"))
    private void above$removed(BlockState state, Level level, BlockPos pos, BlockState next,
                               boolean moving, CallbackInfo ci) {
        if (level instanceof ServerLevel sl && !next.is(state.getBlock())) MachineWait.removed(sl,pos);
    }
}

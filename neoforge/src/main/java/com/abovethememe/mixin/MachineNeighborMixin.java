package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineDispenser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MachineNeighborMixin {
    @Inject(method = "handleNeighborChanged", at = @At("HEAD"))
    private void abovethememe$virtualDispenserEdge(Level level, BlockPos pos, Block other,
                                                  BlockPos changed, boolean moving, CallbackInfo ci) {
        if (level instanceof ServerLevel server) {
            com.abovethememe.core.conceptknife.PistonSurfaces.changed(server,pos);
            MachineDispenser.neighborChanged(server, pos);
        }
    }
}

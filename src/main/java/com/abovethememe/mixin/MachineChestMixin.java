package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineAutomation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChestBlock.class)
public abstract class MachineChestMixin {
    @Inject(method = "getContainer", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$singleChest(ChestBlock chest, BlockState state, Level level,
                                                BlockPos pos, boolean ignoreObstruction,
                                                CallbackInfoReturnable<Container> cir) {
        if (MachineAutomation.closed(level,pos)) cir.setReturnValue(null);
        else if (MachineAutomation.port(level,pos) instanceof ChestBlockEntity virtual) cir.setReturnValue(virtual);
        else if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && MachineAutomation.closed(level,pos.relative(ChestBlock.getConnectedDirection(state)))
                && level.getBlockEntity(pos) instanceof ChestBlockEntity half) cir.setReturnValue(half);
    }
}

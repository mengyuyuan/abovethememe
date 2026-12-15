package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CircuitParts;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DiodeBlock.class)
abstract class DiodeTimeMixin {
    @ModifyExpressionValue(method="checkTickOnNeighbor",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/DiodeBlock;getDelay(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int above$edge(int original,Level level,BlockPos pos) {
        return CircuitParts.delay(level,pos,original);
    }

    @ModifyExpressionValue(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/DiodeBlock;getDelay(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int above$tail(int original,BlockState state,ServerLevel level,BlockPos pos) {
        return CircuitParts.delay(level,pos,original);
    }
}

@Mixin(RepeaterBlock.class)
abstract class DiodeLockMixin {
    @Inject(method="isLocked",at=@At("HEAD"),cancellable=true)
    private void above$lock(LevelReader level,BlockPos pos,BlockState state,CallbackInfoReturnable<Boolean> cir) {
        if (CircuitParts.unlocked(level,pos)) cir.setReturnValue(false);
    }
}

@Mixin(ComparatorBlock.class)
abstract class ComparisonMixin {
    @ModifyExpressionValue(method={"calculateOutputSignal","shouldTurnOn"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/ComparatorBlock;getAlternateSignal(Lnet/minecraft/world/level/SignalGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int above$side(int side,Level level,BlockPos pos,BlockState state) {
        return CircuitParts.sideInput(level,pos,state,side);
    }
}

@Mixin(RedstoneTorchBlock.class)
abstract class TorchLogicMixin {
    @ModifyExpressionValue(method="neighborChanged",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/RedstoneTorchBlock;hasNeighborSignal(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean above$sample(boolean input,BlockState state,Level level,BlockPos pos) {
        return CircuitParts.torch(level,pos,input);
    }

    @ModifyExpressionValue(method="tick",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/RedstoneTorchBlock;hasNeighborSignal(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean above$apply(boolean input,BlockState state,ServerLevel level,BlockPos pos) {
        return CircuitParts.torch(level,pos,input);
    }
}

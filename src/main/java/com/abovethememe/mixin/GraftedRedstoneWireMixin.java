package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.GraftedRedstone;
import com.abovethememe.core.conceptknife.WirePulsePower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RedStoneWireBlock.class)
public abstract class GraftedRedstoneWireMixin {
    @Inject(method = "calculateTargetStrength", at = @At("RETURN"), cancellable = true)
    private void abovethememe$pulsePower(Level world, BlockPos wire, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() < 15 && world instanceof ServerLevel level && WirePulsePower.supplies(level, wire))
            cir.setReturnValue(15);
    }

    @Inject(method = "onRemove", at = @At("HEAD"))
    private void abovethememe$forgetPulse(BlockState state, Level world, BlockPos pos, BlockState replacement,
                                         boolean moving, CallbackInfo ci) {
        if (world instanceof ServerLevel level && state.is(Blocks.REDSTONE_WIRE) && !replacement.is(Blocks.REDSTONE_WIRE))
            WirePulsePower.removed(level, pos);
    }

    @Inject(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$connect(BlockGetter world, BlockPos wire, Direction dir, boolean climb,
                                      CallbackInfoReturnable<RedstoneSide> cir) {
        BlockPos neighbor = wire.relative(dir);
        if (GraftedRedstone.connected(world, neighbor, dir)) cir.setReturnValue(RedstoneSide.SIDE);
        else if (GraftedRedstone.cut(world, neighbor)) {
            boolean otherSource = BlockMechanicManager.hasGraftFlag(world, neighbor, BlockMechanicManager.GRAFT_REDSTONE)
                    || BlockMechanicManager.isDynamicRedstonePos(world, neighbor);
            cir.setReturnValue(otherSource ? RedstoneSide.SIDE : RedstoneSide.NONE);
        }
    }
}

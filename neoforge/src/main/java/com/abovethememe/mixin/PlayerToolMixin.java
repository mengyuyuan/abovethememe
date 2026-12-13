package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedMining;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
public abstract class PlayerToolMixin {
    @WrapMethod(method="getDigSpeed",remap=false)
    private float abovethememe$dig(BlockState state, BlockPos pos, Operation<Float> original) {
        try (var tool = BorrowedMining.view((Player)(Object)this,state)) {
            return original.call(state,pos);
        }
    }

    @WrapMethod(method="hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z")
    private boolean abovethememe$harvest(BlockState state, Operation<Boolean> original) {
        try (var tool = BorrowedMining.view((Player)(Object)this,state)) {
            return original.call(state);
        }
    }

    @WrapMethod(method="hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z")
    private boolean abovethememe$harvestAt(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
                                           Operation<Boolean> original) {
        try (var tool = BorrowedMining.view((Player)(Object)this, state)) {
            return original.call(state, level, pos);
        }
    }

}

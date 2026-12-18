package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(BlockBehaviour.class)
abstract class BlockWorkMixin {
    @ModifyExpressionValue(method="getDestroyProgress",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;)F"))
    private float oob$mining(float speed,BlockState state,Player player,BlockGetter world,BlockPos pos) {
        var work=Platform.EVENT_BUS.fire(new PlayerEvent.BreakSpeed(player,pos,speed));
        return work.isCanceled()?0:work.getNewSpeed();
    }
}

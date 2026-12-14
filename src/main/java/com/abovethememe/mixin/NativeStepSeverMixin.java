package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockEssence;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class NativeStepSeverMixin {
    @WrapOperation(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;stepOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/Entity;)V"))
    private void abovethememe$cutStep(Block block, Level level, BlockPos pos, BlockState state, Entity entity, Operation<Void> original) {
        com.abovethememe.core.conceptknife.ActionSites.stepped(level,pos,entity);
        if (!BlockEssence.severed(level,pos,BlockEssence.CONTACT)) original.call(block,level,pos,state,entity);
    }
}

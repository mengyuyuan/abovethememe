package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockHarvest;
import com.abovethememe.core.conceptknife.TraitParts;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(Block.class)
public abstract class HarvestLootMixin {
    @ModifyReturnValue(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"))
    private static List<ItemStack> abovethememe$inherit(List<ItemStack> drops, BlockState state, ServerLevel level,
                                                      BlockPos pos, BlockEntity blockEntity, Entity miner, ItemStack tool) {
        return TraitParts.carryMissing(BlockHarvest.loot(drops,state,level,pos,miner),state,blockEntity);
    }
}

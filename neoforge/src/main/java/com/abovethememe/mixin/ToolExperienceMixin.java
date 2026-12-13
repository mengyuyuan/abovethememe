package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedMining;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge reads Silk Touch and Fortune before the start callback and before loot.
 * Supply the same enchantments here, leaving event listeners free to override XP. */
@Mixin(net.minecraft.server.level.ServerPlayerGameMode.class)
public abstract class ToolExperienceMixin {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final protected net.minecraft.server.level.ServerPlayer player;

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="destroyBlock",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack abovethememe$xp(ItemStack hand,BlockPos pos) {
        return BorrowedMining.experience(player,player.level().getBlockState(pos),hand);
    }
}

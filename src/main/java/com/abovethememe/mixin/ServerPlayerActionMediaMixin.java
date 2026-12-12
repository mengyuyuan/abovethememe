package com.abovethememe.mixin;

import com.abovethememe.core.resonance.ActionMedia;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerPlayerActionMediaMixin {
    @WrapOperation(method = "handleUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;useItem(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"), require = 0)
    private InteractionResult abovethememe$use(ServerPlayerGameMode mode, ServerPlayer player, Level level,
                                               ItemStack stack, InteractionHand hand, Operation<InteractionResult> op) {
        try (var use = new ActionMedia.ItemUse(player, -1)) {
            return op.call(mode, player, level, stack, hand);
        }
    }

    @WrapOperation(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;useItemOn(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"), require = 0)
    private InteractionResult abovethememe$useOn(ServerPlayerGameMode mode, ServerPlayer player, Level level,
                                                 ItemStack stack, InteractionHand hand, BlockHitResult hit,
                                                 Operation<InteractionResult> op) {
        try (var use = new ActionMedia.ItemUse(player, -1)) {
            return op.call(mode, player, level, stack, hand, hit);
        }
    }

    @WrapOperation(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;releaseUsingItem()V"), require = 0)
    private void abovethememe$release(ServerPlayer player, Operation<Void> op) {
        try (var use = new ActionMedia.ItemUse(player, -1)) {
            op.call(player);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;doTick()V"), require = 0)
    private void abovethememe$identifyPlayer(ServerPlayer player, Operation<Void> tick) {
        Entity previous = ActionMedia.swapEmitter(player);
        try {
            tick.call(player);
        } finally {
            ActionMedia.swapEmitter(previous);
        }
    }
}

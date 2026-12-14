package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ToolWork;
import com.abovethememe.core.conceptknife.EnchantmentInheritance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.abovethememe.core.conceptknife.BlockHarvest;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import com.abovethememe.core.conceptknife.BorrowedItemCallbacks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerHarvestMixin {
    // An empty hand reaches onItemUseFirst but skips ItemStack.useOn in vanilla.
    @WrapOperation(method="useItemOn", at=@At(value="INVOKE", remap=false,
            target="Lnet/minecraft/world/item/ItemStack;onItemUseFirst(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult abovethememe$emptyHand(ItemStack stack, UseOnContext context, Operation<InteractionResult> op,
                                                     @Share("empty") LocalRef<UseOnContext> pending) {
        // This entry point is skipped on cancellation, item DENY and spectator access.
        if (stack.isEmpty()) pending.set(context);
        return op.call(stack,context);
    }

    @ModifyReturnValue(method="useItemOn",at=@At("RETURN"))
    private InteractionResult abovethememe$afterBlock(InteractionResult result,
                                                     @Share("empty") LocalRef<UseOnContext> pending) {
        var context = pending.get();
        if (result != InteractionResult.PASS || context==null || context.getPlayer()==null
                || !context.getPlayer().getMainHandItem().isEmpty()) return result;
        return BorrowedItemCallbacks.useOn(context);
    }

    @WrapOperation(method="useItemOn", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult abovethememe$useAfterHand(ItemStack stack, UseOnContext context, Operation<InteractionResult> op) {
        var user = context.getPlayer();
        if (user==null || stack.isEmpty() || user.getMainHandItem()!=stack
                || !user.isShiftKeyDown() && !ToolWork.available(user))
            return op.call(stack,context);
        int count = stack.getCount();
        int wear = stack.getDamageValue();
        var state = context.getLevel().getBlockState(context.getClickedPos());
        var result = op.call(stack,context);
        if (result!=InteractionResult.PASS || stack.getCount()!=count || stack.getDamageValue()!=wear
                || user.getMainHandItem()!=stack || user.getCooldowns().isOnCooldown(stack.getItem())
                || context.getLevel().getBlockState(context.getClickedPos())!=state) return result;
        return BorrowedItemCallbacks.useOn(context);
    }

    @ModifyArg(method="destroyBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"),index=5)
    private ItemStack abovethememe$enchantedTool(ItemStack stack) {
        return EnchantmentInheritance.tool(player,BlockHarvest.lootTool(player,stack),false);
    }

    @Shadow @Final protected ServerPlayer player;

    @org.spongepowered.asm.mixin.injection.Inject(method="destroyBlock",at=@At("HEAD"),cancellable=true)
    private void abovethememe$start(BlockPos pos,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        var owner=player;
        if(owner==null) return;
        var hand=owner.getMainHandItem();
        if (Boolean.TRUE.equals(com.abovethememe.core.conceptknife.ConceptItemGrafting.executeGraftedStartBreak(hand,pos,owner))
                || BlockHarvest.startTool(owner,pos)) cir.setReturnValue(false);
    }

    @WrapOperation(method="destroyBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;mineBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"))
    private void abovethememe$mine(ItemStack hand, Level level, BlockState state, BlockPos pos,
                                  Player owner, Operation<Void> original) {
        if (!BlockHarvest.mine(player,state,pos,hand)) original.call(hand,level,state,pos,owner);
    }

    @WrapMethod(method = "destroyBlock")
    private boolean abovethememe$harvest(BlockPos pos, Operation<Boolean> original) {
        return BlockHarvest.run(player,pos,() -> original.call(pos));
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;removeBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z"))
    private boolean abovethememe$remove(ServerPlayerGameMode mode, BlockPos pos, BlockState state, boolean canHarvest,
                                       Operation<Boolean> original) {
        return BlockHarvest.remove(player,pos,() -> original.call(mode,pos,state,canHarvest));
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity abovethememe$physicalInventory(ServerLevel level, BlockPos pos, Operation<BlockEntity> original) {
        if (BlockUiGraftManager.hasAnyVirtualBe() && BlockUiGraftManager.getServerGraft(level,pos) != null)
            return level.getChunkAt(pos).getBlockEntity(pos);
        return original.call(level,pos);
    }
}

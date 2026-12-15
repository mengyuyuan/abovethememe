package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.UseEmissions;
import com.abovethememe.core.conceptknife.ToolWork;
import com.abovethememe.core.conceptknife.BorrowedMining;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import com.abovethememe.core.conceptknife.BorrowedItemCallbacks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
public abstract class ClientToolMixin {
    @WrapOperation(method="destroyBlock",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/Item;canAttackBlock(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean above$observeCheck(Item item,BlockState state,Level level,BlockPos pos,Player player,
                                       Operation<Boolean> original) {
        return UseEmissions.gesture(player.getMainHandItem(),player,UseEmissions.Gesture.CHECK,null,pos,
                ()->original.call(item,state,level,pos,player));
    }

    // An empty hand reaches onItemUseFirst but skips ItemStack.useOn in vanilla.
    @WrapOperation(method="performUseItemOn", at=@At(value="INVOKE", remap=false,
            target="Lnet/minecraft/world/item/ItemStack;onItemUseFirst(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult abovethememe$emptyHand(ItemStack stack, UseOnContext context, Operation<InteractionResult> op,
                                                     @Share("empty") LocalRef<UseOnContext> pending) {
        // This entry point is skipped on cancellation, item DENY and spectator access.
        if (stack.isEmpty()) pending.set(context);
        return op.call(stack,context);
    }

    @ModifyReturnValue(method="performUseItemOn",at=@At("RETURN"))
    private InteractionResult abovethememe$afterBlock(InteractionResult result,
                                                     @Share("empty") LocalRef<UseOnContext> pending) {
        var context = pending.get();
        if (result != InteractionResult.PASS || context==null || context.getPlayer()==null
                || !context.getPlayer().getMainHandItem().isEmpty()) return result;
        return BorrowedItemCallbacks.useOn(context);
    }

    @WrapOperation(method="performUseItemOn", at=@At(value="INVOKE",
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

    @org.spongepowered.asm.mixin.injection.Inject(method="destroyBlock",at=@At("HEAD"),cancellable=true)
    private void abovethememe$start(BlockPos pos,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        var owner=net.minecraft.client.Minecraft.getInstance().player;
        if(owner==null) return;
        var hand=owner.getMainHandItem();
        if (Boolean.TRUE.equals(com.abovethememe.core.conceptknife.ConceptItemGrafting.executeGraftedStartBreak(hand,pos,owner))
                || BorrowedMining.clientStart(owner,pos)) cir.setReturnValue(false);
    }
}

package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Bus.Event.Result;
import com.abovethememe.fabric.Events.PlayerInteractEvent.RightClickBlock;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

@Mixin(net.minecraft.client.multiplayer.MultiPlayerGameMode.class)
abstract class BlockUseClientMixin {
    @Inject(method="performUseItemOn",at=@At("HEAD"),cancellable=true)
    private void oob$hit(net.minecraft.client.player.LocalPlayer player,InteractionHand hand,BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir,@Share("use") LocalRef<RightClickBlock> use) {
        if(player.isSpectator()) return;
        var event=Platform.EVENT_BUS.fire(new RightClickBlock(player,hand,hit));
        use.set(event);
        if(event.isCanceled()) cir.setReturnValue(event.getCancellationResult());
    }

    @WrapOperation(method="performUseItemOn",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult oob$item(ItemStack stack,UseOnContext context,Operation<InteractionResult> next,
            @Share("use") LocalRef<RightClickBlock> use) {
        if(use.get()!=null && use.get().getUseItem()==Result.DENY) return InteractionResult.PASS;
        return next.call(stack,context);
    }

    @WrapOperation(method="performUseItemOn",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/ItemInteractionResult;"))
    private ItemInteractionResult oob$block(BlockState state,ItemStack stack,Level level,Player player,InteractionHand hand,
            BlockHitResult hit,Operation<ItemInteractionResult> next,@Share("use") LocalRef<RightClickBlock> use) {
        if(use.get()!=null && use.get().getUseBlock()==Result.DENY) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return next.call(state,stack,level,player,hand,hit);
    }
}

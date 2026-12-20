package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.ItemActions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

@Mixin(ServerPlayer.class)
abstract class TossMixin {
    @Inject(method="drop(Z)Z",at=@At("HEAD"),cancellable=true)
    private void oob$allow(boolean all,CallbackInfoReturnable<Boolean> cir) {
        var player=(ServerPlayer)(Object)this;
        var stack=player.getMainHandItem();
        if(stack.getItem() instanceof ItemActions actions && !actions.onDroppedByPlayer(stack,player))
            cir.setReturnValue(false);
    }

    @ModifyExpressionValue(method="drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity oob$toss(ItemEntity entity,ItemStack stack,boolean random,boolean trace) {
        if(entity==null || !trace) return entity;
        var player=(ServerPlayer)(Object)this;
        return Platform.EVENT_BUS.post(new ItemTossEvent(player,entity))?null:entity;
    }
}

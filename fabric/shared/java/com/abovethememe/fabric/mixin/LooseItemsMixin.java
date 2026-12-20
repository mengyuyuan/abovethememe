package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.GameVersion;
import com.abovethememe.fabric.ItemActions;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemEntity.class)
abstract class LooseItemsMixin {
    @Shadow private int age;

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void oob$tick(CallbackInfo ci) {
        var entity=(ItemEntity)(Object)this;
        var stack=entity.getItem();
        if(stack.getItem() instanceof ItemActions actions && actions.onEntityItemUpdate(stack,entity)) ci.cancel();
    }

    @Inject(method="tick",at=@At(value="INVOKE",ordinal=1,target="Lnet/minecraft/world/entity/item/ItemEntity;discard()V"),cancellable=true)
    private void oob$expire(CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new ItemExpireEvent((ItemEntity)(Object)this))) {
            age=0;
            ci.cancel();
        }
    }

    @WrapOperation(method="hurt",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;)V"))
    private void oob$destroyed(ItemStack stack,ItemEntity entity,Operation<Void> original,DamageSource source,float damage) {
        if(stack.getItem() instanceof ItemActions actions) actions.onDestroyed(entity,source);
        else original.call(stack,entity);
    }

    @Inject(method="playerTouch",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"),cancellable=true)
    private void oob$pickup(Player player,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new EntityItemPickupEvent(player,(ItemEntity)(Object)this))) ci.cancel();
    }

    @WrapOperation(method="playerTouch",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean oob$received(Inventory inv,ItemStack stack,Operation<Boolean> original,Player player) {
        var old=stack.copy();
        boolean success=original.call(inv,stack);
        if(success && old.getCount()>stack.getCount()) {
            if(GameVersion.MODERN) Platform.EVENT_BUS.post(new ItemEntityPickupEvent.Post(player,old,stack));
            else Platform.EVENT_BUS.post(new PlayerEvent.ItemPickupEvent(player,old.copyWithCount(old.getCount()-stack.getCount())));
        }
        return success;
    }
}

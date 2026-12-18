package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemStack.class)
abstract class BreakItemMixin {
    @Inject(method="hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private void oob$broken(CallbackInfo ci,@Local(argsOnly=true) net.minecraft.server.level.ServerPlayer owner) {
        if(owner!=null) Platform.EVENT_BUS.post(new PlayerDestroyItemEvent(owner,((ItemStack)(Object)this).copy()));
    }
}

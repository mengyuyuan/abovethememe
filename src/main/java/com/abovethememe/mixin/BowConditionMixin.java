package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ArrowRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BowItem.class)
public abstract class BowConditionMixin {
    @WrapOperation(method="use",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;getProjectile(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack above$check(Player player,ItemStack bow,Operation<ItemStack> original) {
        return ArrowRules.start(bow,original.call(player,bow));
    }

    @Inject(method="releaseUsing",at=@At("HEAD"),cancellable=true)
    private void above$requireSource(ItemStack bow,Level level,LivingEntity user,int remaining,CallbackInfo ci) {
        if (ArrowRules.disconnected(bow)) ci.cancel();
    }

    @WrapOperation(method="releaseUsing",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;getProjectile(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack above$source(Player player,ItemStack bow,Operation<ItemStack> original) {
        return ArrowRules.release(player,bow,original.call(player,bow));
    }
}

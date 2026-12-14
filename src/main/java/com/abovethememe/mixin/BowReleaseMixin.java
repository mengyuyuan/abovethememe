package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BowCallbacks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class BowReleaseMixin {
    @WrapOperation(method="releaseUsing",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/Item;releaseUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void above$release(Item item,ItemStack bow,Level level,LivingEntity entity,int remaining,Operation<Void> original) {
        if (item instanceof BowItem && entity instanceof Player player)
            BowCallbacks.release(player,bow,()->original.call(item,bow,level,entity,remaining));
        else original.call(item,bow,level,entity,remaining);
    }
}

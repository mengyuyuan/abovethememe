package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;

@Mixin(BowItem.class)
abstract class DrawBowMixin {
    @Inject(method="releaseUsing",at=@At("HEAD"),cancellable=true)
    private void oob$release(ItemStack stack,Level level,LivingEntity user,int ticksLeft,CallbackInfo ci) {
        if(user instanceof Player p && Platform.EVENT_BUS.post(new ArrowLooseEvent(p,stack))) ci.cancel();
    }
}

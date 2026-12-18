package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

@Mixin(net.minecraft.world.inventory.FurnaceResultSlot.class)
abstract class SmeltMixin {
    @Shadow @Final private Player player;

    @Inject(method="checkTakeAchievements",at=@At("HEAD"))
    private void oob$result(ItemStack item,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(player,item));
    }
}

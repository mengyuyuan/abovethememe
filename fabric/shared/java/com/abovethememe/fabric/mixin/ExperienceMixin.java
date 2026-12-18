package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;

@Mixin(ExperienceOrb.class)
abstract class ExperienceMixin {
    @Inject(method="playerTouch",at=@At("HEAD"),cancellable=true)
    private void oob$xp(Player player,CallbackInfo ci) {
        if(!player.level().isClientSide && player.takeXpDelay==0
                && Platform.EVENT_BUS.post(new PlayerXpEvent.PickupXp(player,(ExperienceOrb)(Object)this))) ci.cancel();
    }
}

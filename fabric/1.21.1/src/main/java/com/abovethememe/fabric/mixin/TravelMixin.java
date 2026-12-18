package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

@Mixin({Entity.class,ServerPlayer.class})
abstract class TravelMixin {
    @Inject(method="changeDimension",at=@At("HEAD"),cancellable=true)
    private void oob$travel(net.minecraft.world.level.portal.DimensionTransition transition,CallbackInfoReturnable<Entity> cir) {
        var actor=(Entity)(Object)this;
        var target=transition.newLevel();
        if(target!=actor.level() && Platform.EVENT_BUS.post(new EntityTravelToDimensionEvent(actor,target.dimension()))) cir.setReturnValue(null);
    }
}

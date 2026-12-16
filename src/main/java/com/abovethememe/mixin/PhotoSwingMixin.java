package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class PhotoSwingMixin {
    @Inject(method="swing(Lnet/minecraft/world/InteractionHand;Z)V",at=@At("RETURN"))
    private void above$photoSwing(net.minecraft.world.InteractionHand hand,boolean broadcast,CallbackInfo ci) {
        var actor=(LivingEntity)(Object)this;
        if (actor.swinging && actor.swingTime==-1) PhotoCues.action(actor,"Swing");
    }
}

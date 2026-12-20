package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.EntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.*;

@Mixin(Entity.class)
abstract class SizeMixin {
    @ModifyExpressionValue(method="refreshDimensions",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Entity;getDimensions(Lnet/minecraft/world/entity/Pose;)Lnet/minecraft/world/entity/EntityDimensions;"))
    private EntityDimensions oob$dimensions(EntityDimensions size) {
        var self=(Entity)(Object)this;
        return Platform.EVENT_BUS.fire(new EntityEvent.Size(self,size,size.eyeHeight())).getNewSize();
    }
}

package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.EntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import net.minecraft.world.entity.*;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

@Mixin(Entity.class)
abstract class SizeMixin {
    @Shadow protected abstract float getEyeHeight(Pose pose,EntityDimensions size);

    @ModifyExpressionValue(method="refreshDimensions",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Entity;getDimensions(Lnet/minecraft/world/entity/Pose;)Lnet/minecraft/world/entity/EntityDimensions;"))
    private EntityDimensions oob$dimensions(EntityDimensions size,
            @Share("dimensions") LocalRef<EntityEvent.Size> result) {
        var self=(Entity)(Object)this;
        result.set(Platform.EVENT_BUS.fire(new EntityEvent.Size(self,size,getEyeHeight(self.getPose(),size))));
        return result.get().getNewSize();
    }

    @ModifyExpressionValue(method="refreshDimensions",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Entity;getEyeHeight(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F"))
    private float oob$eye(float eye,@Share("dimensions") LocalRef<EntityEvent.Size> result) {
        return result.get()==null?eye:result.get().getNewEyeHeight();
    }
}

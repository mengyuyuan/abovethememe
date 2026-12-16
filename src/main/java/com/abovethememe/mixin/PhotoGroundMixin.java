package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoMargin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class PhotoGroundMixin {
    @Inject(method="collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",at=@At("RETURN"),cancellable=true)
    private void above$printSurface(Vec3 velocity,CallbackInfoReturnable<Vec3> ci) {
        Vec3 normal=ci.getReturnValue();
        Vec3 surface=PhotoMargin.support((Entity)(Object)this,normal);
        if (surface!=normal) ci.setReturnValue(surface);
    }
}

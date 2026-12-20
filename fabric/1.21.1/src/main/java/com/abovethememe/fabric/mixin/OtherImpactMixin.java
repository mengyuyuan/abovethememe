package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Impacts;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.HitResult;

@Mixin(Projectile.class)
abstract class OtherImpactMixin {
    @Inject(method="hitTargetOrDeflectSelf",at=@At("HEAD"),cancellable=true)
    private void oob$impact(HitResult hit,CallbackInfoReturnable<ProjectileDeflection> cir) {
        var shot=(Projectile)(Object)this;
        if(!(shot instanceof AbstractArrow) && Impacts.skip(shot,hit)) cir.setReturnValue(ProjectileDeflection.NONE);
    }
}

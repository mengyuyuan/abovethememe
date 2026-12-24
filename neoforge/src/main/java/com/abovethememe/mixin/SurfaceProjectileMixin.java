package com.abovethememe.mixin;

import com.abovethememe.core.dayun.SurfaceCombat;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.EventHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AbstractArrow.class, ThrowableProjectile.class, AbstractHurtingProjectile.class})
abstract class SurfaceProjectileMixin extends Projectile {
    protected SurfaceProjectileMixin(EntityType<? extends Projectile> type,Level level) {
        super(type,level);
    }

    @Unique private void above$surfaceImpact(HitResult hit) {
        if (!EventHooks.onProjectileImpact(this,hit) && !isRemoved()) hitTargetOrDeflectSelf(hit);
    }

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void above$alongSurface(CallbackInfo ci) {
        if (!SurfaceCombat.follows(this)) return;
        super.tick();
        SurfaceCombat.move(this,this::canHitEntity,this::above$surfaceImpact);
        ci.cancel();
    }
}

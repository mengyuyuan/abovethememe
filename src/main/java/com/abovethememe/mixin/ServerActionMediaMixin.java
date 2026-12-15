package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.FlightImpact;
import com.abovethememe.core.resonance.ActionMedia;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerActionMediaMixin {
    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;tick()V"), require = 0)
    private void abovethememe$identifyCaster(Entity entity, Operation<Void> tick) {
        Entity previous = ActionMedia.swapEmitter(entity);
        try {
            if (entity instanceof Projectile) FlightImpact.tick(entity, () -> tick.call(entity));
            else tick.call(entity);
        } finally {
            ActionMedia.swapEmitter(previous);
        }
    }

    @WrapOperation(method = "tickPassenger", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;rideTick()V"), require = 0)
    private void abovethememe$identifyRider(Entity entity, Operation<Void> tick) {
        Entity previous = ActionMedia.swapEmitter(entity);
        try {
            tick.call(entity);
        } finally {
            ActionMedia.swapEmitter(previous);
        }
    }

    @Inject(method="sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I",
            at=@At("HEAD"),cancellable=true)
    private void above$hitParticles(ParticleOptions options,double x,double y,double z,int count,
                                    double dx,double dy,double dz,double speed,CallbackInfoReturnable<Integer> cir) {
        var media=com.abovethememe.core.conceptknife.HitEffects.media();
        if (media!=null && media.level()==(Object)this && media.particles(options,x,y,z,count,dx,dy,dz,speed))
            cir.setReturnValue(0);
    }

    @Inject(method = "sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I",
            at = @At("RETURN"), require = 0)
    private void abovethememe$observeParticle(ParticleOptions options, double x, double y, double z, int count,
                                             double dx, double dy, double dz, double speed,
                                             CallbackInfoReturnable<Integer> cir) {
        // The public broadcast still describes a real emission when nobody is currently in view.
        ActionMedia.particles((ServerLevel)(Object)this, options, x, y, z, count, dx, dy, dz, speed);
    }

    @Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/particles/ParticleOptions;ZDDDIDDDD)Z",
            at = @At("RETURN"), require = 0)
    private void abovethememe$observeVisibleParticle(ServerPlayer viewer, ParticleOptions options, boolean force,
                                                    double x, double y, double z, int count,
                                                    double dx, double dy, double dz, double speed,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            ActionMedia.particles((ServerLevel)(Object)this, options, x, y, z, count, dx, dy, dz, speed);
        }
    }
}

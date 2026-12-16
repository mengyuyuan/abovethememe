package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class PhotoSignalsMixin {
    @Inject(method="broadcastEntityEvent",at=@At("HEAD"))
    private void above$photoAction(Entity entity,byte event,CallbackInfo ci) {
        PhotoCues.signal(entity,event);
    }

    @Inject(method="broadcastDamageEvent",at=@At("HEAD"))
    private void above$photoHurt(Entity entity,net.minecraft.world.damagesource.DamageSource damage,CallbackInfo ci) {
        PhotoCues.damage(entity,damage);
    }

    @Inject(method="sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I",at=@At("HEAD"))
    private void above$photoParticles(ParticleOptions particle,double x,double y,double z,int count,
            double dx,double dy,double dz,double speed,CallbackInfoReturnable<Integer> ci) {
        PhotoCues.dust((ServerLevel)(Object)this,particle,x,y,z,count,dx,dy,dz,speed);
    }
}

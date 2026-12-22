package com.abovethememe.mixin.client;

import com.abovethememe.client.vfx.NativeBlockDisplay;
import com.abovethememe.core.conceptknife.FlightVisuals;
import com.abovethememe.core.conceptknife.HitEffects;
import com.abovethememe.core.conceptknife.FlightTrails;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.Entity;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
public abstract class NativeBlockDisplayMixin {
    @Inject(method="playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V",at=@At("HEAD"),cancellable=true)
    private void abovethememe$localAction(double x,double y,double z,net.minecraft.sounds.SoundEvent sound,
                                         net.minecraft.sounds.SoundSource category,float volume,float pitch,boolean delay,CallbackInfo ci) {
        var media=HitEffects.media();
        if (media!=null && media.level()==(Object)this && media.sound(null,new Vec3(x,y,z),sound,category,volume,pitch))
            ci.cancel();
    }

    @Inject(method="removeEntity",at=@At("HEAD"))
    private void abovethememe$endTrail(int id,Entity.RemovalReason reason,CallbackInfo ci) {
        FlightVisuals.removing((ClientLevel)(Object)this,id);
    }

    @Inject(method="tickEntities",at=@At("TAIL"))
    private void abovethememe$playTrails(CallbackInfo ci) {
        FlightTrails.tick((ClientLevel)(Object)this);
    }

    @WrapOperation(method="tickNonPassenger",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;tick()V"))
    private void abovethememe$trail(Entity entity,Operation<Void> original) {
        if (!com.abovethememe.core.authorbrush.SuspendedInk.clientTick(entity))
            FlightVisuals.tick(entity,()->original.call(entity));
    }

    @WrapOperation(method = "doAnimateTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void abovethememe$display(Block block, BlockState state, Level level, BlockPos pos, RandomSource random,
                                      Operation<Void> original) {
        if (!BlockEssence.severed(level,pos,BlockEssence.AMBIENT)) original.call(block,state,level,pos,random);
        NativeBlockDisplay.sample(level,pos);
    }

    @WrapOperation(method="addParticle",at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/LevelRenderer;addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V"))
    private void abovethememe$placeParticle(LevelRenderer renderer, ParticleOptions options, boolean forced,
                                             double x,double y,double z,double dx,double dy,double dz,Operation<Void> original) {
        var media=HitEffects.media();
        if (media!=null && media.level()==(Object)this && media.particles(options,x,y,z,0,dx,dy,dz,1)) return;
        if (FlightVisuals.particle(options,x,y,z,dx,dy,dz)) return;
        Vec3 p = NativeBlockDisplay.relocate(x,y,z);
        if (p == Vec3.ZERO) return;
        original.call(renderer,options,forced,p==null?x:p.x,p==null?y:p.y,p==null?z:p.z,dx,dy,dz);
    }

    @WrapOperation(method="addAlwaysVisibleParticle",at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/LevelRenderer;addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)V"))
    private void abovethememe$placeAlwaysVisible(LevelRenderer renderer, ParticleOptions options, boolean forced, boolean visible,
                                                 double x,double y,double z,double dx,double dy,double dz,Operation<Void> original) {
        var media=HitEffects.media();
        if (media!=null && media.level()==(Object)this && media.particles(options,x,y,z,0,dx,dy,dz,1)) return;
        if (FlightVisuals.particle(options,x,y,z,dx,dy,dz)) return;
        Vec3 p = NativeBlockDisplay.relocate(x,y,z);
        if (p == Vec3.ZERO) return;
        original.call(renderer,options,forced,visible,p==null?x:p.x,p==null?y:p.y,p==null?z:p.z,dx,dy,dz);
    }
}

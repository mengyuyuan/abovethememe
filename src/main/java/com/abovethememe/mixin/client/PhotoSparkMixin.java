package com.abovethememe.mixin.client;

import com.abovethememe.photo.SparkRecorder;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ParticleEngine.class)
abstract class PhotoSparkMixin implements SparkRecorder.Atlas {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final
    private java.util.Map<net.minecraft.resources.ResourceLocation,? extends SpriteSet> spriteSets;

    @Override public SpriteSet above$strip(net.minecraft.resources.ResourceLocation id) {
        return spriteSets.get(id);
    }

    // The factory identifies custom effects that reuse vanilla sprite sheets.
    @Inject(method="createParticle",at=@At("RETURN"))
    private void above$observeType(ParticleOptions options,double x,double y,double z,double dx,double dy,double dz,
                                   CallbackInfoReturnable<Particle> ci) {
        SparkRecorder.seen(ci.getReturnValue(),options);
    }
    // Some clients submit a sprite directly, without a registered factory.
    @Inject(method="add(Lnet/minecraft/client/particle/Particle;)V",at=@At("TAIL"))
    private void above$observeSprite(Particle particle,CallbackInfo ci) {
        SparkRecorder.seen(particle,null);
    }
}

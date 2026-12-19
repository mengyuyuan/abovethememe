package com.abovethememe.fabric.mixin.client;

import com.abovethememe.photo.SparkRecorder;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ParticleResources.class)
abstract class PhotoStripMixin implements SparkRecorder.Atlas {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final
    private java.util.Map<net.minecraft.resources.Identifier,? extends SpriteSet> spriteSets;

    @Override public SpriteSet above$strip(net.minecraft.resources.Identifier id) {
        return spriteSets.get(id);
    }

    // The factory identifies custom effects that reuse vanilla sprite sheets.
}

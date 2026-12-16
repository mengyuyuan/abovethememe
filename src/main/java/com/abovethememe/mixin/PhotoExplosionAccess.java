package com.abovethememe.mixin;

import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Forge 1.20.1 has no public accessor for the visual extent. */
@Mixin(Explosion.class)
public interface PhotoExplosionAccess {
    @Accessor("radius") float above$photoRadius();
}

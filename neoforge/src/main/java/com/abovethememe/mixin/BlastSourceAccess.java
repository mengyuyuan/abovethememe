package com.abovethememe.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 1.21.1 hides the exact damage token used by a detonation. */
@Mixin(Explosion.class)
public interface BlastSourceAccess {
    @Accessor("damageSource") DamageSource above$blastCause();
}

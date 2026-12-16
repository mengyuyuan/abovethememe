package com.abovethememe.mixin;

import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Sheep.class)
public interface PhotoSheepMixin {
    @Accessor("eatAnimationTick") void above$photoGrazing(int ticks);
}

package com.abovethememe.mixin;

import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightningBolt.class)
public interface HitBoltAccess {
    @Accessor("visualOnly") boolean above$visualOnly();
}

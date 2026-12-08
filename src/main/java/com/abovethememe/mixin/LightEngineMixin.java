package com.abovethememe.mixin;

import com.abovethememe.util.LightLevelAccessor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import javax.annotation.Nullable;

@Mixin(LightEngine.class)
public abstract class LightEngineMixin implements LightLevelAccessor {

    @Shadow
    @Final
    protected LightChunkGetter chunkSource;

    @Override
    @Nullable
    public BlockGetter abovethememe$getLightLevel() {
        return this.chunkSource != null ? this.chunkSource.getLevel() : null;
    }
}

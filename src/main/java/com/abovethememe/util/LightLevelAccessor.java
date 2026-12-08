package com.abovethememe.util;

import net.minecraft.world.level.BlockGetter;

import javax.annotation.Nullable;

public interface LightLevelAccessor {
    @Nullable
    BlockGetter abovethememe$getLightLevel();
}

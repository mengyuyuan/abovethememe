package com.abovethememe.fabric;

import net.minecraft.nbt.CompoundTag;

/** Injected on Entity by Loom at compile time and by EntityMemoryMixin at runtime. */
public interface EntityMemory {
    interface Storage { Memory oob$memory(); }
    default Memory oob$memory() { return ((Storage)this).oob$memory(); }
    default CompoundTag oob$tag() { return oob$memory().data; }
}

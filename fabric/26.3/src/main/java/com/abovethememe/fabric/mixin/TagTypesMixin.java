package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.TagTypes;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(CompoundTag.class)
abstract class TagTypesMixin implements TagTypes {}

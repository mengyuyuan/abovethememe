package com.abovethememe.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BasePressurePlateBlock.class)
public interface NativePlateAccess {
    @Invoker("getSignalStrength") int abovethememe$measure(Level level, BlockPos pos);
    @Invoker("getPressedTime") int abovethememe$sampleTicks();
    @Accessor("type") BlockSetType abovethememe$plateSounds();
}

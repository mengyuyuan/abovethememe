package com.abovethememe.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.ButtonBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ButtonBlock.class)
public interface NativeButtonAccess {
    @Accessor("ticksToStayPressed") int abovethememe$pulseTicks();
    @Accessor("type") net.minecraft.world.level.block.state.properties.BlockSetType abovethememe$buttonType();
    @Invoker("playSound") void abovethememe$click(Player player, LevelAccessor level, BlockPos pos, boolean pressed);
}

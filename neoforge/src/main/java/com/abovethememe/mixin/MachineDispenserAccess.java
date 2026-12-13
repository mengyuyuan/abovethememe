package com.abovethememe.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Virtual dispatch also selects DropperBlock's inventory transfer and Forge hooks. */
@Mixin(DispenserBlock.class)
public interface MachineDispenserAccess {
    @Invoker("dispenseFrom")
    void abovethememe$dispenseFrom(ServerLevel level, net.minecraft.world.level.block.state.BlockState state, BlockPos pos);
}

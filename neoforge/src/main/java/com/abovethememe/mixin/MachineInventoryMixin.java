package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.MachineAutomation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;

import net.neoforged.neoforge.capabilities.Capabilities;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The sided overrides in Forge do not all delegate to BaseContainerBlockEntity. */
@Mixin(value=net.neoforged.neoforge.capabilities.BlockCapability.class,remap=false)
public abstract class MachineInventoryMixin {
    @Inject(method="getCapability",at=@At("HEAD"),cancellable=true)
    private void abovethememe$closePort(net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,BlockEntity be,Object context,
            CallbackInfoReturnable<Object> cir) {
        if ((Object)this != net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK) return;
        if (be != null) {
            if (MachineAutomation.disabled(be)) cir.setReturnValue(null);
            return;
        }
        if (MachineAutomation.closed(level, pos)) {
            cir.setReturnValue(null);
            return;
        }
        var mounted = MachineAutomation.port(level, pos);
        if (mounted == null) return;
        var side = (net.minecraft.core.Direction)context;
        // Route providers using the mounted state and tile. Supplying a tile avoids recursive lookups.
        var result = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                pos, mounted.getBlockState(), mounted, side);
        if (result == null && mounted instanceof net.minecraft.world.WorldlyContainer sided && side != null)
            result = new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(sided, side);
        else if (result == null && mounted instanceof net.minecraft.world.Container inventory)
            result = new net.neoforged.neoforge.items.wrapper.InvWrapper(inventory);
        cir.setReturnValue(result);
    }
}

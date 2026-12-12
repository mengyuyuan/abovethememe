package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineAutomation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The sided overrides in Forge do not all delegate to BaseContainerBlockEntity. */
@Mixin(value = {BaseContainerBlockEntity.class, AbstractFurnaceBlockEntity.class, BrewingStandBlockEntity.class,
        ChestBlockEntity.class, ChiseledBookShelfBlockEntity.class}, remap = false)
public abstract class MachineInventoryMixin {
    @Inject(method = "getCapability", at = @At("HEAD"), cancellable = true, remap = false)
    private <T> void abovethememe$closePort(Capability<T> cap, Direction side,
                                            CallbackInfoReturnable<LazyOptional<T>> cir) {
        if (cap == ForgeCapabilities.ITEM_HANDLER && MachineAutomation.disabled((BlockEntity)(Object)this))
            cir.setReturnValue(LazyOptional.empty());
    }
}

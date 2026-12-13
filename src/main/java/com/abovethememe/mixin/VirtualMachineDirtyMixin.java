package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineWait;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Shadow;
import com.abovethememe.core.conceptknife.VirtualMachineScope;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
public abstract class VirtualMachineDirtyMixin implements MachineWait.Data {
    @Shadow(remap=false) private CompoundTag customPersistentData;
    @Override public CompoundTag above$waitData() { return customPersistentData; }

    @Inject(method = "setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("HEAD"), cancellable = true)
    private static void abovethememe$noDirtyHost(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (level instanceof ServerLevel sl && VirtualMachineScope.override(sl,pos)) ci.cancel();
    }
}

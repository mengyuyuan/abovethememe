package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BrewProgress;
import com.abovethememe.core.conceptknife.MachineWait;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingWaitMixin {
    @Inject(method="serverTick",at=@At("HEAD"),cancellable=true)
    private static void above$betweenBatches(Level level, BlockPos pos, BlockState state, BrewingStandBlockEntity be,
                                              CallbackInfo ci) {
        if (com.abovethememe.core.bitter.MachineCare.paused(be)
                || BrewProgress.paused(be) || MachineWait.brewingPaused(be)) ci.cancel();
    }

    @Inject(method="serverTick",at=@At("TAIL"))
    private static void above$afterProgress(Level level, BlockPos pos, BlockState state, BrewingStandBlockEntity be,
                                            CallbackInfo ci) {
        BrewProgress.advanced(be);
    }

    // The event is reached only after the loader's cancellable brew hook,
    // recipe application and ingredient consumption have all finished.
    @Inject(method="doBrew",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"))
    private static void above$pauseAfterBrew(Level level, BlockPos pos, NonNullList<ItemStack> slots, CallbackInfo ci) {
        if (level.getBlockEntity(pos) instanceof BrewingStandBlockEntity be) MachineWait.brewed(be);
    }
}

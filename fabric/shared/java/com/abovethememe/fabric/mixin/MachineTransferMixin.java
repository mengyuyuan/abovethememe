package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.core.conceptknife.MachineAutomation;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Guard the same native and transplanted containers for sided Fabric pipes as for hoppers. */
@Mixin(targets="net.fabricmc.fabric.impl.lookup.block.BlockApiLookupImpl",remap=false)
abstract class MachineTransferMixin {
    @Inject(method="find",at=@At("HEAD"),cancellable=true)
    private void oob$port(Level level, BlockPos pos, BlockState state, BlockEntity be,
                          Object side, CallbackInfoReturnable<Object> cir) {
        if ((Object)this!=ItemStorage.SIDED || level.isClientSide) return;
        if (be!=null ? MachineAutomation.disabled(be) : MachineAutomation.closed(level,pos)) {
            cir.setReturnValue(null);
        } else if (be==null && MachineAutomation.port(level,pos) instanceof Container box) {
            cir.setReturnValue(InventoryStorage.of(box,(Direction)side));
        }
    }
}

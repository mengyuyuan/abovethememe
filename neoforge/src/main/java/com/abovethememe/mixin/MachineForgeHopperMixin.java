package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.MachineAutomation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
public abstract class MachineForgeHopperMixin {
    @Inject(method = "getItemHandlerAt(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/core/Direction;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abovethememe$inventory(Level level, double x, double y, double z, Direction face,
                                              CallbackInfoReturnable<Optional<Pair<IItemHandler,Object>>> cir) {
        var pos = BlockPos.containing(x,y,z);
        if (MachineAutomation.closed(level,pos)) {
            cir.setReturnValue(Optional.empty());
            return;
        }
        var port = MachineAutomation.port(level,pos);
        if (port != null)
            cir.setReturnValue(Port.getCapability(port, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,face)
                    .map(handler -> Pair.of(handler,port)));
    }
}

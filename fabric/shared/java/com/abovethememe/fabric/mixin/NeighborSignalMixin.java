package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

@Mixin(ServerLevel.class)
abstract class NeighborSignalMixin {
    @Inject(method={"updateNeighborsAt","updateNeighborsAtExceptFromFacing"},at=@At("HEAD"),cancellable=true)
    private void oob$notify(CallbackInfo ci,@Local(argsOnly=true) BlockPos pos) {
        var level=(ServerLevel)(Object)this;
        if(level.hasChunkAt(pos) && Platform.EVENT_BUS.post(new BlockEvent.NeighborNotifyEvent(level,pos))) ci.cancel();
    }
}

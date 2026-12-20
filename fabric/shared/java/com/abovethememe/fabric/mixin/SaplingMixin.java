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
import net.minecraft.world.level.block.SaplingBlock;

@Mixin(SaplingBlock.class)
abstract class SaplingMixin {
    @Inject(method="advanceTree",at=@At("HEAD"),cancellable=true)
    private void oob$grow(CallbackInfo ci,@Local(argsOnly=true) ServerLevel level,@Local(argsOnly=true) BlockPos pos) {
        var event=Platform.EVENT_BUS.fire(new SaplingGrowTreeEvent(level,pos));
        if(event.isCanceled() || event.getResult()==com.abovethememe.fabric.Bus.Event.Result.DENY) ci.cancel();
    }
}

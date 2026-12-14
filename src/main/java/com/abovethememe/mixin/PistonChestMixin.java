package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.PistonMotion;
import com.abovethememe.core.conceptknife.PistonParts;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChestBlockEntity.class)
public abstract class PistonChestMixin {
    @Inject(method="triggerEvent",at=@At("HEAD"),cancellable=true)
    private void above$motion(int id,int arg,CallbackInfoReturnable<Boolean> cir) {
        if (PistonMotion.event((ChestBlockEntity)(Object)this,id,arg)) cir.setReturnValue(true);
    }

    @Inject(method="signalOpenCount",at=@At("HEAD"))
    private void above$stroke(Level level, BlockPos pos, BlockState state, int oldCount, int newCount, CallbackInfo ci) {
        PistonParts.lid(level,pos,state,oldCount,newCount);
    }
}

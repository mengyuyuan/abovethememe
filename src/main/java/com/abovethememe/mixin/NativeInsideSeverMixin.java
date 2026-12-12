package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockEssence;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class NativeInsideSeverMixin {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void abovethememe$cutContact(Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (BlockEssence.severed(level,pos,BlockEssence.CONTACT)) ci.cancel();
    }
}

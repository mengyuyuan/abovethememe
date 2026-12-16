package com.abovethememe.mixin.client;

import com.abovethememe.photo.Viewer;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The recorded lid follows photo time. A real chest opened by a visitor can still lift it. */
@Mixin(ChestBlockEntity.class)
abstract class PhotoLidMixin {
    @Inject(method="getOpenNess",at=@At("RETURN"),cancellable=true)
    private void above$lid(float partial,CallbackInfoReturnable<Float> result) {
        var chest=(ChestBlockEntity)(Object)this;
        if (chest.getLevel()==null || !chest.getLevel().isClientSide) return;
        float live=result.getReturnValueF();
        float height=Viewer.lidHeight(chest,live);
        if (height!=live) result.setReturnValue(height);
    }
}

package com.abovethememe.mixin.client;

import com.abovethememe.client.dayun.SurfaceCursor;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Let the regular client game mode handle breaking, using, placing and attacking. */
@Mixin(GameRenderer.class)
public abstract class PlanePickMixin {
    @Inject(method="pick(F)V",at=@At("TAIL"))
    private void above$section(float partial,CallbackInfo ci) { SurfaceCursor.pick(); }
}

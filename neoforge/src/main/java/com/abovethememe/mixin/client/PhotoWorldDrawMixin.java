package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmDraws;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class PhotoWorldDrawMixin {
    @WrapOperation(method="render",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"),require=0)
    private void above$photoWorld(GameRenderer renderer,DeltaTracker delta,Operation<Void> draw) {
        FilmDraws.begin(delta.getGameTimeDeltaPartialTick(false));
        try { draw.call(renderer,delta); }
        finally { FilmDraws.end(); }
    }
}

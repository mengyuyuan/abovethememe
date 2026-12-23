package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmDraws;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class PhotoWorldDrawMixin {
    @WrapOperation(method="render",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"),require=0)
    private void above$photoWorld(GameRenderer renderer,Operation<Void> draw) {
        FilmDraws.begin(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        try { draw.call(renderer); }
        finally { FilmDraws.end(); }
    }
}

package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmDraws;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class PhotoWorldDrawMixin {
    @WrapOperation(method="render",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/GameRenderer;renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V"),require=0)
    private void above$photoWorld(GameRenderer renderer,float partial,long finish,PoseStack pose,Operation<Void> draw) {
        FilmDraws.begin(partial);
        try { draw.call(renderer,partial,finish,pose); }
        finally { FilmDraws.end(); }
    }
}

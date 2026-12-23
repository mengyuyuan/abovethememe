package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmCanvas;
import com.abovethememe.photo.FilmDraws;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
abstract class PhotoFeatureDrawMixin {
    @Inject(method="getVertexBuilder",at=@At("RETURN"))
    private void above$material(RenderType type,CallbackInfoReturnable<VertexConsumer> result) {
        if (FilmDraws.active() && result.getReturnValue() instanceof FilmCanvas.Target target)
            target.above$photoMaterial(type);
    }
}

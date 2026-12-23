package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmOffset;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderType.class)
abstract class PhotoOffsetMixin implements FilmOffset {
    @Unique private int above$offset;

    @Override public int above$photoOffset() { return above$offset; }

    @ModifyArg(method="end",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/BufferBuilder$RenderedBuffer;)V"),index=0)
    private com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer above$observeBatch(com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer batch) {
        if (com.abovethememe.photo.FilmDraws.active()) {
            var state=batch.drawState();
            com.abovethememe.photo.FilmDraws.pass((RenderType)(Object)this,batch.vertexBuffer(),state.format(),state.mode(),state.vertexCount());
        }
        return batch;
    }

    @Inject(method="energySwirl",at=@At("RETURN"))
    private static void above$translation(ResourceLocation texture,float u,float v,CallbackInfoReturnable<RenderType> result) {
        ((PhotoOffsetMixin)(Object)result.getReturnValue()).above$offset=(FilmOffset.unit(u)<<16)|(FilmOffset.unit(v)&65535);
    }
}

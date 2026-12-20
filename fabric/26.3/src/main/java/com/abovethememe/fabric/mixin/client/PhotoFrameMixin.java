package com.abovethememe.fabric.mixin.client;

import com.abovethememe.photo.FilmFrame;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteContents.AnimationState.class)
abstract class PhotoFrameMixin implements FilmFrame {
    @Unique private volatile int above$tile;
    @ModifyExpressionValue(method="drawToAtlas",at=@At(value="FIELD",ordinal=0,
            target="Lnet/minecraft/client/renderer/texture/SpriteContents$FrameInfo;index:I"))
    private int above$currentFrame(int index) {
        above$tile=index;
        return index;
    }
    @Override public int above$tileIndex() { return above$tile; }
}

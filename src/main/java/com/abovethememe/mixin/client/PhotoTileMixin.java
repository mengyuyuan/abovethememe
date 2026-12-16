package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmAtlas;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the sprite's current mip-zero region, including vanilla's interpolated frame.
 * No pixel copies, tick polling or GPU readback on the upload path. */
@Mixin(SpriteContents.class)
abstract class PhotoTileMixin implements FilmAtlas.Frame {
    @Unique private NativeImage above$frame;
    @Unique private int above$x,above$y;

    @Inject(method="upload(IIII[Lcom/mojang/blaze3d/platform/NativeImage;)V",at=@At("TAIL"))
    private void above$frameUploaded(int x,int y,int sx,int sy,NativeImage[] images,CallbackInfo info) {
        if (images.length==0) return;
        above$frame=images[0];
        above$x=sx;
        above$y=sy;
    }
    @Override public NativeImage above$photoImage() { return above$frame; }
    @Override public int above$photoX() { return above$x; }
    @Override public int above$photoY() { return above$y; }
}

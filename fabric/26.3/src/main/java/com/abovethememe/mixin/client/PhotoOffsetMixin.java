package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmOffset;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RenderType.class)
abstract class PhotoOffsetMixin implements FilmOffset {
    @Unique private int above$offset;

    @Override public int above$photoOffset() { return above$offset; }

    @Override public void above$photoOffset(int offset) { above$offset=offset; }
}

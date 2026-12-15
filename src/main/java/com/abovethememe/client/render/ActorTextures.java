package com.abovethememe.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

final class ActorTextures {
    private ActorTextures() {}
    static ResourceLocation player(UUID id,PlayerInfo info,ResourceLocation previous) {
        if (info!=null) return info.getSkinLocation();
        return previous!=null ? previous : DefaultPlayerSkin.getDefaultSkin(id);
    }
    static SpriteContents sprite(ResourceLocation id,NativeImage image) {
        return new SpriteContents(id,new FrameSize(image.getWidth(),image.getHeight()),image,
                net.minecraft.client.resources.metadata.animation.AnimationMetadataSection.EMPTY);
    }
}

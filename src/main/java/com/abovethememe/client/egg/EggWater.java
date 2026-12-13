package com.abovethememe.client.egg;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

final class EggWater {
    static void draw(Minecraft mc, VertexConsumer out, PoseStack p, BlockState state, int light) {
        boolean lava = state.getFluidState().is(FluidTags.LAVA);
        var atlas = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        var sprite = atlas.apply(ResourceLocation.fromNamespaceAndPath("minecraft",lava ? "block/lava_still" : "block/water_still"));
        float y = state.getFluidState().getOwnHeight();
        for (int i = 0; i < 4; i++) {
            float x = i > 1 ? 1 : 0, z = i == 1 || i == 2 ? 1 : 0;
            out.vertex(p.last().pose(),x,y,z).color(lava ? 255 : 56, lava ? 255 : 132, 255, 255)
                    .uv(x == 0 ? sprite.getU0() : sprite.getU1(), z == 0 ? sprite.getV0() : sprite.getV1())
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(p.last().normal(),0,1,0).endVertex();
        }
    }
}

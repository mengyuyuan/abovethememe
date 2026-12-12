package com.abovethememe.client.slice;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.client.shader.ShaderCompatBridge;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Vector3f;

final class ReactionSurface {
    private ReactionSurface() {}

    static boolean frozen(ISeveredCapability cap, int form) {
        return cap.getLiquidSolidifyTicks() > 0 && (form == LivingLiquefactionHandler.LIQUID_WATER
                || form == LivingLiquefactionHandler.LIQUID_MODDED);
    }

    static MultiBufferSource stained(MultiBufferSource original, int rgb) {
        return type -> ShaderCompatBridge.isEntityVertexFormat(type.format())
                ? new Stain(original.getBuffer(type), rgb) : original.getBuffer(type);
    }

    /** Tint only the model's vertex colours. Pose, skin, alpha, lighting and texture UVs stay intact. */
    private record Stain(VertexConsumer out, int rgb) implements VertexConsumer {
        private int ink(int value, int shift) {
            return value * (68 + 187 * ((rgb >> shift) & 255) / 255) / 255;
        }
        public VertexConsumer color(int r, int g, int b, int alpha) {
            out.color(ink(r, 16), ink(g, 8), ink(b, 0), alpha);
            return this;
        }
        public VertexConsumer vertex(double x, double y, double z) { out.vertex(x, y, z); return this; }
        public VertexConsumer uv(float u, float v) { out.uv(u, v); return this; }
        public VertexConsumer overlayCoords(int u, int v) { out.overlayCoords(u, v); return this; }
        public VertexConsumer uv2(int u, int v) { out.uv2(u, v); return this; }
        public VertexConsumer normal(float x, float y, float z) { out.normal(x, y, z); return this; }
        public void endVertex() { out.endVertex(); }
        public void defaultColor(int r, int g, int b, int a) { out.defaultColor(ink(r, 16), ink(g, 8), ink(b, 0), a); }
        public void unsetDefaultColor() { out.unsetDefaultColor(); }
    }

    // A bevelled, translucent ice cube with a dark foot, pale rim and moving glint on the facets.
    static void crystal(LivingEntity subject, ISeveredCapability cap, PoseStack pose, MultiBufferSource source,
                        float partialTick, int light) {
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.fromNamespaceAndPath("forge", "white"));
        float u = (sprite.getU0() + sprite.getU1()) / 2, v = (sprite.getV0() + sprite.getV1()) / 2;
        var buffer = source.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        int color = cap.getPigment() < 0 ? 0x5198D6 : cap.getPigment();
        float time = (subject.tickCount + partialTick) * .08f;
        float r = .45f, a = .37f;
        float[] x = {r, a, -a, -r, -r, -a, a, r};
        float[] z = {a, r, r, a, -a, -r, -r, -a};
        var p = pose.last();
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) & 7;
            var n = new Vector3f(z[j] - z[i], 0, x[i] - x[j]).normalize();
            float glint = (float) Math.pow(Math.max(0, Math.cos(time - i * .78)), 10);
            float frost = (i % 2 == 0 ? .53f : .13f) + glint * .28f;
            for (int band = 0; band < 3; band++) {
                for (int k = 0; k < 4; k++) {
                    int side = k < 2 ? i : j;
                    int ring = band + (k == 1 || k == 2 ? 1 : 0);
                    float width = ring == 0 || ring == 3 ? .86f : 1;
                    float h = switch (ring) { case 0 -> .01f; case 1 -> .09f; case 2 -> .81f; default -> .9f; };
                    float mix = Math.min(1, frost + h * .25f + (band == 1 ? 0 : .18f));
                    int alpha = band == 1 ? (int)(106 + 54 * frost) : 198;
                    buffer.vertex(p.pose(), x[side] * width, h, z[side] * width)
                            .color(tint(color, 16, mix), tint(color, 8, mix), tint(color, 0, mix), alpha)
                            .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                            .normal(p.normal(), n.x, band - 1, n.z).endVertex();
                }
            }
            for (int face = -1; face <= 1; face += 2) {
                float mix = face > 0 ? .76f : .14f;
                for (int k = 0; k < 4; k++) {
                    int side = (k == 0) == (face > 0) ? j : i;
                    float radius = k < 2 ? .86f : 0;
                    buffer.vertex(p.pose(), x[side] * radius, face > 0 ? .9f : .01f, z[side] * radius)
                            .color(tint(color, 16, mix), tint(color, 8, mix), tint(color, 0, mix), 175)
                            .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                            .normal(p.normal(), 0, face, 0).endVertex();
                }
            }
        }
    }

    private static int tint(int color, int shift, float amount) {
        int channel = (color >> shift) & 255;
        return channel + Math.round((255 - channel) * amount);
    }
}

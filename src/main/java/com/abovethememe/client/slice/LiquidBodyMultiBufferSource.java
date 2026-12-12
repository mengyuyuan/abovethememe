package com.abovethememe.client.slice;

import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;

import javax.annotation.Nullable;

/**
 * Replaces an entity's opaque quad geometry with animated, translucent, rippling
 * fluid-atlas surfaces so liquefied mobs visibly melt into living liquid.
 */
public class LiquidBodyMultiBufferSource implements MultiBufferSource {

    private final MultiBufferSource delegate;
    private final int liquidForm;
    private final float animTime;
    private final int entityId;
    private final float alphaScale;
    private final TextureAtlasSprite sprite;
    @Nullable private final FluidAppearance fluid;

    public LiquidBodyMultiBufferSource(MultiBufferSource delegate, int liquidForm, float animTime, int entityId) {
        this(delegate, liquidForm, animTime, entityId, 1.0f);
    }

    public LiquidBodyMultiBufferSource(MultiBufferSource delegate, int liquidForm, float animTime, int entityId, float alphaScale) {
        this(delegate, liquidForm, animTime, entityId, alphaScale, null);
    }

    LiquidBodyMultiBufferSource(MultiBufferSource delegate, int liquidForm, float animTime, int entityId,
                                float alphaScale, @Nullable FluidAppearance fluid) {
        this.delegate = delegate;
        this.liquidForm = liquidForm;
        this.animTime = animTime;
        this.entityId = entityId;
        this.alphaScale = Mth.clamp(alphaScale, 0.0f, 1.0f);
        if (liquidForm == LivingLiquefactionHandler.LIQUID_MODDED && fluid == null) {
            var level = Minecraft.getInstance().level;
            var entity = level == null ? null : level.getEntity(entityId);
            fluid = FluidAppearance.resolve(entity instanceof LivingEntity living ? living : null, liquidForm);
        }
        this.fluid = fluid;
        if (fluid != null) {
            this.sprite = fluid.flow();
            return;
        }
        String spritePath = switch (liquidForm) {
            case LivingLiquefactionHandler.LIQUID_LAVA -> "block/lava_flow";
            case LivingLiquefactionHandler.LIQUID_FIRE -> "block/fire_0";
            default -> "block/water_flow";
        };
        TextureAtlasSprite resolved = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.tryBuild("minecraft", spritePath));
        if (resolved == null) {
            resolved = Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ResourceLocation.tryBuild("minecraft",
                            liquidForm == LivingLiquefactionHandler.LIQUID_LAVA ? "block/lava_still" : "block/water_still"));
        }
        this.sprite = resolved;
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        if (renderType.mode() != VertexFormat.Mode.QUADS
                || !com.abovethememe.client.shader.ShaderCompatBridge.isEntityVertexFormat(renderType.format())
                || sprite == null) {
            return sprite != null ? NO_OP_CONSUMER : delegate.getBuffer(renderType);
        }
        VertexConsumer inner = delegate.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        return new LiquidVertexConsumer(inner);
    }

    private static final VertexConsumer NO_OP_CONSUMER = new VertexConsumer() {
        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    };

    private final class LiquidVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final float[] px = new float[4];
        private final float[] py = new float[4];
        private final float[] pz = new float[4];
        private final float[] pnx = new float[4];
        private final float[] pny = new float[4];
        private final float[] pnz = new float[4];
        private final int[] pLight = new int[4];
        private int count = 0;

        private float vx, vy, vz, vnx, vny = 1.0f, vnz, vu, vv;
        private int vlight = LightTexture.FULL_BRIGHT;

        LiquidVertexConsumer(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.vx = (float) x;
            this.vy = (float) y;
            this.vz = (float) z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.vu = u;
            this.vv = v;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            this.vlight = (u & 0xFFFF) | ((v & 0xFFFF) << 16);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            this.vnx = x;
            this.vny = y;
            this.vnz = z;
            return this;
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                           float texU, float texV, int overlayUV, int lightmapUV, float normalX, float normalY, float normalZ) {
            this.vx = x;
            this.vy = y;
            this.vz = z;
            this.vu = texU;
            this.vv = texV;
            this.vlight = lightmapUV;
            this.vnx = normalX;
            this.vny = normalY;
            this.vnz = normalZ;
            endVertex();
        }

        @Override
        public void endVertex() {
            if (fluid != null) {
                emitFluidVertex(fluid);
                return;
            }
            int idx = count++;
            px[idx] = vx;
            py[idx] = vy;
            pz[idx] = vz;
            pnx[idx] = vnx;
            pny[idx] = vny;
            pnz[idx] = vnz;
            pLight[idx] = vlight;

            if (count == 4) {
                count = 0;
                emitLiquidQuad();
            }
        }

        private void emitFluidVertex(FluidAppearance material) {
            // Retain the mesh's own UV proportions as it melts. Mapping an entire flow
            // sprite to each face separately makes sleeves and small details repeat.
            float time = animTime * material.mobility();
            float phase = (entityId & 31) * 0.45f;
            float ripple = Mth.sin(time * 0.24f + vx * 4.5f + vz * 3.5f + phase);
            float swell = Mth.cos(time * 0.18f + vy * 5.0f - vz * 4.0f + phase);
            float u = 0.10f + 0.80f * Mth.clamp(vu, 0, 1) + 0.032f * ripple;
            float v = 0.15f + 0.70f * Mth.clamp(vv, 0, 1) + 0.08f * Mth.sin(time * 0.08f) + 0.02f * swell;
            delegate.vertex(vx + swell * 0.01f, vy + ripple * 0.018f, vz + ripple * 0.01f)
                    .color(material.red(), material.green(), material.blue(), Math.round(material.alpha() * alphaScale))
                    .uv(Mth.lerp(u, sprite.getU0(), sprite.getU1()), Mth.lerp(v, sprite.getV0(), sprite.getV1()))
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(material.light(vlight))
                    .normal(vnx, vny, vnz).endVertex();
        }

        private void emitLiquidQuad() {
            if (alphaScale <= 0.01f) {
                return;
            }
            float u0 = sprite.getU0();
            float u1 = sprite.getU1();
            float v0 = sprite.getV0();
            float v1 = sprite.getV1();
            // Sub-sample inside the sprite so animated flowing frames glide cleanly without atlas bleeding
            float uSpan = u1 - u0;
            float vSpan = v1 - v0;
            float phase = (animTime * (liquidForm == LivingLiquefactionHandler.LIQUID_LAVA ? 0.015f : 0.045f)) % 1.0f;
            float vSubShift = 0.25f * (0.5f + 0.5f * Mth.sin(phase * Mth.TWO_PI));
            float su0 = u0 + uSpan * 0.06f;
            float su1 = u0 + uSpan * 0.94f;
            float sv0 = v0 + vSpan * (0.04f + vSubShift);
            float sv1 = v0 + vSpan * (0.70f + vSubShift);

            int r, g, b, a;
            boolean fullBright;
            if (liquidForm == LivingLiquefactionHandler.LIQUID_LAVA) {
                r = 255; g = 225; b = 150; a = 242;
                fullBright = true;
            } else if (liquidForm == LivingLiquefactionHandler.LIQUID_FIRE) {
                r = 255; g = 200; b = 100; a = 228;
                fullBright = true;
            } else {
                r = 52; g = 165; b = 255; a = 185;
                fullBright = false;
            }
            a = Math.max(4, Math.round(a * alphaScale));

            float speed = liquidForm == LivingLiquefactionHandler.LIQUID_LAVA ? 0.16f : 0.34f;
            float amp = liquidForm == LivingLiquefactionHandler.LIQUID_LAVA ? 0.018f : 0.026f;
            float idSeed = (entityId & 31) * 0.45f;

            for (int i = 0; i < 4; i++) {
                float x = px[i];
                float y = py[i];
                float z = pz[i];
                float wave1 = Mth.sin(animTime * speed + x * 4.5f + z * 3.5f + idSeed);
                float wave2 = Mth.cos(animTime * (speed * 0.8f) + y * 5.0f - z * 4.0f + idSeed);
                float rx = x + wave2 * (amp * 0.55f);
                float ry = y + wave1 * amp;
                float rz = z + wave1 * (amp * 0.55f);

                float u = (i == 0 || i == 1) ? su0 : su1;
                float v = (i == 0 || i == 3) ? sv0 : sv1;
                int l = fullBright ? LightTexture.FULL_BRIGHT : pLight[i];

                delegate.vertex(rx, ry, rz)
                        .color(r, g, b, a)
                        .uv(u, v)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(l & 0xFFFF, (l >> 16) & 0xFFFF)
                        .normal(pnx[i], pny[i], pnz[i])
                        .endVertex();
            }
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            // Do not forward defaultColor onto shared BufferBuilder because emitLiquidQuad emits explicit vertex colors
        }

        @Override
        public void unsetDefaultColor() {
        }
    }
}

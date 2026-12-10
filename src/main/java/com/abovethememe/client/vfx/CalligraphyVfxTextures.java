package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Procedural high-resolution bilinear-filtered VFX texture generator for Author's Brush spells.
 * Synthesizes feathered eclipse voids, volumetric fBM smoke/dust clouds, lensing halos,
 * and sumi-e dry-brush calligraphy strokes.
 */
public final class CalligraphyVfxTextures {

    public static final ResourceLocation MUSCLE_TISSUE_RL =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "vfx/muscle_tissue");
    public static final ResourceLocation BONE_TISSUE_RL =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "vfx/bone_tissue");
    public static final ResourceLocation CHARCOAL_EMBER_RL =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "vfx/charcoal_ember");
    public static final ResourceLocation LIFE_VEIN_RL =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "vfx/life_vein");

    private static boolean initialized = false;

    private static DynamicTexture voidCoreTex;
    private static DynamicTexture lensingHaloTex;
    private static DynamicTexture smokeCloudTex;
    private static DynamicTexture inkStrokeTex;
    private static DynamicTexture waterCausticTex;
    private static DynamicTexture windRibbonTex;
    private static DynamicTexture voidHexTex;
    private static DynamicTexture lightningArcTex;
    private static DynamicTexture botanicalLeafTex;
    private static DynamicTexture flameTongueTex;
    private static DynamicTexture ashFlakeTex;
    private static DynamicTexture bubbleGlossTex;
    private static DynamicTexture botanicalBloomTex;
    private static DynamicTexture fleshShredTex;
    private static DynamicTexture muscleTissueTex;
    private static DynamicTexture boneTissueTex;
    private static DynamicTexture charcoalEmberTex;
    private static DynamicTexture lifeVeinTex;

    private CalligraphyVfxTextures() {
    }

    /**
     * Must be called on the client render thread.
     */
    public static void ensureInitialized() {
        if (initialized) {
            return;
        }
        RenderSystem.assertOnRenderThread();
        voidCoreTex = register("void_core", buildVoidCore(256), false);
        lensingHaloTex = register("lensing_halo", buildLensingHalo(256), false);
        smokeCloudTex = register("smoke_cloud", buildSmokeCloud(256), false);
        inkStrokeTex = register("ink_stroke", buildInkStroke(256, 64), false);
        waterCausticTex = register("water_caustic", buildWaterCaustic(256), true);
        windRibbonTex = register("wind_ribbon", buildWindRibbon(256, 64), true);
        voidHexTex = register("void_hex", buildVoidHex(256), true);
        lightningArcTex = register("lightning_arc", buildLightningArc(256, 64), true);
        botanicalLeafTex = register("botanical_leaf", buildBotanicalLeaf(128), false);
        flameTongueTex = register("flame_tongue", buildFlameTongue(128, 256), false);
        ashFlakeTex = register("ash_flake", buildAshFlake(128), false);
        bubbleGlossTex = register("bubble_gloss", buildBubbleGloss(128), false);
        botanicalBloomTex = register("botanical_bloom", buildBotanicalBloom(128), false);
        fleshShredTex = register("flesh_shred", buildFleshShred(128, 64), false);
        muscleTissueTex = register("muscle_tissue", buildMuscleTissue(256), true);
        boneTissueTex = register("bone_tissue", buildBoneTissue(256), true);
        charcoalEmberTex = register("charcoal_ember", buildCharcoalEmber(256), true);
        lifeVeinTex = register("life_vein", buildLifeVein(256), true);
        initialized = true;
    }

    public static int getVoidCoreId() {
        ensureInitialized();
        return voidCoreTex.getId();
    }

    public static int getLensingHaloId() {
        ensureInitialized();
        return lensingHaloTex.getId();
    }

    public static int getSmokeCloudId() {
        ensureInitialized();
        return smokeCloudTex.getId();
    }

    public static int getInkStrokeId() {
        ensureInitialized();
        return inkStrokeTex.getId();
    }

    public static int getWaterCausticId() {
        ensureInitialized();
        return waterCausticTex.getId();
    }

    public static int getWindRibbonId() {
        ensureInitialized();
        return windRibbonTex.getId();
    }

    public static int getVoidHexId() {
        ensureInitialized();
        return voidHexTex.getId();
    }

    public static int getLightningArcId() {
        ensureInitialized();
        return lightningArcTex.getId();
    }

    public static int getBotanicalLeafId() {
        ensureInitialized();
        return botanicalLeafTex.getId();
    }

    public static int getFlameTongueId() {
        ensureInitialized();
        return flameTongueTex.getId();
    }

    public static int getAshFlakeId() {
        ensureInitialized();
        return ashFlakeTex.getId();
    }

    public static int getBubbleGlossId() {
        ensureInitialized();
        return bubbleGlossTex.getId();
    }

    public static int getBotanicalBloomId() {
        ensureInitialized();
        return botanicalBloomTex.getId();
    }

    public static int getFleshShredId() {
        ensureInitialized();
        return fleshShredTex.getId();
    }

    public static int getMuscleTissueId() {
        ensureInitialized();
        return muscleTissueTex.getId();
    }

    public static int getBoneTissueId() {
        ensureInitialized();
        return boneTissueTex.getId();
    }

    public static int getCharcoalEmberId() {
        ensureInitialized();
        return charcoalEmberTex.getId();
    }

    public static int getLifeVeinId() {
        ensureInitialized();
        return lifeVeinTex.getId();
    }

    private static DynamicTexture register(String name, NativeImage img, boolean repeat) {
        try {
            DynamicTexture tex = new DynamicTexture(img);
            tex.setFilter(true, false);
            tex.bind();
            int wrap = repeat ? GL11.GL_REPEAT : GL12.GL_CLAMP_TO_EDGE;
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, wrap);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, wrap);
            Minecraft.getInstance().getTextureManager().register(
                    ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "vfx/" + name), tex);
            return tex;
        } catch (Throwable t) {
            img.close();
            throw t;
        }
    }

    private static int packAbgr(int r, int g, int b, int a) {
        return (clamp8(a) << 24) | (clamp8(b) << 16) | (clamp8(g) << 8) | clamp8(r);
    }

    private static int clamp8(int v) {
        return v < 0 ? 0 : (Math.min(v, 255));
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (Math.min(v, 1.0f));
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0f - 2.0f * t);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    // ---------- Procedural Texture Generators ----------

    private static NativeImage buildVoidCore(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                if (r > 0.99f) {
                    img.setPixelRGBA(x, y, 0);
                    continue;
                }
                float wisp = (fbm(dx * 5.2f + 3.1f, dy * 5.2f - 2.7f, 4) - 0.5f) * 0.16f;
                float alpha = 1.0f - smoothstep(0.54f, 0.97f, r + wisp);
                img.setPixelRGBA(x, y, packAbgr(2, 2, 4, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildLensingHalo(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                if (r > 0.99f) {
                    img.setPixelRGBA(x, y, 0);
                    continue;
                }
                float tightCore = (float) Math.exp(-r * r * 26.0);
                float softBloom = (float) Math.exp(-r * r * 4.8) * 0.62f;
                float edgeFade = 1.0f - smoothstep(0.68f, 0.98f, r);
                float a = clamp01((tightCore * 0.85f + softBloom) * edgeFade);
                int g = Math.round(lerp(240.0f, 254.0f, tightCore));
                int b = Math.round(lerp(222.0f, 250.0f, tightCore));
                img.setPixelRGBA(x, y, packAbgr(255, g, b, Math.round(a * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildSmokeCloud(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                if (r > 0.98f) {
                    img.setPixelRGBA(x, y, 0);
                    continue;
                }
                float warpX = (fbm(dx * 2.6f + 4.1f, dy * 2.6f - 1.3f, 3) - 0.5f) * 0.55f;
                float warpY = (fbm(dx * 2.6f - 2.9f, dy * 2.6f + 6.8f, 3) - 0.5f) * 0.55f;
                float n1 = fbm((dx + warpX) * 3.4f + 11.3f, (dy + warpY) * 3.4f + 5.7f, 5);
                float n2 = fbm(dx * 7.6f - 4.1f, dy * 7.6f + 9.2f, 4);
                float warpedDist = r + (n1 - 0.5f) * 0.64f + (n2 - 0.5f) * 0.20f;
                float alpha = (1.0f - smoothstep(0.18f, 0.90f, warpedDist)) * (1.0f - smoothstep(0.76f, 0.97f, r));
                alpha *= 0.72f + 0.36f * n2;

                // Directional top-lit volumetric self-shadowing across warped cloud lobes
                float nShadow = fbm((dx + warpX + 0.045f) * 3.4f + 11.3f, (dy + warpY + 0.070f) * 3.4f + 5.7f, 4);
                float rim = clamp01(0.60f + 0.52f * (n1 - nShadow) - dy * 0.22f + (n2 - 0.5f) * 0.16f);
                int lum = Math.round(lerp(116.0f, 255.0f, rim));
                img.setPixelRGBA(x, y, packAbgr(lum, lum, lum, Math.round(clamp01(alpha) * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildInkStroke(int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / (float) h * 2.0f - 1.0f; // [-1, 1]
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / (float) w; // [0, 1]
                float edgeNoise = (fbm(u * 14.0f + 2.1f, v * 4.5f, 3) - 0.5f) * 0.24f;
                float vMask = 1.0f - smoothstep(0.45f, 0.96f, Math.abs(v) + edgeNoise);
                float uStart = smoothstep(0.0f, 0.06f, u);
                float uEnd = 1.0f - smoothstep(0.86f, 1.0f, u);

                // Dry-brush bristle streaks (飞白) becoming prominent toward stroke tail
                float bristles = fbm(u * 9.0f, v * 28.0f + 6.4f, 3);
                float dryFactor = smoothstep(0.55f, 0.96f, u);
                float bristleMask = lerp(1.0f, smoothstep(0.28f, 0.72f, bristles), dryFactor * 0.78f);

                float alpha = clamp01(vMask * uStart * uEnd * bristleMask);
                img.setPixelRGBA(x, y, packAbgr(255, 255, 255, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildWaterCaustic(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float v = y / (float) size;
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                // Tileable Voronoi-like cellular ridge caustic network
                float min1 = 9.0f;
                float min2 = 9.0f;
                int cells = 5;
                float gx = u * cells;
                float gy = v * cells;
                int cx0 = (int) Math.floor(gx);
                int cy0 = (int) Math.floor(gy);
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oy = -1; oy <= 1; oy++) {
                        int kx = Math.floorMod(cx0 + ox, cells);
                        int ky = Math.floorMod(cy0 + oy, cells);
                        float jx = hash2(kx * 13 + 7, ky * 29 + 3);
                        float jy = hash2(kx * 31 + 11, ky * 17 + 5);
                        float px = (cx0 + ox) + 0.15f + 0.70f * jx;
                        float py = (cy0 + oy) + 0.15f + 0.70f * jy;
                        float dx = gx - px;
                        float dy = gy - py;
                        float d = (float) Math.sqrt(dx * dx + dy * dy);
                        if (d < min1) {
                            min2 = min1;
                            min1 = d;
                        } else if (d < min2) {
                            min2 = d;
                        }
                    }
                }
                float ridgeDist = min2 - min1;
                float web = 1.0f - smoothstep(0.01f, 0.24f, ridgeDist);
                float sharp = 1.0f - smoothstep(0.0f, 0.08f, ridgeDist);
                float caustic = clamp01(web * 0.72f + sharp * 0.60f);
                float alpha = clamp01(caustic * 0.68f);
                int r = Math.round(lerp(95.0f, 205.0f, clamp01(sharp * 1.1f)));
                int g = Math.round(lerp(155.0f, 230.0f, caustic));
                int b = Math.round(lerp(185.0f, 245.0f, caustic));
                img.setPixelRGBA(x, y, packAbgr(r, g, b, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildWindRibbon(int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / (float) h * 2.0f - 1.0f;
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / (float) w;
                float core = (float) Math.exp(-v * v * 12.0f);
                float filament1 = (float) Math.exp(-Math.pow((v - 0.36f * (float) Math.sin(u * 9.0f)) * 5.2f, 2.0));
                float filament2 = (float) Math.exp(-Math.pow((v + 0.32f * (float) Math.cos(u * 7.5f)) * 5.8f, 2.0));
                float taper = smoothstep(0.0f, 0.12f, u) * (1.0f - smoothstep(0.58f, 1.0f, u));
                float a = clamp01(taper * (core * 0.65f + (filament1 + filament2) * 0.42f));
                img.setPixelRGBA(x, y, packAbgr(230, 255, 248, Math.round(a * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildVoidHex(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float py = (y + 0.5f) / (float) size * 6.0f;
            for (int x = 0; x < size; x++) {
                float px = (x + 0.5f) / (float) size * 6.0f;
                float s = (float) Math.sqrt(3.0);
                float gx = px * 1.1547f;
                float gy = py;
                float fx = gx - (float) Math.floor(gx + 0.5f);
                float fy = gy / s - (float) Math.floor(gy / s + 0.5f);
                float d1 = Math.max(Math.abs(fx), Math.abs(fx) * 0.5f + Math.abs(fy) * 0.866025f);
                float edge = smoothstep(0.435f, 0.492f, d1);
                float glow = smoothstep(0.36f, 0.492f, d1) * 0.38f;
                float interior = 0.025f * (0.7f + 0.3f * fbm(px * 2.5f, py * 2.5f, 3));
                float a = clamp01(Math.max(interior, Math.max(glow, edge * 0.96f)));
                int r = Math.round(lerp(95.0f, 185.0f, edge));
                int g = Math.round(lerp(210.0f, 252.0f, edge));
                img.setPixelRGBA(x, y, packAbgr(r, g, 255, Math.round(a * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildLightningArc(int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / (float) h * 2.0f - 1.0f;
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / (float) w;
                float dist = Math.abs(v);
                float core = (float) Math.exp(-dist * dist * 34.0f);
                float halo = (float) Math.exp(-dist * dist * 5.2f);
                float flicker = 0.85f + 0.15f * fbm(u * 18.0f, v * 8.0f, 2);
                float endTaper = smoothstep(0.0f, 0.05f, u) * (1.0f - smoothstep(0.93f, 1.0f, u));
                float a = clamp01((core * 0.98f + halo * 0.55f) * flicker * endTaper);
                int r = Math.round(lerp(90.0f, 255.0f, clamp01(core * 1.15f)));
                int g = Math.round(lerp(175.0f, 255.0f, clamp01(core * 1.1f)));
                img.setPixelRGBA(x, y, packAbgr(r, g, 255, Math.round(a * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildBotanicalLeaf(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float v = (y + 0.5f) / (float) size;
            float ny = 1.0f - v;
            float serration = 1.0f + 0.08f * (float) Math.sin(ny * 26.0f);
            float maxHalfW = 0.42f * serration * (float) Math.sin(Math.pow(ny, 0.72f) * Math.PI);
            for (int x = 0; x < size; x++) {
                float u = ((x + 0.5f) / (float) size) - 0.5f;
                float absU = Math.abs(u);
                if (maxHalfW <= 0.01f || absU > maxHalfW) {
                    img.setPixelRGBA(x, y, 0);
                    continue;
                }
                float edgeMask = 1.0f - smoothstep(maxHalfW * 0.78f, maxHalfW, absU);
                float vein = (float) Math.exp(-absU * absU * 480.0f);
                float subVein = (float) Math.pow(0.5f + 0.5f * (float) Math.sin((ny * 16.0f - absU * 24.0f) * Math.PI), 5.0f) * 0.42f;
                float lum = clamp01(0.45f + vein * 0.55f + subVein);
                int r = Math.round(lerp(36.0f, 118.0f, lum));
                int g = Math.round(lerp(84.0f, 168.0f, lum));
                int b = Math.round(lerp(48.0f, 96.0f, vein));
                img.setPixelRGBA(x, y, packAbgr(r, g, b, Math.round(edgeMask * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildFlameTongue(int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            float v = 1.0f - ((y + 0.5f) / (float) h); // 0 = base, 1 = tip
            for (int x = 0; x < w; x++) {
                float u = ((x + 0.5f) / (float) w) * 2.0f - 1.0f;
                float sway = (fbm(v * 4.5f + 1.2f, u * 2.4f, 3) - 0.5f) * 0.62f * v;
                float wispNoise = fbm(v * 8.5f + 3.1f, u * 4.2f, 3);
                float halfW = lerp(0.58f, 0.05f, (float) Math.pow(v, 0.82)) + (wispNoise - 0.5f) * 0.24f;
                float d = Math.abs(u - sway) / Math.max(0.05f, halfW);
                float body = (1.0f - smoothstep(0.28f, 0.96f, d)) * smoothstep(0.0f, 0.14f, v)
                        * (1.0f - smoothstep(0.62f, 1.0f, v)) * smoothstep(0.28f, 0.70f, wispNoise);
                float core = (1.0f - smoothstep(0.0f, 0.44f, d)) * (1.0f - smoothstep(0.28f, 0.72f, v));
                float alpha = clamp01(body * 0.85f + core * 0.42f);
                int r = 245;
                int g = Math.round(lerp(95.0f, 210.0f, clamp01(core * 1.15f + body * 0.20f)));
                int b = Math.round(lerp(22.0f, 115.0f, clamp01(core * 1.1f)));
                img.setPixelRGBA(x, y, packAbgr(r, g, b, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildAshFlake(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                // Elongated asymmetric charred paper-ash sliver
                float rx = dx * 0.72f + dy * 0.24f;
                float ry = dy * 1.48f - dx * 0.18f;
                float r = (float) Math.sqrt(rx * rx + ry * ry);
                float n = fbm(dx * 5.2f + 8.3f, dy * 5.2f + 2.7f, 4);
                float hole = fbm(dx * 12.5f + 3.1f, dy * 12.5f + 9.4f, 3);
                float shape = 1.0f - smoothstep(0.30f, 0.80f, r + (n - 0.5f) * 0.56f);
                float poreMask = smoothstep(0.28f, 0.48f, hole);
                float rimEmber = smoothstep(0.42f, 0.78f, r + (n - 0.5f) * 0.34f) * shape;
                float alpha = clamp01(shape * poreMask * (1.0f - smoothstep(0.84f, 0.98f, (float) Math.sqrt(dx * dx + dy * dy))));
                int rCol = Math.round(lerp(178.0f, 255.0f, rimEmber));
                int gCol = Math.round(lerp(168.0f, 224.0f, rimEmber));
                int bCol = Math.round(lerp(162.0f, 188.0f, rimEmber));
                img.setPixelRGBA(x, y, packAbgr(rCol, gCol, bCol, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildBubbleGloss(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                if (r > 0.98f) {
                    img.setPixelRGBA(x, y, 0);
                    continue;
                }
                float rim = smoothstep(0.60f, 0.90f, r) * (1.0f - smoothstep(0.90f, 0.98f, r));
                float specDist = (float) Math.sqrt((dx + 0.36f) * (dx + 0.36f) + (dy + 0.36f) * (dy + 0.36f));
                float spec = 1.0f - smoothstep(0.06f, 0.34f, specDist);
                float tint = 0.02f * (1.0f - r);
                float alpha = clamp01(tint + rim * 0.62f + spec * 0.78f);
                int rCol = Math.round(lerp(180.0f, 235.0f, clamp01(spec + rim * 0.4f)));
                int gCol = Math.round(lerp(205.0f, 245.0f, clamp01(spec + rim * 0.4f)));
                img.setPixelRGBA(x, y, packAbgr(rCol, gCol, 248, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildBotanicalBloom(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                if (r > 0.98f) {
                    img.setPixelRGBA(x, y, 0);
                    continue;
                }
                double ang = Math.atan2(dy, dx);
                float organic = (fbm(dx * 5.2f + 3.1f, dy * 5.2f + 1.9f, 3) - 0.5f) * 0.35f;
                float petalWave = 0.52f + 0.32f * (float) Math.cos(ang * 4.0 + organic * 3.0f);
                float wisp = (1.0f - smoothstep(0.18f * petalWave, 0.88f * petalWave, r + organic * 0.35f)) * 0.62f;
                float core = (float) Math.exp(-r * r * 18.0);
                float alpha = clamp01(Math.max(wisp, core * 0.92f));
                int rCol = Math.round(lerp(205.0f, 248.0f, core));
                int gCol = Math.round(lerp(225.0f, 245.0f, core));
                int bCol = Math.round(lerp(165.0f, 205.0f, core));
                img.setPixelRGBA(x, y, packAbgr(rCol, gCol, bCol, Math.round(alpha * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildFleshShred(int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / (float) h * 2.0f - 1.0f;
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / (float) w;
                float edgeJagged = (fbm(u * 10.0f + 4.1f, v * 4.5f, 3) - 0.5f) * 0.46f;
                float taper = 0.35f + 0.65f * (float) Math.sin(u * Math.PI);
                float vMask = 1.0f - smoothstep(0.45f * taper, 0.92f * taper, Math.abs(v) + edgeJagged);
                float fiber = 0.72f + 0.28f * fbm(u * 16.0f, v * 12.0f, 2);
                float a = clamp01(vMask * smoothstep(0.0f, 0.08f, u) * (1.0f - smoothstep(0.88f, 1.0f, u)));
                int lum = Math.round(255.0f * fiber);
                img.setPixelRGBA(x, y, packAbgr(lum, lum, lum, Math.round(a * 255.0f)));
            }
        }
        return img;
    }

    private static NativeImage buildMuscleTissue(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float v = y / (float) size;
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                // Tileable sinusoidal domain-warped striated crimson muscle fibers + wet arterial highlights & fascia
                float tx = u * 6.0f + (float) Math.sin(v * Math.PI * 4.0f) * 0.45f;
                float ty = v * 6.0f + (float) Math.cos(u * Math.PI * 2.0f) * 0.25f;
                float fiber = 0.5f + 0.5f * (float) Math.sin(tx * 4.2f + fbm(tx * 1.4f, ty * 1.4f, 3) * 3.4f);
                float wet = (float) Math.pow(clamp01(fbm(u * 8.0f + 5.1f, v * 8.0f + 2.3f, 3)), 2.2);
                float fascia = smoothstep(0.76f, 0.90f, fbm(u * 10.0f + 1.7f, v * 10.0f + 9.2f, 3));
                int r = Math.round(lerp(132.0f, 224.0f, fiber * 0.72f + wet * 0.28f));
                int g = Math.round(lerp(12.0f, 36.0f, wet) + fascia * 86.0f);
                int b = Math.round(lerp(16.0f, 42.0f, wet) + fascia * 78.0f);
                img.setPixelRGBA(x, y, packAbgr(Math.min(255, r + Math.round(fascia * 28.0f)),
                        Math.min(255, g), Math.min(255, b), 255));
            }
        }
        return img;
    }

    private static NativeImage buildBoneTissue(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float v = y / (float) size;
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                // Tileable bleached ivory bone with longitudinal rib ridges, osteon pores & hairline cracks
                float ridge = 0.5f + 0.5f * (float) Math.sin(v * Math.PI * 10.0f + Math.sin(u * Math.PI * 4.0f) * 0.65f);
                float n = fbm(u * 9.0f + 3.7f, v * 9.0f + 6.1f, 3);
                float crack = smoothstep(0.47f, 0.50f, Math.abs(fbm(u * 12.0f + 8.1f, v * 12.0f + 1.4f, 3) - 0.5f) * 2.0f);
                float lum = clamp01(0.78f + ridge * 0.16f + (n - 0.5f) * 0.14f - crack * 0.24f);
                int r = Math.round(244.0f * lum);
                int g = Math.round(234.0f * lum);
                int b = Math.round(208.0f * lum);
                img.setPixelRGBA(x, y, packAbgr(r, g, b, 255));
            }
        }
        return img;
    }

    private static NativeImage buildCharcoalEmber(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float v = y / (float) size;
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                float n1 = fbm(u * 8.0f + 4.2f, v * 8.0f + 7.9f, 4);
                float n2 = fbm(u * 16.0f + 1.1f, v * 16.0f + 3.3f, 3);
                float crackBand = 1.0f - smoothstep(0.015f, 0.13f, Math.abs(n1 - 0.5f));
                float hole = smoothstep(0.24f, 0.36f, n2);
                int r = Math.round(lerp(24.0f + n2 * 18.0f, 255.0f, crackBand));
                int g = Math.round(lerp(18.0f + n2 * 14.0f, 178.0f, (float) Math.pow(crackBand, 1.3)));
                int b = Math.round(lerp(16.0f + n2 * 12.0f, 72.0f, (float) Math.pow(crackBand, 2.0)));
                int a = Math.round(clamp01(Math.max(hole, crackBand)) * 255.0f);
                img.setPixelRGBA(x, y, packAbgr(r, g, b, a));
            }
        }
        return img;
    }

    private static NativeImage buildLifeVein(int size) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            float v = y / (float) size;
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                // Tileable Voronoi cellular chlorophyll vein network
                float min1 = 9.0f;
                float min2 = 9.0f;
                int cells = 6;
                float gx = u * cells;
                float gy = v * cells;
                int cx0 = (int) Math.floor(gx);
                int cy0 = (int) Math.floor(gy);
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oy = -1; oy <= 1; oy++) {
                        int kx = Math.floorMod(cx0 + ox, cells);
                        int ky = Math.floorMod(cy0 + oy, cells);
                        float jx = hash2(kx * 19 + 5, ky * 37 + 11);
                        float jy = hash2(kx * 23 + 13, ky * 13 + 7);
                        float px = (cx0 + ox) + 0.18f + 0.64f * jx;
                        float py = (cy0 + oy) + 0.18f + 0.64f * jy;
                        float dx = gx - px;
                        float dy = gy - py;
                        float d = (float) Math.sqrt(dx * dx + dy * dy);
                        if (d < min1) {
                            min2 = min1;
                            min1 = d;
                        } else if (d < min2) {
                            min2 = d;
                        }
                    }
                }
                float veinDist = min2 - min1;
                float vein = 1.0f - smoothstep(0.01f, 0.19f, veinDist);
                float node = 1.0f - smoothstep(0.05f, 0.28f, min1);
                float web = clamp01(vein * 0.85f + node * 0.52f + 0.08f);
                int r = Math.round(lerp(54.0f, 148.0f, clamp01(vein + node * 0.4f)));
                int g = Math.round(lerp(122.0f, 202.0f, web));
                int b = Math.round(lerp(78.0f, 134.0f, node));
                img.setPixelRGBA(x, y, packAbgr(r, g, b, Math.round(web * 185.0f)));
            }
        }
        return img;
    }

    // ---------- Deterministic 2D Value Noise & fBM ----------

    private static float fbm(float x, float y, int octaves) {
        float sum = 0.0f;
        float amp = 0.5f;
        float freq = 1.0f;
        float norm = 0.0f;
        for (int i = 0; i < octaves; i++) {
            sum += amp * valueNoise(x * freq, y * freq);
            norm += amp;
            amp *= 0.5f;
            freq *= 2.04f;
        }
        return norm > 0.0f ? sum / norm : 0.5f;
    }

    private static float valueNoise(float x, float y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float xf = x - xi;
        float yf = y - yi;
        float u = xf * xf * (3.0f - 2.0f * xf);
        float v = yf * yf * (3.0f - 2.0f * yf);

        float a = hash2(xi, yi);
        float b = hash2(xi + 1, yi);
        float c = hash2(xi, yi + 1);
        float d = hash2(xi + 1, yi + 1);
        return lerp(lerp(a, b, u), lerp(c, d, u), v);
    }

    private static float hash2(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0xFFFF) / 65535.0f;
    }
}

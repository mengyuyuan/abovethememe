package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Procedural high-resolution bilinear-filtered VFX texture generator for Author's Brush spells.
 * Synthesizes feathered eclipse voids, volumetric fBM smoke/dust clouds, lensing halos,
 * and sumi-e dry-brush calligraphy strokes.
 */
public final class CalligraphyVfxTextures {

    private static boolean initialized = false;

    private static DynamicTexture voidCoreTex;
    private static DynamicTexture lensingHaloTex;
    private static DynamicTexture smokeCloudTex;
    private static DynamicTexture inkStrokeTex;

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
        voidCoreTex = register("void_core", buildVoidCore(256));
        lensingHaloTex = register("lensing_halo", buildLensingHalo(256));
        smokeCloudTex = register("smoke_cloud", buildSmokeCloud(256));
        inkStrokeTex = register("ink_stroke", buildInkStroke(256, 64));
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

    private static DynamicTexture register(String name, NativeImage img) {
        try {
            DynamicTexture tex = new DynamicTexture(img);
            tex.setFilter(true, false);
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
                float radial = (float) Math.exp(-r * r * 4.6) * (1.0f - smoothstep(0.75f, 0.99f, r));
                float caustic = 0.84f + 0.24f * fbm(dx * 6.0f + 7.4f, dy * 6.0f + 1.9f, 3);
                float a = clamp01(radial * caustic);
                img.setPixelRGBA(x, y, packAbgr(255, 246, 234, Math.round(a * 255.0f)));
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
                float n1 = fbm(dx * 3.2f + 11.3f, dy * 3.2f + 5.7f, 5);
                float n2 = fbm(dx * 6.8f - 4.1f, dy * 6.8f + 9.2f, 3);
                float warpedDist = r + (n1 - 0.5f) * 0.52f + (n2 - 0.5f) * 0.16f;
                float alpha = 1.0f - smoothstep(0.24f, 0.94f, warpedDist);
                alpha *= 1.0f - smoothstep(0.84f, 0.98f, r);

                // Directional top-lit self-shadowing across cloud lobes
                float nShadow = fbm((dx + 0.04f) * 3.2f + 11.3f, (dy + 0.06f) * 3.2f + 5.7f, 4);
                float rim = clamp01(0.66f + 0.42f * (n1 - nShadow) - dy * 0.18f + (n2 - 0.5f) * 0.14f);
                int lum = Math.round(lerp(132.0f, 255.0f, rim));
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

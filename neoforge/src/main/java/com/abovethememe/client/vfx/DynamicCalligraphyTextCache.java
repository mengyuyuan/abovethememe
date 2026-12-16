package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves localized target names for dynamic mid-air calligraphy (e.g. "苦力怕 寿尽", "<PlayerID> 寿尽")
 * and synthesizes crisp sumi-e ink calligraphy DynamicTextures with bounded LRU cleanup.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class DynamicCalligraphyTextCache {

    @net.neoforged.bus.api.SubscribeEvent
    public static void onClientLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        clearAll();
    }

    private static final int MAX_CACHED_TEXTURES = 16;
    private static int serialCounter = 0;
    private static final Map<String, TextEntry> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, TextEntry> eldest) {
            if (size() > MAX_CACHED_TEXTURES) {
                eldest.getValue().close();
                return true;
            }
            return false;
        }
    };

    public static final class TextEntry {
        private final ResourceLocation textureId;
        private final DynamicTexture texture;
        private final int width;
        private final int height;

        TextEntry(ResourceLocation textureId, DynamicTexture texture, int width, int height) {
            this.textureId = textureId;
            this.texture = texture;
            this.width = width;
            this.height = height;
        }

        public int textureId() {
            return texture.getId();
        }

        public float aspectRatio() {
            return width / (float) Math.max(1, height);
        }
        public ResourceLocation location() { return textureId; }

        void close() {
            Runnable releaseTask = () -> {
                try {
                    com.abovethememe.client.shader.ShaderCompatBridge.unregisterTextureMapping(texture.getId());
                } catch (Throwable ignored) {
                }
                try {
                    Minecraft.getInstance().getTextureManager().release(textureId);
                } catch (Throwable ignored) {
                }
                try {
                    texture.close();
                } catch (Throwable ignored) {
                }
            };
            if (RenderSystem.isOnRenderThread()) {
                releaseTask.run();
            } else {
                RenderSystem.recordRenderCall(releaseTask::run);
            }
        }
    }

    private DynamicCalligraphyTextCache() {
    }

    public static String resolveDisplayText(Minecraft mc, @Nullable String wireText, int targetEntityId) {
        if (wireText == null || wireText.isBlank()) {
            return "";
        }
        if (wireText.startsWith("@raw:")) {
            return wireText.substring(5);
        }
        if (wireText.startsWith("@entity:")) {
            String fallback = wireText.substring(8);
            if (mc.level != null && targetEntityId >= 0) {
                Entity e = mc.level.getEntity(targetEntityId);
                if (e != null) {
                    return e.getDisplayName().getString() + " 寿尽";
                }
            }
            return fallback + " 寿尽";
        }
        if (wireText.startsWith("@block:")) {
            String rest = wireText.substring(7);
            int bar = rest.indexOf('|');
            String regId = bar >= 0 ? rest.substring(0, bar) : rest;
            String fallback = bar >= 0 ? rest.substring(bar + 1) : rest;
            ResourceLocation rl = ResourceLocation.tryParse(regId);
            if (rl != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(rl)) {
                Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl).orElse(null);
                if (block != null) {
                    return block.getName().getString() + " 寿尽";
                }
            }
            return fallback + " 寿尽";
        }
        return wireText;
    }

    @Nullable
    public static TextEntry getOrCreate(String displayText) {
        if (displayText == null || displayText.isBlank()) {
            return null;
        }
        RenderSystem.assertOnRenderThread();
        TextEntry existing = CACHE.get(displayText);
        if (existing != null) {
            return existing;
        }
        TextEntry built = buildCalligraphyTexture(displayText);
        if (built != null) {
            CACHE.put(displayText, built);
        }
        return built;
    }

    public static void clearAll() {
        if (CACHE.isEmpty()) {
            return;
        }
        var copy = CACHE.values().toArray(new TextEntry[0]);
        CACHE.clear();
        RenderSystem.recordRenderCall(() -> {
            for (TextEntry e : copy) {
                e.close();
            }
        });
    }

    @Nullable
    private static TextEntry buildCalligraphyTexture(String text) {
        try {
            String fontName = pickCalligraphyFontName();
            Font font = new Font(fontName, Font.BOLD, 92);

            BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            Graphics2D pg = probe.createGraphics();
            pg.setFont(font);
            FontMetrics fm = pg.getFontMetrics();
            int rawW = Math.max(120, fm.stringWidth(text));
            int ascent = fm.getAscent();
            int descent = fm.getDescent();
            pg.dispose();

            int imgW = Math.min(1024, Math.max(256, rawW + 84));
            int imgH = 160;
            BufferedImage bi = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = bi.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            if (rawW + 64 > imgW) {
                float shrink = (imgW - 48) / (float) Math.max(1, rawW);
                g.setFont(font.deriveFont(Math.max(32.0f, 92.0f * shrink)));
                fm = g.getFontMetrics();
                rawW = fm.stringWidth(text);
                ascent = fm.getAscent();
                descent = fm.getDescent();
            } else {
                g.setFont(font);
            }

            int drawX = (imgW - rawW) / 2;
            int drawY = (imgH - (ascent + descent)) / 2 + ascent;

            // Soft pale-gold sumi-e ink halo + crisp pure white mask (tinted dynamically during render)
            g.setColor(new Color(255, 255, 255, 255));
            g.drawString(text, drawX, drawY);
            g.dispose();

            // Organic sumi-e ink-edge modulation + dry-brush bristle grain & soft ink-bleed halo
            NativeImage img = new NativeImage(NativeImage.Format.RGBA, imgW, imgH, false);
            for (int y = 0; y < imgH; y++) {
                for (int x = 0; x < imgW; x++) {
                    int argb = bi.getRGB(x, y);
                    int a = (argb >>> 24) & 0xFF;
                    if (a > 0) {
                        // Modulate partial-alpha antialiasing edges with organic brush grain
                        float grain = hashNorm(x, y);
                        int modA = a < 210 ? Math.max(0, Math.min(255, Math.round(a * (0.72f + 0.55f * grain)))) : a;
                        img.setPixelRGBA(x, y, (modA << 24) | 0x00FFFFFF);
                    } else {
                        // Crisp outer luminous pale bone-gold contour halo sampled from +-3px neighbors
                        int maxNb = 0;
                        for (int oy = -3; oy <= 3; oy++) {
                            int ny = y + oy;
                            if (ny < 0 || ny >= imgH) continue;
                            for (int ox = -3; ox <= 3; ox++) {
                                if (ox * ox + oy * oy > 10) continue;
                                int nx = x + ox;
                                if (nx < 0 || nx >= imgW) continue;
                                int na = (bi.getRGB(nx, ny) >>> 24) & 0xFF;
                                if (na > maxNb) maxNb = na;
                            }
                        }
                        if (maxNb > 64) {
                            int haloA = Math.min(255, Math.round(maxNb * 0.62f * (0.72f + 0.28f * hashNorm(x + 7, y + 13))));
                            img.setPixelRGBA(x, y, (haloA << 24) | 0x00CEE8F4);
                        } else {
                            img.setPixelRGBA(x, y, 0);
                        }
                    }
                }
            }

            DynamicTexture dyn = new DynamicTexture(img);
            dyn.setFilter(true, false);
            ResourceLocation textureId = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,
                    "vfx/dyn_text_" + (serialCounter++));
            Minecraft.getInstance().getTextureManager().register(textureId, dyn);
            com.abovethememe.client.shader.ShaderCompatBridge.registerTextureMapping(dyn.getId(), textureId);
            return new TextEntry(textureId, dyn, imgW, imgH);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String pickCalligraphyFontName() {
        try {
            String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT);
            var set = new java.util.HashSet<>(Arrays.asList(available));
            for (String candidate : new String[]{"STKaiti", "KaiTi", "楷体", "FangSong", "仿宋", "SimSun", "Microsoft YaHei", "Noto Serif CJK SC", "Serif"}) {
                if (set.contains(candidate)) {
                    return candidate;
                }
            }
        } catch (Throwable ignored) {
        }
        return Font.SERIF;
    }

    private static float hashNorm(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0xFFFF) / 65535.0f;
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.port.*;

import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.abovethememe.core.conceptknife.OobFrameConcept.FrameStyle;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Custom Procedural Ornate Tooltip Frame & Animated Interior Background Renderer.
 * Renders studio-grade sculpted borders, dynamic void rifts, seraphim halos & falling petals,
 * industrial hazard stripes, CRT scanlines, crop-mark sample cards, and shattered glitch breaks.
 */
public final class OobFancyTooltipFrameRenderer {

    private static volatile boolean arcaneTooltipReflectInit = false;
    private static volatile boolean arcaneTooltipReflectReady = false;
    @Nullable private static Method avStylesForStack;
    @Nullable private static Constructor<?> avGeomCtor;
    @Nullable private static Method avDecoDraw;
    @Nullable private static Field avFieldBehind;
    @Nullable private static Field avFieldFront;
    @Nullable private static Field avFieldOverlay;
    @Nullable private static Method avDrawShadow;
    @Nullable private static Method avDrawPanel;

    private static ItemStack cachedTooltipStackRef = ItemStack.EMPTY;
    @Nullable private static Item cachedTooltipItem;
    private static int cachedTooltipTagHash = 0;
    @Nullable private static FrameStyle cachedFrameStyle;
    private static String cachedModFrameSource = "";
    private static int cachedFxFlags = 0;
    private static boolean cachedCanSeeMods = false;
    private static final Map<Item, Object> AV_STYLE_CACHE = new HashMap<>();

    private OobFancyTooltipFrameRenderer() {
    }

    public static void clearCaches() {
        cachedTooltipStackRef = ItemStack.EMPTY;
        cachedTooltipItem = null;
        cachedTooltipTagHash = 0;
        cachedFrameStyle = null;
        cachedModFrameSource = "";
        cachedFxFlags = 0;
        cachedCanSeeMods = false;
        AV_STYLE_CACHE.clear();
    }

    public static boolean tryRenderCustomFrame(
            GuiGraphics g,
            int x, int y, int width, int height, int z,
            int backgroundTop, int backgroundBottom, int borderTop, int borderBottom) {
        ItemStack stack = OobTooltipRenderer.getActiveTooltipStack();
        if (stack.isEmpty()) {
            return false;
        }
        boolean canSeeMods = OobTooltipRenderer.canClientSeeItemModifications();
        if (!OobFrameConcept.isNativeOobItem(stack) && !canSeeMods) {
            return false;
        }
        int tagHash = Objects.hashCode(StackData.getTag(stack));
        if (stack != cachedTooltipStackRef || stack.getItem() != cachedTooltipItem
                || tagHash != cachedTooltipTagHash || canSeeMods != cachedCanSeeMods) {
            cachedTooltipStackRef = stack;
            cachedTooltipItem = stack.getItem();
            cachedTooltipTagHash = tagHash;
            cachedCanSeeMods = canSeeMods;
            cachedFrameStyle = OobTooltipRenderer.frameForViewer(stack, canSeeMods);
            cachedModFrameSource = canSeeMods && cachedFrameStyle != null ? OobFrameConcept.resolveGraftedModFrameSource(stack) : "";
            cachedFxFlags = canSeeMods && cachedFrameStyle != null ? OobFrameConcept.detectTraitOverlayFlags(stack) : 0;
        }
        FrameStyle style = cachedFrameStyle;
        if (style == null) {
            return false;
        }

        int bx = x - 3;
        int by = y - 3;
        int bw = width + 6;
        int bh = height + 6;
        int x1 = bx + bw;
        int y1 = by + bh;
        if (bw < 12 || bh < 12) {
            return false;
        }

        long now = System.currentTimeMillis();
        float pulse = 0.5f + 0.5f * Mth.sin(now * 0.0028f);

        String modSrc = cachedModFrameSource;
        if (!modSrc.isEmpty()) {
            ResourceLocation rl = ResourceLocation.tryParse(modSrc);
            Item srcItem = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null) : null;
            if (srcItem != null && tryRenderArcaneVortexNativeFrame(g, srcItem, bx, by, bw, bh, z)) {
                if (cachedFxFlags != 0) {
                    g.pose().pushPose();
                    g.pose().translate(0.0F, 0.0F, (float) z);
                    try {
                        renderTraitReactiveOverlays(g, bx, by, x1, y1, bw, bh, cachedFxFlags, now, pulse);
                    } finally {
                        g.pose().popPose();
                    }
                }
                return true;
            }
        }

        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, (float) z);
        try {
            switch (style) {
                case RIFT_META -> renderRiftMeta(g, bx, by, x1, y1, bw, bh, now, pulse);
                case SERAPHIM_SACRED -> renderSeraphimSacred(g, stack, bx, by, x1, y1, bw, bh, now, pulse);
                case CONTAINMENT_SEAL -> renderContainmentSeal(g, stack, bx, by, x1, y1, bw, bh, now, pulse);
                case ARCHIVE_TERMINAL -> renderArchiveTerminal(g, bx, by, x1, y1, bw, bh, now);
                case SAMPLE_SLICE -> renderSampleSlice(g, stack, bx, by, x1, y1, bw, bh, now, pulse);
                case SHATTERED_CONCEPT -> renderShatteredConcept(g, bx, by, x1, y1, bw, bh, now);
                case MADUBIAO_SIGIL -> renderMadubiaoSigil(g, bx, by, x1, y1, bw, bh, now, pulse);
                case BITTER_ROOT -> renderBitterRoot(g, bx, by, x1, y1, bw, bh, now, pulse);
                case AUTHOR_MANUSCRIPT -> renderAuthorManuscript(g, bx, by, x1, y1, bw, bh, now, pulse);
            }

            // Trait-reactive interior & corner overlays (Fire, Hive/Spore, Active Skill, Titan/Unbreakable)
            if (cachedFxFlags != 0) {
                renderTraitReactiveOverlays(g, bx, by, x1, y1, bw, bh, cachedFxFlags, now, pulse);
            }
        } finally {
            g.pose().popPose();
        }
        return true;
    }

    private static void ensureArcaneTooltipReflection() {
        if (arcaneTooltipReflectInit) {
            return;
        }
        arcaneTooltipReflectInit = true;
        if (!ModList.get().isLoaded("arcanevortex")) {
            return;
        }
        try {
            Class<?> stylesCls = Class.forName("com.luoee.arcanevortex.Content.UI.Tooltip.TooltipStyles");
            Class<?> styleCls = Class.forName("com.luoee.arcanevortex.Content.UI.Tooltip.TooltipStyle");
            Class<?> geomCls = Class.forName("com.luoee.arcanevortex.Content.UI.Tooltip.TooltipStyle$Geom");
            Class<?> decoCls = Class.forName("com.luoee.arcanevortex.Content.UI.Tooltip.TooltipStyle$Decoration");
            Class<?> tooltipCls = Class.forName("com.luoee.arcanevortex.Content.UI.Tooltip.ArcaneTooltip");

            avStylesForStack = stylesCls.getMethod("forStack", ItemStack.class);
            avGeomCtor = geomCls.getConstructor(float.class, float.class, float.class, float.class, float.class, float.class);
            avDecoDraw = decoCls.getMethod("draw", GuiGraphics.class, geomCls, float.class);

            avFieldBehind = styleCls.getField("behind");
            avFieldFront = styleCls.getField("front");
            avFieldOverlay = styleCls.getField("overlay");

            avDrawShadow = tooltipCls.getDeclaredMethod("drawShadow", GuiGraphics.class, styleCls, float.class, float.class, float.class);
            avDrawShadow.setAccessible(true);
            avDrawPanel = tooltipCls.getDeclaredMethod("drawPanel", GuiGraphics.class, styleCls, float.class, float.class, float.class);
            avDrawPanel.setAccessible(true);
            arcaneTooltipReflectReady = true;
        } catch (Throwable ignored) {
        }
    }

    private static boolean tryRenderArcaneVortexNativeFrame(
            GuiGraphics g, Item srcItem, int bx, int by, int bw, int bh, int z) {
        ensureArcaneTooltipReflection();
        if (!arcaneTooltipReflectReady || srcItem == null) {
            return false;
        }
        Object style = AV_STYLE_CACHE.get(srcItem);
        if (style == null) {
            try {
                style = avStylesForStack.invoke(null, new ItemStack(srcItem));
            } catch (Throwable t) {
                return false;
            }
            if (style == null) {
                return false;
            }
            if (AV_STYLE_CACHE.size() > 64) {
                AV_STYLE_CACHE.clear();
            }
            AV_STYLE_CACHE.put(srcItem, style);
        }

        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        g.pose().pushPose();
        g.pose().translate((float) bx, (float) by, (float) z);
        try {
            Object geom = avGeomCtor.newInstance(
                    (float) bw, (float) bh,
                    (float) bw * 0.5f, 12.0f,
                    Math.max(12.0f, Math.min((float) bw - 16.0f, 120.0f)), 20.0f);
            avDrawShadow.invoke(null, g, style, (float) bw, (float) bh, 1.0f);
            Object behind = avFieldBehind.get(style);
            if (behind != null) {
                avDecoDraw.invoke(behind, g, geom, 1.0f);
            }
            avDrawPanel.invoke(null, g, style, (float) bw, (float) bh, 1.0f);
            Object front = avFieldFront.get(style);
            if (front != null) {
                avDecoDraw.invoke(front, g, geom, 1.0f);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            g.pose().popPose();
            g.flush();
            RenderSystem.depthMask(true);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    /**
     * 1. RIFT_META: Deep abyssal cyan-indigo & twilight-violet 2-band canvas + scrolling holo-grid +
     * glowing dimensional rift tear + drifting stardust + top-right 2px sheared/offset corner + full perimeter runner.
     */
    private static void renderRiftMeta(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        // Outer drop aura & unmistakable multi-band dimensional canvas (teal-indigo -> abyss violet -> gold-tinted depths)
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC020810);
        int midY = by + bh / 2;
        g.fillGradient(bx, by, x1, midY, 0xF604111E, 0xF70E0A26);
        g.fillGradient(bx, midY, x1, y1, 0xF70E0A26, 0xF81D0C30);
        // Breathing top & bottom aurora washes
        int topWash = (int) ((0.18f + 0.12f * pulse) * 255) << 24 | 0x0024D8FF;
        int botWash = (int) ((0.14f + 0.10f * (1.0f - pulse)) * 255) << 24 | 0x00C9A853;
        g.fillGradient(bx + 1, by + 1, x1 - 1, Math.min(y1 - 1, by + Math.max(22, bh / 3)), topWash, 0x00000000);
        g.fillGradient(bx + 1, Math.max(by + 1, y1 - Math.max(18, bh / 4)), x1 - 1, y1 - 1, 0x00000000, botWash);

        // Drifting holographic coordinate grid inside canvas
        int gridShiftX = (int) ((now / 120L) % 14L);
        int gridShiftY = (int) ((now / 160L) % 14L);
        for (int gx = bx + 4 + gridShiftX; gx < x1 - 4; gx += 14) {
            g.fill(gx, by + 3, gx + 1, y1 - 3, 0x1644D9FF);
        }
        for (int gy = by + 4 + gridShiftY; gy < y1 - 4; gy += 14) {
            g.fill(bx + 3, gy, x1 - 3, gy + 1, 0x149B8ABF);
        }

        // Full-width glowing diagonal dimensional rift tear across interior
        int riftSpan = Math.min(bw - 10, Math.max(36, (bw * 2) / 3));
        int rxStart = x1 - 6 - riftSpan;
        int ryStart = by + 6;
        int riftDropY = Math.min(bh - 14, Math.max(28, bh / 2));
        for (int i = 0; i < riftSpan; i++) {
            int px = rxStart + i;
            int py = ryStart + (i * riftDropY) / Math.max(1, riftSpan);
            if (px > bx + 2 && px < x1 - 2 && py > by + 2 && py < y1 - 2) {
                g.fill(px - 2, py - 2, px + 3, py + 3, 0x1E00E5FF);
                g.fill(px - 1, py - 1, px + 2, py + 2, 0x3C9B8ABF);
                g.fill(px, py - 1, px + 1, py + 2, 0x8866EEFF);
                g.fill(px, py, px + 1, py + 1, 0xFF030208);
            }
        }

        // Drifting void stardust & gold energy motes inside interior
        for (int i = 0; i < 14; i++) {
            int sx = bx + 6 + (int) (((i * 47L + (now / (65L + (i % 5) * 13L))) % Math.max(8, bw - 12)));
            int sy = by + 5 + (int) (((i * 31L + (now / (85L + (i % 4) * 11L))) % Math.max(8, bh - 10)));
            int starCol = (i % 3 == 0) ? 0xAAC9A853 : (i % 2 == 0 ? 0xAA66EEFF : 0x88C8AEFF);
            g.fill(sx, sy, sx + (i % 4 == 0 ? 2 : 1), sy + 1, starCol);
        }

        // Dual CRT hairline scans
        int scanY = by + 2 + (int) ((now / 38L) % Math.max(2, bh - 4));
        g.fill(bx + 2, scanY, x1 - 2, scanY + 1, 0x2466EEFF);
        int scanY2 = by + 2 + (int) (((now / 54L) + bh / 2) % Math.max(2, bh - 4));
        g.fill(bx + 2, scanY2, x1 - 2, scanY2 + 1, 0x1CC9A853);

        // Double border with sheared top-right cut gap (18px cut segment shifted +2px right, -2px up!)
        int cutW = Math.min(20, Math.max(4, bw / 7));
        int cutStart = Math.max(bx + 6, x1 - cutW);
        int innerCol = lerpArgb(0xFF66EEFF, 0xFFC9A853, pulse * 0.55f);
        int outerCol = 0xFF2B2A52;

        // Main unbroken edges (excluding top-right sheared segment)
        g.fill(bx, by, cutStart, by + 1, innerCol);
        g.fill(bx + 1, by + 1, cutStart, by + 2, outerCol);
        g.fill(bx, y1 - 1, x1, y1, lerpArgb(0xFF6B59A6, 0xFF66EEFF, pulse * 0.65f));
        g.fill(bx + 1, y1 - 2, x1 - 1, y1 - 1, outerCol);
        g.fill(bx, by, bx + 1, y1, innerCol);
        g.fill(bx + 1, by + 1, bx + 2, y1 - 1, outerCol);
        g.fill(x1 - 1, by + Math.min(12, bh / 3), x1, y1, lerpArgb(0xFF6B59A6, 0xFFC9A853, pulse * 0.55f));
        g.fill(x1 - 2, by + Math.min(12, bh / 3), x1 - 1, y1 - 1, outerCol);

        // Glowing cut gap fill + sheared corner piece shifted (+2, -2)
        g.fill(cutStart - 1, by, x1, by + 2, 0xFF000000);
        g.fill(cutStart, by + 1, x1 - 1, by + 2, 0xCC66EEFF);
        int sX0 = cutStart + 2;
        int sX1 = x1 + 2;
        int sY0 = by - 2;
        int cutH = Math.min(11, bh / 3);
        g.fill(sX0, sY0, sX1, sY0 + 1, 0xFFC9A853);
        g.fill(sX1 - 1, sY0, sX1, sY0 + cutH, 0xFFC9A853);
        g.fill(sX0, sY0 + 1, sX1 - 1, sY0 + 2, 0xFF000000);

        // Bright perimeter light runner along top & bottom edges
        int availTop = Math.max(2, cutStart - bx);
        int runnerLenTop = Math.max(2, Math.min(18, availTop / 2));
        int spanTop = Math.max(1, availTop - runnerLenTop);
        int posTop = (int) ((now / 15L) % spanTop);
        g.fill(bx + posTop, by, Math.min(cutStart, bx + posTop + runnerLenTop), by + 1, 0xFFFFFFFF);
        int runnerLenBot = Math.max(2, Math.min(18, bw / 2));
        int spanBot = Math.max(1, bw - runnerLenBot);
        int posBot = spanBot - (int) ((now / 18L) % spanBot);
        g.fill(bx + posBot, y1 - 1, Math.min(x1, bx + posBot + runnerLenBot), y1, 0xFF66EEFF);

        // Sharp diamond corner blades at bottom-left, top-left, bottom-right
        drawCornerGem(g, bx, by, 0xFFC9A853, 0xFFFFFFFF);
        drawCornerGem(g, bx, y1 - 1, 0xFF9B8ABF, 0xFFE5DCFF);
        drawCornerGem(g, x1 - 1, y1 - 1, 0xFF9B8ABF, 0xFF66EEFF);
    }

    /**
     * 2. SERAPHIM_SACRED: Top golden radiant halo + falling sakura/gold petals + diamond emblem + filigree corners.
     */
    private static void renderSeraphimSacred(GuiGraphics g, ItemStack stack, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        Player player = Minecraft.getInstance().player;
        boolean memeInfected = player != null && KindnessCapabilityProvider.get(player)
                .map(c -> c.isInfected() || c.isSwordHost()).orElse(false);

        int bgTop = memeInfected ? 0xF7190B14 : 0xF714090B;
        int bgBot = memeInfected ? 0xF824111C : 0xF81B0E12;
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC060304);
        g.fillGradient(bx, by, x1, y1, bgTop, bgBot);

        // Warm seraphim top halo & center aura
        int haloH = Math.min(34, bh / 2);
        int haloCol = memeInfected ? 0x33F29AC0 : 0x2EE0A858;
        g.fillGradient(bx + 2, by + 2, x1 - 2, by + haloH, haloCol, 0x00000000);

        // Falling sakura-pink & warm gold petal pixels
        for (int i = 0; i < 6; i++) {
            int fallRange = Math.max(8, bh - 8);
            int py = by + 4 + (int) (((now / (55L + i * 9L) + i * 19L) % fallRange));
            int sway = Math.round(Mth.sin(now * 0.004f + i * 1.3f) * 3.0f);
            int px = Mth.clamp(bx + 8 + ((i * (bw - 16)) / 5) + sway, bx + 3, x1 - 4);
            int pCol = (i % 2 == 0) ? 0x99F5A3C7 : 0x88FFD98A;
            g.fill(px, py, px + 2, py + 1, pCol);
        }

        // Outer & inner ornate double borders
        int primary = memeInfected ? lerpArgb(0xFFE58BB2, 0xFFC9A853, pulse) : lerpArgb(0xFFC06056, 0xFFC9A853, pulse * 0.55f);
        int filigree = lerpArgb(0xFFC9A853, 0xFFFFE6A8, pulse * 0.6f);
        drawRectOutline(g, bx, by, x1, y1, primary);
        drawRectOutline(g, bx + 2, by + 2, x1 - 2, y1 - 2, 0x66C9A853);

        // Corner L-scrollwork filigree (5px wings + gem)
        drawFiligreeCorner(g, bx, by, 1, 1, filigree);
        drawFiligreeCorner(g, x1 - 1, by, -1, 1, filigree);
        drawFiligreeCorner(g, bx, y1 - 1, 1, -1, filigree);
        drawFiligreeCorner(g, x1 - 1, y1 - 1, -1, -1, filigree);

        // Sculpted top-center seraphim diamond emblem + wings
        int cx = (bx + x1) / 2;
        if (bw > 64) {
            g.fill(cx - 12, by, cx - 4, by + 1, filigree);
            g.fill(cx + 5, by, cx + 13, by + 1, filigree);
            // Outer diamond
            g.fill(cx - 3, by - 1, cx + 4, by + 2, primary);
            g.fill(cx - 2, by - 2, cx + 3, by + 3, filigree);
            g.fill(cx, by - 3, cx + 1, by + 4, filigree);
            g.fill(cx - 1, by - 1, cx + 2, by + 2, 0xFFFFF5DD);
            g.fill(cx, by, cx + 1, by + 1, memeInfected ? 0xFFFF9EC7 : 0xFFFFFFFF);
            // Bottom mini diamond
            g.fill(cx - 2, y1 - 1, cx + 3, y1, filigree);
            g.fill(cx, y1 - 2, cx + 1, y1 + 1, 0xFFFFF5DD);
        }
    }

    /**
     * 3. CONTAINMENT_SEAL: Industrial dark steel blueprint grid + scrolling top/bottom hazard stripes + corner rivets.
     */
    private static void renderContainmentSeal(GuiGraphics g, ItemStack stack, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        boolean sealed = stack.getItem() instanceof ContainmentBoxItem && ContainmentBoxItem.isSealed(stack);
        int accent = sealed ? 0xFFC9A853 : 0xFF7DAB7A;
        int gridCol = sealed ? 0x18C9A853 : 0x147DAB7A;

        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC040605);
        g.fillGradient(bx, by, x1, y1, 0xF7080B0A, 0xF8101413);

        // Industrial 10x10 blueprint grid inside
        for (int gx = bx + 10; gx < x1 - 4; gx += 12) {
            g.fill(gx, by + 4, gx + 1, y1 - 4, gridCol);
        }
        for (int gy = by + 10; gy < y1 - 4; gy += 12) {
            g.fill(bx + 4, gy, x1 - 4, gy + 1, gridCol);
        }

        // Amber containment heartbeat pulse line when sealed
        if (sealed) {
            int pulseY = by + bh / 2;
            int pulseAlpha = (int) ((0.12f + 0.14f * pulse) * 255) << 24;
            g.fill(bx + 3, pulseY, x1 - 3, pulseY + 1, pulseAlpha | 0x00C9A853);
        }

        // Top & bottom hazard stripe bands (2px tall diagonal black & amber/green stripes)
        int shift = sealed ? (int) ((now / 90L) % 6L) : 0;
        for (int sx = bx + 5; sx < x1 - 5; sx++) {
            int stripeCol = (((sx + shift) / 3) % 2 == 0) ? accent : 0xFF141414;
            g.fill(sx, by + 1, sx + 1, by + 3, stripeCol);
            g.fill(sx, y1 - 3, sx + 1, y1 - 1, stripeCol);
        }

        // Outer metallic casing border + inner dark frame
        drawRectOutline(g, bx, by, x1, y1, sealed ? lerpArgb(0xFFC9A853, 0xFFB8923C, pulse) : 0xFF7DAB7A);
        drawRectOutline(g, bx + 3, by + 3, x1 - 3, y1 - 3, 0x552C2C2C);

        // Metallic 3x3 rivets at 4 corners
        drawRivet(g, bx + 1, by + 1, accent);
        drawRivet(g, x1 - 4, by + 1, accent);
        drawRivet(g, bx + 1, y1 - 4, accent);
        drawRivet(g, x1 - 4, y1 - 4, accent);
    }

    /**
     * 4. ARCHIVE_TERMINAL: Classic OOB terminal black + amber top glow + slow CRT double-scanline + corner brackets.
     */
    private static void renderArchiveTerminal(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh, long now) {
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC040404);
        g.fillGradient(bx, by, x1, y1, 0xF7070707, 0xF8110F0D);
        // Top warm amber radial wash & left binding spine groove
        g.fillGradient(bx + 1, by + 1, x1 - 1, Math.min(y1 - 1, by + 26), 0x20C9A853, 0x00000000);
        g.fill(bx + 2, by + 3, bx + 3, y1 - 3, 0x33C9A853);

        // Slow downward CRT double-scanline
        int scanY = by + 2 + (int) ((now / 45L) % Math.max(2, bh - 4));
        g.fill(bx + 2, scanY, x1 - 2, scanY + 1, 0x16C9A853);
        if (scanY + 2 < y1 - 2) {
            g.fill(bx + 2, scanY + 2, x1 - 2, scanY + 3, 0x0CC9A853);
        }

        // Fine dual borders + 7px corner viewfinder brackets
        drawRectOutline(g, bx, by, x1, y1, 0xFF4A3D22);
        drawRectOutline(g, bx + 2, by + 2, x1 - 2, y1 - 2, 0x442C2C2C);
        drawViewfinderBrackets(g, bx, by, x1, y1, 0xFFC9A853, 7);

        // Top-center minimalist seal bar
        if (bw > 56) {
            int cx = (bx + x1) / 2;
            g.fill(cx - 8, by, cx + 8, by + 2, 0xFFC9A853);
            g.fill(cx - 4, by + 1, cx + 4, by + 2, 0xFFF2ECE0);
        }
    }

    /**
     * 5. SAMPLE_SLICE: Specimen perforated dashed border + corner crop crosshairs + pulse/barcode ticks.
     */
    private static void renderSampleSlice(GuiGraphics g, ItemStack stack, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        boolean isHealthBar = stack.getItem() instanceof SeveredHealthBarItem;
        int accent = isHealthBar ? 0xFFC06056 : 0xFF9B8ABF;
        int topBg = isHealthBar ? 0xF7120608 : 0xF70A0810;
        int botBg = isHealthBar ? 0xF81B090C : 0xF8120F1B;

        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC050406);
        g.fillGradient(bx, by, x1, y1, topBg, botBg);

        if (isHealthBar) {
            // Subtle crimson pulse lines
            int midY = by + bh / 2;
            int pAlpha = (int) ((0.14f + 0.14f * pulse) * 255) << 24;
            g.fill(bx + 4, midY, x1 - 4, midY + 1, pAlpha | 0x00C06056);
        } else {
            // Micro specimen barcode ticks along right edge
            for (int ry = by + 6; ry < y1 - 6; ry += 4) {
                int tickLen = ((ry / 4) % 3 == 0) ? 5 : 2;
                g.fill(x1 - 3 - tickLen, ry, x1 - 3, ry + 1, 0x339B8ABF);
            }
        }

        // Inner thin border
        drawRectOutline(g, bx + 1, by + 1, x1 - 1, y1 - 1, 0x448A8478);

        // Outer perforated cut line (3px dash, 2px gap)
        for (int sx = bx; sx < x1; sx += 5) {
            g.fill(sx, by, Math.min(x1, sx + 3), by + 1, accent);
            g.fill(sx, y1 - 1, Math.min(x1, sx + 3), y1, accent);
        }
        for (int sy = by; sy < y1; sy += 5) {
            g.fill(bx, sy, bx + 1, Math.min(y1, sy + 3), accent);
            g.fill(x1 - 1, sy, x1, Math.min(y1, sy + 3), accent);
        }

        // Specimen corner tag at top-left + crop marks
        g.fill(bx, by, bx + 6, by + 2, 0xFFC9A853);
        g.fill(bx, by, bx + 2, by + 6, 0xFFC9A853);
        drawViewfinderBrackets(g, bx, by, x1, y1, 0xFFC9A853, 4);
    }

    /**
     * 6. SHATTERED_CONCEPT: Glitch dark canvas + horizontal tear strips + visibly broken gapped border.
     */
    private static void renderShatteredConcept(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh, long now) {
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC060507);
        g.fillGradient(bx, by, x1, y1, 0xF70C0A0E, 0xF8151117);

        // Intermittent horizontal glitch tear bars inside interior
        long tick = now / 140L;
        int gy1 = by + 6 + (int) ((tick * 17L) % Math.max(6, bh - 12));
        int gy2 = by + 4 + (int) ((tick * 29L + 7L) % Math.max(6, bh - 10));
        g.fill(bx + 2, gy1, Math.min(x1 - 2, bx + bw / 2 + 12), gy1 + 1, 0x26C06056);
        g.fill(Math.max(bx + 2, x1 - bw / 2), gy2, x1 - 2, gy2 + 1, 0x229B8ABF);

        // Visibly broken / gapped perimeter edges with jagged fray points
        int brkCol = 0xFFC06056;
        int dimCol = 0xFF5A3134;
        // Top edge with missing middle chunk
        int topGapL = bx + bw / 3;
        int topGapR = topGapL + Math.max(8, bw / 6);
        g.fill(bx, by, topGapL, by + 1, brkCol);
        g.fill(topGapR, by, x1, by + 1, brkCol);
        g.fill(topGapL - 1, by + 1, topGapL + 1, by + 2, dimCol);
        g.fill(topGapR - 1, by + 1, topGapR + 1, by + 2, dimCol);

        // Bottom edge with missing right chunk
        int botGapL = bx + (bw * 3) / 5;
        int botGapR = Math.min(x1 - 4, botGapL + Math.max(8, bw / 7));
        g.fill(bx, y1 - 1, botGapL, y1, brkCol);
        g.fill(botGapR, y1 - 1, x1, y1, dimCol);

        // Left & Right edges with gaps
        int sideGapT = by + bh / 2 - 4;
        int sideGapB = sideGapT + 8;
        g.fill(bx, by, bx + 1, y1, dimCol);
        g.fill(x1 - 1, by, x1, sideGapT, brkCol);
        g.fill(x1 - 1, sideGapB, x1, y1, dimCol);
    }

    /**
     * Trait-Reactive Interior & Border Overlays stacked cleanly over any frame.
     */
    private static void renderTraitReactiveOverlays(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh,
                                                    int flags, long now, float pulse) {
        if ((flags & OobFrameConcept.FX_FIRE) != 0) {
            for (int i = 0; i < 5; i++) {
                int ex = bx + 6 + (int) (((i * 39L + bw / 5) % Math.max(8, bw - 12)));
                int rise = (int) ((now / (48L + i * 7L) + i * 11L) % Math.max(6, Math.min(26, bh - 8)));
                int ey = y1 - 4 - rise;
                g.fill(ex, ey, ex + 1, ey + 1, (i % 2 == 0) ? 0xAAFF9933 : 0x88FFDD55);
            }
        }
        if ((flags & OobFrameConcept.FX_HIVE) != 0) {
            for (int i = 0; i < 5; i++) {
                int sx = bx + 5 + (int) (((i * 53L + now / (85L + i * 10L)) % Math.max(8, bw - 10)));
                int sy = by + 5 + (int) (((i * 23L + now / (110L + i * 9L)) % Math.max(8, bh - 10)));
                g.fill(sx, sy, sx + 1, sy + 1, (i % 2 == 0) ? 0x888AE66E : 0x88C47DFF);
            }
        }
        if ((flags & OobFrameConcept.FX_SKILL) != 0 && bh > 20) {
            int midY = by + bh / 2;
            int nodeCol = lerpArgb(0xCC66EEFF, 0xFFFFD56B, pulse);
            g.fill(bx - 1, midY - 1, bx + 2, midY + 2, nodeCol);
            g.fill(x1 - 2, midY - 1, x1 + 1, midY + 2, nodeCol);
        }
        if ((flags & OobFrameConcept.FX_TITAN) != 0) {
            // Reinforced dark-gold corner plates
            int arm = 5;
            int plate = 0xFFC9A853;
            g.fill(bx - 1, by - 1, bx + arm, by, plate);
            g.fill(bx - 1, by - 1, bx, by + arm, plate);
            g.fill(x1 - arm, by - 1, x1 + 1, by, plate);
            g.fill(x1, by - 1, x1 + 1, by + arm, plate);
            g.fill(bx - 1, y1, bx + arm, y1 + 1, plate);
            g.fill(bx - 1, y1 - arm, bx, y1 + 1, plate);
            g.fill(x1 - arm, y1, x1 + 1, y1 + 1, plate);
            g.fill(x1, y1 - arm, x1 + 1, y1 + 1, plate);
        }
    }

    private static void renderMadubiaoSigil(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC120604);
        g.fillGradient(bx, by, x1, y1, 0xF7140907, 0xF81E0E0A);

        int veinCol = (int) ((0.14f + 0.10f * pulse) * 255) << 24 | 0x008E241C;
        g.fillGradient(bx + 1, by + 1, x1 - 1, Math.min(y1 - 1, by + Math.max(18, bh / 3)), veinCol, 0x00000000);

        int outerCol = lerpArgb(0xFFB87A3D, 0xFF8E241C, pulse * 0.45f);
        int innerCol = 0xFF5A381D;
        drawRectOutline(g, bx, by, x1, y1, outerCol);
        drawRectOutline(g, bx + 2, by + 2, x1 - 2, y1 - 2, innerCol);

        int rLen = Math.max(4, Math.min(14, bw / 3));
        int span = Math.max(1, bw - rLen);
        int pos = (int) ((now / 22L) % span);
        g.fill(bx + pos, by, Math.min(x1, bx + pos + rLen), by + 1, 0xFFE6BE6A);
        drawCornerGem(g, bx, by, 0xFF8E241C, 0xFFE6BE6A);
        drawCornerGem(g, x1 - 1, by, 0xFF8E241C, 0xFFE6BE6A);
        drawCornerGem(g, bx, y1 - 1, 0xFF8E241C, 0xFFE6BE6A);
        drawCornerGem(g, x1 - 1, y1 - 1, 0xFF8E241C, 0xFFE6BE6A);
    }

    private static void renderBitterRoot(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xCC0D0E10);
        g.fillGradient(bx, by, x1, y1, 0xF714161A, 0xF81D1A18);

        // Faint melancholic slate-blue mist & silver-blue weeping streaks (completely dry surface)
        int mistCol = (int) ((0.14f + 0.08f * pulse) * 255) << 24 | 0x0052657A;
        g.fillGradient(bx + 1, by + 1, x1 - 1, Math.min(y1 - 1, by + Math.max(16, bh / 3)), mistCol, 0x00000000);

        int outerCol = lerpArgb(0xFF7A6F5D, 0xFF52657A, pulse * 0.45f);
        int innerCol = 0xFF3E3831;
        drawRectOutline(g, bx, by, x1, y1, outerCol);
        drawRectOutline(g, bx + 2, by + 2, x1 - 2, y1 - 2, innerCol);

        int dropY = (int) ((now / 45L) % Math.max(1, bh - 8));
        g.fill(bx + 6, by + 4 + dropY, bx + 7, Math.min(y1 - 3, by + 9 + dropY), 0xAA88AACC);
        g.fill(x1 - 7, by + Math.max(4, (bh - 8) - dropY), x1 - 6, Math.min(y1 - 3, by + Math.max(9, (bh - 3) - dropY)), 0x887A96B5);
    }

    private static void renderAuthorManuscript(GuiGraphics g, int bx, int by, int x1, int y1, int bw, int bh, long now, float pulse) {
        g.fill(bx - 1, by - 1, x1 + 1, y1 + 1, 0xD80C0A08);
        g.fillGradient(bx, by, x1, y1, 0xF71E1813, 0xF8120E0B);

        // Pale vertical manuscript ruled lines
        for (int vx = bx + 16; vx < x1 - 8; vx += 18) {
            g.fill(vx, by + 4, vx + 1, y1 - 4, 0x1CC9B594);
        }

        // Subtle cinnabar ink wash
        int wash = (int) ((0.14f + 0.08f * pulse) * 255) << 24 | 0x00C83E37;
        g.fillGradient(bx + 1, by + 1, x1 - 1, Math.min(y1 - 1, by + Math.max(18, bh / 3)), wash, 0x00000000);

        int outerCol = lerpArgb(0xFFC83E37, 0xFFE4C994, pulse * 0.3f);
        drawRectOutline(g, bx, by, x1, y1, outerCol);
        drawRectOutline(g, bx + 2, by + 2, x1 - 2, y1 - 2, 0xFF6B231E);

        // Bottom-right breathing vermilion seal stamp
        if (bw > 28 && bh > 22) {
            int sx = x1 - 12, sy = y1 - 12;
            int sealCol = lerpArgb(0xFFB83028, 0xFFE8483E, pulse);
            g.fill(sx, sy, sx + 8, sy + 8, sealCol);
            g.fill(sx + 2, sy + 2, sx + 6, sy + 6, 0xFFF5ECD8);
            g.fill(sx + 3, sy + 3, sx + 5, sy + 5, sealCol);
        }
    }

    private static void drawRectOutline(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }

    private static void drawCornerGem(GuiGraphics g, int cx, int cy, int outer, int core) {
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, outer);
        g.fill(cx, cy, cx + 1, cy + 1, core);
    }

    private static void drawFiligreeCorner(GuiGraphics g, int cx, int cy, int dx, int dy, int col) {
        for (int i = 0; i < 5; i++) {
            g.fill(cx + dx * i, cy, cx + dx * i + 1, cy + 1, col);
            g.fill(cx, cy + dy * i, cx + 1, cy + dy * i + 1, col);
        }
        g.fill(cx + dx * 2, cy + dy * 2, cx + dx * 2 + 1, cy + dy * 2 + 1, 0xFFFFF5DD);
    }

    private static void drawRivet(GuiGraphics g, int rx, int ry, int highlight) {
        g.fill(rx, ry, rx + 2, ry + 2, 0xFF1F2422);
        g.fill(rx, ry, rx + 1, ry + 1, highlight);
    }

    private static void drawViewfinderBrackets(GuiGraphics g, int bx, int by, int x1, int y1, int col, int len) {
        g.fill(bx, by, bx + len, by + 1, col);
        g.fill(bx, by, bx + 1, by + len, col);
        g.fill(x1 - len, by, x1, by + 1, col);
        g.fill(x1 - 1, by, x1, by + len, col);
        g.fill(bx, y1 - 1, bx + len, y1, col);
        g.fill(bx, y1 - len, bx + 1, y1, col);
        g.fill(x1 - len, y1 - 1, x1, y1, col);
        g.fill(x1 - 1, y1 - len, x1, y1, col);
    }

    private static int lerpArgb(int c0, int c1, float t) {
        int a0 = (c0 >>> 24) & 0xFF, r0 = (c0 >>> 16) & 0xFF, g0 = (c0 >>> 8) & 0xFF, b0 = c0 & 0xFF;
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        return (Math.round(Mth.lerp(t, a0, a1)) << 24)
                | (Math.round(Mth.lerp(t, r0, r1)) << 16)
                | (Math.round(Mth.lerp(t, g0, g1)) << 8)
                | Math.round(Mth.lerp(t, b0, b1));
    }
}

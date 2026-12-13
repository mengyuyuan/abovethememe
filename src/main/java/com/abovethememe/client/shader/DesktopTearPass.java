package com.abovethememe.client.shader;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.SpatialRiftRenderer;
import com.abovethememe.client.desktop.ClientSharedDesktopState;
import com.abovethememe.client.desktop.DesktopSandboxState;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.desktop.Win32DesktopCapture;
import com.abovethememe.client.desktop.WindowTransparencyHelper;
import com.abovethememe.config.ClientConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;

public final class DesktopTearPass {
    public enum TearMode {
        NONE,
        GAME_SPLIT,
        DESKTOP_SPLIT,
        DESKTOP_WALK
    }

    private static TearMode mode = TearMode.NONE;
    private static long modeStartMs = 0L;
    private static boolean desktopRiftVisibleThisFrame = false;
    private static final long GAME_SPLIT_DURATION_MS = 8000L;
    private static final long DESKTOP_SPLIT_DURATION_MS = 5000L;

    @Nullable
    private static DynamicTexture desktopSnapshotTex = null;
    @Nullable
    private static DynamicTexture localWalkFallbackTex = null;

    private DesktopTearPass() {
    }

    public static void setDesktopRiftVisibleThisFrame(boolean visible) {
        desktopRiftVisibleThisFrame = visible;
    }

    public static boolean eggViewBlocked() {
        return desktopRiftVisibleThisFrame || desktopSnapshotTex != null || localWalkFallbackTex != null;
    }

    public static boolean consumeDesktopRiftVisible() {
        boolean v = desktopRiftVisibleThisFrame;
        desktopRiftVisibleThisFrame = false;
        return v;
    }

    public static void blitPreservingRiftAlpha(RenderTarget target, int width, int height) {
        if (target == null || width <= 0 || height <= 0) {
            return;
        }
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GlStateManager._viewport(0, 0, width, height);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 0.0f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, false);

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0f, width, height, 0.0f, -1000.0f, 1000.0f), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        try {
            mv.setIdentity();
            RenderSystem.applyModelViewMatrix();

            drawFboSubQuad(target.getColorTextureId(), 0.0f, 0.0f, width, height, 0.0f, 1.0f, 1.0f, 0.0f);

            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
            );
            drawFboSubQuad(target.getColorTextureId(), 0.0f, 0.0f, width, height, 0.0f, 1.0f, 1.0f, 0.0f);
            drawFboSubQuad(target.getColorTextureId(), 0.0f, 0.0f, width, height, 0.0f, 1.0f, 1.0f, 0.0f);
        } finally {
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    public static boolean isActive() {
        if (DesktopWalkController.isActive()) {
            if (mode != TearMode.DESKTOP_WALK) {
                releaseSnapshotTexture();
                mode = TearMode.DESKTOP_WALK;
            }
            return true;
        } else if (mode == TearMode.DESKTOP_WALK) {
            releaseSnapshotTexture();
            releaseLocalWalkFallbackTexture();
            mode = TearMode.NONE;
        }
        if (mode == TearMode.NONE) {
            return false;
        }
        long elapsed = System.currentTimeMillis() - modeStartMs;
        long maxMs = (mode == TearMode.DESKTOP_SPLIT) ? DESKTOP_SPLIT_DURATION_MS : GAME_SPLIT_DURATION_MS;
        if (elapsed >= maxMs) {
            clear();
            return false;
        }
        return true;
    }

    public static boolean isInGameSplit() {
        return isActive() && mode == TearMode.GAME_SPLIT;
    }

    public static void trigger(boolean secondStageDesktopSplit) {
        WindowTransparencyHelper.ensureWindowedForRealityBreak();
        releaseSnapshotTexture();
        if (secondStageDesktopSplit) {
            mode = TearMode.DESKTOP_SPLIT;
            modeStartMs = System.currentTimeMillis();
            if (ClientConfig.SPEC.isLoaded() && ClientConfig.ALLOW_LOCAL_DESKTOP_SPLIT.get()) {
                captureInMemoryDesktopSnapshot();
            }
        } else {
            mode = TearMode.GAME_SPLIT;
            modeStartMs = System.currentTimeMillis();
        }
    }

    public static void clear() {
        mode = TearMode.NONE;
        releaseSnapshotTexture();
        releaseLocalWalkFallbackTexture();
    }

    public static void releaseLocalWalkFallbackTexture() {
        DynamicTexture tex = localWalkFallbackTex;
        localWalkFallbackTex = null;
        if (tex != null) {
            if (RenderSystem.isOnRenderThread()) {
                tex.close();
            } else {
                RenderSystem.recordRenderCall(tex::close);
            }
        }
    }

    public static void captureLocalWalkFallbackIfNeeded() {
        releaseLocalWalkFallbackTexture();
        if (WindowTransparencyHelper.isTransparentFramebufferSupported()) {
            return;
        }
        NativeImage nativeImg = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            long glfwHandle = mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
            nativeImg = Win32DesktopCapture.captureFullNativeImage(glfwHandle);
            if (nativeImg != null) {
                localWalkFallbackTex = new DynamicTexture(nativeImg);
                nativeImg = null;
                localWalkFallbackTex.setFilter(true, false);
            }
        } catch (Throwable ignored) {
            if (nativeImg != null) {
                nativeImg.close();
            }
            releaseLocalWalkFallbackTexture();
        }
    }

    private static void releaseSnapshotTexture() {
        DynamicTexture tex = desktopSnapshotTex;
        desktopSnapshotTex = null;
        if (tex != null) {
            if (RenderSystem.isOnRenderThread()) {
                tex.close();
            } else {
                RenderSystem.recordRenderCall(tex::close);
            }
        }
    }

    private static void captureInMemoryDesktopSnapshot() {
        NativeImage nativeImg = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            long glfwHandle = mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
            nativeImg = Win32DesktopCapture.captureFullNativeImage(glfwHandle);
            if (nativeImg == null) {
                releaseSnapshotTexture();
                return;
            }
            desktopSnapshotTex = new DynamicTexture(nativeImg);
            nativeImg = null;
            desktopSnapshotTex.setFilter(true, false);
        } catch (Throwable ignored) {
            if (nativeImg != null) {
                nativeImg.close();
            }
            releaseSnapshotTexture();
        }
    }

    public static void ensureOpaqueWindowAlpha(int width, int height) {
        ensureOpaqueWindowAlpha(width, height, false);
    }

    public static void ensureOpaqueWindowAlpha(int width, int height, boolean force) {
        if (force || WindowTransparencyHelper.hasActualTransparentFramebuffer()) {
            RenderSystem.colorMask(false, false, false, true);
            RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 1.0f);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, false);
            RenderSystem.colorMask(true, true, true, true);
        }
    }

    public static void render(RenderTarget target, int width, int height) {
        if (target == null || width <= 0 || height <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean visitingRemote = DesktopWalkController.isActive() && ClientSharedDesktopState.isVisitingRemote();
        boolean transparent = !visitingRemote && WindowTransparencyHelper.isTransparentFramebufferSupported();

        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GlStateManager._viewport(0, 0, width, height);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (transparent) {
            RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 0.0f);
        } else {
            RenderSystem.clearColor(0.04f, 0.02f, 0.08f, 1.0f);
        }
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, false);

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0f, width, height, 0.0f, -1000.0f, 1000.0f), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        try {
            mv.setIdentity();
            RenderSystem.applyModelViewMatrix();

            if (DesktopWalkController.isActive()) {
                renderDesktopWalkFrame(mc, target, width, height);
                if (visitingRemote) {
                    ensureOpaqueWindowAlpha(width, height, true);
                }
            } else if (mode == TearMode.GAME_SPLIT) {
                renderGameSplitFrame(mc, target, width, height);
            } else if (mode == TearMode.DESKTOP_SPLIT) {
                renderDesktopSplitFrame(mc, target, width, height);
            }
        } finally {
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    private static void renderGameSplitFrame(Minecraft mc, RenderTarget target, int width, int height) {
        long elapsed = System.currentTimeMillis() - modeStartMs;
        float progress = Math.min(1.0f, elapsed / 420.0f);
        float closing = elapsed > GAME_SPLIT_DURATION_MS - 650L
                ? Math.max(0.0f, (GAME_SPLIT_DURATION_MS - elapsed) / 650.0f)
                : 1.0f;
        float ease = 1.0f - (float) Math.pow(1.0 - progress, 3.0);
        float gap = (width * 0.16f) * ease * closing;
        float drop = 28.0f * ease * closing;

        RenderSystem.disableBlend();
        drawFboSubQuad(target.getColorTextureId(), -gap * 0.5f, 0.0f, width * 0.5f - gap * 0.5f, height, 0.0f, 1.0f, 0.5f, 0.0f);
        drawFboSubQuad(target.getColorTextureId(), width * 0.5f + gap * 0.5f, drop, width + gap * 0.5f, height + drop, 0.5f, 1.0f, 1.0f, 0.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float leftEdge = width * 0.5f - gap * 0.5f;
        float rightEdge = width * 0.5f + gap * 0.5f;
        drawJaggedSeam(leftEdge, 0.0f, height, elapsed, true);
        drawJaggedSeam(rightEdge, drop, height + drop, elapsed, false);

        beginGuiLayer(mc);
        try {
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            int guiW = mc.getWindow().getGuiScaledWidth();
            int guiH = mc.getWindow().getGuiScaledHeight();

            Component prompt = Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".reality_break.enter_desktop");
            int textW = mc.font.width(prompt);
            int boxW = Math.min(guiW - 24, textW + 28);
            int boxH = 24;
            int bx = (guiW - boxW) / 2;
            int by = Math.round(guiH * 0.84f);

            g.fill(bx, by, bx + boxW, by + boxH, 0xDF090C14);
            g.fill(bx, by, bx + boxW, by + 1, 0xFF66EEFF);
            g.fill(bx, by + boxH - 1, bx + boxW, by + boxH, 0xFFBB55FF);
            g.fill(bx, by, bx + 2, by + boxH, 0xFF66EEFF);
            g.fill(bx + boxW - 2, by, bx + boxW, by + boxH, 0xFFBB55FF);

            float pulse = 0.78f + 0.22f * Mth.sin(elapsed * 0.008f);
            int txtColor = ((int) (pulse * 255) << 24) | 0xFFFFFF;
            g.drawCenteredString(mc.font, prompt, guiW / 2, by + 8, txtColor);
            g.flush();
        } finally {
            endGuiLayer(width, height);
        }
    }

    private static void renderDesktopSplitFrame(Minecraft mc, RenderTarget target, int width, int height) {
        long elapsed = System.currentTimeMillis() - modeStartMs;
        float t = Math.min(1.0f, elapsed / 450.0f);
        float closing = elapsed > DESKTOP_SPLIT_DURATION_MS - 600L
                ? Math.max(0.0f, (DESKTOP_SPLIT_DURATION_MS - elapsed) / 600.0f)
                : 1.0f;
        float gap = (width * 0.18f) * t * closing;
        float slideY = 48.0f * t * closing;

        if (desktopSnapshotTex != null) {
            RenderSystem.disableBlend();
            int texId = desktopSnapshotTex.getId();
            drawFboSubQuad(texId, -gap * 0.5f, 0.0f, width * 0.5f - gap * 0.5f, height, 0.0f, 0.0f, 0.5f, 1.0f);
            drawFboSubQuad(texId, width * 0.5f + gap * 0.5f, slideY, width + gap * 0.5f, height + slideY, 0.5f, 0.0f, 1.0f, 1.0f);
            RenderSystem.enableBlend();
        } else {
            drawFboSubQuad(target.getColorTextureId(), -gap * 0.6f, 0.0f, width * 0.45f - gap * 0.4f, height, 0.0f, 1.0f, 0.45f, 0.0f);
            drawFboSubQuad(target.getColorTextureId(), width * 0.55f + gap * 0.4f, slideY, width + gap * 0.6f, height + slideY, 0.55f, 1.0f, 1.0f, 0.0f);
            drawColorRect(width * 0.5f - gap * 0.35f, 0.0f, width * 0.5f + gap * 0.35f, height, 12, 4, 26, 225);
        }
        drawJaggedSeam(width * 0.5f - gap * 0.4f, 0.0f, height, elapsed, true);
        drawJaggedSeam(width * 0.5f + gap * 0.4f, slideY, height + slideY, elapsed, false);
    }

    private static void renderDesktopWalkFrame(Minecraft mc, RenderTarget target, int width, int height) {
        if (ClientSharedDesktopState.isVisitingRemote()) {
            ClientSharedDesktopState.renderRemoteBackdrop(width, height);
        } else if (!WindowTransparencyHelper.isTransparentFramebufferSupported() && localWalkFallbackTex != null) {
            RenderSystem.disableBlend();
            drawFboSubQuad(localWalkFallbackTex.getId(), 0.0f, 0.0f, width, height, 0.0f, 0.0f, 1.0f, 1.0f);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
        if (DesktopSandboxState.isPortalMode()) {
            drawJaggedLivePortal(target.getColorTextureId(), width, height);
        } else if (DesktopSandboxState.isWindowMode()) {
            float[] rect = DesktopWalkController.getMiniWindowRectPx(width, height);
            float x0 = rect[0];
            float y0 = rect[1];
            float x1 = rect[2];
            float y1 = rect[3];
            float miniW = x1 - x0;
            float miniH = y1 - y0;
            float ease = DesktopWalkController.getEnterEase();
            float barH = Math.max(24.0f, height * 0.026f) * ease;
            long now = System.currentTimeMillis();
            boolean hitFlash = now - DesktopSandboxState.hitFlashMs < 180L;

            if (!DesktopSandboxState.isMiniWindowSplit()) {
                if (ease > 0.15f) {
                    int frameA = Math.min(255, Math.round(ease * 210.0f));
                    // Ultra-clean 1.5px glowing glass bezel + translucent title strip
                    drawColorRect(x0 - 2.0f, y0 - barH - 2.0f, x1 + 2.0f, y1 + 2.0f,
                            hitFlash ? 255 : 95, hitFlash ? 85 : 235, hitFlash ? 115 : 255, frameA);

                    drawColorRect(x0, y0 - barH, x1, y0, 10, 14, 24, Math.min(205, frameA));
                    // Minimal interactive title dots: Return / Collapse / Split
                    float dotY = y0 - barH * 0.65f;
                    float dotSz = Math.max(6.0f, barH * 0.30f);
                    float step = Math.max(14.0f, barH * 0.58f);
                    drawColorRect(x0 + 8, dotY, x0 + 8 + dotSz, dotY + dotSz, 255, 85, 105, 225);
                    drawColorRect(x0 + 8 + step, dotY, x0 + 8 + step + dotSz, dotY + dotSz, 255, 205, 75, 225);
                    drawColorRect(x0 + 8 + step * 2.0f, dotY, x0 + 8 + step * 2.0f + dotSz, dotY + dotSz, 90, 240, 255, 225);
                }

                drawSolidFboRect(target.getColorTextureId(), x0, y0, x1, y1, 0.0f, 1.0f, 1.0f, 0.0f);

                if (DesktopSandboxState.crackCount > 0 && ease > 0.3f) {
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    drawWindowCracks(x0, y0, miniW, miniH, DesktopSandboxState.crackCount);
                }

                if (ease > 0.15f) {
                    // Subtle bottom-right resize L-corner
                    drawColorRect(x1 - 12, y1 - 2, x1 + 1.5f, y1 + 1.5f, 110, 240, 255, 220);
                    drawColorRect(x1 - 2, y1 - 12, x1 + 1.5f, y1 + 1.5f, 110, 240, 255, 220);
                }
            } else {
                long rem = DesktopSandboxState.splitActiveUntilMs - now;
                float openT = Math.min(1.0f, (6000L - rem) / 280.0f);
                float closeT = rem < 500L ? Math.max(0.0f, rem / 500.0f) : 1.0f;
                float gap = miniW * 0.22f * openT * closeT;
                float drop = 24.0f * openT * closeT;
                float midX = x0 + miniW * 0.5f;

                drawColorRect(x0 - gap * 0.5f - 3, y0 - barH - 3, midX - gap * 0.5f + 2, y1 + 3, 90, 235, 255, 220);
                drawColorRect(x0 - gap * 0.5f, y0 - barH, midX - gap * 0.5f, y0, 18, 22, 34, 245);
                drawSolidFboRect(target.getColorTextureId(), x0 - gap * 0.5f, y0, midX - gap * 0.5f, y1, 0.0f, 1.0f, 0.5f, 0.0f);

                drawColorRect(midX + gap * 0.5f - 2, y0 + drop - barH - 3, x1 + gap * 0.5f + 3, y1 + drop + 3, 210, 110, 255, 220);
                drawColorRect(midX + gap * 0.5f, y0 + drop - barH, x1 + gap * 0.5f, y0 + drop, 18, 22, 34, 245);
                drawSolidFboRect(target.getColorTextureId(), midX + gap * 0.5f, y0 + drop, x1 + gap * 0.5f, y1 + drop, 0.5f, 1.0f, 1.0f, 0.0f);

                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                drawJaggedSeam(midX - gap * 0.5f, y0 - barH, y1, now, true);
                drawJaggedSeam(midX + gap * 0.5f, y0 + drop - barH, y1 + drop, now, false);
            }
        }

        beginGuiLayer(mc);
        try {
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            int guiW = mc.getWindow().getGuiScaledWidth();
            int guiH = mc.getWindow().getGuiScaledHeight();
            DesktopWalkController.renderOverlay(g, guiW, guiH);
            g.flush();
        } finally {
            endGuiLayer(width, height);
        }
    }

    private static void drawJaggedLivePortal(int texId, int fbW, int fbH) {
        float[] rect = DesktopWalkController.getDesktopPortalRectPx(fbW, fbH);
        float pX0 = rect[0];
        float pY0 = rect[1];
        float pX1 = rect[2];
        float pY1 = rect[3];
        float pW = Math.max(32.0f, pX1 - pX0);
        float pH = Math.max(48.0f, pY1 - pY0);

        ShaderInstance portalShader = ModShaders.desktopRiftPortal;
        if (portalShader != null) {
            float padX = pW * 0.48f;
            float padY = pH * 0.16f;
            float qx0 = pX0 - padX;
            float qy0 = pY0 - padY;
            float qx1 = pX1 + padX;
            float qy1 = pY1 + padY;

            long now = System.currentTimeMillis();
            float hitFlash = Mth.clamp(1.0f - (now - DesktopSandboxState.portalHitFlashMs) / 380.0f, 0.0f, 1.0f);
            float[] parallax = DesktopWalkController.getPortalShaderParallax();

            portalShader.safeGetUniform("RiftTime").set((now % 100000L) * 0.0016f);
            portalShader.safeGetUniform("OpenProgress").set(Math.max(0.08f, DesktopWalkController.getEnterEase()));
            portalShader.safeGetUniform("HitFlash").set(hitFlash);
            portalShader.safeGetUniform("HoverGlow").set(DesktopWalkController.getPortalHoverGlow());
            portalShader.safeGetUniform("ParallaxOffset").set(parallax[0], parallax[1]);
            portalShader.safeGetUniform("ViewportAspect").set(fbW / (float) Math.max(1, fbH));
            portalShader.safeGetUniform("PortalAspect").set((qx1 - qx0) / Math.max(1.0f, qy1 - qy0));

            RenderSystem.enableBlend();
            RenderSystem.setShader(() -> portalShader);
            RenderSystem.setShaderTexture(0, texId);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            try {
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                bb.vertex(qx0, qy1, 0.0f).uv(0.0f, 1.0f).endVertex();
                bb.vertex(qx1, qy1, 0.0f).uv(1.0f, 1.0f).endVertex();
                bb.vertex(qx1, qy0, 0.0f).uv(1.0f, 0.0f).endVertex();
                bb.vertex(qx0, qy0, 0.0f).uv(0.0f, 0.0f).endVertex();
                BufferUploader.drawWithShader(bb.end());
            } finally {
                if (bb.building()) {
                    bb.discard();
                }
                RenderSystem.defaultBlendFunc();
            }
            return;
        }

        // Fallback polygon path when shader isn't available
        float pCX = (pX0 + pX1) * 0.5f;
        float pBottomY = pY1;

        float ease = DesktopWalkController.getEnterEase();
        float openScale = Math.max(0.25f, ease);
        float baseHalfW = pW * 0.5f * openScale;
        float renderH = pH * (0.45f + 0.55f * ease);
        float renderTopY = pBottomY - renderH;

        float time = (System.currentTimeMillis() % 100000L) * 0.02f;
        long now = System.currentTimeMillis();
        boolean hitFlash = now - DesktopSandboxState.portalHitFlashMs < 180L;

        int slices = SpatialRiftRenderer.SLICES;
        float[] yArr = new float[slices + 1];
        float[] cxArr = new float[slices + 1];
        float[] hwHalo = new float[slices + 1];
        float[] hwOuter = new float[slices + 1];
        float[] hwMid = new float[slices + 1];
        float[] hwInner = new float[slices + 1];
        float[] hwCore = new float[slices + 1];

        float shiftScale = baseHalfW / 1.15f;
        for (int i = 0; i <= slices; i++) {
            float u = i / (float) slices;
            yArr[i] = renderTopY + u * renderH;
            cxArr[i] = pCX + SpatialRiftRenderer.shiftXAt(i, time) * shiftScale;
            hwHalo[i] = SpatialRiftRenderer.halfWidthAt(i, baseHalfW * 1.18f, time);
            hwOuter[i] = SpatialRiftRenderer.halfWidthAt(i, baseHalfW * 1.08f, time);
            hwMid[i] = SpatialRiftRenderer.halfWidthAt(i, baseHalfW * 0.97f, time);
            hwInner[i] = SpatialRiftRenderer.halfWidthAt(i, baseHalfW * 0.89f, time);
            hwCore[i] = SpatialRiftRenderer.halfWidthAt(i, baseHalfW * 0.85f, time);
        }

        // 1. Subtle dark dimensional halo & taskbar ground anchor ring
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawPortalGroundOval(pCX, pBottomY - 2.0f, baseHalfW * 1.06f, Math.max(8.0f, pH * 0.055f), time, hitFlash);
        drawPortalHaloQuads(slices, yArr, cxArr, hwHalo, hitFlash);

        // 2. Live 60-FPS Minecraft world interior clipped cleanly to the jagged polygon
        RenderSystem.disableBlend();
        emitJaggedPortalFboQuads(texId, slices, pCX, pH, fbW, fbH, yArr, cxArr, hwCore);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
        );
        emitJaggedPortalFboQuads(texId, slices, pCX, pH, fbW, fbH, yArr, cxArr, hwCore);
        emitJaggedPortalFboQuads(texId, slices, pCX, pH, fbW, fbH, yArr, cxArr, hwCore);
        RenderSystem.defaultBlendFunc();

        // 3. 3-layer glowing jagged plasma rim + orbiting shards
        drawPortalRimBand(slices, yArr, cxArr, hwOuter, hwMid,
                hitFlash ? 255 : 155, hitFlash ? 85 : 65, hitFlash ? 165 : 255, 195);
        drawPortalRimBand(slices, yArr, cxArr, hwMid, hwInner,
                hitFlash ? 255 : 110, hitFlash ? 175 : 240, 255, 235);
        drawPortalRimBand(slices, yArr, cxArr, hwInner, hwCore,
                255, 255, 255, 255);
        drawPortalOrbitingShards(pCX, renderTopY + renderH * 0.5f, baseHalfW * 1.02f, renderH * 0.36f, time, hitFlash);
    }

    private static void emitJaggedPortalFboQuads(int texId, int slices, float pCX, float pH, int fbW, int fbH,
                                                 float[] yArr, float[] cxArr, float[] hwArr) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texId);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            float vSpan = 0.72f;
            float aspect = fbH / (float) Math.max(1, fbW);
            for (int i = 0; i < slices; i++) {
                float yn0 = i / (float) slices;
                float yn1 = (i + 1) / (float) slices;
                float v0 = 1.0f - (0.14f + yn0 * vSpan);
                float v1 = 1.0f - (0.14f + yn1 * vSpan);

                float lx0 = cxArr[i] - hwArr[i];
                float rx0 = cxArr[i] + hwArr[i];
                float lx1 = cxArr[i + 1] - hwArr[i + 1];
                float rx1 = cxArr[i + 1] + hwArr[i + 1];

                float lu0 = Mth.clamp(0.5f + ((lx0 - pCX) / pH) * aspect * vSpan, 0.02f, 0.98f);
                float ru0 = Mth.clamp(0.5f + ((rx0 - pCX) / pH) * aspect * vSpan, 0.02f, 0.98f);
                float lu1 = Mth.clamp(0.5f + ((lx1 - pCX) / pH) * aspect * vSpan, 0.02f, 0.98f);
                float ru1 = Mth.clamp(0.5f + ((rx1 - pCX) / pH) * aspect * vSpan, 0.02f, 0.98f);

                bb.vertex(lx1, yArr[i + 1], 0.0f).uv(lu1, v1).endVertex();
                bb.vertex(rx1, yArr[i + 1], 0.0f).uv(ru1, v1).endVertex();
                bb.vertex(rx0, yArr[i], 0.0f).uv(ru0, v0).endVertex();
                bb.vertex(lx0, yArr[i], 0.0f).uv(lu0, v0).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawPortalHaloQuads(int slices, float[] yArr, float[] cxArr, float[] hwHalo, boolean hitFlash) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int r = hitFlash ? 90 : 28;
            int g = hitFlash ? 18 : 10;
            int b = hitFlash ? 64 : 52;
            for (int i = 0; i < slices; i++) {
                float lx0 = cxArr[i] - hwHalo[i];
                float rx0 = cxArr[i] + hwHalo[i];
                float lx1 = cxArr[i + 1] - hwHalo[i + 1];
                float rx1 = cxArr[i + 1] + hwHalo[i + 1];
                bb.vertex(lx1, yArr[i + 1], 0.0f).color(r, g, b, 130).endVertex();
                bb.vertex(rx1, yArr[i + 1], 0.0f).color(r, g, b, 130).endVertex();
                bb.vertex(rx0, yArr[i], 0.0f).color(r, g, b, 130).endVertex();
                bb.vertex(lx0, yArr[i], 0.0f).color(r, g, b, 130).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawPortalRimBand(int slices, float[] yArr, float[] cxArr, float[] hwOut, float[] hwIn,
                                          int r, int g, int b, int a) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < slices; i++) {
                // Left jagged edge
                bb.vertex(cxArr[i + 1] - hwOut[i + 1], yArr[i + 1], 0.0f).color(r, g, b, a).endVertex();
                bb.vertex(cxArr[i + 1] - hwIn[i + 1], yArr[i + 1], 0.0f).color(r, g, b, a).endVertex();
                bb.vertex(cxArr[i] - hwIn[i], yArr[i], 0.0f).color(r, g, b, a).endVertex();
                bb.vertex(cxArr[i] - hwOut[i], yArr[i], 0.0f).color(r, g, b, a).endVertex();

                // Right jagged edge
                bb.vertex(cxArr[i + 1] + hwIn[i + 1], yArr[i + 1], 0.0f).color(r, g, b, a).endVertex();
                bb.vertex(cxArr[i + 1] + hwOut[i + 1], yArr[i + 1], 0.0f).color(r, g, b, a).endVertex();
                bb.vertex(cxArr[i] + hwOut[i], yArr[i], 0.0f).color(r, g, b, a).endVertex();
                bb.vertex(cxArr[i] + hwIn[i], yArr[i], 0.0f).color(r, g, b, a).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawPortalGroundOval(float cx, float cy, float rx, float ry, float time, boolean hitFlash) {
        int segs = 24;
        float rInX = rx * 0.82f;
        float rInY = ry * 0.82f;
        int r = hitFlash ? 255 : 105;
        int g = hitFlash ? 130 : 240;
        int b = 255;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                int pulseA = 140 + Math.round(55 * Mth.sin(time * 0.15f + i * 0.5f));
                bb.vertex(cx + c0 * rInX, cy + s0 * rInY, 0.0f).color(r, g, b, pulseA).endVertex();
                bb.vertex(cx + c0 * rx, cy + s0 * ry, 0.0f).color(r, g, b, pulseA).endVertex();
                bb.vertex(cx + c1 * rx, cy + s1 * ry, 0.0f).color(r, g, b, pulseA).endVertex();
                bb.vertex(cx + c1 * rInX, cy + s1 * rInY, 0.0f).color(r, g, b, pulseA).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawPortalOrbitingShards(float cx, float cy, float rx, float ry, float time, boolean hitFlash) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < 6; i++) {
                float angle = time * 0.08f + i * (Mth.TWO_PI / 6.0f);
                float sx = cx + Mth.cos(angle) * rx;
                float sy = cy + Mth.sin(angle * 0.7f + i) * ry;
                float sz = Math.max(4.5f, rx * 0.055f);
                int r = hitFlash ? 255 : (i % 2 == 0 ? 185 : 235);
                int g = hitFlash ? 160 : (i % 2 == 0 ? 120 : 250);
                int b = 255;
                bb.vertex(sx - sz, sy, 0.0f).color(r, g, b, 230).endVertex();
                bb.vertex(sx, sy + sz * 1.6f, 0.0f).color(r, g, b, 230).endVertex();
                bb.vertex(sx + sz, sy, 0.0f).color(r, g, b, 230).endVertex();
                bb.vertex(sx, sy - sz * 1.6f, 0.0f).color(r, g, b, 230).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawSolidFboRect(int texId, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {
        RenderSystem.disableBlend();
        drawFboSubQuad(texId, x0, y0, x1, y1, u0, v0, u1, v1);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
        );
        drawFboSubQuad(texId, x0, y0, x1, y1, u0, v0, u1, v1);
        drawFboSubQuad(texId, x0, y0, x1, y1, u0, v0, u1, v1);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawWindowCracks(float x0, float y0, float w, float h, int count) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < count; i++) {
                float cx = x0 + w * (0.20f + ((i * 37) % 60) / 100.0f);
                float cy = y0 + h * (0.22f + ((i * 53) % 56) / 100.0f);
                for (int branch = 0; branch < 5; branch++) {
                    double ang = (i * 1.1) + branch * 1.25;
                    float len = 22.0f + (branch % 2) * 18.0f;
                    float bx = cx + (float) Math.cos(ang) * len;
                    float by = cy + (float) Math.sin(ang) * len;
                    float nx = (float) -Math.sin(ang) * 1.5f;
                    float ny = (float) Math.cos(ang) * 1.5f;
                    bb.vertex(cx - nx, cy - ny, 0.0f).color(255, 255, 255, 220).endVertex();
                    bb.vertex(cx + nx, cy + ny, 0.0f).color(255, 255, 255, 220).endVertex();
                    bb.vertex(bx + nx * 0.3f, by + ny * 0.3f, 0.0f).color(110, 240, 255, 165).endVertex();
                    bb.vertex(bx - nx * 0.3f, by - ny * 0.3f, 0.0f).color(110, 240, 255, 165).endVertex();
                }
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void beginGuiLayer(Minecraft mc) {
        int guiW = mc.getWindow().getGuiScaledWidth();
        int guiH = mc.getWindow().getGuiScaledHeight();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0f, guiW, guiH, 0.0f, 1000.0f, 3000.0f), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        mv.translate(0.0f, 0.0f, -2000.0f);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void endGuiLayer(int width, int height) {
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0f, width, height, 0.0f, -1000.0f, 1000.0f), VertexSorting.ORTHOGRAPHIC_Z);
    }

    private static void drawJaggedSeam(float baseX, float yStart, float yEnd, long elapsed, boolean leftSide) {
        int segs = 16;
        float h = yEnd - yStart;
        float phase = elapsed * 0.008f;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < segs; i++) {
                float y0 = yStart + (i / (float) segs) * h;
                float y1 = yStart + ((i + 1) / (float) segs) * h;
                float j0 = Mth.sin(i * 2.1f + phase) * 9.0f;
                float j1 = Mth.sin((i + 1) * 2.1f + phase) * 9.0f;
                float x0 = baseX + j0;
                float x1 = baseX + j1;
                int r = leftSide ? 90 : 210;
                int g = leftSide ? 240 : 115;
                int b = 255;

                bb.vertex(x0 - 8, y1, 0.0f).color(r, g, b, 110).endVertex();
                bb.vertex(x0 + 8, y1, 0.0f).color(r, g, b, 110).endVertex();
                bb.vertex(x1 + 8, y0, 0.0f).color(r, g, b, 110).endVertex();
                bb.vertex(x1 - 8, y0, 0.0f).color(r, g, b, 110).endVertex();

                bb.vertex(x0 - 2.5f, y1, 0.0f).color(255, 255, 255, 250).endVertex();
                bb.vertex(x0 + 2.5f, y1, 0.0f).color(255, 255, 255, 250).endVertex();
                bb.vertex(x1 + 2.5f, y0, 0.0f).color(255, 255, 255, 250).endVertex();
                bb.vertex(x1 - 2.5f, y0, 0.0f).color(255, 255, 255, 250).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawFboSubQuad(int texId, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texId);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            bb.vertex(x0, y1, 0.0f).uv(u0, v1).endVertex();
            bb.vertex(x1, y1, 0.0f).uv(u1, v1).endVertex();
            bb.vertex(x1, y0, 0.0f).uv(u1, v0).endVertex();
            bb.vertex(x0, y0, 0.0f).uv(u0, v0).endVertex();
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }

    private static void drawColorRect(float x0, float y0, float x1, float y1, int r, int g, int b, int a) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            bb.vertex(x0, y1, 0.0f).color(r, g, b, a).endVertex();
            bb.vertex(x1, y1, 0.0f).color(r, g, b, a).endVertex();
            bb.vertex(x1, y0, 0.0f).color(r, g, b, a).endVertex();
            bb.vertex(x0, y0, 0.0f).color(r, g, b, a).endVertex();
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
        }
    }
}

package com.abovethememe.client.shader;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.vfx.CalligraphyWaterVfx;
import com.abovethememe.core.authorbrush.AbyssalOceanManager;
import com.abovethememe.network.WaterDimensionTransitionPacket;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;

/**
 * Full-screen FBO post-processing pass for 「水」(WATER) seamless underwater dimension shift.
 * Holds a live GPU framebuffer snapshot across cross-dimension chunk reload while running
 * an animated waterline, spectral absorption and one refracted front between worlds.
 */
public final class OceanSubmergePostPass {

    private enum Phase {
        IDLE,
        PLUNGING,
        HOLDING_SNAPSHOT,
        REVEALING_OCEAN,
        HOLDING_RETURN_SNAPSHOT,
        REVEALING_RETURN
    }

    private static final long CLOCK_ORIGIN = System.nanoTime();
    private static Phase phase = Phase.IDLE;
    private static long phaseStartMs = 0L;
    private static boolean snapshotCaptured = false;
    private static boolean serverReady;
    private static int readyFrames;

    @Nullable
    private static TextureTarget snapshotFbo = null;

    private OceanSubmergePostPass() {
    }

    public static void handlePacket(WaterDimensionTransitionPacket msg) {
        long now = System.currentTimeMillis();
        switch (msg.state()) {
            case WaterDimensionTransitionPacket.STATE_BEGIN_PLUNGE -> {
                phase = Phase.PLUNGING;
                phaseStartMs = now;
                snapshotCaptured = false;
                serverReady = false;
                readyFrames = 0;
            }
            case WaterDimensionTransitionPacket.STATE_DIM_READY -> {
                if (phase == Phase.PLUNGING || phase == Phase.HOLDING_SNAPSHOT) {
                    serverReady = true;
                }
            }
            case WaterDimensionTransitionPacket.STATE_BEGIN_RETURN -> {
                phase = Phase.HOLDING_RETURN_SNAPSHOT;
                phaseStartMs = now;
                snapshotCaptured = false;
                serverReady = false;
                readyFrames = 0;
            }
            case WaterDimensionTransitionPacket.STATE_RETURN_READY -> {
                if (phase == Phase.HOLDING_RETURN_SNAPSHOT) serverReady = true;
            }
            default -> clear();
        }
    }

    public static void clear() {
        phase = Phase.IDLE;
        snapshotCaptured = false;
        TextureTarget toFree = snapshotFbo;
        snapshotFbo = null;
        if (toFree != null) {
            RenderSystem.recordRenderCall(toFree::destroyBuffers);
        }
    }

    public static boolean shouldSuppressLoadingScreen() {
        // Do not suppress unrelated loading screens just because the old level is still the ocean.
        return phase != Phase.IDLE && System.currentTimeMillis() - phaseStartMs < 5500L;
    }

    public static boolean isInAbyssalDimension(Minecraft mc) {
        return mc.level != null && mc.level.dimension().equals(AbyssalOceanManager.ABYSSAL_OCEAN_KEY);
    }

    public static boolean isActive() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (phase != Phase.IDLE) {
            long elapsed = now - phaseStartMs;
            if (elapsed > 5500L || (phase == Phase.REVEALING_OCEAN && elapsed >= 900L)
                    || (phase == Phase.REVEALING_RETURN && elapsed >= 850L)) {
                clear();
            }
        }
        if (phase != Phase.IDLE) {
            return true;
        }
        if (isInAbyssalDimension(mc)) {
            return true;
        }
        if (!CalligraphyWaterVfx.isEmpty() && mc.player != null) {
            return CalligraphyWaterVfx.computeSubmersion(mc.gameRenderer.getMainCamera().getPosition(), now) > 0.02f;
        }
        return false;
    }

    public static void render(RenderTarget target, int width, int height) {
        if (target == null || width <= 0 || height <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        float sec = (System.nanoTime() - CLOCK_ORIGIN) * 1.e-9f;
        long elapsed = Math.max(0, now - phaseStartMs);
        boolean ocean = isInAbyssalDimension(mc);
        if (phase == Phase.PLUNGING) {
            // Save one early frame for a slow renderer, then refresh just before the transfer.
            if (!ocean && (!snapshotCaptured || elapsed >= 320)) {
                snapshotCaptured = captureSnapshotFbo(target, width, height) || snapshotCaptured;
            }
            if (elapsed >= 320 || ocean) phase = Phase.HOLDING_SNAPSHOT;
        } else if (phase == Phase.HOLDING_RETURN_SNAPSHOT && !snapshotCaptured && ocean) {
            snapshotCaptured = captureSnapshotFbo(target, width, height);
        }
        // A packet alone says nothing about local chunk upload. Keep the last view moving
        // under the surface until the destination is actually present on the client.
        boolean entering = phase == Phase.HOLDING_SNAPSHOT;
        if (serverReady && (entering || phase == Phase.HOLDING_RETURN_SNAPSHOT)) {
            boolean loaded = ocean == entering && mc.level != null && mc.player != null
                    && mc.player.level() == mc.level && mc.level.hasChunkAt(mc.player.blockPosition());
            readyFrames = loaded ? readyFrames + 1 : 0;
            if (readyFrames >= 2 && (!entering || elapsed >= 455)) {
                phase = entering ? Phase.REVEALING_OCEAN : Phase.REVEALING_RETURN;
                phaseStartMs = now;
                elapsed = 0;
            }
        }

        float water = 1, turbulence = 0, previous = 0;
        switch (phase) {
            case PLUNGING, HOLDING_SNAPSHOT -> {
                water = ramp(elapsed, 0, 455);
                turbulence = ramp(elapsed, 0, 380);
                previous = phase == Phase.HOLDING_SNAPSHOT ? 1 : 0;
            }
            case REVEALING_OCEAN -> {
                previous = 1 - ramp(elapsed, 18, 615);
                turbulence = 1 - ramp(elapsed, 140, 900);
            }
            case HOLDING_RETURN_SNAPSHOT -> {
                previous = 1;
                turbulence = ramp(elapsed, 0, 190);
            }
            case REVEALING_RETURN -> {
                previous = 1 - ramp(elapsed, 0, 415);
                water = 1 - ramp(elapsed, 285, 850);
                turbulence = 1 - ramp(elapsed, 0, 700);
            }
            case IDLE -> {
                if (!ocean) {
                    water = CalligraphyWaterVfx.computeSubmersion(mc.gameRenderer.getMainCamera().getPosition(), now);
                }
            }
        }
        if (!snapshotCaptured || snapshotFbo == null) previous = 0;
        int liveTex = target.getColorTextureId();
        int previousTex = previous > 0 ? snapshotFbo.getColorTextureId() : liveTex;
        float waterLevel = Mth.lerp(water, -.105f, 1.105f);
        float refract = .0065f + .023f * turbulence;
        float chrom = .0004f + .0015f * turbulence;
        float caustic = .38f + .34f * turbulence;
        int saved0 = RenderSystem.getShaderTexture(0), saved1 = RenderSystem.getShaderTexture(1);

        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GlStateManager._viewport(0, 0, width, height);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0f, width, height, 0.0f, -1000.0f, 1000.0f), VertexSorting.ORTHOGRAPHIC_Z);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        BufferBuilder bb = null;
        try {
            mv.identity();
            RenderSystem.applyModelViewMatrix();

            ShaderInstance shader = ModShaders.oceanSubmergePost;
            if (shader != null) {
                shader.safeGetUniform("Time").set(sec);
                shader.safeGetUniform("SubmergeProgress").set(water);
                shader.safeGetUniform("PreviousWeight").set(previous);
                shader.safeGetUniform("Rising").set(phase == Phase.REVEALING_RETURN ? 1f : 0f);
                shader.safeGetUniform("Turbulence").set(turbulence);
                shader.safeGetUniform("WaterLevel").set(waterLevel);
                shader.safeGetUniform("RefractionStrength").set(refract);
                shader.safeGetUniform("ChromaticStrength").set(chrom);
                shader.safeGetUniform("CausticIntensity").set(caustic);
                shader.safeGetUniform("Resolution").set((float) width, (float) height);
                RenderSystem.setShader(() -> shader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexShader);
            }

            RenderSystem.setShaderTexture(0, shader == null && previous > .5f ? previousTex : liveTex);
            RenderSystem.setShaderTexture(1, previousTex);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            Meshes.vertex(bb, 0.0f, height, 0.0f).setUv(0.0f, 0.0f);
            Meshes.vertex(bb, width, height, 0.0f).setUv(1.0f, 0.0f);
            Meshes.vertex(bb, width, 0.0f, 0.0f).setUv(1.0f, 1.0f);
            Meshes.vertex(bb, 0.0f, 0.0f, 0.0f).setUv(0.0f, 1.0f);
            BufferUploader.drawWithShader(Meshes.end(bb));
        } finally {
            if (Meshes.building(bb)) {
                Meshes.abort();
            }
            RenderSystem.setShaderTexture(0, saved0);
            RenderSystem.setShaderTexture(1, saved1);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    private static float ramp(long elapsed, int start, int end) {
        float t = Mth.clamp((elapsed - start) / (float) (end - start), 0, 1);
        return t*t*(3 - 2*t);
    }

    private static boolean captureSnapshotFbo(RenderTarget target, int width, int height) {
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        try {
            if (snapshotFbo == null || snapshotFbo.width != w || snapshotFbo.height != h) {
                if (snapshotFbo != null) {
                    snapshotFbo.destroyBuffers();
                    snapshotFbo = null;
                }
                snapshotFbo = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, snapshotFbo.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, Math.max(1, target.width), Math.max(1, target.height),
                    0, 0, snapshotFbo.width, snapshotFbo.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }
}

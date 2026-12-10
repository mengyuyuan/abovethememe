package com.abovethememe.client.shader;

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
 * wave refraction, RGB chromatic dispersion, moving Voronoi caustics, and frothy waterline meniscus.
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

    private static Phase phase = Phase.IDLE;
    private static long phaseStartMs = 0L;
    private static boolean snapshotCaptured = false;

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
            }
            case WaterDimensionTransitionPacket.STATE_DIM_READY -> {
                if (phase == Phase.PLUNGING || phase == Phase.HOLDING_SNAPSHOT) {
                    phase = Phase.REVEALING_OCEAN;
                    phaseStartMs = now;
                }
            }
            case WaterDimensionTransitionPacket.STATE_BEGIN_RETURN -> {
                phase = Phase.HOLDING_RETURN_SNAPSHOT;
                phaseStartMs = now;
                snapshotCaptured = false;
            }
            case WaterDimensionTransitionPacket.STATE_RETURN_READY -> {
                if (phase == Phase.HOLDING_RETURN_SNAPSHOT || phase == Phase.PLUNGING || phase == Phase.HOLDING_SNAPSHOT) {
                    phase = Phase.REVEALING_RETURN;
                    phaseStartMs = now;
                }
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
        if (phase != Phase.IDLE && (System.currentTimeMillis() - phaseStartMs) < 6500L) {
            return true;
        }
        return isInAbyssalDimension(Minecraft.getInstance());
    }

    public static boolean isInAbyssalDimension(Minecraft mc) {
        return mc.level != null && mc.level.dimension().equals(AbyssalOceanManager.ABYSSAL_OCEAN_KEY);
    }

    public static boolean isActive() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (phase != Phase.IDLE) {
            long elapsed = now - phaseStartMs;
            if ((phase == Phase.HOLDING_SNAPSHOT || phase == Phase.HOLDING_RETURN_SNAPSHOT) && elapsed > 5500L) {
                clear();
                return isInAbyssalDimension(mc) || !CalligraphyWaterVfx.isEmpty();
            }
            if (phase == Phase.REVEALING_OCEAN && elapsed > 900L) {
                phase = Phase.IDLE;
                releaseSnapshotOnRenderThread();
            } else if (phase == Phase.REVEALING_RETURN && elapsed > 850L) {
                clear();
                return !CalligraphyWaterVfx.isEmpty() && mc.player != null
                        && CalligraphyWaterVfx.computeSubmersion(mc.gameRenderer.getMainCamera().getPosition(), now) > 0.02f;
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
        float sec = (now % 120000L) * 0.001f;

        if ((phase == Phase.PLUNGING && (now - phaseStartMs) >= 340L)
                || (phase == Phase.HOLDING_RETURN_SNAPSHOT && !snapshotCaptured)) {
            captureSnapshotFbo(target, width, height);
            snapshotCaptured = true;
            if (phase == Phase.PLUNGING) {
                phase = Phase.HOLDING_SNAPSHOT;
            }
        }

        int sourceTexId = target.getColorTextureId();
        if ((phase == Phase.HOLDING_SNAPSHOT || phase == Phase.HOLDING_RETURN_SNAPSHOT)
                && snapshotCaptured && snapshotFbo != null) {
            sourceTexId = snapshotFbo.getColorTextureId();
        }

        float waterLevel = 1.25f;
        float submerge = 1.0f;
        float refract = 0.018f;
        float chrom = 0.005f;
        float caustic = 0.48f;

        if (phase == Phase.PLUNGING) {
            float p = Mth.clamp((now - phaseStartMs) / 480.0f, 0.0f, 1.0f);
            float ease = p * p * (3.0f - 2.0f * p);
            waterLevel = Mth.lerp(ease, -0.05f, 1.25f);
            submerge = ease;
            refract = Mth.lerp(ease, 0.012f, 0.038f);
            chrom = Mth.lerp(ease, 0.004f, 0.014f);
            caustic = 0.72f;
        } else if (phase == Phase.HOLDING_SNAPSHOT || phase == Phase.HOLDING_RETURN_SNAPSHOT) {
            waterLevel = 1.25f;
            submerge = 1.0f;
            refract = 0.042f;
            chrom = 0.014f;
            caustic = 0.85f;
        } else if (phase == Phase.REVEALING_OCEAN) {
            float p = Mth.clamp((now - phaseStartMs) / 900.0f, 0.0f, 1.0f);
            waterLevel = 1.25f;
            submerge = Mth.lerp(p, 1.0f, 0.65f);
            refract = Mth.lerp(p, 0.036f, 0.016f);
            chrom = Mth.lerp(p, 0.012f, 0.004f);
            caustic = Mth.lerp(p, 0.82f, 0.50f);
        } else if (phase == Phase.REVEALING_RETURN) {
            float p = Mth.clamp((now - phaseStartMs) / 850.0f, 0.0f, 1.0f);
            float ease = p * p * (3.0f - 2.0f * p);
            waterLevel = Mth.lerp(ease, 1.25f, -0.08f);
            submerge = 1.0f - ease;
            refract = 0.028f * (1.0f - ease);
            chrom = 0.010f * (1.0f - ease);
            caustic = 0.65f * (1.0f - ease);
        } else if (!isInAbyssalDimension(mc) && !CalligraphyWaterVfx.isEmpty()) {
            float localSub = CalligraphyWaterVfx.computeSubmersion(mc.gameRenderer.getMainCamera().getPosition(), now);
            submerge = localSub;
            refract = 0.016f * localSub;
            chrom = 0.0045f * localSub;
            caustic = 0.45f * localSub;
        }

        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GlStateManager._viewport(0, 0, width, height);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0f, width, height, 0.0f, -1000.0f, 1000.0f), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            mv.setIdentity();
            RenderSystem.applyModelViewMatrix();

            ShaderInstance shader = ModShaders.oceanSubmergePost;
            if (shader != null) {
                shader.safeGetUniform("Time").set(sec);
                shader.safeGetUniform("SubmergeProgress").set(submerge);
                shader.safeGetUniform("WaterLevel").set(waterLevel);
                shader.safeGetUniform("RefractionStrength").set(refract);
                shader.safeGetUniform("ChromaticStrength").set(chrom);
                shader.safeGetUniform("CausticIntensity").set(caustic);
                shader.safeGetUniform("Resolution").set((float) width, (float) height);
                RenderSystem.setShader(() -> shader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexShader);
            }

            RenderSystem.setShaderTexture(0, sourceTexId);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            bb.vertex(0.0f, height, 0.0f).uv(0.0f, 0.0f).endVertex();
            bb.vertex(width, height, 0.0f).uv(1.0f, 0.0f).endVertex();
            bb.vertex(width, 0.0f, 0.0f).uv(1.0f, 1.0f).endVertex();
            bb.vertex(0.0f, 0.0f, 0.0f).uv(0.0f, 1.0f).endVertex();
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    private static void captureSnapshotFbo(RenderTarget target, int width, int height) {
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        try {
            if (snapshotFbo == null || snapshotFbo.width != w || snapshotFbo.height != h) {
                if (snapshotFbo != null) {
                    snapshotFbo.destroyBuffers();
                }
                snapshotFbo = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, snapshotFbo.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, Math.max(1, target.width), Math.max(1, target.height),
                    0, 0, snapshotFbo.width, snapshotFbo.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        } catch (Throwable ignored) {
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    private static void releaseSnapshotOnRenderThread() {
        if (snapshotFbo != null) {
            snapshotFbo.destroyBuffers();
            snapshotFbo = null;
        }
    }
}

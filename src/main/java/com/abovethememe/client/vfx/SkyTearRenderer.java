package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class SkyTearRenderer {
    private static final class ActiveTear {
        final double x, y, z;
        final boolean sunMode;
        int remainingTicks;
        final int maxTicks;

        ActiveTear(double x, double y, double z, boolean sunMode, int durationTicks) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.sunMode = sunMode;
            this.remainingTicks = durationTicks;
            this.maxTicks = Math.max(1, durationTicks);
        }
    }

    private static final List<ActiveTear> TEARS = new CopyOnWriteArrayList<>();

    private SkyTearRenderer() {
    }

    public static void addTear(double x, double y, double z, boolean sunMode, int durationTicks) {
        addTear(x, y, z, sunMode, durationTicks, "");
    }

    public static void addTear(double x, double y, double z, boolean sunMode, int durationTicks, String dimId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && dimId != null && !dimId.isEmpty()
                && !mc.level.dimension().location().toString().equals(dimId)) {
            return;
        }
        TEARS.add(new ActiveTear(x, y, z, sunMode, durationTicks));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || TEARS.isEmpty()) {
            return;
        }
        TEARS.removeIf(t -> --t.remainingTicks <= 0);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || TEARS.isEmpty()) {
            return;
        }
        if (DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        float time = (System.currentTimeMillis() % 60000L) * 0.002f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        net.minecraft.client.renderer.ShaderInstance slashShader = com.abovethememe.client.shader.ModShaders.conceptSpaceSlash;
        boolean useCustom = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(slashShader);
        boolean shaderPackActive = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
        if (useCustom) {
            slashShader.safeGetUniform("Time").set(time * 2.5f);
            slashShader.safeGetUniform("SlashProgress").set(0.15f);
            slashShader.safeGetUniform("SlashMode").set(0.0f);
            RenderSystem.setShader(() -> slashShader);
        } else if (shaderPackActive) {
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }

        try {
            for (ActiveTear tear : TEARS) {
                float lifeFade = Mth.clamp(tear.remainingTicks / 40.0f, 0.0f, 1.0f);
                float openEase = Mth.clamp((tear.maxTicks - tear.remainingTicks) / 14.0f, 0.1f, 1.0f);
                double skyY = tear.y + 24.0;

                pose.pushPose();
                BufferBuilder bb = Tesselator.getInstance().getBuilder();
                try {
                    pose.translate(tear.x - camPos.x, skyY - camPos.y, tear.z - camPos.z);
                    Matrix4f mat = pose.last().pose();

                    boolean useUvFormat = useCustom || shaderPackActive;
                    bb.begin(VertexFormat.Mode.QUADS, useUvFormat ? DefaultVertexFormat.POSITION_COLOR_TEX : DefaultVertexFormat.POSITION_COLOR);

                    int segs = 14;
                    float halfLen = 18.0f * openEase;
                    float maxHalfW = 3.8f * openEase;

                    int coreR = tear.sunMode ? 255 : 22;
                    int coreG = tear.sunMode ? 245 : 8;
                    int coreB = tear.sunMode ? 185 : 54;
                    int rimR = tear.sunMode ? 255 : 155;
                    int rimG = tear.sunMode ? 210 : 120;
                    int rimB = tear.sunMode ? 75 : 255;

                    for (int i = 0; i < segs; i++) {
                        float u0 = i / (float) segs;
                        float u1 = (i + 1) / (float) segs;
                        float s0 = Mth.sin(u0 * Mth.PI);
                        float s1 = Mth.sin(u1 * Mth.PI);

                        float x0 = Mth.lerp(u0, -halfLen, halfLen);
                        float x1 = Mth.lerp(u1, -halfLen, halfLen);
                        float jag0 = Mth.sin(i * 2.4f + time) * 1.1f * s0;
                        float jag1 = Mth.sin((i + 1) * 2.4f + time) * 1.1f * s1;

                        float w0 = maxHalfW * s0;
                        float w1 = maxHalfW * s1;
                        int aRim = Math.round(lifeFade * 215.0f);
                        int aCore = Math.round(lifeFade * 245.0f);

                        // Outer glowing sky tear rim
                        emitHorizQuadUv(bb, mat,
                                x0, 0.0f, jag0 - w0 - 0.8f,
                                x0, 0.0f, jag0 + w0 + 0.8f,
                                x1, 0.0f, jag1 + w1 + 0.8f,
                                x1, 0.0f, jag1 - w1 - 0.8f,
                                rimR, rimG, rimB, aRim, u0, u1, useUvFormat);

                        // Inner sky tear window (radiant sun gold OR deep starry void)
                        emitHorizQuadUv(bb, mat,
                                x0, -0.05f, jag0 - w0,
                                x0, -0.05f, jag0 + w0,
                                x1, -0.05f, jag1 + w1,
                                x1, -0.05f, jag1 - w1,
                                coreR, coreG, coreB, aCore, u0, u1, useUvFormat);
                    }

                    // Downward light / nightfall curtain pillar beneath the tear
                    int beamR = tear.sunMode ? 255 : 120;
                    int beamG = tear.sunMode ? 236 : 85;
                    int beamB = tear.sunMode ? 130 : 255;
                    int beamA = Math.round(lifeFade * 85.0f);
                    float bw = 4.5f * openEase;
                    float dropH = -24.0f;
                    emitTearVert(bb, mat, -bw, 0.0f, 0.0f, beamR, beamG, beamB, beamA, 0.0f, 0.0f, useUvFormat);
                    emitTearVert(bb, mat, bw, 0.0f, 0.0f, beamR, beamG, beamB, beamA, 0.0f, 1.0f, useUvFormat);
                    emitTearVert(bb, mat, bw, dropH, 0.0f, beamR, beamG, beamB, 0, 1.0f, 1.0f, useUvFormat);
                    emitTearVert(bb, mat, -bw, dropH, 0.0f, beamR, beamG, beamB, 0, 1.0f, 0.0f, useUvFormat);

                    emitTearVert(bb, mat, 0.0f, 0.0f, -bw, beamR, beamG, beamB, beamA, 0.0f, 0.0f, useUvFormat);
                    emitTearVert(bb, mat, 0.0f, 0.0f, bw, beamR, beamG, beamB, beamA, 0.0f, 1.0f, useUvFormat);
                    emitTearVert(bb, mat, 0.0f, dropH, bw, beamR, beamG, beamB, 0, 1.0f, 1.0f, useUvFormat);
                    emitTearVert(bb, mat, 0.0f, dropH, -bw, beamR, beamG, beamB, 0, 1.0f, 0.0f, useUvFormat);

                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            bb.end(), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
                } finally {
                    if (bb.building()) {
                        bb.discard();
                    }
                    pose.popPose();
                }
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    @SubscribeEvent
    public static void onClientLevelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide) {
            TEARS.clear();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TEARS.clear();
    }

    private static void emitHorizQuadUv(BufferBuilder bb, Matrix4f mat,
                                        float x0, float y0, float z0,
                                        float x1, float y1, float z1,
                                        float x2, float y2, float z2,
                                        float x3, float y3, float z3,
                                        int r, int g, int b, int a,
                                        float u0, float u1, boolean withUv) {
        emitTearVert(bb, mat, x0, y0, z0, r, g, b, a, u0, 0.0f, withUv);
        emitTearVert(bb, mat, x1, y1, z1, r, g, b, a, u0, 1.0f, withUv);
        emitTearVert(bb, mat, x2, y2, z2, r, g, b, a, u1, 1.0f, withUv);
        emitTearVert(bb, mat, x3, y3, z3, r, g, b, a, u1, 0.0f, withUv);
    }

    private static void emitTearVert(BufferBuilder bb, Matrix4f mat,
                                     float x, float y, float z,
                                     int r, int g, int b, int a,
                                     float u, float v, boolean withUv) {
        if (withUv) {
            bb.vertex(mat, x, y, z).color(r, g, b, a).uv(u, v).endVertex();
        } else {
            bb.vertex(mat, x, y, z).color(r, g, b, a).endVertex();
        }
    }
}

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
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        try {
            for (ActiveTear tear : TEARS) {
                float lifeFade = Mth.clamp(tear.remainingTicks / 40.0f, 0.0f, 1.0f);
                float openEase = Mth.clamp((tear.maxTicks - tear.remainingTicks) / 14.0f, 0.1f, 1.0f);
                double skyY = tear.y + 24.0;

                pose.pushPose();
                try {
                    pose.translate(tear.x - camPos.x, skyY - camPos.y, tear.z - camPos.z);
                    Matrix4f mat = pose.last().pose();

                    BufferBuilder bb = Tesselator.getInstance().getBuilder();
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                    int segs = 14;
                    float halfLen = 16.0f * openEase;
                    float maxHalfW = 3.2f * openEase;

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
                        emitHorizQuad(bb, mat,
                                x0, 0.0f, jag0 - w0 - 0.8f,
                                x0, 0.0f, jag0 + w0 + 0.8f,
                                x1, 0.0f, jag1 + w1 + 0.8f,
                                x1, 0.0f, jag1 - w1 - 0.8f,
                                rimR, rimG, rimB, aRim);

                        // Inner sky tear window (radiant sun gold OR deep starry void)
                        emitHorizQuad(bb, mat,
                                x0, -0.05f, jag0 - w0,
                                x0, -0.05f, jag0 + w0,
                                x1, -0.05f, jag1 + w1,
                                x1, -0.05f, jag1 - w1,
                                coreR, coreG, coreB, aCore);
                    }

                    // Downward light / nightfall curtain pillar beneath the tear
                    int beamR = tear.sunMode ? 255 : 120;
                    int beamG = tear.sunMode ? 236 : 85;
                    int beamB = tear.sunMode ? 130 : 255;
                    int beamA = Math.round(lifeFade * 72.0f);
                    float bw = 4.5f * openEase;
                    float dropH = -24.0f;
                    bb.vertex(mat, -bw, 0.0f, 0.0f).color(beamR, beamG, beamB, beamA).endVertex();
                    bb.vertex(mat, bw, 0.0f, 0.0f).color(beamR, beamG, beamB, beamA).endVertex();
                    bb.vertex(mat, bw, dropH, 0.0f).color(beamR, beamG, beamB, 0).endVertex();
                    bb.vertex(mat, -bw, dropH, 0.0f).color(beamR, beamG, beamB, 0).endVertex();

                    bb.vertex(mat, 0.0f, 0.0f, -bw).color(beamR, beamG, beamB, beamA).endVertex();
                    bb.vertex(mat, 0.0f, 0.0f, bw).color(beamR, beamG, beamB, beamA).endVertex();
                    bb.vertex(mat, 0.0f, dropH, bw).color(beamR, beamG, beamB, 0).endVertex();
                    bb.vertex(mat, 0.0f, dropH, -bw).color(beamR, beamG, beamB, 0).endVertex();

                    BufferUploader.drawWithShader(bb.end());
                } finally {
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
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TEARS.clear();
    }

    private static void emitHorizQuad(BufferBuilder bb, Matrix4f mat,
                                      float x0, float y0, float z0,
                                      float x1, float y1, float z1,
                                      float x2, float y2, float z2,
                                      float x3, float y3, float z3,
                                      int r, int g, int b, int a) {
        bb.vertex(mat, x0, y0, z0).color(r, g, b, a).endVertex();
        bb.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        bb.vertex(mat, x2, y2, z2).color(r, g, b, a).endVertex();
        bb.vertex(mat, x3, y3, z3).color(r, g, b, a).endVertex();
    }
}

package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.client.shader.OceanSubmergePostPass;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Swallowing current, submerged terrain, refracted light and suspended marine snow. */
public final class CalligraphyWaterVfx {

    private record WaterDomainVfx(int targetEntityId, double x, double y, double z, float radius, float height,
                                  long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final List<WaterDomainVfx> DOMAINS = new CopyOnWriteArrayList<>();

    private CalligraphyWaterVfx() {
    }

    public static void addDomain(int targetEntityId, double x, double y, double z,
                                 float radius, float height, long seed, long durMs) {
        DOMAINS.add(new WaterDomainVfx(targetEntityId, x, y, z, radius, height, seed, System.currentTimeMillis(), durMs));
        AuthorCalligraphyRenderer.addCameraShake(x, y, z, 3.8f, 1250L);
    }

    public static boolean isEmpty() {
        return DOMAINS.isEmpty();
    }

    public static void clearAll() {
        DOMAINS.clear();
    }

    public static void prune(long now) {
        DOMAINS.removeIf(d -> d.isExpired(now));
    }

    public static void applyAbyssalCrushTransform(LivingEntity living, PoseStack poseStack) {
        if (living == null || DOMAINS.isEmpty()) {
            return;
        }
        int id = living.getId();
        long now = System.currentTimeMillis();
        for (WaterDomainVfx wd : DOMAINS) {
            if (wd.targetEntityId == id && !wd.isExpired(now)) {
                long elapsed = now - wd.startMs;
                if (elapsed <= 800L) {
                    float sink = smoothstep(0.05f, 1.0f, elapsed / 750.0f);
                    poseStack.translate(0.0f, sink * 2.25f, 0.0f);
                    poseStack.mulPose(Axis.YP.rotationDegrees(sink * 520.0f));
                    float squish = 1.0f - sink * 0.25f;
                    poseStack.scale(squish, 1.0f + sink * 0.20f, squish);
                } else {
                    float c = Mth.clamp((elapsed - 800L) / 900.0f, 0.0f, 1.0f);
                    float jitter = Mth.sin((now % 10000L) * 0.048f) * 0.032f * c;
                    poseStack.translate(jitter, 0.0f, -jitter * 0.8f);
                    poseStack.scale(1.0f + c * 0.14f, 1.0f - c * 0.24f, 1.0f + c * 0.14f);
                }
                return;
            }
        }
    }

    public static float computeSubmersion(Vec3 camPos, long now) {
        Minecraft mc = Minecraft.getInstance();
        if (OceanSubmergePostPass.isInAbyssalDimension(mc)) {
            return 1.0f;
        }
        // Caster outside abyssal_ocean never gets submerged unless standing directly inside the 5-block chasm throat
        float best = 0.0f;
        for (WaterDomainVfx wd : DOMAINS) {
            if (wd.isExpired(now)) continue;
            float t = Mth.clamp((now - wd.startMs) / (float) wd.durationMs, 0.0f, 1.0f);
            float env = smoothstep(0.0f, 0.08f, t) * smoothstep(1.0f, 0.80f, t);
            double dx = camPos.x - wd.x;
            double dz = camPos.z - wd.z;
            double hDist = Math.sqrt(dx * dx + dz * dz);
            if (hDist < 5.0 && camPos.y >= wd.y - 3.0 && camPos.y <= wd.y + 4.0) {
                float throat = (1.0f - smoothstep(2.1f, 5.0f, (float) hDist)) * smoothstep(0f, 0.13f, t);
                best = Math.max(best, env * throat);
            }
        }
        return best;
    }

    public static void applyFogColor(ViewportEvent.ComputeFogColor event, Vec3 camPos, long now) {
        float sub = computeSubmersion(camPos, now);
        if (sub <= 0.01f) return;
        event.setRed(Mth.lerp(sub, event.getRed(), 0.004f));
        event.setGreen(Mth.lerp(sub, event.getGreen(), 0.022f));
        event.setBlue(Mth.lerp(sub, event.getBlue(), 0.048f));
    }

    public static void applyRenderFog(ViewportEvent.RenderFog event, Vec3 camPos, long now) {
        float sub = computeSubmersion(camPos, now);
        if (sub <= 0.02f) return;
        event.setNearPlaneDistance(Mth.lerp(sub, event.getNearPlaneDistance(), -2.0f));
        event.setFarPlaneDistance(Mth.lerp(sub, event.getFarPlaneDistance(), 38.0f));
        event.setCanceled(true);
    }

    public static void applyCameraAngles(ViewportEvent.ComputeCameraAngles event, Vec3 camPos, long now) {
        float sub = computeSubmersion(camPos, now);
        if (sub <= 0.02f) return;
        float sec = (now % 120000L) * 0.001f;
        event.setRoll(event.getRoll() + Mth.sin(sec * 1.15f) * 1.85f * sub);
        event.setPitch(event.getPitch() + Mth.cos(sec * 0.90f + 0.6f) * 0.95f * sub);
    }

    public static void applyFov(ViewportEvent.ComputeFov event, Vec3 camPos, long now) {
        float sub = computeSubmersion(camPos, now);
        if (sub <= 0.02f) return;
        event.setFOV(event.getFOV() - 5.5 * sub);
    }

    public static void renderScreenOverlay(Minecraft mc, GuiGraphics g, int sw, int sh, Vec3 camPos, long now) {
        float sub = computeSubmersion(camPos, now);
        if (sub <= 0.01f) return;
        g.fillGradient(0, 0, sw, sh / 5, Math.round(sub * 42.0f) << 24 | 0x01060D, 0x00000000);
        g.fillGradient(0, sh - sh / 4, sw, sh, 0x00000000, Math.round(sub * 105.0f) << 24 | 0x01060D);
    }

    public static void renderSkyStage(Minecraft mc, PoseStack pose, Vec3 camPos, long now) {
        if (mc.level == null) return;
        float sub = computeSubmersion(camPos, now);
        if (sub > 0.02f) {
            RenderSystem.enableBlend();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            try {
                renderOceanSkyDome(pose, sub);
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
            }
        }
    }

    // Fixed world coordinates keep nearby ridges and fronds stationary while
    // the observer sinks. The flat ocean's sand lies at y=8 below 64 m of water.
    public static void renderSolidDomainStage(Minecraft mc, RenderLevelStageEvent event,
                                              PoseStack pose, Vec3 camPos, long now) {
        if (!OceanSubmergePostPass.isInAbyssalDimension(mc)) return;
        int originX = Mth.floor(camPos.x / 3) * 3;
        int originZ = Mth.floor(camPos.z / 3) * 3;
        float sec = (now % 120000L) * .001f;
        BufferBuilder bb = null;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        pose.pushPose();
        try {
            pose.translate(originX - camPos.x, -camPos.y, originZ - camPos.z);
            Matrix4f m = pose.last().pose();
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int span = 22;
            float[] previous = new float[span + 1];
            for (int j = 0; j <= span; j++) {
                int z = 3 * (j - span / 2);
                float left = 0, upperLeft = 0;
                for (int i = 0; i <= span; i++) {
                    int x = 3 * (i - span / 2);
                    int wx = originX + x, wz = originZ + z;
                    float top = previous[i], y = seabed(wx, wz);
                    if (i > 0 && j > 0) {
                        ridgeVertex(bb, m, x - 3, upperLeft, z - 3, wx - 3, wz - 3, sec);
                        ridgeVertex(bb, m, x - 3, left, z, wx - 3, wz, sec);
                        ridgeVertex(bb, m, x, y, z, wx, wz, sec);
                        ridgeVertex(bb, m, x, top, z - 3, wx, wz - 3, sec);
                        if (i < span && j < span && Math.floorMod(wx * 41 + wz * 67, 13) < 2)
                            frond(bb, m, x, y, z, wx, wz, sec);
                    }
                    upperLeft = top;
                    left = y;
                    previous[i] = y;
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb),
                    com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SOLID);
        } finally {
            pose.popPose();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static float seabed(double x, double z) {
        double bed = Math.sin(.157*x + 1.35*Math.cos(.084*z)) + Math.sin(.117*z - .031*x)
                + .4*Math.sin(.41*x + .37*z) + .19*Math.cos(.66*x-.42*z);
        return 8.1f + (float) Math.pow(Math.max(0, 1.56+bed), 1.73);
    }

    private static void ridgeVertex(BufferBuilder b, Matrix4f m, float x, float y, float z,
                                    int wx, int wz, float sec) {
        double shafts = Math.sin(.56*wx + .47*wz + sec) * Math.cos(.42*wz - sec*.84);
        float light = (float) ((.27 + (y-8)*.04) * (1 + .35*shafts));
        Meshes.vertex(b, m, x, y, z).setColor(4, (int)(37*light), (int)(53*light), 255);
    }

    private static void frond(BufferBuilder b, Matrix4f m, float x, float y, float z,
                              int wx, int wz, float sec) {
        float phase = (float) (Math.sin(.325*wx+.211*wz)*6);
        float height = 5.1f+3.25f*Mth.cos(phase);
        float ax = x, ay = y-.18f, az = z, aw = .12f;
        for (int i=1;i<=7;i++) {
            float u = i/7f, theta = phase-u*4.7f;
            float bx = x+u*(.85f+1.17f*Mth.sin(sec*1.36f+theta));
            float by = y+height*u;
            float bz = z+u*.76f*Mth.cos(sec*1.12f+theta);
            float bw = .02f+.43f*Mth.sin(u*Mth.PI);
            int g = 19 + i*3;
            Meshes.vertex(b, m, ax-aw, ay, az-aw*.7f).setColor(4,g-5,g-2,255);
            Meshes.vertex(b, m, ax+aw, ay, az+aw*.7f).setColor(6,g,g+3,255);
            Meshes.vertex(b, m, bx+bw, by, bz+bw*.7f).setColor(9,g+4,g+6,255);
            Meshes.vertex(b, m, bx-bw, by, bz-bw*.7f).setColor(5,g-2,g+1,255);
            ax=bx; ay=by; az=bz; aw=bw;
        }
    }

    // ---------- AFTER_TRANSLUCENT_BLOCKS: Cylindrical Curtain, Snell's Window Ceiling & Maelstrom ----------

    public static void renderWorld(Minecraft mc, PoseStack pose, Vec3 camPos, Quaternionf camRot, long now) {
        boolean inOceanDim = OceanSubmergePostPass.isInAbyssalDimension(mc);
        if ((DOMAINS.isEmpty() && !inOceanDim) || mc.level == null) return;
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        Level level = mc.level;

        if (DOMAINS.isEmpty() && inOceanDim) {
            double floorAnchor = 8.0;
            float localTop = Math.max(26.0f, (float) (72.0 - floorAnchor));
            renderOceanAtmospherePass(mc, bb, pose, camPos, camRot, level,
                    -1, camPos.x, floorAnchor, camPos.z, 38.0f, localTop, 1.0f, 1.0f, 0L, 12000L, sec, true);
            return;
        }

        for (WaterDomainVfx wd : DOMAINS) {
            float t = Mth.clamp((now - wd.startMs) / (float) wd.durationMs, 0.0f, 1.0f);
            float env = smoothstep(0.0f, 0.08f, t) * smoothstep(1.0f, 0.86f, t);
            float sweep = smoothstep(0.0f, 0.10f, t);
            float rad = wd.radius * Mth.lerp(sweep, 0.25f, 1.0f);
            double tx = wd.x, ty = wd.y, tz = wd.z;
            if (wd.targetEntityId >= 0) {
                Entity te = level.getEntity(wd.targetEntityId);
                if (te != null && !te.isRemoved()) {
                    tx = te.getX();
                    ty = te.getY();
                    tz = te.getZ();
                }
            }
            double ceilY = inOceanDim ? 72.0 : Math.max(ty + wd.height, camPos.y + 24.0);
            float localTop = Math.max(16.0f, (float) (ceilY - ty));
            renderOceanAtmospherePass(mc, bb, pose, camPos, camRot, level,
                    wd.targetEntityId, tx, ty, tz, rad, localTop, env, sweep, wd.seed, now - wd.startMs, sec, inOceanDim);
        }
    }

    private static void renderOceanAtmospherePass(Minecraft mc, BufferBuilder bb, PoseStack pose, Vec3 camPos,
                                                  Quaternionf camRot, Level level,
                                                  int targetEntityId, double originX, double originY, double originZ,
                                                  float rad, float localTop, float env, float sweep,
                                                  long seed, long elapsedMs, float sec, boolean inOceanDim) {
        ShaderInstance rawWaterShader = ModShaders.waterDomainSurface;
        ShaderInstance waterShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawWaterShader) ? rawWaterShader : null;

        pose.pushPose();
        try {
            pose.translate(originX - camPos.x, originY - camPos.y, originZ - camPos.z);
            Matrix4f mat = pose.last().pose();

            // 1. Outside abyssal_ocean: Churning Circular Gerstner Ocean Pool + Towering Swirling Waterspout
            if (!inOceanDim) {
                float t = Mth.clamp(elapsedMs / 3800.0f, 0.0f, 1.0f);
                float openEase = smoothstep(0.0f, 0.14f, t) * (1.0f - smoothstep(0.76f, 1.0f, t));
                if (openEase > 0.01f) {
                    // 1a. Circular Animated Gerstner Ocean Surface Pool (ModShaders.waterDomainSurface Mode=2.0)
                    RenderSystem.defaultBlendFunc();
                    if (waterShader != null) {
                        waterShader.safeGetUniform("Time").set(sec);
                        waterShader.safeGetUniform("Mode").set(2.0f);
                        RenderSystem.setShader(() -> waterShader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
                    }
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    float poolR = 16.0f * (0.35f + 0.65f * openEase);
                    int pGrid = 12;
                    int pa = Math.round(238 * openEase);
                    for (int gx = -pGrid; gx < pGrid; gx++) {
                        for (int gz = -pGrid; gz < pGrid; gz++) {
                            float u0 = (gx + pGrid) / (float) (pGrid * 2);
                            float u1 = (gx + 1 + pGrid) / (float) (pGrid * 2);
                            float v0 = (gz + pGrid) / (float) (pGrid * 2);
                            float v1 = (gz + 1 + pGrid) / (float) (pGrid * 2);
                            float rx0 = (gx / (float) pGrid) * poolR, rz0 = (gz / (float) pGrid) * poolR;
                            float rx1 = ((gx + 1) / (float) pGrid) * poolR, rz1 = ((gz + 1) / (float) pGrid) * poolR;
                            float y00 = 0.10f + gerstnerY(rx0, rz0, sec) * 0.28f;
                            float y10 = 0.10f + gerstnerY(rx1, rz0, sec) * 0.28f;
                            float y11 = 0.10f + gerstnerY(rx1, rz1, sec) * 0.28f;
                            float y01 = 0.10f + gerstnerY(rx0, rz1, sec) * 0.28f;
                            Meshes.vertex(bb, mat, rx0, y00, rz0).setColor(143, 202, 195, pa).setUv(u0, v0);
                            Meshes.vertex(bb, mat, rx1, y10, rz0).setColor(143, 202, 195, pa).setUv(u1, v0);
                            Meshes.vertex(bb, mat, rx1, y11, rz1).setColor(143, 202, 195, pa).setUv(u1, v1);
                            Meshes.vertex(bb, mat, rx0, y01, rz1).setColor(143, 202, 195, pa).setUv(u0, v1);
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

                    // 1b. Towering Swirling Abyssal Waterspout / Tidal Vortex Funnel (Mode=1.0)
                    if (waterShader != null) {
                        waterShader.safeGetUniform("Time").set(sec * 1.45f);
                        waterShader.safeGetUniform("Mode").set(1.0f);
                        RenderSystem.setShader(() -> waterShader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
                    }
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    int bands = 13;
                    int segs = 36;
                    float spoutH = 14.0f * smoothstep(0.02f, 0.25f, t) * (1 - smoothstep(.78f, 1f, t));
                    int sa = Math.round(173 * openEase);
                    for (int b = 0; b < bands; b++) {
                        float f0 = b / (float) bands;
                        float f1 = (b + 1) / (float) bands;
                        float r0 = Mth.lerp(f0, 5.4f, 1.3f) + Mth.sin(f0 * Mth.PI) * 1.2f;
                        float r1 = Mth.lerp(f1, 5.4f, 1.3f) + Mth.sin(f1 * Mth.PI) * 1.2f;
                        float y0 = -0.35f + f0 * spoutH;
                        float y1 = -0.35f + f1 * spoutH;
                        for (int j = 0; j < segs; j++) {
                            float u0 = j / (float) segs, u1 = (j + 1) / (float) segs;
                            float a0 = u0 * Mth.TWO_PI + sec * 3.2f + f0 * 2.2f;
                            float a1 = u1 * Mth.TWO_PI + sec * 3.2f + f0 * 2.2f;
                            float b0 = u0 * Mth.TWO_PI + sec * 3.2f + f1 * 2.2f;
                            float b1 = u1 * Mth.TWO_PI + sec * 3.2f + f1 * 2.2f;
                            spoutVertex(bb,mat,a0,r0,y0,u0,f0,sa,sec);
                            spoutVertex(bb,mat,a1,r0,y0,u1,f0,sa,sec);
                            spoutVertex(bb,mat,b1,r1,y1,u1,f1,sa,sec);
                            spoutVertex(bb,mat,b0,r1,y1,u0,f1,sa,sec);
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

                    // 1c. Churning Ground-Level Foaming Sea-Mist Ring + Ballistic Sea-Spray Flecks
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    for (int m = 0; m < 14; m++) {
                        float ma = (m / 14.0f) * Mth.TWO_PI + sec * 1.45f;
                        float mRad = 5.4f + Mth.sin(sec * 2.0f + m) * 0.85f;
                        float sz = 1.65f + (m % 3) * 0.45f;
                        int maAlpha = Math.round((88 + (m % 3) * 14) * openEase);
                        pose.pushPose();
                        try {
                            pose.translate(Mth.cos(ma) * mRad, 0.55f + (m % 2) * 0.35f, Mth.sin(ma) * mRad);
                            pose.mulPose(camRot);
                            pose.mulPose(Axis.ZP.rotation(sec * 0.8f + m));
                            Matrix4f mMat = pose.last().pose();
                            Meshes.vertex(bb, mMat, -sz, -sz * 0.55f, 0f).setColor(188, 216, 228, maAlpha).setUv(0f, 0f);
                            Meshes.vertex(bb, mMat, sz, -sz * 0.55f, 0f).setColor(188, 216, 228, maAlpha).setUv(1f, 0f);
                            Meshes.vertex(bb, mMat, sz, sz * 0.55f, 0f).setColor(188, 216, 228, maAlpha).setUv(1f, 1f);
                            Meshes.vertex(bb, mMat, -sz, sz * 0.55f, 0f).setColor(188, 216, 228, maAlpha).setUv(0f, 1f);
                        } finally {
                            pose.popPose();
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getBubbleGlossId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    for (int sp = 0; sp < 52; sp++) {
                        float cycle = (sec * (1.05f + (sp % 4) * 0.24f) + sp * 0.08f) % 1.0f;
                        float ang = sp * 2.39996f + cycle * 2.8f;
                        float rDist = Mth.lerp(cycle, 1.4f, 8.6f);
                        float sy = (float) Math.sin(cycle * Mth.PI) * (4.6f + (sp % 4) * 1.4f);
                        float sz = 0.048f + (sp % 3) * 0.026f;
                        int spA = Math.round(175 * openEase * Mth.sin(cycle * Mth.PI));
                        pose.pushPose();
                        try {
                            pose.translate(Mth.cos(ang) * rDist, sy, Mth.sin(ang) * rDist);
                            pose.mulPose(camRot);
                            Matrix4f sMat = pose.last().pose();
                            Meshes.vertex(bb, sMat, -sz, -sz, 0f).setColor(218, 240, 250, spA).setUv(0f, 0f);
                            Meshes.vertex(bb, sMat, sz, -sz, 0f).setColor(218, 240, 250, spA).setUv(1f, 0f);
                            Meshes.vertex(bb, sMat, sz, sz, 0f).setColor(218, 240, 250, spA).setUv(1f, 1f);
                            Meshes.vertex(bb, sMat, -sz, sz, 0f).setColor(218, 240, 250, spA).setUv(0f, 1f);
                        } finally {
                            pose.popPose();
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
                }
                return;
            }

            // 2. Inside abyssal_ocean: Overhead Gerstner Sea Surface with Real Snell's Window Shader (Mode=0.0)
            RenderSystem.defaultBlendFunc();
            if (waterShader != null) {
                waterShader.safeGetUniform("Time").set(sec);
                waterShader.safeGetUniform("Mode").set(0.0f);
                RenderSystem.setShader(() -> waterShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float uOffSurf = sec * 0.042f;
            int sGrid = 16;
            float oceanSpan = Math.max(rad * 1.95f, 76.0f);
            for (int gx = -sGrid; gx < sGrid; gx++) {
                for (int gz = -sGrid; gz < sGrid; gz++) {
                    float rx0 = (gx / (float) sGrid) * oceanSpan;
                    float rz0 = (gz / (float) sGrid) * oceanSpan;
                    float rx1 = ((gx + 1) / (float) sGrid) * oceanSpan;
                    float rz1 = ((gz + 1) / (float) sGrid) * oceanSpan;
                    float y00 = localTop + gerstnerY(rx0, rz0, sec);
                    float y10 = localTop + gerstnerY(rx1, rz0, sec);
                    float y11 = localTop + gerstnerY(rx1, rz1, sec);
                    float y01 = localTop + gerstnerY(rx0, rz1, sec);
                    int aCol = Math.round(215 * env);

                    Meshes.vertex(bb, mat, rx0, y00, rz0).setColor(170, 220, 240, aCol).setUv(gx * 0.32f + uOffSurf, gz * 0.32f);
                    Meshes.vertex(bb, mat, rx1, y10, rz0).setColor(170, 220, 240, aCol).setUv((gx + 1) * 0.32f + uOffSurf, gz * 0.32f);
                    Meshes.vertex(bb, mat, rx1, y11, rz1).setColor(170, 220, 240, aCol).setUv((gx + 1) * 0.32f + uOffSurf, (gz + 1) * 0.32f);
                    Meshes.vertex(bb, mat, rx0, y01, rz1).setColor(170, 220, 240, aCol).setUv(gx * 0.32f + uOffSurf, (gz + 1) * 0.32f);
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            // 3. Target Execution Abyssal Maelstrom Vortex Funnel (Mode=1.0) dragging into the Trench
            if (targetEntityId >= 0) {
                float vortexAge = Mth.clamp(elapsedMs / 5600.0f, 0.0f, 1.0f);
                if (waterShader != null) {
                    waterShader.safeGetUniform("Time").set(sec * 1.4f);
                    waterShader.safeGetUniform("Mode").set(1.0f);
                    RenderSystem.setShader(() -> waterShader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
                }
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                int rings = 7;
                int slices = 24;
                float spinBase = sec * 2.4f;
                int ma = Math.round(210 * env);
                for (int r = 0; r < rings; r++) {
                    float f0 = r / (float) rings;
                    float f1 = (r + 1) / (float) rings;
                    float r0 = Mth.lerp(f0 * f0, 0.95f, 6.2f) * (1.0f - vortexAge * 0.25f);
                    float r1 = Mth.lerp(f1 * f1, 0.95f, 6.2f) * (1.0f - vortexAge * 0.25f);
                    float y0 = -0.35f + f0 * 6.5f;
                    float y1 = -0.35f + f1 * 6.5f;
                    for (int j = 0; j < slices; j++) {
                        float a0 = (j / (float) slices) * Mth.TWO_PI + spinBase + f0 * 1.8f;
                        float a1 = ((j + 1) / (float) slices) * Mth.TWO_PI + spinBase + f0 * 1.8f;
                        float b0 = (j / (float) slices) * Mth.TWO_PI + spinBase + f1 * 1.8f;
                        float b1 = ((j + 1) / (float) slices) * Mth.TWO_PI + spinBase + f1 * 1.8f;
                        Meshes.vertex(bb, mat, Mth.cos(a0) * r0, y0, Mth.sin(a0) * r0).setColor(145, 210, 232, ma).setUv(j / (float) slices, f0);
                        Meshes.vertex(bb, mat, Mth.cos(a1) * r0, y0, Mth.sin(a1) * r0).setColor(145, 210, 232, ma).setUv((j + 1) / (float) slices, f0);
                        Meshes.vertex(bb, mat, Mth.cos(b1) * r1, y1, Mth.sin(b1) * r1).setColor(145, 210, 232, ma).setUv((j + 1) / (float) slices, f1);
                        Meshes.vertex(bb, mat, Mth.cos(b0) * r1, y1, Mth.sin(b0) * r1).setColor(145, 210, 232, ma).setUv(j / (float) slices, f1);
                    }
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
            }

            // 4. Seabed caustics and shifting shafts of refracted sunlight
            float uOff = sec * 0.042f;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float floorRad = Math.min(rad, 28.0f);
            int fGrid = 8;
            float step = (floorRad * 2.0f) / (fGrid * 2);
            for (int gx = -fGrid; gx < fGrid; gx++) {
                for (int gz = -fGrid; gz < fGrid; gz++) {
                    float lx0 = gx * step;
                    float lz0 = gz * step;
                    float lx1 = (gx + 1) * step;
                    float lz1 = (gz + 1) * step;
                    float md = Mth.sqrt((lx0 + step * 0.5f) * (lx0 + step * 0.5f) + (lz0 + step * 0.5f) * (lz0 + step * 0.5f));
                    if (md > floorRad || md < 5.0f) continue;
                    float rFade = 1.0f - smoothstep(floorRad * 0.45f, floorRad, md);
                    float fy00 = (float) (sampleGroundY(level, originX + lx0, originY, originZ + lz0) - originY) + 0.08f;
                    float fy10 = (float) (sampleGroundY(level, originX + lx1, originY, originZ + lz0) - originY) + 0.08f;
                    float fy11 = (float) (sampleGroundY(level, originX + lx1, originY, originZ + lz1) - originY) + 0.08f;
                    float fy01 = (float) (sampleGroundY(level, originX + lx0, originY, originZ + lz1) - originY) + 0.08f;
                    int ca = Math.round(72 * env * rFade);
                    Meshes.vertex(bb, mat, lx0, fy00, lz0).setColor(105, 175, 205, ca).setUv(gx * 0.45f + uOff, gz * 0.45f - uOff);
                    Meshes.vertex(bb, mat, lx1, fy10, lz0).setColor(105, 175, 205, ca).setUv((gx + 1) * 0.45f + uOff, gz * 0.45f - uOff);
                    Meshes.vertex(bb, mat, lx1, fy11, lz1).setColor(105, 175, 205, ca).setUv((gx + 1) * 0.45f + uOff, (gz + 1) * 0.45f - uOff);
                    Meshes.vertex(bb, mat, lx0, fy01, lz1).setColor(105, 175, 205, ca).setUv(gx * 0.45f + uOff, (gz + 1) * 0.45f - uOff);
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int rIdx = 0; rIdx < 15; rIdx++) {
                float a = rIdx*2.39996f + .12f*Mth.sin(rIdx+sec*.31f);
                float d = 13.1f + 8.9f*Mth.sin(3.72f*rIdx);
                float bx = Mth.cos(a) * d + Mth.sin(sec * 0.42f + rIdx) * 0.5f;
                float bz = Mth.sin(a) * d;
                float tx = bx + 6.1f + 1.18f*Mth.sin(.37f*sec+rIdx);
                float tz = bz + 2.49f;
                float hw = 1.15f + (rIdx % 5) * 0.71f;
                int alpha = Math.round((26 + 8 * Mth.sin(sec * 1.1f + rIdx)) * env);
                Meshes.vertex(bb, mat, bx - hw, -2.0f, bz).setColor(130, 195, 220, 0).setUv(0f, 0f);
                Meshes.vertex(bb, mat, bx + hw, -2.0f, bz).setColor(130, 195, 220, alpha).setUv(0f, 1f);
                Meshes.vertex(bb, mat, tx + hw * 0.55f, localTop, tz).setColor(165, 215, 232, alpha).setUv(1f, 1f);
                Meshes.vertex(bb, mat, tx - hw * 0.55f, localTop, tz).setColor(165, 215, 232, 0).setUv(1f, 0f);

                Meshes.vertex(bb, mat, bx, -2.0f, bz - hw).setColor(130, 195, 220, 0).setUv(0f, 0f);
                Meshes.vertex(bb, mat, bx, -2.0f, bz + hw).setColor(130, 195, 220, alpha).setUv(0f, 1f);
                Meshes.vertex(bb, mat, tx, localTop, tz + hw * 0.55f).setColor(165, 215, 232, alpha).setUv(1f, 1f);
                Meshes.vertex(bb, mat, tx, localTop, tz - hw * 0.55f).setColor(165, 215, 232, 0).setUv(1f, 0f);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

            // 5. Cavitation Bubbles & Restrained Abyssal Marine Snow
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getBubbleGlossId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float bubbleRad = Math.min(rad * 0.85f, 32.0f);
            for (int b = 0; b < 45; b++) {
                float a = b * 2.39996f + sec * 0.08f;
                float dist = bubbleRad * (0.12f + 0.84f * ((b * 17 % 31) / 31.0f));
                float cycle = (sec * (0.14f + (b % 4) * 0.03f) + b * 0.17f) % 1.0f;
                float by = cycle * Math.max(8.0f, localTop);
                float bx = Mth.cos(a) * dist + Mth.sin(sec * 1.4f + b) * 0.35f;
                float bz = Mth.sin(a) * dist + Mth.cos(sec * 1.2f + b) * 0.35f;
                float sz = 0.032f + (b % 3) * 0.014f;
                int ba = Math.round(88 * env * Mth.sin(cycle * Mth.PI));
                pose.pushPose();
                try {
                    pose.translate(bx, by, bz);
                    pose.mulPose(camRot);
                    Matrix4f bMat = pose.last().pose();
                    Meshes.vertex(bb, bMat, -sz, -sz, 0f).setColor(175, 215, 232, ba).setUv(0f, 0f);
                    Meshes.vertex(bb, bMat, sz, -sz, 0f).setColor(175, 215, 232, ba).setUv(1f, 0f);
                    Meshes.vertex(bb, bMat, sz, sz, 0f).setColor(175, 215, 232, ba).setUv(1f, 1f);
                    Meshes.vertex(bb, bMat, -sz, sz, 0f).setColor(175, 215, 232, ba).setUv(0f, 1f);
                } finally {
                    pose.popPose();
                }
            }

            if (targetEntityId >= 0) {
                Entity te = mc.level.getEntity(targetEntityId);
                if (te != null && te.isAlive() && !te.isRemoved()) {
                    double tdx = te.getX() - originX;
                    double tdy = (te.getY() + te.getBbHeight() * 0.65) - originY;
                    double tdz = te.getZ() - originZ;
                    for (int bbIdx = 0; bbIdx < 16; bbIdx++) {
                        float bc = (sec * 0.72f + bbIdx * 0.0625f) % 1.0f;
                        float ang = bc * 5.6f + bbIdx * 1.3f;
                        float rOff = 0.42f * (1.0f - bc);
                        float bby = (float) tdy + bc * 4.8f;
                        float bbx = (float) tdx + Mth.cos(ang) * rOff;
                        float bbz = (float) tdz + Mth.sin(ang) * rOff;
                        float bSz = 0.035f + (bbIdx % 3) * 0.015f;
                        int ba = Math.round(140 * env * Mth.sin(bc * Mth.PI));
                        pose.pushPose();
                        try {
                            pose.translate(bbx, bby, bbz);
                            pose.mulPose(camRot);
                            Matrix4f bMat = pose.last().pose();
                            Meshes.vertex(bb, bMat, -bSz, -bSz, 0f).setColor(195, 226, 240, ba).setUv(0f, 0f);
                            Meshes.vertex(bb, bMat, bSz, -bSz, 0f).setColor(195, 226, 240, ba).setUv(1f, 0f);
                            Meshes.vertex(bb, bMat, bSz, bSz, 0f).setColor(195, 226, 240, ba).setUv(1f, 1f);
                            Meshes.vertex(bb, bMat, -bSz, bSz, 0f).setColor(195, 226, 240, ba).setUv(0f, 1f);
                        } finally {
                            pose.popPose();
                        }
                    }
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int m = 0; m < 36; m++) {
                float a = m * 2.39996f + sec * 0.03f;
                float dist = 2.8f + (m * 19 % 22);
                float yWave = ((sec * 0.18f + m * 0.17f) % 1.0f) * 14.0f - 4.0f;
                double mx = (camPos.x - originX) + Math.cos(a) * dist + Math.sin(sec * 0.5f + m) * 0.45;
                double mz = (camPos.z - originZ) + Math.sin(a) * dist + Math.cos(sec * 0.45f + m) * 0.45;
                double my = (camPos.y - originY) + yWave;
                float sz = 0.030f + (m % 3) * 0.014f;
                int ma = Math.round(68 * env);
                pose.pushPose();
                try {
                    pose.translate(mx, my, mz);
                    pose.mulPose(camRot);
                    Matrix4f mMat = pose.last().pose();
                    Meshes.vertex(bb, mMat, -sz, -sz, 0f).setColor(155, 200, 220, ma).setUv(0f, 0f);
                    Meshes.vertex(bb, mMat, sz, -sz, 0f).setColor(155, 200, 220, ma).setUv(1f, 0f);
                    Meshes.vertex(bb, mMat, sz, sz, 0f).setColor(155, 200, 220, ma).setUv(1f, 1f);
                    Meshes.vertex(bb, mMat, -sz, sz, 0f).setColor(155, 200, 220, ma).setUv(0f, 1f);
                } finally {
                    pose.popPose();
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
        } finally {
            pose.popPose();
        }
    }

    private static void spoutVertex(BufferBuilder b, Matrix4f m, float a, float r, float y,
                                    float u, float v, int alpha, float sec) {
        float churn = Mth.sin(3*a-2.1f*sec+v*7) + .36f*Mth.cos(7*a+sec+13*v);
        r *= 1+.11f*churn;
        float x = Mth.cos(a)*r + .91f*v*Mth.sin(4*v+sec);
        float z = Mth.sin(a)*r + .74f*v*Mth.cos(6*v-sec);
        int opacity = Math.round(alpha * (1-smoothstep(.65f,1,v)) * (.87f+.09f*churn));
        Meshes.vertex(b, m,x,y+.47f*v*churn,z).setColor(143,202,195,opacity).setUv(u,v);
    }

    private static void renderOceanSkyDome(PoseStack pose, float sub) {
        BufferBuilder bb = null;
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();
        float r = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive() ? 220.0f : 98.0f;
        int stacks = 10;
        int slices = 24;
        for (int i = 0; i < stacks; i++) {
            float phi0 = -Mth.HALF_PI + (i / (float) stacks) * Mth.PI;
            float phi1 = -Mth.HALF_PI + ((i + 1) / (float) stacks) * Mth.PI;
            float h0 = (i / (float) stacks);
            float h1 = ((i + 1) / (float) stacks);
            int[] c0 = skyColorForElev(h0, sub);
            int[] c1 = skyColorForElev(h1, sub);
            for (int j = 0; j < slices; j++) {
                float th0 = (j / (float) slices) * Mth.TWO_PI;
                float th1 = ((j + 1) / (float) slices) * Mth.TWO_PI;
                float x00 = r * Mth.cos(phi0) * Mth.cos(th0), y00 = r * Mth.sin(phi0), z00 = r * Mth.cos(phi0) * Mth.sin(th0);
                float x10 = r * Mth.cos(phi0) * Mth.cos(th1), z10 = r * Mth.cos(phi0) * Mth.sin(th1);
                float x01 = r * Mth.cos(phi1) * Mth.cos(th0), y01 = r * Mth.sin(phi1), z01 = r * Mth.cos(phi1) * Mth.sin(th0);
                float x11 = r * Mth.cos(phi1) * Mth.cos(th1), z11 = r * Mth.cos(phi1) * Mth.sin(th1);
                Meshes.vertex(bb, mat, x00, y00, z00).setColor(c0[0], c0[1], c0[2], c0[3]);
                Meshes.vertex(bb, mat, x10, y00, z10).setColor(c0[0], c0[1], c0[2], c0[3]);
                Meshes.vertex(bb, mat, x11, y01, z11).setColor(c1[0], c1[1], c1[2], c1[3]);
                Meshes.vertex(bb, mat, x01, y01, z01).setColor(c1[0], c1[1], c1[2], c1[3]);
            }
        }
        com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb),
                com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive()
                        ? com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT_NO_DEPTH
                        : com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
    }

    private static int[] skyColorForElev(float frac, float sub) {
        int r, g, b;
        if (frac < 0.5f) {
            float f = frac / 0.5f;
            r = Math.round(Mth.lerp(f, 1, 2));
            g = Math.round(Mth.lerp(f, 5, 18));
            b = Math.round(Mth.lerp(f, 12, 34));
        } else {
            float f = (frac - 0.5f) / 0.5f;
            r = Math.round(Mth.lerp(f, 2, 16));
            g = Math.round(Mth.lerp(f, 18, 68));
            b = Math.round(Mth.lerp(f, 34, 98));
        }
        return new int[]{r, g, b, Math.round(244 * sub)};
    }

    private static float gerstnerY(float x, float z, float sec) {
        return Mth.sin(x * 0.20f + sec * 2.1f) * 0.70f
                + Mth.cos(z * 0.24f - sec * 1.7f) * 0.55f
                + Mth.sin((x + z) * 0.15f + sec * 2.6f) * 0.42f;
    }

    private static double sampleGroundY(Level level, double wx, double refY, double wz) {
        BlockPos bp = BlockPos.containing(wx, refY, wz);
        if (!level.isLoaded(bp)) return refY;
        int hm = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ());
        if (Math.abs(hm - refY) <= 8.0) return hm;
        return refY;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}

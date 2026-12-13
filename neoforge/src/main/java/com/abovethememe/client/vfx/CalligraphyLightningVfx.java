package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.shader.ModShaders;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Sculpted thunder dragon, cloud discharges and terrain-following electric snakes. */
public final class CalligraphyLightningVfx {

    private static final class DragonVfx {
        final int targetEntityId;
        final double tx;
        final double ty;
        final double tz;
        final long seed;
        final long startMs;
        final long durationMs;
        double lastX;
        double lastY;
        double lastZ;

        DragonVfx(int targetEntityId, double tx, double ty, double tz,
                  long seed, long startMs, long durationMs) {
            this.targetEntityId = targetEntityId;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.seed = seed;
            this.startMs = startMs;
            this.durationMs = durationMs;
            this.lastX = tx;
            this.lastY = ty;
            this.lastZ = tz;
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record GroundSnakesVfx(double ox, double oy, double oz, float radius,
                                   long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final List<DragonVfx> DRAGONS = new CopyOnWriteArrayList<>();
    private static final List<GroundSnakesVfx> SNAKES = new CopyOnWriteArrayList<>();
    private CalligraphyLightningVfx() {
    }

    public static void addDragon(int targetEntityId, double tx, double ty, double tz, long seed, long durMs) {
        DRAGONS.add(new DragonVfx(targetEntityId, tx, ty, tz, seed, System.currentTimeMillis(), durMs));
    }

    public static void addGroundSnakes(double ox, double oy, double oz, float radius, long seed, long durMs) {
        long now = System.currentTimeMillis();
        SNAKES.add(new GroundSnakesVfx(ox, oy, oz, radius, seed, now, durMs));
        AuthorCalligraphyRenderer.addCameraShake(ox, oy, oz, 4.2f, 700L);
        AuthorCalligraphyRenderer.addScreenFlash(ox, oy, oz, 0xD8EEFF, 0.46f, 180L);

    }

    static boolean hasActiveCeiling(long now) {
        for (var fx : DRAGONS) {
            if (!fx.isExpired(now)) return true;
        }
        return false;
    }

    public static boolean isEmpty() {
        return DRAGONS.isEmpty() && SNAKES.isEmpty();
    }

    public static void clearAll() {
        DRAGONS.clear();
        SNAKES.clear();
    }

    public static void prune(long now) {
        DRAGONS.removeIf(d -> d.isExpired(now));
        SNAKES.removeIf(s -> s.isExpired(now));
    }

    public static void applyStormFogColor(ViewportEvent.ComputeFogColor event, Vec3 camPos, long now) {
        if (DRAGONS.isEmpty() && SNAKES.isEmpty()) return;
        float storm = 0.0f;
        for (DragonVfx ld : DRAGONS) {
            double dist = camPos.distanceTo(new Vec3(ld.tx, ld.ty, ld.tz));
            if (dist < 110.0) {
                float t = Mth.clamp((now - ld.startMs) / (float) ld.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.12f, t) * smoothstep(1.0f, 0.72f, t);
                storm = Math.max(storm, 0.62f * env * (float) Mth.clamp(1.0 - dist / 110.0, 0.0, 1.0));
            }
        }
        for (GroundSnakesVfx gs : SNAKES) {
            double dist = camPos.distanceTo(new Vec3(gs.ox, gs.oy, gs.oz));
            if (dist < 110.0) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float env = smoothstep(1.0f, 0.68f, t);
                storm = Math.max(storm, 0.48f * env * (float) Mth.clamp(1.0 - dist / 110.0, 0.0, 1.0));
            }
        }
        if (storm > 0.01f) {
            float flicker = 0.5f + 0.5f * Mth.sin((now % 10000L) * 0.024f);
            float fr = Mth.lerp(flicker * 0.22f, 0.036f, 0.14f);
            float fg = Mth.lerp(flicker * 0.22f, 0.048f, 0.19f);
            float fb = Mth.lerp(flicker * 0.22f, 0.105f, 0.30f);
            event.setRed(Mth.lerp(storm, event.getRed(), fr));
            event.setGreen(Mth.lerp(storm, event.getGreen(), fg));
            event.setBlue(Mth.lerp(storm, event.getBlue(), fb));
        }
    }

    // ---------- AFTER_SKY: Volumetric Supercell Storm Canopy Shader ----------

    public static void renderSkyStage(Minecraft mc, PoseStack pose, Vec3 camPos, long now) {
        if (DRAGONS.isEmpty() || mc.level == null) return;
        ShaderInstance rawSkyShader = ModShaders.stormCloudCanopy;
        boolean useCustom = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawSkyShader);
        boolean shaderPack = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
        if (!useCustom && !shaderPack) return;

        DragonVfx active = DRAGONS.get(0);
        float t = Mth.clamp((now - active.startMs) / (float) active.durationMs, 0.0f, 1.0f);
        float sec = (now % 120000L) * 0.001f;
        Vec3 stormTarget = new Vec3(active.tx + 9.0, active.ty + 27.0, active.tz - 7.0).subtract(camPos);
        if (stormTarget.lengthSqr() < 1e-4) stormTarget = new Vec3(0.0, 1.0, 0.0);
        else stormTarget = stormTarget.normalize();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        try {
            Matrix4f mat = pose.last().pose();
            BufferBuilder bb = null;
            if (useCustom) {
                rawSkyShader.safeGetUniform("InvSkyMat").set(new Matrix4f(mat).invert());
                rawSkyShader.safeGetUniform("Time").set(sec);
                rawSkyShader.safeGetUniform("Progress").set(t);
                rawSkyShader.safeGetUniform("Seed").set((float) (active.seed & 0xFFFFL) * 0.01f);
                rawSkyShader.safeGetUniform("StormDir").set((float) stormTarget.x, (float) stormTarget.y, (float) stormTarget.z);
                RenderSystem.setShader(() -> rawSkyShader);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                float r = 94.0f;
                int stacks = 12;
                int slices = 24;
                for (int i = 0; i < stacks; i++) {
                    float phi0 = -Mth.HALF_PI + (i / (float) stacks) * Mth.PI;
                    float phi1 = -Mth.HALF_PI + ((i + 1) / (float) stacks) * Mth.PI;
                    for (int j = 0; j < slices; j++) {
                        float th0 = (j / (float) slices) * Mth.TWO_PI;
                        float th1 = ((j + 1) / (float) slices) * Mth.TWO_PI;
                        float x00 = r * Mth.cos(phi0) * Mth.cos(th0), y00 = r * Mth.sin(phi0), z00 = r * Mth.cos(phi0) * Mth.sin(th0);
                        float x10 = r * Mth.cos(phi0) * Mth.cos(th1), z10 = r * Mth.cos(phi0) * Mth.sin(th1);
                        float x01 = r * Mth.cos(phi1) * Mth.cos(th0), y01 = r * Mth.sin(phi1), z01 = r * Mth.cos(phi1) * Mth.sin(th0);
                        float x11 = r * Mth.cos(phi1) * Mth.cos(th1), z11 = r * Mth.cos(phi1) * Mth.sin(th1);
                        Meshes.vertex(bb, mat, x00, y00, z00).setUv(j / (float) slices, i / (float) stacks);
                        Meshes.vertex(bb, mat, x10, y00, z10).setUv((j + 1) / (float) slices, i / (float) stacks);
                        Meshes.vertex(bb, mat, x11, y01, z11).setUv((j + 1) / (float) slices, (i + 1) / (float) stacks);
                        Meshes.vertex(bb, mat, x01, y01, z01).setUv(j / (float) slices, (i + 1) / (float) stacks);
                    }
                }
                BufferUploader.drawWithShader(Meshes.end(bb));
            } else {
                float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.78f, t);
                int cA = Math.round(175 * env);
                if (cA > 2) {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    float r = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive() ? 220.0f : 90.0f;
                    int stacks = 6;
                    int slices = 18;
                    for (int i = 0; i < stacks; i++) {
                        float phi0 = (i / (float) stacks) * Mth.HALF_PI;
                        float phi1 = ((i + 1) / (float) stacks) * Mth.HALF_PI;
                        for (int j = 0; j < slices; j++) {
                            float th0 = (j / (float) slices) * Mth.TWO_PI + sec * 0.08f;
                            float th1 = ((j + 1) / (float) slices) * Mth.TWO_PI + sec * 0.08f;
                            float x00 = r * Mth.cos(phi0) * Mth.cos(th0), y00 = r * Mth.sin(phi0), z00 = r * Mth.cos(phi0) * Mth.sin(th0);
                            float x10 = r * Mth.cos(phi0) * Mth.cos(th1), z10 = r * Mth.cos(phi0) * Mth.sin(th1);
                            float x01 = r * Mth.cos(phi1) * Mth.cos(th0), y01 = r * Mth.sin(phi1), z01 = r * Mth.cos(phi1) * Mth.sin(th0);
                            float x11 = r * Mth.cos(phi1) * Mth.cos(th1), z11 = r * Mth.cos(phi1) * Mth.sin(th1);
                            Meshes.vertex(bb, mat, x00, y00, z00).setColor(16, 22, 38, cA).setUv(j / (float) slices, i / (float) stacks);
                            Meshes.vertex(bb, mat, x10, y00, z10).setColor(16, 22, 38, cA).setUv((j + 1) / (float) slices, i / (float) stacks);
                            Meshes.vertex(bb, mat, x11, y01, z11).setColor(28, 38, 66, cA).setUv((j + 1) / (float) slices, (i + 1) / (float) stacks);
                            Meshes.vertex(bb, mat, x01, y01, z01).setColor(28, 38, 66, cA).setUv(j / (float) slices, (i + 1) / (float) stacks);
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb),
                            com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive()
                                    ? com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT_NO_DEPTH
                                    : com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
                }
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    // ---------- AFTER_SOLID_BLOCKS: 72-Segment Sculpted 3D Plasma Dragon ----------

    public static void renderSolidStage(Minecraft mc, RenderLevelStageEvent event,
                                        PoseStack pose, Vec3 camPos, float pt, long now) {
        if (mc.level == null) return;
        float sec = (now % 120000L) * 0.001f;

        if (!DRAGONS.isEmpty()) {
            ShaderInstance rawDragonShader = ModShaders.lightningDragon;
            ShaderInstance dragonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawDragonShader) ? rawDragonShader : null;
            BufferBuilder bb = null;
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            for (DragonVfx ld : DRAGONS) {
                float t = Mth.clamp((now - ld.startMs) / (float) ld.durationMs, 0.0f, 1.0f);
                if (t >= 0.78f) continue;
                float dragonFade = t <= 0.52f ? smoothstep(0.0f, 0.08f, t) : smoothstep(0.78f, 0.52f, t);
                if (dragonFade <= 0.01f) continue;

                Vec3 strike = resolveStrikePos(mc.level, ld, t, pt);
                Vec3 cloudOrigin = strike.add(9.0, 27.0, -7.0);

                int segs = 72;
                float[] span = computeSpineParams(t);
                Vec3[] spine = new Vec3[segs + 1];
                float[] radii = new float[segs + 1];
                float expandScale = t > 0.52f ? 1.0f + (1.0f - dragonFade) * 0.30f : 1.0f;
                for (int i = 0; i <= segs; i++) {
                    float localU = i / (float) segs;
                    float u = Mth.lerp(localU, span[0], span[1]);
                    spine[i] = evalDragonDive(cloudOrigin, strike, u, t, ld.seed);
                    radii[i] = 0.92f * expandScale * (0.10f + 0.90f * smoothstep(0.0f, 0.32f, localU))
                            * (1.0f - 0.18f * smoothstep(0.86f, 1.0f, localU));
                }

                if (dragonShader != null) {
                    dragonShader.safeGetUniform("Time").set(sec);
                    dragonShader.safeGetUniform("Seed").set((float) (ld.seed & 0xFFFFL) * 0.01f);
                    RenderSystem.setShader(() -> dragonShader);
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                    emitSculptedDragonMesh(bb, pose.last().pose(), spine, radii, camPos, segs, sec, dragonFade, true);
                    BufferUploader.drawWithShader(Meshes.end(bb));
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                    emitSculptedDragonMesh(bb, pose.last().pose(), spine, radii, camPos, segs, sec, dragonFade, false);
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SOLID);
                }
            }
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

    }

    // ---------- AFTER_TRANSLUCENT_BLOCKS: Additive Corona Sheath, Fractal Bolts, Ground Snakes ----------

    public static void renderWorld(Minecraft mc, PoseStack pose, Vec3 camPos, Quaternionf camRot, float pt, long now) {
        if ((DRAGONS.isEmpty() && SNAKES.isEmpty()) || mc.level == null) return;
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance rawRibbon = ModShaders.volumetricRibbonGlow;
        ShaderInstance rawFireScorch = ModShaders.volumetricFireShell;
        ShaderInstance ribbonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawRibbon) ? rawRibbon : null;
        ShaderInstance fireScorchShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawFireScorch) ? rawFireScorch : null;
        boolean shaderPack = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();

        // 1. Dragon Luminous Additive Corona Sheath, Mouth Ball-Lightning Flare & 13 Recursive Fractal Discharges
        for (DragonVfx ld : DRAGONS) {
            float t = Mth.clamp((now - ld.startMs) / (float) ld.durationMs, 0.0f, 1.0f);
            if (t >= 0.78f) continue;
            float dragonFade = t <= 0.52f ? smoothstep(0.0f, 0.08f, t) : smoothstep(0.78f, 0.52f, t);
            if (dragonFade <= 0.01f) continue;

            Vec3 strike = resolveStrikePos(mc.level, ld, t, pt);
            Vec3 cloudOrigin = strike.add(9.0, 27.0, -7.0);
            float[] span = computeSpineParams(t);

            int segs = 36;
            Vec3[] spine = new Vec3[segs + 1];
            float[] sheathRad = new float[segs + 1];
            for (int i = 0; i <= segs; i++) {
                float localU = i / (float) segs;
                float u = Mth.lerp(localU, span[0], span[1]);
                spine[i] = evalDragonDive(cloudOrigin, strike, u, t, ld.seed);
                sheathRad[i] = 1.02f * (0.14f + 0.86f * smoothstep(0.0f, 0.35f, localU));
            }

            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLightningArcId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f idMat = pose.last().pose();

            // Additive plasma spine corona hugging the sculpted 3D dragon
            for (int i = 0; i < segs; i++) {
                Vec3 p0 = spine[i].subtract(camPos);
                Vec3 p1 = spine[i + 1].subtract(camPos);
                Vec3 dir = p1.subtract(p0);
                if (dir.lengthSqr() < 1e-6) continue;
                Vec3 side = dir.cross(camPos.subtract(spine[i]));
                if (side.lengthSqr() < 1e-5) side = new Vec3(1, 0, 0);
                side = side.normalize();
                float u0 = i / (float) segs, u1 = (i + 1) / (float) segs;
                emitRibbonSeg(bb, idMat, p0, p1, side, sheathRad[i] * 1.15f, sheathRad[i + 1] * 1.15f,
                        u0, u1, 118, 175, 255, Math.round(125 * dragonFade));
            }

            // 13 Recursive Sky-to-Dragon-to-Air Fractal Lightning Arcs
            for (int b = 0; b < 13; b++) {
                int anchorIdx = Math.min(segs - 1, 2 + (b * 2) % Math.max(1, segs - 3));
                Vec3 a0 = spine[anchorIdx].subtract(camPos);
                float bang = b * 2.15f + sec * 3.4f + (ld.seed & 15);
                Vec3 bEnd = a0.add(Math.cos(bang) * 8.2, -2.8 + Math.sin(bang * 1.7f) * 4.0, Math.sin(bang) * 8.2);
                emitRecursiveFractalBolt(bb, idMat, a0, bEnd, 5, 0.95f, 0.12f, 0.015f, ld.seed + b * 97L, sec,
                        215, 232, 255, Math.round(162 * dragonFade), 2);
            }

            // Upward stepped ground leader arcs before strike impact
            if (t > 0.12f && t < 0.60f) {
                Vec3 tCam = strike.subtract(camPos);
                float leaderFade = smoothstep(0.12f, 0.24f, t) * (1.0f - smoothstep(0.50f, 0.60f, t));
                for (int pIdx = 0; pIdx < 6; pIdx++) {
                    float ang = (pIdx / 6.0f) * Mth.TWO_PI + sec * 1.3f;
                    Vec3 groundStart = tCam.add(Math.cos(ang) * 6.2, -0.5, Math.sin(ang) * 6.2);
                    Vec3 skyReach = tCam.add(Math.cos(ang) * 0.8, 4.5 + 6.0 * t, Math.sin(ang) * 0.8);
                    emitRecursiveFractalBolt(bb, idMat, groundStart, skyReach, 5, 0.55f, 0.09f, 0.020f, ld.seed ^ pIdx, sec,
                            235, 244, 255, Math.round(225 * leaderFade), 1);
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

            // Billowing Dark Storm-Vapor Trail torn off the descending thunder dragon
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int c = 0; c < 18; c++) {
                int sIdx = Math.min(segs - 1, (c * segs) / 18);
                float jitterA = c * 2.39996f + sec * 1.8f;
                float rOff = 0.85f + (c % 3) * 0.55f;
                Vec3 cPos = spine[sIdx].subtract(camPos).add(Math.cos(jitterA) * rOff, 0.4 + (c % 2) * 0.55, Math.sin(jitterA) * rOff);
                float sz = 1.45f + (1.0f - sIdx / (float) segs) * 1.85f;
                int flashLum = (c % 4 == 0) ? 72 : 24;
                int ca = Math.round((96 - (c % 3) * 14) * dragonFade);
                pose.pushPose();
                try {
                    pose.translate(cPos.x, cPos.y, cPos.z);
                    pose.mulPose(camRot);
                    pose.mulPose(Axis.ZP.rotation(sec * 0.9f + c));
                    emitTexturedQuad(bb, pose.last().pose(), sz, flashLum, flashLum + 10, flashLum + 28, ca);
                } finally {
                    pose.popPose();
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

            // Blazing Mouth Ball-Lightning Lensing Flare inside Open Jaws
            Vec3 headWorld = spine[segs];
            Vec3 neckWorld = spine[segs - 1];
            Vec3 hFwd = headWorld.subtract(neckWorld);
            if (hFwd.lengthSqr() > 1e-6) {
                Vec3 mouthPos = headWorld.add(hFwd.normalize().scale(2.1)).subtract(camPos);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                pose.pushPose();
                try {
                    pose.translate(mouthPos.x, mouthPos.y, mouthPos.z);
                    pose.mulPose(camRot);
                    emitTexturedQuad(bb, pose.last().pose(), 1.9f + 0.4f * Mth.sin(sec * 24f),
                            235, 248, 255, Math.round(240 * dragonFade));
                } finally {
                    pose.popPose();
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
            }
        }

        // 2. Clean Feathered Ground Scorch Crater + 12 Ground Electric Snakes
        if (!SNAKES.isEmpty()) {
            Matrix4f mat = pose.last().pose();

            // A. Honeycomb-Free Organic Soot Scorch Crater (ModShaders.volumetricFireShell Mode=1.0, or CharcoalEmber texture under shader packs)
            RenderSystem.defaultBlendFunc();
            for (GroundSnakesVfx gs : SNAKES) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float craterFade = 1.0f - smoothstep(0.68f, 1.0f, t);
                if (craterFade <= 0.02f) continue;

                double sy = sampleTerrainSurfaceY(mc.level, gs.ox, gs.oy, gs.oz) + 0.05;
                float r = 11.5f;
                int ca = Math.round(225 * craterFade);

                if (fireScorchShader != null || shaderPack) {
                    if (fireScorchShader != null) {
                        fireScorchShader.safeGetUniform("Time").set(sec);
                        fireScorchShader.safeGetUniform("Progress").set(t);
                        fireScorchShader.safeGetUniform("Mode").set(1.0f);
                        RenderSystem.setShader(() -> fireScorchShader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getCharcoalEmberId());
                    }
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    float cx = (float) (gs.ox - camPos.x), cy = (float) (sy - camPos.y), cz = (float) (gs.oz - camPos.z);
                    Meshes.vertex(bb, mat, cx - r, cy, cz - r).setColor(115, 200, 255, ca).setUv(0f, 0f);
                    Meshes.vertex(bb, mat, cx + r, cy, cz - r).setColor(115, 200, 255, ca).setUv(1f, 0f);
                    Meshes.vertex(bb, mat, cx + r, cy, cz + r).setColor(115, 200, 255, ca).setUv(1f, 1f);
                    Meshes.vertex(bb, mat, cx - r, cy, cz + r).setColor(115, 200, 255, ca).setUv(0f, 1f);
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
                }
            }

            // A2. Volumetric ionized dark-indigo ground plasma haze under 12 Ground Electric Snakes (NO flat opaque quads!)
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(0.25f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLightningArcId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (GroundSnakesVfx gs : SNAKES) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.06f, t) * (1.0f - smoothstep(0.62f, 1.0f, t));
                emitJaggedGroundSnakesHaze(mc.level, bb, mat, camPos, gs, t, env, sec);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            // B. Terrain-Conforming Fissure Bolts + 12 Ground Snakes
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLightningArcId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (GroundSnakesVfx gs : SNAKES) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.06f, t) * (1.0f - smoothstep(0.62f, 1.0f, t));

                // BrushElementImpacts supplies the stepped return stroke and dust front.
                // 8 Jagged Terrain-Conforming Crater Fissure Lightning Arcs (pure fractal bolts, ZERO honeycomb)
                float fissureFade = 1.0f - smoothstep(0.45f, 1.0f, t);
                if (fissureFade > 0.02f) {
                    for (int f = 0; f < 8; f++) {
                        float fang = f * 2.39996f + hash2(f, (int)gs.seed) * .65f;
                        double reach = 3.5 + 6.7*hash2(f+17, (int)gs.seed);
                        Vec3 s0 = new Vec3(gs.ox - camPos.x, sampleTerrainSurfaceY(mc.level, gs.ox, gs.oy, gs.oz) + 0.12 - camPos.y, gs.oz - camPos.z);
                        Vec3 s1 = new Vec3(gs.ox + Math.cos(fang) * reach - camPos.x,
                                sampleTerrainSurfaceY(mc.level, gs.ox + Math.cos(fang) * reach, gs.oy, gs.oz + Math.sin(fang) * reach) + 0.12 - camPos.y,
                                gs.oz + Math.sin(fang) * reach - camPos.z);
                        emitRecursiveFractalBolt(bb, mat, s0, s1, 4, 0.35f, 0.14f, 0.03f, gs.seed + f * 41L, sec,
                                175, 232, 255, Math.round(220 * fissureFade), 1);
                    }
                }

                emitJaggedGroundSnakesTex(mc.level, bb, mat, camPos, gs, t, env, sec);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

        }
    }

    private static float[] computeSpineParams(float t) {
        float headParam;
        if (t < 0.14f) {
            headParam = Mth.lerp(t / 0.14f, 0.08f, 0.28f);
        } else if (t < 0.52f) {
            float df = (t - 0.14f) / 0.38f;
            headParam = Mth.lerp(df * df * 0.55f + df * 0.45f, 0.28f, 1.0f);
        } else {
            headParam = 1.0f;
        }
        float postCatchUp = t > 0.52f ? smoothstep(0.52f, 0.78f, t) * 0.90f : 0.0f;
        float tailParam = Math.min(headParam - 0.08f, Math.max(0.0f, headParam - 0.88f + postCatchUp));
        return new float[]{tailParam, headParam};
    }

    private static Vec3 resolveStrikePos(Level level, DragonVfx ld, float t, float pt) {
        if (ld.targetEntityId >= 0 && t < 0.515f) {
            Entity e = level.getEntity(ld.targetEntityId);
            if (e != null && !e.isRemoved()) {
                Vec3 live = e.getPosition(pt).add(0.0, e.getBbHeight() * 0.45, 0.0);
                ld.lastX = live.x;
                ld.lastY = live.y;
                ld.lastZ = live.z;
                return live;
            }
        }
        return new Vec3(ld.lastX, ld.lastY, ld.lastZ);
    }

    // ---------- Majestic 72-Segment Sculpted 3D Eastern Plasma Dragon (NEW_ENTITY) ----------

    private static void emitSculptedDragonMesh(BufferBuilder bb, Matrix4f mat, Vec3[] spine, float[] radii,
                                               Vec3 camPos, int segs, float sec, float dragonFade, boolean customShader) {
        int a = Math.round(255 * dragonFade);
        int noOvU = customShader ? OverlayTexture.u(0.0f) : -1;
        int noOvV = OverlayTexture.v(false);

        // 1. 12-sided Sculpted Serpentine Body with Exact Radial Normals
        emitLoftedTubeNewEntity(bb, mat, spine, radii, camPos, 12, 1.0f, 195, 228, 255, a, noOvU, noOvV, true);

        // 2. Forked Whip Tail Prongs at spine[0]
        Vec3 tailCam = spine[0].subtract(camPos);
        Vec3 tailNext = spine[1].subtract(camPos);
        Vec3 tBack = tailCam.subtract(tailNext);
        if (tBack.lengthSqr() > 1e-6) {
            tBack = tBack.normalize();
            Vec3 tSide = tBack.cross(new Vec3(0, 1, 0));
            if (tSide.lengthSqr() < 1e-5) tSide = new Vec3(1, 0, 0);
            tSide = tSide.normalize();
            for (int f = -1; f <= 1; f += 2) {
                Vec3 fMid = tailCam.add(tBack.scale(1.4)).add(tSide.scale(f * 0.55));
                Vec3 fTip = fMid.add(tBack.scale(1.6)).add(tSide.scale(f * 0.65));
                emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{tailCam, fMid, fTip},
                        new float[]{radii[0] * 0.9f, 0.08f, 0.015f}, 6, 235, 248, 255, a, noOvU, noOvV);
            }
        }

        // 3. Sculpted Dorsal Lightning Crest Fins + 2 Predatory Diving Front Claws
        for (int i = 5; i < segs - 2; i += 2) {
            Vec3 pCam = spine[i].subtract(camPos);
            Vec3 nxt = spine[i + 1].subtract(camPos);
            Vec3 fwd = nxt.subtract(pCam);
            if (fwd.lengthSqr() < 1e-6) continue;
            fwd = fwd.normalize();
            Vec3 right = fwd.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() < 1e-5) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = right.cross(fwd).normalize();
            float uLoc = i / (float) segs;
            Vec3 root = pCam.add(up.scale(radii[i] * 0.72f));
            Vec3 tip = pCam.add(up.scale((1.35f + 0.35f * Mth.sin(i * 1.4f)) * (0.45f + 0.55f * uLoc)))
                    .subtract(fwd.scale(0.75f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{root, root.lerp(tip, 0.55), tip},
                    new float[]{0.22f, 0.11f, 0.02f}, 6, 238, 250, 255, a, noOvU, noOvV);

            // Predatory Front Lightning Claws anchored around upper-chest spine segments
            if (i == segs - 17) {
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 shoulder = pCam.add(right.scale(s * radii[i] * 0.85f)).subtract(up.scale(radii[i] * 0.35f));
                    Vec3 elbow = shoulder.add(right.scale(s * 1.65f)).subtract(fwd.scale(0.85f)).subtract(up.scale(0.75f));
                    Vec3 wrist = elbow.add(fwd.scale(1.85f)).subtract(up.scale(0.95f)).subtract(right.scale(s * 0.45f));
                    emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{shoulder, elbow, wrist},
                            new float[]{0.32f, 0.24f, 0.16f}, 7, 225, 244, 255, a, noOvU, noOvV);
                    // 3 Curved Razored Talons per Front Claw
                    for (int cl = -1; cl <= 1; cl++) {
                        Vec3 talonMid = wrist.add(fwd.scale(0.65f)).add(right.scale(cl * 0.28f)).subtract(up.scale(0.32f));
                        Vec3 talonTip = talonMid.add(fwd.scale(0.45f)).subtract(up.scale(0.48f));
                        emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{wrist, talonMid, talonTip},
                                new float[]{0.08f, 0.05f, 0.012f}, 5, 255, 255, 255, a, noOvU, noOvV);
                    }
                }
            }
        }

        // 4. Roaring Eastern Dragon Skull, Brow Crown, 4 Fangs, 10-Strand Electric Mane, Antlers & 9-Block Whiskers
        Vec3 headCam = spine[segs].subtract(camPos);
        Vec3 neckCam = spine[segs - 1].subtract(camPos);
        Vec3 hFwd = headCam.subtract(neckCam);
        if (hFwd.lengthSqr() <= 1e-6) return;
        hFwd = hFwd.normalize();
        Vec3 hRight = hFwd.cross(new Vec3(0, 1, 0));
        if (hRight.lengthSqr() < 1e-5) hRight = new Vec3(1, 0, 0);
        hRight = hRight.normalize();
        Vec3 hUp = hRight.cross(hFwd).normalize();

        // Arched Upper Snout & Muzzle
        Vec3[] upperSnout = {
                headCam.add(hUp.scale(0.24f)),
                headCam.add(hFwd.scale(1.55f)).add(hUp.scale(0.44f)),
                headCam.add(hFwd.scale(3.15f)).add(hUp.scale(0.32f)),
                headCam.add(hFwd.scale(4.25f)).add(hUp.scale(0.18f))
        };
        emitTubeSegmentChainNewEntity(bb, mat, upperSnout, new float[]{0.98f, 0.84f, 0.56f, 0.22f},
                8, 225, 242, 255, a, noOvU, noOvV);

        // Wide-Open Roaring Lower Jaw
        Vec3[] lowerJaw = {
                headCam.subtract(hUp.scale(0.24f)),
                headCam.add(hFwd.scale(1.65f)).subtract(hUp.scale(0.85f)),
                headCam.add(hFwd.scale(3.45f)).subtract(hUp.scale(1.38f))
        };
        emitTubeSegmentChainNewEntity(bb, mat, lowerJaw, new float[]{0.72f, 0.48f, 0.16f},
                8, 210, 236, 255, a, noOvU, noOvV);

        // 10-Strand Flowing Electric Mane sweeping back around head/neck
        for (int m = 0; m < 10; m++) {
            float ma = (m / 10.0f) * Mth.TWO_PI;
            Vec3 mDir = hRight.scale(Mth.cos(ma)).add(hUp.scale(Mth.sin(ma))).normalize();
            Vec3 m0 = headCam.add(mDir.scale(0.85f));
            Vec3 m1 = m0.subtract(hFwd.scale(2.2f)).add(mDir.scale(0.95f)).add(hUp.scale(Mth.sin(sec * 18f + m) * 0.35f));
            Vec3 m2 = m1.subtract(hFwd.scale(2.6f)).add(mDir.scale(0.65f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{m0, m1, m2},
                    new float[]{0.14f, 0.08f, 0.015f}, 5, 225, 245, 255, a, noOvU, noOvV);
        }

        for (int s = -1; s <= 1; s += 2) {
            // Horned Brow Crown
            Vec3 b0 = headCam.add(hFwd.scale(0.8f)).add(hUp.scale(0.75f)).add(hRight.scale(s * 0.45f));
            Vec3 b1 = b0.add(hFwd.scale(1.1f)).add(hUp.scale(0.22f)).add(hRight.scale(s * 0.18f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{b0, b1}, new float[]{0.24f, 0.12f}, 6, 240, 250, 255, a, noOvU, noOvV);

            // 4 Curved Upper & Lower Fangs
            Vec3 uFang = headCam.add(hFwd.scale(3.05f)).add(hRight.scale(s * 0.32f)).add(hUp.scale(0.08f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{uFang, uFang.subtract(hUp.scale(0.72f))},
                    new float[]{0.10f, 0.015f}, 6, 255, 255, 255, a, noOvU, noOvV);
            Vec3 lFang = headCam.add(hFwd.scale(2.85f)).add(hRight.scale(s * 0.28f)).subtract(hUp.scale(1.08f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{lFang, lFang.add(hUp.scale(0.55f))},
                    new float[]{0.085f, 0.015f}, 6, 255, 255, 255, a, noOvU, noOvV);

            // Multi-Tine Sweeping Dragon Antlers
            Vec3 h0 = headCam.add(hUp.scale(0.72f)).add(hRight.scale(s * 0.54f));
            Vec3 h1 = h0.subtract(hFwd.scale(1.45f)).add(hUp.scale(1.15f)).add(hRight.scale(s * 0.72f));
            Vec3 h2 = h1.subtract(hFwd.scale(1.95f)).add(hUp.scale(1.08f)).add(hRight.scale(s * 0.68f));
            Vec3 h3 = h2.subtract(hFwd.scale(2.35f)).add(hUp.scale(0.75f)).add(hRight.scale(s * 0.50f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{h0, h1, h2, h3},
                    new float[]{0.26f, 0.18f, 0.10f, 0.022f}, 6, 242, 250, 255, a, noOvU, noOvV);
            Vec3 tine = h2.add(hUp.scale(1.65f)).add(hRight.scale(s * 0.32f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{h1.lerp(h2, 0.5), tine},
                    new float[]{0.11f, 0.02f}, 6, 245, 252, 255, a, noOvU, noOvV);

            // Incandescent Dragon Eyes
            Vec3 eyePos = headCam.add(hFwd.scale(1.12f)).add(hUp.scale(0.45f)).add(hRight.scale(s * 0.68f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{eyePos, eyePos.add(hFwd.scale(0.65f))},
                    new float[]{0.18f, 0.07f}, 6, 255, 248, 210, a, noOvU, noOvV);

            // 9-Block Undulating Dual Whiskers
            Vec3 w0 = headCam.add(hFwd.scale(3.15f)).add(hRight.scale(s * 0.42f));
            Vec3 w1 = w0.subtract(hFwd.scale(2.6f)).add(hRight.scale(s * 2.25f)).add(hUp.scale(Mth.sin(sec * 16f + s) * 0.65f));
            Vec3 w2 = w1.subtract(hFwd.scale(3.2f)).add(hRight.scale(s * 2.15f)).add(hUp.scale(Mth.cos(sec * 16f - s) * 0.85f));
            Vec3 w3 = w2.subtract(hFwd.scale(2.8f)).add(hRight.scale(s * 1.45f));
            emitTubeSegmentChainNewEntity(bb, mat, new Vec3[]{w0, w1, w2, w3},
                    new float[]{0.09f, 0.062f, 0.038f, 0.014f}, 6, 235, 248, 255, a, noOvU, noOvV);
        }
    }

    private static void emitLoftedTubeNewEntity(BufferBuilder bb, Matrix4f mat, Vec3[] worldPts, float[] radii,
                                                Vec3 camPos, int sides, float radiusScale,
                                                int r, int g, int b, int a, int ovU, int ovV, boolean subtractCam) {
        int n = worldPts.length;
        Vec3[][] rings = new Vec3[n][sides];
        Vec3[][] norms = new Vec3[n][sides];
        for (int i = 0; i < n; i++) {
            Vec3 p = subtractCam ? worldPts[i].subtract(camPos) : worldPts[i];
            Vec3 fwd = (i + 1 < n ? worldPts[i + 1] : worldPts[i]).subtract(i > 0 ? worldPts[i - 1] : worldPts[i]);
            if (fwd.lengthSqr() < 1e-6) fwd = new Vec3(0, -1, 0);
            fwd = fwd.normalize();
            Vec3 sideA = fwd.cross(new Vec3(0, 1, 0));
            if (sideA.lengthSqr() < 1e-5) sideA = fwd.cross(new Vec3(1, 0, 0));
            sideA = sideA.normalize();
            Vec3 sideB = fwd.cross(sideA).normalize();
            float rad = radii[i] * radiusScale;
            for (int k = 0; k < sides; k++) {
                float ang = (k / (float) sides) * Mth.TWO_PI;
                Vec3 nrm = sideA.scale(Mth.cos(ang)).add(sideB.scale(Mth.sin(ang))).normalize();
                norms[i][k] = nrm;
                rings[i][k] = p.add(nrm.scale(rad));
            }
        }
        for (int i = 0; i < n - 1; i++) {
            float u0 = i / (float) (n - 1);
            float u1 = (i + 1) / (float) (n - 1);
            for (int k = 0; k < sides; k++) {
                int kn = (k + 1) % sides;
                float v0 = k / (float) sides;
                float v1 = (k + 1) / (float) sides;
                emitNewEntityVert(bb, mat, rings[i][k], norms[i][k], r, g, b, a, u0, v0, ovU, ovV);
                emitNewEntityVert(bb, mat, rings[i][kn], norms[i][kn], r, g, b, a, u0, v1, ovU, ovV);
                emitNewEntityVert(bb, mat, rings[i + 1][kn], norms[i + 1][kn], r, g, b, a, u1, v1, ovU, ovV);
                emitNewEntityVert(bb, mat, rings[i + 1][k], norms[i + 1][k], r, g, b, a, u1, v0, ovU, ovV);
            }
        }
    }

    private static void emitTubeSegmentChainNewEntity(BufferBuilder bb, Matrix4f mat, Vec3[] camPts, float[] radii,
                                                      int sides, int r, int g, int b, int a, int ovU, int ovV) {
        emitLoftedTubeNewEntity(bb, mat, camPts, radii, Vec3.ZERO, sides, 1.0f, r, g, b, a, ovU, ovV, false);
    }

    private static void emitNewEntityVert(BufferBuilder bb, Matrix4f mat, Vec3 p, Vec3 n,
                                          int r, int g, int b, int a, float u, float v, int ovU, int ovV) {
        // The POSITION_COLOR path shares the full geometry. Bake grazing light
        // into its vertices when a shader pack owns world shading.
        if (ovU < 0) {
            double facing = Math.abs(p.dot(n)) / Math.max(1.e-6, p.length());
            double side = Math.pow(Math.max(0, 1-facing), 2);
            double streak = Math.pow(.5+.5*Math.cos(51*u+17*v), 5);
            double l = .19 + .55*side + .18*streak + .08*Math.max(0, n.y);
            Meshes.vertex(bb, mat, (float)p.x, (float)p.y, (float)p.z)
                    .setColor((int)(r*l*.83), (int)(g*l), (int)(b*(.23+.77*l)), a);
            return;
        }
        Meshes.vertex(bb, mat, (float) p.x, (float) p.y, (float) p.z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setUv1(ovU,ovV).setUv2(240,240)
                .setNormal((float) n.x, (float) n.y, (float) n.z)
                ;
    }

    // ---------- Jagged Ground Electric Snakes & Recursive Fractal Bolts ----------

    private static void emitJaggedGroundSnakesHaze(Level level, BufferBuilder bb, Matrix4f mat, Vec3 camPos,
                                                   GroundSnakesVfx gs, float t, float env, float sec) {
        emitJaggedGroundSnakesInternal(level, bb, mat, camPos, gs, t, env, sec, false);
    }

    private static void emitJaggedGroundSnakesTex(Level level, BufferBuilder bb, Matrix4f mat, Vec3 camPos,
                                                  GroundSnakesVfx gs, float t, float env, float sec) {
        emitJaggedGroundSnakesInternal(level, bb, mat, camPos, gs, t, env, sec, true);
    }

    private static void emitJaggedGroundSnakesInternal(Level level, BufferBuilder bb, Matrix4f mat, Vec3 camPos,
                                                       GroundSnakesVfx gs, float t, float env, float sec, boolean texturedBrightPass) {
        int snakeCount = 12;
        int secTick = Mth.floor(sec * 20.0f);
        Vec3 upVec = new Vec3(0, 1, 0);

        int rCol = texturedBrightPass ? 236 : 36;
        int gCol = texturedBrightPass ? 244 : 52;
        int bCol = texturedBrightPass ? 255 : 138;

        for (int sIdx = 0; sIdx < snakeCount; sIdx++) {
            float delay = hash2(sIdx, (int)gs.seed) * .089f;
            float speedScale = .85f + .42f*hash2(sIdx+777,(int)gs.seed);
            float localT = Mth.clamp((t - delay) / (1.0f - delay), 0.0f, 1.0f);
            if (localT <= 0.01f) continue;

            float curAng = (sIdx / (float) snakeCount) * Mth.TWO_PI
                    + (hash2(sIdx * 17, (int) (gs.seed & 0xFFFF)) - 0.5f) * 0.45f;
            double wx = gs.ox;
            double wz = gs.oz;
            int totalSteps = 28;
            float stepLen = Mth.clamp(gs.radius, 9f, 25f) * 1.22f / totalSteps;
            float headF = Math.min(1.0f, localT * 1.15f * speedScale) * totalSteps;
            float tailF = Math.max(0.0f, headF - 16.0f);

            Vec3 prev = null;
            Vec3 headCam = null;
            Vec3 headDir = null;
            for (int k = 0; k <= totalSteps; k++) {
                float deltaAng = (hash2(sIdx * 97 + k * 31, (int) ((gs.seed >>> 16) & 0xFFFF)) - 0.5f) * 0.88f;
                curAng += deltaAng;
                double j1 = (hash2(k * 13 + secTick, sIdx * 19) - 0.5) * 0.58;
                double nx = wx + Math.cos(curAng) * stepLen + Math.cos(curAng + 1.57) * j1;
                double nz = wz + Math.sin(curAng) * stepLen + Math.sin(curAng + 1.57) * j1;
                wx += Math.cos(curAng) * stepLen;
                wz += Math.sin(curAng) * stepLen;

                if (k < Math.floor(tailF) || k > Math.ceil(headF)) {
                    continue;
                }
                float u = Mth.clamp((k - tailF) / Math.max(1.0f, headF - tailF), 0.0f, 1.0f);
                double wy = sampleTerrainSurfaceY(level, nx, gs.oy, nz) + 0.14;
                Vec3 cur = new Vec3(nx - camPos.x, wy - camPos.y, nz - camPos.z);

                if (prev != null) {
                    Vec3 dir = cur.subtract(prev);
                    if (dir.lengthSqr() > 1e-6) {
                        Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
                        if (side.lengthSqr() < 1e-5) side = new Vec3(1, 0, 0);
                        side = side.normalize();
                        // The ribbon shader tapers both ends. Use one continuous UV interval across
                        // the entire moving length, keeping the head away from its discard zone.
                        float thickness = texturedBrightPass ? (.085f + .104f * u) : (.28f + .31f * u);
                        float u0 = .09f + .74f * Math.max(0, u - 1 / Math.max(1, headF - tailF));
                        float u1 = .09f + .74f * u;
                        int a = Math.round((texturedBrightPass ? 248 : 165) * env * (0.35f + 0.65f * u));
                        emitRibbonSeg(bb, mat, prev, cur, side, thickness, thickness * 1.04f, u0, u1, rCol, gCol, bCol, a);
                        emitRibbonSeg(bb, mat, prev, cur, upVec, thickness * 0.72f, thickness * 0.76f, u0, u1, rCol, gCol, bCol, a);
                        if (texturedBrightPass && k % 4 == 0) {
                            float forkSign = ((k + sIdx) & 1) == 0 ? 1.0f : -1.0f;
                            Vec3 forkEnd = cur.add(side.scale(forkSign * (1.8f + hash2(k, sIdx) * 1.5f))).add(0.0, 0.55, 0.0);
                            emitRecursiveFractalBolt(bb, mat, cur, forkEnd, 4, 0.36f, 0.055f, 0.014f, gs.seed + sIdx * 13L + k, sec,
                                    185, 222, 255, Math.round(215 * env), 1);
                        }
                        headCam = cur;
                        headDir = dir.normalize();
                    }
                }
                prev = cur;
            }
            if (texturedBrightPass && headCam != null && headDir != null) {
                Vec3 hSide = new Vec3(-headDir.z, 0.0, headDir.x);
                if (hSide.lengthSqr() < 1e-5) hSide = new Vec3(1, 0, 0);
                hSide = hSide.normalize();
                emitRibbonSeg(bb, mat, headCam, headCam.add(headDir.scale(0.75)), hSide,
                        0.23f, 0.015f, .16f, .95f, 255, 255, 255, Math.round(248 * env));
                emitRibbonSeg(bb, mat, headCam.add(0,-.07,0), headCam.add(headDir.scale(.49)).add(0,.32,0), hSide,
                        .31f, .065f, .15f, .9f, 207, 239, 255, Math.round(225*env));
            }
        }
    }

    private static Vec3 evalDragonDive(Vec3 start, Vec3 end, float u, float time, long seed) {
        // Keep the final tangent pointed into the target. Before that, the spine
        // bends through a wind-blown S-curve instead of spinning around the head.
        double depth = u * (.53 + .47*u);
        Vec3 base = start.lerp(end, depth);
        double env = Math.sin(u * Math.PI) * (1.0 - smoothstep(.71f,1f,u));
        double drift = u*10.2 - time*6.4 + (seed & 7);
        return base.add(Math.sin(drift)*5.8*env, Math.sin(7.2*u)*2.6*env,
                Math.cos(drift*.81 + (seed & 15))*5.1*env);
    }

    private static void emitRecursiveFractalBolt(BufferBuilder bb, Matrix4f mat, Vec3 start, Vec3 end,
                                                 int steps, float jitterAmp, float hw0, float hw1, long seed, float sec,
                                                 int r, int g, int b, int a, int branchDepth) {
        Vec3 prev = start;
        Vec3 dir = end.subtract(start);
        Vec3 perpA = dir.cross(new Vec3(0, 1, 0));
        if (perpA.lengthSqr() < 1e-5) perpA = new Vec3(1, 0, 0);
        perpA = perpA.normalize();
        Vec3 perpB = dir.normalize().cross(perpA).normalize();
        int secTick = Mth.floor(sec * 18.0f);

        for (int i = 1; i <= steps; i++) {
            float u = i / (float) steps;
            Vec3 cur = start.lerp(end, u);
            if (i < steps) {
                float j1 = (hash2(i * 17 + secTick, (int) (seed & 0xFFFF)) - 0.5f) * 2.0f * jitterAmp;
                float j2 = (hash2(i * 31 + secTick, (int) ((seed >>> 16) & 0xFFFF)) - 0.5f) * 2.0f * jitterAmp;
                cur = cur.add(perpA.scale(j1)).add(perpB.scale(j2));
            }
            float wA = Mth.lerp((i - 1) / (float) steps, hw0, hw1);
            float wB = Mth.lerp(u, hw0, hw1);
            emitRibbonSeg(bb, mat, prev, cur, perpA, wA, wB, 0f, 1f, r, g, b, a);
            if (branchDepth > 0 && i == steps / 2) {
                Vec3 subEnd = cur.add(perpA.scale(1.8f * (hash2(i, (int) seed) - 0.5f)))
                        .add(perpB.scale(1.5f)).add(dir.scale(0.32));
                emitRecursiveFractalBolt(bb, mat, cur, subEnd, 3, jitterAmp * 0.55f,
                        wB * 0.65f, 0.008f, seed ^ 0x5A5A, sec, r, g, b, Math.round(a * 0.72f), branchDepth - 1);
            }
            prev = cur;
        }
    }

    private static double sampleTerrainSurfaceY(Level level, double wx, double refY, double wz) {
        BlockPos bp = BlockPos.containing(wx, refY, wz);
        if (!level.isLoaded(bp)) return refY;
        int hm = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ());
        if (Math.abs(hm - refY) <= 8.0) return hm;
        for (int dy = 3; dy >= -4; dy--) {
            BlockPos probe = new BlockPos(bp.getX(), Mth.floor(refY) + dy, bp.getZ());
            if (!level.getBlockState(probe).getCollisionShape(level, probe).isEmpty()) {
                return probe.getY() + 1.0;
            }
        }
        return refY;
    }

    private static void emitRibbonSeg(BufferBuilder bb, Matrix4f mat, Vec3 p0, Vec3 p1, Vec3 sideDir,
                                      float hw0, float hw1, float u0, float u1,
                                      int r, int g, int b, int a) {
        Vec3 o0 = sideDir.scale(hw0);
        Vec3 o1 = sideDir.scale(hw1);
        Meshes.vertex(bb, mat, (float) (p0.x - o0.x), (float) (p0.y - o0.y), (float) (p0.z - o0.z))
                .setColor(r, g, b, a).setUv(u0, 0f);
        Meshes.vertex(bb, mat, (float) (p0.x + o0.x), (float) (p0.y + o0.y), (float) (p0.z + o0.z))
                .setColor(r, g, b, a).setUv(u0, 1f);
        Meshes.vertex(bb, mat, (float) (p1.x + o1.x), (float) (p1.y + o1.y), (float) (p1.z + o1.z))
                .setColor(r, g, b, a).setUv(u1, 1f);
        Meshes.vertex(bb, mat, (float) (p1.x - o1.x), (float) (p1.y - o1.y), (float) (p1.z - o1.z))
                .setColor(r, g, b, a).setUv(u1, 0f);
    }

    private static void emitTexturedQuad(BufferBuilder bb, Matrix4f mat, float halfSize, int r, int g, int b, int a) {
        Meshes.vertex(bb, mat, -halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(0f, 0f);
        Meshes.vertex(bb, mat, halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(1f, 0f);
        Meshes.vertex(bb, mat, halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(1f, 1f);
        Meshes.vertex(bb, mat, -halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(0f, 1f);
    }

    private static float hash2(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0xFFFF) / 65535.0f;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}

package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.shader.ModShaders;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Branching thunder dragon, cloud discharges and terrain-following electric snakes. */
public final class CalligraphyLightningVfx {

    static final class DragonVfx {
        final int targetEntityId;
        final double tx;
        final double ty;
        final double tz;
        final long seed;
        final long startMs;
        final long durationMs;
        long impactMs;
        float phase(long now) {
            if (impactMs != 0) return Math.min(1f, .52f + (now-impactMs)/(float)durationMs);
            return Mth.clamp((now-startMs)/(float)durationMs,0f,.514f);
        }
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
            return impactMs == 0 ? now - startMs > durationMs : phase(now) >= 1f;
        }
    }

    record GroundSnakesVfx(double ox, double oy, double oz, float radius,
                                   long seed, long startMs, long durationMs, GroundCurrent paths) {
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
        for (var old : SNAKES) if (old.seed == seed) return;
        for (var dragon : DRAGONS) {
            if (dragon.seed != seed) continue;
            dragon.lastX = ox;
            dragon.lastY = oy;
            dragon.lastZ = oz;
            dragon.impactMs = now;
        }
        SNAKES.add(new GroundSnakesVfx(ox, oy, oz, radius, seed, now, durMs, new GroundCurrent()));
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
                float t = ld.phase(now);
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
        if (DRAGONS.isEmpty() || mc.level == null || com.abovethememe.photo.Viewer.backdrop()) return;
        sky(mc,pose,camPos,now,DRAGONS.get(0));
    }

    static void sky(Minecraft mc,PoseStack pose,Vec3 camPos,long now,DragonVfx active) {
        ShaderInstance rawSkyShader = ModShaders.stormCloudCanopy;
        boolean useCustom = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawSkyShader);
        boolean shaderPack = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
        if (!useCustom && !shaderPack) return;

        float t = active.phase(now);
        float sec = (now % 120000L) * 0.001f;
        Vec3 stormTarget = new Vec3(active.lastX + 9.0, active.lastY + 27.0, active.lastZ - 7.0).subtract(camPos);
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

    public static void renderWorld(Minecraft mc, PoseStack pose, Vec3 camPos, float pt, long now) {
        if (com.abovethememe.photo.Viewer.backdrop()) return;
        render(mc,pose,camPos,pt,now,DRAGONS,SNAKES);
    }

    static void render(Minecraft mc,PoseStack pose,Vec3 camPos,float pt,long now,
                       List<DragonVfx> dragons,List<GroundSnakesVfx> snakes) {
        if ((dragons.isEmpty() && snakes.isEmpty()) || mc.level == null) return;
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance rawRibbon = ModShaders.volumetricRibbonGlow;
        ShaderInstance rawFireScorch = ModShaders.volumetricFireShell;
        ShaderInstance ribbonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawRibbon) ? rawRibbon : null;
        ShaderInstance fireScorchShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawFireScorch) ? rawFireScorch : null;
        boolean shaderPack = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();

        ShaderInstance dragon = ModShaders.lightningDragon;
        boolean custom = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(dragon);
        boolean low = com.abovethememe.config.ClientConfig.getVfxDensityMultiplier() < .6f;
        for (DragonVfx ld : dragons) {
            float t = ld.phase(now);
            if (t >= 0.78f) continue;
            float dragonFade = t <= 0.52f ? smoothstep(0.0f, 0.08f, t) : smoothstep(0.78f, 0.52f, t);
            if (dragonFade <= 0.01f) continue;

            Vec3 strike = resolveStrikePos(mc.level, ld, t, pt);
            Vec3 cloudOrigin = strike.add(9.0, 27.0, -7.0);
            float[] span = computeSpineParams(t);

            int segs = low ? 32 : 52;
            Vec3[] spine = new Vec3[segs + 1];
            for (int i = 0; i <= segs; i++) {
                float localU = i / (float) segs;
                float u = Mth.lerp(localU, span[0], span[1]);
                spine[i] = evalDragonDive(cloudOrigin, strike, u, t, ld.seed);
            }

            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (custom) {
                dragon.safeGetUniform("Charge").set(smoothstep(.37f,.52f,t));
                RenderSystem.setShader(() -> dragon);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLightningArcId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f idMat = pose.last().pose();

            BufferBuilder arcs = bb;
            ThunderDragon.draw(spine, t, ld.seed, low, (from, to, w0, w1, tint, power) -> {
                Vec3 a = from.subtract(camPos), b = to.subtract(camPos);
                Vec3 side = b.subtract(a).cross(a).normalize();
                if (side.lengthSqr() < 1.e-6) return;
                // The pack adds bloom to both passes. Keep the forks legible against a bright sky.
                int alpha = Math.round((custom ? 255 : 204)*dragonFade*power);
                emitRibbonSeg(arcs, idMat, a, b, side, w0, w1, .2f, .8f,
                        tint >> 16, tint >> 8 & 255, tint & 255, alpha);
                if (!custom) {
                    // A pack owns the fragment shader. Trace the hot core on the identical path.
                    emitRibbonSeg(arcs, idMat, a, b, side, w0*.47f, w1*.47f, .2f, .8f,
                            217, 249, 255, alpha);
                }
            });

            // 8 Recursive Sky-to-Dragon-to-Air Fractal Lightning Arcs
            for (int b = 0; b < 8; b++) {
                int anchorIdx = 1 + b * segs / 17;
                Vec3 a0 = spine[anchorIdx].subtract(camPos);
                float bang = b * 2.15f + sec * 3.4f + (ld.seed & 15);
                Vec3 bEnd = a0.add(Math.cos(bang) * 8.2, -2.8 + Math.sin(bang * 1.7f) * 4.0, Math.sin(bang) * 8.2);
                emitRecursiveFractalBolt(bb, idMat, a0, bEnd, 7, 0.95f, 0.24f, 0.048f, ld.seed + b * 97L, sec,
                        75, 130, 255, Math.round(142 * dragonFade), 2);
            }

            // Upward stepped ground leader arcs before strike impact
            if (t > 0.30f && t < 0.55f) {
                Vec3 tCam = strike.subtract(camPos);
                float leaderFade = smoothstep(.30f,.44f,t)*(1.0f-smoothstep(.50f,.55f,t));
                for (int pIdx = 0; pIdx < 6; pIdx++) {
                    float ang = (pIdx / 6.0f) * Mth.TWO_PI + sec * 1.3f;
                    Vec3 groundStart = tCam.add(Math.cos(ang) * 6.2, -0.5, Math.sin(ang) * 6.2);
                    Vec3 skyReach = tCam.add(Math.cos(ang) * 0.8, 4.5 + 6.0 * t, Math.sin(ang) * 0.8);
                    emitRecursiveFractalBolt(bb, idMat, groundStart, skyReach, 6, 0.55f, 0.18f, 0.036f, ld.seed ^ pIdx, sec,
                            81, 157, 255, Math.round(131 * leaderFade), 1);
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

        }

        // Tile the scorch on solid ground and reuse each branch for both passes.
        if (!snakes.isEmpty()) {
            Matrix4f mat = pose.last().pose();

            // A. Honeycomb-Free Organic Soot Scorch Crater (ModShaders.volumetricFireShell Mode=1.0, or CharcoalEmber texture under shader packs)
            RenderSystem.defaultBlendFunc();
            for (GroundSnakesVfx gs : snakes) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float craterFade = 1.0f - smoothstep(0.68f, 1.0f, t);
                if (craterFade <= 0.02f) continue;

                int count = com.abovethememe.config.ClientConfig.getVfxDensityMultiplier() < .6f ? 7 : 12;
                gs.paths.update(mc.level,now,gs.ox,gs.oy,gs.oz,gs.radius,gs.seed,count);
                if (gs.paths.soot.isEmpty()) continue;
                float r = 4.5f;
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
                    for (var tile : gs.paths.soot) {
                        float cx=(float)(tile.x()-camPos.x), cy=(float)(tile.y()+.024-camPos.y), cz=(float)(tile.z()-camPos.z);
                        float u=.5f+(float)(tile.x()-gs.ox)/(2*r), v=.5f+(float)(tile.z()-gs.oz)/(2*r);
                        Meshes.vertex(bb, mat, cx, cy, cz).setColor(115, 200, 255, ca).setUv(u, v);
                        Meshes.vertex(bb, mat, cx+1, cy, cz).setColor(115, 200, 255, ca).setUv(u+1f/(2*r), v);
                        Meshes.vertex(bb, mat, cx+1, cy, cz+1).setColor(115, 200, 255, ca).setUv(u+1f/(2*r), v+1f/(2*r));
                        Meshes.vertex(bb, mat, cx, cy, cz+1).setColor(115, 200, 255, ca).setUv(u, v+1f/(2*r));
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
                }
            }

            // Broad, dim haze beneath the white cores.
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(0.25f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLightningArcId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (GroundSnakesVfx gs : snakes) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.06f, t) * (1.0f - smoothstep(0.62f, 1.0f, t));
                emitCurrent(bb, mat, camPos, gs, t, env, false);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            // B. Bright cores follow exactly the same clipped paths as the haze.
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
            for (GroundSnakesVfx gs : snakes) {
                float t = Mth.clamp((now - gs.startMs) / (float) gs.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.06f, t) * (1.0f - smoothstep(0.62f, 1.0f, t));

                emitCurrent(bb, mat, camPos, gs, t, env, true);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

        }
    }

    static float[] computeSpineParams(float t) {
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
                Vec3 live = e.getPosition(pt).add(0.0, e.getBbHeight() * 0.4, 0.0);
                ld.lastX = live.x;
                ld.lastY = live.y;
                ld.lastZ = live.z;
                return live;
            }
        }
        return new Vec3(ld.lastX, ld.lastY, ld.lastZ);
    }

    // ---------- Jagged Ground Electric Snakes & Recursive Fractal Bolts ----------

    private static void emitCurrent(BufferBuilder bb, Matrix4f mat, Vec3 eye,
                                    GroundSnakesVfx gs, float t, float env, boolean bright) {
        if (env <= .001f) return;
        for (var trail : gs.paths.trails) {
            double head = Math.min(37, (t - trail.delay()) * 42 * trail.speed());
            for (var edge : trail.segments()) {
                double life = head-edge.begin();
                if (life <= 0) continue;
                double travel = edge.end()-edge.begin();
                double lit = Math.min(1,life/travel);
                double residual = .5+.5*Math.cos(2*Math.PI*(t*86/8-edge.begin()*.055));
                double power = Math.max(Math.exp(-life*.10),(.18+.61*residual)*Math.exp(-life*.034));
                float intensity = (float) (power * env * (edge.fork()?.73:1));
                if (intensity < .028f) continue;
                Vec3 start = edge.from().subtract(eye).add(0,.063,0);
                Vec3 end = edge.from().lerp(edge.to(),lit).subtract(eye).add(0,.063,0);
                Vec3 dir = end.subtract(start);
                if (dir.lengthSqr()<1e-9) continue;
                Vec3 side = dir.cross(start).normalize();
                if (side.lengthSqr()<1.e-6) continue;
                float width = (bright?.105f:.246f)*(edge.fork()?.56f:1f)*(.55f+.45f*intensity);
                float u = .1f + .74f*(float)(edge.begin()/38);
                float v = .1f + .74f*(float)((edge.begin()+travel*lit)/38);
                emitRibbonSeg(bb,mat,start,end,side,width,width,u,v,bright?217:45,bright?241:85,
                        bright?255:179,Math.round((bright?255:152)*intensity));
            }
        }
    }

    static Vec3 evalDragonDive(Vec3 start, Vec3 end, float u, float time, long seed) {
        // Keep the final tangent pointed into the target. Before that, the spine
        // bends through a wind-blown S-curve instead of spinning around the head.
        double depth = u * (.53 + .47*u);
        // Leave room for the four-block fork at the leading end of the discharge.
        Vec3 neckEnd = end.add(start.subtract(end).normalize().scale(4.06));
        Vec3 base = start.lerp(neckEnd, depth);
        double env = Math.sin(u * Math.PI) * (1.0 - smoothstep(.71f,1f,u));
        double drift = u*9.0 - time*5.0 + (seed & 7);
        return base.add(Math.sin(drift)*6.6*env, Math.sin(7.2*u)*3.2*env,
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
            emitRibbonSeg(bb, mat, prev, cur, perpA, wA, wB, .2f, .8f, r, g, b, a);
            if (branchDepth > 0 && i == steps / 2) {
                Vec3 subEnd = cur.add(perpA.scale(1.8f * (hash2(i, (int) seed) - 0.5f)))
                        .add(perpB.scale(1.5f)).add(dir.scale(0.32));
                emitRecursiveFractalBolt(bb, mat, cur, subEnd, 3, jitterAmp * 0.55f,
                        wB * 0.65f, 0.008f, seed ^ 0x5A5A, sec, r, g, b, Math.round(a * 0.72f), branchDepth - 1);
            }
            prev = cur;
        }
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

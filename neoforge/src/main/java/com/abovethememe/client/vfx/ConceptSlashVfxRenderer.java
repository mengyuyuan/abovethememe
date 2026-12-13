package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.network.ConceptSlashPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class ConceptSlashVfxRenderer {
    private static final int MAX_ACTIVE = 36;

    private record SlashArc(
            double x, double y, double z,
            float dirX, float dirY, float dirZ,
            float nx, float ny, float nz,
            float radius,
            int colorArgb,
            int style,
            long spawnMs,
            long durationMs,
            Object ownerKey
    ) {
    }

    private static final List<SlashArc> ACTIVE_SLASHES = new CopyOnWriteArrayList<>();
    private static final Object[] CHAIN_OWNER_KEYS = new Object[]{
            new Object(), new Object(), new Object(), new Object(),
            new Object(), new Object(), new Object(), new Object()
    };
    private static int chainOwnerCursor = 0;
    private static volatile long lastIafLightningActiveMs = 0L;
    private static long lastLightningUpdateGameTime = Long.MIN_VALUE;

    public static void spawn(double x, double y, double z,
                             float dirX, float dirY, float dirZ,
                             float nx, float ny, float nz,
                             float radius, int colorArgb) {
        spawn(x, y, z, dirX, dirY, dirZ, nx, ny, nz, radius, colorArgb, ConceptSlashPacket.STYLE_SPATIAL_CLEAVE);
    }

    public static void spawn(double x, double y, double z,
                             float dirX, float dirY, float dirZ,
                             float nx, float ny, float nz,
                             float radius, int colorArgb, int style) {
        if (!(Math.abs(x) <= 3.1e7 && Math.abs(y) <= 3.1e7 && Math.abs(z) <= 3.1e7)
                || !Float.isFinite(radius) || !Float.isFinite(dirX + dirY + dirZ + nx + ny + nz)
                || style < 0 || style > ConceptSlashPacket.STYLE_GUARDIAN_LASER) return;
        if (style == ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH
                || style == ConceptSlashPacket.STYLE_DRAGON_ICE_BREATH) {
            spawnDragonBreathConeParticles(x, y, z, dirX, dirY, dirZ, radius,
                    style == ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH);
            return;
        }
        if (style == ConceptSlashPacket.STYLE_IAF_HYDRA_BREATH
                || style == ConceptSlashPacket.STYLE_IAF_SERPENT_BUBBLE) {
            spawnIafBurstParticles(x, y, z, dirX, dirY, dirZ,
                    style == ConceptSlashPacket.STYLE_IAF_HYDRA_BREATH);
            return;
        }

        long now = System.currentTimeMillis();
        float clampedRadius = Mth.clamp(radius, 1.2f, isAfterParticlesBeamStyle(style) ? 512f : 64f);

        if (style == ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM && Math.abs(nz) < 0.5f) {
            for (int i = 0; i < ACTIVE_SLASHES.size(); i++) {
                SlashArc existing = ACTIVE_SLASHES.get(i);
                if (existing.style() == ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
                        && Math.abs(existing.nz()) < 0.5f
                        && distSq(existing.x(), existing.y(), existing.z(), x, y, z) <= 16.0) {
                    ACTIVE_SLASHES.set(i, new SlashArc(
                            x, y, z, dirX, dirY, dirZ, nx, ny, nz,
                            clampedRadius, colorArgb, style, now, 260L, existing.ownerKey()
                    ));
                    return;
                }
            }
        }
        if (style == ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM) {
            ACTIVE_SLASHES.removeIf(a -> a.style() == ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM
                    && distSq(a.x(), a.y(), a.z(), x, y, z) <= 20.25);
        }
        if (ACTIVE_SLASHES.size() >= MAX_ACTIVE) {
            ACTIVE_SLASHES.remove(0);
        }
        long dur = switch (style) {
            case ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM -> 220L;
            case ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM -> 260L;
            case ConceptSlashPacket.STYLE_GUARDIAN_LASER -> 420L;
            case ConceptSlashPacket.STYLE_WORLD_LAW_CUT -> 1050L;
            case ConceptSlashPacket.STYLE_TIME_FREEZE, ConceptSlashPacket.STYLE_SPACE_FOLD -> 820L;
            case ConceptSlashPacket.STYLE_BISECT_EXECUTION, ConceptSlashPacket.STYLE_RULE_SEVER -> 720L;
            default -> 580L;
        };
        Object ownerKey = style == ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM && Math.abs(nz) >= 0.5f
                ? CHAIN_OWNER_KEYS[(chainOwnerCursor++) & 7]
                : new Object();
        ACTIVE_SLASHES.add(new SlashArc(
                x, y, z, dirX, dirY, dirZ, nx, ny, nz,
                clampedRadius, colorArgb, style, now, dur, ownerKey
        ));
    }

    private static double distSq(double x0, double y0, double z0, double x1, double y1, double z1) {
        double dx = x0 - x1;
        double dy = y0 - y1;
        double dz = z0 - z1;
        return dx * dx + dy * dy + dz * dz;
    }

    private static void spawnDragonBreathConeParticles(double x, double y, double z,
                                                       float dirX, float dirY, float dirZ,
                                                       float radius, boolean isFire) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vector3f fwd = safeNorm(dirX, dirY, dirZ, new Vector3f(0.0f, 0.0f, 1.0f));
        Vector3f refUp = Math.abs(fwd.y) > 0.92f ? new Vector3f(1.0f, 0.0f, 0.0f) : new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f right = new Vector3f();
        fwd.cross(refUp, right).normalize();
        Vector3f up = new Vector3f();
        right.cross(fwd, up).normalize();

        var rng = mc.level.random;
        boolean useDirect = IafClientVfxBridge.isDirectDragonParticleAvailable();
        boolean useProxy = !useDirect && IafClientVfxBridge.isParticleAvailable();
        double reach = Mth.clamp(radius - 1.0, .2, 12.0);
        for (int i = 0; i < 28; i++) {
            double dist = (.03 + rng.nextDouble() * .97) * reach;
            float coneRadius = 0.2f + (float) dist * 0.12f;
            float angle = rng.nextFloat() * Mth.TWO_PI;
            float radial = Mth.sqrt(rng.nextFloat()) * coneRadius;
            float offR = Mth.cos(angle) * radial;
            float offU = Mth.sin(angle) * radial;
            double ox = x + fwd.x * dist + right.x * offR + up.x * offU;
            double oy = y + fwd.y * dist + right.y * offR + up.y * offU;
            double oz = z + fwd.z * dist + right.z * offR + up.z * offU;
            double speed = 0.95 + rng.nextDouble() * 0.50;
            double vx = fwd.x * speed;
            double vy = fwd.y * speed;
            double vz = fwd.z * speed;
            if (useDirect && IafClientVfxBridge.spawnDirectDragonParticle(mc, mc.level, isFire, ox, oy, oz, vx, vy, vz)) {
                continue;
            }
            if (useProxy) {
                IafClientVfxBridge.spawnDragonParticle(isFire, ox, oy, oz, vx, vy, vz, 2.0f);
            } else {
                mc.level.addParticle(isFire ? ParticleTypes.FLAME : ParticleTypes.SNOWFLAKE, ox, oy, oz, vx, vy, vz);
            }
        }
    }

    private static void spawnIafBurstParticles(double x, double y, double z,
                                               float dirX, float dirY, float dirZ,
                                               boolean isHydra) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vector3f fwd = safeNorm(dirX, dirY, dirZ, new Vector3f(0.0f, 0.0f, 1.0f));
        var rng = mc.level.random;
        boolean useIaf = isHydra ? IafClientVfxBridge.isHydraParticleAvailable() : IafClientVfxBridge.isSerpentParticleAvailable();
        for (int i = 0; i < 18; i++) {
            double spread = isHydra ? 2.2 : 0.7;
            double ox = x + (rng.nextDouble() - 0.5) * spread;
            double oy = y + (rng.nextDouble() - 0.5) * spread;
            double oz = z + (rng.nextDouble() - 0.5) * spread;
            if (useIaf) {
                if (isHydra) {
                    // EnumParticles.Hydra interprets (d1, d2, d3) as RGB tint
                    IafClientVfxBridge.spawnIafParticle(IafClientVfxBridge.PARTICLE_HYDRA,
                            ox, oy, oz, 0.1, 1.0, 0.1, 1.5f);
                } else {
                    double vx = fwd.x * 0.18 + (rng.nextDouble() - 0.5) * 0.22;
                    double vy = fwd.y * 0.18 + rng.nextDouble() * 0.16;
                    double vz = fwd.z * 0.18 + (rng.nextDouble() - 0.5) * 0.22;
                    IafClientVfxBridge.spawnIafParticle(IafClientVfxBridge.PARTICLE_SERPENT_BUBBLE,
                            ox, oy, oz, vx, vy, vz, 1.5f);
                }
            } else {
                double vx = fwd.x * 0.18 + (rng.nextDouble() - 0.5) * 0.22;
                double vy = fwd.y * 0.18 + rng.nextDouble() * 0.16;
                double vz = fwd.z * 0.18 + (rng.nextDouble() - 0.5) * 0.22;
                mc.level.addParticle(isHydra ? ParticleTypes.SNEEZE : ParticleTypes.SPLASH, ox, oy, oz, vx, vy, vz);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) ACTIVE_SLASHES.clear();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE_SLASHES.clear();
        lastIafLightningActiveMs = 0L;
        lastLightningUpdateGameTime = Long.MIN_VALUE;
        IafClientVfxBridge.resetRenderer();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                && stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            boolean useIafLightning = IafClientVfxBridge.isLightningAvailable();
            boolean hasActiveLightning = false;
            boolean hasWitherTractor = false;
            boolean hasGuardianLaser = false;
            boolean hasFallbackLightning = false;
            long clientGameTime = mc.level.getGameTime();
            boolean shouldUpdateLightningThisTick = (clientGameTime != lastLightningUpdateGameTime);

            for (SlashArc arc : ACTIVE_SLASHES) {
                if (!isAfterParticlesBeamStyle(arc.style())) {
                    continue;
                }
                long age = now - arc.spawnMs();
                if (age > arc.durationMs()) {
                    ACTIVE_SLASHES.remove(arc);
                    continue;
                }
                if (arc.style() == ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM) {
                    if (useIafLightning) {
                        if (shouldUpdateLightningThisTick) {
                            Vec3 start = new Vec3(arc.x(), arc.y(), arc.z());
                            Vector3f fwd = safeNorm(arc.dirX(), arc.dirY(), arc.dirZ(), new Vector3f(0.0f, 0.0f, 1.0f));
                            Vec3 end = start.add(fwd.x * arc.radius(), fwd.y * arc.radius(), fwd.z * arc.radius());
                            IafClientVfxBridge.updateLightning(arc.ownerKey(), start, end, event.getPartialTick().getGameTimeDeltaPartialTick(false));
                        }
                        lastIafLightningActiveMs = now;
                        hasActiveLightning = true;
                    } else {
                        hasFallbackLightning = true;
                    }
                } else if (arc.style() == ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM) {
                    hasWitherTractor = true;
                } else {
                    hasGuardianLaser = true;
                }
            }
            if (hasActiveLightning && shouldUpdateLightningThisTick) {
                lastLightningUpdateGameTime = clientGameTime;
            }

            boolean shouldRenderIafLightning = useIafLightning
                    && (hasActiveLightning || (lastIafLightningActiveMs > 0L && now - lastIafLightningActiveMs <= 650L));
            if (hasWitherTractor || hasGuardianLaser || shouldRenderIafLightning) {
                poseStack.pushPose();
                try {
                    poseStack.translate(-cam.x, -cam.y, -cam.z);
                    MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
                    if (hasWitherTractor || hasGuardianLaser) {
                        Matrix4f mat = poseStack.last().pose();
                        VertexConsumer vc = buf.getBuffer(RenderType.lightning());
                        float[] rgb = hasWitherTractor ? WitherStormClientVfxBridge.getTractorBeamColor(mc.level, event.getPartialTick().getGameTimeDeltaPartialTick(false)) : null;
                        for (SlashArc arc : ACTIVE_SLASHES) {
                            long age = now - arc.spawnMs();
                            if (age > arc.durationMs()) {
                                continue;
                            }
                            if (arc.style() == ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM && rgb != null) {
                                float fadeOut = age <= (arc.durationMs() - 80L)
                                        ? 1.0f
                                        : Mth.clamp((arc.durationMs() - age) / 80.0f, 0.0f, 1.0f);
                                emitTractorBeamFrustum(vc, mat, arc, rgb[0], rgb[1], rgb[2], fadeOut);
                            } else if (arc.style() == ConceptSlashPacket.STYLE_GUARDIAN_LASER) {
                                float t = Mth.clamp(age / (float) arc.durationMs(), 0.0f, 1.0f);
                                emitGuardianLaserBeam(vc, mat, arc, t);
                            }
                        }
                    }
                    if (shouldRenderIafLightning) {
                        IafClientVfxBridge.renderLightning(event.getPartialTick().getGameTimeDeltaPartialTick(false), poseStack, buf);
                    }
                    buf.endBatch(RenderType.lightning());
                } finally {
                    poseStack.popPose();
                }
            }

            if (hasFallbackLightning) {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
                try {
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);
                    for (SlashArc arc : ACTIVE_SLASHES) {
                        if (arc.style() != ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM) {
                            continue;
                        }
                        long age = now - arc.spawnMs();
                        if (age > arc.durationMs()) {
                            continue;
                        }
                        float t = Mth.clamp(age / (float) arc.durationMs(), 0.0f, 1.0f);
                        renderFallbackLightningBeam(poseStack, arc, cam, t, now);
                    }
                } finally {
                    RenderSystem.depthMask(true);
                    RenderSystem.enableCull();
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.disableBlend();
                }
            }
            return;
        }

        // AFTER_TRANSLUCENT_BLOCKS: Concept-Knife spatial slash arcs only
        if (ACTIVE_SLASHES.isEmpty()) {
            return;
        }
        float sec = (now % 120000L) * 0.001f;
        boolean anySlash = false;
        for (SlashArc arc : ACTIVE_SLASHES) {
            if (!isAfterParticlesBeamStyle(arc.style())) {
                anySlash = true;
                break;
            }
        }
        if (!anySlash) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        try {
            ShaderInstance rawSlash = ModShaders.conceptSpaceSlash;
            ShaderInstance rawRibbon = ModShaders.volumetricRibbonGlow;
            ShaderInstance slashShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawSlash) ? rawSlash : null;
            ShaderInstance fallbackRibbon = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(rawRibbon) ? rawRibbon : null;
            boolean shaderPackActive = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
            boolean hasTexShader = slashShader != null || fallbackRibbon != null || shaderPackActive;

            for (SlashArc arc : ACTIVE_SLASHES) {
                if (isAfterParticlesBeamStyle(arc.style())) {
                    continue;
                }
                long age = now - arc.spawnMs();
                if (age > arc.durationMs()) {
                    ACTIVE_SLASHES.remove(arc);
                    continue;
                }
                if (distSq(arc.x(), arc.y(), arc.z(), cam.x, cam.y, cam.z) > 160 * 160) continue;
                float t = Mth.clamp(age / (float) arc.durationMs(), 0.0f, 1.0f);
                if (slashShader != null) {
                    slashShader.safeGetUniform("Time").set(sec);
                    slashShader.safeGetUniform("SlashProgress").set(t);
                    slashShader.safeGetUniform("SlashMode").set(arc.style() >= ConceptSlashPacket.STYLE_RULE_SEVER ? 1.0f : 0.0f);
                    RenderSystem.setShader(() -> slashShader);
                } else if (fallbackRibbon != null) {
                    fallbackRibbon.safeGetUniform("Time").set(sec);
                    fallbackRibbon.safeGetUniform("CoreContrast").set(1.0f);
                    RenderSystem.setShader(() -> fallbackRibbon);
                } else if (shaderPackActive) {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLightningArcId());
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);
                }

                renderSlashGeometry(poseStack, arc, cam, t, sec, slashShader, hasTexShader);
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
        renderCutLayer(poseStack, cam, now);
    }

    /** A single emissive entity batch keeps the relief layer visible with both vanilla and third-party shaders. */
    private static void renderCutLayer(PoseStack poses, Vec3 cam, long now) {
        if (ACTIVE_SLASHES.isEmpty()) return;
        float quality = com.abovethememe.config.ClientConfig.getVfxDensityMultiplier();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType type = null;
        VertexConsumer out = null;
        int remaining = 4 + (int)(quality*8);
        try {
            for (int i=ACTIVE_SLASHES.size()-1; i>=0 && remaining>0; i--) {
                SlashArc arc = ACTIVE_SLASHES.get(i);
                if (arc.style() > ConceptSlashPacket.STYLE_WORLD_LAW_CUT) continue;
                double d2 = distSq(arc.x(), arc.y(), arc.z(), cam.x, cam.y, cam.z);
                float t = (now-arc.spawnMs())/(float)arc.durationMs();
                if (d2 > 96*96 || t<0 || t>=1) continue;
                if (out == null) {
                    type = RenderType.entityTranslucentEmissive(CalligraphyVfxTextures.getWhitePixelRl(), false);
                    out = buffers.getBuffer(type);
                }
                remaining--;
                Vector3f n = safeNorm(arc.nx(), arc.ny(), arc.nz(), new Vector3f(0,1,0));
                Vector3f z = projectOntoPlane(new Vector3f(arc.dirX(),arc.dirY(),arc.dirZ()),n);
                Vector3f x = n.cross(z,new Vector3f()).normalize();
                float scale = Math.min(arc.radius(),24f);
                Matrix4f local = new Matrix4f().set(
                        x.x, x.y, x.z, 0,
                        n.x, n.y, n.z, 0,
                        z.x, z.y, z.z, 0,
                        (float)(arc.x()-cam.x), (float)(arc.y()-cam.y), (float)(arc.z()-cam.z), 1);
                Matrix4f m = new Matrix4f(poses.last().pose()).mul(local).scale(scale);
                VertexConsumer dst = out;
                int seed = arc.colorArgb() ^ (int)(arc.x()*932 + arc.y()*517 + arc.z()*773);
                ConceptCutMesh.draw((u,v,w,rgb,alpha) ->
                        com.abovethememe.port.Meshes.vertex(dst,m,u,v,w).setColor(rgb>>16&255,rgb>>8&255,rgb&255,(int)(alpha*255))
                                .setUv(.5f,.5f).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                                .setLight(net.minecraft.client.renderer.LightTexture.FULL_BRIGHT).setNormal(0,1,0),
                        arc.style(),t,arc.colorArgb(),seed,d2>32*32 ? .32f : quality);
            }
        } finally {
            if (type != null && out != null) buffers.endBatch(type);
        }
    }

    private static void renderSlashGeometry(PoseStack poseStack, SlashArc arc, Vec3 cam, float t, float sec,
                                            ShaderInstance slashShader, boolean hasTexShader) {
        Vector3f normal = safeNorm(arc.nx(), arc.ny(), arc.nz(), new Vector3f(0.0f, 1.0f, 0.0f));
        Vector3f forward = projectOntoPlane(new Vector3f(arc.dirX(), arc.dirY(), arc.dirZ()), normal);
        Vector3f side = new Vector3f();
        normal.cross(forward, side).normalize();

        int cr = (arc.colorArgb() >> 16) & 0xFF;
        int cg = (arc.colorArgb() >> 8) & 0xFF;
        int cb = arc.colorArgb() & 0xFF;

        float easeOut = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        float fade = (1.0f - t) * (1.0f - smoothstep(0.55f, 1.0f, t) * 0.6f);
        // The afterimage reaches its peak just behind the swept cutting edge.
        fade *= (0.48f + .52f*smoothstep(0,.12f,t)) * (arc.style()==ConceptSlashPacket.STYLE_TIME_FREEZE?.77f:.88f);
        int baseA = Mth.clamp(Math.round(fade * 255.0f), 0, 255);
        int softA = Mth.clamp(Math.round(fade * 185.0f), 0, 255);

        poseStack.pushPose();
        BufferBuilder bb = null;
        try {
            poseStack.translate(arc.x() - cam.x, arc.y() - cam.y, arc.z() - cam.z);
            Matrix4f mat = poseStack.last().pose();
            bb = Meshes.begin(VertexFormat.Mode.QUADS, hasTexShader ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);

            switch (arc.style()) {
                case ConceptSlashPacket.STYLE_BISECT_EXECUTION -> {
                    // Massive waist-cleave void fissure disk + X-cross execution arcs
                    float r = arc.radius() * (0.75f + 0.65f * easeOut);
                    emitRibbonArc(bb, mat, forward, side, r, r * 0.48f, -155.0f, 155.0f, 36,
                            cr, cg, cb, baseA, hasTexShader);
                    emitRibbonArc(bb, mat, forward, side, r * 1.15f, r * 0.16f, -180.0f, 180.0f, 40,
                            240, 250, 255, softA, hasTexShader);
                    // Cross-diagonal cut planes
                    Vector3f diagNormA = new Vector3f(normal).mul(0.65f).add(side.x * 0.76f, side.y * 0.76f, side.z * 0.76f).normalize();
                    Vector3f diagSideA = new Vector3f();
                    diagNormA.cross(forward, diagSideA).normalize();
                    emitRibbonArc(bb, mat, forward, diagSideA, r * 1.05f, r * 0.34f, -120.0f, 120.0f, 28,
                            cr, cg, cb, baseA, hasTexShader);
                    Vector3f diagNormB = new Vector3f(normal).mul(0.65f).sub(side.x * 0.76f, side.y * 0.76f, side.z * 0.76f).normalize();
                    Vector3f diagSideB = new Vector3f();
                    diagNormB.cross(forward, diagSideB).normalize();
                    emitRibbonArc(bb, mat, forward, diagSideB, r * 1.05f, r * 0.34f, -120.0f, 120.0f, 28,
                            255, 255, 255, softA, hasTexShader);
                }
                case ConceptSlashPacket.STYLE_RULE_SEVER -> {
                    // Three intersecting holographic law-rings + radial severing blades
                    float r = arc.radius() * (0.55f + 0.75f * easeOut);
                    emitRibbonArc(bb, mat, forward, side, r, r * 0.24f, -180.0f, 180.0f, 40,
                            cr, cg, cb, baseA, hasTexShader);
                    Vector3f tiltedFwd = new Vector3f(forward).mul(0.707f).add(normal.x * 0.707f, normal.y * 0.707f, normal.z * 0.707f).normalize();
                    emitRibbonArc(bb, mat, tiltedFwd, side, r * 0.88f, r * 0.20f, -180.0f, 180.0f, 36,
                            255, 255, 255, softA, hasTexShader);
                    Vector3f tiltedSide = new Vector3f(side).mul(0.707f).add(normal.x * 0.707f, normal.y * 0.707f, normal.z * 0.707f).normalize();
                    emitRibbonArc(bb, mat, forward, tiltedSide, r * 0.82f, r * 0.18f, -180.0f, 180.0f, 36,
                            cr, cg, cb, softA, hasTexShader);
                }
                case ConceptSlashPacket.STYLE_TIME_FREEZE -> {
                    // Rotating clockwork fracture seal ring + 12 dial spokes
                    float spin = sec * 1.8f + easeOut * 1.2f;
                    Vector3f rotF = rotateAround(forward, normal, spin);
                    Vector3f rotS = new Vector3f();
                    normal.cross(rotF, rotS).normalize();
                    float r = arc.radius() * (0.50f + 0.65f * easeOut);
                    emitRibbonArc(bb, mat, rotF, rotS, r, r * 0.22f, -180.0f, 180.0f, 48,
                            cr, cg, cb, baseA, hasTexShader);
                    emitRibbonArc(bb, mat, rotF, rotS, r * 0.62f, r * 0.12f, -180.0f, 180.0f, 36,
                            210, 245, 255, softA, hasTexShader);
                    for (int h = 0; h < 12; h++) {
                        float ang = spin + (float) (h * Math.PI / 6.0);
                        Vector3f spokeDir = new Vector3f(rotF).mul(Mth.cos(ang)).add(rotS.x * Mth.sin(ang), rotS.y * Mth.sin(ang), rotS.z * Mth.sin(ang));
                        emitLinearBeam(bb, mat,
                                spokeDir.x * r * 0.20f, spokeDir.y * r * 0.20f, spokeDir.z * r * 0.20f,
                                spokeDir.x * r * 0.96f, spokeDir.y * r * 0.96f, spokeDir.z * r * 0.96f,
                                normal, r * 0.045f, 220, 248, 255, softA, hasTexShader);
                    }
                }
                case ConceptSlashPacket.STYLE_SPACE_FOLD -> {
                    // Vertical spatial dimensional rift + twin chromatic aperture rings
                    Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);
                    Vector3f riftRight = new Vector3f();
                    forward.cross(up, riftRight);
                    if (riftRight.lengthSquared() < 1e-4f) {
                        riftRight.set(1.0f, 0.0f, 0.0f);
                    } else {
                        riftRight.normalize();
                    }
                    float h = arc.radius() * (0.65f + 0.55f * easeOut);
                    emitRibbonArc(bb, mat, up, riftRight, h * 0.9f, h * 0.42f, -75.0f, 75.0f, 28,
                            cr, cg, cb, baseA, hasTexShader);
                    emitRibbonArc(bb, mat, forward, riftRight, h * 0.72f, h * 0.20f, -180.0f, 180.0f, 36,
                            255, 255, 255, softA, hasTexShader);
                }
                case ConceptSlashPacket.STYLE_WORLD_LAW_CUT -> {
                    // Colossal overhead reality fissure cutting across the horizon
                    float r = arc.radius() * (0.70f + 0.70f * easeOut);
                    emitRibbonArc(bb, mat, forward, side, r, r * 0.36f, -170.0f, 170.0f, 48,
                            cr, cg, cb, baseA, hasTexShader);
                    emitLinearBeam(bb, mat,
                            -side.x * r * 1.1f, -side.y * r * 1.1f, -side.z * r * 1.1f,
                            side.x * r * 1.1f, side.y * r * 1.1f, side.z * r * 1.1f,
                            forward, r * 0.16f, 255, 255, 255, baseA, hasTexShader);
                }
                default -> {
                    // STYLE_SPATIAL_CLEAVE: Giant 140-deg void-fissure crescent + razor plasma outer arc + fracture line
                    float r = arc.radius() * (0.68f + 0.62f * easeOut);
                    emitRibbonArc(bb, mat, forward, side, r, r * 0.44f, -135.0f, 135.0f, 36,
                            cr, cg, cb, baseA, hasTexShader);
                    emitRibbonArc(bb, mat, forward, side, r * 1.08f, r * 0.18f, -110.0f, 110.0f, 28,
                            255, 255, 255, softA, hasTexShader);
                    emitLinearBeam(bb, mat,
                            -side.x * r * 0.85f + forward.x * r * 0.35f,
                            -side.y * r * 0.85f + forward.y * r * 0.35f,
                            -side.z * r * 0.85f + forward.z * r * 0.35f,
                            side.x * r * 0.85f + forward.x * r * 0.35f,
                            side.y * r * 0.85f + forward.y * r * 0.35f,
                            side.z * r * 0.85f + forward.z * r * 0.35f,
                            normal, r * 0.10f * (1.0f - t * 0.4f), cr, cg, cb, softA, hasTexShader);
                }
            }

            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
        } finally {
            if (Meshes.building(bb)) {
                Meshes.abort();
            }
            poseStack.popPose();
        }
    }

    private static boolean isAfterParticlesBeamStyle(int style) {
        return style == ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
                || style == ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM
                || style == ConceptSlashPacket.STYLE_GUARDIAN_LASER;
    }

    private static void emitGuardianLaserBeam(VertexConsumer vc, Matrix4f mat, SlashArc arc, float t) {
        float fade = 1.0f - smoothstep(0.65f, 1.0f, t);
        if (fade <= 0.01f) {
            return;
        }
        Vector3f fwd = safeNorm(arc.dirX(), arc.dirY(), arc.dirZ(), new Vector3f(0.0f, 0.0f, 1.0f));
        Vector3f refUp = Math.abs(fwd.y) > 0.92f ? new Vector3f(1.0f, 0.0f, 0.0f) : new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f right = new Vector3f();
        fwd.cross(refUp, right).normalize();
        Vector3f up = new Vector3f();
        right.cross(fwd, up).normalize();

        float len = Math.max(1.2f, arc.radius());
        float ox = (float) arc.x(), oy = (float) arc.y(), oz = (float) arc.z();
        float tx = ox + fwd.x * len, ty = oy + fwd.y * len, tz = oz + fwd.z * len;

        // Guardian color cycle: cyan -> amber -> magenta
        float phase = (t * 1.35f) % 1.0f;
        float cr, cg, cb;
        if (phase < 0.333f) {
            float u = phase / 0.333f;
            cr = Mth.lerp(u, 0.05f, 1.0f);
            cg = Mth.lerp(u, 0.92f, 0.72f);
            cb = Mth.lerp(u, 1.0f, 0.12f);
        } else if (phase < 0.666f) {
            float u = (phase - 0.333f) / 0.333f;
            cr = Mth.lerp(u, 1.0f, 0.96f);
            cg = Mth.lerp(u, 0.72f, 0.22f);
            cb = Mth.lerp(u, 0.12f, 0.92f);
        } else {
            float u = (phase - 0.666f) / 0.334f;
            cr = Mth.lerp(u, 0.96f, 0.05f);
            cg = Mth.lerp(u, 0.22f, 0.92f);
            cb = Mth.lerp(u, 0.92f, 1.0f);
        }

        float outerW = 0.14f;
        float outerA = 0.65f * fade;
        emitLaserPlane(vc, mat, ox, oy, oz, tx, ty, tz, right, outerW, cr, cg, cb, outerA);
        emitLaserPlane(vc, mat, ox, oy, oz, tx, ty, tz, up, outerW, cr, cg, cb, outerA);

        float coreW = 0.052f;
        float coreA = 0.96f * fade;
        emitLaserPlane(vc, mat, ox, oy, oz, tx, ty, tz, right, coreW, 0.88f, 1.0f, 1.0f, coreA);
        emitLaserPlane(vc, mat, ox, oy, oz, tx, ty, tz, up, coreW, 0.88f, 1.0f, 1.0f, coreA);
    }

    private static void emitLaserPlane(VertexConsumer vc, Matrix4f mat,
                                       float ox, float oy, float oz,
                                       float tx, float ty, float tz,
                                       Vector3f widthDir, float halfW,
                                       float r, float g, float b, float a) {
        float wx = widthDir.x * halfW, wy = widthDir.y * halfW, wz = widthDir.z * halfW;
        emitDoubleSidedQuad(vc, mat,
                ox - wx, oy - wy, oz - wz,
                tx - wx, ty - wy, tz - wz,
                tx + wx, ty + wy, tz + wz,
                ox + wx, oy + wy, oz + wz,
                r, g, b, a, a);
    }

    private static void emitTractorBeamFrustum(VertexConsumer vc, Matrix4f mat, SlashArc arc,
                                               float r, float g, float b, float fadeOut) {
        if (fadeOut <= 0.005f) {
            return;
        }
        Vector3f fwd = safeNorm(arc.dirX(), arc.dirY(), arc.dirZ(), new Vector3f(0.0f, 0.0f, 1.0f));
        Vector3f refUp = Math.abs(fwd.y) > 0.92f ? new Vector3f(1.0f, 0.0f, 0.0f) : new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f right = new Vector3f();
        fwd.cross(refUp, right).normalize();
        Vector3f up = new Vector3f();
        right.cross(fwd, up).normalize();

        float len = Math.max(1.2f, arc.radius());
        float r0 = 0.16f;
        float r1 = Math.max(0.6f, len * (5.0f / 90.0f) * 1.4f);
        float a0 = 0.52f * fadeOut;
        float a1 = 0.50f * Math.max(0.15f, 1.0f - len / 90.0f) * fadeOut;

        float ox = (float) arc.x();
        float oy = (float) arc.y();
        float oz = (float) arc.z();
        float tx = ox + fwd.x * len;
        float ty = oy + fwd.y * len;
        float tz = oz + fwd.z * len;

        float p0x = ox + (right.x + up.x) * r0, p0y = oy + (right.y + up.y) * r0, p0z = oz + (right.z + up.z) * r0;
        float p1x = ox + (-right.x + up.x) * r0, p1y = oy + (-right.y + up.y) * r0, p1z = oz + (-right.z + up.z) * r0;
        float p2x = ox + (-right.x - up.x) * r0, p2y = oy + (-right.y - up.y) * r0, p2z = oz + (-right.z - up.z) * r0;
        float p3x = ox + (right.x - up.x) * r0, p3y = oy + (right.y - up.y) * r0, p3z = oz + (right.z - up.z) * r0;

        float q0x = tx + (right.x + up.x) * r1, q0y = ty + (right.y + up.y) * r1, q0z = tz + (right.z + up.z) * r1;
        float q1x = tx + (-right.x + up.x) * r1, q1y = ty + (-right.y + up.y) * r1, q1z = tz + (-right.z + up.z) * r1;
        float q2x = tx + (-right.x - up.x) * r1, q2y = ty + (-right.y - up.y) * r1, q2z = tz + (-right.z - up.z) * r1;
        float q3x = tx + (right.x - up.x) * r1, q3y = ty + (right.y - up.y) * r1, q3z = tz + (right.z - up.z) * r1;

        emitDoubleSidedQuad(vc, mat, p0x, p0y, p0z, p1x, p1y, p1z, p2x, p2y, p2z, p3x, p3y, p3z, r, g, b, a0, a0);
        emitDoubleSidedQuad(vc, mat, p0x, p0y, p0z, p1x, p1y, p1z, q1x, q1y, q1z, q0x, q0y, q0z, r, g, b, a0, a1);
        emitDoubleSidedQuad(vc, mat, p1x, p1y, p1z, p2x, p2y, p2z, q2x, q2y, q2z, q1x, q1y, q1z, r, g, b, a0, a1);
        emitDoubleSidedQuad(vc, mat, p2x, p2y, p2z, p3x, p3y, p3z, q3x, q3y, q3z, q2x, q2y, q2z, r, g, b, a0, a1);
        emitDoubleSidedQuad(vc, mat, p3x, p3y, p3z, p0x, p0y, p0z, q0x, q0y, q0z, q3x, q3y, q3z, r, g, b, a0, a1);
    }

    private static void emitDoubleSidedQuad(VertexConsumer vc, Matrix4f mat,
                                            float x0, float y0, float z0,
                                            float x1, float y1, float z1,
                                            float x2, float y2, float z2,
                                            float x3, float y3, float z3,
                                            float r, float g, float b, float a01, float a23) {
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a01);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a01);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, a23);
        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, a23);

        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, a23);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, a23);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a01);
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a01);
    }

    private static void renderFallbackLightningBeam(PoseStack poseStack, SlashArc arc, Vec3 cam, float t, long now) {
        Vector3f fwd = safeNorm(arc.dirX(), arc.dirY(), arc.dirZ(), new Vector3f(0.0f, 0.0f, 1.0f));
        Vector3f refUp = Math.abs(fwd.y) > 0.92f ? new Vector3f(1.0f, 0.0f, 0.0f) : new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f right = new Vector3f();
        fwd.cross(refUp, right).normalize();
        Vector3f up = new Vector3f();
        right.cross(fwd, up).normalize();

        float len = Math.max(1.2f, arc.radius());
        poseStack.pushPose();
        BufferBuilder bb = null;
        try {
            poseStack.translate(arc.x() - cam.x, arc.y() - cam.y, arc.z() - cam.z);
            Matrix4f mat = poseStack.last().pose();
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            float fade = (1.0f - t) * (1.0f - smoothstep(0.55f, 1.0f, t) * 0.65f);
            int outerA = Mth.clamp(Math.round(fade * 175.0f), 0, 255);
            int coreA = Mth.clamp(Math.round(fade * 250.0f), 0, 255);
            long flickerBucket = now / 45L;
            int segs = Mth.clamp(Math.round(len * 0.85f), 8, 20);

            for (int strand = 0; strand < 3; strand++) {
                float jitterScale = strand == 0 ? 0.45f : 0.95f;
                float strandLen = strand == 0 ? len : len * (strand == 1 ? 0.92f : 0.85f);
                float outerW = strand == 0 ? 0.18f : 0.10f;
                float coreW = strand == 0 ? 0.065f : 0.036f;

                float px = 0.0f, py = 0.0f, pz = 0.0f;
                for (int i = 1; i <= segs; i++) {
                    float u = i / (float) segs;
                    float env = i == segs ? 0.0f : Mth.sin(u * Mth.PI);
                    long seedBase = arc.spawnMs() * 31L ^ flickerBucket * 1315423911L ^ (strand * 977L + i * 193L);
                    float jR = hashSigned(seedBase) * jitterScale * env;
                    float jU = hashSigned(seedBase ^ 0x9E3779B97F4A7C15L) * jitterScale * env;

                    float nx = fwd.x * (u * strandLen) + right.x * jR + up.x * jU;
                    float ny = fwd.y * (u * strandLen) + right.y * jR + up.y * jU;
                    float nz = fwd.z * (u * strandLen) + right.z * jR + up.z * jU;

                    emitCrossedBeamSegment(bb, mat, px, py, pz, nx, ny, nz, right, up,
                            outerW, 0xAA, 0x55, 0xFF, outerA);
                    emitCrossedBeamSegment(bb, mat, px, py, pz, nx, ny, nz, right, up,
                            coreW, 0xF4, 0xE6, 0xFF, coreA);
                    px = nx;
                    py = ny;
                    pz = nz;
                }
            }

            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
        } finally {
            if (Meshes.building(bb)) {
                Meshes.abort();
            }
            poseStack.popPose();
        }
    }

    private static void emitCrossedBeamSegment(BufferBuilder bb, Matrix4f mat,
                                               float x0, float y0, float z0,
                                               float x1, float y1, float z1,
                                               Vector3f right, Vector3f up, float halfW,
                                               int r, int g, int b, int a) {
        if (a <= 2) {
            return;
        }
        emitLinearBeam(bb, mat, x0, y0, z0, x1, y1, z1, right, halfW, r, g, b, a, false);
        emitLinearBeam(bb, mat, x0, y0, z0, x1, y1, z1, up, halfW, r, g, b, a, false);
    }

    private static float hashSigned(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return ((z & 0xFFFFL) / 32767.5f) - 1.0f;
    }

    private static void emitRibbonArc(BufferBuilder bb, Matrix4f mat, Vector3f forward, Vector3f side,
                                      float outerRadius, float thickness, float startDeg, float endDeg, int segs,
                                      int r, int g, int b, int a, boolean withUv) {
        if (a <= 2) {
            return;
        }
        float startRad = (float) Math.toRadians(startDeg);
        float endRad = (float) Math.toRadians(endDeg);
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            float a0 = Mth.lerp(u0, startRad, endRad);
            float a1 = Mth.lerp(u1, startRad, endRad);
            float taper0 = (endDeg - startDeg >= 355.0f) ? 1.0f : Mth.sin(u0 * Mth.PI);
            float taper1 = (endDeg - startDeg >= 355.0f) ? 1.0f : Mth.sin(u1 * Mth.PI);

            float rOut0 = outerRadius;
            float rOut1 = outerRadius;
            float rIn0 = Math.max(0.08f, outerRadius - thickness * Math.max(0.15f, taper0));
            float rIn1 = Math.max(0.08f, outerRadius - thickness * Math.max(0.15f, taper1));

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float ox0 = (forward.x * c0 + side.x * s0) * rOut0;
            float oy0 = (forward.y * c0 + side.y * s0) * rOut0;
            float oz0 = (forward.z * c0 + side.z * s0) * rOut0;

            float ox1 = (forward.x * c1 + side.x * s1) * rOut1;
            float oy1 = (forward.y * c1 + side.y * s1) * rOut1;
            float oz1 = (forward.z * c1 + side.z * s1) * rOut1;

            float ix0 = (forward.x * c0 + side.x * s0) * rIn0;
            float iy0 = (forward.y * c0 + side.y * s0) * rIn0;
            float iz0 = (forward.z * c0 + side.z * s0) * rIn0;

            float ix1 = (forward.x * c1 + side.x * s1) * rIn1;
            float iy1 = (forward.y * c1 + side.y * s1) * rIn1;
            float iz1 = (forward.z * c1 + side.z * s1) * rIn1;

            putVert(bb, mat, ox0, oy0, oz0, r, g, b, a, u0, 1.0f, withUv);
            putVert(bb, mat, ox1, oy1, oz1, r, g, b, a, u1, 1.0f, withUv);
            putVert(bb, mat, ix1, iy1, iz1, r, g, b, a, u1, 0.0f, withUv);
            putVert(bb, mat, ix0, iy0, iz0, r, g, b, a, u0, 0.0f, withUv);
        }
    }

    private static void emitLinearBeam(BufferBuilder bb, Matrix4f mat,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       Vector3f widthDir, float halfW,
                                       int r, int g, int b, int a, boolean withUv) {
        if (a <= 2) {
            return;
        }
        float wx = widthDir.x * halfW;
        float wy = widthDir.y * halfW;
        float wz = widthDir.z * halfW;
        putVert(bb, mat, x0 - wx, y0 - wy, z0 - wz, r, g, b, a, 0.0f, 0.0f, withUv);
        putVert(bb, mat, x1 - wx, y1 - wy, z1 - wz, r, g, b, a, 1.0f, 0.0f, withUv);
        putVert(bb, mat, x1 + wx, y1 + wy, z1 + wz, r, g, b, a, 1.0f, 1.0f, withUv);
        putVert(bb, mat, x0 + wx, y0 + wy, z0 + wz, r, g, b, a, 0.0f, 1.0f, withUv);
    }

    private static void putVert(BufferBuilder bb, Matrix4f mat, float x, float y, float z,
                                int r, int g, int b, int a, float u, float v, boolean withUv) {
        if (withUv) {
            Meshes.vertex(bb, mat, x, y, z).setColor(r, g, b, a).setUv(u, v);
        } else {
            Meshes.vertex(bb, mat, x, y, z).setColor(r, g, b, a);
        }
    }

    private static Vector3f safeNorm(float x, float y, float z, Vector3f fallback) {
        Vector3f v = new Vector3f(x, y, z);
        return v.lengthSquared() < 1e-6f ? new Vector3f(fallback) : v.normalize();
    }

    private static Vector3f projectOntoPlane(Vector3f vec, Vector3f normal) {
        float dot = vec.dot(normal);
        Vector3f p = new Vector3f(vec).sub(normal.x * dot, normal.y * dot, normal.z * dot);
        if (p.lengthSquared() < 1e-6f) {
            p.set(1.0f, 0.0f, 0.0f);
            float d2 = p.dot(normal);
            p.sub(normal.x * d2, normal.y * d2, normal.z * d2);
            if (p.lengthSquared() < 1e-6f) {
                p.set(0.0f, 0.0f, 1.0f);
            }
        }
        return p.normalize();
    }

    private static Vector3f rotateAround(Vector3f v, Vector3f axis, float angleRad) {
        float c = Mth.cos(angleRad);
        float s = Mth.sin(angleRad);
        Vector3f cross = new Vector3f();
        axis.cross(v, cross);
        float dot = axis.dot(v);
        return new Vector3f(
                v.x * c + cross.x * s + axis.x * dot * (1.0f - c),
                v.y * c + cross.y * s + axis.y * dot * (1.0f - c),
                v.z * c + cross.z * s + axis.z * dot * (1.0f - c)
        ).normalize();
    }

    private static float smoothstep(float e0, float e1, float x) {
        float u = Mth.clamp((x - e0) / Math.max(1e-5f, e1 - e0), 0.0f, 1.0f);
        return u * u * (3.0f - 2.0f * u);
    }

    private static final class IafClientVfxBridge {
        static final int PARTICLE_HYDRA = 0;
        static final int PARTICLE_SERPENT_BUBBLE = 1;

        private static volatile boolean initialized;
        private static volatile boolean loggedInitError;
        private static volatile boolean loggedRuntimeError;
        private static Class<?> lightningRenderCls;
        private static volatile Object lightningRender;
        private static Method lightningUpdate;
        private static Method lightningRenderMethod;
        private static Constructor<?> boltDataCtor;
        private static Method boltDataSize;
        private static Method boltDataLifespan;
        private static Method boltDataSpawn;
        private static Object electricityInfo;
        private static Object spawnConsecutive;

        private static net.minecraft.core.particles.ParticleOptions ceFire, ceIce;
        private static Constructor<?> dragonFlameCtor;
        private static Constructor<?> dragonFrostCtor;

        private static Object iafProxy;
        private static Method spawnParticleMethod;
        private static Object enumDragonFire;
        private static Object enumDragonIce;
        private static Object enumHydra;
        private static Object enumSerpentBubble;

        private static void ensureInit() {
            if (initialized) {
                return;
            }
            initialized = true;
            if (!ModList.get().isLoaded("iceandfire")) {
                return;
            }
            try {
                Class<?> renderCls = Class.forName("com.iafenvoy.iceandfire.render.misc.LightningRenderer");
                Class<?> dataCls = Class.forName("com.iafenvoy.iceandfire.render.misc.LightningBoltData");
                Class<?> infoCls = Class.forName("com.iafenvoy.iceandfire.render.misc.LightningBoltData$BoltRenderInfo");
                Class<?> spawnFnCls = Class.forName("com.iafenvoy.iceandfire.render.misc.LightningBoltData$SpawnFunction");

                lightningRenderCls = renderCls;
                lightningRender = renderCls.getConstructor().newInstance();
                lightningUpdate = renderCls.getMethod("update", Object.class, dataCls, float.class);
                lightningRenderMethod = renderCls.getMethod("render", float.class, PoseStack.class, MultiBufferSource.class);

                boltDataCtor = dataCls.getConstructor(infoCls, Vec3.class, Vec3.class, int.class);
                boltDataSize = dataCls.getMethod("size", float.class);
                boltDataLifespan = dataCls.getMethod("lifespan", int.class);
                boltDataSpawn = dataCls.getMethod("spawn", spawnFnCls);
                electricityInfo = infoCls.getField("ELECTRICITY").get(null);
                try {
                    spawnConsecutive = spawnFnCls.getField("CONSECUTIVE").get(null);
                } catch (Throwable t) {
                    logInitOnce("IAF SpawnFunction.CONSECUTIVE", t);
                    spawnConsecutive = spawnFnCls.getField("NO_DELAY").get(null);
                }
            } catch (Throwable t) {
                lightningRender = null;
                logInitOnce("IAF LightningRender", t);
            }
            try {
                ceFire=dragonOptions("DragonFlameParticleType");
                ceIce=dragonOptions("DragonFrostParticleType");
                return;
            } catch (ReflectiveOperationException | LinkageError | ClassCastException unsupported) {
                ceFire=null;
                ceIce=null;
            }
            try {
                Class<?> flameCls = Class.forName("com.github.alexthe666.iceandfire.client.particle.ParticleDragonFlame");
                Class<?> frostCls = Class.forName("com.github.alexthe666.iceandfire.client.particle.ParticleDragonFrost");
                dragonFlameCtor = flameCls.getConstructor(ClientLevel.class,
                        double.class, double.class, double.class, double.class, double.class, double.class, float.class);
                dragonFrostCtor = frostCls.getConstructor(ClientLevel.class,
                        double.class, double.class, double.class, double.class, double.class, double.class, float.class);
            } catch (Throwable t) {
                dragonFlameCtor = null;
                dragonFrostCtor = null;
                logInitOnce("IAF ParticleDragonFlame/Frost", t);
            }
            try {
                Class<?> iafCls = Class.forName("com.github.alexthe666.iceandfire.IceAndFire");
                Class<?> proxyCls = Class.forName("com.github.alexthe666.iceandfire.CommonProxy");
                Class<?> enumCls = Class.forName("com.github.alexthe666.iceandfire.enums.EnumParticles");
                Field proxyField = iafCls.getField("PROXY");
                iafProxy = proxyField.get(null);
                spawnParticleMethod = proxyCls.getMethod("spawnParticle", enumCls,
                        double.class, double.class, double.class, double.class, double.class, double.class, float.class);
                enumDragonFire = enumCls.getField("DragonFire").get(null);
                enumDragonIce = enumCls.getField("DragonIce").get(null);
                enumHydra = enumCls.getField("Hydra").get(null);
                enumSerpentBubble = enumCls.getField("Serpent_Bubble").get(null);
            } catch (Throwable t) {
                iafProxy = null;
                spawnParticleMethod = null;
                logInitOnce("IAF EnumParticles", t);
            }
        }

        private static void logInitOnce(String component, Throwable t) {
            if (!loggedInitError) {
                loggedInitError = true;
                AboveTheMemeMod.LOGGER.warn("Failed to initialize {} reflection bridge: {}", component, t.toString());
            }
        }

        private static void logRuntimeOnce(String op, Throwable t) {
            if (!loggedRuntimeError) {
                loggedRuntimeError = true;
                AboveTheMemeMod.LOGGER.warn("Failed during {} reflective invocation: {}", op, t.toString());
            }
        }

        static void resetRenderer() {
            if (lightningRenderCls != null) {
                try {
                    lightningRender = lightningRenderCls.getConstructor().newInstance();
                } catch (Throwable t) {
                    logRuntimeOnce("LightningRender reset", t);
                }
            }
        }

        static boolean isLightningAvailable() {
            ensureInit();
            return lightningRender != null && lightningUpdate != null && lightningRenderMethod != null
                    && boltDataCtor != null && electricityInfo != null && spawnConsecutive != null;
        }

        private static net.minecraft.core.particles.ParticleOptions dragonOptions(String name)
                throws ReflectiveOperationException {
            return (net.minecraft.core.particles.ParticleOptions)Class.forName("com.iafenvoy.iceandfire.particle."+name)
                    .getConstructor(float.class).newInstance(1f);
        }

        static boolean isDirectDragonParticleAvailable() {
            ensureInit();
            return ceFire != null && ceIce != null || dragonFlameCtor != null && dragonFrostCtor != null;
        }

        static boolean isParticleAvailable() {
            ensureInit();
            return iafProxy != null && spawnParticleMethod != null && enumDragonFire != null && enumDragonIce != null;
        }

        static boolean isHydraParticleAvailable() {
            ensureInit();
            return iafProxy != null && spawnParticleMethod != null && enumHydra != null;
        }

        static boolean isSerpentParticleAvailable() {
            ensureInit();
            return iafProxy != null && spawnParticleMethod != null && enumSerpentBubble != null;
        }

        static boolean spawnDirectDragonParticle(Minecraft mc, ClientLevel level, boolean isFire,
                                                 double x, double y, double z, double vx, double vy, double vz) {
            var options=isFire ? ceFire : ceIce;
            if (options!=null && level!=null) {
                // The CE particle provider owns its atlas and animation frames.
                level.addParticle(options,x,y,z,vx,vy,vz);
                return true;
            }
            Constructor<?> ctor = isFire ? dragonFlameCtor : dragonFrostCtor;
            if (ctor == null || level == null) {
                return false;
            }
            try {
                Object obj = ctor.newInstance(level, x, y, z, vx, vy, vz, 1.0f);
                if (obj instanceof Particle p) {
                    p.setParticleSpeed(vx, vy, vz);
                    p.scale(3.0f);
                    p.setLifetime(26);
                    mc.particleEngine.add(p);
                    return true;
                }
            } catch (Throwable t) {
                logRuntimeOnce("ParticleDragon" + (isFire ? "Flame" : "Frost") + " direct spawn", t);
            }
            return false;
        }

        static void updateLightning(Object owner, Vec3 start, Vec3 end, float partialTick) {
            if (!isLightningAvailable()) {
                return;
            }
            try {
                Object data = boltDataCtor.newInstance(electricityInfo, start, end, 15);
                boltDataSize.invoke(data, 0.10f);
                boltDataLifespan.invoke(data, 4);
                boltDataSpawn.invoke(data, spawnConsecutive);
                lightningUpdate.invoke(lightningRender, owner, data, partialTick);
            } catch (Throwable t) {
                logRuntimeOnce("LightningRender.update", t);
            }
        }

        static void renderLightning(float partialTick, PoseStack poseStack, MultiBufferSource buf) {
            if (!isLightningAvailable()) {
                return;
            }
            try {
                lightningRenderMethod.invoke(lightningRender, partialTick, poseStack, buf);
            } catch (Throwable t) {
                logRuntimeOnce("LightningRender.render", t);
            }
        }

        static void spawnDragonParticle(boolean isFire, double x, double y, double z,
                                        double vx, double vy, double vz, float scale) {
            if (!isParticleAvailable()) {
                return;
            }
            try {
                spawnParticleMethod.invoke(iafProxy, isFire ? enumDragonFire : enumDragonIce,
                        x, y, z, vx, vy, vz, scale);
            } catch (Throwable t) {
                logRuntimeOnce("CommonProxy.spawnParticle(Dragon)", t);
            }
        }

        static void spawnIafParticle(int particleKind, double x, double y, double z,
                                     double vx, double vy, double vz, float scale) {
            Object enumVal = particleKind == PARTICLE_HYDRA ? enumHydra : enumSerpentBubble;
            if (iafProxy == null || spawnParticleMethod == null || enumVal == null) {
                return;
            }
            try {
                spawnParticleMethod.invoke(iafProxy, enumVal, x, y, z, vx, vy, vz, scale);
            } catch (Throwable t) {
                logRuntimeOnce("CommonProxy.spawnParticle(Iaf)", t);
            }
        }
    }

    private static final class WitherStormClientVfxBridge {
        private static final float[] FALLBACK_RGB = new float[]{128.0f / 255.0f, 77.0f / 255.0f, 204.0f / 255.0f};
        private static volatile boolean initialized;
        private static volatile boolean loggedError;
        private static Object configInstance;
        private static Method getColorSetByPhase;
        private static Method tractorBeamColor;
        private static Method tractorBeamNightColor;

        private static void ensureInit() {
            if (initialized) {
                return;
            }
            initialized = true;
            if (!ModList.get().isLoaded("witherstormmod")) {
                return;
            }
            try {
                Class<?> mgrCls = Class.forName("nonamecrackers2.witherstormmod.client.resources.WitherStormResourceConfigManager");
                Class<?> colorSetCls = Class.forName("nonamecrackers2.witherstormmod.client.resources.color.ColorSet");
                configInstance = mgrCls.getField("INSTANCE").get(null);
                getColorSetByPhase = mgrCls.getMethod("getColorSetByPhase", int.class);
                tractorBeamColor = colorSetCls.getMethod("tractorBeamColor");
                tractorBeamNightColor = colorSetCls.getMethod("tractorBeamNightColor");
            } catch (Throwable t) {
                configInstance = null;
                if (!loggedError) {
                    loggedError = true;
                    AboveTheMemeMod.LOGGER.warn("Failed to initialize WitherStorm tractor beam ColorSet bridge: {}", t.toString());
                }
            }
        }

        static float[] getTractorBeamColor(ClientLevel level, float partialTick) {
            ensureInit();
            if (configInstance == null || getColorSetByPhase == null || tractorBeamColor == null) {
                return FALLBACK_RGB;
            }
            try {
                Object colorSet = getColorSetByPhase.invoke(configInstance, 5);
                if (colorSet != null) {
                    Object dayObj = tractorBeamColor.invoke(colorSet);
                    Object nightObj = tractorBeamNightColor != null ? tractorBeamNightColor.invoke(colorSet) : dayObj;
                    if (dayObj instanceof Color dayCol) {
                        Color nightCol = nightObj instanceof Color nc ? nc : dayCol;
                        float nightFromSky = Mth.clamp(level.getSkyDarken() / 11.0f, 0.0f, 1.0f);
                        float nightFromTime = Mth.clamp((-Mth.cos(level.getTimeOfDay(partialTick) * Mth.TWO_PI) + 0.2f) * 2.5f, 0.0f, 1.0f);
                        float mix = Math.max(nightFromSky, nightFromTime);
                        return new float[]{
                                Mth.lerp(mix, dayCol.getRed() / 255.0f, nightCol.getRed() / 255.0f),
                                Mth.lerp(mix, dayCol.getGreen() / 255.0f, nightCol.getGreen() / 255.0f),
                                Mth.lerp(mix, dayCol.getBlue() / 255.0f, nightCol.getBlue() / 255.0f)
                        };
                    }
                }
            } catch (Throwable t) {
                if (!loggedError) {
                    loggedError = true;
                    AboveTheMemeMod.LOGGER.warn("Failed reading WitherStorm ColorSet tractorBeamColor: {}", t.toString());
                }
            }
            return FALLBACK_RGB;
        }
    }
}

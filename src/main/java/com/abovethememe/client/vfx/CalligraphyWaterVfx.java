package com.abovethememe.client.vfx;

import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.client.shader.OceanSubmergePostPass;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Architectural 3D OpenGL Abyssal Domain Expansion (渊海领域) for 「水」(WATER):
 * - AFTER_SOLID_BLOCKS: Cached static GPU VBO cathedral of 8 colossal weathered deepslate/prismarine monolith pillars,
 *   stepped plinths, archway ribs, terraced abyssal rim, swaying BLOCK_ATLAS kelp stalks, and RenderType.endGateway() central trench.
 * - AFTER_TRANSLUCENT_BLOCKS: Cylindrical water-curtain surge outside abyssal_ocean; Snell's Window Gerstner wave sea ceiling,
 *   abyssal execution maelstrom vortex, perimeter volumetric light shafts, and subtle cavitation micro-bubbles inside abyssal_ocean.
 */
public final class CalligraphyWaterVfx {

    private record WaterDomainVfx(int targetEntityId, double x, double y, double z, float radius, float height,
                                  long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final List<WaterDomainVfx> DOMAINS = new CopyOnWriteArrayList<>();

    private static final BufferBuilder DOMAIN_VBO_BUILDER = new BufferBuilder(1 << 18);

    @Nullable
    private static VertexBuffer domainArchitectureVbo = null;
    private static boolean vboAttempted = false;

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
        VertexBuffer toClose = domainArchitectureVbo;
        domainArchitectureVbo = null;
        vboAttempted = false;
        if (toClose != null) {
            if (RenderSystem.isOnRenderThread()) {
                toClose.close();
            } else {
                RenderSystem.recordRenderCall(toClose::close);
            }
        }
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
                float throat = 1.0f - smoothstep(2.0f, 5.0f, (float) hDist);
                best = Math.max(best, 0.72f * env * throat);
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

    // ---------- AFTER_SOLID_BLOCKS: Cached Architectural Monoliths, Seafloor Kelp & Abyssal Trench ----------

    public static void renderSolidDomainStage(Minecraft mc, RenderLevelStageEvent event,
                                              PoseStack pose, Vec3 camPos, long now) {
        if (mc.level == null) return;
        boolean inOceanDim = OceanSubmergePostPass.isInAbyssalDimension(mc);
        if (!inOceanDim && DOMAINS.isEmpty()) return;

        // A. Overworld Spectator/Caster View: 12-block Jagged Abyssal Chasm + 6 Rising/Sinking Tide Monoliths
        if (!inOceanDim) {
            Direction[] dirs = Direction.values();
            TextureAtlasSprite[] dsSprites = resolveSprites(mc, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), dirs);
            TextureAtlasSprite[] prSprites = resolveSprites(mc, Blocks.DARK_PRISMARINE.defaultBlockState(), dirs);
            TextureAtlasSprite[] obSprites = resolveSprites(mc, Blocks.OBSIDIAN.defaultBlockState(), dirs);

            for (WaterDomainVfx wd : DOMAINS) {
                float t = Mth.clamp((now - wd.startMs) / (float) wd.durationMs, 0.0f, 1.0f);
                float openScale = smoothstep(0.0f, 0.12f, t) * (1.0f - smoothstep(0.76f, 1.0f, t));
                if (openScale <= 0.02f) continue;

                // 6 Rising & Sinking Weathered Sea-Monoliths ringing the erupting abyss
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
                RenderSystem.setShaderColor(0.65f, 0.80f, 0.90f, 1.0f);
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
                BufferBuilder bb = Tesselator.getInstance().getBuilder();
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                pose.pushPose();
                try {
                    pose.translate(wd.x - camPos.x, wd.y - camPos.y, wd.z - camPos.z);
                    float ringR = 8.8f + (1.0f - openScale) * 1.4f;
                    for (int p = 0; p < 6; p++) {
                        float ang = (p / 6.0f) * Mth.TWO_PI + (wd.seed & 15) * 0.25f;
                        float px = Mth.cos(ang) * ringR;
                        float pz = Mth.sin(ang) * ringR;
                        float tiltX = -Mth.cos(ang) * 0.45f;
                        float tiltZ = -Mth.sin(ang) * 0.45f;
                        float pH = (5.4f + (p % 3) * 1.8f) * openScale;
                        emitTaperedSeaSpire(bb, pose.last().pose(), dsSprites, p % 2 == 0 ? prSprites : obSprites,
                                px, pz, tiltX, tiltZ, pH, 0.92f + (p % 2) * 0.14f);
                    }
                    BufferUploader.drawWithShader(bb.end());
                } finally {
                    pose.popPose();
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                }

                // 12-Block Jagged Central RenderType.endGateway() Abyssal Chasm below Target
                MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
                VertexConsumer portalVc = buf.getBuffer(RenderType.endGateway());
                pose.pushPose();
                try {
                    pose.translate(wd.x - camPos.x, wd.y + 0.08 - camPos.y, wd.z - camPos.z);
                    Matrix4f tMat = pose.last().pose();
                    int trenchSegs = 24;
                    float baseR = 5.8f * openScale;
                    for (int i = 0; i < trenchSegs; i++) {
                        float a0 = (i / (float) trenchSegs) * Mth.TWO_PI;
                        float a1 = ((i + 1) / (float) trenchSegs) * Mth.TWO_PI;
                        float jag0 = baseR * (0.85f + ((i % 3) * 0.14f));
                        float jag1 = baseR * (0.85f + (((i + 1) % 3) * 0.14f));
                        float x0 = Mth.cos(a0) * jag0, z0 = Mth.sin(a0) * jag0;
                        float x1 = Mth.cos(a1) * jag1, z1 = Mth.sin(a1) * jag1;
                        portalVc.vertex(tMat, 0.0f, 0.0f, 0.0f).endVertex();
                        portalVc.vertex(tMat, x0, 0.0f, z0).endVertex();
                        portalVc.vertex(tMat, x1, 0.0f, z1).endVertex();
                        portalVc.vertex(tMat, 0.0f, 0.0f, 0.0f).endVertex();
                    }
                } finally {
                    pose.popPose();
                }
                buf.endBatch(RenderType.endGateway());
            }
            return;
        }

        // B. Inside abyssal_ocean: Full Monumental Cathedral Arena VBO + Swaying Kelp + Central Chasm
        double anchorX = camPos.x;
        double anchorY = Math.min(camPos.y - 4.0, 12.0);
        double anchorZ = camPos.z;
        if (!DOMAINS.isEmpty()) {
            WaterDomainVfx primary = DOMAINS.get(0);
            anchorX = primary.x;
            anchorY = 8.0;
            anchorZ = primary.z;
        }

        if (!vboAttempted) {
            vboAttempted = true;
            domainArchitectureVbo = buildDomainArchitectureVbo(mc);
        }

        float sec = (now % 120000L) * 0.001f;

        // 1. Draw 8 Sunken Monolith Cathedral Pillars & Terraced Trench Rim via single cached GPU VBO
        if (domainArchitectureVbo != null) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(0.55f, 0.72f, 0.84f, 1.0f);
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);

            pose.pushPose();
            try {
                pose.translate(anchorX - camPos.x, anchorY - camPos.y, anchorZ - camPos.z);
                domainArchitectureVbo.bind();
                domainArchitectureVbo.drawWithShader(pose.last().pose(), event.getProjectionMatrix(), GameRenderer.getPositionColorTexShader());
                VertexBuffer.unbind();
            } finally {
                pose.popPose();
            }
        }

        // 2. Render Swaying 3D Crossed-Plane Seabed Kelp Stalks around Monolith Bases (BLOCK_ATLAS)
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(0.68f, 0.84f, 0.78f, 1.0f);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);

        TextureAtlasSprite kelpSprite = resolveBlockSprite(mc, Blocks.KELP_PLANT.defaultBlockState(), Direction.NORTH);
        if (kelpSprite != null) {
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            pose.pushPose();
            try {
                pose.translate(anchorX - camPos.x, anchorY - camPos.y, anchorZ - camPos.z);
                Matrix4f kMat = pose.last().pose();
                float u0 = kelpSprite.getU0(), u1 = kelpSprite.getU1();
                float v0 = kelpSprite.getV0(), v1 = kelpSprite.getV1();
                for (int k = 0; k < 48; k++) {
                    float a = (k / 48.0f) * Mth.TWO_PI + (k % 5) * 0.14f;
                    float dist = 12.5f + (k % 6) * 2.4f;
                    float kx = Mth.cos(a) * dist;
                    float kz = Mth.sin(a) * dist;
                    int segs = 4 + (k % 5);
                    float w = 0.42f;
                    for (int s = 0; s < segs; s++) {
                        float sway0 = Mth.sin(sec * 1.6f + k * 0.7f + s * 0.55f) * (s * 0.14f);
                        float sway1 = Mth.sin(sec * 1.6f + k * 0.7f + (s + 1) * 0.55f) * ((s + 1) * 0.14f);
                        float swayZ0 = Mth.cos(sec * 1.3f + k * 0.9f + s * 0.45f) * (s * 0.10f);
                        float swayZ1 = Mth.cos(sec * 1.3f + k * 0.9f + (s + 1) * 0.45f) * ((s + 1) * 0.10f);
                        float y0 = s * 0.95f;
                        float y1 = (s + 1) * 0.95f;
                        int lum = Math.max(42, 74 - s * 4);
                        int rCol = Math.round(lum * 0.48f);
                        int gCol = Math.round(lum * 0.96f);
                        int bCol = Math.round(lum * 0.68f);

                        bb.vertex(kMat, kx - w + sway0, y0, kz - w + swayZ0).color(rCol, gCol, bCol, 255).uv(u0, v1).endVertex();
                        bb.vertex(kMat, kx + w + sway0, y0, kz + w + swayZ0).color(rCol, gCol, bCol, 255).uv(u1, v1).endVertex();
                        bb.vertex(kMat, kx + w + sway1, y1, kz + w + sway1).color(rCol, gCol, bCol, 255).uv(u1, v0).endVertex();
                        bb.vertex(kMat, kx - w + sway1, y1, kz - w + sway1).color(rCol, gCol, bCol, 255).uv(u0, v0).endVertex();

                        bb.vertex(kMat, kx - w + sway0, y0, kz + w + swayZ0).color(rCol, gCol, bCol, 255).uv(u0, v1).endVertex();
                        bb.vertex(kMat, kx + w + sway0, y0, kz - w + swayZ0).color(rCol, gCol, bCol, 255).uv(u1, v1).endVertex();
                        bb.vertex(kMat, kx + w + sway1, y1, kz - w + sway1).color(rCol, gCol, bCol, 255).uv(u1, v0).endVertex();
                        bb.vertex(kMat, kx - w + sway1, y1, kz + w + sway1).color(rCol, gCol, bCol, 255).uv(u0, v0).endVertex();
                    }
                }
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.disableBlend();
                RenderSystem.enableCull();
            }
        }

        // 3. Central Abyssal Trench Chasm via Native RenderType.endGateway()
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer portalVc = buf.getBuffer(RenderType.endGateway());
        pose.pushPose();
        try {
            pose.translate(anchorX - camPos.x, anchorY + 0.08 - camPos.y, anchorZ - camPos.z);
            Matrix4f tMat = pose.last().pose();
            int trenchSegs = 24;
            for (int i = 0; i < trenchSegs; i++) {
                float a0 = (i / (float) trenchSegs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) trenchSegs) * Mth.TWO_PI;
                float jag0 = 5.4f + ((i % 3) - 1) * 0.75f;
                float jag1 = 5.4f + (((i + 1) % 3) - 1) * 0.75f;
                float x0 = Mth.cos(a0) * jag0, z0 = Mth.sin(a0) * jag0;
                float x1 = Mth.cos(a1) * jag1, z1 = Mth.sin(a1) * jag1;
                portalVc.vertex(tMat, 0.0f, 0.0f, 0.0f).endVertex();
                portalVc.vertex(tMat, x0, 0.0f, z0).endVertex();
                portalVc.vertex(tMat, x1, 0.0f, z1).endVertex();
                portalVc.vertex(tMat, 0.0f, 0.0f, 0.0f).endVertex();
            }
        } finally {
            pose.popPose();
        }
        buf.endBatch(RenderType.endGateway());
    }

    // ---------- AFTER_TRANSLUCENT_BLOCKS: Cylindrical Curtain, Snell's Window Ceiling & Maelstrom ----------

    public static void renderWorld(Minecraft mc, PoseStack pose, Vec3 camPos, Quaternionf camRot, long now) {
        boolean inOceanDim = OceanSubmergePostPass.isInAbyssalDimension(mc);
        if ((DOMAINS.isEmpty() && !inOceanDim) || mc.level == null) return;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;
        Level level = mc.level;

        if (DOMAINS.isEmpty() && inOceanDim) {
            double floorAnchor = Math.min(camPos.y - 4.0, 12.0);
            float localTop = Math.max(26.0f, (float) (66.0 - floorAnchor));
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
            double ceilY = inOceanDim ? 66.0 : Math.max(ty + wd.height, camPos.y + 24.0);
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
        ShaderInstance waterShader = ModShaders.waterDomainSurface;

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
                        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
                    }
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                            bb.vertex(mat, rx0, y00, rz0).color(185, 212, 224, pa).uv(u0, v0).endVertex();
                            bb.vertex(mat, rx1, y10, rz0).color(185, 212, 224, pa).uv(u1, v0).endVertex();
                            bb.vertex(mat, rx1, y11, rz1).color(185, 212, 224, pa).uv(u1, v1).endVertex();
                            bb.vertex(mat, rx0, y01, rz1).color(185, 212, 224, pa).uv(u0, v1).endVertex();
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());

                    // 1b. Towering Swirling Abyssal Waterspout / Tidal Vortex Funnel (Mode=1.0)
                    if (waterShader != null) {
                        waterShader.safeGetUniform("Time").set(sec * 1.45f);
                        waterShader.safeGetUniform("Mode").set(1.0f);
                        RenderSystem.setShader(() -> waterShader);
                    }
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    int bands = 8;
                    int segs = 32;
                    float spoutH = 14.0f * smoothstep(0.02f, 0.25f, t);
                    int sa = Math.round(225 * openEase);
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
                            bb.vertex(mat, Mth.cos(a0) * r0, y0, Mth.sin(a0) * r0).color(185, 212, 224, sa).uv(u0, f0).endVertex();
                            bb.vertex(mat, Mth.cos(a1) * r0, y0, Mth.sin(a1) * r0).color(185, 212, 224, sa).uv(u1, f0).endVertex();
                            bb.vertex(mat, Mth.cos(b1) * r1, y1, Mth.sin(b1) * r1).color(185, 212, 224, sa).uv(u1, f1).endVertex();
                            bb.vertex(mat, Mth.cos(b0) * r1, y1, Mth.sin(b0) * r1).color(185, 212, 224, sa).uv(u0, f1).endVertex();
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());

                    // 1c. Churning Ground-Level Foaming Sea-Mist Ring + Ballistic Sea-Spray Flecks
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                            bb.vertex(mMat, -sz, -sz * 0.55f, 0f).color(188, 216, 228, maAlpha).uv(0f, 0f).endVertex();
                            bb.vertex(mMat, sz, -sz * 0.55f, 0f).color(188, 216, 228, maAlpha).uv(1f, 0f).endVertex();
                            bb.vertex(mMat, sz, sz * 0.55f, 0f).color(188, 216, 228, maAlpha).uv(1f, 1f).endVertex();
                            bb.vertex(mMat, -sz, sz * 0.55f, 0f).color(188, 216, 228, maAlpha).uv(0f, 1f).endVertex();
                        } finally {
                            pose.popPose();
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getBubbleGlossId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                            bb.vertex(sMat, -sz, -sz, 0f).color(218, 240, 250, spA).uv(0f, 0f).endVertex();
                            bb.vertex(sMat, sz, -sz, 0f).color(218, 240, 250, spA).uv(1f, 0f).endVertex();
                            bb.vertex(sMat, sz, sz, 0f).color(218, 240, 250, spA).uv(1f, 1f).endVertex();
                            bb.vertex(sMat, -sz, sz, 0f).color(218, 240, 250, spA).uv(0f, 1f).endVertex();
                        } finally {
                            pose.popPose();
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());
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
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
            }
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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

                    bb.vertex(mat, rx0, y00, rz0).color(170, 220, 240, aCol).uv(gx * 0.32f + uOffSurf, gz * 0.32f).endVertex();
                    bb.vertex(mat, rx1, y10, rz0).color(170, 220, 240, aCol).uv((gx + 1) * 0.32f + uOffSurf, gz * 0.32f).endVertex();
                    bb.vertex(mat, rx1, y11, rz1).color(170, 220, 240, aCol).uv((gx + 1) * 0.32f + uOffSurf, (gz + 1) * 0.32f).endVertex();
                    bb.vertex(mat, rx0, y01, rz1).color(170, 220, 240, aCol).uv(gx * 0.32f + uOffSurf, (gz + 1) * 0.32f).endVertex();
                }
            }
            BufferUploader.drawWithShader(bb.end());

            // 3. Target Execution Abyssal Maelstrom Vortex Funnel (Mode=1.0) dragging into the Trench
            if (targetEntityId >= 0) {
                float vortexAge = Mth.clamp(elapsedMs / 5600.0f, 0.0f, 1.0f);
                if (waterShader != null) {
                    waterShader.safeGetUniform("Time").set(sec * 1.4f);
                    waterShader.safeGetUniform("Mode").set(1.0f);
                    RenderSystem.setShader(() -> waterShader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
                }
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                        bb.vertex(mat, Mth.cos(a0) * r0, y0, Mth.sin(a0) * r0).color(145, 210, 232, ma).uv(j / (float) slices, f0).endVertex();
                        bb.vertex(mat, Mth.cos(a1) * r0, y0, Mth.sin(a1) * r0).color(145, 210, 232, ma).uv((j + 1) / (float) slices, f0).endVertex();
                        bb.vertex(mat, Mth.cos(b1) * r1, y1, Mth.sin(b1) * r1).color(145, 210, 232, ma).uv((j + 1) / (float) slices, f1).endVertex();
                        bb.vertex(mat, Mth.cos(b0) * r1, y1, Mth.sin(b0) * r1).color(145, 210, 232, ma).uv(j / (float) slices, f1).endVertex();
                    }
                }
                BufferUploader.drawWithShader(bb.end());
            }

            // 4. Seabed Caustics & 8 Cathedral Perimeter Light Shafts Between Monoliths
            float uOff = sec * 0.042f;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWaterCausticId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                    bb.vertex(mat, lx0, fy00, lz0).color(105, 175, 205, ca).uv(gx * 0.45f + uOff, gz * 0.45f - uOff).endVertex();
                    bb.vertex(mat, lx1, fy10, lz0).color(105, 175, 205, ca).uv((gx + 1) * 0.45f + uOff, gz * 0.45f - uOff).endVertex();
                    bb.vertex(mat, lx1, fy11, lz1).color(105, 175, 205, ca).uv((gx + 1) * 0.45f + uOff, (gz + 1) * 0.45f - uOff).endVertex();
                    bb.vertex(mat, lx0, fy01, lz1).color(105, 175, 205, ca).uv(gx * 0.45f + uOff, (gz + 1) * 0.45f - uOff).endVertex();
                }
            }
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (int rIdx = 0; rIdx < 8; rIdx++) {
                float a = (rIdx / 8.0f) * Mth.TWO_PI + 0.3927f;
                float d = 19.5f;
                float bx = Mth.cos(a) * d + Mth.sin(sec * 0.42f + rIdx) * 0.5f;
                float bz = Mth.sin(a) * d;
                float tx = bx * 0.72f + 2.2f;
                float tz = bz * 0.72f + 1.0f;
                float hw = 1.75f + (rIdx % 2) * 0.45f;
                int alpha = Math.round((26 + 8 * Mth.sin(sec * 1.1f + rIdx)) * env);
                bb.vertex(mat, bx - hw, -2.0f, bz).color(130, 195, 220, 0).uv(0f, 0f).endVertex();
                bb.vertex(mat, bx + hw, -2.0f, bz).color(130, 195, 220, alpha).uv(0f, 1f).endVertex();
                bb.vertex(mat, tx + hw * 0.55f, localTop, tz).color(165, 215, 232, alpha).uv(1f, 1f).endVertex();
                bb.vertex(mat, tx - hw * 0.55f, localTop, tz).color(165, 215, 232, 0).uv(1f, 0f).endVertex();

                bb.vertex(mat, bx, -2.0f, bz - hw).color(130, 195, 220, 0).uv(0f, 0f).endVertex();
                bb.vertex(mat, bx, -2.0f, bz + hw).color(130, 195, 220, alpha).uv(0f, 1f).endVertex();
                bb.vertex(mat, tx, localTop, tz + hw * 0.55f).color(165, 215, 232, alpha).uv(1f, 1f).endVertex();
                bb.vertex(mat, tx, localTop, tz - hw * 0.55f).color(165, 215, 232, 0).uv(1f, 0f).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());

            // 5. Cavitation Bubbles & Restrained Abyssal Marine Snow
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getBubbleGlossId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                    bb.vertex(bMat, -sz, -sz, 0f).color(175, 215, 232, ba).uv(0f, 0f).endVertex();
                    bb.vertex(bMat, sz, -sz, 0f).color(175, 215, 232, ba).uv(1f, 0f).endVertex();
                    bb.vertex(bMat, sz, sz, 0f).color(175, 215, 232, ba).uv(1f, 1f).endVertex();
                    bb.vertex(bMat, -sz, sz, 0f).color(175, 215, 232, ba).uv(0f, 1f).endVertex();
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
                            bb.vertex(bMat, -bSz, -bSz, 0f).color(195, 226, 240, ba).uv(0f, 0f).endVertex();
                            bb.vertex(bMat, bSz, -bSz, 0f).color(195, 226, 240, ba).uv(1f, 0f).endVertex();
                            bb.vertex(bMat, bSz, bSz, 0f).color(195, 226, 240, ba).uv(1f, 1f).endVertex();
                            bb.vertex(bMat, -bSz, bSz, 0f).color(195, 226, 240, ba).uv(0f, 1f).endVertex();
                        } finally {
                            pose.popPose();
                        }
                    }
                }
            }
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                    bb.vertex(mMat, -sz, -sz, 0f).color(155, 200, 220, ma).uv(0f, 0f).endVertex();
                    bb.vertex(mMat, sz, -sz, 0f).color(155, 200, 220, ma).uv(1f, 0f).endVertex();
                    bb.vertex(mMat, sz, sz, 0f).color(155, 200, 220, ma).uv(1f, 1f).endVertex();
                    bb.vertex(mMat, -sz, sz, 0f).color(155, 200, 220, ma).uv(0f, 1f).endVertex();
                } finally {
                    pose.popPose();
                }
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            pose.popPose();
        }
    }

    // ---------- Static Architectural Monolith VBO Builder (BLOCK_ATLAS) ----------

    @Nullable
    private static VertexBuffer buildDomainArchitectureVbo(Minecraft mc) {
        Direction[] dirs = Direction.values();
        BlockState deepslate = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState cracked = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
        BlockState prismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        BlockState lantern = Blocks.SEA_LANTERN.defaultBlockState();

        TextureAtlasSprite[] dsSprites = resolveSprites(mc, deepslate, dirs);
        TextureAtlasSprite[] crSprites = resolveSprites(mc, cracked, dirs);
        TextureAtlasSprite[] prSprites = resolveSprites(mc, prismarine, dirs);
        TextureAtlasSprite[] obSprites = resolveSprites(mc, obsidian, dirs);
        TextureAtlasSprite[] laSprites = resolveSprites(mc, lantern, dirs);

        BufferBuilder bb = DOMAIN_VBO_BUILDER;
        BufferBuilder.RenderedBuffer rendered = null;
        try {
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);

            // 1. Sunken Terraced Deepslate Rim around Central Abyssal Trench (r = 6..12)
            for (int ring = 0; ring < 2; ring++) {
                float rIn = 5.6f + ring * 3.0f;
                float yTop = -0.35f - ring * 0.45f;
                int segs = 16;
                for (int s = 0; s < segs; s++) {
                    float a = (s / (float) segs) * Mth.TWO_PI;
                    float cx = Mth.cos(a) * (rIn + 1.5f);
                    float cz = Mth.sin(a) * (rIn + 1.5f);
                    float hw = 1.65f;
                    TextureAtlasSprite[] sp = (s % 3 == 0) ? prSprites : dsSprites;
                    emitTexturedBox(bb, sp, cx - hw, -2.5f, cz - hw, cx + hw, yTop, cz + hw, false);
                }
            }

            // 2. 8 Colossal Sunken Monolith Cathedral Pillars (r = 22.5, height 28..38 blocks, broken arches)
            for (int p = 0; p < 8; p++) {
                float ang = (p / 8.0f) * Mth.TWO_PI;
                float px = Mth.cos(ang) * 22.5f;
                float pz = Mth.sin(ang) * 22.5f;
                float totalH = 28.0f + (p % 3) * 5.0f;

                // Stepped Plinth
                emitTexturedBox(bb, obSprites, px - 2.6f, -3.0f, pz - 2.6f, px + 2.6f, 2.2f, pz + 2.6f, false);
                emitTexturedBox(bb, dsSprites, px - 2.0f, 2.2f, pz - 2.0f, px + 2.0f, 5.5f, pz + 2.0f, false);

                // Segmented Weathered Pillar Shaft + Recessed Sea-Lantern Rune Bands
                for (int h = 6; h < (int) totalH; h += 4) {
                    boolean runeBand = (h == 10 || h == 22);
                    TextureAtlasSprite[] sp = runeBand ? laSprites : ((h / 4 + p) % 3 == 0 ? crSprites : prSprites);
                    float shaftHalf = runeBand ? 1.55f : 1.42f;
                    emitTexturedBox(bb, sp, px - shaftHalf, h - 0.5f, pz - shaftHalf,
                            px + shaftHalf, Math.min(totalH, h + 3.5f), pz + shaftHalf, runeBand);
                }

                // Broken Capital Ledge + Inward Archway Rib Stub
                emitTexturedBox(bb, obSprites, px - 2.1f, totalH - 1.2f, pz - 2.1f, px + 2.1f, totalH + 0.6f, pz + 2.1f, false);
                float ribLen = 4.6f;
                float rx = px - Mth.cos(ang) * ribLen * 0.5f;
                float rz = pz - Mth.sin(ang) * ribLen * 0.5f;
                emitTexturedBox(bb, prSprites, rx - 0.85f, totalH - 1.4f, rz - 0.85f, rx + 0.85f, totalH - 0.2f, rz + 0.85f, false);
            }

            rendered = bb.end();
        } catch (Throwable t) {
            if (bb.building()) {
                try {
                    bb.discard();
                } catch (Throwable ignored) {
                }
            }
            return null;
        }
        if (rendered.isEmpty()) {
            rendered.release();
            return null;
        }
        VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            vb.bind();
            vb.upload(rendered);
        } catch (Throwable t) {
            vb.close();
            return null;
        } finally {
            VertexBuffer.unbind();
        }
        return vb;
    }

    private static TextureAtlasSprite[] resolveSprites(Minecraft mc, BlockState state, Direction[] dirs) {
        TextureAtlasSprite[] out = new TextureAtlasSprite[dirs.length];
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        RandomSource rand = RandomSource.create(17L);
        for (Direction d : dirs) {
            List<BakedQuad> quads = model.getQuads(state, d, rand, ModelData.EMPTY, null);
            if (quads.isEmpty()) {
                quads = model.getQuads(state, null, rand, ModelData.EMPTY, null);
            }
            out[d.ordinal()] = !quads.isEmpty() ? quads.get(0).getSprite() : model.getParticleIcon(ModelData.EMPTY);
        }
        return out;
    }

    @Nullable
    private static TextureAtlasSprite resolveBlockSprite(Minecraft mc, BlockState state, Direction dir) {
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        RandomSource rand = RandomSource.create(23L);
        List<BakedQuad> quads = model.getQuads(state, dir, rand, ModelData.EMPTY, null);
        if (quads.isEmpty()) {
            quads = model.getQuads(state, null, rand, ModelData.EMPTY, null);
        }
        return !quads.isEmpty() ? quads.get(0).getSprite() : model.getParticleIcon(ModelData.EMPTY);
    }

    private static void emitTaperedSeaSpire(BufferBuilder bb, Matrix4f mat,
                                            TextureAtlasSprite[] baseSp, TextureAtlasSprite[] tipSp,
                                            float cx, float cz, float tiltX, float tiltZ, float height, float baseW) {
        float y0 = -2.4f;
        float yMid = Math.max(0.4f, height * 0.56f);
        float yTop = height;
        float midX = cx + tiltX * 0.45f;
        float midZ = cz + tiltZ * 0.45f;
        float topX = cx + tiltX;
        float topZ = cz + tiltZ;

        emitTaperedPrismSegment(bb, mat, baseSp[Direction.NORTH.ordinal()],
                cx, y0, cz, baseW,
                midX, yMid, midZ, baseW * 0.58f);
        emitTaperedPrismSegment(bb, mat, tipSp[Direction.NORTH.ordinal()],
                midX, yMid, midZ, baseW * 0.58f,
                topX, yTop, topZ, baseW * 0.14f);
    }

    private static void emitTaperedPrismSegment(BufferBuilder bb, Matrix4f mat, @Nullable TextureAtlasSprite sp,
                                                float x0, float y0, float z0, float w0,
                                                float x1, float y1, float z1, float w1) {
        if (sp == null) return;
        float u0 = sp.getU0(), u1 = sp.getU1();
        float v0 = sp.getV0(), v1 = sp.getV1();
        float[] bx = {x0 - w0, x0 + w0, x0 + w0, x0 - w0};
        float[] bz = {z0 - w0, z0 - w0, z0 + w0, z0 + w0};
        float[] tx = {x1 - w1, x1 + w1, x1 + w1, x1 - w1};
        float[] tz = {z1 - w1, z1 - w1, z1 + w1, z1 + w1};
        int[] shade = {196, 170, 206, 162};
        for (int s = 0; s < 4; s++) {
            int n = (s + 1) % 4;
            int cB = Math.round(shade[s] * 0.85f);
            int cT = shade[s];
            bb.vertex(mat, bx[s], y0, bz[s]).color(cB, cB, cB, 255).uv(u0, v1).endVertex();
            bb.vertex(mat, bx[n], y0, bz[n]).color(cB, cB, cB, 255).uv(u1, v1).endVertex();
            bb.vertex(mat, tx[n], y1, tz[n]).color(cT, cT, cT, 255).uv(u1, v0).endVertex();
            bb.vertex(mat, tx[s], y1, tz[s]).color(cT, cT, cT, 255).uv(u0, v0).endVertex();
        }
        int cUp = 232;
        bb.vertex(mat, tx[0], y1, tz[0]).color(cUp, cUp, cUp, 255).uv(u0, v0).endVertex();
        bb.vertex(mat, tx[3], y1, tz[3]).color(cUp, cUp, cUp, 255).uv(u0, v1).endVertex();
        bb.vertex(mat, tx[2], y1, tz[2]).color(cUp, cUp, cUp, 255).uv(u1, v1).endVertex();
        bb.vertex(mat, tx[1], y1, tz[1]).color(cUp, cUp, cUp, 255).uv(u1, v0).endVertex();
    }

    private static void emitTransformedBox(BufferBuilder bb, Matrix4f mat, TextureAtlasSprite[] sp,
                                           float x0, float y0, float z0, float x1, float y1, float z1) {
        emitTransformedFace(bb, mat, sp[Direction.UP.ordinal()], 0.96f, Direction.UP, x0, y0, z0, x1, y1, z1);
        emitTransformedFace(bb, mat, sp[Direction.DOWN.ordinal()], 0.48f, Direction.DOWN, x0, y0, z0, x1, y1, z1);
        emitTransformedFace(bb, mat, sp[Direction.NORTH.ordinal()], 0.78f, Direction.NORTH, x0, y0, z0, x1, y1, z1);
        emitTransformedFace(bb, mat, sp[Direction.SOUTH.ordinal()], 0.78f, Direction.SOUTH, x0, y0, z0, x1, y1, z1);
        emitTransformedFace(bb, mat, sp[Direction.WEST.ordinal()], 0.66f, Direction.WEST, x0, y0, z0, x1, y1, z1);
        emitTransformedFace(bb, mat, sp[Direction.EAST.ordinal()], 0.66f, Direction.EAST, x0, y0, z0, x1, y1, z1);
    }

    private static void emitTransformedFace(BufferBuilder bb, Matrix4f mat, @Nullable TextureAtlasSprite sprite,
                                            float shade, Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        if (sprite == null) return;
        int c = Math.round(255.0f * shade);
        float u0 = sprite.getU0(), u1 = sprite.getU1();
        float v0 = sprite.getV0(), v1 = sprite.getV1();
        switch (dir) {
            case UP -> {
                bb.vertex(mat, x0, y1, z0).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(mat, x0, y1, z1).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(mat, x1, y1, z1).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(mat, x1, y1, z0).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case DOWN -> {
                bb.vertex(mat, x0, y0, z1).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(mat, x0, y0, z0).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(mat, x1, y0, z0).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(mat, x1, y0, z1).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case NORTH -> {
                bb.vertex(mat, x1, y1, z0).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(mat, x1, y0, z0).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(mat, x0, y0, z0).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(mat, x0, y1, z0).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case SOUTH -> {
                bb.vertex(mat, x0, y1, z1).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(mat, x0, y0, z1).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(mat, x1, y0, z1).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(mat, x1, y1, z1).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case WEST -> {
                bb.vertex(mat, x0, y1, z0).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(mat, x0, y0, z0).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(mat, x0, y0, z1).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(mat, x0, y1, z1).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case EAST -> {
                bb.vertex(mat, x1, y1, z1).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(mat, x1, y0, z1).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(mat, x1, y0, z0).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(mat, x1, y1, z0).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
        }
    }

    private static void emitTexturedBox(BufferBuilder bb, TextureAtlasSprite[] sp,
                                        float x0, float y0, float z0, float x1, float y1, float z1, boolean emissive) {
        float topS = emissive ? 1.0f : 0.96f;
        float nsS = emissive ? 0.95f : 0.78f;
        float ewS = emissive ? 0.90f : 0.66f;
        float botS = emissive ? 0.85f : 0.48f;
        emitFace(bb, sp[Direction.UP.ordinal()], topS, Direction.UP, x0, y0, z0, x1, y1, z1);
        emitFace(bb, sp[Direction.DOWN.ordinal()], botS, Direction.DOWN, x0, y0, z0, x1, y1, z1);
        emitFace(bb, sp[Direction.NORTH.ordinal()], nsS, Direction.NORTH, x0, y0, z0, x1, y1, z1);
        emitFace(bb, sp[Direction.SOUTH.ordinal()], nsS, Direction.SOUTH, x0, y0, z0, x1, y1, z1);
        emitFace(bb, sp[Direction.WEST.ordinal()], ewS, Direction.WEST, x0, y0, z0, x1, y1, z1);
        emitFace(bb, sp[Direction.EAST.ordinal()], ewS, Direction.EAST, x0, y0, z0, x1, y1, z1);
    }

    private static void emitFace(BufferBuilder bb, @Nullable TextureAtlasSprite sprite, float shade,
                                 Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        if (sprite == null) return;
        int c = Math.round(255.0f * shade);
        float u0 = sprite.getU0(), u1 = sprite.getU1();
        float v0 = sprite.getV0(), v1 = sprite.getV1();
        switch (dir) {
            case UP -> {
                bb.vertex(x0, y1, z0).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y1, z1).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y1, z1).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y1, z0).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case DOWN -> {
                bb.vertex(x0, y0, z1).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y0, z0).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y0, z0).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y0, z1).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case NORTH -> {
                bb.vertex(x1, y1, z0).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(x1, y0, z0).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(x0, y0, z0).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(x0, y1, z0).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case SOUTH -> {
                bb.vertex(x0, y1, z1).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y0, z1).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y0, z1).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y1, z1).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case WEST -> {
                bb.vertex(x0, y1, z0).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y0, z0).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(x0, y0, z1).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(x0, y1, z1).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
            case EAST -> {
                bb.vertex(x1, y1, z1).color(c, c, c, 255).uv(u0, v0).endVertex();
                bb.vertex(x1, y0, z1).color(c, c, c, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y0, z0).color(c, c, c, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y1, z0).color(c, c, c, 255).uv(u1, v0).endVertex();
            }
        }
    }

    private static void renderOceanSkyDome(PoseStack pose, float sub) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();
        float r = 98.0f;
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
                bb.vertex(mat, x00, y00, z00).color(c0[0], c0[1], c0[2], c0[3]).endVertex();
                bb.vertex(mat, x10, y00, z10).color(c0[0], c0[1], c0[2], c0[3]).endVertex();
                bb.vertex(mat, x11, y01, z11).color(c1[0], c1[1], c1[2], c1[3]).endVertex();
                bb.vertex(mat, x01, y01, z01).color(c1[0], c1[1], c1[2], c1[3]).endVertex();
            }
        }
        BufferUploader.drawWithShader(bb.end());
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

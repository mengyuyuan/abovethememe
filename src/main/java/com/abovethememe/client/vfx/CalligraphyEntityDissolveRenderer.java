package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.shader.ModShaders;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GPU-Shader-Driven multi-pass real-entity-mesh interceptor backed by ModShaders.entityElementalDissolve:
 * - Captures raw entity geometry without CPU quad-shattering or BufferBuilder re-entrancy
 * - Flushes Pass 0 (LayerPass=0.0) and Pass 1 (LayerPass=1.0) sequentially with clean endBatch() breaks
 * - WIND: pixel-accurate directional skin peel -> inset striated crimson muscle -> bleached ivory bone + downwind shreds
 * - FIRE: 6-seed spark ignition -> HDR white-orange burn front -> cracked ember charcoal -> Curl-Noise rising ash
 * - DEATH: top-down lifeless gray drain & pale bone-gold decay edge -> ash ribbons streaming into brush tip
 * - LIFE: ascending emerald leaf-vein holographic reconstruction weave -> unfolding solid body & rising green spores
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class CalligraphyEntityDissolveRenderer {

    public static final int MODE_WIND_FLAY = 1;
    public static final int MODE_FIRE_ASH = 2;
    public static final int MODE_DEATH_ASH = 3;
    public static final int MODE_LIFE_RECONSTRUCT = 4;

    private static final int MAX_CAPTURED_QUADS = 2400;
    private static final int MAX_MOTES_PER_SAMPLE = 20;

    public static final class EntityMeshEffect {
        public final int mode;
        public final UUID casterUuid;
        public final long startMs;
        public final long durationMs;
        public final long seed;
        public final float dirX;
        public final float dirY;
        public final float dirZ;
        long lastFirstPersonEmitMs = 0L;
        long lastSurfaceSample = -1L;

        EntityMeshEffect(int mode, UUID casterUuid, long durationMs, long seed, float dirX, float dirY, float dirZ) {
            this.mode = mode;
            this.casterUuid = casterUuid;
            this.startMs = System.currentTimeMillis();
            this.durationMs = Math.max(250L, durationMs);
            this.seed = seed;
            this.dirX = dirX;
            this.dirY = dirY;
            this.dirZ = dirZ;
        }

        public float progress(long now) {
            return Mth.clamp((now - startMs) / (float) durationMs, 0.0f, 1.0f);
        }

        public boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final Map<Integer, EntityMeshEffect> EFFECTS = new ConcurrentHashMap<>();
    private static final Map<RenderType, ResourceLocation> BUCKET_TEXTURE_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_DISSOLVE_PASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private CalligraphyEntityDissolveRenderer() {
    }

    public static void putEffect(int entityId, int mode, UUID casterUuid, long durationMs, long seed,
                                 float dirX, float dirY, float dirZ) {
        if (entityId < 0) {
            return;
        }
        EFFECTS.put(entityId, new EntityMeshEffect(mode, casterUuid, durationMs, seed, dirX, dirY, dirZ));
    }

    public static void clearAll() {
        EFFECTS.clear();
        BUCKET_TEXTURE_CACHE.clear();
    }

    /**
     * Physical body deformation applied in LivingEntityRenderer.scale():
     * - WIND: downwind aerodynamic lean + high-frequency buffeting shudder
     * - DEATH: silent weightless sublimation levitation
     */
    public static boolean applyElementalBodyTransform(LivingEntity living, float partialTick, PoseStack poseStack) {
        if (living == null || EFFECTS.isEmpty()) {
            return false;
        }
        EntityMeshEffect eff = getActiveEffect(living.getId());
        if (eff == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        float p = eff.progress(now);
        if (eff.mode == MODE_WIND_FLAY) {
            float windLen = Mth.sqrt(eff.dirX * eff.dirX + eff.dirZ * eff.dirZ);
            float wx = windLen > 1e-4f ? eff.dirX / windLen : 1.0f;
            float wz = windLen > 1e-4f ? eff.dirZ / windLen : 0.0f;
            float bodyYawRad = (180.0f - Mth.lerp(partialTick, living.yBodyRotO, living.yBodyRot)) * Mth.DEG_TO_RAD;
            float lx = wx * Mth.cos(bodyYawRad) - wz * Mth.sin(bodyYawRad);
            float lz = wx * Mth.sin(bodyYawRad) + wz * Mth.cos(bodyYawRad);
            float leanDeg = 14.0f * smoothstep(0.0f, 0.25f, p) + Mth.sin((now % 10000L) * 0.045f) * 3.6f;
            Vector3f tiltAxis = new Vector3f(-lz, 0.0f, lx);
            if (tiltAxis.lengthSquared() > 1e-4f) {
                tiltAxis.normalize();
                poseStack.mulPose(Axis.of(tiltAxis).rotationDegrees(leanDeg));
            }
            poseStack.scale(1.0f - p * 0.14f, 1.0f + p * 0.04f, 1.0f - p * 0.14f);
            return true;
        }
        if (eff.mode == MODE_DEATH_ASH) {
            float lift = 0.34f * smoothstep(0.05f, 0.85f, p);
            poseStack.translate(0.0f, -lift, 0.0f);
            return true;
        }
        return false;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Mth.clamp((x - e0) / (e1 - e0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    @Nullable
    public static EntityMeshEffect getActiveEffect(int entityId) {
        EntityMeshEffect eff = EFFECTS.get(entityId);
        if (eff == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        if (eff.isExpired(now)) {
            EFFECTS.remove(entityId, eff);
            return null;
        }
        return eff;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onRenderLivingPre(RenderLivingEvent.Pre event) {
        if (Boolean.TRUE.equals(IN_DISSOLVE_PASS.get())
                || com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity == null || EFFECTS.isEmpty()) {
            return;
        }
        EntityMeshEffect effect = getActiveEffect(entity.getId());
        if (effect == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        CalligraphyVfxTextures.ensureInitialized();

        long now = System.currentTimeMillis();
        float pt = event.getPartialTick();
        float progress = effect.progress(now);
        double ex = Mth.lerp(pt, entity.xo, entity.getX());
        double ey = Mth.lerp(pt, entity.yo, entity.getY());
        double ez = Mth.lerp(pt, entity.zo, entity.getZ());

        Matrix4f invBasePose = new Matrix4f(event.getPoseStack().last().pose()).invert();
        EntityRenderer renderer = event.getRenderer();
        ResourceLocation entityTex = null;
        try {
            entityTex = renderer.getTextureLocation(entity);
        } catch (Throwable ignored) {
        }
        if (entityTex == null) {
            entityTex = CalligraphyVfxTextures.CHARCOAL_EMBER_RL;
        }

        event.setCanceled(true);
        MultiBufferSource rawSource = event.getMultiBufferSource();
        CaptureMultiBufferSource captureSource = new CaptureMultiBufferSource(rawSource, progress);

        PoseStack copiedPose = copyPoseStack(event.getPoseStack());
        IN_DISSOLVE_PASS.set(Boolean.TRUE);
        try {
            float yaw = Mth.lerp(pt, entity.yRotO, entity.getYRot());
            renderer.render(entity, yaw, pt, copiedPose, captureSource, event.getPackedLight());
        } catch (Throwable ignored) {
        } finally {
            IN_DISSOLVE_PASS.set(Boolean.FALSE);
        }

        if (!captureSource.buckets.isEmpty()) {
            flushShaderPasses(
                    rawSource,
                    new ArrayList<>(captureSource.buckets.values()),
                    entityTex,
                    effect,
                    progress,
                    (now % 120000L) * 0.001f,
                    invBasePose,
                    ex, ey, ez,
                    Math.max(0.4f, entity.getBbWidth()),
                    Math.max(0.6f, entity.getBbHeight())
            );
        }
    }

    @SubscribeEvent
    public static void onRenderHand(net.minecraftforge.client.event.RenderHandEvent event) {
        if (EFFECTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        EntityMeshEffect effect = getActiveEffect(mc.player.getId());
        if (effect == null) {
            return;
        }
        long now = System.currentTimeMillis();
        float progress = effect.progress(now);
        if (mc.options.getCameraType().isFirstPerson() && (now - effect.lastFirstPersonEmitMs) >= 65L) {
            effect.lastFirstPersonEmitMs = now;
            float w = Math.max(0.4f, mc.player.getBbWidth());
            float h = Math.max(0.8f, mc.player.getBbHeight());
            double ex = mc.player.getX();
            double ey = mc.player.getY();
            double ez = mc.player.getZ();
            float ang = ((now * 13L) % 628L) * 0.01f;
            double px = ex + Math.cos(ang) * (w * 0.65);
            double py = ey + h * (0.25 + 0.55 * progress);
            double pz = ez + Math.sin(ang) * (w * 0.65);
            switch (effect.mode) {
                case MODE_WIND_FLAY -> CalligraphyConceptualVfx.spawnWindFleshShred(
                        px, py, pz, effect.dirX, effect.dirY, effect.dirZ, progress > 0.45f ? 2 : 1);
                case MODE_FIRE_ASH -> CalligraphyConceptualVfx.spawnFireAshFlake(px, py, pz, (now & 1L) == 0L);
                case MODE_DEATH_ASH -> CalligraphyConceptualVfx.spawnDeathAshToBrush(px, py, pz, effect.casterUuid);
                case MODE_LIFE_RECONSTRUCT -> CalligraphyConceptualVfx.spawnLifeSpore(px, py, pz);
                default -> {
                }
            }
        }
        if (progress >= 0.80f && effect.mode != MODE_LIFE_RECONSTRUCT) {
            event.setCanceled(true);
        }
    }

    private static PoseStack copyPoseStack(PoseStack src) {
        PoseStack copy = new PoseStack();
        PoseStack.Pose last = src.last();
        copy.last().pose().set(last.pose());
        copy.last().normal().set(last.normal());
        return copy;
    }

    // ---------- Phase A: Capture Entity Quads Cleanly ----------

    private static final class CapturedBucket {
        final RenderType renderType;
        int quadCount = 0;
        float[] px, py, pz, pu, pv, pnx, pny, pnz;
        int[] pr, pg, pb, pa, pl;

        CapturedBucket(RenderType renderType) {
            this.renderType = renderType;
            int cap = 64 * 4;
            px = new float[cap];
            py = new float[cap];
            pz = new float[cap];
            pu = new float[cap];
            pv = new float[cap];
            pnx = new float[cap];
            pny = new float[cap];
            pnz = new float[cap];
            pr = new int[cap];
            pg = new int[cap];
            pb = new int[cap];
            pa = new int[cap];
            pl = new int[cap];
        }

        void appendVertex(int idx4, float x, float y, float z, int r, int g, int b, int a,
                          float u, float v, int light, float nx, float ny, float nz) {
            int pos = quadCount * 4 + idx4;
            if (pos >= px.length) {
                int newCap = px.length * 2;
                px = Arrays.copyOf(px, newCap);
                py = Arrays.copyOf(py, newCap);
                pz = Arrays.copyOf(pz, newCap);
                pu = Arrays.copyOf(pu, newCap);
                pv = Arrays.copyOf(pv, newCap);
                pnx = Arrays.copyOf(pnx, newCap);
                pny = Arrays.copyOf(pny, newCap);
                pnz = Arrays.copyOf(pnz, newCap);
                pr = Arrays.copyOf(pr, newCap);
                pg = Arrays.copyOf(pg, newCap);
                pb = Arrays.copyOf(pb, newCap);
                pa = Arrays.copyOf(pa, newCap);
                pl = Arrays.copyOf(pl, newCap);
            }
            px[pos] = x;
            py[pos] = y;
            pz[pos] = z;
            pr[pos] = r;
            pg[pos] = g;
            pb[pos] = b;
            pa[pos] = a;
            pu[pos] = u;
            pv[pos] = v;
            pl[pos] = light;
            pnx[pos] = nx;
            pny[pos] = ny;
            pnz[pos] = nz;
        }
    }

    private static final class CaptureMultiBufferSource implements MultiBufferSource {
        private final MultiBufferSource delegate;
        private final float progress;
        final Map<RenderType, CapturedBucket> buckets = new LinkedHashMap<>();
        int totalQuadsCaptured = 0;

        CaptureMultiBufferSource(MultiBufferSource delegate, float progress) {
            this.delegate = delegate;
            this.progress = progress;
        }

        @Override
        public VertexConsumer getBuffer(RenderType rt) {
            if (rt.mode() != VertexFormat.Mode.QUADS
                    || !com.abovethememe.client.shader.ShaderCompatBridge.isEntityVertexFormat(rt.format())) {
                if (progress > 0.30f) {
                    return NO_OP_CONSUMER;
                }
                return delegate.getBuffer(rt);
            }
            CapturedBucket bucket = buckets.computeIfAbsent(rt, CapturedBucket::new);
            return new QuadCaptureConsumer(this, bucket);
        }
    }

    private static final VertexConsumer NO_OP_CONSUMER = new VertexConsumer() {
        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    };

    private static final class QuadCaptureConsumer implements VertexConsumer {
        private final CaptureMultiBufferSource owner;
        private final CapturedBucket bucket;

        private final float[] qx = new float[4], qy = new float[4], qz = new float[4];
        private final float[] qu = new float[4], qv = new float[4];
        private final float[] qnx = new float[4], qny = new float[4], qnz = new float[4];
        private final int[] qr = new int[4], qg = new int[4], qb = new int[4], qa = new int[4], ql = new int[4];

        private int count = 0;
        private float vx, vy, vz, vu, vv, vnx, vny = 1.0f, vnz;
        private int vr = 255, vg = 255, vb = 255, va = 255;
        private int vl = LightTexture.FULL_BRIGHT;

        QuadCaptureConsumer(CaptureMultiBufferSource owner, CapturedBucket bucket) {
            this.owner = owner;
            this.bucket = bucket;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.vx = (float) x;
            this.vy = (float) y;
            this.vz = (float) z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            this.vr = r;
            this.vg = g;
            this.vb = b;
            this.va = a;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.vu = u;
            this.vv = v;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            this.vl = (u & 0xFFFF) | ((v & 0xFFFF) << 16);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            this.vnx = x;
            this.vny = y;
            this.vnz = z;
            return this;
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                           float texU, float texV, int overlayUV, int lightmapUV, float normalX, float normalY, float normalZ) {
            this.vx = x;
            this.vy = y;
            this.vz = z;
            this.vr = Math.round(Mth.clamp(red, 0.0f, 1.0f) * 255.0f);
            this.vg = Math.round(Mth.clamp(green, 0.0f, 1.0f) * 255.0f);
            this.vb = Math.round(Mth.clamp(blue, 0.0f, 1.0f) * 255.0f);
            this.va = Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f);
            this.vu = texU;
            this.vv = texV;
            this.vl = lightmapUV;
            this.vnx = normalX;
            this.vny = normalY;
            this.vnz = normalZ;
            endVertex();
        }

        @Override
        public void endVertex() {
            int idx = count++;
            qx[idx] = vx; qy[idx] = vy; qz[idx] = vz;
            qr[idx] = vr; qg[idx] = vg; qb[idx] = vb; qa[idx] = va;
            qu[idx] = vu; qv[idx] = vv;
            ql[idx] = vl;
            qnx[idx] = vnx; qny[idx] = vny; qnz[idx] = vnz;

            if (count == 4) {
                count = 0;
                if (owner.totalQuadsCaptured < MAX_CAPTURED_QUADS) {
                    for (int i = 0; i < 4; i++) {
                        bucket.appendVertex(i, qx[i], qy[i], qz[i], qr[i], qg[i], qb[i], qa[i],
                                qu[i], qv[i], ql[i], qnx[i], qny[i], qnz[i]);
                    }
                    bucket.quadCount++;
                    owner.totalQuadsCaptured++;
                }
            }
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    // ---------- Phase B: GPU Shader Flush & Edge Mote Emission ----------

    private static void flushShaderPasses(MultiBufferSource rawSource,
                                          List<CapturedBucket> buckets,
                                          ResourceLocation entityTex,
                                          EntityMeshEffect effect,
                                          float progress,
                                          float timeSec,
                                          Matrix4f invBasePose,
                                          double entX, double entY, double entZ,
                                          float bbWidth, float bbHeight) {
        ShaderInstance shader = ModShaders.entityElementalDissolve;
        float shaderSeed = (effect.seed & 0xFFFFL) * 0.01f;
        int noOvU = OverlayTexture.u(0.0f);
        int noOvV = OverlayTexture.v(false);

        boolean needsInnerPass = (effect.mode == MODE_WIND_FLAY || effect.mode == MODE_LIFE_RECONSTRUCT);
        MultiBufferSource.BufferSource bs = rawSource instanceof MultiBufferSource.BufferSource buf ? buf : null;

        // Group captured buckets by their genuine RenderType texture (preserves armor, held items, eyes, sheep wool, capes!)
        Map<ResourceLocation, List<CapturedBucket>> grouped = new LinkedHashMap<>();
        for (CapturedBucket bucket : buckets) {
            ResourceLocation layerTex = resolveBucketTexture(bucket.renderType, entityTex);
            grouped.computeIfAbsent(layerTex, k -> new ArrayList<>()).add(bucket);
        }

        // Pass 0 & 1: Outer + Inner Entity Mesh per genuine layer texture
        if (com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(shader)) {
            shader.safeGetUniform("InvEntityMat").set(invBasePose);
            shader.safeGetUniform("Mode").set((float) effect.mode);
            shader.safeGetUniform("Progress").set(progress);
            shader.safeGetUniform("Time").set(timeSec);
            shader.safeGetUniform("Seed").set(shaderSeed);
            shader.safeGetUniform("LayerPass").set(0.0f);
            shader.safeGetUniform("WindDir").set(effect.dirX, effect.dirY, effect.dirZ);
            shader.safeGetUniform("EntityBounds").set(bbWidth, bbHeight, 0.0f);

            for (Map.Entry<ResourceLocation, List<CapturedBucket>> entry : grouped.entrySet()) {
                RenderType pass0Rt = CalligraphyRenderTypes.entityDissolveCutout(entry.getKey());
                VertexConsumer vc0 = rawSource.getBuffer(pass0Rt);
                for (CapturedBucket b : entry.getValue()) {
                    emitBucketVertices(vc0, b, noOvU, noOvV);
                }
                if (bs != null) {
                    bs.endBatch(pass0Rt);
                }
            }

            // Pass 1: Inner Anatomical Muscle/Bone (WIND) or Luminous Leaf-Vein Matrix (LIFE) over primary body mesh
            if (needsInnerPass) {
                List<CapturedBucket> bodyBuckets = grouped.get(entityTex);
                if (bodyBuckets == null || bodyBuckets.isEmpty()) {
                    bodyBuckets = grouped.values().iterator().next();
                }
                shader.safeGetUniform("InvEntityMat").set(invBasePose);
                shader.safeGetUniform("Mode").set((float) effect.mode);
                shader.safeGetUniform("Progress").set(progress);
                shader.safeGetUniform("Time").set(timeSec);
                shader.safeGetUniform("Seed").set(shaderSeed);
                shader.safeGetUniform("LayerPass").set(1.0f);
                shader.safeGetUniform("WindDir").set(effect.dirX, effect.dirY, effect.dirZ);
                shader.safeGetUniform("EntityBounds").set(bbWidth, bbHeight, 0.0f);

                RenderType pass1Rt = CalligraphyRenderTypes.entityDissolveInner(entityTex);
                VertexConsumer vc1 = rawSource.getBuffer(pass1Rt);
                for (CapturedBucket b : bodyBuckets) {
                    emitBucketVertices(vc1, b, noOvU, noOvV);
                }
                if (bs != null) {
                    bs.endBatch(pass1Rt);
                }
            }
        } else {
            flushShaderCompatibleDissolvePasses(
                    rawSource, bs, grouped, entityTex, effect, progress, shaderSeed, invBasePose,
                    bbWidth, bbHeight, noOvU, noOvV);
        }

        // A second render pass (or higher frame rate) must not multiply the particle density.
        long sample = (long)(progress * effect.durationMs) / 40;
        if (sample == effect.lastSurfaceSample) return;
        effect.lastSurfaceSample = sample;
        emitEdgeParticles(buckets, effect, progress, shaderSeed, invBasePose, entX, entY, entZ, bbWidth, bbHeight);
    }

    private record QueuedDissolveQuad(CapturedBucket bucket, int base, float rMul, float gMul, float bMul, float aMul) {
    }

    private static void flushShaderCompatibleDissolvePasses(MultiBufferSource rawSource,
                                                            @Nullable MultiBufferSource.BufferSource bs,
                                                            Map<ResourceLocation, List<CapturedBucket>> grouped,
                                                            ResourceLocation entityTex,
                                                            EntityMeshEffect effect,
                                                            float progress,
                                                            float shaderSeed,
                                                            Matrix4f invBasePose,
                                                            float bbWidth, float bbHeight,
                                                            int noOvU, int noOvV) {
        float bbW = Math.max(0.35f, bbWidth);
        float bbH = Math.max(0.55f, bbHeight);
        float sxOff = shaderSeed * 0.37f;
        float syOff = shaderSeed * 0.71f;
        float szOff = shaderSeed * 1.13f;
        float sparkOriginY = bbH * 0.58f;
        Vector4f scratch = new Vector4f();

        float wLen = Mth.sqrt(effect.dirX * effect.dirX + effect.dirZ * effect.dirZ);
        float wxDir = wLen > 1e-4f ? effect.dirX / wLen : 1.0f;
        float wzDir = wLen > 1e-4f ? effect.dirZ / wLen : 0.0f;

        RenderType muscleRt = RenderType.entityCutoutNoCull(CalligraphyVfxTextures.MUSCLE_TISSUE_RL);
        RenderType boneRt = RenderType.entityTranslucent(CalligraphyVfxTextures.BONE_TISSUE_RL);
        RenderType charcoalRt = RenderType.entityTranslucent(CalligraphyVfxTextures.CHARCOAL_EMBER_RL);
        RenderType lifeVeinRt = RenderType.entityTranslucent(CalligraphyVfxTextures.LIFE_VEIN_RL);
        Map<RenderType, List<QueuedDissolveQuad>> queued = new LinkedHashMap<>();

        for (Map.Entry<ResourceLocation, List<CapturedBucket>> entry : grouped.entrySet()) {
            ResourceLocation layerTex = entry.getKey();
            RenderType skinRt = RenderType.entityTranslucent(layerTex);

            for (CapturedBucket b : entry.getValue()) {
                for (int q = 0; q < b.quadCount; q++) {
                    int base = q * 4;
                    float cx = (b.px[base] + b.px[base + 1] + b.px[base + 2] + b.px[base + 3]) * 0.25f;
                    float cy = (b.py[base] + b.py[base + 1] + b.py[base + 2] + b.py[base + 3]) * 0.25f;
                    float cz = (b.pz[base] + b.pz[base + 1] + b.pz[base + 2] + b.pz[base + 3]) * 0.25f;

                    scratch.set(cx, cy, cz, 1.0f).mul(invBasePose);
                    float relX = scratch.x;
                    float relY = scratch.y;
                    float relZ = scratch.z;
                    float normY = Mth.clamp(relY / bbH, 0.0f, 1.0f);

                    switch (effect.mode) {
                        case MODE_WIND_FLAY -> {
                            float windDot = (relX * wxDir + relZ * wzDir) / bbW;
                            float n = fbm3Gl(relX * 3.6f + sxOff, relY * 3.6f + syOff, relZ * 3.6f + szOff);
                            float skinT = Mth.clamp(0.06f + n * 0.26f + windDot * 0.14f + normY * 0.08f, 0.06f, 0.44f);
                            float fleshT = skinT + 0.28f;
                            float boneT = fleshT + 0.26f;
                            if (progress <= skinT) {
                                float edge = smoothstep(skinT - 0.115f, skinT, progress);
                                queued.computeIfAbsent(skinRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                        b, base, 1.0f - edge * 0.25f, 1.0f - edge * 0.55f, 1.0f - edge * 0.55f, 1.0f));
                            } else if (progress <= fleshT) {
                                queued.computeIfAbsent(muscleRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                        b, base, 0.96f, 0.85f, 0.85f, 1.0f));
                            } else if (progress <= boneT) {
                                float bEdge = smoothstep(boneT - 0.08f, boneT, progress);
                                queued.computeIfAbsent(boneRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                        b, base, 1.0f, 0.98f, 0.94f, 1.0f - bEdge * 0.48f));
                            }
                        }
                        case MODE_FIRE_ASH -> {
                            float scale = Math.max(0.65f, bbH * 0.78f);
                            float dy = relY - sparkOriginY;
                            float radDist = Mth.sqrt(Mth.square(relX - bbW * .36f) + dy * dy + Mth.square(relZ + bbW * .22f)) / scale;
                            float n = fbm3Gl(relX * 4.8f + sxOff, relY * 4.8f + syOff, relZ * 4.8f + szOff);
                            float burnT = Mth.clamp(0.10f + radDist * 0.56f + n * 0.30f, 0.10f, 0.96f);
                            if (progress <= burnT) {
                                float distFront = burnT - progress;
                                if (distFront < 0.095f) {
                                    queued.computeIfAbsent(charcoalRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                            b, base, 1.0f, 0.88f, 0.72f, 1.0f));
                                } else {
                                    float heat = smoothstep(burnT - 0.26f, burnT - 0.165f, progress);
                                    queued.computeIfAbsent(skinRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                            b, base, 1.0f, 1.0f - heat * 0.35f, 1.0f - heat * 0.62f, 1.0f));
                                }
                            }
                        }
                        case MODE_DEATH_ASH -> {
                            float n = fbm3Gl(relX * 4.4f + sxOff, relY * 4.4f + syOff, relZ * 4.4f + szOff);
                            float dT = Mth.clamp(0.06f + (1.0f - normY) * 0.54f + n * 0.34f, 0.06f, 0.95f);
                            float p = Mth.clamp((progress - 0.06f) / 0.88f, 0.0f, 1.0f);
                            if (p <= dT) {
                                float front = smoothstep(dT - 0.14f, dT, p);
                                float ashMix = Mth.clamp(progress * 1.25f, 0.0f, 0.90f);
                                float tr = Mth.lerp(ashMix, 1.0f, 0.45f) + front * 0.35f;
                                float tg = Mth.lerp(ashMix, 1.0f, 0.43f) + front * 0.28f;
                                float tb = Mth.lerp(ashMix, 1.0f, 0.42f);
                                float ta = 1.0f - smoothstep(0.68f, 1.0f, front) * 0.45f;
                                queued.computeIfAbsent(skinRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                        b, base, tr, tg, tb, ta));
                            }
                        }
                        default -> {
                            float gFront = progress * 1.24f;
                            float n = fbm3Gl(relX * 4.2f + sxOff, relY * 4.2f + syOff, relZ * 4.2f + szOff);
                            float localH = normY + (n - 0.5f) * 0.22f;
                            if (localH <= gFront) {
                                float seam = 1.0f - smoothstep(0.0f, 0.17f, gFront - localH);
                                queued.computeIfAbsent(skinRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                        b, base,
                                        Mth.lerp(seam * 0.55f, 1.0f, 0.84f),
                                        Mth.lerp(seam * 0.55f, 1.0f, 0.98f),
                                        Mth.lerp(seam * 0.55f, 1.0f, 0.72f),
                                        1.0f));
                            } else if (localH <= gFront + 0.28f) {
                                float band = Mth.clamp(1.0f - Math.abs(localH - (gFront + 0.07f)) / 0.21f, 0.0f, 0.90f);
                                queued.computeIfAbsent(lifeVeinRt, k -> new ArrayList<>()).add(new QueuedDissolveQuad(
                                        b, base, 0.85f, 1.0f, 0.78f, band));
                            }
                        }
                    }
                }
            }
        }

        for (Map.Entry<RenderType, List<QueuedDissolveQuad>> batchEntry : queued.entrySet()) {
            RenderType rt = batchEntry.getKey();
            VertexConsumer vc = rawSource.getBuffer(rt);
            for (QueuedDissolveQuad quad : batchEntry.getValue()) {
                emitTintedQuad(vc, quad.bucket(), quad.base(), quad.rMul(), quad.gMul(), quad.bMul(), quad.aMul(), noOvU, noOvV);
            }
            if (bs != null) {
                bs.endBatch(rt);
            }
        }
    }

    private static void emitTintedQuad(VertexConsumer vc, CapturedBucket b, int base,
                                       float rMul, float gMul, float bMul, float aMul,
                                       int noOvU, int noOvV) {
        for (int i = 0; i < 4; i++) {
            int p = base + i;
            vc.vertex(b.px[p], b.py[p], b.pz[p])
                    .color(Mth.clamp(Math.round(b.pr[p] * rMul), 0, 255),
                            Mth.clamp(Math.round(b.pg[p] * gMul), 0, 255),
                            Mth.clamp(Math.round(b.pb[p] * bMul), 0, 255),
                            Mth.clamp(Math.round(b.pa[p] * aMul), 0, 255))
                    .uv(b.pu[p], b.pv[p])
                    .overlayCoords(noOvU, noOvV)
                    .uv2(b.pl[p] & 0xFFFF, (b.pl[p] >>> 16) & 0xFFFF)
                    .normal(b.pnx[p], b.pny[p], b.pnz[p])
                    .endVertex();
        }
    }

    private static ResourceLocation resolveBucketTexture(RenderType rt, ResourceLocation fallback) {
        ResourceLocation cached = BUCKET_TEXTURE_CACHE.get(rt);
        if (cached != null) {
            return cached;
        }
        if (BUCKET_TEXTURE_CACHE.size() > 128) {
            BUCKET_TEXTURE_CACHE.clear();
        }
        ResourceLocation parsed = null;
        String desc = rt.toString();
        int optIdx = desc.indexOf("texture[Optional[");
        if (optIdx >= 0) {
            int s = optIdx + "texture[Optional[".length();
            int e = desc.indexOf(']', s);
            if (e > s) {
                parsed = ResourceLocation.tryParse(desc.substring(s, e));
            }
        }
        if (parsed == null) {
            int rawIdx = desc.indexOf("texture[");
            if (rawIdx >= 0) {
                int s = rawIdx + "texture[".length();
                int e = desc.indexOf(']', s);
                if (e > s) {
                    String candidate = desc.substring(s, e);
                    if (!candidate.contains("Optional.empty") && candidate.contains(":")) {
                        parsed = ResourceLocation.tryParse(candidate);
                    }
                }
            }
        }
        ResourceLocation result = parsed != null ? parsed : fallback;
        BUCKET_TEXTURE_CACHE.put(rt, result);
        return result;
    }

    private static void emitBucketVertices(VertexConsumer vc, CapturedBucket b, int noOvU, int noOvV) {
        for (int q = 0; q < b.quadCount; q++) {
            int base = q * 4;
            for (int i = 0; i < 4; i++) {
                int p = base + i;
                vc.vertex(b.px[p], b.py[p], b.pz[p])
                        .color(Mth.clamp(b.pr[p], 0, 255), Mth.clamp(b.pg[p], 0, 255),
                                Mth.clamp(b.pb[p], 0, 255), Mth.clamp(b.pa[p], 0, 255))
                        .uv(b.pu[p], b.pv[p])
                        .overlayCoords(noOvU, noOvV)
                        .uv2(b.pl[p] & 0xFFFF, (b.pl[p] >>> 16) & 0xFFFF)
                        .normal(b.pnx[p], b.pny[p], b.pnz[p])
                        .endVertex();
            }
        }
    }

    private static float sampleFace(float[] coord, int base, float u, float v) {
        return Mth.lerp(v, Mth.lerp(u, coord[base], coord[base+1]),
                Mth.lerp(u, coord[base+3], coord[base+2]));
    }

    private static void emitEdgeParticles(List<CapturedBucket> buckets,
                                          EntityMeshEffect effect,
                                          float progress,
                                          float shaderSeed,
                                          Matrix4f invBasePose,
                                          double entX, double entY, double entZ,
                                          float bbWidth, float bbHeight) {
        float bbW = Math.max(0.35f, bbWidth);
        float bbH = Math.max(0.55f, bbHeight);
        Vector4f scratch = new Vector4f();
        int spawned = 0;
        float mult = com.abovethememe.config.ClientConfig.getVfxDensityMultiplier();
        int stride = Math.max(3, Math.round(3.0f / Math.max(0.25f, mult)));
        int moteCap = Math.max(6, Math.round(MAX_MOTES_PER_SAMPLE * mult));

        float sxOff = shaderSeed * 0.37f;
        float syOff = shaderSeed * 0.71f;
        float szOff = shaderSeed * 1.13f;

        float sparkOriginX = bbW * 0.36f;
        float sparkOriginY = bbH * 0.58f;
        float sparkOriginZ = -bbW * 0.22f;

        for (CapturedBucket b : buckets) {
            int offset = (int)(effect.lastSurfaceSample % Math.min(stride, Math.max(1, b.quadCount)));
            for (int q = offset; q < b.quadCount; q += stride) {
                if (spawned >= moteCap) {
                    return;
                }
                int base = q * 4;
                // Rotate a low-discrepancy pair over each face rather than spawning from its centre.
                float u = (float)((q*.618033989 + effect.lastSurfaceSample*.754877666) % 1.0);
                float v = (float)((q*.414213562 + effect.lastSurfaceSample*.569840296) % 1.0);
                float cx = sampleFace(b.px,base,u,v);
                float cy = sampleFace(b.py,base,u,v);
                float cz = sampleFace(b.pz,base,u,v);

                scratch.set(cx, cy, cz, 1.0f).mul(invBasePose);
                float relX = scratch.x;
                float relY = scratch.y;
                float relZ = scratch.z;
                double wx = entX + relX;
                double wy = entY + relY;
                double wz = entZ + relZ;
                float normY = Mth.clamp(relY / bbH, 0.0f, 1.0f);

                switch (effect.mode) {
                    case MODE_WIND_FLAY -> {
                        float wLen = Mth.sqrt(effect.dirX * effect.dirX + effect.dirZ * effect.dirZ);
                        float wxDir = wLen > 1e-4f ? effect.dirX / wLen : 1.0f;
                        float wzDir = wLen > 1e-4f ? effect.dirZ / wLen : 0.0f;
                        float windDot = (relX * wxDir + relZ * wzDir) / bbW;
                        float n = fbm3Gl(relX * 3.6f + sxOff, relY * 3.6f + syOff, relZ * 3.6f + szOff);
                        float skinT = Mth.clamp(0.06f + n * 0.26f + windDot * 0.14f + normY * 0.08f, 0.06f, 0.44f);
                        float fleshT = skinT + 0.28f;
                        float boneT = fleshT + 0.26f;
                        if (Math.abs(progress - skinT) < 0.075f) {
                            CalligraphyConceptualVfx.spawnWindFleshShred(wx, wy, wz, effect.dirX, effect.dirY, effect.dirZ, 0);
                            spawned++;
                        } else if (Math.abs(progress - fleshT) < 0.075f) {
                            CalligraphyConceptualVfx.spawnWindFleshShred(wx, wy, wz, effect.dirX, effect.dirY, effect.dirZ, 1);
                            spawned++;
                        } else if (Math.abs(progress - boneT) < 0.075f) {
                            CalligraphyConceptualVfx.spawnWindFleshShred(wx, wy, wz, effect.dirX, effect.dirY, effect.dirZ, 2);
                            spawned++;
                        }
                    }
                    case MODE_FIRE_ASH -> {
                        float scale = Math.max(0.65f, bbH * 0.78f);
                        float dx = relX - sparkOriginX;
                        float dy = relY - sparkOriginY;
                        float dz = relZ - sparkOriginZ;
                        float radDist = Mth.sqrt(dx * dx + dy * dy + dz * dz) / scale;
                        float n = fbm3Gl(relX * 4.8f + sxOff, relY * 4.8f + syOff, relZ * 4.8f + szOff);
                        float burnT = Mth.clamp(0.10f + radDist * 0.56f + n * 0.30f, 0.10f, 0.96f);
                        if (progress >= burnT - 0.06f && progress <= burnT + 0.09f) {
                            CalligraphyConceptualVfx.spawnFireAshFlake(wx, wy, wz, (q + effect.lastSurfaceSample) % 4 == 0);
                            spawned++;
                        }
                    }
                    case MODE_DEATH_ASH -> {
                        float n = fbm3Gl(relX * 4.2f + sxOff, relY * 4.2f + syOff, relZ * 4.2f + szOff);
                        float dThresh = Mth.clamp(0.08f + (1.0f - normY) * 0.54f + n * 0.34f, 0.06f, 0.95f);
                        float p = Mth.clamp((progress - 0.08f) / 0.86f, 0.0f, 1.0f);
                        if (p >= dThresh - 0.04f && p <= dThresh + 0.08f) {
                            CalligraphyConceptualVfx.spawnDeathAshToBrush(wx, wy, wz, effect.casterUuid);
                            spawned++;
                        }
                    }
                    case MODE_LIFE_RECONSTRUCT -> {
                        float gFront = progress * 1.24f;
                        float n = fbm3Gl(relX * 4.0f + sxOff, relY * 4.0f + syOff, relZ * 4.0f + szOff);
                        float localH = normY + (n - 0.5f) * 0.22f;
                        if (Math.abs(localH - gFront) < 0.08f) {
                            CalligraphyConceptualVfx.spawnLifeSpore(wx, wy, wz);
                            spawned++;
                        }
                    }
                    default -> {
                    }
                }
            }
        }
    }

    private static float fract(float v) {
        return v - Mth.floor(v);
    }

    private static float hash31(float x, float y, float z) {
        float px = fract(x * 0.1031f);
        float py = fract(y * 0.1030f);
        float pz = fract(z * 0.0973f);
        float d = px * (py + 33.33f) + py * (pz + 33.33f) + pz * (px + 33.33f);
        px += d; py += d; pz += d;
        return fract((px + py) * pz);
    }

    private static float noise3Gl(float x, float y, float z) {
        int ix = Mth.floor(x), iy = Mth.floor(y), iz = Mth.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz;
        float ux = fx * fx * (3.0f - 2.0f * fx);
        float uy = fy * fy * (3.0f - 2.0f * fy);
        float uz = fz * fz * (3.0f - 2.0f * fz);

        float n000 = hash31(ix, iy, iz);
        float n100 = hash31(ix + 1, iy, iz);
        float n010 = hash31(ix, iy + 1, iz);
        float n110 = hash31(ix + 1, iy + 1, iz);
        float n001 = hash31(ix, iy, iz + 1);
        float n101 = hash31(ix + 1, iy, iz + 1);
        float n011 = hash31(ix, iy + 1, iz + 1);
        float n111 = hash31(ix + 1, iy + 1, iz + 1);

        float x00 = Mth.lerp(ux, n000, n100);
        float x10 = Mth.lerp(ux, n010, n110);
        float x01 = Mth.lerp(ux, n001, n101);
        float x11 = Mth.lerp(ux, n011, n111);
        return Mth.lerp(uz, Mth.lerp(uy, x00, x10), Mth.lerp(uy, x01, x11));
    }

    private static float fbm3Gl(float x, float y, float z) {
        return 0.62f * noise3Gl(x, y, z)
                + 0.28f * noise3Gl(x * 2.13f + 7.1f, y * 2.13f + 7.1f, z * 2.13f + 7.1f)
                + 0.10f * noise3Gl(x * 4.37f - 3.4f, y * 4.37f - 3.4f, z * 4.37f - 3.4f);
    }
}

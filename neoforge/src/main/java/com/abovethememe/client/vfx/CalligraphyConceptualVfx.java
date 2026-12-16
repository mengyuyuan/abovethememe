package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.shader.ModShaders;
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
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * World effects for wind, fire, prison, death and life. BrushImpactRenderer supplies the
 * moving grain, dust and plants. This layer owns the sky, refraction and model-bound motes.
 */
public final class CalligraphyConceptualVfx {

    private static final int MAX_LIVE_MOTES = 1400;

    private record WindVortexVfx(UUID caster, double x, double y, double z,
                                 float dirX, float dirY, float dirZ, long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record FireVortexVfx(int targetEntityId, double x, double y, double z,
                                 long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    record VoidPrisonVfx(UUID prisonerUuid, int targetEntityId, double cx, double cy, double cz,
                                 float radius, float height, long seed, long startMs) {
    }

    record PrisonImpactRipple(UUID prisonerUuid, long seed, Vec3 hit,
                                      long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record DeathEntityAshVfx(int targetEntityId, double x, double y, double z, UUID casterUuid,
                                     float width, float height, long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record SkyWitherVfx(double cx, double cy, double cz, UUID casterUuid, long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record LifeBloomVfx(int targetEntityId, double x, double y, double z, float width, float height,
                                long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record FleshShred(double x, double y, double z, float vx, float vy, float vz,
                              float size, float rotSpeed, int kind, long startMs, long lifeMs) {
        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private record FireAshMote(double x, double y, double z, float vx, float vy, float vz,
                               float size, boolean ember, float rotSpeed, long startMs, long lifeMs) {
        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private record DeathAshMote(double sx, double sy, double sz, UUID casterUuid, float archX, float archY, float archZ,
                                float size, boolean warmTint, float rotSpeed, long startMs, long lifeMs) {
        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private record LifeSporeMote(double x, double y, double z, float vx, float vy, float vz,
                                 float size, long startMs, long lifeMs) {
        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private static final List<WindVortexVfx> WIND_VORTICES = new CopyOnWriteArrayList<>();
    private static final List<FireVortexVfx> FIRE_VORTICES = new CopyOnWriteArrayList<>();
    private static final Map<UUID, VoidPrisonVfx> VOID_PRISONS = new ConcurrentHashMap<>();
    private static final List<PrisonImpactRipple> PRISON_RIPPLES = new CopyOnWriteArrayList<>();
    private static final List<DeathEntityAshVfx> DEATH_ENTITIES = new CopyOnWriteArrayList<>();
    private static final List<SkyWitherVfx> SKY_WITHERS = new CopyOnWriteArrayList<>();
    private static final List<LifeBloomVfx> LIFE_BLOOMS = new CopyOnWriteArrayList<>();

    private static final List<FleshShred> FLESH_SHREDS = new CopyOnWriteArrayList<>();
    private static final List<FireAshMote> FIRE_ASH_MOTES = new CopyOnWriteArrayList<>();
    private static final List<DeathAshMote> DEATH_ASH_MOTES = new CopyOnWriteArrayList<>();
    private static final List<LifeSporeMote> LIFE_SPORES = new CopyOnWriteArrayList<>();

    @Nullable
    private static TextureTarget refractionFbo = null;

    private CalligraphyConceptualVfx() {
    }

    public static void clearAll() {
        WIND_VORTICES.clear();
        FIRE_VORTICES.clear();
        VOID_PRISONS.clear();
        PRISON_RIPPLES.clear();
        DEATH_ENTITIES.clear();
        SKY_WITHERS.clear();
        LIFE_BLOOMS.clear();
        FLESH_SHREDS.clear();
        FIRE_ASH_MOTES.clear();
        DEATH_ASH_MOTES.clear();
        LIFE_SPORES.clear();
        TextureTarget toFree = refractionFbo;
        refractionFbo = null;
        if (toFree != null) {
            if (RenderSystem.isOnRenderThread()) {
                toFree.destroyBuffers();
            } else {
                RenderSystem.recordRenderCall(toFree::destroyBuffers);
            }
        }
    }

    public static void prune(long now) {
        CalligraphyEntityDissolveRenderer.prune(now);
        WIND_VORTICES.removeIf(w -> w.isExpired(now));
        FIRE_VORTICES.removeIf(f -> f.isExpired(now));
        PRISON_RIPPLES.removeIf(r -> r.isExpired(now));
        DEATH_ENTITIES.removeIf(e -> e.isExpired(now));
        SKY_WITHERS.removeIf(s -> s.isExpired(now));
        LIFE_BLOOMS.removeIf(l -> l.isExpired(now));
        FLESH_SHREDS.removeIf(f -> f.isExpired(now));
        FIRE_ASH_MOTES.removeIf(f -> f.isExpired(now));
        DEATH_ASH_MOTES.removeIf(d -> d.isExpired(now));
        LIFE_SPORES.removeIf(s -> s.isExpired(now));
    }

    static boolean hasActiveCeiling(long now) {
        for (var fx : SKY_WITHERS) {
            if (!fx.isExpired(now)) return true;
        }
        return false;
    }

    public static boolean isEmpty() {
        return WIND_VORTICES.isEmpty() && FIRE_VORTICES.isEmpty()
                && VOID_PRISONS.isEmpty() && PRISON_RIPPLES.isEmpty()
                && DEATH_ENTITIES.isEmpty()
                && SKY_WITHERS.isEmpty() && LIFE_BLOOMS.isEmpty()
                && FLESH_SHREDS.isEmpty() && FIRE_ASH_MOTES.isEmpty()
                && DEATH_ASH_MOTES.isEmpty() && LIFE_SPORES.isEmpty();
    }

    public static void addWindVortex(UUID caster, double x, double y, double z, float dx, float dy, float dz, long seed, long durMs) {
        long now = System.currentTimeMillis();
        // One field per cast. Opposite gusts may legitimately intersect.
        for (WindVortexVfx existing : WIND_VORTICES) {
            if (existing.caster.equals(caster) && !existing.isExpired(now)
                    && (existing.seed==seed || now-existing.startMs<120)) return;
        }
        WIND_VORTICES.add(new WindVortexVfx(caster, x, y, z, dx, dy, dz, seed, now, durMs));
        AuthorCalligraphyRenderer.addCameraShake(x, y, z, 3.8f, 2200L);
    }

    public static void addFireVortex(int targetId, double x, double y, double z, long seed, long durMs) {
        if (targetId >= 0 && FIRE_VORTICES.stream().anyMatch(f -> f.targetEntityId == targetId)) return;
        FIRE_VORTICES.add(new FireVortexVfx(targetId, x, y, z, seed, System.currentTimeMillis(), durMs));
        if (targetId < 0) AuthorCalligraphyRenderer.addCameraShake(x, y, z, 2.1f, 1100L);
    }

    public static void addFireBlockAsh(double x, double y, double z, float delayFrac, float primaryFlag,
                                       long seed, long durMs, float burnTick, @Nullable String blockRegId) {
        long now = System.currentTimeMillis();
        if (primaryFlag > 0.5f) {
            addFireVortex(-1, x, y - 0.45, z, seed, durMs);
        }
        SplittableRandom rng = new SplittableRandom(seed ^ 0x46495245L);
        long delayMs = burnTick > 0 ? Math.round(Mth.clamp(burnTick, 1, 96)*50)
                : Math.round((.333f + Mth.clamp(delayFrac, 0.0f, 0.65f)) * durMs);
        for (int i = 0; i < 26 && FIRE_ASH_MOTES.size() < MAX_LIVE_MOTES; i++) {
            boolean ember = (i % 3) == 0;
            FIRE_ASH_MOTES.add(new FireAshMote(
                    x + (rng.nextDouble() - 0.5) * 0.92,
                    y + (rng.nextDouble() - 0.5) * 0.92,
                    z + (rng.nextDouble() - 0.5) * 0.92,
                    (float) (rng.nextDouble() - 0.5) * 0.45f,
                    0.85f + (float) rng.nextDouble() * 1.25f,
                    (float) (rng.nextDouble() - 0.5) * 0.45f,
                    ember ? (0.042f + (float) rng.nextDouble() * 0.035f) : (0.045f + (float) rng.nextDouble() * 0.045f),
                    ember,
                    (float) (rng.nextDouble() - 0.5) * 9.0f,
                    now + delayMs - (ember ? 410L : 0L) + rng.nextLong(290L),
                    1150L + rng.nextLong(650L)));
        }
    }

    public static void addDeathEntityAsh(int targetEntityId, double x, double y, double z, UUID casterUuid,
                                         float width, float height, long seed, long durMs) {
        long now = System.currentTimeMillis();
        float w = Math.max(0.6f, width);
        float h = Math.max(1.0f, height);
        DEATH_ENTITIES.add(new DeathEntityAshVfx(targetEntityId, x, y, z, casterUuid, w, h, seed, now, durMs));
        SplittableRandom rng = new SplittableRandom(seed ^ 0x44454154L);
        long staggerSpan = Math.max(400L, Math.min(1800L, Math.round(durMs * 0.55f)));
        for (int i = 0; i < 130; i++) {
            double sx = x + (rng.nextDouble() - 0.5) * w * 1.3;
            double sy = y + rng.nextDouble() * h;
            double sz = z + (rng.nextDouble() - 0.5) * w * 1.3;
            DEATH_ASH_MOTES.add(new DeathAshMote(
                    sx, sy, sz,
                    casterUuid,
                    (float) (rng.nextDouble() - 0.5) * 2.8f,
                    1.0f + (float) rng.nextDouble() * 2.1f,
                    (float) (rng.nextDouble() - 0.5) * 2.8f,
                    0.045f + (float) rng.nextDouble() * 0.045f,
                    (i % 3) == 0,
                    (float) (rng.nextDouble() - 0.5) * 11.0f,
                    now + rng.nextLong(staggerSpan),
                    1200L + rng.nextLong(550L)));
        }
        AuthorCalligraphyRenderer.addCameraShake(x, y, z, 1.4f, 650L);
    }

    public static void syncVoidPrison(@Nullable UUID prisoner, int targetEntityId, double cx, double cy, double cz,
                                      float radius, float height, long seed, boolean active, boolean restoring) {
        if (prisoner == null) return;
        var previous = VOID_PRISONS.get(prisoner);
        if (!active && (previous == null || previous.seed != seed)) return;
        if (!active || previous == null || previous.seed != seed) {
            PRISON_RIPPLES.removeIf(r -> r.prisonerUuid.equals(prisoner));
        }
        if (!active) VOID_PRISONS.remove(prisoner);
        else {
            long opened = restoring ? 0L : System.currentTimeMillis();
            VOID_PRISONS.put(prisoner, new VoidPrisonVfx(prisoner, targetEntityId, cx, cy, cz, radius, height, seed, opened));
        }
    }

    public static void addPrisonImpact(@Nullable UUID prisoner, double x, double y, double z, long seed) {
        VoidPrisonVfx vp = prisoner != null ? VOID_PRISONS.get(prisoner) : null;
        if (vp == null || vp.seed != seed || !Double.isFinite(x+y+z)) return;
        Vec3 hit = new Vec3(x,y,z);
        PRISON_RIPPLES.add(new PrisonImpactRipple(prisoner, seed, hit, System.currentTimeMillis(), 950L));
    }

    public static void addDeathBlockAsh(double x, double y, double z, UUID casterUuid,
                                        float br, float bg, float bb, long seed, long durMs) {
        addDeathBlockAsh(x, y, z, casterUuid, br, bg, bb, seed, durMs, "minecraft:stone");
    }

    public static void addDeathBlockAsh(double x, double y, double z, UUID casterUuid,
                                        float br, float bg, float bb, long seed, long durMs,
                                        @Nullable String blockRegId) {
        long now = System.currentTimeMillis();
        SplittableRandom rng = new SplittableRandom(seed);
        int grains = durMs < 2000L ? 24 : 95;
        for (int i = 0; i < grains && DEATH_ASH_MOTES.size() < MAX_LIVE_MOTES; i++) {
            DEATH_ASH_MOTES.add(new DeathAshMote(
                    x + (rng.nextDouble() - 0.5) * 0.90,
                    y + (rng.nextDouble() - 0.5) * 0.90,
                    z + (rng.nextDouble() - 0.5) * 0.90,
                    casterUuid,
                    (float) (rng.nextDouble() - 0.5) * 2.6f,
                    0.9f + (float) rng.nextDouble() * 1.9f,
                    (float) (rng.nextDouble() - 0.5) * 2.6f,
                    0.045f + (float) rng.nextDouble() * 0.050f,
                    i % 3 == 0,
                    (float) (rng.nextDouble() - 0.5) * 11.0f,
                    now + 180L + rng.nextLong(720L),
                    1350L + rng.nextLong(550L)));
        }
    }

    public static void addDeathSkyWither(double cx, double cy, double cz, UUID casterUuid, long seed, long durMs) {
        long now = System.currentTimeMillis();
        SKY_WITHERS.add(new SkyWitherVfx(cx, cy, cz, casterUuid, seed, now, durMs));
        SplittableRandom rng = new SplittableRandom(seed ^ 0x5555AAAA5555AAAAL);
        for (int i = 0; i < 240; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double rad = 6.0 + rng.nextDouble() * 64.0;
            double sy = cy + rng.nextDouble() * 24.0 - (rad * rad) / 160.0;
            DEATH_ASH_MOTES.add(new DeathAshMote(
                    cx + Math.cos(ang) * rad, sy, cz + Math.sin(ang) * rad,
                    casterUuid,
                    (float) (rng.nextDouble() - 0.5) * 9.5f,
                    -6.0f - (float) rng.nextDouble() * 7.5f,
                    (float) (rng.nextDouble() - 0.5) * 9.5f,
                    0.10f + (float) rng.nextDouble() * 0.10f,
                    i % 3 == 0,
                    (float) (rng.nextDouble() - 0.5) * 9.0f,
                    now + rng.nextLong(3500L),
                    2400L + rng.nextLong(1000L)));
        }
        AuthorCalligraphyRenderer.addCameraShake(cx, cy - 30.0, cz, 3.6f, 1750L);
    }

    public static void addLifeBloom(int targetId, double x, double y, double z, float width, float height, long seed, long durMs) {
        LIFE_BLOOMS.add(new LifeBloomVfx(targetId, x, y, z, width, height, seed, System.currentTimeMillis(), Math.max(2600L, durMs + 600L)));
    }

    public static void bindLifeBloomEntity(double x, double y, double z, float width, float height,
                                           int targetId, long seed, long durMs) {
        for (int i = 0; i < LIFE_BLOOMS.size(); i++) {
            LifeBloomVfx lb = LIFE_BLOOMS.get(i);
            double dx = lb.x - x, dy = lb.y - y, dz = lb.z - z;
            if (lb.targetEntityId < 0 && (dx * dx + dy * dy + dz * dz) <= 16.0) {
                LIFE_BLOOMS.set(i, new LifeBloomVfx(targetId, lb.x, lb.y, lb.z,
                        Math.max(lb.width, width), Math.max(lb.height, height),
                        lb.seed, lb.startMs, Math.max(lb.durationMs, durMs + 800L)));
                return;
            }
        }
        addLifeBloom(targetId, x, y, z, width, height, seed, durMs);
    }

    public static void spawnWindFleshShred(double x, double y, double z, float dx, float dy, float dz, int kind) {
        if (FLESH_SHREDS.size() >= MAX_LIVE_MOTES) return;
        long now = System.currentTimeMillis();
        SplittableRandom r = new SplittableRandom(Double.doubleToLongBits(x * 31.7 + y * 13.3 + z * 47.1) ^ now);
        // Advect faster than the swept body. Turbulence stays perpendicular to the gust.
        float speed = 15.5f + (float)r.nextDouble()*6f - kind*.6f;
        float drift = (float)(r.nextDouble()-.5)*3.4f;
        FLESH_SHREDS.add(new FleshShred(
                x, y, z,
                dx * speed - dz * drift,
                0.8f + (float) r.nextDouble() * 2.2f,
                dz * speed + dx * drift,
                0.042f + (float) r.nextDouble() * 0.045f,
                (float) (r.nextDouble() - 0.5) * 18.0f,
                kind, now, 950L + r.nextLong(600L)));
    }

    public static void spawnFireAshFlake(double x, double y, double z, boolean ember) {
        if (FIRE_ASH_MOTES.size() >= MAX_LIVE_MOTES) return;
        long now = System.currentTimeMillis();
        SplittableRandom r = new SplittableRandom(Double.doubleToLongBits(x * 19.3 + y * 53.1) ^ now);
        FIRE_ASH_MOTES.add(new FireAshMote(
                x, y, z,
                (float) (r.nextDouble() - 0.5) * 1.25f,
                ember ? (1.1f + (float) r.nextDouble() * 1.7f) : (0.56f + (float) r.nextDouble() * 1.12f),
                (float) (r.nextDouble() - 0.5) * 1.25f,
                ember ? (0.009f + (float) r.nextDouble() * 0.012f) : (0.012f + (float) r.nextDouble() * 0.022f),
                ember, (float) (r.nextDouble() - 0.5) * 11.0f,
                now, ember ? 950L + r.nextLong(480L) : 2100L + r.nextLong(900L)));
    }

    public static void spawnDeathAshToBrush(double x, double y, double z, UUID casterUuid) {
        if (DEATH_ASH_MOTES.size() >= MAX_LIVE_MOTES) return;
        long now = System.currentTimeMillis();
        SplittableRandom r = new SplittableRandom(Double.doubleToLongBits(x * 11.1 + z * 29.7) ^ now);
        DEATH_ASH_MOTES.add(new DeathAshMote(
                x, y, z, casterUuid,
                (float) (r.nextDouble() - 0.5) * 2.8f,
                1.1f + (float) r.nextDouble() * 2.1f,
                (float) (r.nextDouble() - 0.5) * 2.8f,
                0.045f + (float) r.nextDouble() * 0.045f,
                r.nextInt(3) == 0,
                (float) (r.nextDouble() - 0.5) * 11.0f,
                now, 1250L + r.nextLong(500L)));
    }

    public static void spawnLifeSpore(double x, double y, double z) {
        if (LIFE_SPORES.size() >= MAX_LIVE_MOTES) return;
        long now = System.currentTimeMillis();
        SplittableRandom r = new SplittableRandom(Double.doubleToLongBits(x * 41.3 + y * 17.9 + z * 23.1) ^ now);
        LIFE_SPORES.add(new LifeSporeMote(
                x, y, z,
                (float) (r.nextDouble() - 0.5) * 0.75f,
                0.65f + (float) r.nextDouble() * 1.25f,
                (float) (r.nextDouble() - 0.5) * 0.75f,
                0.032f + (float) r.nextDouble() * 0.028f,
                now, 950L + r.nextLong(550L)));
    }

    // ---------- Atmosphere, Fog Grading, Wind Buffeting & Screen Overlays ----------

    public static void applyFogColor(ViewportEvent.ComputeFogColor event, Vec3 camPos, long now) {
        if (!SKY_WITHERS.isEmpty()) {
            float skyFade = 0.0f;
            for (SkyWitherVfx sw : SKY_WITHERS) {
                float t = Mth.clamp((now - sw.startMs) / (float) sw.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.78f, t);
                skyFade = Math.max(skyFade, 0.65f * env);
            }
            if (skyFade > 0.01f) {
                event.setRed(Mth.lerp(skyFade, event.getRed(), 0.10f));
                event.setGreen(Mth.lerp(skyFade, event.getGreen(), 0.095f));
                event.setBlue(Mth.lerp(skyFade, event.getBlue(), 0.095f));
                return;
            }
        }
        if (!WIND_VORTICES.isEmpty()) {
            float windMix = 0.0f;
            for (WindVortexVfx wv : WIND_VORTICES) {
                double d = camPos.distanceTo(new Vec3(wv.x, wv.y, wv.z));
                if (d < 96.0) {
                    float t = Mth.clamp((now - wv.startMs) / (float) wv.durationMs, 0.0f, 1.0f);
                    float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.80f, t);
                    windMix = Math.max(windMix, 0.48f * env * (float) Mth.clamp(1.0 - d / 96.0, 0.0, 1.0));
                }
            }
            if (windMix > 0.01f) {
                event.setRed(Mth.lerp(windMix, event.getRed(), 0.24f));
                event.setGreen(Mth.lerp(windMix, event.getGreen(), 0.27f));
                event.setBlue(Mth.lerp(windMix, event.getBlue(), 0.30f));
                return;
            }
        }
        if (!FIRE_VORTICES.isEmpty()) {
            float fireMix = 0.0f;
            for (FireVortexVfx fv : FIRE_VORTICES) {
                double d = camPos.distanceTo(new Vec3(fv.x, fv.y, fv.z));
                if (d < 84.0) {
                    float t = Mth.clamp((now - fv.startMs) / (float) fv.durationMs, 0.0f, 1.0f);
                    float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.80f, t);
                    fireMix = Math.max(fireMix, 0.38f * env * (float) Mth.clamp(1.0 - d / 84.0, 0.0, 1.0));
                }
            }
            if (fireMix > 0.01f) {
                event.setRed(Mth.lerp(fireMix, event.getRed(), 0.20f));
                event.setGreen(Mth.lerp(fireMix, event.getGreen(), 0.07f));
                event.setBlue(Mth.lerp(fireMix, event.getBlue(), 0.04f));
                return;
            }
        }
        if (!LIFE_BLOOMS.isEmpty()) {
            float lifeMix = 0.0f;
            for (LifeBloomVfx lb : LIFE_BLOOMS) {
                double d = camPos.distanceTo(new Vec3(lb.x, lb.y, lb.z));
                if (d < 84.0) {
                    float t = Mth.clamp((now - lb.startMs) / (float) lb.durationMs, 0.0f, 1.0f);
                    float env = smoothstep(0.0f, 0.16f, t) * smoothstep(1.0f, 0.72f, t);
                    lifeMix = Math.max(lifeMix, 0.28f * env * (float) Mth.clamp(1.0 - d / 84.0, 0.0, 1.0));
                }
            }
            if (lifeMix > 0.01f) {
                event.setRed(Mth.lerp(lifeMix, event.getRed(), 0.12f));
                event.setGreen(Mth.lerp(lifeMix, event.getGreen(), 0.28f));
                event.setBlue(Mth.lerp(lifeMix, event.getBlue(), 0.15f));
            }
        }
    }

    public static void applyCameraAngles(ViewportEvent.ComputeCameraAngles event, Vec3 camPos, long now) {
        if (WIND_VORTICES.isEmpty()) return;
        float buff = computeWindBuffet(camPos, now);
        if (buff > 0.02f) {
            float sec = (now % 10000L) * 0.052f;
            event.setRoll(event.getRoll() + Mth.sin(sec * 2.4f) * 1.45f * buff);
            event.setYaw(event.getYaw() + Mth.cos(sec * 3.1f) * 0.85f * buff);
            event.setPitch(event.getPitch() + Mth.sin(sec * 4.3f) * 0.45f * buff);
        }
    }

    public static void renderScreenOverlay(GuiGraphics g, int sw, int sh, Vec3 camPos, long now) {
        float windBuff = computeWindBuffet(camPos, now);
        if (windBuff > 0.02f) {
            int edgeAlpha = Math.round(38 * windBuff);
            int topCol = (edgeAlpha << 24) | 0xD8ECF8;
            int sideCol = (Math.round(28 * windBuff) << 24) | 0xD8ECF8;
            g.fillGradient(0, 0, sw, 32, topCol, 0x00000000);
            g.fillGradient(0, sh - 32, sw, sh, 0x00000000, topCol);
            g.fillGradient(0, 0, 26, sh, sideCol, 0x00000000);
            g.fillGradient(sw - 26, 0, sw, sh, 0x00000000, sideCol);
        }

        if (!FIRE_VORTICES.isEmpty()) {
            float heat = 0.0f;
            for (FireVortexVfx fv : FIRE_VORTICES) {
                double d = camPos.distanceTo(new Vec3(fv.x, fv.y, fv.z));
                if (d < 42.0) {
                    float t = Mth.clamp((now - fv.startMs) / (float) fv.durationMs, 0.0f, 1.0f);
                    float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.78f, t);
                    heat = Math.max(heat, env * (float) Mth.clamp(1.0 - d / 42.0, 0.0, 1.0));
                }
            }
            if (heat > 0.02f) {
                int col = (Math.round(46 * heat) << 24) | 0xFF4A10;
                g.fillGradient(0, 0, sw, 24, col, 0x00000000);
                g.fillGradient(0, sh - 24, sw, sh, 0x00000000, col);
            }
        }
    }

    private static float computeWindBuffet(Vec3 camPos, long now) {
        float buff = 0.0f;
        for (WindVortexVfx wv : WIND_VORTICES) {
            double d = camPos.distanceTo(new Vec3(wv.x, wv.y, wv.z));
            if (d < 48.0) {
                float t = Mth.clamp((now - wv.startMs) / (float) wv.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.12f, t) * smoothstep(1.0f, 0.78f, t);
                buff = Math.max(buff, env * (float) Mth.clamp(1.0 - d / 48.0, 0.0, 1.0));
            }
        }
        return buff;
    }

    // ---------- AFTER_SKY Stage: ModShaders.skyWitherDome (discard keeps real MC sky intact until torn!) ----------

    public static void renderSkyStage(Minecraft mc, PoseStack pose, Vec3 camPos, long now) {
        if (SKY_WITHERS.isEmpty() || mc.level == null || com.abovethememe.photo.Viewer.backdrop()) return;
        SkyWitherVfx active = SKY_WITHERS.get(0);
        float p = Mth.clamp((now - active.startMs) / (float) active.durationMs, 0.0f, 1.0f);
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance skyShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.skyWitherDome)
                ? ModShaders.skyWitherDome : null;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        try {
            Matrix4f mat = pose.last().pose();
            BufferBuilder bb = null;
            if (skyShader != null) {
                skyShader.safeGetUniform("InvSkyMat").set(new Matrix4f(mat).invert());
                skyShader.safeGetUniform("Time").set(sec);
                skyShader.safeGetUniform("Progress").set(p);
                skyShader.safeGetUniform("Seed").set((float) (active.seed & 0xFFFFL) * 0.01f);
                RenderSystem.setShader(() -> skyShader);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                float r = 96.0f;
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
                float env = smoothstep(0.04f, 0.25f, p) * smoothstep(1.0f, 0.78f, p);
                boolean packed = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
                int domeAlpha = Math.round((packed ? 222 : 145) * env);
                if (domeAlpha > 2) {
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                    // Geometry beyond the active fog distance vanishes in some shader packs.
                    float r = packed ? Mth.clamp(mc.options.getEffectiveRenderDistance() * 6f, 20f, 64f) : 92f;
                    float seam = r * .78f;
                    int stacks = packed ? 24 : 8;
                    int slices = packed ? 36 : 18;
                    for (int i = 0; i < stacks; i++) {
                        float phi0 = (i / (float) stacks) * Mth.HALF_PI;
                        float phi1 = ((i + 1) / (float) stacks) * Mth.HALF_PI;
                        for (int j = 0; j < slices; j++) {
                            float th0 = (j / (float) slices) * Mth.TWO_PI;
                            float th1 = ((j + 1) / (float) slices) * Mth.TWO_PI;
                            float x00 = r * Mth.cos(phi0) * Mth.cos(th0), y00 = r * Mth.sin(phi0), z00 = r * Mth.cos(phi0) * Mth.sin(th0);
                            float x10 = r * Mth.cos(phi0) * Mth.cos(th1), z10 = r * Mth.cos(phi0) * Mth.sin(th1);
                            float x01 = r * Mth.cos(phi1) * Mth.cos(th0), y01 = r * Mth.sin(phi1), z01 = r * Mth.cos(phi1) * Mth.sin(th0);
                            float x11 = r * Mth.cos(phi1) * Mth.cos(th1), z11 = r * Mth.cos(phi1) * Mth.sin(th1);
                            Meshes.vertex(bb, mat, x00, y00, z00).setColor(22, 20, 24, domeAlpha);
                            Meshes.vertex(bb, mat, x10, y00, z10).setColor(22, 20, 24, domeAlpha);
                            Meshes.vertex(bb, mat, x11, y01, z11).setColor(36, 33, 35, domeAlpha);
                            Meshes.vertex(bb, mat, x01, y01, z01).setColor(36, 33, 35, domeAlpha);
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb),
                            com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                    int fissureAlpha = Math.round((packed ? 255 : 180) * env);
                    for (int f = 0; f < 16; f++) {
                        float baseAz = (f / 16.0f) * Mth.TWO_PI + ((active.seed & 15) * 0.21f);
                        float prevAz = baseAz;
                        float prevEl = 1.53f - .16f * Mth.sin(f * 3.6f);
                        float initialEl = prevEl;
                        float spread = smoothstep(.04f + (f % 4) * .035f, .58f, p);
                        for (int s = 1; s <= 12; s++) {
                            float u = s / 12.0f;
                            float nextAz = baseAz + Mth.sin(s * 2.3f + f) * .105f * spread;
                            float nextEl = Mth.lerp(u * spread, initialEl, .12f + .14f * (f % 3));
                            Vec3 p0 = new Vec3(seam * Mth.cos(prevEl) * Mth.cos(prevAz), seam * Mth.sin(prevEl), seam * Mth.cos(prevEl) * Mth.sin(prevAz));
                            Vec3 p1 = new Vec3(seam * Mth.cos(nextEl) * Mth.cos(nextAz), seam * Mth.sin(nextEl), seam * Mth.cos(nextEl) * Mth.sin(nextAz));
                            Vec3 side = p1.subtract(p0).cross(p0);
                            if (side.lengthSqr() > 1e-4) {
                                emitColorRibbonSeg(bb, mat, p0, p1, side.normalize(),
                                        seam * .0032f * (1 - u * .6f), seam * .0028f * (1 - u * .7f),
                                        255, 219, 159, fissureAlpha);
                            }
                            prevAz = nextAz;
                            prevEl = nextEl;
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), packed
                            ? com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT
                            : com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
                }
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    // ---------- AFTER_TRANSLUCENT_BLOCKS Stage ----------

    public static void renderTranslucentStage(Minecraft mc, PoseStack pose, Vec3 camPos, Quaternionf camRot, float pt, long now) {
        if (mc.level == null || isEmpty()) return;
        if (!WIND_VORTICES.isEmpty() || !FLESH_SHREDS.isEmpty()) {
            renderWindSlipstreams(mc, pose, camPos, camRot, pt, now);
        }
        if (!FIRE_VORTICES.isEmpty() || !FIRE_ASH_MOTES.isEmpty()) {
            renderFireInfernoAndAshes(mc, pose, camPos, camRot, pt, now);
        }
        if (com.abovethememe.photo.Viewer.backdrop()) return;
        if (!VOID_PRISONS.isEmpty()) {
            renderVoidPrisonCubes(mc, pose, camPos, now, VOID_PRISONS.values(), PRISON_RIPPLES);
        }
        if (!SKY_WITHERS.isEmpty() || !DEATH_ENTITIES.isEmpty() || !DEATH_ASH_MOTES.isEmpty()) {
            renderDeathCollapseAndBrushStream(mc, pose, camPos, camRot, pt, now);
        }
        if (!LIFE_BLOOMS.isEmpty() || !LIFE_SPORES.isEmpty()) {
            renderLifeBotanicalAccents(mc, pose, camPos, camRot, pt, now);
        }
    }

    // ---------- 1. WIND Translucent: Massive 26-Block Raging Hurricane Streamlines & Racing Dust Squalls ----------

    private static void renderWindSlipstreams(Minecraft mc, PoseStack pose, Vec3 camPos,
                                              Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance ribbonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.volumetricRibbonGlow)
                ? ModShaders.volumetricRibbonGlow : null;

        // Emissive render types under shader packs can wash out the full corridor.
        float transmission = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive() ? .36f : 1;
        for (WindVortexVfx wv : WIND_VORTICES) {
            float t = Mth.clamp((now - wv.startMs) / (float) wv.durationMs, 0.0f, 1.0f);
            float env = transmission * smoothstep(0.0f, 0.10f, t) * smoothstep(1.0f, 0.85f, t);

            Vec3 center = new Vec3(wv.x, wv.y + 0.8, wv.z);
            Vec3 windDir = new Vec3(wv.dirX, 0.0, wv.dirZ);
            if (windDir.lengthSqr() < 1e-4) windDir = new Vec3(1, 0, 0);
            windDir = windDir.normalize();
            Vec3 perp = new Vec3(-windDir.z, 0.0, windDir.x).normalize();

            pose.pushPose();
            try {
                pose.translate(center.x - camPos.x, center.y - camPos.y, center.z - camPos.z);
                Matrix4f mat = pose.last().pose();

                // 18 Sleek Laminar-Flow Wind Ribbons + 8 Wide Volumetric Airflow Veil Sheets (clean, non-tangled)
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                if (ribbonShader != null) {
                    ribbonShader.safeGetUniform("Time").set(sec);
                    ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                    RenderSystem.setShader(() -> ribbonShader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
                }
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int sh = 0; sh < 18; sh++) {
                    float lat = ((sh % 6) / 5.0f - 0.5f) * 18.0f;
                    float yBase = 0.35f + (sh / 6) * 2.25f;
                    float cycle = (sec * 1.45f + (sh / 6) * 0.18f + (sh % 6) * 0.08f) % 1.0f;
                    float sWave = Mth.sin(cycle * Mth.PI);
                    float gustAlpha = env * sWave;
                    int a = Math.round((52 + (sh % 3) * 12) * gustAlpha);
                    if (a <= 4) continue;

                    float startFwd = Mth.lerp(cycle, -3.5f, 16.5f);
                    float gustLen = 11.5f;
                    int segs = 14;
                    Vec3 prev = null;
                    for (int k = 0; k <= segs; k++) {
                        float u = k / (float) segs;
                        float fwdDist = startFwd + u * gustLen;
                        float eddyLat = lat + Mth.sin(u * 2.2f + lat * 0.14f - sec * 3.0f) * 0.30f;
                        float eddyY = yBase + Mth.cos(u * 1.8f + lat * 0.12f) * 0.18f + u * 0.30f;
                        Vec3 cur = perp.scale(eddyLat).add(windDir.scale(fwdDist)).add(0.0, eddyY, 0.0);
                        if (prev != null) {
                            float taper = (float) Math.pow(Math.max(0.0f, Mth.sin(u * Mth.PI)), 1.35f);
                            float w = (0.085f + (sh % 3) * 0.022f) * taper;
                            emitRibbonSeg(bb, mat, prev, cur, new Vec3(0, 1, 0), w, w, (k - 1) / (float) segs, u,
                                    210, 232, 245, a);
                        }
                        prev = cur;
                    }
                }
                for (int vs = 0; vs < 8; vs++) {
                    float lat = (vs / 7.0f - 0.5f) * 17.5f;
                    float yBase = 1.05f + (vs % 2) * 1.65f;
                    float cycle = (sec * 1.10f + vs * 0.125f) % 1.0f;
                    int a = Math.round((26 + (vs % 3) * 8) * env * Mth.sin(cycle * Mth.PI));
                    if (a <= 2) continue;

                    float startFwd = Mth.lerp(cycle, -4.0f, 15.0f);
                    float veilLen = 13.0f;
                    int segs = 10;
                    Vec3 prev = null;
                    for (int k = 0; k <= segs; k++) {
                        float u = k / (float) segs;
                        float fwdDist = startFwd + u * veilLen;
                        float eddyLat = lat + Mth.sin(u * 1.9f + lat * 0.14f - sec * 2.6f) * 0.25f;
                        float eddyY = yBase + u * 0.28f;
                        Vec3 cur = perp.scale(eddyLat).add(windDir.scale(fwdDist)).add(0.0, eddyY, 0.0);
                        if (prev != null) {
                            float w = (0.58f + (vs % 3) * 0.16f) * Mth.sin(u * Mth.PI);
                            emitRibbonSeg(bb, mat, prev, cur, new Vec3(0, 1, 0), w, w, (k - 1) / (float) segs, u,
                                    198, 224, 240, a);
                        }
                        prev = cur;
                    }
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

                // 16 Cohesive Low-Altitude Racing Mist & Dust Squalls aligned smoothly along windDir
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int sq = 0; sq < 16; sq++) {
                    float lat = ((sq / 15.0f) - 0.5f) * 18.0f;
                    float cycle = (sec * 1.15f + sq * 0.0625f) % 1.0f;
                    float fwdDist = Mth.lerp(cycle, -3.0f, 24.0f);
                    float yPos = 0.35f + (sq % 3) * 0.75f;
                    int sa = Math.round(68 * env * Mth.sin(cycle * Mth.PI));
                    if (sa <= 3) continue;
                    Vec3 pos = perp.scale(lat).add(windDir.scale(fwdDist)).add(0.0, yPos, 0.0);
                    float hw = 3.4f + (sq % 3) * 0.7f;
                    float hh = 0.62f + (sq % 2) * 0.20f;
                    int lum = 74 + (sq % 3) * 12;
                    pose.pushPose();
                    try {
                        pose.translate(pos.x, pos.y, pos.z);
                        pose.mulPose(camRot);
                        emitTexturedQuad(bb, pose.last().pose(), hw, hh, lum, lum + 8, lum + 16, sa);
                    } finally {
                        pose.popPose();
                    }
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
            } finally {
                pose.popPose();
            }
        }

        // Torn Organic Dermal/Muscle/Bone Shreds & Swept Arterial Blood-Mist (ZERO solid colored boxes!)
        if (!FLESH_SHREDS.isEmpty()) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getFleshShredId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f idMat = pose.last().pose();
            for (FleshShred fs : FLESH_SHREDS) {
                float lt = Mth.clamp((now - fs.startMs) / (float) fs.lifeMs, 0.0f, 1.0f);
                float age = (now - fs.startMs) * 0.001f;
                double px = fs.x + fs.vx * age - camPos.x;
                double py = fs.y + fs.vy * age - 1.15 * age * age - camPos.y;
                double pz = fs.z + fs.vz * age - camPos.z;
                Vec3 velDir = new Vec3(fs.vx, fs.vy - 2.3 * age, fs.vz);
                if (velDir.lengthSqr() < 1e-4) velDir = new Vec3(1, 0, 0);
                velDir = velDir.normalize();
                Vec3 cur = new Vec3(px, py, pz);
                Vec3 side = velDir.cross(camPos.subtract(new Vec3(fs.x + fs.vx * age, fs.y + fs.vy * age - 1.15 * age * age, fs.z + fs.vz * age)));
                if (side.lengthSqr() < 1e-5) side = new Vec3(0, 1, 0);
                else side = side.normalize();

                int a = Math.round(235 * (1.0f - lt * 0.85f));
                int r = fs.kind == 1 ? 148 : (fs.kind == 2 ? 220 : 168);
                int g = fs.kind == 1 ? 18 : (fs.kind == 2 ? 210 : 126);
                int b = fs.kind == 1 ? 22 : (fs.kind == 2 ? 192 : 104);
                float halfLen = fs.size * (1.85f - lt * 0.45f);
                float roll = fs.rotSpeed * age;
                float halfW = fs.size * (0.72f - lt * 0.25f)*(.18f+.82f*Math.abs(Mth.cos(roll)));
                side = side.scale(Mth.cos(roll*.5f)).add(velDir.cross(side).scale(Mth.sin(roll*.5f)));
                emitRibbonSeg(bb, idMat, cur.subtract(velDir.scale(halfLen)), cur.add(velDir.scale(halfLen)),
                        side, halfW * 0.7f, halfW, 0f, 1f, r, g, b, a);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int idx = 0; idx < FLESH_SHREDS.size(); idx += 3) {
                FleshShred fs = FLESH_SHREDS.get(idx);
                if (fs.kind != 1) continue;
                float lt = Mth.clamp((now - fs.startMs) / (float) fs.lifeMs, 0.0f, 1.0f);
                float age = (now - fs.startMs) * 0.001f;
                double px = fs.x + fs.vx * age - camPos.x;
                double py = fs.y + fs.vy * age - 0.65 * age * age - camPos.y;
                double pz = fs.z + fs.vz * age - camPos.z;
                float sz = fs.size * (2.6f + lt * 3.8f);
                int ma = Math.round(78 * (1.0f - lt));
                pose.pushPose();
                try {
                    pose.translate(px, py, pz);
                    pose.mulPose(camRot);
                    emitTexturedQuad(bb, pose.last().pose(), sz, sz, 118, 12, 16, ma);
                } finally {
                    pose.popPose();
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
        }
    }

    // ---------- 2. FIRE Translucent: Spark -> Circular Molten Scorch (Mode=1) -> Volumetric Flame Sheets (Mode=0) + Ash ----------

    private static void renderFireInfernoAndAshes(Minecraft mc, PoseStack pose, Vec3 camPos, Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance fireShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.volumetricFireShell)
                ? ModShaders.volumetricFireShell : null;
        boolean shaderPackFire = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();

        for (FireVortexVfx fv : FIRE_VORTICES) {
            float t = Mth.clamp((now - fv.startMs) / (float) fv.durationMs, 0.0f, 1.0f);

            Vec3 center = new Vec3(fv.x, fv.y + 0.05, fv.z);
            float entW = 0.8f;
            float entH = 1.8f;
            Vec3 impact = new Vec3(0,.52,0);
            boolean body = fv.targetEntityId >= 0;
            if (body) {
                var effect = CalligraphyEntityDissolveRenderer.getActiveEffect(fv.targetEntityId);
                if (effect == null || effect.fire == null || effect.seed != fv.seed ||
                        !(mc.level.getEntity(fv.targetEntityId) instanceof net.minecraft.world.entity.LivingEntity living)
                        || living.isRemoved()) continue;
                center = living.getPosition(pt);
                impact = effect.fire.spark(living);
                entW = Math.max(.35f,living.getBbWidth());
                entH = Math.max(.45f,living.getBbHeight());
            }

            pose.pushPose();
            try {
                pose.translate(center.x - camPos.x, center.y - camPos.y, center.z - camPos.z);
                Matrix4f mat = pose.last().pose();

                // The first small spark lifts directly off the same patch that starts to glow.
                if (t < .14f) {
                    float spFrac = Mth.clamp(t / .14f, 0, 1);
                    float spFade = 1 - smoothstep(.032f,.14f,t);
                    Vec3 spPos = impact.add(.04 * spFrac, .29 * spFrac * spFrac, -.027 * spFrac);
                    Vec3 prevTail = spPos.add(-.02,-.065-spFrac*.09,.01);

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    ShaderInstance ribbonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.volumetricRibbonGlow)
                            ? ModShaders.volumetricRibbonGlow : null;
                    if (ribbonShader != null) {
                        ribbonShader.safeGetUniform("Time").set(sec);
                        ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                        RenderSystem.setShader(() -> ribbonShader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
                    }
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    emitRibbonSeg(bb, mat, prevTail, spPos, new Vec3(0, 1, 0), 0.015f, 0.065f, 0f, 1f,
                            255, 224, 155, Math.round(240 * spFade));
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    pose.pushPose();
                    try {
                        pose.translate(spPos.x, spPos.y, spPos.z);
                        pose.mulPose(camRot);
                        emitTexturedQuad(bb, pose.last().pose(), 0.28f, 0.28f, 255, 232, 175, Math.round(245 * spFade));
                    } finally {
                        pose.popPose();
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
                }

                // Stage B (0.14..1.0): Circular Ground Scorch with Molten-Amber Voronoi Fissures + Volumetric 3D Flame Sheets
                if (t > (body ? .23f : .14f)) {
                    float flameEnv = body ? .46f * smoothstep(.23f,.41f,t) * (1 - smoothstep(.48f,.77f,t))
                            : smoothstep(0.14f, 0.42f, t) * (1.0f - smoothstep(0.53f, 0.9f, t));

                    // Circular Feathered Soot-and-Ash Burn Crater (ModShaders.volumetricFireShell Mode=1.0, ZERO Voronoi net!)
                    RenderSystem.defaultBlendFunc();
                    float scR = Math.max(1.02f, entW * 1.32f);
                    int sa = Math.round(220 * flameEnv);
                    if (!body && (fireShader != null || shaderPackFire)) {
                        if (fireShader != null) {
                            fireShader.safeGetUniform("Time").set(sec);
                            fireShader.safeGetUniform("Progress").set(t);
                            fireShader.safeGetUniform("Mode").set(1.0f);
                            RenderSystem.setShader(() -> fireShader);
                        } else {
                            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getCharcoalEmberId());
                        }
                        bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        Meshes.vertex(bb, mat, -scR, 0.035f, -scR).setColor(255, 118, 22, sa).setUv(0f, 0f);
                        Meshes.vertex(bb, mat, scR, 0.035f, -scR).setColor(255, 118, 22, sa).setUv(1f, 0f);
                        Meshes.vertex(bb, mat, scR, 0.035f, scR).setColor(255, 118, 22, sa).setUv(1f, 1f);
                        Meshes.vertex(bb, mat, -scR, 0.035f, scR).setColor(255, 118, 22, sa).setUv(0f, 1f);
                        com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
                    }

                    // Multi-Angle 3D Volumetric Flame Mantle (8 Outer Flame Tongues + 4 Crossed Inner Core Sheets -> looks rich even top-down!)
                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    if (!body && (fireShader != null || shaderPackFire)) {
                        if (fireShader != null) {
                            fireShader.safeGetUniform("Time").set(sec);
                            fireShader.safeGetUniform("Progress").set(t);
                            fireShader.safeGetUniform("Mode").set(0.0f);
                            RenderSystem.setShader(() -> fireShader);
                        } else {
                            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getFlameTongueId());
                        }
                        bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        int sheetCount = 8;
                        int fa = Math.round(147 * flameEnv);
                        for (int s = 0; s < sheetCount; s++) {
                            float ang = (s / (float) sheetCount) * Mth.TWO_PI + (fv.seed & 7) * 0.4f;
                            float rShell = entW * (0.58f + (s % 2) * 0.16f);
                            float hTop = entH * (1.23f + (s % 3) * 0.23f) * (0.58f + 0.42f * flameEnv);
                            int arcSegs = 4;
                            float arcSpan = 0.95f;
                            for (int k = 0; k < arcSegs; k++) {
                                float u0 = k / (float) arcSegs;
                                float u1 = (k + 1) / (float) arcSegs;
                                float a0 = ang + (u0 - 0.5f) * arcSpan;
                                float a1 = ang + (u1 - 0.5f) * arcSpan;
                                float x0 = Mth.cos(a0) * rShell, z0 = Mth.sin(a0) * rShell;
                                float x1 = Mth.cos(a1) * rShell, z1 = Mth.sin(a1) * rShell;
                                Meshes.vertex(bb, mat, x0, 0.05f, z0).setColor(255, 225, 165, fa).setUv(u0, 0f);
                                Meshes.vertex(bb, mat, x1, 0.05f, z1).setColor(255, 225, 165, fa).setUv(u1, 0f);
                                Meshes.vertex(bb, mat, x1 * 0.62f, hTop, z1 * 0.62f).setColor(255, 225, 165, fa).setUv(u1, 1f);
                                Meshes.vertex(bb, mat, x0 * 0.62f, hTop, z0 * 0.62f).setColor(255, 225, 165, fa).setUv(u0, 1f);
                            }
                        }
                        // 4 Crossed Inner Core Flame Sheets spanning directly through the entity center
                        for (int c = 0; c < 4; c++) {
                            float a = (c / 4.0f) * Mth.PI;
                            float hw = entW * 0.78f;
                            float cx = Mth.cos(a) * hw, cz = Mth.sin(a) * hw;
                            float hTop = entH * (1.13f + 0.43f * flameEnv);
                            Meshes.vertex(bb, mat, -cx, 0.05f, -cz).setColor(255, 236, 190, fa).setUv(0f, 0f);
                            Meshes.vertex(bb, mat, cx, 0.05f, cz).setColor(255, 236, 190, fa).setUv(1f, 0f);
                            Meshes.vertex(bb, mat, cx * 0.45f, hTop, cz * 0.45f).setColor(255, 236, 190, fa).setUv(1f, 1f);
                            Meshes.vertex(bb, mat, -cx * 0.45f, hTop, -cz * 0.45f).setColor(255, 236, 190, fa).setUv(0f, 1f);
                        }
                        com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
                    }

                    // Radiant Incandescent Core Heat-Glow at Flame Base
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    pose.pushPose();
                    try {
                        pose.translate(0.0, entH * 0.45f, 0.0);
                        pose.mulPose(camRot);
                        float hRad = body ? Math.min(1.6f,entH*.54f) : Math.max(1.1f, entW * 1.55f);
                        emitTexturedQuad(bb, pose.last().pose(), hRad, hRad, 255, 165, 58, Math.round(73 * flameEnv));
                    } finally {
                        pose.popPose();
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

                    // 16 Rising Volumetric Charcoal Smoke Plumes with Warm Orange Under-Lit Lower Core Glow
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    for (int sm = 0; sm < 16; sm++) {
                        float cy = (sec * 0.34f + sm * 0.0625f) % 1.0f;
                        float yPos = entH * 0.95f + cy * (entH * 2.85f);
                        float rad = 0.22f + cy * 1.45f;
                        float ang = sm * 1.9f + sec * 0.55f;
                        float underHeat = 1.0f - smoothstep(0.05f, 0.46f, cy);
                        int sr = Math.round(Mth.lerp(underHeat, 26, 175));
                        int sg = Math.round(Mth.lerp(underHeat, 22, 68));
                        int sb = Math.round(Mth.lerp(underHeat, 22, 24));
                        int saSmoke = Math.round(86 * flameEnv * Mth.sin(cy * Mth.PI));
                        pose.pushPose();
                        try {
                            pose.translate(Math.cos(ang) * rad, yPos, Math.sin(ang) * rad);
                            pose.mulPose(camRot);
                            float sz = 0.68f + cy * 1.25f;
                            emitTexturedQuad(bb, pose.last().pose(), sz, sz, sr, sg, sb, saSmoke);
                        } finally {
                            pose.popPose();
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
                }
            } finally {
                pose.popPose();
            }
        }

        // Velocity-Stretched Incandescent Rising Ember Sparks + Weightless Curl-Noise Charred Ash Slivers
        if (!FIRE_ASH_MOTES.isEmpty()) {
            ShaderInstance ribbonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.volumetricRibbonGlow)
                    ? ModShaders.volumetricRibbonGlow : null;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f idMat = pose.last().pose();
            for (FireAshMote m : FIRE_ASH_MOTES) {
                if (!m.ember || now < m.startMs) continue;
                float lt = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                float age = (now - m.startMs) * 0.001f;
                double curlX = Math.sin(age * 5.6 + m.y * 2.3) * 0.32 * age;
                double curlZ = Math.cos(age * 5.1 + m.x * 2.3) * 0.32 * age;
                Vec3 cur = new Vec3(m.x + m.vx * age + curlX - camPos.x, m.y + m.vy * age - camPos.y, m.z + m.vz * age + curlZ - camPos.z);
                Vec3 velDir = new Vec3(m.vx + Math.cos(age * 5.6 + m.y * 2.3) * 0.8, m.vy, m.vz - Math.sin(age * 5.1 + m.x * 2.3) * 0.8).normalize();
                Vec3 side = velDir.cross(camPos.subtract(new Vec3(m.x, m.y, m.z)));
                if (side.lengthSqr() < 1e-5) side = new Vec3(1, 0, 0);
                else side = side.normalize();
                float streak = m.size * 5.2f;
                float w = m.size * 0.55f * (1.0f - lt * 0.6f);
                int a = Math.round(240 * (1.0f - lt * lt));
                int gCol = Math.round(Mth.lerp(lt, 210, 58));
                emitRibbonSeg(bb, idMat, cur.subtract(velDir.scale(streak)), cur.add(velDir.scale(streak * 0.35)),
                        side, w * 0.2f, w, 0f, 1f, 255, gCol, 42, a);
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);

            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getAshFlakeId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (FireAshMote m : FIRE_ASH_MOTES) {
                if (m.ember || now < m.startMs) continue;
                float lt = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                float age = (now - m.startMs) * 0.001f;
                double curlX = Math.sin(age * 4.2 + m.y * 1.9 + m.z) * 0.42 * age;
                double curlZ = Math.cos(age * 3.8 + m.x * 2.1 + m.y) * 0.42 * age;
                double px = m.x + m.vx * age + curlX - camPos.x;
                double py = m.y + m.vy * age * (1.0 + 0.35 * lt) - camPos.y;
                double pz = m.z + m.vz * age + curlZ - camPos.z;
                int a = Math.round(220 * (1.0f - lt * lt));
                int lum = Math.round(Mth.lerp(lt, 48, 22));
                pose.pushPose();
                try {
                    pose.translate(px, py, pz);
                    pose.mulPose(camRot);
                    pose.mulPose(Axis.ZP.rotation(age * m.rotSpeed));
                    emitTexturedQuad(bb, pose.last().pose(), m.size, m.size * 0.85f, lum, lum - 3, lum - 5, a);
                } finally {
                    pose.popPose();
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
        }
    }

    // ---------- 3. IMPRISON Translucent: Live Screen-Space Refractive Void Cube + Impact Ripples ----------

    static void renderVoidPrisonCubes(Minecraft mc, PoseStack pose, Vec3 camPos, long now,
                                      Iterable<VoidPrisonVfx> prisons, Iterable<PrisonImpactRipple> ripples) {
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance cubeShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.voidCubeBarrier)
                ? ModShaders.voidCubeBarrier : null;

        int refrTexId = -1;
        RenderTarget mainTarget = mc.getMainRenderTarget();
        float resW = Math.max(1.0f, (float) mainTarget.width);
        float resH = Math.max(1.0f, (float) mainTarget.height);

        for (VoidPrisonVfx vp : prisons) {
            if (camPos.distanceToSqr(vp.cx, vp.cy, vp.cz) > 160.0 * 160.0) continue;

            if (refrTexId < 0) refrTexId = cubeShader != null ? captureRefractionSnapshot(mc) : 0;
            float half = Math.max(1.5f, vp.radius);
            double centerY = vp.cy + half;

            float[][] imp = new float[][]{{0, 0, 0, 2}, {0, 0, 0, 2}, {0, 0, 0, 2}, {0, 0, 0, 2}};
            int impCount = 0;
            for (PrisonImpactRipple rp : ripples) {
                if (impCount >= 4) break;
                if (rp.prisonerUuid.equals(vp.prisonerUuid) && rp.seed == vp.seed) {
                    float age01 = Mth.clamp((now - rp.startMs) / (float) rp.durationMs, 0.0f, 1.0f);
                    imp[impCount][0] = (float) (rp.hit.x - vp.cx);
                    imp[impCount][1] = (float) (rp.hit.y - centerY);
                    imp[impCount][2] = (float) (rp.hit.z - vp.cz);
                    imp[impCount][3] = age01;
                    impCount++;
                }
            }

            long elapsedMs = now - vp.startMs;
            float tOpen = Mth.clamp(elapsedMs / 380.0f, 0.0f, 1.0f);
            float easeSlam = 1.0f - (1.0f - tOpen) * (1.0f - tOpen) * (1.0f - tOpen);
            float slamOff = (1.0f - easeSlam) * 4.2f;
            float pulse = 0.96f + 0.04f * Mth.sin(sec * 1.2f + (vp.seed & 15));
            pose.pushPose();
            try {
                pose.translate(vp.cx - camPos.x, centerY - camPos.y, vp.cz - camPos.z);
                Matrix4f mat = pose.last().pose();

                // 1. Strict 6 Square Faces with Live Screen-Space Refraction over Captured Scene Snapshot!
                RenderSystem.defaultBlendFunc();
                if (cubeShader != null && refrTexId != 0) {
                    cubeShader.safeGetUniform("InvCubeMat").set(new Matrix4f(mat).invert());
                    cubeShader.safeGetUniform("CubeHalfSize").set(half);
                    cubeShader.safeGetUniform("Time").set(sec);
                    cubeShader.safeGetUniform("Impact0").set(imp[0][0], imp[0][1], imp[0][2], imp[0][3]);
                    cubeShader.safeGetUniform("Impact1").set(imp[1][0], imp[1][1], imp[1][2], imp[1][3]);
                    cubeShader.safeGetUniform("Impact2").set(imp[2][0], imp[2][1], imp[2][2], imp[2][3]);
                    cubeShader.safeGetUniform("Impact3").set(imp[3][0], imp[3][1], imp[3][2], imp[3][3]);
                    cubeShader.safeGetUniform("Resolution").set(resW, resH);
                    RenderSystem.setShaderTexture(0, refrTexId);
                    RenderSystem.setShader(() -> cubeShader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getPrisonRimId());
                }

                boolean encodeNormals = (cubeShader != null && refrTexId != 0);
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                int baseAlpha = Math.round((encodeNormals ? 182 : 170) * pulse * (0.35f + 0.65f * easeSlam));
                emitCubeFace(bb, mat, half, 0, baseAlpha, slamOff, encodeNormals); // -Z
                emitCubeFace(bb, mat, half, 1, baseAlpha, slamOff, encodeNormals); // +Z
                emitCubeFace(bb, mat, half, 2, baseAlpha, slamOff, encodeNormals); // -X
                emitCubeFace(bb, mat, half, 3, baseAlpha, slamOff, encodeNormals); // +X
                emitCubeFace(bb, mat, half, 4, baseAlpha, slamOff, encodeNormals); // -Y
                emitCubeFace(bb, mat, half, 5, baseAlpha, slamOff, encodeNormals); // +Y
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            } finally {
                pose.popPose();
            }
        }
    }

    private static int captureRefractionSnapshot(Minecraft mc) {
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            RenderTarget main = mc.getMainRenderTarget();
            int w = Math.max(1, main.width);
            int h = Math.max(1, main.height);
            if (refractionFbo == null || refractionFbo.width != w || refractionFbo.height != h) {
                if (refractionFbo != null) {
                    refractionFbo.destroyBuffers();
                }
                refractionFbo = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            }
            int sourceFbo = prevFbo > 0 ? prevFbo : main.frameBufferId;
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sourceFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, refractionFbo.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, w, h,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            return refractionFbo.getColorTextureId();
        } catch (Throwable t) {
            return 0;
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevFbo);
        }
    }

    private static void emitCubeFace(BufferBuilder bb, Matrix4f mat, float h, int face, int a, float slamOff, boolean encodeNormals) {
        int nr = encodeNormals ? 128 : 255;
        int ng = encodeNormals ? 128 : 255;
        int nb = encodeNormals ? 128 : 255;
        switch (face) {
            case 0 -> {
                if (encodeNormals) nb = 0;
                vCube(bb, mat, -h, -h, -h - slamOff, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, -h, -h - slamOff, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, h, -h - slamOff, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, h, -h - slamOff, nr, ng, nb, a, 0f, 1f);
            }
            case 1 -> {
                if (encodeNormals) nb = 255;
                vCube(bb, mat, -h, -h, h + slamOff, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, -h, h + slamOff, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, h, h + slamOff, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, h, h + slamOff, nr, ng, nb, a, 0f, 1f);
            }
            case 2 -> {
                if (encodeNormals) nr = 0;
                vCube(bb, mat, -h - slamOff, -h, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, -h - slamOff, -h, h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, -h - slamOff, h, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h - slamOff, h, -h, nr, ng, nb, a, 0f, 1f);
            }
            case 3 -> {
                if (encodeNormals) nr = 255;
                vCube(bb, mat, h + slamOff, -h, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h + slamOff, -h, h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h + slamOff, h, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, h + slamOff, h, -h, nr, ng, nb, a, 0f, 1f);
            }
            case 4 -> {
                if (encodeNormals) ng = 0;
                vCube(bb, mat, -h, -h - slamOff, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, -h - slamOff, -h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, -h - slamOff, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, -h - slamOff, h, nr, ng, nb, a, 0f, 1f);
            }
            default -> {
                if (encodeNormals) ng = 255;
                vCube(bb, mat, -h, h + slamOff, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, h + slamOff, -h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, h + slamOff, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, h + slamOff, h, nr, ng, nb, a, 0f, 1f);
            }
        }
    }

    private static void vCube(BufferBuilder bb, Matrix4f mat, float x, float y, float z,
                              int r, int g, int b, int a, float u, float v) {
        Meshes.vertex(bb, mat, x, y, z).setColor(r, g, b, a).setUv(u, v);
    }


    // ---------- 4. DEATH Translucent: Ash returning to the caster ----------

    private static void renderDeathCollapseAndBrushStream(Minecraft mc, PoseStack pose, Vec3 camPos,
                                                           Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = null;
        float sec = (now % 120000L) * 0.001f;
        // Soot above the eroding surface and particles following their own caster.
        ShaderInstance ribbonShader = com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(ModShaders.volumetricRibbonGlow)
                ? ModShaders.volumetricRibbonGlow : null;
        if (!DEATH_ENTITIES.isEmpty()) {
            // Dark sumi-e ink wisp tendrils (CoreContrast=0.25)
            RenderSystem.defaultBlendFunc();
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(0.25f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getInkStrokeId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f idMat = pose.last().pose();
            for (DeathEntityAshVfx de : DEATH_ENTITIES) {
                float t = Mth.clamp((now - de.startMs) / (float) de.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.78f, t);
                int a = Math.round(180 * env);
                if (a <= 3) continue;
                Vec3 base = resolveDeathEntityBase(mc, de, pt, camPos);
                float ringRad = Math.max(0.55f, de.width * 1.15f) * (1.25f - 0.85f * t);
                for (int w = 0; w < 6; w++) {
                    float wa = (w / 6.0f) * Mth.TWO_PI + sec * 2.2f;
                    Vec3 p0 = base.add(Math.cos(wa) * ringRad * 0.85, 0.0, Math.sin(wa) * ringRad * 0.85);
                    Vec3 p1 = base.add(Math.cos(wa + 0.8f) * ringRad * 0.35, de.height * (0.95f + 0.55f * t), Math.sin(wa + 0.8f) * ringRad * 0.35);
                    emitRibbonSeg(bb, idMat, p0, p1, new Vec3(-Math.sin(wa), 0, Math.cos(wa)),
                            0.10f, 0.024f, 0f, 1f, 22, 20, 26, a);
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            // Billowing sumi-e ink smoke mist rising off dissolving bodies
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (DeathEntityAshVfx de : DEATH_ENTITIES) {
                float t = Mth.clamp((now - de.startMs) / (float) de.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.78f, t);
                int a = Math.round(96 * env);
                if (a <= 3) continue;
                Vec3 base = resolveDeathEntityBase(mc, de, pt, camPos);
                for (int k = 0; k < 5; k++) {
                    float cy = (sec * 0.45f + k * 0.2f) % 1.0f;
                    float ang = k * 1.25f + sec * 1.4f;
                    float rad = de.width * 0.45f * (1.0f - cy * 0.4f);
                    float sz = de.width * (0.55f + cy * 0.45f);
                    pose.pushPose();
                    try {
                        pose.translate(base.x + Math.cos(ang) * rad, base.y + de.height * cy * 1.1f, base.z + Math.sin(ang) * rad);
                        pose.mulPose(camRot);
                        emitTexturedQuad(bb, pose.last().pose(), sz, sz, 20, 18, 22, a);
                    } finally {
                        pose.popPose();
                    }
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

        }

        if (!DEATH_ASH_MOTES.isEmpty()) {
            // A fine dark tail trails only the larger flakes.
            RenderSystem.defaultBlendFunc();
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(0.25f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getInkStrokeId());
            }
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f idMat = pose.last().pose();
            for (int idx = 0; idx < DEATH_ASH_MOTES.size(); idx++) {
                DeathAshMote m = DEATH_ASH_MOTES.get(idx);
                if (now < m.startMs || m.warmTint) continue;
                float t = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, m.casterUuid, pt);
                if (tipWorld == null) continue;
                Vec3 start = new Vec3(m.sx, m.sy, m.sz);
                Vec3 ctrl = start.lerp(tipWorld, 0.45).add(m.archX, m.archY, m.archZ);

                float omt = 1.0f - t;
                Vec3 cur = evalBezier(start, ctrl, tipWorld, omt, t);
                float tTail = Math.max(0.0f, t - 0.10f);
                Vec3 tail = evalBezier(start, ctrl, tipWorld, 1.0f - tTail, tTail);

                float env = smoothstep(0.0f, 0.10f, t) * (1.0f - smoothstep(0.88f, 1.0f, t));
                int a = Math.round(180 * env);
                if (a <= 2) continue;

                Vec3 p0 = tail.subtract(camPos);
                Vec3 p1 = cur.subtract(camPos);
                Vec3 dir = p1.subtract(p0);
                if (dir.lengthSqr() > 1e-6) {
                    Vec3 side = dir.cross(camPos.subtract(cur)).normalize();
                    if (side.lengthSqr() < 1e-5) side = new Vec3(0, 1, 0);
                    float w = m.size * 0.62f * (1.0f - 0.48f * t);
                    emitRibbonSeg(bb, idMat, p0, p1, side, w * 0.25f, w, 0f, 1f, 34, 32, 36, a);
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);


            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getAshFlakeId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (DeathAshMote m : DEATH_ASH_MOTES) {
                if (now < m.startMs) continue;
                float t = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, m.casterUuid, pt);
                if (tipWorld == null) continue;
                Vec3 start = new Vec3(m.sx, m.sy, m.sz);
                Vec3 ctrl = start.lerp(tipWorld, 0.45).add(m.archX, m.archY, m.archZ);
                Vec3 cur = evalBezier(start, ctrl, tipWorld, 1.0f - t, t);

                float env = smoothstep(0.0f, 0.10f, t) * (1.0f - smoothstep(0.88f, 1.0f, t));
                int a = Math.round(220 * env);
                if (a <= 2) continue;
                int r = m.warmTint ? 163 : 64;
                int g = m.warmTint ? 153 : 62;
                int b = m.warmTint ? 139 : 60;

                pose.pushPose();
                try {
                    pose.translate(cur.x - camPos.x, cur.y - camPos.y, cur.z - camPos.z);
                    pose.mulPose(camRot);
                    pose.mulPose(Axis.ZP.rotation(t * m.rotSpeed));
                    float sz = m.size * (1.0f - 0.83f * t);
                    emitTexturedQuad(bb, pose.last().pose(), sz, sz * 0.9f, r, g, b, a);
                } finally {
                    pose.popPose();
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
        }
    }

    // Light-catching pollen emitted by the rising reconstruction front.
    private static void renderLifeBotanicalAccents(Minecraft mc, PoseStack pose, Vec3 camPos,
                                                   Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = null;
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        if (!LIFE_SPORES.isEmpty()) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (LifeSporeMote m : LIFE_SPORES) {
                float lt = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                float age = (now - m.startMs) * 0.001f;
                double px = m.x + m.vx * age + Math.sin(age * 4.2 + m.z) * 0.14 - camPos.x;
                double py = m.y + m.vy * age - camPos.y;
                double pz = m.z + m.vz * age - camPos.z;
                int a = Math.round(165 * Mth.sin(lt * Mth.PI));
                pose.pushPose();
                try {
                    pose.translate(px, py, pz);
                    pose.mulPose(camRot);
                    emitTexturedQuad(bb, pose.last().pose(), m.size, m.size, 224, 236, 188, a);
                } finally {
                    pose.popPose();
                }
            }
            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
        }
    }

    private static Vec3 evalBezier(Vec3 start, Vec3 ctrl, Vec3 end, float omt, float t) {
        return new Vec3(
                omt * omt * start.x + 2.0 * omt * t * ctrl.x + t * t * end.x,
                omt * omt * start.y + 2.0 * omt * t * ctrl.y + t * t * end.y,
                omt * omt * start.z + 2.0 * omt * t * ctrl.z + t * t * end.z);
    }

    private static void emitColorRibbonSeg(BufferBuilder bb, Matrix4f mat, Vec3 p0, Vec3 p1, Vec3 sideDir,
                                           float hw0, float hw1, int r, int g, int b, int a) {
        Vec3 o0 = sideDir.scale(hw0);
        Vec3 o1 = sideDir.scale(hw1);
        Meshes.vertex(bb, mat, (float) (p0.x - o0.x), (float) (p0.y - o0.y), (float) (p0.z - o0.z))
                .setColor(r, g, b, a);
        Meshes.vertex(bb, mat, (float) (p0.x + o0.x), (float) (p0.y + o0.y), (float) (p0.z + o0.z))
                .setColor(r, g, b, a);
        Meshes.vertex(bb, mat, (float) (p1.x + o1.x), (float) (p1.y + o1.y), (float) (p1.z + o1.z))
                .setColor(r, g, b, a);
        Meshes.vertex(bb, mat, (float) (p1.x - o1.x), (float) (p1.y - o1.y), (float) (p1.z - o1.z))
                .setColor(r, g, b, a);
    }

    private static Vec3 resolveDeathEntityBase(Minecraft mc, DeathEntityAshVfx de, float pt, Vec3 camPos) {
        double ex = de.x, ey = de.y, ez = de.z;
        if (de.targetEntityId >= 0 && mc.level != null) {
            Entity te = mc.level.getEntity(de.targetEntityId);
            if (te != null && !te.isRemoved()) {
                Vec3 live = te.getPosition(pt);
                ex = live.x;
                ey = live.y;
                ez = live.z;
            }
        }
        return new Vec3(ex, ey + 0.08, ez).subtract(camPos);
    }

    private static void emitTexturedQuad(BufferBuilder bb, Matrix4f mat, float hw, float hh, int r, int g, int b, int a) {
        Meshes.vertex(bb, mat, -hw, -hh, 0f).setColor(r, g, b, a).setUv(0f, 0f);
        Meshes.vertex(bb, mat, hw, -hh, 0f).setColor(r, g, b, a).setUv(1f, 0f);
        Meshes.vertex(bb, mat, hw, hh, 0f).setColor(r, g, b, a).setUv(1f, 1f);
        Meshes.vertex(bb, mat, -hw, hh, 0f).setColor(r, g, b, a).setUv(0f, 1f);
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

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}

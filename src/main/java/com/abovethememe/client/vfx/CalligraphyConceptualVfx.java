package com.abovethememe.client.vfx;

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
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.registries.ForgeRegistries;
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
 * Cinema-grade 3D Physical & Shader VFX Renderer for 「风」「火」「囚禁」「死」「生」:
 * - WIND: AFTER_SOLID_BLOCKS real terrain debris + shaded 3D flesh/bone micro-voxels; whisper-thin shear slipstreams
 * - FIRE: AFTER_SOLID_BLOCKS glowing 3D cinders; circular FBM scorch & multi-layered blackbody flame sheets (volumetricFireShell)
 * - IMPRISON: AFTER_SOLID_BLOCKS RenderType.endGateway() 8 corner-anchor brackets + 12 solid 3D edge rods;
 *   AFTER_TRANSLUCENT_BLOCKS real-time screen-space refractive crystal cube (voidCubeBarrier + live FBO snapshot)
 * - DEATH: AFTER_SKY transparent sky fracture dome; AFTER_SOLID_BLOCKS real BLOCK_ATLAS 64 sub-voxels + sky ash plates;
 *   AFTER_TRANSLUCENT_BLOCKS curved ash rivers pouring into 3D sculpted brush tip
 * - LIFE: AFTER_SOLID_BLOCKS 3D lofted BLOCK_ATLAS woody bark vines, roots & 3D angled/crossed botanical foliage clusters;
 *   AFTER_TRANSLUCENT_BLOCKS subtle jade-gold ground pulse, luminous sap veins & pollen motes
 */
public final class CalligraphyConceptualVfx {

    private static final int MAX_LIVE_MOTES = 1400;

    private record WindVortexVfx(int targetEntityId, double x, double y, double z,
                                 float dirX, float dirY, float dirZ, long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record WindTerrainDebris(Vec3 origin, Vec3 vel, BlockState state, float size,
                                     float rotSpeed, long startMs, long lifeMs) {
        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private record FireVortexVfx(int targetEntityId, double x, double y, double z,
                                 long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record VoidPrisonVfx(UUID prisonerUuid, int targetEntityId, double cx, double cy, double cz,
                                 float radius, float height, long seed, long startMs) {
    }

    private record PrisonImpactRipple(@Nullable UUID prisonerUuid, double x, double y, double z,
                                      double cx, double cy, double cz,
                                      float radius, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record DeathBlockAshVfx(double x, double y, double z, UUID casterUuid,
                                    float br, float bg, float bb, long seed, long startMs, long durationMs,
                                    String blockRegId) {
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

    private record FireBlockAshVfx(double x, double y, double z, float delayFrac,
                                   long seed, long startMs, long durationMs, String blockRegId) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record SkyWitherVfx(double cx, double cy, double cz, UUID casterUuid, long seed, long startMs, long durationMs) {
        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private record SkyPlateShard(Vec3 start, Vec3 ctrl, UUID casterUuid, float size, float rotSpeed, long startMs, long lifeMs) {
        boolean isExpired(long now) {
            return now - startMs > lifeMs;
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

    private static final BlockState[] WIND_DEBRIS_FALLBACK = {
            Blocks.DIRT.defaultBlockState(),
            Blocks.COARSE_DIRT.defaultBlockState(),
            Blocks.COBBLESTONE.defaultBlockState()
    };

    private static final List<WindVortexVfx> WIND_VORTICES = new CopyOnWriteArrayList<>();
    private static final List<WindTerrainDebris> WIND_DEBRIS = new CopyOnWriteArrayList<>();
    private static final List<FireVortexVfx> FIRE_VORTICES = new CopyOnWriteArrayList<>();
    private static final List<FireBlockAshVfx> FIRE_BLOCKS = new CopyOnWriteArrayList<>();
    private static final Map<UUID, VoidPrisonVfx> VOID_PRISONS = new ConcurrentHashMap<>();
    private static final List<PrisonImpactRipple> PRISON_RIPPLES = new CopyOnWriteArrayList<>();
    private static final List<DeathBlockAshVfx> DEATH_BLOCKS = new CopyOnWriteArrayList<>();
    private static final List<DeathEntityAshVfx> DEATH_ENTITIES = new CopyOnWriteArrayList<>();
    private static final List<SkyWitherVfx> SKY_WITHERS = new CopyOnWriteArrayList<>();
    private static final List<SkyPlateShard> SKY_SHARDS = new CopyOnWriteArrayList<>();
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
        WIND_DEBRIS.clear();
        FIRE_VORTICES.clear();
        FIRE_BLOCKS.clear();
        VOID_PRISONS.clear();
        PRISON_RIPPLES.clear();
        DEATH_BLOCKS.clear();
        DEATH_ENTITIES.clear();
        SKY_WITHERS.clear();
        SKY_SHARDS.clear();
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
        WIND_VORTICES.removeIf(w -> w.isExpired(now));
        WIND_DEBRIS.removeIf(d -> d.isExpired(now));
        FIRE_VORTICES.removeIf(f -> f.isExpired(now));
        FIRE_BLOCKS.removeIf(f -> f.isExpired(now));
        PRISON_RIPPLES.removeIf(r -> r.isExpired(now));
        DEATH_BLOCKS.removeIf(b -> b.isExpired(now));
        DEATH_ENTITIES.removeIf(e -> e.isExpired(now));
        SKY_WITHERS.removeIf(s -> s.isExpired(now));
        SKY_SHARDS.removeIf(s -> s.isExpired(now));
        LIFE_BLOOMS.removeIf(l -> l.isExpired(now));
        FLESH_SHREDS.removeIf(f -> f.isExpired(now));
        FIRE_ASH_MOTES.removeIf(f -> f.isExpired(now));
        DEATH_ASH_MOTES.removeIf(d -> d.isExpired(now));
        LIFE_SPORES.removeIf(s -> s.isExpired(now));
    }

    public static boolean isEmpty() {
        return WIND_VORTICES.isEmpty() && WIND_DEBRIS.isEmpty() && FIRE_VORTICES.isEmpty()
                && FIRE_BLOCKS.isEmpty()
                && VOID_PRISONS.isEmpty() && PRISON_RIPPLES.isEmpty() && DEATH_BLOCKS.isEmpty()
                && DEATH_ENTITIES.isEmpty()
                && SKY_WITHERS.isEmpty() && SKY_SHARDS.isEmpty() && LIFE_BLOOMS.isEmpty()
                && FLESH_SHREDS.isEmpty() && FIRE_ASH_MOTES.isEmpty()
                && DEATH_ASH_MOTES.isEmpty() && LIFE_SPORES.isEmpty();
    }

    public static void addWindVortex(int targetId, double x, double y, double z, float dx, float dy, float dz, long seed, long durMs) {
        long now = System.currentTimeMillis();
        // Deduplicate: AOE hurricane broadcasts per caught entity; keep 1 massive hurricane field per cast
        for (WindVortexVfx existing : WIND_VORTICES) {
            if (!existing.isExpired(now)) {
                double dxE = existing.x - x, dzE = existing.z - z;
                if (dxE * dxE + dzE * dzE < 16.0 * 16.0) {
                    return;
                }
            }
        }
        WIND_VORTICES.add(new WindVortexVfx(targetId, x, y, z, dx, dy, dz, seed, now, durMs));
        AuthorCalligraphyRenderer.addCameraShake(x, y, z, 3.8f, 2200L);

        Minecraft mc = Minecraft.getInstance();
        Level lvl = mc.level;
        Vec3 wDir = new Vec3(dx, 0.0, dz);
        if (wDir.lengthSqr() < 1e-4) wDir = new Vec3(1, 0, 0);
        wDir = wDir.normalize();
        Vec3 perp = new Vec3(-wDir.z, 0.0, wDir.x).normalize();

        SplittableRandom rng = new SplittableRandom(seed ^ 0x57494E44L);
        for (int i = 0; i < 36; i++) {
            double rx = x + perp.x * (rng.nextDouble() - 0.5) * 14.0 + wDir.x * (rng.nextDouble() * 7.0 - 1.5);
            double rz = z + perp.z * (rng.nextDouble() - 0.5) * 14.0 + wDir.z * (rng.nextDouble() * 7.0 - 1.5);
            BlockState sample = WIND_DEBRIS_FALLBACK[i % WIND_DEBRIS_FALLBACK.length];
            if (lvl != null) {
                BlockPos probe = BlockPos.containing(rx, y - 0.5, rz);
                BlockState st = lvl.getBlockState(probe);
                if (!st.isAir() && st.getFluidState().isEmpty()) {
                    sample = st;
                }
            }
            double speed = 15.0 + rng.nextDouble() * 9.0;
            Vec3 vel = wDir.scale(speed)
                    .add(perp.scale((rng.nextDouble() - 0.5) * 2.0))
                    .add(0.0, 2.0 + rng.nextDouble() * 3.5, 0.0);
            WIND_DEBRIS.add(new WindTerrainDebris(
                    new Vec3(rx, y + 0.14, rz),
                    vel, sample,
                    0.13f + (float) rng.nextDouble() * 0.15f,
                    (float) (rng.nextDouble() - 0.5) * 480.0f,
                    now + rng.nextLong(2200L),
                    1350L + rng.nextLong(700L)));
        }
    }

    public static void addFireVortex(int targetId, double x, double y, double z, long seed, long durMs) {
        FIRE_VORTICES.add(new FireVortexVfx(targetId, x, y, z, seed, System.currentTimeMillis(), durMs));
        AuthorCalligraphyRenderer.addCameraShake(x, y, z, 2.1f, 1100L);
    }

    public static void addFireBlockAsh(double x, double y, double z, float delayFrac, float primaryFlag,
                                       long seed, long durMs, @Nullable String blockRegId) {
        long now = System.currentTimeMillis();
        String regId = (blockRegId == null || blockRegId.isBlank()) ? "minecraft:stone" : blockRegId;
        FIRE_BLOCKS.add(new FireBlockAshVfx(x, y, z, Mth.clamp(delayFrac, 0.0f, 0.65f), seed, now, durMs, regId));
        if (primaryFlag > 0.5f) {
            addFireVortex(-1, x, y - 0.45, z, seed, durMs);
        }
        SplittableRandom rng = new SplittableRandom(seed ^ 0x46495245L);
        long delayMs = Math.round(Mth.clamp(delayFrac, 0.0f, 0.65f) * durMs * 0.45f);
        for (int i = 0; i < 26; i++) {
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
                    now + delayMs + rng.nextLong(900L),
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
                                      float radius, float height, long seed, boolean active) {
        if (prisoner == null) return;
        if (!active) {
            VOID_PRISONS.remove(prisoner);
        } else {
            VOID_PRISONS.put(prisoner, new VoidPrisonVfx(prisoner, targetEntityId, cx, cy, cz, radius, height, seed, System.currentTimeMillis()));
        }
    }

    public static void addPrisonImpact(@Nullable UUID prisoner, double hitX, double hitY, double hitZ, float fallbackRad) {
        VoidPrisonVfx vp = prisoner != null ? VOID_PRISONS.get(prisoner) : null;
        double cx = vp != null ? vp.cx : hitX;
        double cy = vp != null ? vp.cy : hitY;
        double cz = vp != null ? vp.cz : hitZ;
        float rad = vp != null ? vp.radius : Math.max(1.85f, fallbackRad);
        PRISON_RIPPLES.add(new PrisonImpactRipple(prisoner, hitX, hitY, hitZ, cx, cy, cz, rad, System.currentTimeMillis(), 950L));
    }

    public static void addDeathBlockAsh(double x, double y, double z, UUID casterUuid,
                                        float br, float bg, float bb, long seed, long durMs) {
        addDeathBlockAsh(x, y, z, casterUuid, br, bg, bb, seed, durMs, "minecraft:stone");
    }

    public static void addDeathBlockAsh(double x, double y, double z, UUID casterUuid,
                                        float br, float bg, float bb, long seed, long durMs,
                                        @Nullable String blockRegId) {
        long now = System.currentTimeMillis();
        float cr = (br <= 0.01f && bg <= 0.01f && bb <= 0.01f) ? 0.56f : Mth.clamp(br, 0.08f, 1.0f);
        float cg = (br <= 0.01f && bg <= 0.01f && bb <= 0.01f) ? 0.54f : Mth.clamp(bg, 0.08f, 1.0f);
        float cb = (br <= 0.01f && bg <= 0.01f && bb <= 0.01f) ? 0.52f : Mth.clamp(bb, 0.08f, 1.0f);
        String regId = (blockRegId == null || blockRegId.isBlank()) ? "minecraft:stone" : blockRegId;
        DEATH_BLOCKS.add(new DeathBlockAshVfx(x, y, z, casterUuid, cr, cg, cb, seed, now, durMs, regId));
        SplittableRandom rng = new SplittableRandom(seed);
        for (int i = 0; i < 120; i++) {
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
        for (int s = 0; s < 36; s++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double rad = 8.0 + rng.nextDouble() * 44.0;
            double sy = cy + 8.0 + rng.nextDouble() * 18.0;
            Vec3 start = new Vec3(cx + Math.cos(ang) * rad, sy, cz + Math.sin(ang) * rad);
            Vec3 ctrl = start.add(-Math.sin(ang) * 9.0, -8.0, Math.cos(ang) * 9.0);
            SKY_SHARDS.add(new SkyPlateShard(start, ctrl, casterUuid,
                    0.35f + (float) rng.nextDouble() * 0.45f,
                    (float) (rng.nextDouble() - 0.5) * 7.5f,
                    now + 350L + rng.nextLong(3000L),
                    2400L + rng.nextLong(900L)));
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
        float speed = 7.5f + (float) r.nextDouble() * 6.5f;
        FLESH_SHREDS.add(new FleshShred(
                x, y, z,
                dx * speed + (float) (r.nextDouble() - 0.5) * 2.8f,
                0.8f + (float) r.nextDouble() * 2.2f,
                dz * speed + (float) (r.nextDouble() - 0.5) * 2.8f,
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
                ember ? (1.9f + (float) r.nextDouble() * 2.1f) : (1.1f + (float) r.nextDouble() * 1.6f),
                (float) (r.nextDouble() - 0.5) * 1.25f,
                ember ? (0.025f + (float) r.nextDouble() * 0.023f) : (0.040f + (float) r.nextDouble() * 0.040f),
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
        if (SKY_WITHERS.isEmpty() || mc.level == null) return;
        SkyWitherVfx active = SKY_WITHERS.get(0);
        float p = Mth.clamp((now - active.startMs) / (float) active.durationMs, 0.0f, 1.0f);
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance skyShader = ModShaders.skyWitherDome;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        try {
            Matrix4f mat = pose.last().pose();
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            if (skyShader != null) {
                skyShader.safeGetUniform("InvSkyMat").set(new Matrix4f(mat).invert());
                skyShader.safeGetUniform("Time").set(sec);
                skyShader.safeGetUniform("Progress").set(p);
                skyShader.safeGetUniform("Seed").set((float) (active.seed & 0xFFFFL) * 0.01f);
                RenderSystem.setShader(() -> skyShader);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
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
                        bb.vertex(mat, x00, y00, z00).uv(j / (float) slices, i / (float) stacks).endVertex();
                        bb.vertex(mat, x10, y00, z10).uv((j + 1) / (float) slices, i / (float) stacks).endVertex();
                        bb.vertex(mat, x11, y01, z11).uv((j + 1) / (float) slices, (i + 1) / (float) stacks).endVertex();
                        bb.vertex(mat, x01, y01, z01).uv(j / (float) slices, (i + 1) / (float) stacks).endVertex();
                    }
                }
                BufferUploader.drawWithShader(bb.end());
            } else {
                float env = smoothstep(0.04f, 0.25f, p) * smoothstep(1.0f, 0.78f, p);
                int domeAlpha = Math.round(145 * env);
                if (domeAlpha > 2) {
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                    float r = 92.0f;
                    int stacks = 8;
                    int slices = 18;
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
                            bb.vertex(mat, x00, y00, z00).color(22, 20, 24, domeAlpha).endVertex();
                            bb.vertex(mat, x10, y00, z10).color(22, 20, 24, domeAlpha).endVertex();
                            bb.vertex(mat, x11, y01, z11).color(36, 33, 35, domeAlpha).endVertex();
                            bb.vertex(mat, x01, y01, z01).color(36, 33, 35, domeAlpha).endVertex();
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                    int fissureAlpha = Math.round(180 * env);
                    for (int f = 0; f < 16; f++) {
                        float baseAz = (f / 16.0f) * Mth.TWO_PI + ((active.seed & 15) * 0.21f);
                        float prevAz = baseAz;
                        float prevEl = 0.92f;
                        for (int s = 1; s <= 6; s++) {
                            float u = s / 6.0f;
                            float nextAz = baseAz + Mth.sin(s * 2.3f + f) * 0.14f;
                            float nextEl = Mth.lerp(u, 0.92f, 0.12f);
                            Vec3 p0 = new Vec3(76.0 * Mth.cos(prevEl) * Mth.cos(prevAz), 76.0 * Mth.sin(prevEl), 76.0 * Mth.cos(prevEl) * Mth.sin(prevAz));
                            Vec3 p1 = new Vec3(76.0 * Mth.cos(nextEl) * Mth.cos(nextAz), 76.0 * Mth.sin(nextEl), 76.0 * Mth.cos(nextEl) * Mth.sin(nextAz));
                            Vec3 side = p1.subtract(p0).cross(p0);
                            if (side.lengthSqr() > 1e-4) {
                                emitColorRibbonSeg(bb, mat, p0, p1, side.normalize(),
                                        0.38f * (1.0f - u * 0.6f), 0.38f * (1.0f - u * 0.7f),
                                        212, 194, 152, fissureAlpha);
                            }
                            prevAz = nextAz;
                            prevEl = nextEl;
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());
                }
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    // ---------- AFTER_SOLID_BLOCKS Stage: Physical 3D Voxel Debris, Corner Brackets, Block Sub-Voxels & 3D Botanical Vines ----------

    public static void renderSolidStage(Minecraft mc, RenderLevelStageEvent event,
                                        PoseStack pose, Vec3 camPos, float pt, long now) {
        if (mc.level == null || isEmpty()) return;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;

        // 1. WIND Solid: Real 3D Terrain Debris via renderSingleBlock + 3D Tumbling Shaded Flesh/Bone Voxels
        if (!WIND_DEBRIS.isEmpty()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            var dispatcher = mc.getBlockRenderer();
            boolean drew = false;
            for (WindTerrainDebris d : WIND_DEBRIS) {
                if (now < d.startMs) continue;
                float elapsedSec = (now - d.startMs) / 1000.0f;
                float lifeFrac = Mth.clamp((now - d.startMs) / (float) d.lifeMs, 0.0f, 1.0f);
                double px = d.origin.x + d.vel.x * elapsedSec;
                double py = d.origin.y + d.vel.y * elapsedSec - 6.8 * elapsedSec * elapsedSec;
                double pz = d.origin.z + d.vel.z * elapsedSec;
                float sc = d.size * (1.0f - smoothstep(0.65f, 1.0f, lifeFrac) * 0.80f);
                if (sc <= 0.015f) continue;
                int packedLight = Math.max(LevelRenderer.getLightColor(mc.level, BlockPos.containing(px, py, pz)),
                        LightTexture.pack(8, 12));
                pose.pushPose();
                try {
                    pose.translate(px - camPos.x, py - camPos.y, pz - camPos.z);
                    pose.mulPose(Axis.YP.rotationDegrees(d.rotSpeed * elapsedSec));
                    pose.mulPose(Axis.XP.rotationDegrees(d.rotSpeed * 0.7f * elapsedSec));
                    pose.scale(sc, sc, sc);
                    pose.translate(-0.5f, -0.5f, -0.5f);
                    dispatcher.renderSingleBlock(d.state, pose, buf, packedLight, OverlayTexture.NO_OVERLAY);
                    drew = true;
                } finally {
                    pose.popPose();
                }
            }
            if (drew) buf.endBatch();
        }

        // (Torn dermal shreds & incandescent ember streaks are rendered with organic velocity-stretched shaders in renderTranslucentStage)

        // 2b. FIRE Solid Blocks: In-place BLOCK_ATLAS 4x4x4 Sub-Voxels scorching to charcoal and lifting to ash
        if (!FIRE_BLOCKS.isEmpty()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (FireBlockAshVfx fb : FIRE_BLOCKS) {
                float rawT = Mth.clamp((now - fb.startMs) / (float) fb.durationMs, 0.0f, 1.0f);
                if (rawT < fb.delayFrac) continue;
                float t = Mth.clamp((rawT - fb.delayFrac) / Math.max(0.05f, 1.0f - fb.delayFrac), 0.0f, 1.0f);
                Vec3 blockCenter = new Vec3(fb.x, fb.y, fb.z);
                TextureAtlasSprite sprite = resolveBlockSpriteByReg(mc, fb.blockRegId);

                for (int i = 0; i < 64; i++) {
                    int ix = i & 3;
                    int iy = (i >> 2) & 3;
                    int iz = (i >> 4) & 3;
                    float subDelay = ((3 - iy) * 0.06f) + (((ix ^ iz) & 3) * 0.025f);
                    float localT = Mth.clamp((t - subDelay) / (1.0f - subDelay), 0.0f, 1.0f);
                    if (localT >= 0.98f) continue;

                    double ox = (ix - 1.5) * 0.25;
                    double oy = (iy - 1.5) * 0.25;
                    double oz = (iz - 1.5) * 0.25;
                    double liftY = (localT > 0.38f) ? ((localT - 0.38f) / 0.62f) * (0.35 + ((i % 5) * 0.12)) : 0.0;
                    double swayX = Math.sin(localT * 5.0 + i) * 0.08 * localT;
                    double swayZ = Math.cos(localT * 4.5 + i) * 0.08 * localT;
                    Vec3 curPos = blockCenter.add(ox + swayX, oy + liftY, oz + swayZ);

                    int r, g, b;
                    if (localT < 0.22f) {
                        float sf = localT / 0.22f;
                        r = 255;
                        g = Math.round(Mth.lerp(sf, 240, 172));
                        b = Math.round(Mth.lerp(sf, 225, 75));
                    } else if (localT < 0.46f) {
                        float ef = (localT - 0.22f) / 0.24f;
                        r = Math.round(Mth.lerp(ef, 255, 225));
                        g = Math.round(Mth.lerp(ef, 165, 68));
                        b = Math.round(Mth.lerp(ef, 48, 16));
                    } else if (localT < 0.72f) {
                        float cf = (localT - 0.46f) / 0.26f;
                        r = Math.round(Mth.lerp(cf, 195, 48));
                        g = Math.round(Mth.lerp(cf, 58, 34));
                        b = Math.round(Mth.lerp(cf, 18, 32));
                    } else {
                        r = 46;
                        g = 42;
                        b = 40;
                    }
                    int alpha = Math.round(250 * (1.0f - smoothstep(0.72f, 0.98f, localT)));
                    float halfCube = 0.124f * (1.0f - 0.76f * smoothstep(0.45f, 0.98f, localT));

                    pose.pushPose();
                    try {
                        pose.translate(curPos.x - camPos.x, curPos.y - camPos.y, curPos.z - camPos.z);
                        if (localT > 0.35f) {
                            float spin = (localT - 0.35f) * 3.8f;
                            pose.mulPose(Axis.YP.rotation(spin + i));
                            pose.mulPose(Axis.XP.rotation(spin * 0.65f + (i * 0.5f)));
                        }
                        if (sprite != null) {
                            emitTexturedSubVoxel(bb, pose.last().pose(), halfCube, sprite, ix, iy, r, g, b, alpha);
                        } else {
                            emitTexturedSubVoxelFallbackUv(bb, pose.last().pose(), halfCube, r, g, b, alpha);
                        }
                    } finally {
                        pose.popPose();
                    }
                }
            }
            BufferUploader.drawWithShader(bb.end());
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        // 3. IMPRISON Solid: 8 RenderType.endGateway() Corner-Anchor Brackets + 12 True 3D Beveled Obsidian Edge Rods
        if (!VOID_PRISONS.isEmpty()) {
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            VertexConsumer portalVc = buf.getBuffer(RenderType.endGateway());
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);

            boolean drewCornerPortals = false;
            for (VoidPrisonVfx vp : VOID_PRISONS.values()) {
                if (camPos.distanceToSqr(vp.cx, vp.cy, vp.cz) > 160.0 * 160.0) continue;
                long elapsedMs = now - vp.startMs;
                if (elapsedMs < 360L) continue;
                float half = Math.max(1.5f, vp.radius);
                double centerY = vp.cy + half;
                pose.pushPose();
                try {
                    pose.translate(vp.cx - camPos.x, centerY - camPos.y, vp.cz - camPos.z);
                    emitCubeCornerGatewayBrackets(portalVc, pose.last().pose(), half, 0.24f, 0.022f);
                    drewCornerPortals = true;
                } finally {
                    pose.popPose();
                }
            }
            if (drewCornerPortals) {
                buf.endBatch(RenderType.endGateway());
            }

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (VoidPrisonVfx vp : VOID_PRISONS.values()) {
                if (camPos.distanceToSqr(vp.cx, vp.cy, vp.cz) > 160.0 * 160.0) continue;
                long elapsedMs = now - vp.startMs;
                if (elapsedMs < 360L) continue;
                float half = Math.max(1.5f, vp.radius);
                double centerY = vp.cy + half;
                pose.pushPose();
                try {
                    pose.translate(vp.cx - camPos.x, centerY - camPos.y, vp.cz - camPos.z);
                    emitSolid3DCubeEdgeRods(bb, pose.last().pose(), half, 0.008f, 16, 16, 28, 255);
                } finally {
                    pose.popPose();
                }
            }
            BufferUploader.drawWithShader(bb.end());
        }

        // 4. DEATH Solid: Real BLOCK_ATLAS 4x4x4 Sub-Voxels with UV slicing + 3D Tumbling Sky Plate Shards
        if (!DEATH_BLOCKS.isEmpty()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (DeathBlockAshVfx db : DEATH_BLOCKS) {
                float t = Mth.clamp((now - db.startMs) / (float) db.durationMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, db.casterUuid, pt);
                Vec3 blockCenter = new Vec3(db.x, db.y, db.z);
                TextureAtlasSprite sprite = resolveBlockSpriteByReg(mc, db.blockRegId);
                int rOrig = Math.round(db.br * 255.0f);
                int gOrig = Math.round(db.bg * 255.0f);
                int bOrig = Math.round(db.bb * 255.0f);

                for (int i = 0; i < 64; i++) {
                    int ix = i & 3;
                    int iy = (i >> 2) & 3;
                    int iz = (i >> 4) & 3;
                    float delay = ((3 - iy) * 0.08f) + (((ix ^ iz) & 3) * 0.03f);
                    float localT = Mth.clamp((t - delay) / (1.0f - delay), 0.0f, 1.0f);
                    if (localT >= 0.98f) continue;

                    double ox = (ix - 1.5) * 0.25;
                    double oy = (iy - 1.5) * 0.25;
                    double oz = (iz - 1.5) * 0.25;
                    Vec3 p0 = blockCenter.add(ox, oy, oz);
                    Vec3 lift = p0.add(ox * 1.4 * localT, 0.72 * localT, oz * 1.4 * localT);
                    Vec3 curPos = lift.lerp(tipWorld, localT * localT * localT);

                    int r, g, b;
                    if (localT < 0.24f) {
                        float df = localT / 0.24f;
                        int base = sprite != null ? 255 : rOrig;
                        int baseG = sprite != null ? 255 : gOrig;
                        int baseB = sprite != null ? 255 : bOrig;
                        r = Math.round(Mth.lerp(df, base, 140));
                        g = Math.round(Mth.lerp(df, baseG, 134));
                        b = Math.round(Mth.lerp(df, baseB, 128));
                    } else {
                        float glowEdge = smoothstep(0.24f, 0.36f, localT) * (1.0f - smoothstep(0.36f, 0.62f, localT));
                        r = Math.round(Mth.lerp(glowEdge, 76, 232));
                        g = Math.round(Mth.lerp(glowEdge, 72, 206));
                        b = Math.round(Mth.lerp(glowEdge, 70, 152));
                    }
                    int alpha = Math.round(252 * (1.0f - smoothstep(0.74f, 0.98f, localT)));
                    float halfCube = 0.124f * (1.0f - 0.72f * localT);

                    pose.pushPose();
                    try {
                        pose.translate(curPos.x - camPos.x, curPos.y - camPos.y, curPos.z - camPos.z);
                        pose.mulPose(Axis.YP.rotation(localT * 5.2f + i));
                        pose.mulPose(Axis.XP.rotation(localT * 3.8f + (i * 0.7f)));
                        if (sprite != null) {
                            emitTexturedSubVoxel(bb, pose.last().pose(), halfCube, sprite, ix, iy, r, g, b, alpha);
                        } else {
                            emitTexturedSubVoxelFallbackUv(bb, pose.last().pose(), halfCube, r, g, b, alpha);
                        }
                    } finally {
                        pose.popPose();
                    }
                }
            }
            BufferUploader.drawWithShader(bb.end());
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        if (!SKY_SHARDS.isEmpty()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (SkyPlateShard s : SKY_SHARDS) {
                if (now < s.startMs) continue;
                float t = Mth.clamp((now - s.startMs) / (float) s.lifeMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, s.casterUuid, pt);
                Vec3 cur = evalBezier(s.start, s.ctrl, tipWorld, 1.0f - t, t);
                float sz = s.size * (1.0f - 0.85f * t);
                int a = Math.round(235 * (1.0f - smoothstep(0.75f, 1.0f, t)));
                pose.pushPose();
                try {
                    pose.translate(cur.x - camPos.x, cur.y - camPos.y, cur.z - camPos.z);
                    pose.mulPose(Axis.YP.rotation(t * s.rotSpeed));
                    pose.mulPose(Axis.XP.rotation(t * s.rotSpeed * 0.65f));
                    emitSolidScaledBox(bb, pose.last().pose(), sz, sz * 0.22f, sz * 0.82f, 44, 42, 46, a);
                } finally {
                    pose.popPose();
                }
            }
            BufferUploader.drawWithShader(bb.end());
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        // 5. LIFE Solid: True 3D BLOCK_ATLAS Woody Bark Vines, Roots & 3D Angled Botanical Foliage Clusters
        if (!LIFE_BLOOMS.isEmpty()) {
            TextureAtlasSprite logSprite = resolveBlockSprite(mc, Blocks.OAK_LOG.defaultBlockState(), Direction.NORTH);
            TextureAtlasSprite mossSprite = resolveBlockSprite(mc, Blocks.MOSS_BLOCK.defaultBlockState(), Direction.UP);
            TextureAtlasSprite leafSprite = resolveBlockSprite(mc, Blocks.AZALEA_LEAVES.defaultBlockState(), Direction.NORTH);
            TextureAtlasSprite bloomSprite = resolveBlockSprite(mc, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), Direction.NORTH);

            if (logSprite != null && leafSprite != null) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);

                TextureAtlasSprite rootSp = mossSprite != null ? mossSprite : logSprite;
                TextureAtlasSprite flSp = bloomSprite != null ? bloomSprite : leafSprite;

                for (LifeBloomVfx lb : LIFE_BLOOMS) {
                    float t = Mth.clamp((now - lb.startMs) / (float) lb.durationMs, 0.0f, 1.0f);
                    float growth = smoothstep(0.0f, 0.68f, t);
                    float fade = 1.0f - smoothstep(0.76f, 1.0f, t);
                    int alpha = Math.round(248 * fade);
                    if (alpha <= 4) continue;

                    Vec3 base = new Vec3(lb.x, lb.y + 0.04, lb.z);
                    if (lb.targetEntityId >= 0) {
                        Entity e = mc.level.getEntity(lb.targetEntityId);
                        if (e != null && !e.isRemoved()) {
                            base = e.getPosition(pt).add(0.0, 0.04, 0.0);
                        }
                    }
                    float maxH = Math.max(2.0f, lb.height * 1.32f);
                    float radBase = Math.max(0.68f, lb.width * 0.96f);

                    pose.pushPose();
                    try {
                        pose.translate(base.x - camPos.x, base.y - camPos.y, base.z - camPos.z);
                        Matrix4f mat = pose.last().pose();

                        // 8 Terrain-hugging 3D cylindrical roots (BLOCK_ATLAS)
                        float rootSpread = smoothstep(0.0f, 0.42f, t) * Math.max(2.4f, radBase * 2.5f);
                        for (int rIdx = 0; rIdx < 8; rIdx++) {
                            float a = (rIdx / 8.0f) * Mth.TWO_PI + (lb.seed & 15) * 0.3f;
                            Vec3[] pts = new Vec3[7];
                            float[] rads = new float[7];
                            pts[0] = new Vec3(0, 0.04, 0);
                            rads[0] = 0.085f;
                            for (int k = 1; k <= 6; k++) {
                                float u = k / 6.0f;
                                float r = rootSpread * u;
                                float wriggle = Mth.sin(u * 6.0f + rIdx * 1.7f) * 0.22f * u;
                                pts[k] = new Vec3(Math.cos(a) * r - Math.sin(a) * wriggle, 0.045f * (1.0f - u * 0.5f), Math.sin(a) * r + Math.cos(a) * wriggle);
                                rads[k] = 0.080f * (1.0f - u * 0.72f);
                            }
                            emitLoftedAtlasCylinder(bb, mat, pts, rads, 5, rootSp, 95, 138, 92, alpha);
                        }

                        // 8 True 3D 6-Sided Woody Bark Spiral Vines + Organic Side Tendrils (BLOCK_ATLAS OAK_LOG)
                        for (int v = 0; v < 8; v++) {
                            float aStart = (v / 8.0f) * Mth.TWO_PI + (lb.seed & 15) * 0.35f;
                            int segs = 14;
                            Vec3[] pts = new Vec3[segs + 1];
                            float[] rads = new float[segs + 1];
                            for (int s = 0; s <= segs; s++) {
                                float u = (s / (float) segs) * growth;
                                float a = aStart + u * 5.4f - sec * 0.85f;
                                float r = radBase * (1.0f - 0.26f * u);
                                pts[s] = new Vec3(Mth.cos(a) * r, u * maxH, Mth.sin(a) * r);
                                rads[s] = 0.064f * (1.0f - u * 0.58f);
                            }
                            emitLoftedAtlasCylinder(bb, mat, pts, rads, 6, logSprite, 128, 152, 118, alpha);
                            if (growth > 0.32f) {
                                float bU = 0.30f + (v % 3) * 0.16f;
                                float bAng = aStart + bU * 5.4f - sec * 0.85f;
                                float bRad = radBase * (1.0f - 0.26f * bU);
                                Vec3 b0 = new Vec3(Mth.cos(bAng) * bRad, bU * maxH, Mth.sin(bAng) * bRad);
                                Vec3 b1 = new Vec3(Mth.cos(bAng + 0.35f) * bRad * 1.18f, (bU + 0.14f) * maxH, Mth.sin(bAng + 0.35f) * bRad * 1.18f);
                                Vec3 b2 = new Vec3(Mth.cos(bAng + 0.65f) * bRad * 1.06f, Math.min(1.0f, bU + 0.28f) * maxH, Mth.sin(bAng + 0.65f) * bRad * 1.06f);
                                emitLoftedAtlasCylinder(bb, mat, new Vec3[]{b0, b1, b2},
                                        new float[]{0.036f, 0.022f, 0.008f}, 5, rootSp, 108, 156, 102, alpha);
                            }
                        }

                        // 32 True 3D Angled Crossed Botanical Leaf & Flowering Blossom Clusters (ZERO camera billboards!)
                        for (int l = 0; l < 32; l++) {
                            float appearAt = (l / 32.0f) * 0.66f;
                            if (growth < appearAt) continue;
                            float bloom = Mth.clamp((growth - appearAt) / 0.16f, 0.0f, 1.0f);
                            float u = (l / 32.0f) * growth;
                            float ang = (l % 8) * (Mth.TWO_PI / 8.0f) + u * 5.4f - sec * 0.85f;
                            float rad = radBase * (1.0f - 0.25f * u) * 1.06f;
                            Vec3 node = new Vec3(Mth.cos(ang) * rad, u * maxH, Mth.sin(ang) * rad);
                            Vec3 outDir = new Vec3(Mth.cos(ang), 0.35f + (l % 3) * 0.15f, Mth.sin(ang)).normalize();
                            Vec3 tanDir = new Vec3(-Mth.sin(ang), 0.15f * Mth.sin(l), Mth.cos(ang)).normalize();
                            boolean isFlower = (l % 3 == 0);
                            float leafSz = (0.16f + (l % 3) * 0.04f) * bloom;
                            TextureAtlasSprite chosen = isFlower ? flSp : leafSprite;
                            int lr = isFlower ? 186 : 124;
                            int lg = isFlower ? 210 : 178;
                            int lbCol = isFlower ? 172 : 122;
                            emit3DAngledFoliageCluster(bb, mat, node, outDir, tanDir, leafSz, chosen, lr, lg, lbCol, alpha);
                        }
                    } finally {
                        pose.popPose();
                    }
                }
                BufferUploader.drawWithShader(bb.end());
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
            }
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
        if (!VOID_PRISONS.isEmpty()) {
            renderVoidPrisonCubes(mc, pose, camPos, now);
        }
        if (!SKY_WITHERS.isEmpty() || !DEATH_BLOCKS.isEmpty() || !DEATH_ENTITIES.isEmpty() || !DEATH_ASH_MOTES.isEmpty()) {
            renderDeathCollapseAndBrushStream(mc, pose, camPos, camRot, pt, now);
        }
        if (!LIFE_BLOOMS.isEmpty() || !LIFE_SPORES.isEmpty()) {
            renderLifeBotanicalAccents(mc, pose, camPos, camRot, pt, now);
        }
    }

    // ---------- 1. WIND Translucent: Massive 26-Block Raging Hurricane Streamlines & Racing Dust Squalls ----------

    private static void renderWindSlipstreams(Minecraft mc, PoseStack pose, Vec3 camPos,
                                              Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance ribbonShader = ModShaders.volumetricRibbonGlow;

        for (WindVortexVfx wv : WIND_VORTICES) {
            float t = Mth.clamp((now - wv.startMs) / (float) wv.durationMs, 0.0f, 1.0f);
            float env = smoothstep(0.0f, 0.10f, t) * smoothstep(1.0f, 0.85f, t);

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
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
                }
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                BufferUploader.drawWithShader(bb.end());

                // 16 Cohesive Low-Altitude Racing Mist & Dust Squalls aligned smoothly along windDir
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }
        }

        // Torn Organic Dermal/Muscle/Bone Shreds & Swept Arterial Blood-Mist (ZERO solid colored boxes!)
        if (!FLESH_SHREDS.isEmpty()) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getFleshShredId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                Vec3 side = velDir.cross(camPos.subtract(new Vec3(fs.x + fs.vx * age, fs.y + fs.vy * age, fs.z + fs.vz * age)));
                if (side.lengthSqr() < 1e-5) side = new Vec3(0, 1, 0);
                else side = side.normalize();

                int a = Math.round(235 * (1.0f - lt * 0.85f));
                int r = fs.kind == 1 ? 148 : (fs.kind == 2 ? 220 : 168);
                int g = fs.kind == 1 ? 18 : (fs.kind == 2 ? 210 : 126);
                int b = fs.kind == 1 ? 22 : (fs.kind == 2 ? 192 : 104);
                float halfLen = fs.size * (1.85f - lt * 0.45f);
                float halfW = fs.size * (0.72f - lt * 0.25f);
                emitRibbonSeg(bb, idMat, cur.subtract(velDir.scale(halfLen)), cur.add(velDir.scale(halfLen)),
                        side, halfW * 0.7f, halfW, 0f, 1f, r, g, b, a);
            }
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
            BufferUploader.drawWithShader(bb.end());
        }
    }

    // ---------- 2. FIRE Translucent: Spark -> Circular Molten Scorch (Mode=1) -> Volumetric Flame Sheets (Mode=0) + Ash ----------

    private static void renderFireInfernoAndAshes(Minecraft mc, PoseStack pose, Vec3 camPos, Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance fireShader = ModShaders.volumetricFireShell;

        for (FireVortexVfx fv : FIRE_VORTICES) {
            float t = Mth.clamp((now - fv.startMs) / (float) fv.durationMs, 0.0f, 1.0f);

            Vec3 center = new Vec3(fv.x, fv.y + 0.05, fv.z);
            float entW = 0.8f;
            float entH = 1.8f;
            if (fv.targetEntityId >= 0) {
                Entity e = mc.level.getEntity(fv.targetEntityId);
                if (e != null && !e.isRemoved()) {
                    center = e.getPosition(pt);
                    entW = Math.max(0.5f, e.getBbWidth());
                    entH = Math.max(0.9f, e.getBbHeight());
                }
            }

            pose.pushPose();
            try {
                pose.translate(center.x - camPos.x, center.y - camPos.y, center.z - camPos.z);
                Matrix4f mat = pose.last().pose();

                // Stage A (0..0.18): Razor-crisp volumetric tungsten spark streaking into target's chest
                if (t < 0.18f) {
                    float spFrac = Mth.clamp(t / 0.15f, 0.0f, 1.0f);
                    float spFade = 1.0f - smoothstep(0.14f, 0.18f, t);
                    Vec3 spStart = new Vec3(3.2, entH + 2.8, -2.2);
                    Vec3 spEnd = new Vec3(0.0, entH * 0.58, 0.0);
                    Vec3 spPos = spStart.lerp(spEnd, spFrac * spFrac);
                    Vec3 prevTail = spStart.lerp(spEnd, Math.max(0.0f, spFrac - 0.35f) * Math.max(0.0f, spFrac - 0.35f));

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    ShaderInstance ribbonShader = ModShaders.volumetricRibbonGlow;
                    if (ribbonShader != null) {
                        ribbonShader.safeGetUniform("Time").set(sec);
                        ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                        RenderSystem.setShader(() -> ribbonShader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
                    }
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    emitRibbonSeg(bb, mat, prevTail, spPos, new Vec3(0, 1, 0), 0.015f, 0.065f, 0f, 1f,
                            255, 224, 155, Math.round(240 * spFade));
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    pose.pushPose();
                    try {
                        pose.translate(spPos.x, spPos.y, spPos.z);
                        pose.mulPose(camRot);
                        emitTexturedQuad(bb, pose.last().pose(), 0.28f, 0.28f, 255, 232, 175, Math.round(245 * spFade));
                    } finally {
                        pose.popPose();
                    }
                    BufferUploader.drawWithShader(bb.end());
                }

                // Stage B (0.14..1.0): Circular Ground Scorch with Molten-Amber Voronoi Fissures + Volumetric 3D Flame Sheets
                if (t > 0.14f) {
                    float flameEnv = smoothstep(0.14f, 0.26f, t) * smoothstep(1.0f, 0.84f, t);

                    // Circular Feathered Soot-and-Ash Burn Crater (ModShaders.volumetricFireShell Mode=1.0, ZERO Voronoi net!)
                    RenderSystem.defaultBlendFunc();
                    float scR = Math.max(3.8f, entW * 2.8f);
                    int sa = Math.round(220 * flameEnv);
                    if (fireShader != null) {
                        fireShader.safeGetUniform("Time").set(sec);
                        fireShader.safeGetUniform("Progress").set(t);
                        fireShader.safeGetUniform("Mode").set(1.0f);
                        RenderSystem.setShader(() -> fireShader);
                        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                        bb.vertex(mat, -scR, 0.035f, -scR).color(255, 118, 22, sa).uv(0f, 0f).endVertex();
                        bb.vertex(mat, scR, 0.035f, -scR).color(255, 118, 22, sa).uv(1f, 0f).endVertex();
                        bb.vertex(mat, scR, 0.035f, scR).color(255, 118, 22, sa).uv(1f, 1f).endVertex();
                        bb.vertex(mat, -scR, 0.035f, scR).color(255, 118, 22, sa).uv(0f, 1f).endVertex();
                        BufferUploader.drawWithShader(bb.end());
                    }

                    // Multi-Angle 3D Volumetric Flame Mantle (8 Outer Flame Tongues + 4 Crossed Inner Core Sheets -> looks rich even top-down!)
                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    if (fireShader != null) {
                        fireShader.safeGetUniform("Time").set(sec);
                        fireShader.safeGetUniform("Progress").set(t);
                        fireShader.safeGetUniform("Mode").set(0.0f);
                        RenderSystem.setShader(() -> fireShader);
                        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                        int sheetCount = 8;
                        int fa = Math.round(215 * flameEnv);
                        for (int s = 0; s < sheetCount; s++) {
                            float ang = (s / (float) sheetCount) * Mth.TWO_PI + (fv.seed & 7) * 0.4f;
                            float rShell = entW * (0.58f + (s % 2) * 0.16f);
                            float hTop = entH * (2.25f + (s % 2) * 0.35f);
                            int arcSegs = 4;
                            float arcSpan = 0.95f;
                            for (int k = 0; k < arcSegs; k++) {
                                float u0 = k / (float) arcSegs;
                                float u1 = (k + 1) / (float) arcSegs;
                                float a0 = ang + (u0 - 0.5f) * arcSpan;
                                float a1 = ang + (u1 - 0.5f) * arcSpan;
                                float x0 = Mth.cos(a0) * rShell, z0 = Mth.sin(a0) * rShell;
                                float x1 = Mth.cos(a1) * rShell, z1 = Mth.sin(a1) * rShell;
                                bb.vertex(mat, x0, 0.05f, z0).color(255, 225, 165, fa).uv(u0, 0f).endVertex();
                                bb.vertex(mat, x1, 0.05f, z1).color(255, 225, 165, fa).uv(u1, 0f).endVertex();
                                bb.vertex(mat, x1 * 0.62f, hTop, z1 * 0.62f).color(255, 225, 165, fa).uv(u1, 1f).endVertex();
                                bb.vertex(mat, x0 * 0.62f, hTop, z0 * 0.62f).color(255, 225, 165, fa).uv(u0, 1f).endVertex();
                            }
                        }
                        // 4 Crossed Inner Core Flame Sheets spanning directly through the entity center
                        for (int c = 0; c < 4; c++) {
                            float a = (c / 4.0f) * Mth.PI;
                            float hw = entW * 0.78f;
                            float cx = Mth.cos(a) * hw, cz = Mth.sin(a) * hw;
                            float hTop = entH * 2.45f;
                            bb.vertex(mat, -cx, 0.05f, -cz).color(255, 236, 190, fa).uv(0f, 0f).endVertex();
                            bb.vertex(mat, cx, 0.05f, cz).color(255, 236, 190, fa).uv(1f, 0f).endVertex();
                            bb.vertex(mat, cx * 0.45f, hTop, cz * 0.45f).color(255, 236, 190, fa).uv(1f, 1f).endVertex();
                            bb.vertex(mat, -cx * 0.45f, hTop, -cz * 0.45f).color(255, 236, 190, fa).uv(0f, 1f).endVertex();
                        }
                        BufferUploader.drawWithShader(bb.end());
                    }

                    // Radiant Incandescent Core Heat-Glow at Flame Base
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    pose.pushPose();
                    try {
                        pose.translate(0.0, entH * 0.45f, 0.0);
                        pose.mulPose(camRot);
                        float hRad = Math.max(1.1f, entW * 1.55f);
                        emitTexturedQuad(bb, pose.last().pose(), hRad, hRad, 255, 165, 58, Math.round(135 * flameEnv));
                    } finally {
                        pose.popPose();
                    }
                    BufferUploader.drawWithShader(bb.end());

                    // 16 Rising Volumetric Charcoal Smoke Plumes with Warm Orange Under-Lit Lower Core Glow
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
                    BufferUploader.drawWithShader(bb.end());
                }
            } finally {
                pose.popPose();
            }
        }

        // Velocity-Stretched Incandescent Rising Ember Sparks + Weightless Curl-Noise Charred Ash Slivers
        if (!FIRE_ASH_MOTES.isEmpty()) {
            ShaderInstance ribbonShader = ModShaders.volumetricRibbonGlow;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            }
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getAshFlakeId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
            BufferUploader.drawWithShader(bb.end());
        }
    }

    // ---------- 3. IMPRISON Translucent: Live Screen-Space Refractive Void Cube + Impact Ripples ----------

    private static void renderVoidPrisonCubes(Minecraft mc, PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance cubeShader = ModShaders.voidCubeBarrier;

        int refrTexId = captureRefractionSnapshot(mc);
        RenderTarget mainTarget = mc.getMainRenderTarget();
        float resW = Math.max(1.0f, (float) mainTarget.width);
        float resH = Math.max(1.0f, (float) mainTarget.height);

        for (VoidPrisonVfx vp : VOID_PRISONS.values()) {
            if (camPos.distanceToSqr(vp.cx, vp.cy, vp.cz) > 160.0 * 160.0) continue;

            float half = Math.max(1.5f, vp.radius);
            double centerY = vp.cy + half;

            float[][] imp = new float[][]{{0, 0, 0, 2}, {0, 0, 0, 2}, {0, 0, 0, 2}, {0, 0, 0, 2}};
            int impCount = 0;
            for (PrisonImpactRipple rp : PRISON_RIPPLES) {
                if (impCount >= 4) break;
                boolean matches = (rp.prisonerUuid != null && rp.prisonerUuid.equals(vp.prisonerUuid))
                        || (Math.abs(rp.cx - vp.cx) < 1.5 && Math.abs(rp.cz - vp.cz) < 1.5);
                if (matches) {
                    float age01 = Mth.clamp((now - rp.startMs) / (float) rp.durationMs, 0.0f, 1.0f);
                    imp[impCount][0] = (float) (rp.x - vp.cx);
                    imp[impCount][1] = (float) (rp.y - centerY);
                    imp[impCount][2] = (float) (rp.z - vp.cz);
                    imp[impCount][3] = age01;
                    impCount++;
                }
            }

            long elapsedMs = now - vp.startMs;
            float tOpen = Mth.clamp(elapsedMs / 380.0f, 0.0f, 1.0f);
            float easeSlam = 1.0f - (1.0f - tOpen) * (1.0f - tOpen) * (1.0f - tOpen);
            float slamOff = (1.0f - easeSlam) * 4.2f;
            float pulse = 0.90f + 0.10f * Mth.sin(sec * 2.0f + (vp.seed & 15));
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
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getVoidHexId());
                }

                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                int baseAlpha = Math.round(240 * pulse * (0.35f + 0.65f * easeSlam));
                emitCubeFace(bb, mat, half, 0, baseAlpha, slamOff); // -Z
                emitCubeFace(bb, mat, half, 1, baseAlpha, slamOff); // +Z
                emitCubeFace(bb, mat, half, 2, baseAlpha, slamOff); // -X
                emitCubeFace(bb, mat, half, 3, baseAlpha, slamOff); // +X
                emitCubeFace(bb, mat, half, 4, baseAlpha, slamOff); // -Y
                emitCubeFace(bb, mat, half, 5, baseAlpha, slamOff); // +Y
                BufferUploader.drawWithShader(bb.end());

                // 2. Hairline Additive Silver-Violet Frame Highlight & Volumetric Lock-In Shockwave
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                if (tOpen >= 0.99f) {
                    emitCube12Edges(bb, mat, half, 0.008f, 224, 232, 250, Math.round(235 * pulse));
                }
                BufferUploader.drawWithShader(bb.end());

                if (elapsedMs >= 360L && elapsedMs < 900L) {
                    ShaderInstance ribbonShader = ModShaders.volumetricRibbonGlow;
                    if (ribbonShader != null) {
                        ribbonShader.safeGetUniform("Time").set(sec);
                        ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                        RenderSystem.setShader(() -> ribbonShader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
                    }
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    float lf = (elapsedMs - 360L) / 540.0f;
                    float ringR = Mth.lerp(lf, half, half + 14.0f);
                    float lFade = (1.0f - lf) * (1.0f - lf);
                    for (int i = 0; i < 36; i++) {
                        float a0 = (i / 36.0f) * Mth.TWO_PI;
                        float a1 = ((i + 1) / 36.0f) * Mth.TWO_PI;
                        Vec3 p0 = new Vec3(Math.cos(a0) * ringR, 0.0, Math.sin(a0) * ringR);
                        Vec3 p1 = new Vec3(Math.cos(a1) * ringR, 0.0, Math.sin(a1) * ringR);
                        emitRibbonSeg(bb, mat, p0, p1, new Vec3(0, 1, 0), 0.18f * (1.0f - lf),
                                0.18f * (1.0f - lf), 0f, 1f, 216, 224, 252, Math.round(205 * lFade));
                    }
                    BufferUploader.drawWithShader(bb.end());
                }
            } finally {
                pose.popPose();
            }
        }
    }

    private static int captureRefractionSnapshot(Minecraft mc) {
        int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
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
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        }
    }

    private static void emitCubeFace(BufferBuilder bb, Matrix4f mat, float h, int face, int a, float slamOff) {
        int nr = 128, ng = 128, nb = 128;
        switch (face) {
            case 0 -> {
                nb = 0;
                vCube(bb, mat, -h, -h, -h - slamOff, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, -h, -h - slamOff, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, h, -h - slamOff, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, h, -h - slamOff, nr, ng, nb, a, 0f, 1f);
            }
            case 1 -> {
                nb = 255;
                vCube(bb, mat, -h, -h, h + slamOff, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, -h, h + slamOff, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, h, h + slamOff, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, h, h + slamOff, nr, ng, nb, a, 0f, 1f);
            }
            case 2 -> {
                nr = 0;
                vCube(bb, mat, -h - slamOff, -h, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, -h - slamOff, -h, h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, -h - slamOff, h, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h - slamOff, h, -h, nr, ng, nb, a, 0f, 1f);
            }
            case 3 -> {
                nr = 255;
                vCube(bb, mat, h + slamOff, -h, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h + slamOff, -h, h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h + slamOff, h, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, h + slamOff, h, -h, nr, ng, nb, a, 0f, 1f);
            }
            case 4 -> {
                ng = 0;
                vCube(bb, mat, -h, -h - slamOff, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, -h - slamOff, -h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, -h - slamOff, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, -h - slamOff, h, nr, ng, nb, a, 0f, 1f);
            }
            default -> {
                ng = 255;
                vCube(bb, mat, -h, h + slamOff, -h, nr, ng, nb, a, 0f, 0f);
                vCube(bb, mat, h, h + slamOff, -h, nr, ng, nb, a, 1f, 0f);
                vCube(bb, mat, h, h + slamOff, h, nr, ng, nb, a, 1f, 1f);
                vCube(bb, mat, -h, h + slamOff, h, nr, ng, nb, a, 0f, 1f);
            }
        }
    }

    private static void vCube(BufferBuilder bb, Matrix4f mat, float x, float y, float z,
                              int r, int g, int b, int a, float u, float v) {
        bb.vertex(mat, x, y, z).color(r, g, b, a).uv(u, v).endVertex();
    }

    private static void emitCube12Edges(BufferBuilder bb, Matrix4f mat, float h, float w, int r, int g, int b, int a) {
        Vec3[] c = new Vec3[]{
                new Vec3(-h, -h, -h), new Vec3(h, -h, -h), new Vec3(h, -h, h), new Vec3(-h, -h, h),
                new Vec3(-h, h, -h), new Vec3(h, h, -h), new Vec3(h, h, h), new Vec3(-h, h, h)
        };
        int[][] edges = {
                {0, 1}, {1, 2}, {2, 3}, {3, 0},
                {4, 5}, {5, 6}, {6, 7}, {7, 4},
                {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };
        for (int[] e : edges) {
            Vec3 p0 = c[e[0]], p1 = c[e[1]];
            Vec3 dir = p1.subtract(p0).normalize();
            Vec3 s1 = Math.abs(dir.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            Vec3 s2 = dir.cross(s1).normalize();
            emitColorRibbonSeg(bb, mat, p0, p1, s1, w, w, r, g, b, a);
            emitColorRibbonSeg(bb, mat, p0, p1, s2, w, w, r, g, b, a);
        }
    }

    private static void emitSolid3DCubeEdgeRods(BufferBuilder bb, Matrix4f mat, float h, float w,
                                                int r, int g, int b, int a) {
        Vec3[] c = new Vec3[]{
                new Vec3(-h, -h, -h), new Vec3(h, -h, -h), new Vec3(h, -h, h), new Vec3(-h, -h, h),
                new Vec3(-h, h, -h), new Vec3(h, h, -h), new Vec3(h, h, h), new Vec3(-h, h, h)
        };
        int[][] edges = {
                {0, 1}, {1, 2}, {2, 3}, {3, 0},
                {4, 5}, {5, 6}, {6, 7}, {7, 4},
                {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };
        for (int[] e : edges) {
            Vec3 p0 = c[e[0]], p1 = c[e[1]];
            Vec3 dir = p1.subtract(p0).normalize();
            Vec3 s1 = Math.abs(dir.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            Vec3 s2 = dir.cross(s1).normalize();
            emitOrientedBoxRod(bb, mat, p0, p1, s1, s2, w, r, g, b, a);
        }
    }

    private static void emitCubeCornerGatewayBrackets(VertexConsumer vc, Matrix4f mat, float h, float arm, float w) {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    float x0 = sx * (h + w * 0.6f), y0 = sy * (h + w * 0.6f), z0 = sz * (h + w * 0.6f);
                    float xA = x0 - sx * arm, yA = y0 - sy * arm, zA = z0 - sz * arm;
                    emitBoxVerticesNoColor(vc, mat, Math.min(x0, xA), y0 - w, z0 - w, Math.max(x0, xA), y0 + w, z0 + w);
                    emitBoxVerticesNoColor(vc, mat, x0 - w, Math.min(y0, yA), z0 - w, x0 + w, Math.max(y0, yA), z0 + w);
                    emitBoxVerticesNoColor(vc, mat, x0 - w, y0 - w, Math.min(z0, zA), x0 + w, y0 + w, Math.max(z0, zA));
                }
            }
        }
    }

    // ---------- 4. DEATH Translucent: Ash-to-Brush Rivers & Singularity Vortex ----------

    private static void renderDeathCollapseAndBrushStream(Minecraft mc, PoseStack pose, Vec3 camPos,
                                                           Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;

        UUID activeCasterUuid = !DEATH_ASH_MOTES.isEmpty() ? DEATH_ASH_MOTES.get(0).casterUuid
                : (!DEATH_ENTITIES.isEmpty() ? DEATH_ENTITIES.get(0).casterUuid
                : (!DEATH_BLOCKS.isEmpty() ? DEATH_BLOCKS.get(0).casterUuid
                : (!SKY_WITHERS.isEmpty() ? SKY_WITHERS.get(0).casterUuid : null)));

        // Volumetric Shader-Driven Pale-Gold Seal Rings + Rising Sumi-e Ink Wisps & Smoke Curls
        ShaderInstance ribbonShader = ModShaders.volumetricRibbonGlow;
        if (!DEATH_ENTITIES.isEmpty()) {
            // Dark sumi-e ink wisp tendrils (CoreContrast=0.25)
            RenderSystem.defaultBlendFunc();
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(0.25f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getInkStrokeId());
            }
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
            BufferUploader.drawWithShader(bb.end());

            // Billowing sumi-e ink smoke mist rising off dissolving bodies
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
            BufferUploader.drawWithShader(bb.end());

            // Luminous Pale-Gold Dual Calligraphic Seal Rings (CoreContrast=1.0)
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            }
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (DeathEntityAshVfx de : DEATH_ENTITIES) {
                float t = Mth.clamp((now - de.startMs) / (float) de.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.14f, t) * smoothstep(1.0f, 0.78f, t);
                int a = Math.round(195 * env);
                if (a <= 3) continue;
                Vec3 base = resolveDeathEntityBase(mc, de, pt, camPos);
                float ringRad = Math.max(0.55f, de.width * 1.15f) * (1.25f - 0.85f * t);
                for (int i = 0; i < 32; i++) {
                    float a0 = (i / 32.0f) * Mth.TWO_PI + sec * 1.8f;
                    float a1 = ((i + 1) / 32.0f) * Mth.TWO_PI + sec * 1.8f;
                    Vec3 p0 = base.add(Math.cos(a0) * ringRad, 0.0, Math.sin(a0) * ringRad);
                    Vec3 p1 = base.add(Math.cos(a1) * ringRad, 0.0, Math.sin(a1) * ringRad);
                    emitRibbonSeg(bb, idMat, p0, p1, new Vec3(0, 1, 0), 0.068f, 0.068f, 0f, 1f, 224, 204, 162, a);
                    if (i % 2 == 0) {
                        Vec3 q0 = base.add(Math.cos(-a0) * ringRad * 0.68, 0.02, Math.sin(-a0) * ringRad * 0.68);
                        Vec3 q1 = base.add(Math.cos(-a1) * ringRad * 0.68, 0.02, Math.sin(-a1) * ringRad * 0.68);
                        emitRibbonSeg(bb, idMat, q0, q1, new Vec3(0, 1, 0), 0.036f, 0.036f, 0f, 1f, 232, 212, 174, Math.round(a * 0.75f));
                    }
                }
            }
            BufferUploader.drawWithShader(bb.end());
        }

        if (!DEATH_ASH_MOTES.isEmpty()) {
            // Shader-driven ink & pale-gold spectral ash streams converging into brush tip (ZERO untextured ribbons!)
            RenderSystem.defaultBlendFunc();
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("Time").set(sec);
                ribbonShader.safeGetUniform("CoreContrast").set(0.25f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getInkStrokeId());
            }
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            Matrix4f idMat = pose.last().pose();
            for (int idx = 0; idx < DEATH_ASH_MOTES.size(); idx++) {
                DeathAshMote m = DEATH_ASH_MOTES.get(idx);
                if (now < m.startMs || m.warmTint) continue;
                float t = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, m.casterUuid, pt);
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
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            if (ribbonShader != null) {
                ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                RenderSystem.setShader(() -> ribbonShader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            }
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (int idx = 0; idx < DEATH_ASH_MOTES.size(); idx++) {
                DeathAshMote m = DEATH_ASH_MOTES.get(idx);
                if (now < m.startMs || !m.warmTint) continue;
                float t = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, m.casterUuid, pt);
                Vec3 start = new Vec3(m.sx, m.sy, m.sz);
                Vec3 ctrl = start.lerp(tipWorld, 0.45).add(m.archX, m.archY, m.archZ);

                float omt = 1.0f - t;
                Vec3 cur = evalBezier(start, ctrl, tipWorld, omt, t);
                float tTail = Math.max(0.0f, t - 0.10f);
                Vec3 tail = evalBezier(start, ctrl, tipWorld, 1.0f - tTail, tTail);

                float env = smoothstep(0.0f, 0.10f, t) * (1.0f - smoothstep(0.88f, 1.0f, t));
                int a = Math.round(205 * env);
                if (a <= 2) continue;

                Vec3 p0 = tail.subtract(camPos);
                Vec3 p1 = cur.subtract(camPos);
                Vec3 dir = p1.subtract(p0);
                if (dir.lengthSqr() > 1e-6) {
                    Vec3 side = dir.cross(camPos.subtract(cur)).normalize();
                    if (side.lengthSqr() < 1e-5) side = new Vec3(0, 1, 0);
                    float w = m.size * 0.48f * (1.0f - 0.50f * t);
                    emitRibbonSeg(bb, idMat, p0, p1, side, w * 0.20f, w, 0f, 1f, 222, 202, 162, a);
                }
            }
            if (!SKY_WITHERS.isEmpty() && activeCasterUuid != null) {
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, activeCasterUuid, pt);
                for (SkyWitherVfx sw : SKY_WITHERS) {
                    float sp = Mth.clamp((now - sw.startMs) / (float) sw.durationMs, 0.0f, 1.0f);
                    float sEnv = smoothstep(0.08f, 0.24f, sp) * smoothstep(1.0f, 0.80f, sp);
                    for (int st = 0; st < 12; st++) {
                        float ang = (st / 12.0f) * Mth.TWO_PI + sec * 0.65f;
                        double skyRad = 46.0 - (st % 3) * 8.0;
                        Vec3 skyStart = new Vec3(sw.cx + Math.cos(ang) * skyRad, sw.cy + 16.0, sw.cz + Math.sin(ang) * skyRad);
                        Vec3 ctrl = skyStart.lerp(tipWorld, 0.55).add(-Math.sin(ang) * 12.0, -7.0, Math.cos(ang) * 12.0);
                        int segs = 12;
                        for (int k = 0; k < segs; k++) {
                            float u0 = k / (float) segs;
                            float u1 = (k + 1) / (float) segs;
                            Vec3 a = evalBezier(skyStart, ctrl, tipWorld, 1.0f - u0, u0).subtract(camPos);
                            Vec3 b = evalBezier(skyStart, ctrl, tipWorld, 1.0f - u1, u1).subtract(camPos);
                            float w = (0.18f - u0 * 0.14f);
                            int ca = Math.round(135 * sEnv * (0.35f + 0.65f * u0));
                            emitRibbonSeg(bb, idMat, a, b, new Vec3(0, 1, 0), w, w * 0.9f, u0, u1, 224, 204, 164, ca);
                        }
                    }
                }
            }
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getAshFlakeId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            for (DeathAshMote m : DEATH_ASH_MOTES) {
                if (now < m.startMs) continue;
                float t = Mth.clamp((now - m.startMs) / (float) m.lifeMs, 0.0f, 1.0f);
                Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, m.casterUuid, pt);
                Vec3 start = new Vec3(m.sx, m.sy, m.sz);
                Vec3 ctrl = start.lerp(tipWorld, 0.45).add(m.archX, m.archY, m.archZ);
                Vec3 cur = evalBezier(start, ctrl, tipWorld, 1.0f - t, t);

                float env = smoothstep(0.0f, 0.10f, t) * (1.0f - smoothstep(0.88f, 1.0f, t));
                int a = Math.round(220 * env);
                if (a <= 2) continue;
                int r = m.warmTint ? 205 : 64;
                int g = m.warmTint ? 192 : 62;
                int b = m.warmTint ? 162 : 60;

                pose.pushPose();
                try {
                    pose.translate(cur.x - camPos.x, cur.y - camPos.y, cur.z - camPos.z);
                    pose.mulPose(camRot);
                    pose.mulPose(Axis.ZP.rotation(t * m.rotSpeed));
                    float sz = m.size * (1.0f - 0.58f * t);
                    emitTexturedQuad(bb, pose.last().pose(), sz, sz * 0.9f, r, g, b, a);
                } finally {
                    pose.popPose();
                }
            }
            BufferUploader.drawWithShader(bb.end());
        }

        if (activeCasterUuid != null) {
            Vec3 tipWorld = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc, activeCasterUuid, pt);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            pose.pushPose();
            try {
                pose.translate(tipWorld.x - camPos.x, tipWorld.y - camPos.y, tipWorld.z - camPos.z);
                pose.mulPose(camRot);
                float pulse = 0.24f + 0.06f * Mth.sin(sec * 10.0f);
                emitTexturedQuad(bb, pose.last().pose(), pulse, pulse, 205, 192, 162, 185);
            } finally {
                pose.popPose();
            }
            BufferUploader.drawWithShader(bb.end());

            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            pose.pushPose();
            try {
                pose.translate(tipWorld.x - camPos.x, tipWorld.y - camPos.y, tipWorld.z - camPos.z);
                pose.mulPose(camRot);
                Matrix4f tMat = pose.last().pose();
                for (int w = 0; w < 6; w++) {
                    float baseA = (w / 6.0f) * Mth.TWO_PI + sec * 7.5f;
                    Vec3 p0 = new Vec3(Math.cos(baseA) * 0.34, Math.sin(baseA) * 0.34, 0.0);
                    Vec3 p1 = new Vec3(Math.cos(baseA + 1.4f) * 0.05, Math.sin(baseA + 1.4f) * 0.05, 0.0);
                    emitRibbonSeg(bb, tMat, p0, p1, new Vec3(0, 0, 1), 0.025f, 0.006f, 0f, 1f, 205, 192, 162, 175);
                }
            } finally {
                pose.popPose();
            }
            BufferUploader.drawWithShader(bb.end());
        }
    }

    // ---------- 5. LIFE Translucent: Circular Jade-Gold Ground Pulse + Subtle Sap Veins + Sunlit Pollen ----------

    private static void renderLifeBotanicalAccents(Minecraft mc, PoseStack pose, Vec3 camPos,
                                                   Quaternionf camRot, float pt, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        float sec = (now % 120000L) * 0.001f;
        ShaderInstance ribbonShader = ModShaders.volumetricRibbonGlow;

        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        for (int idx = 0; idx < LIFE_BLOOMS.size(); idx++) {
            LifeBloomVfx lb = LIFE_BLOOMS.get(idx);
            float t = Mth.clamp((now - lb.startMs) / (float) lb.durationMs, 0.0f, 1.0f);
            float growth = smoothstep(0.0f, 0.68f, t);
            float fade = 1.0f - smoothstep(0.76f, 1.0f, t);
            Vec3 base = new Vec3(lb.x, lb.y + 0.05, lb.z);
            if (lb.targetEntityId >= 0) {
                Entity e = mc.level.getEntity(lb.targetEntityId);
                if (e != null && !e.isRemoved()) {
                    base = e.getPosition(pt).add(0.0, 0.04, 0.0);
                }
            }
            float maxH = Math.max(2.0f, lb.height * 1.32f);
            float radBase = Math.max(0.68f, lb.width * 0.96f);

            pose.pushPose();
            try {
                pose.translate(base.x - camPos.x, base.y - camPos.y, base.z - camPos.z);
                Matrix4f mat = pose.last().pose();

                if (ribbonShader != null) {
                    ribbonShader.safeGetUniform("Time").set(sec);
                    ribbonShader.safeGetUniform("CoreContrast").set(1.0f);
                    RenderSystem.setShader(() -> ribbonShader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getWindRibbonId());
                }
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);

                // Expanding Dual Concentric Sage-Gold Genesis Ground Wave
                if (idx == 0 && t < 0.72f) {
                    float waveFrac = t / 0.72f;
                    float waveR = Mth.lerp(waveFrac * (2.0f - waveFrac), 1.5f, 36.0f);
                    float wf = (1.0f - waveFrac) * (1.0f - waveFrac);
                    for (int i = 0; i < 48; i++) {
                        float a0 = (i / 48.0f) * Mth.TWO_PI;
                        float a1 = ((i + 1) / 48.0f) * Mth.TWO_PI;
                        Vec3 p0 = new Vec3(Math.cos(a0) * waveR, 0.12, Math.sin(a0) * waveR);
                        Vec3 p1 = new Vec3(Math.cos(a1) * waveR, 0.12, Math.sin(a1) * waveR);
                        emitRibbonSeg(bb, mat, p0, p1, new Vec3(Math.cos(a0), 0, Math.sin(a0)),
                                0.30f, 0.30f, 0f, 1f, 195, 232, 162, Math.round(180 * wf));
                        float innerR = waveR * 0.68f;
                        Vec3 q0 = new Vec3(Math.cos(a0) * innerR, 0.10, Math.sin(a0) * innerR);
                        Vec3 q1 = new Vec3(Math.cos(a1) * innerR, 0.10, Math.sin(a1) * innerR);
                        emitRibbonSeg(bb, mat, q0, q1, new Vec3(Math.cos(a0), 0, Math.sin(a0)),
                                0.18f, 0.18f, 0f, 1f, 152, 212, 142, Math.round(125 * wf));
                    }
                }

                // Subtle Circular Ground Aura Ring around Entity
                float auraR = Math.max(1.8f, lb.width * 2.1f) * smoothstep(0.0f, 0.25f, t);
                for (int i = 0; i < 32; i++) {
                    float a0 = (i / 32.0f) * Mth.TWO_PI + sec * 0.4f;
                    float a1 = ((i + 1) / 32.0f) * Mth.TWO_PI + sec * 0.4f;
                    Vec3 p0 = new Vec3(Math.cos(a0) * auraR, 0.06, Math.sin(a0) * auraR);
                    Vec3 p1 = new Vec3(Math.cos(a1) * auraR, 0.06, Math.sin(a1) * auraR);
                    emitRibbonSeg(bb, mat, p0, p1, new Vec3(Math.cos(a0), 0, Math.sin(a0)),
                            0.08f, 0.08f, 0f, 1f, 165, 205, 145, Math.round(135 * fade));
                }

                // Delicate Glowing Sap Veins tracing outside 3D Bark Vines
                int baseAlpha = Math.round(125 * fade);
                for (int v = 0; v < 8; v++) {
                    float aStart = (v / 8.0f) * Mth.TWO_PI + (lb.seed & 15) * 0.35f;
                    int segs = 12;
                    for (int s = 0; s < segs; s++) {
                        float u0 = (s / (float) segs) * growth;
                        float u1 = ((s + 1) / (float) segs) * growth;
                        if (u1 <= u0 + 1e-4f) continue;
                        float a0 = aStart + u0 * 5.4f - sec * 0.85f;
                        float a1 = aStart + u1 * 5.4f - sec * 0.85f;
                        float r0 = radBase * (1.0f - 0.26f * u0) + 0.055f;
                        float r1 = radBase * (1.0f - 0.26f * u1) + 0.055f;
                        Vec3 p0 = new Vec3(Mth.cos(a0) * r0, u0 * maxH, Mth.sin(a0) * r0);
                        Vec3 p1 = new Vec3(Mth.cos(a1) * r1, u1 * maxH, Mth.sin(a1) * r1);
                        emitRibbonSeg(bb, mat, p0, p1, new Vec3(Math.cos(a0), 0, Math.sin(a0)),
                                0.025f, 0.020f, u0, u1, 198, 224, 165, baseAlpha);
                    }
                }
                BufferUploader.drawWithShader(bb.end());

                // Warm Sunlit Radial Ground Bloom beneath Reconstructing Target
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                float bloomR = Math.max(1.4f, lb.width * 1.65f) * smoothstep(0.0f, 0.28f, t);
                emitTexturedGroundQuad(bb, mat, bloomR, 155, 220, 148, Math.round(95 * fade));
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }
        }

        if (!LIFE_SPORES.isEmpty()) {
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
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
            BufferUploader.drawWithShader(bb.end());
        }
    }

    // ---------- Solid 3D Geometry & TextureAtlas Helpers ----------

    @Nullable
    private static TextureAtlasSprite resolveBlockSpriteByReg(Minecraft mc, @Nullable String regId) {
        if (regId != null && !regId.isBlank()) {
            ResourceLocation rl = ResourceLocation.tryParse(regId);
            if (rl != null) {
                var block = ForgeRegistries.BLOCKS.getValue(rl);
                if (block != null && block != Blocks.AIR) {
                    TextureAtlasSprite sp = resolveBlockSprite(mc, block.defaultBlockState(), Direction.NORTH);
                    if (sp != null) return sp;
                }
            }
        }
        return resolveBlockSprite(mc, Blocks.STONE.defaultBlockState(), Direction.NORTH);
    }

    @Nullable
    private static TextureAtlasSprite resolveBlockSprite(Minecraft mc, BlockState state, Direction dir) {
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        RandomSource rand = RandomSource.create(19L);
        List<BakedQuad> quads = model.getQuads(state, dir, rand, ModelData.EMPTY, null);
        if (quads.isEmpty()) {
            quads = model.getQuads(state, null, rand, ModelData.EMPTY, null);
        }
        return !quads.isEmpty() ? quads.get(0).getSprite() : model.getParticleIcon(ModelData.EMPTY);
    }

    private static void emitTexturedSubVoxel(BufferBuilder bb, Matrix4f mat, float h, TextureAtlasSprite sp,
                                             int ix, int iy, int r, int g, int b, int a) {
        float du = (sp.getU1() - sp.getU0()) * 0.25f;
        float dv = (sp.getV1() - sp.getV0()) * 0.25f;
        float u0 = sp.getU0() + ix * du;
        float u1 = u0 + du;
        float v0 = sp.getV0() + iy * dv;
        float v1 = v0 + dv;
        emitTexturedBoxUv(bb, mat, h, u0, u1, v0, v1, r, g, b, a);
    }

    private static void emitTexturedSubVoxelFallbackUv(BufferBuilder bb, Matrix4f mat, float h, int r, int g, int b, int a) {
        emitTexturedBoxUv(bb, mat, h, 0f, 0.01f, 0f, 0.01f, r, g, b, a);
    }

    private static void emitTexturedBoxUv(BufferBuilder bb, Matrix4f mat, float h,
                                          float u0, float u1, float v0, float v1,
                                          int r, int g, int b, int a) {
        int rTop = Math.min(255, Math.round(r * 1.05f)), gTop = Math.min(255, Math.round(g * 1.05f)), bTop = Math.min(255, Math.round(b * 1.05f));
        int rSide = Math.round(r * 0.80f), gSide = Math.round(g * 0.80f), bSide = Math.round(b * 0.80f);
        int rBot = Math.round(r * 0.56f), gBot = Math.round(g * 0.56f), bBot = Math.round(b * 0.56f);

        bb.vertex(mat, -h, h, -h).color(rTop, gTop, bTop, a).uv(u0, v0).endVertex();
        bb.vertex(mat, -h, h, h).color(rTop, gTop, bTop, a).uv(u0, v1).endVertex();
        bb.vertex(mat, h, h, h).color(rTop, gTop, bTop, a).uv(u1, v1).endVertex();
        bb.vertex(mat, h, h, -h).color(rTop, gTop, bTop, a).uv(u1, v0).endVertex();

        bb.vertex(mat, -h, -h, -h).color(rBot, gBot, bBot, a).uv(u0, v0).endVertex();
        bb.vertex(mat, h, -h, -h).color(rBot, gBot, bBot, a).uv(u1, v0).endVertex();
        bb.vertex(mat, h, -h, h).color(rBot, gBot, bBot, a).uv(u1, v1).endVertex();
        bb.vertex(mat, -h, -h, h).color(rBot, gBot, bBot, a).uv(u0, v1).endVertex();

        bb.vertex(mat, -h, -h, -h).color(rSide, gSide, bSide, a).uv(u1, v1).endVertex();
        bb.vertex(mat, -h, h, -h).color(rSide, gSide, bSide, a).uv(u1, v0).endVertex();
        bb.vertex(mat, h, h, -h).color(rSide, gSide, bSide, a).uv(u0, v0).endVertex();
        bb.vertex(mat, h, -h, -h).color(rSide, gSide, bSide, a).uv(u0, v1).endVertex();

        bb.vertex(mat, -h, -h, h).color(r, g, b, a).uv(u0, v1).endVertex();
        bb.vertex(mat, h, -h, h).color(r, g, b, a).uv(u1, v1).endVertex();
        bb.vertex(mat, h, h, h).color(r, g, b, a).uv(u1, v0).endVertex();
        bb.vertex(mat, -h, h, h).color(r, g, b, a).uv(u0, v0).endVertex();

        bb.vertex(mat, -h, -h, -h).color(rSide, gSide, bSide, a).uv(u0, v1).endVertex();
        bb.vertex(mat, -h, -h, h).color(rSide, gSide, bSide, a).uv(u1, v1).endVertex();
        bb.vertex(mat, -h, h, h).color(rSide, gSide, bSide, a).uv(u1, v0).endVertex();
        bb.vertex(mat, -h, h, -h).color(rSide, gSide, bSide, a).uv(u0, v0).endVertex();

        bb.vertex(mat, h, -h, -h).color(r, g, b, a).uv(u0, v1).endVertex();
        bb.vertex(mat, h, h, -h).color(r, g, b, a).uv(u0, v0).endVertex();
        bb.vertex(mat, h, h, h).color(r, g, b, a).uv(u1, v0).endVertex();
        bb.vertex(mat, h, -h, h).color(r, g, b, a).uv(u1, v1).endVertex();
    }

    private static void emitSolidScaledBox(BufferBuilder bb, Matrix4f mat, float hx, float hy, float hz,
                                           int r, int g, int b, int a) {
        int rTop = Math.min(255, Math.round(r * 1.08f)), gTop = Math.min(255, Math.round(g * 1.08f)), bTop = Math.min(255, Math.round(b * 1.08f));
        int rSide = Math.round(r * 0.78f), gSide = Math.round(g * 0.78f), bSide = Math.round(b * 0.78f);
        int rBot = Math.round(r * 0.56f), gBot = Math.round(g * 0.56f), bBot = Math.round(b * 0.56f);

        bb.vertex(mat, -hx, hy, -hz).color(rTop, gTop, bTop, a).endVertex();
        bb.vertex(mat, -hx, hy, hz).color(rTop, gTop, bTop, a).endVertex();
        bb.vertex(mat, hx, hy, hz).color(rTop, gTop, bTop, a).endVertex();
        bb.vertex(mat, hx, hy, -hz).color(rTop, gTop, bTop, a).endVertex();

        bb.vertex(mat, -hx, -hy, -hz).color(rBot, gBot, bBot, a).endVertex();
        bb.vertex(mat, hx, -hy, -hz).color(rBot, gBot, bBot, a).endVertex();
        bb.vertex(mat, hx, -hy, hz).color(rBot, gBot, bBot, a).endVertex();
        bb.vertex(mat, -hx, -hy, hz).color(rBot, gBot, bBot, a).endVertex();

        bb.vertex(mat, -hx, -hy, -hz).color(rSide, gSide, bSide, a).endVertex();
        bb.vertex(mat, -hx, hy, -hz).color(rSide, gSide, bSide, a).endVertex();
        bb.vertex(mat, hx, hy, -hz).color(rSide, gSide, bSide, a).endVertex();
        bb.vertex(mat, hx, -hy, -hz).color(rSide, gSide, bSide, a).endVertex();

        bb.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
        bb.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        bb.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();
        bb.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();

        bb.vertex(mat, -hx, -hy, -hz).color(rSide, gSide, bSide, a).endVertex();
        bb.vertex(mat, -hx, -hy, hz).color(rSide, gSide, bSide, a).endVertex();
        bb.vertex(mat, -hx, hy, hz).color(rSide, gSide, bSide, a).endVertex();
        bb.vertex(mat, -hx, hy, -hz).color(rSide, gSide, bSide, a).endVertex();

        bb.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        bb.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();
        bb.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();
        bb.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
    }

    private static void emitOrientedBoxRod(BufferBuilder bb, Matrix4f mat, Vec3 p0, Vec3 p1,
                                           Vec3 s1, Vec3 s2, float w, int r, int g, int b, int a) {
        Vec3[] c0 = {
                p0.add(s1.scale(-w)).add(s2.scale(-w)),
                p0.add(s1.scale(w)).add(s2.scale(-w)),
                p0.add(s1.scale(w)).add(s2.scale(w)),
                p0.add(s1.scale(-w)).add(s2.scale(w))
        };
        Vec3[] c1 = {
                p1.add(s1.scale(-w)).add(s2.scale(-w)),
                p1.add(s1.scale(w)).add(s2.scale(-w)),
                p1.add(s1.scale(w)).add(s2.scale(w)),
                p1.add(s1.scale(-w)).add(s2.scale(w))
        };
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) % 4;
            bb.vertex(mat, (float) c0[i].x, (float) c0[i].y, (float) c0[i].z).color(r, g, b, a).endVertex();
            bb.vertex(mat, (float) c0[n].x, (float) c0[n].y, (float) c0[n].z).color(r, g, b, a).endVertex();
            bb.vertex(mat, (float) c1[n].x, (float) c1[n].y, (float) c1[n].z).color(r, g, b, a).endVertex();
            bb.vertex(mat, (float) c1[i].x, (float) c1[i].y, (float) c1[i].z).color(r, g, b, a).endVertex();
        }
    }

    private static void emitBoxVerticesNoColor(VertexConsumer vc, Matrix4f mat,
                                               float x0, float y0, float z0, float x1, float y1, float z1) {
        vc.vertex(mat, x0, y1, z0).endVertex();
        vc.vertex(mat, x0, y1, z1).endVertex();
        vc.vertex(mat, x1, y1, z1).endVertex();
        vc.vertex(mat, x1, y1, z0).endVertex();

        vc.vertex(mat, x0, y0, z1).endVertex();
        vc.vertex(mat, x0, y0, z0).endVertex();
        vc.vertex(mat, x1, y0, z0).endVertex();
        vc.vertex(mat, x1, y0, z1).endVertex();

        vc.vertex(mat, x1, y1, z0).endVertex();
        vc.vertex(mat, x1, y0, z0).endVertex();
        vc.vertex(mat, x0, y0, z0).endVertex();
        vc.vertex(mat, x0, y1, z0).endVertex();

        vc.vertex(mat, x0, y1, z1).endVertex();
        vc.vertex(mat, x0, y0, z1).endVertex();
        vc.vertex(mat, x1, y0, z1).endVertex();
        vc.vertex(mat, x1, y1, z1).endVertex();

        vc.vertex(mat, x0, y1, z0).endVertex();
        vc.vertex(mat, x0, y0, z0).endVertex();
        vc.vertex(mat, x0, y0, z1).endVertex();
        vc.vertex(mat, x0, y1, z1).endVertex();

        vc.vertex(mat, x1, y1, z1).endVertex();
        vc.vertex(mat, x1, y0, z1).endVertex();
        vc.vertex(mat, x1, y0, z0).endVertex();
        vc.vertex(mat, x1, y1, z0).endVertex();
    }

    private static void emitLoftedAtlasCylinder(BufferBuilder bb, Matrix4f mat, Vec3[] pts, float[] rads,
                                                int sides, TextureAtlasSprite sp,
                                                int cr, int cg, int cb, int a) {
        int n = pts.length;
        if (n < 2) return;
        float u0 = sp.getU0(), u1 = sp.getU1();
        float v0 = sp.getV0(), v1 = sp.getV1();
        Vec3 lightDir = new Vec3(0.3, 0.9, 0.4).normalize();

        Vec3[][] rings = new Vec3[n][sides];
        Vec3[][] norms = new Vec3[n][sides];
        for (int i = 0; i < n; i++) {
            Vec3 fwd = (i + 1 < n ? pts[i + 1] : pts[i]).subtract(i > 0 ? pts[i - 1] : pts[i]);
            if (fwd.lengthSqr() < 1e-6) fwd = new Vec3(0, 1, 0);
            fwd = fwd.normalize();
            Vec3 sideA = fwd.cross(new Vec3(0, 1, 0));
            if (sideA.lengthSqr() < 1e-5) sideA = fwd.cross(new Vec3(1, 0, 0));
            sideA = sideA.normalize();
            Vec3 sideB = fwd.cross(sideA).normalize();
            float rad = rads[i];
            for (int k = 0; k < sides; k++) {
                float ang = (k / (float) sides) * Mth.TWO_PI;
                Vec3 nrm = sideA.scale(Mth.cos(ang)).add(sideB.scale(Mth.sin(ang))).normalize();
                norms[i][k] = nrm;
                rings[i][k] = pts[i].add(nrm.scale(rad));
            }
        }
        for (int i = 0; i < n - 1; i++) {
            for (int k = 0; k < sides; k++) {
                int kn = (k + 1) % sides;
                Vec3 midN = norms[i][k].add(norms[i][kn]).normalize();
                float shade = 0.62f + 0.38f * Mth.clamp((float) midN.dot(lightDir) * 0.5f + 0.5f, 0.0f, 1.0f);
                int r = Math.min(255, Math.round(cr * shade));
                int g = Math.min(255, Math.round(cg * shade));
                int b = Math.min(255, Math.round(cb * shade));

                Vec3 p00 = rings[i][k], p01 = rings[i][kn], p11 = rings[i + 1][kn], p10 = rings[i + 1][k];
                bb.vertex(mat, (float) p00.x, (float) p00.y, (float) p00.z).color(r, g, b, a).uv(u0, v0).endVertex();
                bb.vertex(mat, (float) p01.x, (float) p01.y, (float) p01.z).color(r, g, b, a).uv(u1, v0).endVertex();
                bb.vertex(mat, (float) p11.x, (float) p11.y, (float) p11.z).color(r, g, b, a).uv(u1, v1).endVertex();
                bb.vertex(mat, (float) p10.x, (float) p10.y, (float) p10.z).color(r, g, b, a).uv(u0, v1).endVertex();
            }
        }
    }

    private static void emit3DAngledFoliageCluster(BufferBuilder bb, Matrix4f mat, Vec3 node,
                                                   Vec3 outDir, Vec3 tanDir, float sz,
                                                   TextureAtlasSprite sp, int r, int g, int b, int a) {
        float u0 = sp.getU0(), u1 = sp.getU1();
        float v0 = sp.getV0(), v1 = sp.getV1();
        Vec3 up = outDir.cross(tanDir);
        if (up.lengthSqr() < 1e-5) up = new Vec3(0, 1, 0);
        up = up.normalize();

        // Blade 1: angled outward & upward with slight dihedral pitch
        Vec3 b1Tip = node.add(outDir.scale(sz * 1.45f)).add(up.scale(sz * 0.28f));
        Vec3 b1Side = tanDir.scale(sz * 0.62f);
        emitQuadAtlas(bb, mat, node.subtract(b1Side), node.add(b1Side), b1Tip.add(b1Side), b1Tip.subtract(b1Side),
                u0, u1, v0, v1, r, g, b, a);

        // Blade 2: crossed perpendicular 3D blade for rich volume from any viewing angle
        Vec3 b2Tip = node.add(outDir.scale(sz * 1.25f)).add(tanDir.scale(sz * 0.30f));
        Vec3 b2Side = up.scale(sz * 0.58f);
        int rs = Math.round(r * 0.86f), gs = Math.round(g * 0.86f), bs = Math.round(b * 0.86f);
        emitQuadAtlas(bb, mat, node.subtract(b2Side), node.add(b2Side), b2Tip.add(b2Side), b2Tip.subtract(b2Side),
                u0, u1, v0, v1, rs, gs, bs, a);
    }

    private static void emitQuadAtlas(BufferBuilder bb, Matrix4f mat, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                                      float u0, float u1, float v0, float v1, int r, int g, int b, int a) {
        bb.vertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).color(r, g, b, a).uv(u0, v1).endVertex();
        bb.vertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).color(r, g, b, a).uv(u1, v1).endVertex();
        bb.vertex(mat, (float) p2.x, (float) p2.y, (float) p2.z).color(r, g, b, a).uv(u1, v0).endVertex();
        bb.vertex(mat, (float) p3.x, (float) p3.y, (float) p3.z).color(r, g, b, a).uv(u0, v0).endVertex();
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
        bb.vertex(mat, (float) (p0.x - o0.x), (float) (p0.y - o0.y), (float) (p0.z - o0.z))
                .color(r, g, b, a).endVertex();
        bb.vertex(mat, (float) (p0.x + o0.x), (float) (p0.y + o0.y), (float) (p0.z + o0.z))
                .color(r, g, b, a).endVertex();
        bb.vertex(mat, (float) (p1.x + o1.x), (float) (p1.y + o1.y), (float) (p1.z + o1.z))
                .color(r, g, b, a).endVertex();
        bb.vertex(mat, (float) (p1.x - o1.x), (float) (p1.y - o1.y), (float) (p1.z - o1.z))
                .color(r, g, b, a).endVertex();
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

    private static void emitTexturedGroundQuad(BufferBuilder bb, Matrix4f mat, float r, int red, int grn, int blu, int a) {
        bb.vertex(mat, -r, 0.05f, -r).color(red, grn, blu, a).uv(0f, 0f).endVertex();
        bb.vertex(mat, -r, 0.05f, r).color(red, grn, blu, a).uv(0f, 1f).endVertex();
        bb.vertex(mat, r, 0.05f, r).color(red, grn, blu, a).uv(1f, 1f).endVertex();
        bb.vertex(mat, r, 0.05f, -r).color(red, grn, blu, a).uv(1f, 0f).endVertex();
    }

    private static void emitTexturedQuad(BufferBuilder bb, Matrix4f mat, float hw, float hh, int r, int g, int b, int a) {
        bb.vertex(mat, -hw, -hh, 0f).color(r, g, b, a).uv(0f, 0f).endVertex();
        bb.vertex(mat, hw, -hh, 0f).color(r, g, b, a).uv(1f, 0f).endVertex();
        bb.vertex(mat, hw, hh, 0f).color(r, g, b, a).uv(1f, 1f).endVertex();
        bb.vertex(mat, -hw, hh, 0f).color(r, g, b, a).uv(0f, 1f).endVertex();
    }

    private static void emitRibbonSeg(BufferBuilder bb, Matrix4f mat, Vec3 p0, Vec3 p1, Vec3 sideDir,
                                      float hw0, float hw1, float u0, float u1,
                                      int r, int g, int b, int a) {
        Vec3 o0 = sideDir.scale(hw0);
        Vec3 o1 = sideDir.scale(hw1);
        bb.vertex(mat, (float) (p0.x - o0.x), (float) (p0.y - o0.y), (float) (p0.z - o0.z))
                .color(r, g, b, a).uv(u0, 0f).endVertex();
        bb.vertex(mat, (float) (p0.x + o0.x), (float) (p0.y + o0.y), (float) (p0.z + o0.z))
                .color(r, g, b, a).uv(u0, 1f).endVertex();
        bb.vertex(mat, (float) (p1.x + o1.x), (float) (p1.y + o1.y), (float) (p1.z + o1.z))
                .color(r, g, b, a).uv(u1, 1f).endVertex();
        bb.vertex(mat, (float) (p1.x - o1.x), (float) (p1.y - o1.y), (float) (p1.z - o1.z))
                .color(r, g, b, a).uv(u1, 0f).endVertex();
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}

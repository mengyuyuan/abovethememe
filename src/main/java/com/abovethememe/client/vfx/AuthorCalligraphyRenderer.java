package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Photorealistic cinema VFX & first-person brush choreographer for Author's Brush spells:
 * - Lower-right non-blocking brush writing motion + unobstructed floating sumi-e ink calligraphy
 * - Natural 46x42x46 asymmetric Minecraft mountain baked into a single static GPU VertexBuffer (1 draw call)
 * - Theme-matched randomized rock/mineral/crystal debris & rolling pyroclastic dust walls
 * - High-contrast monochrome spatial void fracture backed by RenderType.endGateway() starfield parallax
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class AuthorCalligraphyRenderer {

    private static final BlockState[] DEBRIS_ALPINE = new BlockState[]{
            Blocks.DEEPSLATE.defaultBlockState(),
            Blocks.STONE.defaultBlockState(),
            Blocks.ANDESITE.defaultBlockState(),
            Blocks.TUFF.defaultBlockState(),
            Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            Blocks.GRANITE.defaultBlockState()
    };
    private static final BlockState[] DEBRIS_VOLCANIC = new BlockState[]{
            Blocks.BLACKSTONE.defaultBlockState(),
            Blocks.BASALT.defaultBlockState(),
            Blocks.OBSIDIAN.defaultBlockState(),
            Blocks.TUFF.defaultBlockState(),
            Blocks.MAGMA_BLOCK.defaultBlockState()
    };
    private static final BlockState[] DEBRIS_AMETHYST = new BlockState[]{
            Blocks.CALCITE.defaultBlockState(),
            Blocks.AMETHYST_BLOCK.defaultBlockState(),
            Blocks.DIORITE.defaultBlockState(),
            Blocks.STONE.defaultBlockState(),
            Blocks.DEEPSLATE.defaultBlockState()
    };
    private static final BlockState[] DEBRIS_CANYON = new BlockState[]{
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.ORANGE_TERRACOTTA.defaultBlockState(),
            Blocks.RED_TERRACOTTA.defaultBlockState(),
            Blocks.GRANITE.defaultBlockState(),
            Blocks.DRIPSTONE_BLOCK.defaultBlockState()
    };
    private static final BlockState[] DEBRIS_GLACIAL = new BlockState[]{
            Blocks.DIORITE.defaultBlockState(),
            Blocks.PACKED_ICE.defaultBlockState(),
            Blocks.CALCITE.defaultBlockState(),
            Blocks.STONE.defaultBlockState(),
            Blocks.TUFF.defaultBlockState()
    };
    private static final BlockState[] DEBRIS_WILD = new BlockState[]{
            Blocks.STONE.defaultBlockState(),
            Blocks.GRANITE.defaultBlockState(),
            Blocks.ANDESITE.defaultBlockState(),
            Blocks.BASALT.defaultBlockState(),
            Blocks.CALCITE.defaultBlockState(),
            Blocks.AMETHYST_BLOCK.defaultBlockState(),
            Blocks.TUFF.defaultBlockState()
    };
    private static final BlockState[] DEBRIS_VOID_SHARDS = new BlockState[]{
            Blocks.OBSIDIAN.defaultBlockState(),
            Blocks.BLACKSTONE.defaultBlockState(),
            Blocks.DEEPSLATE.defaultBlockState(),
            Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
            Blocks.TUFF.defaultBlockState()
    };

    private static BlockState[] paletteForTheme(int theme) {
        return switch (Math.floorMod(theme, AuthorCalligraphySpell.MOUNTAIN_THEME_COUNT)) {
            case AuthorCalligraphySpell.THEME_VOLCANIC_OBSIDIAN -> DEBRIS_VOLCANIC;
            case AuthorCalligraphySpell.THEME_AMETHYST_GEODE -> DEBRIS_AMETHYST;
            case AuthorCalligraphySpell.THEME_CANYON_MESA -> DEBRIS_CANYON;
            case AuthorCalligraphySpell.THEME_GLACIAL_FJORD -> DEBRIS_GLACIAL;
            case AuthorCalligraphySpell.THEME_WILD_RANDOM_CRAG -> DEBRIS_WILD;
            default -> DEBRIS_ALPINE;
        };
    }

    private static final class ActiveWritingVfx {
        final UUID casterUuid;
        final AuthorCalligraphySpell spell;
        final int targetEntityId;
        final Vec3 origin;
        final Vec3 rightVec;
        final Vec3 upVec;
        final Vec3 forwardVec;
        final long startMs;
        final long writeDurationMs;
        final long surgeDurationMs = 860L;
        long lastDropletSpawnMs = 0L;

        ActiveWritingVfx(UUID casterUuid, AuthorCalligraphySpell spell, int targetEntityId,
                         Vec3 origin, Vec3 lookVec, int durationTicks) {
            this.casterUuid = casterUuid;
            this.spell = spell;
            this.targetEntityId = targetEntityId;
            this.origin = origin;
            Vec3 fwd = lookVec.lengthSqr() > 1e-4 ? lookVec.normalize() : new Vec3(0, 0, 1);
            Vec3 r = fwd.cross(new Vec3(0, 1, 0));
            if (r.lengthSqr() < 1e-4) {
                r = new Vec3(1, 0, 0);
            }
            this.forwardVec = fwd;
            this.rightVec = r.normalize();
            this.upVec = this.rightVec.cross(fwd).normalize();
            this.startMs = System.currentTimeMillis();
            this.writeDurationMs = Math.max(300L, durationTicks * 50L);
        }

        boolean isExpired(long now) {
            return now - startMs > (writeDurationMs + surgeDurationMs);
        }
    }

    private static final class InkDroplet {
        final Vec3 basePos;
        final Vec3 vel;
        final long startMs;
        final long lifeMs;
        final float size;
        final int r, g, b;

        InkDroplet(Vec3 basePos, Vec3 vel, long lifeMs, float size, int r, int g, int b) {
            this.basePos = basePos;
            this.vel = vel;
            this.startMs = System.currentTimeMillis();
            this.lifeMs = lifeMs;
            this.size = size;
            this.r = r;
            this.g = g;
            this.b = b;
        }

        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private static final class ActiveBanishRiftVfx {
        final int targetEntityId;
        final double x, y, z;
        final long startMs;
        final long durationMs;
        final long seed;
        final int biomeStyle;

        ActiveBanishRiftVfx(int targetEntityId, double x, double y, double z,
                            int durationTicks, long seed, int biomeStyle) {
            this.targetEntityId = targetEntityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.startMs = System.currentTimeMillis();
            this.durationMs = Math.max(500L, durationTicks * 50L + 180L);
            this.seed = seed;
            this.biomeStyle = biomeStyle;
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final class ActiveBanishImplodeVfx {
        final double x, y, z;
        final long startMs;
        final long durationMs = 1200L;

        ActiveBanishImplodeVfx(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.startMs = System.currentTimeMillis();
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final class ActiveFallingMountainVfx {
        final double impactX, impactY, impactZ;
        final double startY;
        final long startMs;
        final long durationMs;
        final long seed;
        final int biomeStyle;
        VertexBuffer vbo;
        boolean vboAttempted = false;

        ActiveFallingMountainVfx(double impactX, double impactY, double impactZ, double startY,
                                 int durationTicks, long seed, int biomeStyle) {
            this.impactX = impactX;
            this.impactY = impactY;
            this.impactZ = impactZ;
            this.startY = startY;
            this.startMs = System.currentTimeMillis();
            this.durationMs = Math.max(350L, durationTicks * 50L);
            this.seed = seed;
            this.biomeStyle = biomeStyle;
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs + 160L;
        }

        void closeVbo() {
            if (vbo != null) {
                vbo.close();
                vbo = null;
            }
        }
    }

    private static final class DebrisBoulder {
        final Vec3 origin;
        final Vec3 vel;
        final float size;
        final float rotSpeed;
        final long startMs;
        final long lifeMs;
        final BlockState blockState;

        DebrisBoulder(Vec3 origin, Vec3 vel, float size, float rotSpeed, long startMs, long lifeMs, BlockState blockState) {
            this.origin = origin;
            this.vel = vel;
            this.size = size;
            this.rotSpeed = rotSpeed;
            this.startMs = startMs;
            this.lifeMs = lifeMs;
            this.blockState = blockState;
        }

        boolean isExpired(long now) {
            return now - startMs > lifeMs;
        }
    }

    private static final class ActiveImpactRingVfx {
        final double x, y, z;
        final long startMs;
        final long durationMs = 2600L;
        final int biomeStyle;

        ActiveImpactRingVfx(double x, double y, double z, int biomeStyle) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.startMs = System.currentTimeMillis();
            this.biomeStyle = biomeStyle;
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final class CameraShakeEvent {
        final double x, y, z;
        final float strength;
        final long startMs;
        final long durationMs;

        CameraShakeEvent(double x, double y, double z, float strength, long durationMs) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.strength = strength;
            this.startMs = System.currentTimeMillis();
            this.durationMs = durationMs;
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final class ScreenFlashEvent {
        final double x, y, z;
        final int rgb;
        final float maxAlpha;
        final long startMs;
        final long durationMs;

        ScreenFlashEvent(double x, double y, double z, int rgb, float maxAlpha, long durationMs) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.rgb = rgb;
            this.maxAlpha = maxAlpha;
            this.startMs = System.currentTimeMillis();
            this.durationMs = durationMs;
        }

        boolean isExpired(long now) {
            return now - startMs > durationMs;
        }
    }

    private static final List<ActiveWritingVfx> WRITINGS = new CopyOnWriteArrayList<>();
    private static final List<InkDroplet> INK_DROPLETS = new CopyOnWriteArrayList<>();
    private static final List<ActiveBanishRiftVfx> RIFTS = new CopyOnWriteArrayList<>();
    private static final List<ActiveBanishImplodeVfx> IMPLOSIONS = new CopyOnWriteArrayList<>();
    private static final List<ActiveFallingMountainVfx> MOUNTAINS = new CopyOnWriteArrayList<>();
    private static final List<ActiveImpactRingVfx> IMPACT_RINGS = new CopyOnWriteArrayList<>();
    private static final List<DebrisBoulder> DEBRIS_BOULDERS = new CopyOnWriteArrayList<>();
    private static final List<CameraShakeEvent> SHAKES = new CopyOnWriteArrayList<>();
    private static final List<ScreenFlashEvent> FLASHES = new CopyOnWriteArrayList<>();

    private AuthorCalligraphyRenderer() {
    }

    public static void handlePacket(AuthorCalligraphyVfxPacket msg) {
        switch (msg.phase()) {
            case AuthorCalligraphyVfxPacket.PHASE_WRITING -> {
                WRITINGS.removeIf(w -> w.casterUuid.equals(msg.casterUuid()));
                WRITINGS.add(new ActiveWritingVfx(
                        msg.casterUuid(),
                        AuthorCalligraphySpell.byOrdinal(msg.spellOrdinal()),
                        msg.targetEntityId(),
                        new Vec3(msg.x(), msg.y(), msg.z()),
                        new Vec3(msg.lookX(), msg.lookY(), msg.lookZ()),
                        msg.durationTicks()
                ));
            }
            case AuthorCalligraphyVfxPacket.PHASE_BANISH_RIFT -> RIFTS.add(new ActiveBanishRiftVfx(
                    msg.targetEntityId(), msg.x(), msg.y(), msg.z(),
                    msg.durationTicks(), msg.seed(), Math.round(msg.lookX())));
            case AuthorCalligraphyVfxPacket.PHASE_BANISH_IMPLODE -> {
                if (msg.targetEntityId() >= 0) {
                    RIFTS.removeIf(r -> r.targetEntityId == msg.targetEntityId());
                }
                IMPLOSIONS.add(new ActiveBanishImplodeVfx(msg.x(), msg.y(), msg.z()));
                SHAKES.add(new CameraShakeEvent(msg.x(), msg.y(), msg.z(), 4.4f, 900L));
                FLASHES.add(new ScreenFlashEvent(msg.x(), msg.y(), msg.z(), 0xFFFFFF, 0.34f, 180L));
            }
            case AuthorCalligraphyVfxPacket.PHASE_FALLING_MOUNTAIN -> MOUNTAINS.add(new ActiveFallingMountainVfx(
                    msg.x(), msg.lookY(), msg.z(), msg.y(),
                    msg.durationTicks(), msg.seed(), Math.round(msg.lookX())));
            case AuthorCalligraphyVfxPacket.PHASE_MOUNTAIN_IMPACT -> {
                int biomeStyle = Math.round(msg.lookX());
                IMPACT_RINGS.add(new ActiveImpactRingVfx(msg.x(), msg.y(), msg.z(), biomeStyle));
                SHAKES.add(new CameraShakeEvent(msg.x(), msg.y(), msg.z(), 5.2f, 1250L));
                FLASHES.add(new ScreenFlashEvent(msg.x(), msg.y(), msg.z(), 0xEDE4D0, 0.32f, 350L));
                spawnMountainDebris(msg.x(), msg.y(), msg.z(), msg.seed(), biomeStyle);
            }
            default -> {
            }
        }
    }

    private static void spawnMountainDebris(double cx, double cy, double cz, long seed, int biomeStyle) {
        SplittableRandom rng = new SplittableRandom(seed ^ 0xA5A5A5A5A5A5L);
        long now = System.currentTimeMillis();
        BlockState[] palette = paletteForTheme(biomeStyle);
        for (int i = 0; i < 56; i++) {
            double ang = (i / 56.0) * Math.PI * 2.0 + (rng.nextDouble() - 0.5) * 0.25;
            double rad = 16.0 + rng.nextDouble() * 8.0;
            double speed = 11.0 + rng.nextDouble() * 15.0;
            double vy = 9.5 + rng.nextDouble() * 12.0;
            Vec3 origin = new Vec3(cx + Math.cos(ang) * rad, cy + 0.85, cz + Math.sin(ang) * rad);
            Vec3 vel = new Vec3(Math.cos(ang) * speed, vy, Math.sin(ang) * speed);
            DEBRIS_BOULDERS.add(new DebrisBoulder(
                    origin, vel,
                    0.55f + (float) rng.nextDouble() * 0.65f,
                    (float) (rng.nextDouble() - 0.5) * 520.0f,
                    now,
                    1600L + rng.nextLong(700L),
                    palette[rng.nextInt(palette.length)]
            ));
        }
    }

    /**
     * Called by LivingEntityRendererMixin.scale() to stretch & shrink targets devoured by a black-hole rift.
     * Returns true when a banish transform was applied so incompatible squash transforms can skip.
     */
    public static boolean applyBanishSpaghettifyTransform(LivingEntity living, PoseStack poseStack) {
        if (living == null || RIFTS.isEmpty()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return false;
        }
        int id = living.getId();
        long now = System.currentTimeMillis();
        for (ActiveBanishRiftVfx rift : RIFTS) {
            if (rift.targetEntityId == id) {
                if (living.distanceToSqr(rift.x, rift.y, rift.z) > 28.0 * 28.0) {
                    return false;
                }
                float p = Mth.clamp((now - rift.startMs) / (float) rift.durationMs, 0.0f, 1.0f);
                if (p <= 0.0f) {
                    return false;
                }
                float shrink = Mth.clamp(1.0f - p * 0.92f, 0.08f, 1.0f);
                float xz = Mth.clamp(shrink * (1.0f - p * 0.42f), 0.06f, 1.0f);
                float yStretch = Mth.clamp(shrink * (1.0f + p * 1.45f), 0.08f, 2.2f);
                poseStack.mulPose(Axis.YP.rotationDegrees(p * 1180.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(p * 18.0f) * 14.0f * p));
                poseStack.scale(xz, yStretch, xz);
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearAllClientVfx();
    }

    @SubscribeEvent
    public static void onClientLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide()) {
            clearAllClientVfx();
        }
    }

    private static void clearAllClientVfx() {
        WRITINGS.clear();
        INK_DROPLETS.clear();
        RIFTS.clear();
        IMPLOSIONS.clear();
        List<ActiveFallingMountainVfx> toClose = new ArrayList<>(MOUNTAINS);
        MOUNTAINS.clear();
        if (!toClose.isEmpty()) {
            RenderSystem.recordRenderCall(() -> {
                for (ActiveFallingMountainVfx m : toClose) {
                    m.closeVbo();
                }
            });
        }
        IMPACT_RINGS.clear();
        DEBRIS_BOULDERS.clear();
        SHAKES.clear();
        FLASHES.clear();
    }

    // ---------- 0. Natural Solar-Eclipse Sky Grading, Brief Flash & Seismic Camera Shake ----------

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (DesktopWalkController.isActive() || (RIFTS.isEmpty() && MOUNTAINS.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 pPos = mc.player.position();
        float riftBlend = 0.0f;
        for (ActiveBanishRiftVfx rift : RIFTS) {
            double dist = pPos.distanceTo(new Vec3(rift.x, rift.y, rift.z));
            if (dist < 96.0) {
                float p = Mth.clamp((now - rift.startMs) / (float) rift.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.16f, p) * smoothstep(1.0f, 0.90f, p);
                float dFade = (float) Mth.clamp(1.0 - dist / 96.0, 0.0, 1.0);
                riftBlend = Math.max(riftBlend, 0.72f * env * dFade);
            }
        }
        float mountBlend = 0.0f;
        for (ActiveFallingMountainVfx m : MOUNTAINS) {
            double dist = pPos.distanceTo(new Vec3(m.impactX, m.impactY, m.impactZ));
            if (dist < 96.0) {
                float p = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.15f, p);
                float dFade = (float) Mth.clamp(1.0 - dist / 96.0, 0.0, 1.0);
                mountBlend = Math.max(mountBlend, 0.48f * env * dFade);
            }
        }
        if (riftBlend > 0.01f) {
            event.setRed(Mth.lerp(riftBlend, event.getRed(), 0.04f));
            event.setGreen(Mth.lerp(riftBlend, event.getGreen(), 0.045f));
            event.setBlue(Mth.lerp(riftBlend, event.getBlue(), 0.065f));
        } else if (mountBlend > 0.01f) {
            event.setRed(Mth.lerp(mountBlend, event.getRed(), 0.28f));
            event.setGreen(Mth.lerp(mountBlend, event.getGreen(), 0.27f));
            event.setBlue(Mth.lerp(mountBlend, event.getBlue(), 0.26f));
        }
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())
                || DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        long now = System.currentTimeMillis();
        FLASHES.removeIf(f -> f.isExpired(now));
        if (RIFTS.isEmpty() && FLASHES.isEmpty()) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        Vec3 pPos = mc.player.position();

        float eclipse = 0.0f;
        for (ActiveBanishRiftVfx r : RIFTS) {
            double dist = pPos.distanceTo(new Vec3(r.x, r.y, r.z));
            if (dist < 96.0) {
                float p = Mth.clamp((now - r.startMs) / (float) r.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.18f, p) * smoothstep(1.0f, 0.92f, p);
                eclipse = Math.max(eclipse, env * (float) Mth.clamp(1.0 - dist / 96.0, 0.0, 1.0));
            }
        }
        if (eclipse > 0.02f) {
            int band = 28;
            int a = Math.round(125 * eclipse) << 24;
            int col = a | 0x06070B;
            g.fillGradient(0, 0, sw, band, col, 0x00000000);
            g.fillGradient(0, sh - band, sw, sh, 0x00000000, col);
        }

        for (ScreenFlashEvent f : FLASHES) {
            double dist = pPos.distanceTo(new Vec3(f.x, f.y, f.z));
            if (dist > 96.0) {
                continue;
            }
            float t = Mth.clamp((now - f.startMs) / (float) f.durationMs, 0.0f, 1.0f);
            float dFade = (float) Mth.clamp(1.0 - dist / 96.0, 0.0, 1.0);
            float alpha = f.maxAlpha * (1.0f - t) * (1.0f - t) * dFade;
            if (alpha > 0.01f) {
                int argb = (Math.round(alpha * 255.0f) << 24) | (f.rgb & 0xFFFFFF);
                g.fill(0, 0, sw, sh, argb);
            }
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (SHAKES.isEmpty() || DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        SHAKES.removeIf(s -> s.isExpired(now));
        if (SHAKES.isEmpty()) {
            return;
        }

        Vec3 pPos = mc.player.position();
        float totalAmp = 0.0f;
        for (CameraShakeEvent s : SHAKES) {
            double dist = pPos.distanceTo(new Vec3(s.x, s.y, s.z));
            if (dist > 96.0) {
                continue;
            }
            float t = Mth.clamp((now - s.startMs) / (float) s.durationMs, 0.0f, 1.0f);
            float decay = (1.0f - t) * (1.0f - t);
            float distFade = (float) Mth.clamp(1.0 - dist / 96.0, 0.0, 1.0);
            totalAmp += s.strength * decay * distFade;
        }
        if (totalAmp <= 0.005f) {
            return;
        }
        float time = (now % 10000L) * 0.055f;
        float pitchOff = Mth.sin(time * 1.9f) * totalAmp * 0.85f;
        float yawOff = Mth.cos(time * 2.3f) * totalAmp * 0.95f;
        float rollOff = Mth.sin(time * 2.9f + 1.1f) * totalAmp * 1.15f;
        event.setPitch(event.getPitch() + pitchOff);
        event.setYaw(event.getYaw() + yawOff);
        event.setRoll(event.getRoll() + rollOff);
    }

    // ---------- 1. Non-Blocking Lower-Right First-Person Brush Choreography ----------

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (DesktopWalkController.isActive()) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof AuthorBrushItem)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        ActiveWritingVfx active = null;
        UUID myId = mc.player.getUUID();
        for (ActiveWritingVfx w : WRITINGS) {
            if (w.casterUuid.equals(myId) && (now - w.startMs) <= w.writeDurationMs) {
                active = w;
                break;
            }
        }
        if (active == null) {
            return;
        }

        float p = Mth.clamp((now - active.startMs) / (float) active.writeDurationMs, 0.0f, 1.0f);
        float env = smoothstep(0.0f, 0.14f, p) * smoothstep(1.0f, 0.86f, p);
        AuthorCalligraphySpell.StrokeSample sample = active.spell.sampleAt(p);

        PoseStack pose = event.getPoseStack();
        float sideSign = event.getHand() == InteractionHand.MAIN_HAND ? 1.0f : -1.0f;
        float tx = (0.04f * sideSign + sample.x() * 0.13f) * env;
        float ty = (-0.05f + sample.y() * 0.12f + (sample.penDown() ? -0.015f : 0.04f)) * env;
        float tz = (-0.11f - (sample.penDown() ? 0.045f : 0.0f)) * env;

        pose.translate(tx, ty, tz);
        pose.mulPose(Axis.XP.rotationDegrees((-18.0f + sample.dy() * 12.0f) * env));
        pose.mulPose(Axis.YP.rotationDegrees((-sample.dx() * 14.0f) * env));
        pose.mulPose(Axis.ZP.rotationDegrees((sideSign * 10.0f - sample.x() * 14.0f) * env));

        if (sample.penDown()) {
            pose.pushPose();
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            try {
                pose.translate(sideSign * 0.34f, -0.01f, -0.50f);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());

                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                Matrix4f mat = pose.last().pose();
                float s = 0.065f * env;
                int a = Math.round(180 * env);
                bb.vertex(mat, -s, -s, 0f).color(245, 220, 175, a).uv(0f, 0f).endVertex();
                bb.vertex(mat, s, -s, 0f).color(245, 220, 175, a).uv(1f, 0f).endVertex();
                bb.vertex(mat, s, s, 0f).color(245, 220, 175, a).uv(1f, 1f).endVertex();
                bb.vertex(mat, -s, s, 0f).color(245, 220, 175, a).uv(0f, 1f).endVertex();
                BufferUploader.drawWithShader(bb.end());
            } finally {
                if (bb.building()) {
                    bb.discard();
                }
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                pose.popPose();
            }
        }
    }

    // ---------- 2. World-Space Rendering Entry ----------

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        WRITINGS.removeIf(w -> w.isExpired(now));
        INK_DROPLETS.removeIf(d -> d.isExpired(now));
        RIFTS.removeIf(r -> r.isExpired(now));
        IMPLOSIONS.removeIf(im -> im.isExpired(now));
        MOUNTAINS.removeIf(m -> {
            if (m.isExpired(now)) {
                m.closeVbo();
                return true;
            }
            return false;
        });
        IMPACT_RINGS.removeIf(r -> r.isExpired(now));
        DEBRIS_BOULDERS.removeIf(b -> b.isExpired(now));
        FLASHES.removeIf(f -> f.isExpired(now));

        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            if (!MOUNTAINS.isEmpty() || !DEBRIS_BOULDERS.isEmpty() || !RIFTS.isEmpty()) {
                renderSolidWorldDebrisAndMountain(mc, event, now);
            }
            return;
        }

        if (stage != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        if (WRITINGS.isEmpty() && INK_DROPLETS.isEmpty() && RIFTS.isEmpty()
                && IMPLOSIONS.isEmpty() && MOUNTAINS.isEmpty() && IMPACT_RINGS.isEmpty()) {
            return;
        }

        CalligraphyVfxTextures.ensureInitialized();
        Vec3 camPos = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        try {
            if (!RIFTS.isEmpty()) {
                renderBanishRifts(mc, event, pose, camPos, now);
            }
            if (!IMPLOSIONS.isEmpty()) {
                renderBanishImplosions(event, pose, camPos, now);
            }
            if (!MOUNTAINS.isEmpty() || !IMPACT_RINGS.isEmpty()) {
                renderMountainAtmosphereAndImpact(event, pose, camPos, now);
            }
            if (!WRITINGS.isEmpty() || !INK_DROPLETS.isEmpty()) {
                renderMidAirCalligraphy(mc, event, pose, camPos, now);
            }
        } finally {
            BufferBuilder tbb = Tesselator.getInstance().getBuilder();
            if (tbb.building()) {
                tbb.discard();
            }
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    // ---------- 1-Draw-Call Static VBO Falling Mountain + Real Biome-Matched Debris ----------

    private static void renderSolidWorldDebrisAndMountain(Minecraft mc, RenderLevelStageEvent event, long now) {
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        // 1. 46x42x46 Natural Falling Mountain drawn in 1 static GPU VertexBuffer draw call per mountain
        if (!MOUNTAINS.isEmpty()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
            RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);

            for (ActiveFallingMountainVfx m : MOUNTAINS) {
                if (!m.vboAttempted) {
                    m.vboAttempted = true;
                    m.vbo = buildMountainVbo(mc, m);
                }
                if (m.vbo == null) {
                    continue;
                }
                float t = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
                float eased = 0.08f * t + 0.92f * t * t * t;
                double curBaseY = Mth.lerp(eased, m.startY, m.impactY);

                pose.pushPose();
                try {
                    pose.translate((m.impactX - 0.5) - cam.x, curBaseY - cam.y, (m.impactZ - 0.5) - cam.z);
                    m.vbo.bind();
                    m.vbo.drawWithShader(pose.last().pose(), event.getProjectionMatrix(), GameRenderer.getPositionColorTexShader());
                    VertexBuffer.unbind();
                } finally {
                    pose.popPose();
                }
            }
        }

        // 2. Real biome-matched orbiting mountain boulders, black-hole tornado blocks & impact debris
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        var dispatcher = mc.getBlockRenderer();
        boolean drewBlocks = false;

        for (ActiveFallingMountainVfx m : MOUNTAINS) {
            float t = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
            float eased = 0.08f * t + 0.92f * t * t * t;
            double curBaseY = Mth.lerp(eased, m.startY, m.impactY);
            BlockPos lightSample = BlockPos.containing(m.impactX,
                    Math.min(mc.level.getMaxBuildHeight() - 2, curBaseY + 12), m.impactZ);
            int packedLight = Math.max(LevelRenderer.getLightColor(mc.level, lightSample), LightTexture.pack(10, 14));
            BlockState[] palette = paletteForTheme(m.biomeStyle);
            float spin = (now % 60000L) * 0.20f;

            for (int b = 0; b < 32; b++) {
                float ang = (b / 32.0f) * Mth.TWO_PI + t * 4.5f * ((b % 2 == 0) ? 1.0f : -0.75f);
                float rad = 21.0f + (b % 5) * 1.45f;
                float by = 2.0f + (b % 8) * 4.2f;
                float sc = 0.65f + (b % 4) * 0.18f;
                pose.pushPose();
                try {
                    pose.translate((m.impactX + Math.cos(ang) * rad) - cam.x,
                            (curBaseY + by) - cam.y,
                            (m.impactZ + Math.sin(ang) * rad) - cam.z);
                    pose.mulPose(Axis.YP.rotationDegrees(spin * 2.1f + b * 41.0f));
                    pose.mulPose(Axis.XP.rotationDegrees(spin * 1.6f + b * 23.0f));
                    pose.scale(sc, sc, sc);
                    pose.translate(-0.5f, -0.5f, -0.5f);
                    dispatcher.renderSingleBlock(palette[b % palette.length], pose, buf, packedLight, OverlayTexture.NO_OVERLAY);
                    drewBlocks = true;
                } finally {
                    pose.popPose();
                }
            }
        }

        // 2b. Native GPU RenderType.endGateway() starfield spatial tear, faceted singularity & space shards
        if (!RIFTS.isEmpty()) {
            VertexConsumer portalVc = buf.getBuffer(RenderType.endGateway());
            float timeSec = (now % 60000L) * 0.001f;
            float spinDeg = (now % 60000L) * 0.09f;
            for (ActiveBanishRiftVfx rift : RIFTS) {
                float p = Mth.clamp((now - rift.startMs) / (float) rift.durationMs, 0.0f, 1.0f);
                float openCurve = smoothstep(0.0f, 0.14f, p);
                float collapseCurve = p < 0.86f ? 1.0f : smoothstep(1.0f, 0.86f, p);
                float s = openCurve * (0.12f + 0.88f * collapseCurve);
                if (s <= 0.005f) {
                    continue;
                }
                float yawDeg = fissureYawDeg(cam, rift.x, rift.z);

                pose.pushPose();
                try {
                    pose.translate(rift.x - cam.x, rift.y - cam.y, rift.z - cam.z);

                    // Vertical jagged dimensional tear (Y-billboarded around vertical axis)
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
                    emitEndGatewayFissure(portalVc, pose.last().pose(), 22.0f * s, 2.55f * s, timeSec, rift.seed);
                    pose.popPose();

                    // Central 3D faceted singularity polyhedron
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(spinDeg * 0.85f));
                    pose.mulPose(Axis.XP.rotationDegrees(spinDeg * 0.55f));
                    emitEndGatewayPolyCore(portalVc, pose.last().pose(), 2.55f * s);
                    pose.popPose();

                    // 28 floating 3D shattered space-time mirror shards
                    emitEndGatewayShards(portalVc, pose, rift.seed, s, p, timeSec);
                } finally {
                    pose.popPose();
                }
            }
            buf.endBatch(RenderType.endGateway());
        }

        for (ActiveBanishRiftVfx rift : RIFTS) {
            float p = Mth.clamp((now - rift.startMs) / (float) rift.durationMs, 0.0f, 1.0f);
            float spin = (now % 60000L) * 0.24f;
            BlockPos lightSample = BlockPos.containing(rift.x, rift.y, rift.z);
            int packedLight = Math.max(LevelRenderer.getLightColor(mc.level, lightSample), LightTexture.pack(10, 13));

            for (int s = 0; s < 32; s++) {
                float phaseOffset = (s / 32.0f) * Mth.TWO_PI;
                float cycle = (p * 1.65f + (s % 8) / 8.0f) % 1.0f;
                float orbitAng = phaseOffset + cycle * 9.5f;
                float rDist = Mth.lerp(cycle, 21.0f, 3.8f);
                float yOff = Mth.lerp(cycle, -13.5f, 1.0f * Mth.sin(orbitAng));
                float sc = (0.45f + (s % 4) * 0.14f) * (1.0f - cycle * 0.52f);
                pose.pushPose();
                try {
                    pose.translate((rift.x + Math.cos(orbitAng) * rDist) - cam.x,
                            (rift.y + yOff) - cam.y,
                            (rift.z + Math.sin(orbitAng) * rDist) - cam.z);
                    pose.mulPose(Axis.YP.rotationDegrees(spin * 2.5f + s * 37.0f));
                    pose.mulPose(Axis.XP.rotationDegrees(spin * 1.9f + s * 29.0f));
                    pose.scale(sc, sc, sc);
                    pose.translate(-0.5f, -0.5f, -0.5f);
                    dispatcher.renderSingleBlock(DEBRIS_VOID_SHARDS[s % DEBRIS_VOID_SHARDS.length],
                            pose, buf, packedLight, OverlayTexture.NO_OVERLAY);
                    drewBlocks = true;
                } finally {
                    pose.popPose();
                }
            }
        }

        for (DebrisBoulder b : DEBRIS_BOULDERS) {
            float elapsedSec = (now - b.startMs) / 1000.0f;
            float lifeFrac = Mth.clamp((now - b.startMs) / (float) b.lifeMs, 0.0f, 1.0f);
            double px = b.origin.x + b.vel.x * elapsedSec;
            double py = b.origin.y + b.vel.y * elapsedSec - 13.5 * elapsedSec * elapsedSec;
            if (py < b.origin.y - 0.15) {
                py = b.origin.y - 0.15;
            }
            double pz = b.origin.z + b.vel.z * elapsedSec;
            float sc = b.size * (1.0f - smoothstep(0.72f, 1.0f, lifeFrac) * 0.65f);
            BlockPos bp = BlockPos.containing(px, py, pz);
            int packedLight = Math.max(LevelRenderer.getLightColor(mc.level, bp), LightTexture.pack(9, 13));

            pose.pushPose();
            try {
                pose.translate(px - cam.x, py - cam.y, pz - cam.z);
                pose.mulPose(Axis.YP.rotationDegrees(b.rotSpeed * elapsedSec));
                pose.mulPose(Axis.XP.rotationDegrees(b.rotSpeed * 0.7f * elapsedSec));
                pose.scale(sc, sc, sc);
                pose.translate(-0.5f, -0.5f, -0.5f);
                dispatcher.renderSingleBlock(b.blockState, pose, buf, packedLight, OverlayTexture.NO_OVERLAY);
                drewBlocks = true;
            } finally {
                pose.popPose();
            }
        }

        if (drewBlocks) {
            buf.endBatch();
        }
    }

    /**
     * Reusable off-heap BufferBuilder for static mountain VBO baking to avoid leaking 6 MiB native memory per cast.
     */
    private static final BufferBuilder MOUNTAIN_VBO_BUILDER = new BufferBuilder(1 << 20);

    /**
     * Bakes all exterior faces of the 46x42x46 mountain into a static GPU VertexBuffer
     * using Minecraft's live BLOCK_ATLAS sprites, directional face shading, and biome tint.
     */
    private static VertexBuffer buildMountainVbo(Minecraft mc, ActiveFallingMountainVfx m) {
        List<AuthorCalligraphySpell.MountainBlockSpec> specs =
                AuthorCalligraphySpell.buildMountainLayout(m.seed, m.biomeStyle);
        if (specs.isEmpty()) {
            return null;
        }

        final int radius = 23;
        final int pad = 1;
        final int occSpan = 49;
        final int occY = 45;
        boolean[][][] occ = new boolean[occSpan][occY][occSpan];
        for (AuthorCalligraphySpell.MountainBlockSpec spec : specs) {
            int ox = spec.dx() + radius + pad;
            int oy = spec.dy();
            int oz = spec.dz() + radius + pad;
            if (ox >= 0 && ox < occSpan && oy >= 0 && oy < occY && oz >= 0 && oz < occSpan) {
                occ[ox][oy][oz] = true;
            }
        }

        // Resolve biome tint once for GRASS_BLOCK top & horizontal grass overlays
        BlockPos impactBp = BlockPos.containing(m.impactX, m.impactY, m.impactZ);
        int grassTint = mc.level != null
                ? mc.getBlockColors().getColor(Blocks.GRASS_BLOCK.defaultBlockState(), mc.level, impactBp, 0)
                : -1;
        if (grassTint == -1 || grassTint == 0) {
            grassTint = 0x79C05A;
        }

        // Cache TextureAtlasSprite & tint for every (MountainMaterial, Direction) pair (+ GRASS_TOP overlay)
        AuthorCalligraphySpell.MountainMaterial[] mats = AuthorCalligraphySpell.MountainMaterial.values();
        Direction[] dirs = Direction.values();
        TextureAtlasSprite[][] spriteCache = new TextureAtlasSprite[mats.length][dirs.length];
        int[][] tintCache = new int[mats.length][dirs.length];
        TextureAtlasSprite[][] overlaySpriteCache = new TextureAtlasSprite[mats.length][dirs.length];
        int[][] overlayTintCache = new int[mats.length][dirs.length];
        RandomSource rand = RandomSource.create(42L);

        for (AuthorCalligraphySpell.MountainMaterial mat : mats) {
            BlockState state = mat.toBlockState();
            BakedModel model = mc.getBlockRenderer().getBlockModel(state);
            for (Direction d : dirs) {
                List<BakedQuad> quads = model.getQuads(state, d, rand, ModelData.EMPTY, null);
                if (quads.isEmpty()) {
                    quads = model.getQuads(state, null, rand, ModelData.EMPTY, null);
                }
                if (!quads.isEmpty()) {
                    BakedQuad q = quads.get(0);
                    spriteCache[mat.ordinal()][d.ordinal()] = q.getSprite();
                    tintCache[mat.ordinal()][d.ordinal()] =
                            (q.isTinted() && mat == AuthorCalligraphySpell.MountainMaterial.GRASS_TOP) ? grassTint : -1;
                    if (quads.size() > 1 && mat == AuthorCalligraphySpell.MountainMaterial.GRASS_TOP && d.getAxis().isHorizontal()) {
                        BakedQuad ov = quads.get(1);
                        overlaySpriteCache[mat.ordinal()][d.ordinal()] = ov.getSprite();
                        overlayTintCache[mat.ordinal()][d.ordinal()] = ov.isTinted() ? grassTint : -1;
                    }
                } else {
                    spriteCache[mat.ordinal()][d.ordinal()] = model.getParticleIcon(ModelData.EMPTY);
                    tintCache[mat.ordinal()][d.ordinal()] = -1;
                }
            }
        }

        MOUNTAIN_VBO_BUILDER.clear();
        BufferBuilder.RenderedBuffer rendered = null;
        try {
            MOUNTAIN_VBO_BUILDER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);

            for (AuthorCalligraphySpell.MountainBlockSpec spec : specs) {
                if (!spec.exterior()) {
                    continue;
                }
                int ox = spec.dx() + radius + pad;
                int oy = spec.dy();
                int oz = spec.dz() + radius + pad;
                int matOrd = spec.material().ordinal();
                float x0 = spec.dx();
                float y0 = spec.dy();
                float z0 = spec.dz();
                float x1 = x0 + 1.0f;
                float y1 = y0 + 1.0f;
                float z1 = z0 + 1.0f;

                if (oy + 1 >= occY || !occ[ox][oy + 1][oz]) {
                    emitCulledFaceWithOverlay(MOUNTAIN_VBO_BUILDER, spriteCache[matOrd], tintCache[matOrd],
                            overlaySpriteCache[matOrd], overlayTintCache[matOrd], 1.0f, Direction.UP, x0, y0, z0, x1, y1, z1);
                }
                if (oy == 0 || !occ[ox][oy - 1][oz]) {
                    emitCulledFaceWithOverlay(MOUNTAIN_VBO_BUILDER, spriteCache[matOrd], tintCache[matOrd],
                            overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.55f, Direction.DOWN, x0, y0, z0, x1, y1, z1);
                }
                if (!occ[ox][oy][oz - 1]) {
                    emitCulledFaceWithOverlay(MOUNTAIN_VBO_BUILDER, spriteCache[matOrd], tintCache[matOrd],
                            overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.84f, Direction.NORTH, x0, y0, z0, x1, y1, z1);
                }
                if (!occ[ox][oy][oz + 1]) {
                    emitCulledFaceWithOverlay(MOUNTAIN_VBO_BUILDER, spriteCache[matOrd], tintCache[matOrd],
                            overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.84f, Direction.SOUTH, x0, y0, z0, x1, y1, z1);
                }
                if (!occ[ox - 1][oy][oz]) {
                    emitCulledFaceWithOverlay(MOUNTAIN_VBO_BUILDER, spriteCache[matOrd], tintCache[matOrd],
                            overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.72f, Direction.WEST, x0, y0, z0, x1, y1, z1);
                }
                if (!occ[ox + 1][oy][oz]) {
                    emitCulledFaceWithOverlay(MOUNTAIN_VBO_BUILDER, spriteCache[matOrd], tintCache[matOrd],
                            overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.72f, Direction.EAST, x0, y0, z0, x1, y1, z1);
                }
            }

            rendered = MOUNTAIN_VBO_BUILDER.end();
        } finally {
            if (MOUNTAIN_VBO_BUILDER.building()) {
                MOUNTAIN_VBO_BUILDER.discard();
            }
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
            throw t;
        } finally {
            VertexBuffer.unbind();
        }
        return vb;
    }

    private static void emitCulledFaceWithOverlay(BufferBuilder bb, TextureAtlasSprite[] sprites, int[] tints,
                                                  TextureAtlasSprite[] ovSprites, int[] ovTints, float shade,
                                                  Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        int dOrd = dir.ordinal();
        emitCulledFace(bb, sprites[dOrd], tints[dOrd], shade, dir, x0, y0, z0, x1, y1, z1);
        TextureAtlasSprite ov = ovSprites[dOrd];
        if (ov != null) {
            float eps = 0.002f;
            float ox0 = dir == Direction.WEST ? x0 - eps : x0;
            float ox1 = dir == Direction.EAST ? x1 + eps : x1;
            float oz0 = dir == Direction.NORTH ? z0 - eps : z0;
            float oz1 = dir == Direction.SOUTH ? z1 + eps : z1;
            emitCulledFace(bb, ov, ovTints[dOrd], shade, dir, ox0, y0, oz0, ox1, y1, oz1);
        }
    }

    private static void emitCulledFace(BufferBuilder bb, TextureAtlasSprite sprite, int tint, float shade,
                                       Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        int baseR = tint == -1 ? 255 : (tint >> 16) & 0xFF;
        int baseG = tint == -1 ? 255 : (tint >> 8) & 0xFF;
        int baseB = tint == -1 ? 255 : tint & 0xFF;
        int r = Math.round(baseR * shade);
        int g = Math.round(baseG * shade);
        int b = Math.round(baseB * shade);

        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        switch (dir) {
            case UP -> {
                bb.vertex(x0, y1, z0).color(r, g, b, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y1, z1).color(r, g, b, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y1, z1).color(r, g, b, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y1, z0).color(r, g, b, 255).uv(u1, v0).endVertex();
            }
            case DOWN -> {
                bb.vertex(x0, y0, z1).color(r, g, b, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y0, z0).color(r, g, b, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y0, z0).color(r, g, b, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y0, z1).color(r, g, b, 255).uv(u1, v0).endVertex();
            }
            case NORTH -> {
                bb.vertex(x1, y1, z0).color(r, g, b, 255).uv(u0, v0).endVertex();
                bb.vertex(x1, y0, z0).color(r, g, b, 255).uv(u0, v1).endVertex();
                bb.vertex(x0, y0, z0).color(r, g, b, 255).uv(u1, v1).endVertex();
                bb.vertex(x0, y1, z0).color(r, g, b, 255).uv(u1, v0).endVertex();
            }
            case SOUTH -> {
                bb.vertex(x0, y1, z1).color(r, g, b, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y0, z1).color(r, g, b, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y0, z1).color(r, g, b, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y1, z1).color(r, g, b, 255).uv(u1, v0).endVertex();
            }
            case WEST -> {
                bb.vertex(x0, y1, z0).color(r, g, b, 255).uv(u0, v0).endVertex();
                bb.vertex(x0, y0, z0).color(r, g, b, 255).uv(u0, v1).endVertex();
                bb.vertex(x0, y0, z1).color(r, g, b, 255).uv(u1, v1).endVertex();
                bb.vertex(x0, y1, z1).color(r, g, b, 255).uv(u1, v0).endVertex();
            }
            case EAST -> {
                bb.vertex(x1, y1, z1).color(r, g, b, 255).uv(u0, v0).endVertex();
                bb.vertex(x1, y0, z1).color(r, g, b, 255).uv(u0, v1).endVertex();
                bb.vertex(x1, y0, z0).color(r, g, b, 255).uv(u1, v1).endVertex();
                bb.vertex(x1, y1, z0).color(r, g, b, 255).uv(u1, v0).endVertex();
            }
        }
    }

    // ---------- Unobstructed Floating 3D Sumi-e Ink Calligraphy ----------

    private static void renderMidAirCalligraphy(Minecraft mc, RenderLevelStageEvent event,
                                                PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        Camera cam = event.getCamera();
        Vec3 liveCamFwd = new Vec3(cam.getLookVector()).normalize();
        Vec3 liveCamUp = new Vec3(cam.getUpVector()).normalize();
        Vec3 liveCamRight = liveCamFwd.cross(liveCamUp).normalize();
        UUID localId = mc.player != null ? mc.player.getUUID() : null;

        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
        for (ActiveWritingVfx w : WRITINGS) {
            if (w.targetEntityId >= 0 && mc.level != null) {
                Entity target = mc.level.getEntity(w.targetEntityId);
                if (target != null && target.isAlive()) {
                    long elapsed = now - w.startMs;
                    float fade = elapsed <= w.writeDurationMs ? 1.0f
                            : Mth.clamp(1.0f - (elapsed - w.writeDurationMs) / (float) w.surgeDurationMs, 0.0f, 1.0f);
                    pose.pushPose();
                    try {
                        pose.translate(target.getX() - camPos.x, target.getY() + 0.06 - camPos.y, target.getZ() - camPos.z);
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                        float rad = Math.max(1.2f, target.getBbWidth() * 1.75f);
                        emitGroundTexturedQuad(bb, pose.last().pose(), rad, 235, 200, 145, Math.round(135 * fade));
                        BufferUploader.drawWithShader(bb.end());
                    } finally {
                        pose.popPose();
                    }
                }
            }
        }

        RenderSystem.disableDepthTest();
        try {
            for (ActiveWritingVfx w : WRITINGS) {
                long elapsed = now - w.startMs;
                float writeProg = Mth.clamp(elapsed / (float) w.writeDurationMs, 0.0f, 1.0f);
                boolean isLocalCaster = localId != null && localId.equals(w.casterUuid);

                Vec3 startCenter = isLocalCaster
                        ? camPos.add(liveCamFwd.scale(2.85)).add(liveCamUp.scale(0.32))
                        : w.origin.add(0.0, 0.55, 0.0);
                Vec3 basisR = isLocalCaster ? liveCamRight : w.rightVec;
                Vec3 basisU = isLocalCaster ? liveCamUp : w.upVec;

                float surgeFrac = elapsed <= w.writeDurationMs
                        ? 0.0f
                        : Mth.clamp((elapsed - w.writeDurationMs) / (float) w.surgeDurationMs, 0.0f, 1.0f);

                Vec3 renderCenter = startCenter;
                float alpha = 1.0f;
                float glyphScale = isLocalCaster ? 0.72f : 0.88f;

                if (surgeFrac > 0.0f) {
                    float moveFrac = smoothstep(0.22f, 1.0f, surgeFrac);
                    Vec3 targetWorld = null;
                    if (w.targetEntityId >= 0 && mc.level != null) {
                        Entity te = mc.level.getEntity(w.targetEntityId);
                        if (te != null && !te.isRemoved()) {
                            targetWorld = te.position().add(0.0, te.getBbHeight() * 0.75 + 1.2, 0.0);
                        }
                    }
                    if (targetWorld != null) {
                        renderCenter = startCenter.lerp(targetWorld, moveFrac);
                    } else {
                        renderCenter = startCenter.add((isLocalCaster ? liveCamFwd : w.forwardVec).scale(moveFrac * 3.8));
                    }
                    glyphScale *= (1.0f + 0.08f * smoothstep(0.0f, 0.25f, surgeFrac) - 0.52f * moveFrac);
                    alpha = Mth.clamp(1.0f - smoothstep(0.45f, 1.0f, surgeFrac), 0.0f, 1.0f);
                }

                if (writeProg < 0.99f && now - w.lastDropletSpawnMs >= 36L) {
                    AuthorCalligraphySpell.StrokeSample tip = w.spell.sampleAt(writeProg);
                    if (tip.penDown()) {
                        w.lastDropletSpawnMs = now;
                        Vec3 tipPos = renderCenter.add(basisR.scale(tip.x() * glyphScale))
                                .add(basisU.scale(tip.y() * glyphScale));
                        SplittableRandom rng = new SplittableRandom(now ^ w.startMs);
                        Vec3 dVel = basisR.scale((rng.nextDouble() - 0.5) * 0.5)
                                .add(basisU.scale((rng.nextDouble() - 0.35) * 0.4 - 0.28));
                        INK_DROPLETS.add(new InkDroplet(tipPos, dVel, 460L + rng.nextLong(240L),
                                0.055f + (float) rng.nextDouble() * 0.045f, 22, 18, 26));
                    }
                }

                List<float[][]> strokes = w.spell.strokes();
                pose.pushPose();
                try {
                    pose.translate(renderCenter.x - camPos.x, renderCenter.y - camPos.y, renderCenter.z - camPos.z);
                    Matrix4f mat = pose.last().pose();

                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    float driftPhase = (now % 60000L) * 0.0008f;
                    for (int m = 0; m < 5; m++) {
                        float ma = (m / 5.0f) * Mth.TWO_PI + driftPhase;
                        float mx = Mth.cos(ma) * glyphScale * 0.55f;
                        float my = Mth.sin(ma * 1.2f) * glyphScale * 0.32f;
                        Vec3 cPos = basisR.scale(mx).add(basisU.scale(my));
                        emitPlaneTexturedQuad(bb, mat, cPos, basisR, basisU,
                                glyphScale * 1.15f, ma * 0.4f, 16, 14, 18, Math.round(92 * alpha));
                    }
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getInkStrokeId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    for (int i = 0; i < strokes.size(); i++) {
                        float st = w.spell.strokeStartProgress(i);
                        float en = w.spell.strokeEndProgress(i);
                        if (writeProg < st) break;
                        float localProg = en > st ? Mth.clamp((writeProg - st) / (en - st), 0.0f, 1.0f) : 1.0f;
                        emitTexturedCalligraphicStroke(bb, mat, strokes.get(i), basisR, basisU,
                                glyphScale, localProg, 0.068f, 14, 12, 16, Math.round(245 * alpha));
                    }
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    int rimCol = w.spell.primaryGlowColor();
                    int rr = (rimCol >> 16) & 0xFF;
                    int rg = (rimCol >> 8) & 0xFF;
                    int rb = rimCol & 0xFF;
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    for (int i = 0; i < strokes.size(); i++) {
                        float st = w.spell.strokeStartProgress(i);
                        float en = w.spell.strokeEndProgress(i);
                        if (writeProg < st) break;
                        float localProg = en > st ? Mth.clamp((writeProg - st) / (en - st), 0.0f, 1.0f) : 1.0f;
                        emitTexturedCalligraphicStroke(bb, mat, strokes.get(i), basisR, basisU,
                                glyphScale, localProg, 0.044f, rr, rg, rb, Math.round(78 * alpha));
                    }
                    BufferUploader.drawWithShader(bb.end());

                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    if (writeProg < 0.999f) {
                        AuthorCalligraphySpell.StrokeSample tip = w.spell.sampleAt(writeProg);
                        if (tip.penDown()) {
                            Vec3 tipWorld = basisR.scale(tip.x() * glyphScale).add(basisU.scale(tip.y() * glyphScale));
                            emitPlaneTexturedQuad(bb, mat, tipWorld, basisR, basisU,
                                    0.22f * glyphScale, 0f, 255, 232, 185, Math.round(210 * alpha));
                        }
                    }
                    if (surgeFrac > 0.0f) {
                        float sx = w.spell == AuthorCalligraphySpell.BANISH ? 1.15f : 0.85f;
                        Vec3 sealCenter = basisR.scale(sx * glyphScale).add(basisU.scale(-0.68f * glyphScale));
                        if (surgeFrac < 0.35f) {
                            float flash = 1.0f - (surgeFrac / 0.35f);
                            emitPlaneTexturedQuad(bb, mat, sealCenter, basisR, basisU,
                                    (0.32f + surgeFrac * 1.4f) * glyphScale, 0f, 225, 90, 70, Math.round(160 * flash));
                        }
                    }
                    BufferUploader.drawWithShader(bb.end());

                    if (surgeFrac > 0.0f) {
                        float stampPop = smoothstep(0.0f, 0.16f, surgeFrac);
                        float stampScale = Mth.lerp(stampPop, 1.65f, 1.0f);
                        float sx = w.spell == AuthorCalligraphySpell.BANISH ? 1.15f : 0.85f;
                        Vec3 sealCenter = basisR.scale(sx * glyphScale).add(basisU.scale(-0.68f * glyphScale));
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.setShader(GameRenderer::getPositionColorShader);
                        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                        emitPlaneSquareSeal(bb, mat, sealCenter, basisR, basisU, 0.12f * glyphScale * stampScale,
                                196, 46, 42, Math.round(230 * alpha * stampPop));
                        BufferUploader.drawWithShader(bb.end());
                    }
                } finally {
                    pose.popPose();
                }
            }

            if (!INK_DROPLETS.isEmpty()) {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                Matrix4f idMat = pose.last().pose();
                for (InkDroplet d : INK_DROPLETS) {
                    float t = Mth.clamp((now - d.startMs) / (float) d.lifeMs, 0.0f, 1.0f);
                    Vec3 pos = d.basePos.add(d.vel.scale(t)).add(0.0, -0.35 * t * t, 0.0).subtract(camPos);
                    float sz = d.size * (1.0f + t * 0.45f);
                    int a = Math.round(170 * (1.0f - t));
                    emitPlaneTexturedQuad(bb, idMat, pos, liveCamRight, liveCamUp, sz, t * 1.5f, d.r, d.g, d.b, a);
                }
                BufferUploader.drawWithShader(bb.end());
            }
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    // ---------- High-Contrast Monochrome Spatial Fracture + Crisp 3D Orbital Geometry ----------

    private static final int FISSURE_SLICES = 18;
    private static final int SHARD_COUNT = 28;

    private static float fissureYawDeg(Vec3 camPos, double rx, double rz) {
        return (float) (Math.atan2(camPos.x - rx, camPos.z - rz) * Mth.RAD_TO_DEG);
    }

    private static float fissureHalfWidth(int i, float baseHalfW, float timeSec, long seed) {
        float u = i / (float) FISSURE_SLICES;
        float env = Mth.sin(u * Mth.PI);
        float jagged = 1.0f + 0.34f * Mth.sin(i * 2.5f + timeSec * 1.4f + (seed & 0xF))
                + 0.18f * Mth.cos(i * 4.3f - timeSec * 2.1f);
        return Math.max(0.03f, baseHalfW * env * jagged);
    }

    private static float fissureShiftX(int i, float s, float timeSec) {
        float u = i / (float) FISSURE_SLICES;
        float env = Mth.sin(u * Mth.PI);
        return (0.48f * Mth.sin(u * 7.2f + timeSec * 0.9f) + 0.16f * Mth.cos(i * 2.7f)) * env * Math.max(0.4f, s);
    }

    private static float shardHash(long seed, int index, int channel) {
        long h = seed ^ (index * 0x9E3779B97F4A7C15L) ^ (channel * 0xBF58476D1CE4E5B9L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 27);
        return (h & 0xFFFFL) / 65535.0f;
    }

    private static void emitEndGatewayFissure(VertexConsumer vc, Matrix4f mat, float height, float baseHalfW,
                                              float timeSec, long seed) {
        float yStart = -height * 0.5f;
        for (int i = 0; i < FISSURE_SLICES; i++) {
            float y0 = yStart + (i / (float) FISSURE_SLICES) * height;
            float y1 = yStart + ((i + 1) / (float) FISSURE_SLICES) * height;
            float cx0 = fissureShiftX(i, baseHalfW / 2.55f, timeSec);
            float cx1 = fissureShiftX(i + 1, baseHalfW / 2.55f, timeSec);
            float w0 = fissureHalfWidth(i, baseHalfW, timeSec, seed);
            float w1 = fissureHalfWidth(i + 1, baseHalfW, timeSec, seed);

            vc.vertex(mat, cx0 - w0, y0, 0.0f).endVertex();
            vc.vertex(mat, cx0 + w0, y0, 0.0f).endVertex();
            vc.vertex(mat, cx1 + w1, y1, 0.0f).endVertex();
            vc.vertex(mat, cx1 - w1, y1, 0.0f).endVertex();

            vc.vertex(mat, cx0 + w0, y0, 0.0f).endVertex();
            vc.vertex(mat, cx0 - w0, y0, 0.0f).endVertex();
            vc.vertex(mat, cx1 - w1, y1, 0.0f).endVertex();
            vc.vertex(mat, cx1 + w1, y1, 0.0f).endVertex();
        }
    }

    private static void emitEndGatewayPolyCore(VertexConsumer vc, Matrix4f mat, float radius) {
        int latSegs = 8;
        int lonSegs = 12;
        for (int lat = 0; lat < latSegs; lat++) {
            float t0 = (lat / (float) latSegs) * Mth.PI - Mth.HALF_PI;
            float t1 = ((lat + 1) / (float) latSegs) * Mth.PI - Mth.HALF_PI;
            float ct0 = Mth.cos(t0), st0 = Mth.sin(t0);
            float ct1 = Mth.cos(t1), st1 = Mth.sin(t1);
            for (int lon = 0; lon < lonSegs; lon++) {
                float p0 = (lon / (float) lonSegs) * Mth.TWO_PI;
                float p1 = ((lon + 1) / (float) lonSegs) * Mth.TWO_PI;
                float x00 = ct0 * Mth.cos(p0) * radius, y00 = st0 * radius, z00 = ct0 * Mth.sin(p0) * radius;
                float x10 = ct1 * Mth.cos(p0) * radius, y10 = st1 * radius, z10 = ct1 * Mth.sin(p0) * radius;
                float x11 = ct1 * Mth.cos(p1) * radius, y11 = st1 * radius, z11 = ct1 * Mth.sin(p1) * radius;
                float x01 = ct0 * Mth.cos(p1) * radius, y01 = st0 * radius, z01 = ct0 * Mth.sin(p1) * radius;

                vc.vertex(mat, x00, y00, z00).endVertex();
                vc.vertex(mat, x10, y10, z10).endVertex();
                vc.vertex(mat, x11, y11, z11).endVertex();
                vc.vertex(mat, x01, y01, z01).endVertex();

                vc.vertex(mat, x01, y01, z01).endVertex();
                vc.vertex(mat, x11, y11, z11).endVertex();
                vc.vertex(mat, x10, y10, z10).endVertex();
                vc.vertex(mat, x00, y00, z00).endVertex();
            }
        }
    }

    private static float[][] buildShardCorners(long seed, int idx, float sz) {
        float tipH = sz * (1.05f + shardHash(seed, idx, 10) * 0.65f);
        float botH = sz * (0.65f + shardHash(seed, idx, 11) * 0.45f);
        float leftW = sz * (0.48f + shardHash(seed, idx, 12) * 0.35f);
        float rightW = sz * (0.45f + shardHash(seed, idx, 13) * 0.38f);
        float skewX = (shardHash(seed, idx, 14) - 0.5f) * sz * 0.35f;
        return new float[][]{
                {skewX, tipH},
                {-leftW, (shardHash(seed, idx, 15) - 0.5f) * sz * 0.35f},
                {-skewX * 0.5f, -botH},
                {rightW, (shardHash(seed, idx, 16) - 0.5f) * sz * 0.35f}
        };
    }

    private static void pushShardPose(PoseStack pose, long seed, int idx, float s, float p, float timeSec) {
        float pullIn = 1.0f - 0.38f * p;
        float orbitR = (4.6f + shardHash(seed, idx, 0) * 13.5f) * s * pullIn;
        float orbitY = (shardHash(seed, idx, 1) - 0.5f) * 18.0f * s * pullIn;
        float orbitAng = shardHash(seed, idx, 2) * Mth.TWO_PI
                + timeSec * (0.28f + shardHash(seed, idx, 3) * 0.34f) * ((idx % 2 == 0) ? 1.0f : -1.0f);
        float rotX = shardHash(seed, idx, 4) * 360.0f + timeSec * 18.0f;
        float rotY = shardHash(seed, idx, 5) * 360.0f + timeSec * 26.0f * ((idx % 2 == 0) ? 1.0f : -1.0f);
        float rotZ = shardHash(seed, idx, 6) * 360.0f + timeSec * 14.0f;

        pose.translate(Math.cos(orbitAng) * orbitR, orbitY, Math.sin(orbitAng) * orbitR);
        pose.mulPose(Axis.YP.rotationDegrees(rotY));
        pose.mulPose(Axis.XP.rotationDegrees(rotX));
        pose.mulPose(Axis.ZP.rotationDegrees(rotZ));
    }

    private static void emitEndGatewayShards(VertexConsumer vc, PoseStack pose, long seed, float s, float p, float timeSec) {
        for (int i = 0; i < SHARD_COUNT; i++) {
            float sz = (0.62f + shardHash(seed, i, 7) * 1.08f) * s;
            float[][] c = buildShardCorners(seed, i, sz);
            pose.pushPose();
            pushShardPose(pose, seed, i, s, p, timeSec);
            Matrix4f mat = pose.last().pose();
            vc.vertex(mat, c[0][0], c[0][1], 0f).endVertex();
            vc.vertex(mat, c[1][0], c[1][1], 0f).endVertex();
            vc.vertex(mat, c[2][0], c[2][1], 0f).endVertex();
            vc.vertex(mat, c[3][0], c[3][1], 0f).endVertex();

            vc.vertex(mat, c[3][0], c[3][1], 0f).endVertex();
            vc.vertex(mat, c[2][0], c[2][1], 0f).endVertex();
            vc.vertex(mat, c[1][0], c[1][1], 0f).endVertex();
            vc.vertex(mat, c[0][0], c[0][1], 0f).endVertex();
            pose.popPose();
        }
    }

    private static void renderBanishRifts(Minecraft mc, RenderLevelStageEvent event,
                                          PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        Camera cam = event.getCamera();
        Vec3 camDirNorm = new Vec3(cam.getLookVector()).normalize();
        float timeSec = (now % 60000L) * 0.001f;
        float spinDeg = (now % 60000L) * 0.09f;

        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (ActiveBanishRiftVfx rift : RIFTS) {
            float p = Mth.clamp((now - rift.startMs) / (float) rift.durationMs, 0.0f, 1.0f);
            float openCurve = smoothstep(0.0f, 0.14f, p);
            float collapseCurve = p < 0.86f ? 1.0f : smoothstep(1.0f, 0.86f, p);
            float s = openCurve * (0.12f + 0.88f * collapseCurve);
            float alpha = Mth.clamp(openCurve * smoothstep(1.0f, 0.93f, p), 0.0f, 1.0f);
            if (s <= 0.005f || alpha <= 0.005f) {
                continue;
            }
            float yawDeg = fissureYawDeg(camPos, rift.x, rift.z);

            pose.pushPose();
            try {
                pose.translate(rift.x - camPos.x, rift.y - camPos.y, rift.z - camPos.z);

                // Pass 1: Pitch-black architectural void borders, orbital gyroscope shadow bands & shard frames
                RenderSystem.defaultBlendFunc();
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                // 1a. Outer obsidian void border + lateral space-tear veins around vertical endGateway fissure
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
                Matrix4f fissureMat = pose.last().pose();
                emitFissureEdgeBand(bb, fissureMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.88f, 1.48f, 0.015f, 4, 4, 8, Math.round(238 * alpha));
                emitFissureCrackVeins(bb, fissureMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.015f, 4, 4, 8, Math.round(210 * alpha));
                pose.popPose();

                // 1b. Thin black equatorial shadow frame around central 3D singularity
                pose.pushPose();
                pose.mulPose(cam.rotation());
                pose.translate(0.0f, 0.0f, 0.52f * s);
                emitHorizonRingQuad(bb, pose.last().pose(), 2.60f * s, 3.38f * s, 40,
                        4, 4, 8, Math.round(220 * alpha));
                pose.popPose();

                // 1c. Outer black shadow bezels on all 28 floating starfield mirror shards (front & back faces)
                for (int i = 0; i < SHARD_COUNT; i++) {
                    float sz = (0.62f + shardHash(rift.seed, i, 7) * 1.08f) * s;
                    float[][] c = buildShardCorners(rift.seed, i, sz);
                    pose.pushPose();
                    pushShardPose(pose, rift.seed, i, s, p, timeSec);
                    Matrix4f sm = pose.last().pose();
                    emitShardPerimeterQuads(bb, sm, c, 0.085f * s, 0.015f,
                            4, 4, 8, Math.round(215 * alpha));
                    emitShardPerimeterQuads(bb, sm, c, 0.085f * s, -0.015f,
                            4, 4, 8, Math.round(215 * alpha));
                    pose.popPose();
                }

                // 1d. 3 razor-thin tilted monochrome gyroscope orbital rings (black shadow strips)
                emitMonochromeOrbitalRing(bb, pose, 5.4f * s, 0.22f * s, 72.0f, 12.0f, spinDeg * 1.25f,
                        1, 4, 4, 8, Math.round(220 * alpha));
                emitMonochromeOrbitalRing(bb, pose, 9.2f * s, 0.16f * s, -58.0f, 34.0f, -spinDeg * 0.90f,
                        4, 4, 4, 8, Math.round(190 * alpha));

                // 1e. Pitch-black outer ink sheath of suction filaments
                if (rift.targetEntityId >= 0 && mc.level != null && p < 0.93f) {
                    Entity target = mc.level.getEntity(rift.targetEntityId);
                    if (target != null && !target.isRemoved()) {
                        Vec3 relTarget = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)
                                .subtract(rift.x, rift.y, rift.z);
                        emitMonochromeSuctionFilaments(bb, pose.last().pose(), relTarget, camDirNorm,
                                timeSec * 7.5f, 0.16f, alpha, 6, 18, 5, 5, 10, 225);
                    }
                }
                BufferUploader.drawWithShader(bb.end());

                // Pass 2: Blinding pure-white & cool silver-ice razor edges (Additive blend)
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                // 2a. Razor-sharp blinding white horizon rim + cool ice halo hugging the vertical fissure
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
                Matrix4f rimMat = pose.last().pose();
                emitFissureEdgeBand(bb, rimMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.82f, 1.24f, 0.025f, 175, 215, 255, Math.round(115 * alpha));
                emitFissureEdgeBand(bb, rimMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.91f, 1.07f, 0.032f, 255, 255, 255, Math.round(248 * alpha));
                pose.popPose();

                // 2b. Crisp pure-white equatorial rim around central 3D singularity
                pose.pushPose();
                pose.mulPose(cam.rotation());
                pose.translate(0.0f, 0.0f, 0.56f * s);
                emitHorizonRingQuad(bb, pose.last().pose(), 2.66f * s, 2.88f * s, 48,
                        255, 255, 255, Math.round(245 * alpha));
                emitHorizonRingQuad(bb, pose.last().pose(), 2.60f * s, 3.12f * s, 48,
                        185, 220, 255, Math.round(105 * alpha));
                pose.popPose();

                // 2c. Razor-thin white crystal glass wireframe on every floating starfield shard (front & back faces)
                for (int i = 0; i < SHARD_COUNT; i++) {
                    float sz = (0.62f + shardHash(rift.seed, i, 7) * 1.08f) * s;
                    float[][] c = buildShardCorners(rift.seed, i, sz);
                    pose.pushPose();
                    pushShardPose(pose, rift.seed, i, s, p, timeSec);
                    Matrix4f sm = pose.last().pose();
                    emitShardPerimeterQuads(bb, sm, c, 0.038f * s, 0.025f,
                            245, 250, 255, Math.round(235 * alpha));
                    emitShardPerimeterQuads(bb, sm, c, 0.038f * s, -0.025f,
                            245, 250, 255, Math.round(235 * alpha));
                    pose.popPose();
                }

                // 2d. 3 sleek razor-thin tilted monochrome gyroscope rings (pure white + silver-ice arcs)
                emitMonochromeOrbitalRing(bb, pose, 5.4f * s, 0.085f * s, 72.0f, 12.0f, spinDeg * 1.25f,
                        1, 255, 255, 255, Math.round(235 * alpha));
                emitMonochromeOrbitalRing(bb, pose, 9.2f * s, 0.068f * s, -58.0f, 34.0f, -spinDeg * 0.90f,
                        4, 210, 232, 255, Math.round(205 * alpha));
                emitMonochromeOrbitalRing(bb, pose, 13.8f * s, 0.052f * s, 24.0f, -42.0f, spinDeg * 0.55f,
                        6, 175, 205, 245, Math.round(150 * alpha));

                // 2e. Taut pure-white energy spine inside each suction filament
                if (rift.targetEntityId >= 0 && mc.level != null && p < 0.93f) {
                    Entity target = mc.level.getEntity(rift.targetEntityId);
                    if (target != null && !target.isRemoved()) {
                        Vec3 relTarget = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)
                                .subtract(rift.x, rift.y, rift.z);
                        emitMonochromeSuctionFilaments(bb, pose.last().pose(), relTarget, camDirNorm,
                                timeSec * 7.5f, 0.052f, alpha, 6, 18, 250, 252, 255, 235);
                    }
                }
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }
        }
    }

    private static void emitFissureEdgeBand(BufferBuilder bb, Matrix4f mat, float height, float baseHalfW,
                                            float timeSec, long seed, float innerFrac, float outerFrac, float zOff,
                                            int r, int g, int b, int a) {
        if (a <= 0) return;
        float yStart = -height * 0.5f;
        for (int i = 0; i < FISSURE_SLICES; i++) {
            float y0 = yStart + (i / (float) FISSURE_SLICES) * height;
            float y1 = yStart + ((i + 1) / (float) FISSURE_SLICES) * height;
            float cx0 = fissureShiftX(i, baseHalfW / 2.55f, timeSec);
            float cx1 = fissureShiftX(i + 1, baseHalfW / 2.55f, timeSec);
            float w0 = fissureHalfWidth(i, baseHalfW, timeSec, seed);
            float w1 = fissureHalfWidth(i + 1, baseHalfW, timeSec, seed);

            // Left rim
            bb.vertex(mat, cx0 - w0 * outerFrac, y0, zOff).color(r, g, b, 0).endVertex();
            bb.vertex(mat, cx0 - w0 * innerFrac, y0, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, cx1 - w1 * innerFrac, y1, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, cx1 - w1 * outerFrac, y1, zOff).color(r, g, b, 0).endVertex();

            // Right rim
            bb.vertex(mat, cx0 + w0 * innerFrac, y0, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, cx0 + w0 * outerFrac, y0, zOff).color(r, g, b, 0).endVertex();
            bb.vertex(mat, cx1 + w1 * outerFrac, y1, zOff).color(r, g, b, 0).endVertex();
            bb.vertex(mat, cx1 + w1 * innerFrac, y1, zOff).color(r, g, b, a).endVertex();
        }
    }

    private static void emitFissureCrackVeins(BufferBuilder bb, Matrix4f mat, float height, float baseHalfW,
                                              float timeSec, long seed, float zOff, int r, int g, int b, int a) {
        if (a <= 0) return;
        float scale = baseHalfW / 2.55f;
        float yStart = -height * 0.5f;
        for (int i = 2; i < FISSURE_SLICES - 2; i += 2) {
            float y0 = yStart + (i / (float) FISSURE_SLICES) * height;
            float cx0 = fissureShiftX(i, scale, timeSec);
            float w0 = fissureHalfWidth(i, baseHalfW, timeSec, seed);
            float side = (i % 4 == 0) ? 1.0f : -1.0f;
            float sx = cx0 + side * w0 * 0.98f;
            float ex = cx0 + side * (w0 + (1.2f + shardHash(seed, i, 20) * 2.2f) * scale);
            float ey = y0 + (shardHash(seed, i, 21) - 0.5f) * 2.4f * scale;
            float hw = 0.08f * scale;

            bb.vertex(mat, sx, y0 - hw, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, sx, y0 + hw, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, ex, ey, zOff).color(r, g, b, 0).endVertex();
            bb.vertex(mat, ex, ey - 0.01f * scale, zOff).color(r, g, b, 0).endVertex();
        }
    }

    private static void emitHorizonRingQuad(BufferBuilder bb, Matrix4f mat, float rIn, float rOut, int segs,
                                            int r, int g, int b, int a) {
        if (a <= 0) return;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            bb.vertex(mat, c0 * rIn, s0 * rIn, 0f).color(r, g, b, a).endVertex();
            bb.vertex(mat, c0 * rOut, s0 * rOut, 0f).color(r, g, b, 0).endVertex();
            bb.vertex(mat, c1 * rOut, s1 * rOut, 0f).color(r, g, b, 0).endVertex();
            bb.vertex(mat, c1 * rIn, s1 * rIn, 0f).color(r, g, b, a).endVertex();
        }
    }

    private static void emitShardPerimeterQuads(BufferBuilder bb, Matrix4f mat, float[][] c, float halfThick, float zOff,
                                                int r, int g, int b, int a) {
        if (a <= 0) return;
        for (int e = 0; e < 4; e++) {
            float[] p0 = c[e];
            float[] p1 = c[(e + 1) % 4];
            float dx = p1[0] - p0[0];
            float dy = p1[1] - p0[1];
            float len = Mth.sqrt(dx * dx + dy * dy);
            if (len < 1e-4f) continue;
            float nx = (-dy / len) * halfThick;
            float ny = (dx / len) * halfThick;

            bb.vertex(mat, p0[0] - nx, p0[1] - ny, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, p0[0] + nx, p0[1] + ny, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, p1[0] + nx, p1[1] + ny, zOff).color(r, g, b, a).endVertex();
            bb.vertex(mat, p1[0] - nx, p1[1] - ny, zOff).color(r, g, b, a).endVertex();
        }
    }

    private static void emitMonochromeOrbitalRing(BufferBuilder bb, PoseStack pose, float radius, float halfWidth,
                                                  float tiltXDeg, float tiltZDeg, float spinYDeg, int arcCount,
                                                  int r, int g, int b, int a) {
        if (a <= 0 || radius <= 0.1f) return;
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(tiltXDeg));
        pose.mulPose(Axis.ZP.rotationDegrees(tiltZDeg));
        pose.mulPose(Axis.YP.rotationDegrees(spinYDeg));
        Matrix4f mat = pose.last().pose();

        int totalSegs = 56;
        float rIn = Math.max(0.05f, radius - halfWidth);
        float rOut = radius + halfWidth;
        for (int i = 0; i < totalSegs; i++) {
            float fMid = (i + 0.5f) / totalSegs;
            if (arcCount > 1) {
                float arcPhase = (fMid * arcCount) % 1.0f;
                if (arcPhase > 0.68f) {
                    continue;
                }
            }
            float a0 = (i / (float) totalSegs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) totalSegs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float lift0 = 0.04f * halfWidth;

            bb.vertex(mat, c0 * rIn, -lift0, s0 * rIn).color(r, g, b, a).endVertex();
            bb.vertex(mat, c0 * rOut, lift0, s0 * rOut).color(r, g, b, arcCount > 1 ? a / 2 : 0).endVertex();
            bb.vertex(mat, c1 * rOut, lift0, s1 * rOut).color(r, g, b, arcCount > 1 ? a / 2 : 0).endVertex();
            bb.vertex(mat, c1 * rIn, -lift0, s1 * rIn).color(r, g, b, a).endVertex();
        }
        pose.popPose();
    }

    private static void emitMonochromeSuctionFilaments(BufferBuilder bb, Matrix4f mat, Vec3 fromPos, Vec3 camDir,
                                                       float phase, float baseHalfW, float alpha, int streams, int steps,
                                                       int r, int g, int b, int maxAlpha) {
        if (alpha <= 0.005f || maxAlpha <= 0) return;
        for (int st = 0; st < streams; st++) {
            float baseAng = phase + st * (Mth.TWO_PI / streams);
            Vec3 prev = fromPos;
            for (int i = 1; i <= steps; i++) {
                float frac = i / (float) steps;
                float radius = (1.0f - frac) * 0.78f;
                float ang = baseAng + frac * 6.4f;
                Vec3 cur = fromPos.scale(1.0f - frac)
                        .add(Math.cos(ang) * radius, Math.sin(ang * 0.7f) * radius * 0.35f, Math.sin(ang) * radius);
                Vec3 seg = cur.subtract(prev);
                Vec3 side = seg.cross(camDir);
                if (side.lengthSqr() < 1e-6) side = new Vec3(0, 1, 0);
                side = side.normalize().scale(baseHalfW * (1.0f - frac * 0.55f));

                int a = Math.round(alpha * maxAlpha * (0.40f + 0.60f * frac));
                bb.vertex(mat, (float) (prev.x - side.x), (float) (prev.y - side.y), (float) (prev.z - side.z))
                        .color(r, g, b, a).endVertex();
                bb.vertex(mat, (float) (prev.x + side.x), (float) (prev.y + side.y), (float) (prev.z + side.z))
                        .color(r, g, b, a).endVertex();
                bb.vertex(mat, (float) (cur.x + side.x), (float) (cur.y + side.y), (float) (cur.z + side.z))
                        .color(r, g, b, a).endVertex();
                bb.vertex(mat, (float) (cur.x - side.x), (float) (cur.y - side.y), (float) (cur.z - side.z))
                        .color(r, g, b, a).endVertex();
                prev = cur;
            }
        }
    }

    private static void renderBanishImplosions(RenderLevelStageEvent event, PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        Quaternionf camRot = event.getCamera().rotation();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (ActiveBanishImplodeVfx im : IMPLOSIONS) {
            float t = Mth.clamp((now - im.startMs) / (float) im.durationMs, 0.0f, 1.0f);
            float easeOut = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
            float fade = 1.0f - smoothstep(0.14f, 1.0f, t);

            pose.pushPose();
            try {
                pose.translate(im.x - camPos.x, im.y - camPos.y, im.z - camPos.z);

                // Pass 1: Pitch-black dimensional snap-cut backing & shockwave shadow lip
                RenderSystem.defaultBlendFunc();
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                pose.pushPose();
                pose.mulPose(camRot);
                Matrix4f bMat = pose.last().pose();
                float slashHalfLen = 28.0f * (0.35f + 0.65f * easeOut);
                float blackHalfH = 0.68f * (1.0f - t) * (1.0f - t);
                emitTaperedHorizonSlash(bb, bMat, slashHalfLen, blackHalfH, 4, 4, 8, Math.round(235 * fade));
                pose.popPose();

                emitMonochromeOrbitalRing(bb, pose, Mth.lerp(easeOut, 3.0f, 36.0f),
                        0.32f * (1.0f - t * 0.7f), 0.0f, 0.0f, 0.0f, 1, 5, 5, 10, Math.round(210 * fade));
                BufferUploader.drawWithShader(bb.end());

                // Pass 2: Stark pure-white horizontal "一字线" collapse slash & geometric glass slivers
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                pose.pushPose();
                pose.mulPose(camRot);
                Matrix4f wMat = pose.last().pose();
                float whiteHalfH = 0.24f * Math.max(0.08f, 1.0f - t * 0.90f);
                emitTaperedHorizonSlash(bb, wMat, slashHalfLen * 1.08f, whiteHalfH,
                        255, 255, 255, Math.round(255 * fade));
                if (t < 0.38f) {
                    float vFade = 1.0f - (t / 0.38f);
                    float vLen = 9.5f * (1.0f - 0.5f * t);
                    float vHW = 0.14f * vFade;
                    int va = Math.round(235 * vFade);
                    bb.vertex(wMat, 0f, -vLen, 0.01f).color(255, 255, 255, 0).endVertex();
                    bb.vertex(wMat, vHW, 0f, 0.01f).color(255, 255, 255, va).endVertex();
                    bb.vertex(wMat, 0f, vLen, 0.01f).color(255, 255, 255, 0).endVertex();
                    bb.vertex(wMat, -vHW, 0f, 0.01f).color(255, 255, 255, va).endVertex();
                }

                // 20 razor-thin geometric monochrome diamond slivers snapping outward
                for (int i = 0; i < 20; i++) {
                    float ang = (i / 20.0f) * Mth.TWO_PI + (i % 3) * 0.12f;
                    float dist = Mth.lerp(easeOut, 2.5f, 24.0f + (i % 4) * 3.5f);
                    float dx = Mth.cos(ang) * dist;
                    float dy = Mth.sin(ang) * dist * 0.45f;
                    float len = (1.8f + (i % 3) * 0.7f) * (1.0f - t * 0.75f);
                    float hw = 0.055f * (1.0f - t * 0.6f);
                    float c = Mth.cos(ang), sn = Mth.sin(ang);
                    float px = -sn * hw, py = c * hw;
                    int a = Math.round(215 * fade);
                    bb.vertex(wMat, dx - c * len - px, dy - sn * len - py, 0f).color(240, 246, 255, 0).endVertex();
                    bb.vertex(wMat, dx - c * len + px, dy - sn * len + py, 0f).color(255, 255, 255, a).endVertex();
                    bb.vertex(wMat, dx + c * len + px, dy + sn * len + py, 0f).color(255, 255, 255, a).endVertex();
                    bb.vertex(wMat, dx + c * len - px, dy + sn * len - py, 0f).color(240, 246, 255, 0).endVertex();
                }
                pose.popPose();

                emitMonochromeOrbitalRing(bb, pose, Mth.lerp(easeOut, 3.0f, 35.6f),
                        0.15f * (1.0f - t * 0.65f), 0.0f, 0.0f, 0.0f, 1, 255, 255, 255, Math.round(245 * fade));
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }
        }
    }

    private static void emitTaperedHorizonSlash(BufferBuilder bb, Matrix4f mat, float halfLen, float halfH,
                                                int r, int g, int b, int a) {
        if (a <= 0 || halfH <= 1e-4f) return;
        float midLen = halfLen * 0.35f;
        // 3 strictly disjoint quads: left needle taper, center rectangle, right needle taper (zero overlap/bowtie)
        bb.vertex(mat, -halfLen, 0f, 0f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, -midLen, -halfH, 0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, -midLen, halfH, 0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, -halfLen, 0f, 0f).color(r, g, b, 0).endVertex();

        bb.vertex(mat, -midLen, -halfH, 0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, midLen, -halfH, 0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, midLen, halfH, 0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, -midLen, halfH, 0f).color(r, g, b, a).endVertex();

        bb.vertex(mat, midLen, -halfH, 0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, halfLen, 0f, 0f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, halfLen, 0f, 0f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, midLen, halfH, 0f).color(r, g, b, a).endVertex();
    }

    // ---------- High-Altitude Storm Breach, Mountain Vapor & Rolling Pyroclastic Wall (46x42x46 Scale) ----------

    private static void renderMountainAtmosphereAndImpact(RenderLevelStageEvent event,
                                                          PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        Quaternionf camRot = event.getCamera().rotation();
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);

        for (ActiveFallingMountainVfx m : MOUNTAINS) {
            float t = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
            float eased = 0.08f * t + 0.92f * t * t * t;
            double curBaseY = Mth.lerp(eased, m.startY, m.impactY);
            double skySealY = m.startY + 14.0;
            float fade = t < 0.88f ? smoothstep(0.0f, 0.12f, t) : smoothstep(1.0f, 0.88f, t);

            // 1. Storm-Cloud Sky Breach across a 50-block ring in the clouds
            pose.pushPose();
            try {
                pose.translate(m.impactX - camPos.x, skySealY - camPos.y, m.impactZ - camPos.z);
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                for (int c = 0; c < 34; c++) {
                    float ang = (c / 34.0f) * Mth.TWO_PI + t * 0.22f;
                    float rad = 20.0f + (c % 3) * 6.5f + t * 7.5f;
                    float cy = ((c % 4) - 1.5f) * 3.5f;
                    float sz = 12.5f + (c % 3) * 3.8f;
                    boolean darkCloud = (c % 3 != 0);
                    int r = darkCloud ? 64 : 185;
                    int g = darkCloud ? 68 : 188;
                    int b = darkCloud ? 78 : 196;
                    pose.pushPose();
                    pose.translate(Math.cos(ang) * rad, cy, Math.sin(ang) * rad);
                    pose.mulPose(camRot);
                    emitVerticalTexturedQuad(bb, pose.last().pose(), sz, r, g, b, Math.round(165 * fade));
                    pose.popPose();
                }
                BufferUploader.drawWithShader(bb.end());

                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                emitGroundTexturedQuad(bb, pose.last().pose(), 28.0f, 235, 200, 145, Math.round(52 * fade));
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }

            // 2. Atmospheric Condensation Vapor Collar roaring upward around the 46x42x46 massif
            pose.pushPose();
            try {
                pose.translate(m.impactX - camPos.x, curBaseY - camPos.y, m.impactZ - camPos.z);
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                float vaporAlpha = (0.45f + 0.55f * t) * smoothstep(0.0f, 0.14f, t);
                for (int i = 0; i < 40; i++) {
                    float ang = (i / 40.0f) * Mth.TWO_PI + (now % 60000L) * 0.0005f;
                    float layer = (i % 4);
                    float rad = 18.0f - layer * 2.2f + (i % 2) * 2.5f;
                    float cy = 1.5f + layer * 7.2f + ((t * 18.0f + i * 1.1f) % 7.5f);
                    float sz = 7.2f + (3.0f - layer) * 1.8f;
                    int lum = 205 - (int) layer * 14;
                    pose.pushPose();
                    pose.translate(Math.cos(ang) * rad, cy, Math.sin(ang) * rad);
                    pose.mulPose(camRot);
                    emitVerticalTexturedQuad(bb, pose.last().pose(), sz, lum, lum - 3, lum - 8,
                            Math.round(130 * vaporAlpha));
                    pose.popPose();
                }
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }

            // 3. Soft Feathered Colossal Ground Shadow beneath 46x46 massif
            pose.pushPose();
            try {
                pose.translate(m.impactX - camPos.x, m.impactY + 0.08 - camPos.y, m.impactZ - camPos.z);
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getVoidCoreId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                emitGroundTexturedQuad(bb, pose.last().pose(), 23.0f + 7.0f * t, 255, 255, 255, Math.round(125 + 100 * t));
                BufferUploader.drawWithShader(bb.end());
            } finally {
                pose.popPose();
            }
        }

        // 4. Impact Climax: 64 Rolling Biome-Tinted Pyroclastic Dust Billows expanding to 52 blocks
        for (ActiveImpactRingVfx ring : IMPACT_RINGS) {
            float t = Mth.clamp((now - ring.startMs) / (float) ring.durationMs, 0.0f, 1.0f);
            float easeOut = 1.0f - (1.0f - t) * (1.0f - t);
            float fade = 1.0f - smoothstep(0.30f, 1.0f, t);

            pose.pushPose();
            try {
                pose.translate(ring.x - camPos.x, ring.y + 0.14 - camPos.y, ring.z - camPos.z);

                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                int theme = Math.floorMod(ring.biomeStyle, AuthorCalligraphySpell.MOUNTAIN_THEME_COUNT);
                int drStart = switch (theme) {
                    case AuthorCalligraphySpell.THEME_VOLCANIC_OBSIDIAN -> 96;
                    case AuthorCalligraphySpell.THEME_CANYON_MESA -> 196;
                    case AuthorCalligraphySpell.THEME_GLACIAL_FJORD -> 218;
                    case AuthorCalligraphySpell.THEME_AMETHYST_GEODE -> 178;
                    default -> 176;
                };
                int dgStart = switch (theme) {
                    case AuthorCalligraphySpell.THEME_VOLCANIC_OBSIDIAN -> 88;
                    case AuthorCalligraphySpell.THEME_CANYON_MESA -> 142;
                    case AuthorCalligraphySpell.THEME_GLACIAL_FJORD -> 228;
                    case AuthorCalligraphySpell.THEME_AMETHYST_GEODE -> 166;
                    default -> 172;
                };
                int dbStart = switch (theme) {
                    case AuthorCalligraphySpell.THEME_VOLCANIC_OBSIDIAN -> 88;
                    case AuthorCalligraphySpell.THEME_CANYON_MESA -> 112;
                    case AuthorCalligraphySpell.THEME_GLACIAL_FJORD -> 238;
                    case AuthorCalligraphySpell.THEME_AMETHYST_GEODE -> 192;
                    default -> 166;
                };
                int r = Math.round(Mth.lerp(t, drStart, drStart * 0.62f));
                int g = Math.round(Mth.lerp(t, dgStart, dgStart * 0.62f));
                int b = Math.round(Mth.lerp(t, dbStart, dbStart * 0.62f));

                for (int i = 0; i < 64; i++) {
                    float ang = (i / 64.0f) * Mth.TWO_PI + (i % 3) * 0.10f;
                    float band = (i % 4) / 3.0f;
                    float rad = Mth.lerp(easeOut, 15.0f + band * 4.0f, 36.0f + band * 16.0f);
                    float yRise = Mth.lerp(easeOut, 1.2f + band * 1.0f, 4.5f + (1.0f - band) * 7.5f);
                    float sz = Mth.lerp(easeOut, 5.5f, 11.5f + (1.0f - band) * 3.5f);
                    int a = Math.round(185 * fade * (0.75f + 0.25f * (1.0f - band)));
                    pose.pushPose();
                    pose.translate(Math.cos(ang) * rad, yRise, Math.sin(ang) * rad);
                    pose.mulPose(camRot);
                    emitVerticalTexturedQuad(bb, pose.last().pose(), sz, r, g, b, a);
                    pose.popPose();
                }
                BufferUploader.drawWithShader(bb.end());

                if (t < 0.45f) {
                    float wf = t / 0.45f;
                    float wFade = (1.0f - wf) * (1.0f - wf);
                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
                    emitGroundTexturedQuad(bb, pose.last().pose(), Mth.lerp(wf, 18.0f, 54.0f),
                            245, 228, 198, Math.round(125 * wFade));
                    BufferUploader.drawWithShader(bb.end());
                }
            } finally {
                pose.popPose();
            }
        }
    }

    // ---------- Textured Mitered Calligraphy Ribbon & Billboard Quad Emitters ----------

    private static void emitTexturedCalligraphicStroke(BufferBuilder bb, Matrix4f mat, float[][] pts,
                                                       Vec3 rightVec, Vec3 upVec, float scale, float localProg,
                                                       float maxHalfWidth, int r, int g, int b, int a) {
        if (pts.length < 2 || localProg <= 0.001f || a <= 0) {
            return;
        }
        float[] cum = new float[pts.length];
        float total = 0.0f;
        for (int i = 1; i < pts.length; i++) {
            float dx = pts[i][0] - pts[i - 1][0];
            float dy = pts[i][1] - pts[i - 1][1];
            total += Mth.sqrt(dx * dx + dy * dy);
            cum[i] = total;
        }
        if (total <= 1e-5f) {
            return;
        }
        float drawnDist = total * localProg;
        List<float[]> activePts = new ArrayList<>(pts.length);
        List<Float> activeProg = new ArrayList<>(pts.length);
        activePts.add(pts[0]);
        activeProg.add(0.0f);

        for (int i = 1; i < pts.length; i++) {
            float s0 = cum[i - 1];
            float s1 = cum[i];
            if (s1 <= drawnDist) {
                activePts.add(pts[i]);
                activeProg.add(s1 / total);
            } else {
                float f = Mth.clamp((drawnDist - s0) / Math.max(1e-5f, s1 - s0), 0.0f, 1.0f);
                if (f > 1e-3f) {
                    activePts.add(new float[]{
                            Mth.lerp(f, pts[i - 1][0], pts[i][0]),
                            Mth.lerp(f, pts[i - 1][1], pts[i][1])
                    });
                    activeProg.add(drawnDist / total);
                }
                break;
            }
        }
        int m = activePts.size();
        if (m < 2) {
            return;
        }

        Vec3[] topEdge = new Vec3[m];
        Vec3[] botEdge = new Vec3[m];
        float[] us = new float[m];
        for (int i = 0; i < m; i++) {
            float[] prev = activePts.get(Math.max(0, i - 1));
            float[] cur = activePts.get(i);
            float[] nxt = activePts.get(Math.min(m - 1, i + 1));
            float tx = nxt[0] - prev[0];
            float ty = nxt[1] - prev[1];
            float tLen = Mth.sqrt(tx * tx + ty * ty);
            float nx = tLen > 1e-5f ? -ty / tLen : 0.0f;
            float ny = tLen > 1e-5f ? tx / tLen : 1.0f;

            float t = activeProg.get(i);
            us[i] = t;
            float pressure;
            if (t < 0.16f) {
                pressure = 0.72f + 0.42f * (t / 0.16f);
            } else if (t < 0.75f) {
                pressure = 1.14f - 0.24f * ((t - 0.16f) / 0.59f);
            } else {
                pressure = 0.90f * Mth.clamp(1.0f - (t - 0.75f) / 0.25f, 0.22f, 1.0f);
            }
            float hw = maxHalfWidth * pressure;
            Vec3 center = rightVec.scale(cur[0] * scale).add(upVec.scale(cur[1] * scale));
            Vec3 off = rightVec.scale(nx * hw * scale).add(upVec.scale(ny * hw * scale));
            topEdge[i] = center.add(off);
            botEdge[i] = center.subtract(off);
        }

        for (int i = 1; i < m; i++) {
            bb.vertex(mat, (float) topEdge[i - 1].x, (float) topEdge[i - 1].y, (float) topEdge[i - 1].z)
                    .color(r, g, b, a).uv(us[i - 1], 0f).endVertex();
            bb.vertex(mat, (float) botEdge[i - 1].x, (float) botEdge[i - 1].y, (float) botEdge[i - 1].z)
                    .color(r, g, b, a).uv(us[i - 1], 1f).endVertex();
            bb.vertex(mat, (float) botEdge[i].x, (float) botEdge[i].y, (float) botEdge[i].z)
                    .color(r, g, b, a).uv(us[i], 1f).endVertex();
            bb.vertex(mat, (float) topEdge[i].x, (float) topEdge[i].y, (float) topEdge[i].z)
                    .color(r, g, b, a).uv(us[i], 0f).endVertex();
        }
    }

    private static void emitVerticalTexturedQuad(BufferBuilder bb, Matrix4f mat, float halfSize,
                                                 int r, int g, int b, int a) {
        bb.vertex(mat, -halfSize, -halfSize, 0f).color(r, g, b, a).uv(0f, 0f).endVertex();
        bb.vertex(mat, halfSize, -halfSize, 0f).color(r, g, b, a).uv(1f, 0f).endVertex();
        bb.vertex(mat, halfSize, halfSize, 0f).color(r, g, b, a).uv(1f, 1f).endVertex();
        bb.vertex(mat, -halfSize, halfSize, 0f).color(r, g, b, a).uv(0f, 1f).endVertex();
    }

    private static void emitGroundTexturedQuad(BufferBuilder bb, Matrix4f mat, float halfSize,
                                               int r, int g, int b, int a) {
        bb.vertex(mat, -halfSize, 0f, -halfSize).color(r, g, b, a).uv(0f, 0f).endVertex();
        bb.vertex(mat, halfSize, 0f, -halfSize).color(r, g, b, a).uv(1f, 0f).endVertex();
        bb.vertex(mat, halfSize, 0f, halfSize).color(r, g, b, a).uv(1f, 1f).endVertex();
        bb.vertex(mat, -halfSize, 0f, halfSize).color(r, g, b, a).uv(0f, 1f).endVertex();
    }

    private static void emitPlaneTexturedQuad(BufferBuilder bb, Matrix4f mat, Vec3 center,
                                              Vec3 rightVec, Vec3 upVec, float halfSize, float rotRad,
                                              int r, int g, int b, int a) {
        float c = Mth.cos(rotRad);
        float s = Mth.sin(rotRad);
        Vec3 rRot = rightVec.scale(c).add(upVec.scale(s)).scale(halfSize);
        Vec3 uRot = upVec.scale(c).subtract(rightVec.scale(s)).scale(halfSize);

        Vec3 p0 = center.subtract(rRot).subtract(uRot);
        Vec3 p1 = center.add(rRot).subtract(uRot);
        Vec3 p2 = center.add(rRot).add(uRot);
        Vec3 p3 = center.subtract(rRot).add(uRot);

        bb.vertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).color(r, g, b, a).uv(0f, 0f).endVertex();
        bb.vertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).color(r, g, b, a).uv(1f, 0f).endVertex();
        bb.vertex(mat, (float) p2.x, (float) p2.y, (float) p2.z).color(r, g, b, a).uv(1f, 1f).endVertex();
        bb.vertex(mat, (float) p3.x, (float) p3.y, (float) p3.z).color(r, g, b, a).uv(0f, 1f).endVertex();
    }

    private static void emitPlaneSquareSeal(BufferBuilder bb, Matrix4f mat, Vec3 center,
                                            Vec3 rightVec, Vec3 upVec, float half,
                                            int r, int g, int b, int a) {
        float thick = half * 0.24f;
        Vec3[] corners = new Vec3[]{
                center.subtract(rightVec.scale(half)).subtract(upVec.scale(half)),
                center.add(rightVec.scale(half)).subtract(upVec.scale(half)),
                center.add(rightVec.scale(half)).add(upVec.scale(half)),
                center.subtract(rightVec.scale(half)).add(upVec.scale(half))
        };
        Vec3[] inner = new Vec3[]{
                center.subtract(rightVec.scale(half - thick)).subtract(upVec.scale(half - thick)),
                center.add(rightVec.scale(half - thick)).subtract(upVec.scale(half - thick)),
                center.add(rightVec.scale(half - thick)).add(upVec.scale(half - thick)),
                center.subtract(rightVec.scale(half - thick)).add(upVec.scale(half - thick))
        };
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) % 4;
            bb.vertex(mat, (float) corners[i].x, (float) corners[i].y, (float) corners[i].z).color(r, g, b, a).endVertex();
            bb.vertex(mat, (float) corners[n].x, (float) corners[n].y, (float) corners[n].z).color(r, g, b, a).endVertex();
            bb.vertex(mat, (float) inner[n].x, (float) inner[n].y, (float) inner[n].z).color(r, g, b, a).endVertex();
            bb.vertex(mat, (float) inner[i].x, (float) inner[i].y, (float) inner[i].z).color(r, g, b, a).endVertex();
        }
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}

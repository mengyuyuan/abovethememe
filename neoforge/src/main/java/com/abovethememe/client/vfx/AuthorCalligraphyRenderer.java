package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.shader.ShaderCompatBridge;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.util.EntityUtils;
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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Photorealistic cinema VFX & first-person brush choreographer for Author's Brush spells:
 * - One active brush per caster, shared by the inscription and returning ash
 * - Natural 46x42x46 asymmetric Minecraft mountain baked into a single static GPU VertexBuffer (1 draw call)
 * - Theme-matched randomized rock/mineral/crystal debris & rolling pyroclastic dust walls
 * - Seeded, layered void fracture with an inward dust current around the target
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class AuthorCalligraphyRenderer {


    private static final class ActiveWritingVfx {
        final UUID casterUuid;
        final AuthorCalligraphySpell spell;
        final int targetEntityId;
        final Vec3 origin;
        final Vec3 rightVec;
        final Vec3 upVec;
        final Vec3 forwardVec;
        final String customText;
        final CalligraphyScript script;
        final float phase;
        @Nullable Vec3 lastTarget;
        @Nullable String localizedText;
        final long startMs;
        final long writeDurationMs;
        final long surgeDurationMs;
        long lastDropletSpawnMs = 0L;

        ActiveWritingVfx(UUID casterUuid, AuthorCalligraphySpell spell, int targetEntityId,
                         Vec3 origin, Vec3 lookVec, int durationTicks, String customText, long seed) {
            this.casterUuid = casterUuid;
            this.spell = spell;
            this.targetEntityId = targetEntityId;
            this.origin = origin;
            this.customText = customText != null ? customText : "";
            this.script = CalligraphyScript.forWriting(spell, this.customText);
            this.phase = ((seed >>> 19) & 0xffffL) * (Mth.TWO_PI / 65536.0f);
            this.surgeDurationMs = !this.customText.isEmpty() && !script.annotation ? 1300L : 860L;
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


    private static final class ActiveFallingMountainVfx {
        final double impactX, impactY, impactZ;
        final double startY;
        final long startMs;
        final long durationMs;
        final long seed;
        final int biomeStyle;
        VertexBuffer vbo;
        boolean vboAttempted = false;
        List<CachedShaderQuad> cachedShaderQuads;
        boolean shaderCacheBuilt = false;

        private record CachedShaderQuad(
                float x0, float y0, float z0, float x1, float y1, float z1,
                float x2, float y2, float z2, float x3, float y3, float z3,
                float u0, float v0, float u1, float v1,
                int r, int g, int b, float nx, float ny, float nz) {}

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


    private static final class ActiveImpactRingVfx {
        final double x, y, z;
        final long startMs;
        final long durationMs = 2600L;
        final int biomeStyle;

        final long seed;

        ActiveImpactRingVfx(double x, double y, double z, int biomeStyle, long seed) {
            this.seed = seed;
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

    private static final BrushFrame BRUSHES = new BrushFrame();
    private static final List<ActiveWritingVfx> WRITINGS = new CopyOnWriteArrayList<>();
    private static final List<InkDroplet> INK_DROPLETS = new CopyOnWriteArrayList<>();
    private static final List<ActiveBanishRiftVfx> RIFTS = new CopyOnWriteArrayList<>();
    private static final List<ActiveFallingMountainVfx> MOUNTAINS = new CopyOnWriteArrayList<>();
    private static final List<ActiveImpactRingVfx> IMPACT_RINGS = new CopyOnWriteArrayList<>();
    private static long resumeMountainPreview;
    private static final List<CameraShakeEvent> SHAKES = new CopyOnWriteArrayList<>();
    private static final List<ScreenFlashEvent> FLASHES = new CopyOnWriteArrayList<>();

    private AuthorCalligraphyRenderer() {
    }

    public static void handlePacket(AuthorCalligraphyVfxPacket msg) {
        if (!msg.isWriting()) BrushImpactRenderer.accept(msg);
        switch (msg.phase()) {
            case AuthorCalligraphyVfxPacket.PHASE_WRITING, AuthorCalligraphyVfxPacket.PHASE_OFFHAND_WRITING -> {
                BRUSHES.start(msg.casterUuid(), msg.phase() == AuthorCalligraphyVfxPacket.PHASE_OFFHAND_WRITING,
                        System.currentTimeMillis(), msg.durationTicks() * 50L);
                WRITINGS.removeIf(w -> w.casterUuid.equals(msg.casterUuid()));
                // Keep the author's own inscription even in a room of simultaneous casters.
                if (WRITINGS.size() >= 16) {
                    Player local = Minecraft.getInstance().player;
                    for (ActiveWritingVfx old : WRITINGS) {
                        if (local == null || !old.casterUuid.equals(local.getUUID())) {
                            WRITINGS.remove(old);
                            break;
                        }
                    }
                }
                WRITINGS.add(new ActiveWritingVfx(
                        msg.casterUuid(),
                        AuthorCalligraphySpell.byOrdinal(msg.spellOrdinal()),
                        msg.targetEntityId(),
                        new Vec3(msg.x(), msg.y(), msg.z()),
                        new Vec3(msg.lookX(), msg.lookY(), msg.lookZ()),
                        msg.durationTicks(),
                        msg.customText(), msg.seed()
                ));
            }
            case AuthorCalligraphyVfxPacket.PHASE_BANISH_RIFT -> RIFTS.add(new ActiveBanishRiftVfx(
                    msg.targetEntityId(), msg.x(), msg.y(), msg.z(),
                    msg.durationTicks(), msg.seed(), Math.round(msg.lookX())));
            case AuthorCalligraphyVfxPacket.PHASE_BANISH_IMPLODE -> {
                if (msg.targetEntityId() >= 0) {
                    RIFTS.removeIf(r -> r.targetEntityId == msg.targetEntityId());
                }
                // BrushCosmicImpacts owns the collapse geometry and the timed release of fragments.
                SHAKES.add(new CameraShakeEvent(msg.x(), msg.y(), msg.z(), 4.4f, 900L));
                FLASHES.add(new ScreenFlashEvent(msg.x(), msg.y(), msg.z(), 0xFFFFFF, 0.34f, 180L));
            }
            case AuthorCalligraphyVfxPacket.PHASE_FALLING_MOUNTAIN -> {
                MOUNTAINS.add(new ActiveFallingMountainVfx(msg.x(), msg.lookY(), msg.z(), msg.y(),
                        msg.durationTicks(), msg.seed(), Math.round(msg.lookX())));
                // Hide only this caster's targeting guide during the fall and first dust wave.
                Player local = Minecraft.getInstance().player;
                if (local != null && local.getUUID().equals(msg.casterUuid())) {
                    resumeMountainPreview = System.currentTimeMillis() + msg.durationTicks() * 50L + 900L;
                }
            }
            case AuthorCalligraphyVfxPacket.PHASE_MOUNTAIN_IMPACT -> {
                int biomeStyle = Math.round(msg.lookX());
                IMPACT_RINGS.add(new ActiveImpactRingVfx(msg.x(), msg.y(), msg.z(), biomeStyle, msg.seed()));
                SHAKES.add(new CameraShakeEvent(msg.x(), msg.y(), msg.z(), 5.2f, 1250L));
                FLASHES.add(new ScreenFlashEvent(msg.x(), msg.y(), msg.z(), 0xEDE4D0, 0.12f, 210L));
            }
            default -> {
            }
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
        clearAllClientVfx(true);
    }

    @SubscribeEvent
    public static void onClientLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide()) {
            // Keep OceanSubmergePostPass alive across cross-dimension setLevel so ProgressScreen stays suppressed!
            clearAllClientVfx(false);
        }
    }

    private static void clearAllClientVfx(boolean clearOceanPost) {
        BRUSHES.reset();
        WRITINGS.clear();
        INK_DROPLETS.clear();
        RIFTS.clear();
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
        resumeMountainPreview = 0L;
        SHAKES.clear();
        FLASHES.clear();
        CalligraphyElementalVfxRenderer.clearAll();
        DynamicCalligraphyTextCache.clearAll();
        if (clearOceanPost) {
            com.abovethememe.client.shader.OceanSubmergePostPass.clear();
        }
    }

    public static void addCameraShake(double x, double y, double z, float strength, long durationMs) {
        SHAKES.add(new CameraShakeEvent(x, y, z, strength, durationMs));
    }

    public static void addScreenFlash(double x, double y, double z, int rgb, float maxAlpha, long durationMs) {
        FLASHES.add(new ScreenFlashEvent(x, y, z, rgb, maxAlpha, durationMs));
    }

    @Nullable
    private static InteractionHand brushHand(Player player) {
        return BRUSHES.hand(player.getUUID(), player.getMainHandItem().getItem() instanceof AuthorBrushItem,
                player.getOffhandItem().getItem() instanceof AuthorBrushItem);
    }

    static void receiveAsh(UUID caster, long duration) {
        // Delayed grains from a single secondary block can take up to 2.8 seconds.
        BRUSHES.receive(caster, System.currentTimeMillis() + Math.max(2800, duration));
    }

    public static boolean replacesHeldModel(Player player, HumanoidArm arm) {
        Minecraft mc = Minecraft.getInstance();
        if (DesktopWalkController.isActive() || mc.level != player.level() || mc.player == null
                || mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) return false;
        InteractionHand slot = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (slot != brushHand(player)) return false;
        long now = System.currentTimeMillis();
        UUID id = player.getUUID();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        boolean near = player.distanceToSqr(camera) <= 70 * 70;
        if (near && BRUSHES.receiving(id, now)) return true;
        for (ActiveWritingVfx w : WRITINGS) {
            if (w.casterUuid.equals(id) && !w.isExpired(now) && camera.distanceToSqr(w.origin) <= 128 * 128) {
                return now - w.startMs < w.writeDurationMs
                        || (near && w.spell == AuthorCalligraphySpell.DEATH && !w.customText.isEmpty());
            }
        }
        return false;
    }

    private static boolean firstPerson(Minecraft mc, Player caster) {
        return caster == mc.player && mc.getCameraEntity() == caster && mc.options.getCameraType().isFirstPerson();
    }

    @Nullable
    public static Vec3 getCasterBrushTipWorldPos(Minecraft mc, UUID casterUuid, float partialTick) {
        Vec3 drawn = BRUSHES.tip(casterUuid);
        if (drawn != null) return drawn;
        if (mc.player != null && mc.player.getUUID().equals(casterUuid) && firstPerson(mc, mc.player)) {
            Camera cam = mc.gameRenderer.getMainCamera();
            Vec3 cPos = cam.getPosition();
            Vec3 fwd = new Vec3(cam.getLookVector()).normalize();
            Vec3 up = new Vec3(cam.getUpVector()).normalize();
            Vec3 right = fwd.cross(up);
            if (right.lengthSqr() < 1e-5) {
                right = new Vec3(1, 0, 0);
            } else {
                right = right.normalize();
            }
            float handSign = BrushFrame.side(mc.player.getMainArm(), brushHand(mc.player));
            return cPos.add(fwd.scale(0.84)).add(right.scale(0.32 * handSign)).subtract(up.scale(0.24));
        }
        if (mc.level != null && casterUuid != null) {
            net.minecraft.world.entity.player.Player p = mc.level.getPlayerByUUID(casterUuid);
            if (p != null) {
                Vec3 eye = p.getEyePosition(partialTick);
                Vec3 look = p.getViewVector(partialTick).normalize();
                Vec3 right = look.cross(new Vec3(0, 1, 0));
                if (right.lengthSqr() < 1e-5) right = new Vec3(1, 0, 0);
                right = right.normalize();
                float handSign = BrushFrame.side(p.getMainArm(), brushHand(p));
                return eye.add(look.scale(0.68)).add(right.scale(0.36 * handSign)).add(0.0, -0.24, 0.0);
            }
        }
        return null;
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
            if (dist < 240.0) {
                float p = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
                float env = smoothstep(0.0f, 0.15f, p);
                float dFade = (float) Mth.clamp(1.0 - dist / 240.0, 0.0, 1.0);
                mountBlend = Math.max(mountBlend, 0.44f * env * dFade);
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
    public static void onRenderOverlayPost(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)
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
            if (dist > 240.0) {
                continue;
            }
            float t = Mth.clamp((now - f.startMs) / (float) f.durationMs, 0.0f, 1.0f);
            float dFade = (float) Mth.clamp(1.0 - dist / 240.0, 0.0, 1.0);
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
            if (dist > 240.0) {
                continue;
            }
            float t = Mth.clamp((now - s.startMs) / (float) s.durationMs, 0.0f, 1.0f);
            float decay = (1.0f - t) * (1.0f - t);
            float distFade = (float) Mth.clamp(1.0 - dist / 240.0, 0.0, 1.0);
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

    // The world pass has already drawn the moving brush. Never alter the hand matrix
    // or draw another glow here. Other items (including the opposite hand) stay intact.
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (!(event.getItemStack().getItem() instanceof AuthorBrushItem) || DesktopWalkController.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player != null && firstPerson(mc, player)
                && BRUSHES.replaces(player.getUUID(), brushHand(player), event.getHand())) {
            event.setCanceled(true);
        }
    }

    // Draw the inscription before the normal-priority ash pass at the same stage.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) BRUSHES.beginFrame(System.currentTimeMillis());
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
        MOUNTAINS.removeIf(m -> {
            if (m.isExpired(now)) {
                m.closeVbo();
                return true;
            }
            return false;
        });
        IMPACT_RINGS.removeIf(r -> r.isExpired(now));
        FLASHES.removeIf(f -> f.isExpired(now));

        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            if (!MOUNTAINS.isEmpty()) {
                renderSolidMountain(mc, event, now);
            }
            return;
        }

        if (stage != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        boolean showReticle = shouldRenderMountainReticle(mc);
        if (!showReticle && !BRUSHES.hasReceivers() && WRITINGS.isEmpty() && INK_DROPLETS.isEmpty() && RIFTS.isEmpty()
                && MOUNTAINS.isEmpty() && IMPACT_RINGS.isEmpty()) {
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
            if (showReticle) {
                renderMountainLandingReticle(mc, event, pose, camPos, now);
            }
            if (!RIFTS.isEmpty()) {
                renderBanishRifts(mc, event, pose, camPos, now);
            }
            if (!MOUNTAINS.isEmpty() || !IMPACT_RINGS.isEmpty()) {
                renderMountainAtmosphereAndImpact(event, pose, camPos, now);
            }
            if (BRUSHES.hasReceivers() || !WRITINGS.isEmpty() || !INK_DROPLETS.isEmpty()) {
                renderMidAirCalligraphy(mc, event, pose, camPos, now);
            }
        } finally {
            Meshes.abort();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    // ---------- Static VBO falling mountain ----------

    private static void renderSolidMountain(Minecraft mc, RenderLevelStageEvent event, long now) {
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        // 1. 46x42x46 Natural Falling Mountain drawn in 1 static GPU VertexBuffer draw call per mountain
        // (or via MultiBufferSource entitySolid under shader packs so Iris/Oculus lighting & G-Buffers work cleanly)
        if (!MOUNTAINS.isEmpty()) {
            boolean shaderPack = com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
            if (shaderPack) {
                MultiBufferSource.BufferSource mBuf = mc.renderBuffers().bufferSource();
                VertexConsumer mVc = mBuf.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
                for (ActiveFallingMountainVfx m : MOUNTAINS) {
                    float t = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
                    float eased = 0.08f * t + 0.92f * t * t * t;
                    double curBaseY = Mth.lerp(eased, m.startY, m.impactY);
                    pose.pushPose();
                    try {
                        pose.translate((m.impactX - 0.5) - cam.x, curBaseY - cam.y, (m.impactZ - 0.5) - cam.z);
                        emitMountainToVertexConsumer(mc, m, mVc, pose.last().pose(), pose.last().normal());
                    } finally {
                        pose.popPose();
                    }
                }
                mBuf.endBatch(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
            } else {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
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
                        m.vbo.drawWithShader(pose.last().pose(), event.getProjectionMatrix(), GameRenderer.getPositionTexColorShader());
                        VertexBuffer.unbind();
                    } finally {
                        pose.popPose();
                    }
                }
            }
        }

        // BrushCosmicImpacts draws fractured stone and dust after the mass has landed.
    }

    /**
     * Reusable off-heap BufferBuilder for static mountain VBO baking to avoid leaking 6 MiB native memory per cast.
     */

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

        com.mojang.blaze3d.vertex.MeshData rendered;
        try (var memory = new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)) {
            var MOUNTAIN_VBO_BUILDER = new BufferBuilder(memory,VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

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

            rendered = MOUNTAIN_VBO_BUILDER.build();
            if (rendered == null) return null;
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
    }

    private static void abortBufferBuilder(@javax.annotation.Nullable BufferBuilder bb) {
        if (bb != null && Meshes.building(bb)) {
            try {
                com.mojang.blaze3d.vertex.MeshData rb = Meshes.end(bb);
                if (rb != null) {
                    rb.close();
                }
            } catch (Throwable ignored) {
                try {
                    Meshes.abort();
                } catch (Throwable ignored2) {
                }
            }
        }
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

    private static void emitCulledFace(BufferBuilder bb, @javax.annotation.Nullable TextureAtlasSprite sprite, int tint, float shade,
                                       Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        if (sprite == null) {
            return;
        }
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
                Meshes.vertex(bb, x0, y1, z0).setColor(r, g, b, 255).setUv(u0, v0);
                Meshes.vertex(bb, x0, y1, z1).setColor(r, g, b, 255).setUv(u0, v1);
                Meshes.vertex(bb, x1, y1, z1).setColor(r, g, b, 255).setUv(u1, v1);
                Meshes.vertex(bb, x1, y1, z0).setColor(r, g, b, 255).setUv(u1, v0);
            }
            case DOWN -> {
                Meshes.vertex(bb, x0, y0, z1).setColor(r, g, b, 255).setUv(u0, v0);
                Meshes.vertex(bb, x0, y0, z0).setColor(r, g, b, 255).setUv(u0, v1);
                Meshes.vertex(bb, x1, y0, z0).setColor(r, g, b, 255).setUv(u1, v1);
                Meshes.vertex(bb, x1, y0, z1).setColor(r, g, b, 255).setUv(u1, v0);
            }
            case NORTH -> {
                Meshes.vertex(bb, x1, y1, z0).setColor(r, g, b, 255).setUv(u0, v0);
                Meshes.vertex(bb, x1, y0, z0).setColor(r, g, b, 255).setUv(u0, v1);
                Meshes.vertex(bb, x0, y0, z0).setColor(r, g, b, 255).setUv(u1, v1);
                Meshes.vertex(bb, x0, y1, z0).setColor(r, g, b, 255).setUv(u1, v0);
            }
            case SOUTH -> {
                Meshes.vertex(bb, x0, y1, z1).setColor(r, g, b, 255).setUv(u0, v0);
                Meshes.vertex(bb, x0, y0, z1).setColor(r, g, b, 255).setUv(u0, v1);
                Meshes.vertex(bb, x1, y0, z1).setColor(r, g, b, 255).setUv(u1, v1);
                Meshes.vertex(bb, x1, y1, z1).setColor(r, g, b, 255).setUv(u1, v0);
            }
            case WEST -> {
                Meshes.vertex(bb, x0, y1, z0).setColor(r, g, b, 255).setUv(u0, v0);
                Meshes.vertex(bb, x0, y0, z0).setColor(r, g, b, 255).setUv(u0, v1);
                Meshes.vertex(bb, x0, y0, z1).setColor(r, g, b, 255).setUv(u1, v1);
                Meshes.vertex(bb, x0, y1, z1).setColor(r, g, b, 255).setUv(u1, v0);
            }
            case EAST -> {
                Meshes.vertex(bb, x1, y1, z1).setColor(r, g, b, 255).setUv(u0, v0);
                Meshes.vertex(bb, x1, y0, z1).setColor(r, g, b, 255).setUv(u0, v1);
                Meshes.vertex(bb, x1, y0, z0).setColor(r, g, b, 255).setUv(u1, v1);
                Meshes.vertex(bb, x1, y1, z0).setColor(r, g, b, 255).setUv(u1, v0);
            }
        }
    }

    private static void emitMountainToVertexConsumer(Minecraft mc, ActiveFallingMountainVfx m,
                                                     VertexConsumer vc, Matrix4f mat, org.joml.Matrix3f norm) {
        if (!m.shaderCacheBuilt) {
            m.shaderCacheBuilt = true;
            m.cachedShaderQuads = buildShaderMountainQuads(mc, m);
        }
        if (m.cachedShaderQuads == null || m.cachedShaderQuads.isEmpty()) {
            return;
        }
        int light = LightTexture.pack(12, 15);
        for (ActiveFallingMountainVfx.CachedShaderQuad q : m.cachedShaderQuads) {
            emitMtnQuad(vc, mat, norm,
                    q.x0(), q.y0(), q.z0(), q.x1(), q.y1(), q.z1(),
                    q.x2(), q.y2(), q.z2(), q.x3(), q.y3(), q.z3(),
                    q.u0(), q.v0(), q.u0(), q.v1(), q.u1(), q.v1(), q.u1(), q.v0(),
                    q.r(), q.g(), q.b(), q.nx(), q.ny(), q.nz(), light);
        }
    }

    private static List<ActiveFallingMountainVfx.CachedShaderQuad> buildShaderMountainQuads(Minecraft mc, ActiveFallingMountainVfx m) {
        List<AuthorCalligraphySpell.MountainBlockSpec> specs =
                AuthorCalligraphySpell.buildMountainLayout(m.seed, m.biomeStyle);
        if (specs.isEmpty()) {
            return java.util.Collections.emptyList();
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
        BlockPos impactBp = BlockPos.containing(m.impactX, m.impactY, m.impactZ);
        int grassTint = mc.level != null
                ? mc.getBlockColors().getColor(Blocks.GRASS_BLOCK.defaultBlockState(), mc.level, impactBp, 0)
                : -1;
        if (grassTint == -1 || grassTint == 0) {
            grassTint = 0x79C05A;
        }
        AuthorCalligraphySpell.MountainMaterial[] mats = AuthorCalligraphySpell.MountainMaterial.values();
        Direction[] dirs = Direction.values();
        TextureAtlasSprite[][] spriteCache = new TextureAtlasSprite[mats.length][dirs.length];
        int[][] tintCache = new int[mats.length][dirs.length];
        TextureAtlasSprite[][] overlaySpriteCache = new TextureAtlasSprite[mats.length][dirs.length];
        int[][] overlayTintCache = new int[mats.length][dirs.length];
        RandomSource rand = RandomSource.create(42L);
        for (AuthorCalligraphySpell.MountainMaterial matSpec : mats) {
            BlockState state = matSpec.toBlockState();
            BakedModel model = mc.getBlockRenderer().getBlockModel(state);
            for (Direction d : dirs) {
                List<BakedQuad> quads = model.getQuads(state, d, rand, ModelData.EMPTY, null);
                if (quads.isEmpty()) {
                    quads = model.getQuads(state, null, rand, ModelData.EMPTY, null);
                }
                if (!quads.isEmpty()) {
                    BakedQuad q = quads.get(0);
                    spriteCache[matSpec.ordinal()][d.ordinal()] = q.getSprite();
                    tintCache[matSpec.ordinal()][d.ordinal()] =
                            (q.isTinted() && matSpec == AuthorCalligraphySpell.MountainMaterial.GRASS_TOP) ? grassTint : -1;
                    if (quads.size() > 1 && matSpec == AuthorCalligraphySpell.MountainMaterial.GRASS_TOP && d.getAxis().isHorizontal()) {
                        BakedQuad ov = quads.get(1);
                        overlaySpriteCache[matSpec.ordinal()][d.ordinal()] = ov.getSprite();
                        overlayTintCache[matSpec.ordinal()][d.ordinal()] = ov.isTinted() ? grassTint : -1;
                    }
                } else {
                    spriteCache[matSpec.ordinal()][d.ordinal()] = model.getParticleIcon(ModelData.EMPTY);
                    tintCache[matSpec.ordinal()][d.ordinal()] = -1;
                }
            }
        }
        List<ActiveFallingMountainVfx.CachedShaderQuad> out = new ArrayList<>(specs.size() * 2);
        for (AuthorCalligraphySpell.MountainBlockSpec spec : specs) {
            if (!spec.exterior()) continue;
            int ox = spec.dx() + radius + pad;
            int oy = spec.dy();
            int oz = spec.dz() + radius + pad;
            int matOrd = spec.material().ordinal();
            float x0 = spec.dx(), y0 = spec.dy(), z0 = spec.dz();
            float x1 = x0 + 1.0f, y1 = y0 + 1.0f, z1 = z0 + 1.0f;
            if (oy + 1 >= occY || !occ[ox][oy + 1][oz]) {
                appendCachedMountainFaceWithOverlay(out, spriteCache[matOrd], tintCache[matOrd], overlaySpriteCache[matOrd], overlayTintCache[matOrd], 1.0f, Direction.UP, x0, y0, z0, x1, y1, z1);
            }
            if (oy == 0 || !occ[ox][oy - 1][oz]) {
                appendCachedMountainFaceWithOverlay(out, spriteCache[matOrd], tintCache[matOrd], overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.55f, Direction.DOWN, x0, y0, z0, x1, y1, z1);
            }
            if (!occ[ox][oy][oz - 1]) {
                appendCachedMountainFaceWithOverlay(out, spriteCache[matOrd], tintCache[matOrd], overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.84f, Direction.NORTH, x0, y0, z0, x1, y1, z1);
            }
            if (!occ[ox][oy][oz + 1]) {
                appendCachedMountainFaceWithOverlay(out, spriteCache[matOrd], tintCache[matOrd], overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.84f, Direction.SOUTH, x0, y0, z0, x1, y1, z1);
            }
            if (!occ[ox - 1][oy][oz]) {
                appendCachedMountainFaceWithOverlay(out, spriteCache[matOrd], tintCache[matOrd], overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.72f, Direction.WEST, x0, y0, z0, x1, y1, z1);
            }
            if (!occ[ox + 1][oy][oz]) {
                appendCachedMountainFaceWithOverlay(out, spriteCache[matOrd], tintCache[matOrd], overlaySpriteCache[matOrd], overlayTintCache[matOrd], 0.72f, Direction.EAST, x0, y0, z0, x1, y1, z1);
            }
        }
        return out;
    }

    private static void appendCachedMountainFaceWithOverlay(List<ActiveFallingMountainVfx.CachedShaderQuad> out,
                                                            TextureAtlasSprite[] sprites, int[] tints,
                                                            TextureAtlasSprite[] ovSprites, int[] ovTints, float shade,
                                                            Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        int dOrd = dir.ordinal();
        appendCachedMountainFace(out, sprites[dOrd], tints[dOrd], shade, dir, x0, y0, z0, x1, y1, z1);
        TextureAtlasSprite ov = ovSprites[dOrd];
        if (ov != null) {
            float eps = 0.002f;
            float ox0 = dir == Direction.WEST ? x0 - eps : x0;
            float ox1 = dir == Direction.EAST ? x1 + eps : x1;
            float oz0 = dir == Direction.NORTH ? z0 - eps : z0;
            float oz1 = dir == Direction.SOUTH ? z1 + eps : z1;
            appendCachedMountainFace(out, ov, ovTints[dOrd], shade, dir, ox0, y0, oz0, ox1, y1, oz1);
        }
    }

    private static void appendCachedMountainFace(List<ActiveFallingMountainVfx.CachedShaderQuad> out,
                                                 @javax.annotation.Nullable TextureAtlasSprite sprite, int tint, float shade,
                                                 Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        if (sprite == null) return;
        int baseR = tint == -1 ? 255 : (tint >> 16) & 0xFF;
        int baseG = tint == -1 ? 255 : (tint >> 8) & 0xFF;
        int baseB = tint == -1 ? 255 : tint & 0xFF;
        int r = Math.round(baseR * shade);
        int g = Math.round(baseG * shade);
        int b = Math.round(baseB * shade);
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        float nx = dir.getStepX(), ny = dir.getStepY(), nz = dir.getStepZ();
        switch (dir) {
            case UP -> out.add(new ActiveFallingMountainVfx.CachedShaderQuad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1, r, g, b, nx, ny, nz));
            case DOWN -> out.add(new ActiveFallingMountainVfx.CachedShaderQuad(x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, r, g, b, nx, ny, nz));
            case NORTH -> out.add(new ActiveFallingMountainVfx.CachedShaderQuad(x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, u0, v0, u1, v1, r, g, b, nx, ny, nz));
            case SOUTH -> out.add(new ActiveFallingMountainVfx.CachedShaderQuad(x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, u0, v0, u1, v1, r, g, b, nx, ny, nz));
            case WEST -> out.add(new ActiveFallingMountainVfx.CachedShaderQuad(x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, u0, v0, u1, v1, r, g, b, nx, ny, nz));
            case EAST -> out.add(new ActiveFallingMountainVfx.CachedShaderQuad(x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, u0, v0, u1, v1, r, g, b, nx, ny, nz));
        }
    }

    private static void emitMtnQuad(VertexConsumer vc, Matrix4f mat, org.joml.Matrix3f norm,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    float x2, float y2, float z2, float x3, float y3, float z3,
                                    float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3,
                                    int r, int g, int b, float nx, float ny, float nz, int light) {
        Meshes.normal(Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, 255).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, 255).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
    }

    // ---------- Unobstructed Floating 3D Sumi-e Ink Calligraphy ----------

    private static void renderMidAirCalligraphy(Minecraft mc, RenderLevelStageEvent event,
                                                PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = null;
        Camera cam = event.getCamera();
        Vec3 liveCamFwd = new Vec3(cam.getLookVector()).normalize();
        Vec3 liveCamUp = new Vec3(cam.getUpVector()).normalize();
        Vec3 liveCamRight = liveCamFwd.cross(liveCamUp).normalize();
        float density = ClientConfig.getVfxDensityMultiplier();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        int maxDrops = Math.round(132 * density);
        boolean halos = false;
        for (ActiveWritingVfx w : WRITINGS) {
            if (w.targetEntityId < 0 || mc.level == null) continue;
            Entity target = mc.level.getEntity(w.targetEntityId);
            if (target == null || !target.isAlive()) continue;
            Vec3 feet = target.getPosition(pt);
            if (feet.distanceToSqr(camPos) > 128 * 128) continue;
            if (target != mc.player || !mc.options.getCameraType().isFirstPerson()) {
                w.lastTarget = feet.add(0, Math.min(9, target.getBbHeight() * 0.75 + 1.2), 0);
            }
            if (!halos) {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                halos = true;
            }
            long elapsed = now - w.startMs;
            float fade = 1 - smoothstep(0, w.surgeDurationMs, elapsed - w.writeDurationMs);
            float rad = Mth.clamp(target.getBbWidth() * 1.75f, 1.2f, 10.0f);
            int rgb = w.spell.primaryGlowColor();
            pose.pushPose();
            try {
                pose.translate(feet.x - camPos.x, feet.y + 0.06 - camPos.y, feet.z - camPos.z);
                emitGroundTexturedQuad(bb, pose.last().pose(), rad, (rgb >> 16) & 255, (rgb >> 8) & 255,
                        rgb & 255, Math.round(145 * fade));
            } finally {
                pose.popPose();
            }
        }
        if (halos) ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), ShaderCompatBridge.VfxRenderMode.ADDITIVE);

        RenderSystem.disableDepthTest();
        try {
            for (ActiveWritingVfx w : WRITINGS) {
                long elapsed = now - w.startMs;
                float writeProg = Mth.clamp(elapsed / (float) w.writeDurationMs, 0.0f, 1.0f);
                Player caster = mc.level.getPlayerByUUID(w.casterUuid);
                boolean isLocalCaster = caster != null && firstPerson(mc, caster);
                int handSign = caster == null ? 1 : BrushFrame.side(caster.getMainArm(), brushHand(caster));
                double distanceSq = isLocalCaster ? 0 : camPos.distanceToSqr(w.origin);
                if (distanceSq > 128 * 128) continue;
                float detail = !isLocalCaster && (distanceSq > 32 * 32 || WRITINGS.size() > 5)
                        ? Math.min(0.4f, density) : density;

                boolean isSkyDeath = w.spell == AuthorCalligraphySpell.DEATH
                        && w.targetEntityId < 0
                        && w.customText.contains("天穹");
                Vec3 startCenter = isLocalCaster
                        ? camPos.add(liveCamFwd.scale(isSkyDeath ? 24 : 2.85)).add(liveCamUp.scale(isSkyDeath ? 2.4 : .32))
                        : BrushFrame.writingCenter(w.origin, w.forwardVec, w.upVec, isSkyDeath);
                Vec3 basisR = isLocalCaster ? liveCamRight
                        : BrushFrame.readingRight(w.rightVec, w.forwardVec, startCenter, camPos);
                Vec3 basisU = isLocalCaster ? liveCamUp : w.upVec;

                float surgeFrac = elapsed <= w.writeDurationMs
                        ? 0.0f
                        : Mth.clamp((elapsed - w.writeDurationMs) / (float) w.surgeDurationMs, 0.0f, 1.0f);

                Vec3 renderCenter = startCenter;
                float alpha = 1.0f;
                float glyphScale = isSkyDeath ? 4.6f
                        : ((w.spell == AuthorCalligraphySpell.DEATH && w.targetEntityId >= 0)
                                ? (isLocalCaster ? 1.25f : 1.45f)
                                : (isLocalCaster ? 0.72f : 0.88f));

                float writingScale = glyphScale;
                if (surgeFrac > 0.0f) {
                    float moveFrac = smoothstep(0.22f, 1.0f, surgeFrac);
                    if (!isSkyDeath) {
                        Vec3 destination = w.lastTarget != null
                                ? w.lastTarget
                                : startCenter.add((isLocalCaster ? liveCamFwd : w.forwardVec).scale(3.8));
                        renderCenter = CalligraphyInkArt.flight(startCenter, destination, basisR, basisU, moveFrac);
                        CalligraphyInkArt.trail(pose.last().pose(), camPos, startCenter, destination, basisR,
                                basisU, moveFrac, w.spell.primaryGlowColor(), detail);
                    }
                    glyphScale *= (1.0f + 0.08f * smoothstep(0.0f, 0.25f, surgeFrac) - (isSkyDeath ? 0.16f : 0.52f) * moveFrac);
                    alpha = Mth.clamp(1.0f - smoothstep(isSkyDeath ? 0.65f : 0.45f, 1.0f, surgeFrac), 0.0f, 1.0f);
                }

                // Freeze the translated name while writing. The target can disappear on spell impact.
                if (w.localizedText == null) {
                    w.localizedText = !w.script.annotation && !w.customText.isEmpty()
                            ? DynamicCalligraphyTextCache.resolveDisplayText(mc, w.customText, w.targetEntityId) : "";
                }
                DynamicCalligraphyTextCache.TextEntry dynEntry = w.localizedText.isEmpty()
                        ? null : DynamicCalligraphyTextCache.getOrCreate(w.localizedText);
                if (dynEntry != null && isLocalCaster && !isSkyDeath) {
                    float screenRatio = mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getHeight());
                    float maxWidth = Math.max(0.8f, screenRatio * 1.48f);
                    float fit = Math.min(1.0f, maxWidth / (0.52f * dynEntry.aspectRatio() * 1.25f));
                    glyphScale *= fit;
                    writingScale *= fit;
                }

                AuthorCalligraphySpell.StrokeSample sample = w.script.sample(writeProg);
                if (writeProg < 0.99f && INK_DROPLETS.size() < maxDrops && now - w.lastDropletSpawnMs >= 36 / detail) {
                    Vec3 tipPos = null;
                    if (dynEntry != null) {
                        float halfW = 0.52f * glyphScale * dynEntry.aspectRatio();
                        float ux = Mth.lerp(writeProg, -halfW, halfW);
                        float uy = Mth.sin(writeProg * 14.0f) * 0.14f * glyphScale;
                        tipPos = renderCenter.add(basisR.scale(ux)).add(basisU.scale(uy));
                    } else {
                        AuthorCalligraphySpell.StrokeSample tip = sample;
                        if (tip.penDown()) {
                            tipPos = renderCenter.add(basisR.scale(tip.x() * glyphScale))
                                    .add(basisU.scale(tip.y() * glyphScale));
                        }
                    }
                    if (tipPos != null) {
                        w.lastDropletSpawnMs = now;
                        SplittableRandom rng = new SplittableRandom(now ^ w.startMs);
                        Vec3 dVel = basisR.scale((rng.nextDouble() - 0.5) * 0.5)
                                .add(basisU.scale((rng.nextDouble() - 0.35) * 0.4 - 0.28));
                        INK_DROPLETS.add(new InkDroplet(tipPos, dVel, 460L + rng.nextLong(240L),
                                0.055f + (float) rng.nextDouble() * 0.045f, 22, 18, 26));
                    }
                }

                pose.pushPose();
                try {
                    // The page is depth-independent. Preserve its projection while keeping
                    // shader-pack distance fog off the ink. The nib and ash stay in world units.
                    if (isSkyDeath && ShaderCompatBridge.isShaderPackActive()) {
                        float factor = (float) Math.min(1.0, 5.0 / Math.max(1.0, renderCenter.distanceTo(camPos)));
                        pose.scale(factor, factor, factor);
                    }
                    pose.translate(renderCenter.x - camPos.x, renderCenter.y - camPos.y, renderCenter.z - camPos.z);
                    Matrix4f mat = pose.last().pose();

                    RenderSystem.defaultBlendFunc();
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    float driftPhase = (now % 60000L) * 0.0008f;
                    float mistSpread = dynEntry != null ? glyphScale * 1.45f : glyphScale;
                    float inkAwakening = smoothstep(0.0f, 0.22f, writeProg);
                    for (int m = 0; m < 5; m++) {
                        float ma = (m / 5.0f) * Mth.TWO_PI + driftPhase;
                        float mx = Mth.cos(ma) * mistSpread * 0.55f;
                        float my = Mth.sin(ma * 1.2f) * glyphScale * 0.32f;
                        Vec3 cPos = basisR.scale(mx).add(basisU.scale(my));
                        emitPlaneTexturedQuad(bb, mat, cPos, basisR, basisU,
                                mistSpread * 1.15f, ma * 0.4f, 16, 14, 18, Math.round(45 * alpha * inkAwakening));
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);

                    Matrix4f page = CalligraphyInkArt.writingPlane(mat, basisR, basisU, glyphScale);
                    float banner = dynEntry == null ? 0 : 0.52f * dynEntry.aspectRatio();
                    CalligraphyInkArt.write(page, w.script, w.spell, banner, writeProg, surgeFrac, alpha, detail, w.phase);
                    int rimCol = w.spell.primaryGlowColor();
                    int rr = (rimCol >> 16) & 0xFF;
                    int rg = (rimCol >> 8) & 0xFF;
                    int rb = rimCol & 0xFF;

                    if (dynEntry != null) {
                        float halfH = 0.52f * glyphScale;
                        float fullHalfW = halfH * dynEntry.aspectRatio();
                        float curMaxX = Mth.lerp(writeProg, -fullHalfW, fullHalfW);
                        if (writeProg > 0.01f) {
                            // Shader packs replace additive blending with their own text blend.
                            // Use an opaque mineral stroke on the ink wash in that pass.
                            boolean packed = ShaderCompatBridge.isShaderPackActive();
                            RenderSystem.defaultBlendFunc();
                            RenderSystem.setShaderTexture(0, dynEntry.textureId());
                            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                            emitDynamicTextBanner(bb, mat, basisR, basisU, -fullHalfW, curMaxX, halfH, writeProg,
                                    16, 14, 18, Math.round(250 * alpha));
                            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);

                            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                            emitDynamicTextBanner(bb, mat, basisR, basisU, -fullHalfW, curMaxX, halfH * 1.04f, writeProg,
                                    packed ? 255 : rr, packed ? 235 : rg, packed ? 194 : rb,
                                    Math.round((packed ? 248 : 135) * alpha));
                            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                                    Meshes.end(bb), ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);
                        }
                    }
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getLensingHaloId());
                    bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    if (dynEntry != null && w.spell == AuthorCalligraphySpell.DEATH && writeProg > 0.55f) {
                        float halfH = 0.52f * glyphScale;
                        float fullHalfW = halfH * dynEntry.aspectRatio();
                        float deathAccent = smoothstep(0.55f, 0.85f, writeProg);
                        float verdictX = Mth.lerp(0.76f, -fullHalfW, fullHalfW);
                        Vec3 sealAuraPos = basisR.scale(verdictX);
                        emitPlaneTexturedQuad(bb, mat, sealAuraPos, basisR, basisU,
                                0.48f * glyphScale, 0f, 148, 34, 30, Math.round(72 * alpha * deathAccent));
                    }
                    Vec3 activeTipPos = null;
                    Vec3 camToward = isLocalCaster ? liveCamFwd.scale(-1.0) : w.forwardVec.scale(-1.0);
                    if (elapsed < w.writeDurationMs) {
                        if (dynEntry != null) {
                            float fullHalfW = 0.52f * glyphScale * dynEntry.aspectRatio();
                            float ux = Mth.lerp(writeProg, -fullHalfW, fullHalfW);
                            float uy = Mth.sin(writeProg * 14.0f) * 0.14f * glyphScale;
                            activeTipPos = basisR.scale(ux).add(basisU.scale(uy));
                            emitPlaneTexturedQuad(bb, mat, activeTipPos, basisR, basisU,
                                    0.24f * glyphScale, 0f, 255, 232, 185, Math.round(220 * alpha));
                        } else {
                            activeTipPos = basisR.scale(sample.x() * glyphScale).add(basisU.scale(sample.y() * glyphScale));
                            if (!sample.penDown()) {
                                // Lift over the paper on the return stroke instead of blinking the whole pen off.
                                int i = sample.activeStrokeIndex();
                                if (i + 1 < w.script.strokes.length) {
                                    float from = w.script.strokes[i].end;
                                    float to = w.script.strokes[i + 1].start;
                                    float t = Mth.clamp((writeProg - from) / Math.max(1e-6f, to - from), 0, 1);
                                    activeTipPos = activeTipPos.add(camToward.scale(0.13 * glyphScale * Mth.sin(Mth.PI * t)));
                                }
                            } else {
                                emitPlaneTexturedQuad(bb, mat, activeTipPos, basisR, basisU,
                                        0.22f * glyphScale, 0f, 255, 232, 185, Math.round(210 * alpha));
                            }
                        }
                    }
                    float sx = CalligraphyInkArt.sealX(w.script, w.spell, banner);
                    if (surgeFrac > 0.0f) {
                        Vec3 sealCenter = basisR.scale(sx * glyphScale).add(basisU.scale(-0.68f * glyphScale));
                        if (surgeFrac < 0.35f) {
                            float flash = 1.0f - (surgeFrac / 0.35f);
                            emitPlaneTexturedQuad(bb, mat, sealCenter, basisR, basisU,
                                    (0.32f + surgeFrac * 1.4f) * glyphScale, 0f, 225, 90, 70, Math.round(160 * flash));
                        }
                    }
                    com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                            Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);

                    if (activeTipPos != null) {
                        float lean = dynEntry == null && sample.penDown() ? 0.22f : 0.0f;
                        Vec3 brushAxis = basisR.scale(0.44 * handSign - sample.dx() * lean)
                                .add(basisU.scale(0.84 - sample.dy() * lean))
                                .add(camToward.scale(0.32 + 0.09 * Mth.sin(writeProg * 7.0f))).normalize();
                        Vec3 brushPerpA = brushAxis.cross(camToward);
                        if (brushPerpA.lengthSqr() < 1e-5) {
                            brushPerpA = basisR.scale(-0.88).add(basisU.scale(0.48));
                        }
                        brushPerpA = brushPerpA.normalize();
                        Vec3 brushPerpB = brushAxis.cross(brushPerpA).normalize();
                        float s = glyphScale;
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.setShader(GameRenderer::getPositionColorShader);
                        bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                        emitCalligraphyBrush(bb, mat, activeTipPos, brushAxis, brushPerpA, brushPerpB, s, alpha);
                        com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                                Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);
                        BRUSHES.drawn(w.casterUuid, renderCenter.add(activeTipPos));
                    }

                    CalligraphyInkArt.stamp(page, sx, surgeFrac, alpha);
                } finally {
                    pose.popPose();
                }

                // The first flakes arrive after the last stroke. Carry the same nib back to
                // the hand during that gap, independent of the stamp and the departing text.
                if (elapsed >= w.writeDurationMs && caster != null && w.spell == AuthorCalligraphySpell.DEATH
                        && dynEntry != null && brushHand(caster) != null) {
                    Vec3 end = startCenter.subtract(camPos)
                            .add(basisR.scale(.52f * writingScale * dynEntry.aspectRatio()))
                            .add(basisU.scale(Mth.sin(14f) * .14f * writingScale));
                    float t = smoothstep(0, 460, elapsed - w.writeDurationMs);
                    renderReceiver(mc, pose, camPos, pt, caster, 1f, end, writingScale, t);
                }
            }

            for (UUID id : BRUSHES.receivers()) {
                renderReceivingBrush(mc, pose, camPos, pt, id, 1f);
            }

            if (!INK_DROPLETS.isEmpty()) {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                Matrix4f idMat = pose.last().pose();
                for (InkDroplet d : INK_DROPLETS) {
                    float t = Mth.clamp((now - d.startMs) / (float) d.lifeMs, 0.0f, 1.0f);
                    Vec3 pos = d.basePos.add(d.vel.scale(t)).add(0.0, -0.35 * t * t, 0.0).subtract(camPos);
                    float sz = d.size * (1.0f + t * 0.45f);
                    int a = Math.round(170 * (1.0f - t));
                    emitPlaneTexturedQuad(bb, idMat, pos, liveCamRight, liveCamUp, sz, t * 1.5f, d.r, d.g, d.b, a);
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);
            }
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    // ---------- Torn void surface ----------

    private static final int FISSURE_SLICES = 42;

    private static float fissureYawDeg(Vec3 camPos, double rx, double rz) {
        return (float) (Math.atan2(camPos.x - rx, camPos.z - rz) * Mth.RAD_TO_DEG);
    }

    private static float fissureHalfWidth(int i, float baseHalfW, float timeSec, long seed) {
        float u = i / (float) FISSURE_SLICES;
        float env = Mth.sin(u * Mth.PI);
        float jagged = 1.0f + 0.19f * Mth.sin(i * 0.72f + timeSec * 1.4f + (seed & 0xF))
                + 0.11f * Mth.cos(i * 1.24f - timeSec * 1.7f) + 0.22f * (shardHash(seed, i, 1) - 0.5f);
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

    /** The slit has its own irregular profile. Both walls and the suspended grains use
     * identical samples, so the grains stay inside the opening as it pinches closed. */
    private static void emitVoidInterior(BufferBuilder bb, Matrix4f mat, float scale,
                                         float time, long seed, float alpha) {
        int opacity = Math.round(251 * alpha);
        for (int i = 0; i < FISSURE_SLICES; i++) {
            float y0 = (22f * i / FISSURE_SLICES - 11f) * scale;
            float y1 = (22f * (i + 1) / FISSURE_SLICES - 11f) * scale;
            float x0 = fissureShiftX(i, scale, time);
            float x1 = fissureShiftX(i + 1, scale, time);
            float w0 = fissureHalfWidth(i, scale * 2.55f, time, seed);
            float w1 = fissureHalfWidth(i + 1, scale * 2.55f, time, seed);
            for (int side = -1; side <= 1; side += 2) {
                int low = side > 0 ? 18 : 27;
                Meshes.vertex(bb, mat, x0, y0, -.45f * scale).setColor(2, 3, 7, opacity);
                Meshes.vertex(bb, mat, x1, y1, -.45f * scale).setColor(2, 3, 7, opacity);
                Meshes.vertex(bb, mat, x1 + side * w1, y1, 0).setColor(low, low + 5, low + 14, opacity);
                Meshes.vertex(bb, mat, x0 + side * w0, y0, 0).setColor(low, low + 5, low + 14, opacity);
            }
            for (int j = 0; j < 3; j++) {
                int k = i * 3 + j;
                float d = shardHash(seed, k, 2);
                float y = Mth.lerp(d, y0, y1);
                float s = shardHash(seed, k, 3) * 2f - 1f;
                float fraction = .78f * s + .09f * Mth.sin(time * 1.7f + 5f * d + k);
                float x = Mth.lerp(d, x0, x1) + Mth.lerp(d, w0, w1) * fraction;
                float z = scale * (.08f + .26f * d);
                float r = scale * (.009f + .024f * shardHash(seed, k, 4));
                int a = Math.round(alpha * (87 + 73 * Mth.sin(time * (1 + d) + k)));
                Meshes.vertex(bb, mat, x-r, y-r, z).setColor(207, 214, 221, a);
                Meshes.vertex(bb, mat, x+r, y-r, z).setColor(207, 214, 221, a);
                Meshes.vertex(bb, mat, x+r, y+r, z).setColor(207, 214, 221, a);
                Meshes.vertex(bb, mat, x-r, y+r, z).setColor(207, 214, 221, a);
            }
        }
    }

    private static void renderBanishRifts(Minecraft mc, RenderLevelStageEvent event,
                                          PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = null;
        Camera cam = event.getCamera();
        Vec3 camDirNorm = new Vec3(cam.getLookVector()).normalize();
        // Use the age of the cast for motion, independent of the wall-clock minute.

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
            float timeSec = (now - rift.startMs) * .001f;

            pose.pushPose();
            try {
                pose.translate(rift.x - camPos.x, rift.y - camPos.y, rift.z - camPos.z);

                RenderSystem.defaultBlendFunc();
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
                Matrix4f fissureMat = pose.last().pose();
                emitVoidInterior(bb, fissureMat, s, timeSec, rift.seed, alpha);
                emitFissureEdgeBand(bb, fissureMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.79f, 1.47f, 0.015f, 12, 13, 19, Math.round(220 * alpha));
                pose.popPose();
                if (rift.targetEntityId >= 0 && mc.level != null && p < 0.93f) {
                    Entity target = mc.level.getEntity(rift.targetEntityId);
                    if (target != null && !target.isRemoved()) {
                        Vec3 relTarget = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)
                                .subtract(rift.x, rift.y, rift.z);
                        emitMonochromeSuctionFilaments(bb, pose.last().pose(), relTarget, camDirNorm,
                                timeSec * 3.6f, 0.09f, alpha, 4, 18, 7, 8, 15, 184);
                    }
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

                // A muted grazing reflection follows the changing contour.
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
                Matrix4f rimMat = pose.last().pose();
                emitFissureEdgeBand(bb, rimMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.77f, 1.31f, 0.025f, 114, 136, 154, Math.round(58 * alpha));
                emitFissureEdgeBand(bb, rimMat, 22.0f * s, 2.55f * s, timeSec, rift.seed,
                        0.94f, 1.04f, 0.032f, 190, 201, 207, Math.round(134 * alpha));
                pose.popPose();
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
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
            Meshes.vertex(bb, mat, cx0 - w0 * outerFrac, y0, zOff).setColor(r, g, b, 0);
            Meshes.vertex(bb, mat, cx0 - w0 * innerFrac, y0, zOff).setColor(r, g, b, a);
            Meshes.vertex(bb, mat, cx1 - w1 * innerFrac, y1, zOff).setColor(r, g, b, a);
            Meshes.vertex(bb, mat, cx1 - w1 * outerFrac, y1, zOff).setColor(r, g, b, 0);

            // Right rim
            Meshes.vertex(bb, mat, cx0 + w0 * innerFrac, y0, zOff).setColor(r, g, b, a);
            Meshes.vertex(bb, mat, cx0 + w0 * outerFrac, y0, zOff).setColor(r, g, b, 0);
            Meshes.vertex(bb, mat, cx1 + w1 * outerFrac, y1, zOff).setColor(r, g, b, 0);
            Meshes.vertex(bb, mat, cx1 + w1 * innerFrac, y1, zOff).setColor(r, g, b, a);
        }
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
                Meshes.vertex(bb, mat, (float) (prev.x - side.x), (float) (prev.y - side.y), (float) (prev.z - side.z))
                        .setColor(r, g, b, a);
                Meshes.vertex(bb, mat, (float) (prev.x + side.x), (float) (prev.y + side.y), (float) (prev.z + side.z))
                        .setColor(r, g, b, a);
                Meshes.vertex(bb, mat, (float) (cur.x + side.x), (float) (cur.y + side.y), (float) (cur.z + side.z))
                        .setColor(r, g, b, a);
                Meshes.vertex(bb, mat, (float) (cur.x - side.x), (float) (cur.y - side.y), (float) (cur.z - side.z))
                        .setColor(r, g, b, a);
                prev = cur;
            }
        }
    }


    // ---------- High-Altitude Storm Breach, Mountain Vapor & Rolling Pyroclastic Wall (46x42x46 Scale) ----------

    private static void renderMountainAtmosphereAndImpact(RenderLevelStageEvent event,
                                                          PoseStack pose, Vec3 camPos, long now) {
        BufferBuilder bb = null;
        Quaternionf camRot = event.getCamera().rotation();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        for (ActiveFallingMountainVfx m : MOUNTAINS) {
            float t = Mth.clamp((now - m.startMs) / (float) m.durationMs, 0.0f, 1.0f);
            float eased = 0.08f * t + 0.92f * t * t * t;
            double skySealY = m.startY + 14.0;
            float fade = t < 0.88f ? smoothstep(0.0f, 0.12f, t) : smoothstep(1.0f, 0.88f, t);

            // A broken cloud bank remains above the descending peak.
            pose.pushPose();
            try {
                pose.translate(m.impactX - camPos.x, skySealY - camPos.y, m.impactZ - camPos.z);
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int c = 0; c < 34; c++) {
                    float ang = shardHash(m.seed, c, 14) * Mth.TWO_PI;
                    float rad = 22f + shardHash(m.seed, c, 15) * 17f + t * 7.5f;
                    float cy = (shardHash(m.seed, c, 16) - .5f) * 16f;
                    float sz = 8.5f + shardHash(m.seed, c, 17) * 11f;
                    boolean darkCloud = shardHash(m.seed, c, 18) < .67f;
                    int r = darkCloud ? 64 : 185;
                    int g = darkCloud ? 68 : 188;
                    int b = darkCloud ? 78 : 196;
                    pose.pushPose();
                    pose.translate(Math.cos(ang) * rad, cy, Math.sin(ang) * rad);
                    pose.mulPose(camRot);
                    emitVerticalTexturedQuad(bb, pose.last().pose(), sz, r, g, b, Math.round(110 * fade));
                    pose.popPose();
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            } finally {
                pose.popPose();
            }


            // 3. Soft Feathered Colossal Ground Shadow beneath 46x46 massif
            pose.pushPose();
            try {
                pose.translate(m.impactX - camPos.x, m.impactY + 0.08 - camPos.y, m.impactZ - camPos.z);
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getVoidCoreId());
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                emitGroundTexturedQuad(bb, pose.last().pose(), 29.0f - 5.0f * eased, 255, 255, 255, Math.round(60 + 151 * eased));
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
            } finally {
                pose.popPose();
            }
        }

        // Fine dust rises behind the leading, terrain-following grit front.
        for (ActiveImpactRingVfx ring : IMPACT_RINGS) {
            float t = Mth.clamp((now - ring.startMs) / (float) ring.durationMs, 0.0f, 1.0f);
            float easeOut = 1.0f - (1.0f - t) * (1.0f - t);
            float fade = 1.0f - smoothstep(0.17f, 0.76f, t);
            if (fade <= .01f) continue;

            pose.pushPose();
            try {
                pose.translate(ring.x - camPos.x, ring.y + 0.14 - camPos.y, ring.z - camPos.z);

                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderTexture(0, CalligraphyVfxTextures.getSmokeCloudId());
                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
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

                RenderSystem.depthMask(false);
                int puffCount = Math.max(14, Math.round(43 * com.abovethememe.config.ClientConfig.getVfxDensityMultiplier()));
                for (int i = 0; i < puffCount; i++) {
                    float ang = shardHash(ring.seed, i, 8) * Mth.TWO_PI;
                    float band = shardHash(ring.seed, i, 9);
                    float rad = Mth.lerp(easeOut, 15.0f + band * 4.0f, 36.0f + band * 16.0f);
                    float yRise = Mth.lerp(easeOut, 1.2f + band * 1.0f, 4.5f + (1.0f - band) * 7.5f);
                    float sz = Mth.lerp(easeOut, 5.1f, 7.2f + (1.0f - band) * 2.7f);
                    float gap = .48f + .52f * shardHash(ring.seed, i, 10);
                    int a = Math.round(94 * fade * gap * (1.0f - .23f * band));
                    pose.pushPose();
                    pose.translate(Math.cos(ang) * rad, yRise, Math.sin(ang) * rad);
                    pose.mulPose(camRot);
                    emitVerticalTexturedQuad(bb, pose.last().pose(), sz, r, g, b, a);
                    pose.popPose();
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);

            } finally {
                pose.popPose();
            }
        }
    }

    // ---------- Textured Mitered Calligraphy Ribbon & Billboard Quad Emitters ----------

    private static void emitVerticalTexturedQuad(BufferBuilder bb, Matrix4f mat, float halfSize,
                                                 int r, int g, int b, int a) {
        Meshes.vertex(bb, mat, -halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(0f, 0f);
        Meshes.vertex(bb, mat, halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(1f, 0f);
        Meshes.vertex(bb, mat, halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(1f, 1f);
        Meshes.vertex(bb, mat, -halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(0f, 1f);
    }

    private static void emitGroundTexturedQuad(BufferBuilder bb, Matrix4f mat, float halfSize,
                                               int r, int g, int b, int a) {
        Meshes.vertex(bb, mat, -halfSize, 0f, -halfSize).setColor(r, g, b, a).setUv(0f, 0f);
        Meshes.vertex(bb, mat, halfSize, 0f, -halfSize).setColor(r, g, b, a).setUv(1f, 0f);
        Meshes.vertex(bb, mat, halfSize, 0f, halfSize).setColor(r, g, b, a).setUv(1f, 1f);
        Meshes.vertex(bb, mat, -halfSize, 0f, halfSize).setColor(r, g, b, a).setUv(0f, 1f);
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

        Meshes.vertex(bb, mat, (float) p0.x, (float) p0.y, (float) p0.z).setColor(r, g, b, a).setUv(0f, 0f);
        Meshes.vertex(bb, mat, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, a).setUv(1f, 0f);
        Meshes.vertex(bb, mat, (float) p2.x, (float) p2.y, (float) p2.z).setColor(r, g, b, a).setUv(1f, 1f);
        Meshes.vertex(bb, mat, (float) p3.x, (float) p3.y, (float) p3.z).setColor(r, g, b, a).setUv(0f, 1f);
    }

    private static void emitCalligraphyBrush(BufferBuilder bb, Matrix4f mat, Vec3 activeTipPos,
                                               Vec3 brushAxis, Vec3 brushPerpA, Vec3 brushPerpB, float s, float alpha) {
        // Sculpted 3D 10-sided revolved Calligraphy Brush: ink bristle cone -> carved brass ferrule -> lacquered shaft + finial
        emitBrushCylinder3D(bb, mat, activeTipPos, brushAxis, brushPerpA, brushPerpB,
                0.0f, 0.21f * s, 0.004f * s, 0.032f * s, 10,
                14, 14, 18, Math.round(235 * alpha), 192, 180, 152, Math.round(220 * alpha));
        emitBrushCylinder3D(bb, mat, activeTipPos, brushAxis, brushPerpA, brushPerpB,
                0.21f * s, 0.28f * s, 0.033f * s, 0.034f * s, 10,
                158, 128, 72, Math.round(235 * alpha), 132, 106, 56, Math.round(235 * alpha));
        emitBrushCylinder3D(bb, mat, activeTipPos, brushAxis, brushPerpA, brushPerpB,
                0.28f * s, 0.94f * s, 0.027f * s, 0.016f * s, 10,
                28, 22, 24, Math.round(225 * alpha), 18, 16, 20, Math.round(135 * alpha));
        emitBrushCylinder3D(bb, mat, activeTipPos, brushAxis, brushPerpA, brushPerpB,
                0.94f * s, 1.02f * s, 0.022f * s, 0.005f * s, 10,
                146, 120, 68, Math.round(180 * alpha), 90, 74, 42, Math.round(90 * alpha));
    }

    /** The writing brush turns back to receive the residue. The same anchor drives all ash paths. */
    private static void renderReceivingBrush(Minecraft mc, PoseStack pose, Vec3 camera, float pt, UUID caster, float alpha) {
        if (alpha < .01f || mc.level == null || mc.player == null || BRUSHES.tip(caster) != null) return;
        var p = mc.level.getPlayerByUUID(caster);
        if (p == null || brushHand(p) == null) return;
        renderReceiver(mc, pose, camera, pt, p, alpha, null, 0, 1);
    }

    private static void renderReceiver(Minecraft mc, PoseStack pose, Vec3 camera, float pt, Player p,
                                       float alpha, @Nullable Vec3 from, float startScale, float t) {
        UUID caster = p.getUUID();
        boolean local = firstPerson(mc, p);
        Vec3 tip = getCasterBrushTipWorldPos(mc, caster, pt);
        if (tip == null) return;
        Vec3 origin = tip.subtract(camera);
        if (origin.lengthSqr() < .03 || origin.lengthSqr() > 70*70) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 forward = local ? new Vec3(cam.getLookVector()) : p.getViewVector(pt);
        Vec3 up = local ? new Vec3(cam.getUpVector()) : new Vec3(0,1,0);
        Vec3 side = forward.cross(up).normalize();
        if (side.lengthSqr() < .001) side = new Vec3(1,0,0);
        int hand = BrushFrame.side(p.getMainArm(), brushHand(p));
        Vec3 axis = side.scale(.58*hand).subtract(up.scale(.63)).subtract(forward.scale(.48)).normalize();
        float scale = local ? .41f : .84f;
        if (from != null && t < 1) {
            float travel = local ? BrushFrame.travel(t, from.dot(forward), origin.dot(forward)) : t;
            origin = from.lerp(origin, travel);
            scale = Mth.lerp(travel, startScale, scale);
            Vec3 writingAxis = side.scale(.44 * hand).add(up.scale(.84))
                    .subtract(forward.scale(.32 + .09 * Mth.sin(7))).normalize();
            axis = writingAxis.lerp(axis, t).normalize();
        }
        Vec3 u = axis.cross(up).normalize();
        Vec3 v = axis.cross(u).normalize();
        BufferBuilder bb = null;
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        emitCalligraphyBrush(bb,pose.last().pose(),origin,axis,u,v,scale,alpha);
        com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb),
                com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
        BRUSHES.drawn(caster, camera.add(origin));
    }

    private static void emitBrushCylinder3D(BufferBuilder bb, Matrix4f mat, Vec3 origin,
                                            Vec3 axis, Vec3 perpA, Vec3 perpB,
                                            float d0, float d1, float r0, float r1, int sides,
                                            int cr0, int cg0, int cb0, int a0,
                                            int cr1, int cg1, int cb1, int a1) {
        Vec3 c0 = origin.add(axis.scale(d0));
        Vec3 c1 = origin.add(axis.scale(d1));
        Vec3 lightDir = new Vec3(0.35, 0.85, 0.42).normalize();
        for (int k = 0; k < sides; k++) {
            float th0 = (k / (float) sides) * Mth.TWO_PI;
            float th1 = ((k + 1) / (float) sides) * Mth.TWO_PI;
            Vec3 n0 = perpA.scale(Mth.cos(th0)).add(perpB.scale(Mth.sin(th0))).normalize();
            Vec3 n1 = perpA.scale(Mth.cos(th1)).add(perpB.scale(Mth.sin(th1))).normalize();
            Vec3 midN = n0.add(n1).normalize();
            float shade = 0.62f + 0.38f * Mth.clamp((float) midN.dot(lightDir) * 0.5f + 0.5f, 0.0f, 1.0f);

            int rr0 = Math.min(255, Math.round(cr0 * shade));
            int gg0 = Math.min(255, Math.round(cg0 * shade));
            int bb0 = Math.min(255, Math.round(cb0 * shade));
            int rr1 = Math.min(255, Math.round(cr1 * shade));
            int gg1 = Math.min(255, Math.round(cg1 * shade));
            int bb1 = Math.min(255, Math.round(cb1 * shade));

            Vec3 p0a = c0.add(n0.scale(r0));
            Vec3 p0b = c0.add(n1.scale(r0));
            Vec3 p1b = c1.add(n1.scale(r1));
            Vec3 p1a = c1.add(n0.scale(r1));

            Meshes.vertex(bb, mat, (float) p0a.x, (float) p0a.y, (float) p0a.z).setColor(rr0, gg0, bb0, a0);
            Meshes.vertex(bb, mat, (float) p0b.x, (float) p0b.y, (float) p0b.z).setColor(rr0, gg0, bb0, a0);
            Meshes.vertex(bb, mat, (float) p1b.x, (float) p1b.y, (float) p1b.z).setColor(rr1, gg1, bb1, a1);
            Meshes.vertex(bb, mat, (float) p1a.x, (float) p1a.y, (float) p1a.z).setColor(rr1, gg1, bb1, a1);
        }
    }

    private static void emitDynamicTextBanner(BufferBuilder bb, Matrix4f mat,
                                              Vec3 rightVec, Vec3 upVec,
                                              float minX, float maxX, float halfH, float maxU,
                                              int r, int g, int b, int a) {
        Vec3 bl = rightVec.scale(minX).subtract(upVec.scale(halfH));
        Vec3 br = rightVec.scale(maxX).subtract(upVec.scale(halfH));
        Vec3 tr = rightVec.scale(maxX).add(upVec.scale(halfH));
        Vec3 tl = rightVec.scale(minX).add(upVec.scale(halfH));
        // NativeImage top row is v = 0, bottom row is v = 1
        Meshes.vertex(bb, mat, (float) bl.x, (float) bl.y, (float) bl.z).setColor(r, g, b, a).setUv(0f, 1f);
        Meshes.vertex(bb, mat, (float) br.x, (float) br.y, (float) br.z).setColor(r, g, b, a).setUv(maxU, 1f);
        Meshes.vertex(bb, mat, (float) tr.x, (float) tr.y, (float) tr.z).setColor(r, g, b, a).setUv(maxU, 0f);
        Meshes.vertex(bb, mat, (float) tl.x, (float) tl.y, (float) tl.z).setColor(r, g, b, a).setUv(0f, 0f);
    }

    private static boolean shouldRenderMountainReticle(Minecraft mc) {
        if (System.currentTimeMillis() < resumeMountainPreview) return false;
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null || DesktopWalkController.isActive()) {
            return false;
        }
        ItemStack main = mc.player.getMainHandItem();
        if (main.getItem() instanceof AuthorBrushItem && AuthorCalligraphySpell.getSelected(main) == AuthorCalligraphySpell.MOUNTAIN) {
            return true;
        }
        ItemStack off = mc.player.getOffhandItem();
        return off.getItem() instanceof AuthorBrushItem && AuthorCalligraphySpell.getSelected(off) == AuthorCalligraphySpell.MOUNTAIN;
    }

    @Nullable
    private static Vec3 resolveClientMountainPreview(Minecraft mc, float partialTick) {
        Player player = mc.player;
        if (player == null || mc.level == null) {
            return null;
        }
        double reach = com.abovethememe.core.authorbrush.AuthorCalligraphyManager.MOUNTAIN_SPELL_RANGE;
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick).normalize();
        Vec3 end = eye.add(look.scale(reach));

        AABB box = player.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.8);
        LivingEntity bestLiving = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Entity e : mc.level.getEntities(player, box)) {
            LivingEntity living = EntityUtils.unwrapLiving(e);
            if (living == null || living == player || !living.isAlive()) {
                continue;
            }
            if (e.getBoundingBox().inflate(0.65).clip(eye, end).isPresent()) {
                double dSq = e.distanceToSqr(eye);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    bestLiving = living;
                }
            }
        }
        if (bestLiving != null) {
            BlockPos gp = snapClientGround(mc, bestLiving.blockPosition(), 10);
            return new Vec3(gp.getX() + 0.5, gp.getY() + 0.12, gp.getZ() + 0.5);
        }

        HitResult hit = player.pick(reach, partialTick, true);
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = bhr.getBlockPos();
            if (!mc.level.hasChunk(bp.getX() >> 4, bp.getZ() >> 4)) {
                bp = clampClientLoaded(mc, player, bp);
            }
            BlockPos gp = mc.level.getBlockState(bp).getCollisionShape(mc.level, bp).isEmpty()
                    ? snapClientGround(mc, bp, 12)
                    : bp.above();
            return new Vec3(gp.getX() + 0.5, gp.getY() + 0.12, gp.getZ() + 0.5);
        }

        Vec3 projected;
        if (look.y < -0.05) {
            double planeY = player.getY() - 2.0;
            double t = Mth.clamp((planeY - eye.y) / look.y, 32.0, 180.0);
            projected = eye.add(look.scale(t));
        } else {
            Vec3 horiz = new Vec3(look.x, 0.0, look.z);
            Vec3 dir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : new Vec3(1.0, 0.0, 0.0);
            projected = player.position().add(dir.scale(72.0));
        }
        BlockPos cand = clampClientLoaded(mc, player, BlockPos.containing(projected));
        int minY = mc.level.getMinBuildHeight() + 1;
        int maxY = mc.level.dimensionType().hasCeiling() ? 122 : mc.level.getMaxBuildHeight() - 2;
        if (!mc.level.dimensionType().hasCeiling() && mc.level.hasChunk(cand.getX() >> 4, cand.getZ() >> 4)) {
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cand.getX(), cand.getZ());
            if (topY > minY && topY < maxY) {
                return new Vec3(cand.getX() + 0.5, topY + 0.12, cand.getZ() + 0.5);
            }
        }
        BlockPos gp = snapClientGround(mc, cand, 32);
        return new Vec3(gp.getX() + 0.5, gp.getY() + 0.12, gp.getZ() + 0.5);
    }

    private static BlockPos clampClientLoaded(Minecraft mc, Player player, BlockPos candidate) {
        if (mc.level == null || mc.level.hasChunk(candidate.getX() >> 4, candidate.getZ() >> 4)) {
            return candidate;
        }
        Vec3 start = player.position();
        Vec3 delta = Vec3.atCenterOf(candidate).subtract(start);
        double total = delta.length();
        if (total < 1.0) {
            return player.blockPosition();
        }
        Vec3 dir = delta.scale(1.0 / total);
        for (double d = total - 12.0; d >= 12.0; d -= 12.0) {
            BlockPos step = BlockPos.containing(start.add(dir.scale(d)));
            if (mc.level.hasChunk(step.getX() >> 4, step.getZ() >> 4)) {
                return step;
            }
        }
        return player.blockPosition();
    }

    private static BlockPos snapClientGround(Minecraft mc, BlockPos start, int maxDrop) {
        if (mc.level == null) {
            return start;
        }
        int minY = mc.level.getMinBuildHeight() + 1;
        BlockPos.MutableBlockPos cur = start.mutable();
        for (int up = 0; up < 4; up++) {
            if (mc.level.getBlockState(cur).getCollisionShape(mc.level, cur).isEmpty()) {
                break;
            }
            cur.move(0, 1, 0);
        }
        for (int down = 0; down < maxDrop && cur.getY() > minY; down++) {
            BlockPos below = cur.below();
            if (!mc.level.getBlockState(below).getCollisionShape(mc.level, below).isEmpty()) {
                return cur.immutable();
            }
            cur.move(0, -1, 0);
        }
        return start;
    }

    private static void renderMountainLandingReticle(Minecraft mc, RenderLevelStageEvent event,
                                                   PoseStack pose, Vec3 camPos, long now) {
        Vec3 target = resolveClientMountainPreview(mc, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (target == null) {
            return;
        }
        float pulse = 0.78f + 0.22f * Mth.sin((now % 60000L) * 0.0042f);
        BufferBuilder bb = null;
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        pose.pushPose();
        try {
            pose.translate(target.x - camPos.x, target.y - camPos.y, target.z - camPos.z);
            Matrix4f mat = pose.last().pose();
            bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            // Outer 22-block footprint ring (46x46 massif preview)
            emitFlatRingQuad(bb, mat, 22.0f, 0.34f, 48, 218, 172, 88, Math.round(110 * pulse));
            // Inner lock-on ring
            emitFlatRingQuad(bb, mat, 3.2f, 0.16f, 24, 245, 208, 128, Math.round(185 * pulse));

            // Center crosshair arms
            float arm = 2.6f;
            float hw = 0.10f;
            int ca = Math.round(190 * pulse);
            Meshes.vertex(bb, mat, -arm, 0.02f, -hw).setColor(250, 220, 145, ca);
            Meshes.vertex(bb, mat, arm, 0.02f, -hw).setColor(250, 220, 145, ca);
            Meshes.vertex(bb, mat, arm, 0.02f, hw).setColor(250, 220, 145, ca);
            Meshes.vertex(bb, mat, -arm, 0.02f, hw).setColor(250, 220, 145, ca);

            Meshes.vertex(bb, mat, -hw, 0.02f, -arm).setColor(250, 220, 145, ca);
            Meshes.vertex(bb, mat, hw, 0.02f, -arm).setColor(250, 220, 145, ca);
            Meshes.vertex(bb, mat, hw, 0.02f, arm).setColor(250, 220, 145, ca);
            Meshes.vertex(bb, mat, -hw, 0.02f, arm).setColor(250, 220, 145, ca);

            // Vertical golden guide pillar visible up to 220 blocks
            float pw = 0.14f;
            float ph = 18.0f;
            int ba = Math.round(145 * pulse);
            Meshes.vertex(bb, mat, -pw, 0f, 0f).setColor(240, 198, 110, ba);
            Meshes.vertex(bb, mat, pw, 0f, 0f).setColor(240, 198, 110, ba);
            Meshes.vertex(bb, mat, pw * 0.4f, ph, 0f).setColor(240, 198, 110, 0);
            Meshes.vertex(bb, mat, -pw * 0.4f, ph, 0f).setColor(240, 198, 110, 0);

            Meshes.vertex(bb, mat, 0f, 0f, -pw).setColor(240, 198, 110, ba);
            Meshes.vertex(bb, mat, 0f, 0f, pw).setColor(240, 198, 110, ba);
            Meshes.vertex(bb, mat, 0f, ph, pw * 0.4f).setColor(240, 198, 110, 0);
            Meshes.vertex(bb, mat, 0f, ph, -pw * 0.4f).setColor(240, 198, 110, 0);

            com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                    Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.ADDITIVE);
        } finally {
            pose.popPose();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void emitFlatRingQuad(BufferBuilder bb, Matrix4f mat, float radius, float halfWidth,
                                         int segments, int r, int g, int b, int a) {
        float rIn = Math.max(0.05f, radius - halfWidth);
        float rOut = radius + halfWidth;
        for (int i = 0; i < segments; i++) {
            float a0 = (i / (float) segments) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segments) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            Meshes.vertex(bb, mat, c0 * rIn, 0f, s0 * rIn).setColor(r, g, b, a);
            Meshes.vertex(bb, mat, c0 * rOut, 0f, s0 * rOut).setColor(r, g, b, a);
            Meshes.vertex(bb, mat, c1 * rOut, 0f, s1 * rOut).setColor(r, g, b, a);
            Meshes.vertex(bb, mat, c1 * rIn, 0f, s1 * rIn).setColor(r, g, b, a);
        }
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}

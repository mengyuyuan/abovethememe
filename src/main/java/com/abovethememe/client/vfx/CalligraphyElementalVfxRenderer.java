package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Pure custom procedural OpenGL client coordinator routing Author's Brush elemental packets and render stages
 * to CalligraphyWaterVfx, CalligraphyLightningVfx, CalligraphyConceptualVfx, and CalligraphyEntityDissolveRenderer.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class CalligraphyElementalVfxRenderer {

    private CalligraphyElementalVfxRenderer() {
    }

    public static void clearAll() {
        BrushImpactRenderer.clear();
        CalligraphyWaterVfx.clearAll();
        CalligraphyLightningVfx.clearAll();
        CalligraphyConceptualVfx.clearAll();
        CalligraphyEntityDissolveRenderer.clearAll();
    }

    public static boolean hasCustomCeiling() {
        long now = System.currentTimeMillis();
        return (CalligraphyLightningVfx.hasActiveCeiling(now) || CalligraphyConceptualVfx.hasActiveCeiling(now))
                && !DesktopWalkController.isActive()
                && !com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
    }

    public static void handlePacket(AuthorCalligraphyVfxPacket msg) {
        BrushImpactRenderer.accept(msg);
        long durMs = Math.max(400L, msg.durationTicks() * 50L);
        if (msg.phase() == AuthorCalligraphyVfxPacket.PHASE_DEATH_ENTITY_ASH
                || msg.phase() == AuthorCalligraphyVfxPacket.PHASE_DEATH_BLOCK_ASH
                || msg.phase() == AuthorCalligraphyVfxPacket.PHASE_DEATH_SKY_WITHER) {
            AuthorCalligraphyRenderer.receiveAsh(msg.casterUuid(), durMs);
        }
        switch (msg.phase()) {
            case AuthorCalligraphyVfxPacket.PHASE_WATER_SUBMERGE -> CalligraphyWaterVfx.addDomain(
                    msg.targetEntityId(), msg.x(), msg.y(), msg.z(),
                    Math.max(16.0f, msg.lookX()), Math.max(18.0f, msg.lookY()),
                    msg.seed(), durMs);

            case AuthorCalligraphyVfxPacket.PHASE_WIND_FLAY -> {
                if (msg.targetEntityId() >= 0) {
                    CalligraphyEntityDissolveRenderer.putEffect(
                            msg.targetEntityId(), CalligraphyEntityDissolveRenderer.MODE_WIND_FLAY,
                            msg.casterUuid(), (msg.durationTicks()-6L)*50L, msg.seed(), msg.lookX(), msg.lookY(), msg.lookZ());
                }
                if (msg.durationTicks() >= 110 && !"@wind:body".equals(msg.customText())) {
                    CalligraphyConceptualVfx.addWindVortex(msg.casterUuid(), msg.x(), msg.y(), msg.z(),
                            msg.lookX(), msg.lookY(), msg.lookZ(), msg.seed(), durMs);
                }
            }

            case AuthorCalligraphyVfxPacket.PHASE_FIRE_ASH -> {
                String cText = msg.customText();
                if (cText != null && cText.startsWith("@fireblock:")) {
                    CalligraphyConceptualVfx.addFireBlockAsh(
                            msg.x(), msg.y(), msg.z(),
                            msg.lookX(), msg.lookY(),
                            msg.seed(), durMs, msg.lookZ(), cText.substring(11));
                } else {
                    boolean contact = com.abovethememe.core.authorbrush.FireContact.TAG.equals(cText);
                    CalligraphyEntityDissolveRenderer.putEffect(
                            msg.targetEntityId(), CalligraphyEntityDissolveRenderer.MODE_FIRE_ASH,
                            msg.casterUuid(), durMs, msg.seed(), contact ? msg.lookX() : -msg.lookX()*.5f,
                            contact ? msg.lookY() : .5f, contact ? msg.lookZ() : -msg.lookZ()*.5f);
                    CalligraphyConceptualVfx.addFireVortex(
                            msg.targetEntityId(), msg.x(), msg.y(), msg.z(), msg.seed(), durMs);
                }
            }

            case AuthorCalligraphyVfxPacket.PHASE_IMPRISON_SYNC -> {
                UUID prisoner = parseUuid(msg.customText());
                CalligraphyConceptualVfx.syncVoidPrison(
                        prisoner, msg.targetEntityId(), msg.x(), msg.y(), msg.z(),
                        Math.max(1.8f, msg.lookX()), Math.max(2.5f, msg.lookY()),
                        msg.seed(), msg.durationTicks() > 0, msg.lookZ() > .5f);
            }

            case AuthorCalligraphyVfxPacket.PHASE_IMPRISON_IMPACT -> {
                UUID prisoner = parseUuid(msg.customText());
                if (msg.durationTicks() == 18) {
                    CalligraphyConceptualVfx.addPrisonImpact(prisoner, msg.x(), msg.y(), msg.z(), msg.seed());
                }
            }

            case AuthorCalligraphyVfxPacket.PHASE_LIGHTNING_DRAGON -> CalligraphyLightningVfx.addDragon(
                    msg.targetEntityId(), msg.x(), msg.y(), msg.z(), msg.seed(), durMs);

            case AuthorCalligraphyVfxPacket.PHASE_LIGHTNING_SNAKES -> CalligraphyLightningVfx.addGroundSnakes(
                    msg.x(), msg.y(), msg.z(), Math.max(8.0f, msg.lookX()), msg.seed(), durMs);

            case AuthorCalligraphyVfxPacket.PHASE_DEATH_ENTITY_ASH -> {
                if (msg.targetEntityId() >= 0) {
                    CalligraphyEntityDissolveRenderer.putEffect(
                            msg.targetEntityId(), CalligraphyEntityDissolveRenderer.MODE_DEATH_ASH,
                            msg.casterUuid(), Math.min(2800L, durMs), msg.seed(), 0f, 1f, 0f);
                }
                CalligraphyConceptualVfx.addDeathEntityAsh(
                        msg.targetEntityId(),
                        msg.x(), msg.y(), msg.z(),
                        msg.casterUuid(),
                        Math.max(0.6f, msg.lookX()),
                        Math.max(1.0f, msg.lookY()),
                        msg.seed(),
                        durMs);
            }

            case AuthorCalligraphyVfxPacket.PHASE_DEATH_BLOCK_ASH -> CalligraphyConceptualVfx.addDeathBlockAsh(
                    msg.x(), msg.y(), msg.z(), msg.casterUuid(),
                    msg.lookX(), msg.lookY(), msg.lookZ(), msg.seed(), durMs, msg.customText());

            case AuthorCalligraphyVfxPacket.PHASE_DEATH_SKY_WITHER -> CalligraphyConceptualVfx.addDeathSkyWither(
                    msg.x(), msg.y(), msg.z(), msg.casterUuid(), msg.seed(), durMs);

            case AuthorCalligraphyVfxPacket.PHASE_LIFE_RECONSTRUCT -> {
                if (msg.lookZ() > 0.5f && msg.targetEntityId() >= 0) {
                    CalligraphyEntityDissolveRenderer.putEffect(
                            msg.targetEntityId(), CalligraphyEntityDissolveRenderer.MODE_LIFE_RECONSTRUCT,
                            msg.casterUuid(), durMs, msg.seed(), 0f, 1f, 0f);
                    CalligraphyConceptualVfx.bindLifeBloomEntity(
                            msg.x(), msg.y(), msg.z(),
                            Math.max(0.6f, msg.lookX()), Math.max(1.0f, msg.lookY()),
                            msg.targetEntityId(), msg.seed(), durMs);
                } else {
                    CalligraphyConceptualVfx.addLifeBloom(
                            msg.targetEntityId(), msg.x(), msg.y(), msg.z(),
                            Math.max(0.6f, msg.lookX()), Math.max(1.0f, msg.lookY()), msg.seed(), durMs);
                }
            }

            default -> {
            }
        }
    }

    @Nullable
    private static UUID parseUuid(@Nullable String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (DesktopWalkController.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        Vec3 camPos = mc.gameRenderer.getMainCamera().getPosition();
        CalligraphyWaterVfx.applyFogColor(event, camPos, now);
        CalligraphyLightningVfx.applyStormFogColor(event, camPos, now);
        CalligraphyConceptualVfx.applyFogColor(event, camPos, now);
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (DesktopWalkController.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (CalligraphyWaterVfx.isEmpty() && !com.abovethememe.client.shader.OceanSubmergePostPass.isInAbyssalDimension(mc)) {
            return;
        }
        CalligraphyWaterVfx.applyRenderFog(event, mc.gameRenderer.getMainCamera().getPosition(), System.currentTimeMillis());
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (DesktopWalkController.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        long now = System.currentTimeMillis();
        Vec3 camPos = mc.gameRenderer.getMainCamera().getPosition();
        CalligraphyWaterVfx.applyCameraAngles(event, camPos, now);
        CalligraphyConceptualVfx.applyCameraAngles(event, camPos, now);
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (DesktopWalkController.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (CalligraphyWaterVfx.isEmpty() && !com.abovethememe.client.shader.OceanSubmergePostPass.isInAbyssalDimension(mc)) {
            return;
        }
        CalligraphyWaterVfx.applyFov(event, mc.gameRenderer.getMainCamera().getPosition(), System.currentTimeMillis());
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())
                || DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        long now = System.currentTimeMillis();
        Vec3 camPos = mc.gameRenderer.getMainCamera().getPosition();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        CalligraphyWaterVfx.renderScreenOverlay(mc, event.getGuiGraphics(), sw, sh, camPos, now);
        CalligraphyConceptualVfx.renderScreenOverlay(event.getGuiGraphics(), sw, sh, camPos, now);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (DesktopWalkController.isActive()) {
            return;
        }
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            if (com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            long now = System.currentTimeMillis();
            CalligraphyWaterVfx.prune(now);
            CalligraphyLightningVfx.prune(now);
            CalligraphyConceptualVfx.prune(now);
            if (CalligraphyWaterVfx.isEmpty()
                    && CalligraphyLightningVfx.isEmpty()
                    && CalligraphyConceptualVfx.isEmpty()
                    && !com.abovethememe.client.shader.OceanSubmergePostPass.isInAbyssalDimension(mc)) {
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
                CalligraphyWaterVfx.renderSkyStage(mc, pose, camPos, now);
                CalligraphyLightningVfx.renderSkyStage(mc, pose, camPos, now);
                CalligraphyConceptualVfx.renderSkyStage(mc, pose, camPos, now);
            } finally {
                abortBufferBuilder(Tesselator.getInstance().getBuilder());
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.enableDepthTest();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
            }
            return;
        }
        if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            long now = System.currentTimeMillis();
            CalligraphyWaterVfx.prune(now);
            CalligraphyLightningVfx.prune(now);
            CalligraphyConceptualVfx.prune(now);
            if (CalligraphyWaterVfx.isEmpty()
                    && CalligraphyLightningVfx.isEmpty()
                    && CalligraphyConceptualVfx.isEmpty()
                    && !com.abovethememe.client.shader.OceanSubmergePostPass.isInAbyssalDimension(mc)) {
                return;
            }
            CalligraphyVfxTextures.ensureInitialized();
            Vec3 camPos = event.getCamera().getPosition();
            PoseStack pose = event.getPoseStack();
            float pt = event.getPartialTick();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            try {
                CalligraphyWaterVfx.renderSolidDomainStage(mc, event, pose, camPos, now);
                CalligraphyLightningVfx.renderSolidStage(mc, event, pose, camPos, pt, now);
            } finally {
                abortBufferBuilder(Tesselator.getInstance().getBuilder());
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.enableDepthTest();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
            }
            return;
        }
        if (stage != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = System.currentTimeMillis();
        CalligraphyWaterVfx.prune(now);
        CalligraphyLightningVfx.prune(now);
        CalligraphyConceptualVfx.prune(now);

        if (CalligraphyWaterVfx.isEmpty()
                && CalligraphyLightningVfx.isEmpty()
                && CalligraphyConceptualVfx.isEmpty()
                && !com.abovethememe.client.shader.OceanSubmergePostPass.isInAbyssalDimension(mc)) {
            return;
        }

        CalligraphyVfxTextures.ensureInitialized();
        Vec3 camPos = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        float pt = event.getPartialTick();
        Quaternionf camRot = event.getCamera().rotation();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        try {
            if (com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive()) {
                CalligraphyWaterVfx.renderSkyStage(mc, pose, camPos, now);
                CalligraphyLightningVfx.renderSkyStage(mc, pose, camPos, now);
                CalligraphyConceptualVfx.renderSkyStage(mc, pose, camPos, now);
            }
            CalligraphyWaterVfx.renderWorld(mc, pose, camPos, camRot, now);
            CalligraphyLightningVfx.renderWorld(mc, pose, camPos, camRot, pt, now);
            CalligraphyConceptualVfx.renderTranslucentStage(mc, pose, camPos, camRot, pt, now);
        } finally {
            abortBufferBuilder(Tesselator.getInstance().getBuilder());
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    private static void abortBufferBuilder(BufferBuilder bb) {
        try {
            if (bb.building()) bb.end().release();
        } catch (Throwable ignored) {
        }
    }
}

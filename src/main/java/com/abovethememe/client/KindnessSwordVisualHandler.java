package com.abovethememe.client;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.item.KindnessSwordItem;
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
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class KindnessSwordVisualHandler {
    private KindnessSwordVisualHandler() {
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (DesktopWalkController.isActive()) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof KindnessSwordItem)) {
            return;
        }

        boolean mainHand = event.getHand() == InteractionHand.MAIN_HAND;
        float sideSign = mainHand ? 1.0f : -1.0f;
        long now = System.currentTimeMillis();
        float spinSlow = (now % 60000L) * 0.045f;
        float spinCounter = -(now % 60000L) * 0.075f;
        float pulse = 0.85f + 0.15f * Mth.sin((now % 60000L) * 0.0055f);

        float swing = event.getSwingProgress();
        float swingSin = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        float equip = event.getEquipProgress();

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        try {
            float swayY = Mth.sin((now % 60000L) * 0.0028f) * 0.008f;
            pose.translate(
                    sideSign * (0.42f - swingSin * 0.24f),
                    -0.25f - equip * 0.55f + swayY + swingSin * 0.08f,
                    -0.74f - swingSin * 0.10f
            );
            pose.mulPose(Axis.YP.rotationDegrees(sideSign * -18.0f));
            pose.mulPose(Axis.XP.rotationDegrees(26.0f - swingSin * 32.0f));

            if (com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive()) {
                com.mojang.blaze3d.vertex.VertexConsumer vc = event.getMultiBufferSource().getBuffer(
                        net.minecraft.client.renderer.RenderType.lightning());

                pose.pushPose();
                try {
                    pose.mulPose(Axis.ZP.rotationDegrees(spinSlow * sideSign));
                    Matrix4f outerMat = pose.last().pose();
                    emitAdditiveRing(vc, outerMat, 28, 0.142f, 0.158f, 255, 224, 102, Math.round(115 * pulse));
                    emitCardinalDiamonds(vc, outerMat, 0.150f, 0.020f, 255, 250, 210, Math.round(165 * pulse));
                } finally {
                    pose.popPose();
                }

                pose.pushPose();
                try {
                    pose.mulPose(Axis.ZP.rotationDegrees(spinCounter * sideSign));
                    Matrix4f innerMat = pose.last().pose();
                    emitAdditiveRing(vc, innerMat, 24, 0.096f, 0.106f, 255, 248, 200, Math.round(105 * pulse));
                    emitStarFlare(vc, innerMat, 0.068f * pulse, 0.011f, 255, 255, 240, Math.round(160 * pulse));
                } finally {
                    pose.popPose();
                }
            } else {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
                RenderSystem.setShader(GameRenderer::getPositionColorShader);

                BufferBuilder bb = Tesselator.getInstance().getBuilder();
                try {
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                    // Outer golden sacred halo ring
                    pose.pushPose();
                    try {
                        pose.mulPose(Axis.ZP.rotationDegrees(spinSlow * sideSign));
                        Matrix4f outerMat = pose.last().pose();
                        emitAdditiveRing(bb, outerMat, 28, 0.142f, 0.158f, 255, 224, 102, Math.round(115 * pulse));
                        emitCardinalDiamonds(bb, outerMat, 0.150f, 0.020f, 255, 250, 210, Math.round(165 * pulse));
                    } finally {
                        pose.popPose();
                    }

                    // Inner counter-rotating ivory-gold astral ring + star flare
                    pose.pushPose();
                    try {
                        pose.mulPose(Axis.ZP.rotationDegrees(spinCounter * sideSign));
                        Matrix4f innerMat = pose.last().pose();
                        emitAdditiveRing(bb, innerMat, 24, 0.096f, 0.106f, 255, 248, 200, Math.round(105 * pulse));
                        emitStarFlare(bb, innerMat, 0.068f * pulse, 0.011f, 255, 255, 240, Math.round(160 * pulse));
                    } finally {
                        pose.popPose();
                    }

                    BufferUploader.drawWithShader(bb.end());
                } finally {
                    if (bb.building()) {
                        bb.discard();
                    }
                }
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            pose.popPose();
        }
    }

    private static void emitAdditiveRing(com.mojang.blaze3d.vertex.VertexConsumer bb, Matrix4f mat, int segments,
                                         float rIn, float rOut, int r, int g, int b, int a) {
        for (int i = 0; i < segments; i++) {
            float a0 = (i / (float) segments) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segments) * Mth.TWO_PI;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);

            bb.vertex(mat, c0 * rIn, s0 * rIn, 0.0f).color(r, g, b, a).endVertex();
            bb.vertex(mat, c0 * rOut, s0 * rOut, 0.0f).color(r, g, b, a).endVertex();
            bb.vertex(mat, c1 * rOut, s1 * rOut, 0.0f).color(r, g, b, a).endVertex();
            bb.vertex(mat, c1 * rIn, s1 * rIn, 0.0f).color(r, g, b, a).endVertex();
        }
    }

    private static void emitCardinalDiamonds(com.mojang.blaze3d.vertex.VertexConsumer bb, Matrix4f mat, float dist, float size,
                                             int r, int g, int b, int a) {
        for (int k = 0; k < 4; k++) {
            float ang = k * (Mth.PI * 0.5f);
            float cx = Mth.cos(ang) * dist;
            float cy = Mth.sin(ang) * dist;
            bb.vertex(mat, cx, cy - size, 0.002f).color(r, g, b, a).endVertex();
            bb.vertex(mat, cx + size * 0.65f, cy, 0.002f).color(r, g, b, a).endVertex();
            bb.vertex(mat, cx, cy + size, 0.002f).color(r, g, b, a).endVertex();
            bb.vertex(mat, cx - size * 0.65f, cy, 0.002f).color(r, g, b, a).endVertex();
        }
    }

    private static void emitStarFlare(com.mojang.blaze3d.vertex.VertexConsumer bb, Matrix4f mat, float armLen, float armHalfW,
                                      int r, int g, int b, int a) {
        // Vertical elongated 4-point star flare beam
        bb.vertex(mat, 0.0f, -armLen, 0.003f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, armHalfW, 0.0f, 0.003f).color(r, g, b, a).endVertex();
        bb.vertex(mat, 0.0f, armLen, 0.003f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, -armHalfW, 0.0f, 0.003f).color(r, g, b, a).endVertex();

        // Horizontal star flare beam
        bb.vertex(mat, -armLen, 0.0f, 0.003f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, 0.0f, -armHalfW, 0.003f).color(r, g, b, a).endVertex();
        bb.vertex(mat, armLen, 0.0f, 0.003f).color(r, g, b, 0).endVertex();
        bb.vertex(mat, 0.0f, armHalfW, 0.003f).color(r, g, b, a).endVertex();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.screen != null
                || player.isSpectator() || DesktopWalkController.isActive()) {
            return;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(player).orElse(null);
        UUID swordId = cap != null ? cap.getAttractedToSwordUuid() : null;
        if (swordId == null) {
            return;
        }
        KindnessSwordEntity sword = mc.level.getEntitiesOfClass(
                        KindnessSwordEntity.class, player.getBoundingBox().inflate(48.0),
                        s -> swordId.equals(s.getUUID()))
                .stream().findFirst().orElse(null);
        if (sword == null) {
            return;
        }
        Vec3 diff = sword.position().add(0.0, 0.85, 0.0).subtract(player.getEyePosition());
        double distSq = diff.lengthSqr();
        if (distSq <= 1.5 * 1.5) {
            return;
        }
        double horiz = Math.hypot(diff.x, diff.z);
        float targetYaw = (float) (Math.atan2(-diff.x, diff.z) * Mth.RAD_TO_DEG);
        float targetPitch = (float) (-Math.atan2(diff.y, Math.max(0.001, horiz)) * Mth.RAD_TO_DEG);
        float yawDelta = Mth.wrapDegrees(targetYaw - player.getYRot());
        float pitchDelta = Mth.clamp(targetPitch, -75.0f, 75.0f) - player.getXRot();
        player.setYRot(player.getYRot() + yawDelta * 0.035f);
        player.setXRot(Mth.clamp(player.getXRot() + pitchDelta * 0.035f, -90.0f, 90.0f));
    }

    @SubscribeEvent
    public static void onRenderKindnessVignette(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.VIGNETTE.id())
                || DesktopWalkController.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        if (ClientConfig.SPEC.isLoaded() && !ClientConfig.ENABLE_MONOLOGUE_OVERLAY.get()) {
            return;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(player).orElse(null);
        if (cap == null) {
            return;
        }
        float intensity = 0.0f;
        if (cap.isInfected() || cap.isSwordHost()) {
            int st = cap.getStage();
            intensity = st >= 3 ? 0.36f : (st == 2 ? 0.22f : 0.12f);
        }
        if (cap.getAttractedToSwordUuid() != null) {
            intensity = Math.max(intensity, 0.28f);
        }
        if (intensity <= 0.01f) {
            return;
        }

        float pulse = 0.80f + 0.20f * Mth.sin((System.currentTimeMillis() % 60000L) * 0.0035f);
        int edgeAlpha = Mth.clamp(Math.round(intensity * pulse * 255.0f), 0, 128);
        int roseEdge = (edgeAlpha << 24) | 0xE8A6C8;
        int goldEdge = (edgeAlpha << 24) | 0xF5CE7A;

        int sw = event.getWindow().getGuiScaledWidth();
        int sh = event.getWindow().getGuiScaledHeight();
        int vBand = Math.min(28, sh / 6);
        int hBand = Math.min(20, sw / 8);

        GuiGraphics g = event.getGuiGraphics();
        g.fillGradient(0, 0, sw, vBand, goldEdge, 0x00F5CE7A);
        g.fillGradient(0, sh - vBand, sw, sh, 0x00E8A6C8, roseEdge);
        int sideEdge = ((edgeAlpha / 2) << 24) | 0xF5CE7A;
        g.fill(0, 0, Math.max(2, hBand / 5), sh, sideEdge);
        g.fill(sw - Math.max(2, hBand / 5), 0, sw, sh, sideEdge);
    }
}

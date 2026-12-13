package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.SpatialRiftRenderer;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.desktop.WindowTransparencyHelper;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.entity.SpatialRiftEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.List;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class DesktopRiftHoleRenderer {
    private static final Matrix4f LAST_CAMERA_VIEW = new Matrix4f();
    private static boolean hasCameraView = false;

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            // Capture the true camera view matrix from LevelRenderer (AFTER_LEVEL passes projection matrix instead!)
            LAST_CAMERA_VIEW.set(event.getPoseStack().last().pose());
            hasCameraView = true;
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (!hasCameraView || mc.level == null || mc.player == null
                || DesktopWalkController.isActive()
                || !WindowTransparencyHelper.isTransparentFramebufferSupported()
                || com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive()) {
            DesktopTearPass.setDesktopRiftVisibleThisFrame(false);
            return;
        }

        List<SpatialRiftEntity> portals = mc.level.getEntitiesOfClass(
                SpatialRiftEntity.class,
                mc.player.getBoundingBox().inflate(64.0),
                e -> e.isAlive() && (e.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ENTRY
                        || e.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ANCHOR)
        );
        if (portals.isEmpty()) {
            DesktopTearPass.setDesktopRiftVisibleThisFrame(false);
            return;
        }

        DesktopTearPass.setDesktopRiftVisibleThisFrame(true);
        mc.getMainRenderTarget().bindWrite(false);

        // Step A: Seal world alpha to 1.0 so everything outside the rift stays solid
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 1.0f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, false);
        RenderSystem.colorMask(true, true, true, true);

        // Step B: Punch depth-tested RGBA=(0,0,0,0) cutouts directly through the jagged 3D rift interiors
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);

        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        BufferBuilder bb = null;
        try {
            mv.identity();
            mv.mul(LAST_CAMERA_VIEW);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();

            ShaderInstance holeShader = ModShaders.worldRiftHole;
            PoseStack localPose = new PoseStack();
            if (holeShader != null) {
                RenderSystem.disableBlend();
                RenderSystem.setShader(() -> holeShader);
                for (SpatialRiftEntity rift : portals) {
                    float scale = Math.max(0.15f, SpatialRiftRenderer.getRiftScale(rift, pt));
                    float height = SpatialRiftRenderer.getRiftHeight(rift, pt);
                    float quadHalfW = SpatialRiftRenderer.getQuadHalfWidth(rift, pt);
                    float yMin = SpatialRiftRenderer.getQuadMinY(height);
                    float yMax = SpatialRiftRenderer.getQuadMaxY(height);
                    float time = rift.tickCount + pt;

                    double rx = Mth.lerp(pt, rift.xo, rift.getX()) - cam.x;
                    double ry = Mth.lerp(pt, rift.yo, rift.getY()) - cam.y;
                    double rz = Mth.lerp(pt, rift.zo, rift.getZ()) - cam.z;

                    localPose.pushPose();
                    try {
                        localPose.translate(rx, ry, rz);
                        localPose.mulPose(Axis.YP.rotationDegrees(-rift.getRiftYaw()));
                        Matrix4f mat = localPose.last().pose();

                        holeShader.safeGetUniform("RiftTime").set(time * 0.08f);
                        holeShader.safeGetUniform("OpenProgress").set(scale);

                        bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                        Meshes.vertex(bb, mat, -quadHalfW, yMin, 0.0f).setUv(0.0f, 1.0f);
                        Meshes.vertex(bb, mat, quadHalfW, yMin, 0.0f).setUv(1.0f, 1.0f);
                        Meshes.vertex(bb, mat, quadHalfW, yMax, 0.0f).setUv(1.0f, 0.0f);
                        Meshes.vertex(bb, mat, -quadHalfW, yMax, 0.0f).setUv(0.0f, 0.0f);
                        BufferUploader.drawWithShader(Meshes.end(bb));
                    } finally {
                        if (Meshes.building(bb)) {
                            Meshes.abort();
                        }
                        localPose.popPose();
                    }
                }
            } else {
                // Keep alpha=255 in shader so position_color.fsh does NOT discard, and zero out RGBA via blend equation!
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ZERO,
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ZERO
                );
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                for (SpatialRiftEntity rift : portals) {
                    float height = SpatialRiftRenderer.getRiftHeight(rift, pt);
                    float holeHalfW = SpatialRiftRenderer.getRiftHalfWidth(rift, pt) * 0.82f;
                    float time = rift.tickCount + pt;

                    double rx = Mth.lerp(pt, rift.xo, rift.getX()) - cam.x;
                    double ry = Mth.lerp(pt, rift.yo, rift.getY()) - cam.y;
                    double rz = Mth.lerp(pt, rift.zo, rift.getZ()) - cam.z;

                    localPose.pushPose();
                    try {
                        localPose.translate(rx, ry, rz);
                        localPose.mulPose(Axis.YP.rotationDegrees(-rift.getRiftYaw()));
                        Matrix4f mat = localPose.last().pose();

                        for (int i = 0; i < SpatialRiftRenderer.SLICES; i++) {
                            float y0 = (i / (float) SpatialRiftRenderer.SLICES) * height;
                            float y1 = ((i + 1) / (float) SpatialRiftRenderer.SLICES) * height;
                            float cx0 = SpatialRiftRenderer.shiftXAt(i, time);
                            float cx1 = SpatialRiftRenderer.shiftXAt(i + 1, time);
                            float w0 = SpatialRiftRenderer.halfWidthAt(i, holeHalfW, time);
                            float w1 = SpatialRiftRenderer.halfWidthAt(i + 1, holeHalfW, time);

                            Meshes.vertex(bb, mat, cx0 - w0, y0, 0.0f).setColor(0, 0, 0, 255);
                            Meshes.vertex(bb, mat, cx0 + w0, y0, 0.0f).setColor(0, 0, 0, 255);
                            Meshes.vertex(bb, mat, cx1 + w1, y1, 0.0f).setColor(0, 0, 0, 255);
                            Meshes.vertex(bb, mat, cx1 - w1, y1, 0.0f).setColor(0, 0, 0, 255);
                        }
                    } finally {
                        localPose.popPose();
                    }
                }

                BufferUploader.drawWithShader(Meshes.end(bb));
            }
        } finally {
            if (Meshes.building(bb)) {
                Meshes.abort();
            }
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }
}

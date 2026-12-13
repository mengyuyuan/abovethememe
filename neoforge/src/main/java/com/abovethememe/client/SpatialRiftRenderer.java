package com.abovethememe.client;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.desktop.WindowTransparencyHelper;
import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.entity.SpatialRiftEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

public class SpatialRiftRenderer extends EntityRenderer<SpatialRiftEntity> {
    public static final int SLICES = 12;

    public SpatialRiftRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static float getRiftScale(SpatialRiftEntity entity, float partialTick) {
        float time = entity.tickCount + partialTick;
        float openEase = Math.min(1.0f, time / 8.0f);
        float closeEase = entity.isPersistentRift() ? 1.0f : Math.min(1.0f, entity.getLifeTicks() / 10.0f);
        return openEase * closeEase;
    }

    public static float getRiftHeight(SpatialRiftEntity entity, float partialTick) {
        float time = entity.tickCount + partialTick;
        float openEase = Math.min(1.0f, time / 8.0f);
        boolean isPortal = entity.getRiftType() != SpatialRiftEntity.TYPE_DEFLECT_SHIELD;
        return (isPortal ? 3.15f : 2.35f) * (0.35f + 0.65f * openEase);
    }

    public static float getRiftHalfWidth(SpatialRiftEntity entity, float partialTick) {
        boolean isPortal = entity.getRiftType() != SpatialRiftEntity.TYPE_DEFLECT_SHIELD;
        return (isPortal ? 1.15f : 0.72f) * getRiftScale(entity, partialTick);
    }

    public static float getQuadHalfWidth(SpatialRiftEntity entity, float partialTick) {
        return getRiftHalfWidth(entity, partialTick) * 2.25f;
    }

    public static float getQuadMinY(float height) {
        return -height * 0.16f;
    }

    public static float getQuadMaxY(float height) {
        return height * 1.16f;
    }

    @Override
    public void render(SpatialRiftEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
            return;
        }
        if (DesktopWalkController.isActive()
                && entity.getRiftType() == SpatialRiftEntity.TYPE_DESKTOP_PORTAL_ANCHOR) {
            return;
        }
        float time = entity.tickCount + partialTick;
        float scale = getRiftScale(entity, partialTick);
        if (scale <= 0.02f) {
            super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
            return;
        }

        int type = entity.getRiftType();
        boolean isPortal = type != SpatialRiftEntity.TYPE_DEFLECT_SHIELD;
        boolean realDesktopWindow = isPortal && WindowTransparencyHelper.isTransparentFramebufferSupported()
                && !com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive();
        float height = getRiftHeight(entity, partialTick);
        float baseHalfW = getRiftHalfWidth(entity, partialTick);

        poseStack.pushPose();
        try {
            poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getRiftYaw()));
            Matrix4f mat = poseStack.last().pose();

            ShaderInstance edgeShader = ModShaders.worldRiftEdge;
            if (com.abovethememe.client.shader.ShaderCompatBridge.canUseCustomWorldShader(edgeShader)) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(() -> edgeShader);
                BufferBuilder bb = null;
                try {
                    float quadHalfW = getQuadHalfWidth(entity, partialTick);
                    float yMin = getQuadMinY(height);
                    float yMax = getQuadMaxY(height);
                    edgeShader.safeGetUniform("RiftTime").set(time * 0.08f);
                    edgeShader.safeGetUniform("OpenProgress").set(scale);
                    edgeShader.safeGetUniform("IsPortal").set(realDesktopWindow ? 1.0f : 0.0f);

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
                    RenderSystem.depthMask(true);
                    RenderSystem.enableCull();
                    RenderSystem.disableBlend();
                }

                if (isPortal) {
                    VertexConsumer glowVc = buffer.getBuffer(RenderType.lightning());
                    renderGroundAnchorRing(glowVc, mat, baseHalfW * 1.15f, time, 90, 235, 255);
                }
            } else {
                // Fallback polygon path when shader isn't loaded
                if (!realDesktopWindow) {
                    VertexConsumer portalVc = buffer.getBuffer(RenderType.endGateway());
                    renderJaggedPortalCore(portalVc, mat, height, baseHalfW * 0.85f, time);
                }
                VertexConsumer glowVc = buffer.getBuffer(RenderType.lightning());
                int midR = isPortal ? 80 : 210;
                int midG = isPortal ? 235 : 95;
                int midB = isPortal ? 255 : 255;

                renderJaggedRimBand(glowVc, mat, height, baseHalfW * 1.20f, baseHalfW * 0.90f, time, 95, 25, 180, 145, 0.04f);
                renderJaggedRimBand(glowVc, mat, height, baseHalfW * 1.00f, baseHalfW * 0.82f, time, midR, midG, midB, 220, 0.08f);
                renderJaggedRimBand(glowVc, mat, height, baseHalfW * 0.86f, baseHalfW * 0.78f, time, 255, 255, 255, 248, 0.11f);
                if (isPortal) {
                    renderGroundAnchorRing(glowVc, mat, baseHalfW * 1.15f, time, midR, midG, midB);
                }
            }
        } finally {
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    protected void renderNameTag(SpatialRiftEntity entity, Component displayName, PoseStack poseStack,
                                 MultiBufferSource buffer, int packedLight, float partialTick) {
        poseStack.pushPose();
        try {
            poseStack.translate(0.0, entity.getRiftType() == SpatialRiftEntity.TYPE_DEFLECT_SHIELD ? 0.35 : 1.15, 0.0);
            super.renderNameTag(entity, displayName, poseStack, buffer, packedLight, partialTick);
        } finally {
            poseStack.popPose();
        }
    }

    public static float halfWidthAt(int i, float baseHalfW, float time) {
        float u = i / (float) SLICES;
        float envelope = Mth.sin(u * Mth.PI);
        float jagged = 1.0f + 0.24f * Mth.sin(i * 2.3f + time * 0.28f) + 0.12f * Mth.cos(i * 4.1f - time * 0.42f);
        return Math.max(0.02f, baseHalfW * envelope * jagged);
    }

    public static float shiftXAt(int i, float time) {
        float u = i / (float) SLICES;
        return 0.14f * Mth.sin(u * 5.5f + time * 0.18f) * Mth.sin(u * Mth.PI);
    }

    private static void renderJaggedPortalCore(VertexConsumer vc, Matrix4f mat, float height, float baseHalfW, float time) {
        for (int i = 0; i < SLICES; i++) {
            float y0 = (i / (float) SLICES) * height;
            float y1 = ((i + 1) / (float) SLICES) * height;
            float cx0 = shiftXAt(i, time);
            float cx1 = shiftXAt(i + 1, time);
            float w0 = halfWidthAt(i, baseHalfW, time);
            float w1 = halfWidthAt(i + 1, baseHalfW, time);

            Meshes.vertex(vc, mat, cx0 - w0, y0, 0.0f);
            Meshes.vertex(vc, mat, cx0 + w0, y0, 0.0f);
            Meshes.vertex(vc, mat, cx1 + w1, y1, 0.0f);
            Meshes.vertex(vc, mat, cx1 - w1, y1, 0.0f);

            Meshes.vertex(vc, mat, cx0 + w0, y0, 0.0f);
            Meshes.vertex(vc, mat, cx0 - w0, y0, 0.0f);
            Meshes.vertex(vc, mat, cx1 - w1, y1, 0.0f);
            Meshes.vertex(vc, mat, cx1 + w1, y1, 0.0f);
        }
    }

    private static void renderJaggedRimBand(VertexConsumer vc, Matrix4f mat, float height,
                                            float outerHalfW, float innerHalfW, float time,
                                            int r, int g, int b, int a, float zOffset) {
        for (int i = 0; i < SLICES; i++) {
            float y0 = (i / (float) SLICES) * height;
            float y1 = ((i + 1) / (float) SLICES) * height;
            float cx0 = shiftXAt(i, time);
            float cx1 = shiftXAt(i + 1, time);
            float ow0 = halfWidthAt(i, outerHalfW, time);
            float ow1 = halfWidthAt(i + 1, outerHalfW, time);
            float iw0 = halfWidthAt(i, innerHalfW, time);
            float iw1 = halfWidthAt(i + 1, innerHalfW, time);

            emitDoubleQuad(vc, mat,
                    cx0 - ow0, y0, zOffset,
                    cx0 - iw0, y0, 0.0f,
                    cx1 - iw1, y1, 0.0f,
                    cx1 - ow1, y1, zOffset,
                    r, g, b, a);
            emitDoubleQuad(vc, mat,
                    cx0 + iw0, y0, 0.0f,
                    cx0 + ow0, y0, -zOffset,
                    cx1 + ow1, y1, -zOffset,
                    cx1 + iw1, y1, 0.0f,
                    r, g, b, a);
        }
    }

    private static void renderGroundAnchorRing(VertexConsumer vc, Matrix4f mat, float radius, float time,
                                               int r, int g, int b) {
        int segs = 20;
        float rIn = radius * 0.86f;
        float rot = time * 0.05f;
        for (int i = 0; i < segs; i++) {
            float a0 = rot + (i / (float) segs) * Mth.TWO_PI;
            float a1 = rot + ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            emitDoubleQuad(vc, mat,
                    c0 * rIn, 0.03f, s0 * rIn,
                    c0 * radius, 0.03f, s0 * radius,
                    c1 * radius, 0.03f, s1 * radius,
                    c1 * rIn, 0.03f, s1 * rIn,
                    r, g, b, 175);
        }
    }

    private static void renderOrbitingShards(VertexConsumer vc, Matrix4f mat, float height, float radius, float time,
                                             int r, int g, int b) {
        for (int i = 0; i < 8; i++) {
            float angle = time * 0.08f + i * (Mth.TWO_PI / 8.0f);
            float sx = Mth.cos(angle) * radius;
            float sz = Mth.sin(angle) * 0.45f;
            float sy = height * (0.18f + 0.68f * ((i % 4) / 3.0f)) + Mth.sin(time * 0.14f + i) * 0.14f;
            float size = 0.08f;
            emitDoubleQuad(vc, mat,
                    sx - size, sy, sz,
                    sx, sy - size * 1.6f, sz,
                    sx + size, sy, sz,
                    sx, sy + size * 1.6f, sz,
                    235, 250, 255, 225);
        }
    }

    private static void renderOpeningWave(VertexConsumer vc, Matrix4f mat, float cy, float rIn, float rOut, int alpha) {
        int segs = 16;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            emitDoubleQuad(vc, mat,
                    c0 * rIn, cy + s0 * rIn, 0.0f,
                    c0 * rOut, cy + s0 * rOut, 0.0f,
                    c1 * rOut, cy + s1 * rOut, 0.0f,
                    c1 * rIn, cy + s1 * rIn, 0.0f,
                    180, 245, 255, alpha);
        }
    }

    private static void emitDoubleQuad(VertexConsumer vc, Matrix4f mat,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       int r, int g, int b, int a) {
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, a);

        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a);
    }

    @Override
    public ResourceLocation getTextureLocation(SpatialRiftEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

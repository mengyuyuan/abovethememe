package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.entity.DayunFlatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders the Direction-B Overworld 2D-layer Dayun flat sticker using crisp 128x64 artwork.
 * Completely invisible to 3D players; flashes orange on rodeo buck telegraph and emerald when tamed.
 */
public class DayunFlatRenderer extends EntityRenderer<DayunFlatEntity> {
    private static final ResourceLocation FLAT_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/entity/dayun_flat.png");

    public DayunFlatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(DayunFlatEntity entity) {
        return FLAT_TEX;
    }

    @Override
    public void render(DayunFlatEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        boolean viewerIs2d = Flat2dCapabilityProvider.get(mc.player)
                .map(IFlat2dCapability::is2d)
                .orElse(false);
        if (!viewerIs2d && !mc.player.isSpectator()) {
            return;
        }

        poseStack.pushPose();
        try {
            Direction face = entity.getAttachedFace();
            poseStack.translate(0.0f, 0.03f, 0.0f);
            switch (face) {
                case NORTH -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
                case SOUTH -> poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                case WEST -> poseStack.mulPose(Axis.ZP.rotationDegrees(90.0f));
                case EAST -> poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0f));
                case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                case UP -> {}
            }
            float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw + 90.0f));

            int buck = entity.getBuckTelegraph();
            boolean tamed = entity.isTamed();
            int r = 255, g = 255, b = 255;
            if (buck > 0 && ((entity.tickCount / 2) % 2 == 0)) {
                r = 255;
                g = 175;
                b = 65;
            } else if (tamed) {
                r = 140;
                g = 255;
                b = 175;
            }

            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(FLAT_TEX));
            PoseStack.Pose pose = poseStack.last();
            Matrix4f m4 = pose.pose();
            Matrix3f m3 = pose.normal();

            float hx = 1.25f;
            float hz = 0.65f;
            Meshes.normal(Meshes.vertex(vc, m4, -hx, 0.02f, hz).setColor(r, g, b, 255).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
            Meshes.normal(Meshes.vertex(vc, m4, hx, 0.02f, hz).setColor(r, g, b, 255).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
            Meshes.normal(Meshes.vertex(vc, m4, hx, 0.02f, -hz).setColor(r, g, b, 255).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
            Meshes.normal(Meshes.vertex(vc, m4, -hx, 0.02f, -hz).setColor(r, g, b, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
        } finally {
            poseStack.popPose();
        }
    }
}

package com.abovethememe.client;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.IMadubiaoCapability;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Uncanny anatomical transition layer for MEME-003 (OOB-Madubiao).
 * Strict cognitive blindspot: hidden from the wearer's own client, clearly visible to everyone else!
 */
public class MadubiaoVisualLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/misc/white.png");
    private ItemStack badgeStack;

    public MadubiaoVisualLayer(RenderLayerParent<T, M> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        Minecraft mc = Minecraft.getInstance();
        // Cognitive blindspot: wearer themselves perceives nothing during Stages 1-2!
        if (entity == mc.player) {
            return;
        }
        if (com.abovethememe.photo.Finger.visualQuiet(entity,5)) return;
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(entity).orElse(null);
        if (entity.getPersistentData().getBoolean(com.abovethememe.core.anomaly.Loan.VEIL)) return;
        if (cap == null || cap.isFullyTransformed() || (!cap.hasBadge() && cap.getProgress() <= 0.1f)) {
            return;
        }

        float progress = cap.getProgress();
        int stage = cap.getStage();
        float time = entity.tickCount + partialTick;
        boolean humanoid = getParentModel() instanceof HumanoidModel<?>;

        if (cap.hasBadge()) {
            renderEmbeddedBadge(poseStack, buffer, packedLight, entity, humanoid, time);
        }

        float earGrow = Mth.clamp((progress - 1.0f) / 30.0f, 0.28f, 1.0f);
        renderTwitchingHorseEars(poseStack, buffer, packedLight, entity, humanoid, earGrow, time, stage);

        if (stage >= 2) {
            float stage2T = Mth.clamp((progress - 33.33f) / 50.0f, 0.35f, 1.0f);
            renderStage2EquineParts(poseStack, buffer, packedLight, entity, humanoid, stage2T, time, limbSwing, limbSwingAmount);
        }
    }

    private void renderEmbeddedBadge(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                     T entity, boolean humanoid, float time) {
        if (badgeStack == null) {
            badgeStack = new ItemStack(ModItems.MADUBIAO_BADGE.get());
        }
        poseStack.pushPose();
        try {
            if (humanoid) {
                ((HumanoidModel<?>) getParentModel()).body.translateAndRotate(poseStack);
                poseStack.translate(0.0, 0.24, -0.14);
            } else {
                poseStack.translate(0.0, 1.5 - entity.getBbHeight() * 0.55, -entity.getBbWidth() * 0.48);
            }
            float pulse = 0.34f + 0.025f * Mth.sin(time * 0.16f);
            poseStack.scale(pulse, pulse, pulse);
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    badgeStack, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY,
                    poseStack, buffer, entity.level(), entity.getId()
            );
        } finally {
            poseStack.popPose();
        }
    }

    private void renderTwitchingHorseEars(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                          T entity, boolean humanoid, float grow, float time, int stage) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float twitchL = ((entity.tickCount + 7) % 47 < 4)
                ? Mth.sin(time * 2.1f) * 28.0f
                : Mth.sin(time * 0.09f) * 4.5f;
        float twitchR = ((entity.tickCount + 23) % 53 < 5)
                ? -Mth.cos(time * 2.4f) * 24.0f
                : Mth.cos(time * 0.11f) * 4.0f;

        for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            try {
                if (humanoid) {
                    ((HumanoidModel<?>) getParentModel()).head.translateAndRotate(poseStack);
                    poseStack.translate(side * 0.17, -0.50, -0.02);
                } else {
                    poseStack.translate(side * Math.min(0.32, entity.getBbWidth() * 0.30),
                            1.5 - entity.getBbHeight() * 0.92, -entity.getBbWidth() * 0.15);
                }
                poseStack.mulPose(Axis.ZP.rotationDegrees(side * 12.0f + (side < 0 ? twitchL : twitchR)));
                poseStack.mulPose(Axis.XP.rotationDegrees(-10.0f));
                poseStack.scale(grow, grow, grow);

                // Dark chestnut outer horse ear
                drawBox(vc, poseStack, packedLight, -0.055f, -0.28f, -0.045f, 0.055f, 0.02f, 0.045f,
                        stage >= 2 ? 68 : 82, 42, 24, 245);
                // Pale pinkish-ash eerie inner ear
                drawBox(vc, poseStack, packedLight, -0.032f, -0.25f, -0.052f, 0.032f, -0.03f, -0.038f,
                        178, 128, 122, 235);
            } finally {
                poseStack.popPose();
            }
        }
    }

    private void renderStage2EquineParts(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         T entity, boolean humanoid, float growth, float time,
                                         float limbSwing, float limbSwingAmount) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // 1. Glossy dark-obsidian hooves & fetlocks on legs
        if (humanoid) {
            HumanoidModel<?> hm = (HumanoidModel<?>) getParentModel();
            for (int side = -1; side <= 1; side += 2) {
                poseStack.pushPose();
                try {
                    (side < 0 ? hm.rightLeg : hm.leftLeg).translateAndRotate(poseStack);
                    poseStack.translate(0.0, 0.50, 0.0);
                    // Lower dark fetlock wrap
                    drawBox(vc, poseStack, packedLight, -0.105f, -0.04f, -0.105f, 0.105f, 0.12f, 0.105f,
                            56, 36, 22, 235);
                    // Shiny dark hoof cap
                    drawBox(vc, poseStack, packedLight, -0.125f, 0.10f, -0.135f, 0.125f, 0.25f, 0.125f,
                            24, 20, 22, 250);
                } finally {
                    poseStack.popPose();
                }
            }
        } else {
            float hw = Math.min(0.45f, entity.getBbWidth() * 0.35f);
            float hd = Math.min(0.45f, entity.getBbWidth() * 0.28f);
            float swingOffset = Mth.cos(limbSwing * 0.6662f) * 0.14f * limbSwingAmount;
            for (int lx = -1; lx <= 1; lx += 2) {
                for (int lz = -1; lz <= 1; lz += 2) {
                    poseStack.pushPose();
                    try {
                        poseStack.translate(lx * hw, 1.38, lz * hd + (lx * lz > 0 ? swingOffset : -swingOffset));
                        drawBox(vc, poseStack, packedLight, -0.09f, -0.08f, -0.09f, 0.09f, 0.12f, 0.09f,
                                24, 20, 22, 245);
                    } finally {
                        poseStack.popPose();
                    }
                }
            }
        }

        // 2. Swaying dark horse tail
        poseStack.pushPose();
        try {
            if (humanoid) {
                ((HumanoidModel<?>) getParentModel()).body.translateAndRotate(poseStack);
                poseStack.translate(0.0, 0.62, 0.14);
            } else {
                poseStack.translate(0.0, 1.5 - entity.getBbHeight() * 0.42, entity.getBbWidth() * 0.48);
            }
            float sway = Mth.sin(time * 0.15f) * 16.0f + limbSwingAmount * 22.0f;
            poseStack.mulPose(Axis.XP.rotationDegrees(26.0f + sway * 0.4f));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.cos(time * 0.11f) * 14.0f));
            poseStack.scale(1.0f, growth, 1.0f);
            drawBox(vc, poseStack, packedLight, -0.055f, 0.0f, -0.045f, 0.055f, 0.56f, 0.045f,
                    30, 20, 16, 245);
        } finally {
            poseStack.popPose();
        }

        // 3. Faint uncanny translucent equine muzzle shadow extending from face
        if (humanoid) {
            poseStack.pushPose();
            try {
                ((HumanoidModel<?>) getParentModel()).head.translateAndRotate(poseStack);
                int alpha = Math.round(95 + 35 * Mth.sin(time * 0.14f));
                drawBox(vc, poseStack, packedLight, -0.14f, -0.22f, -0.46f, 0.14f, -0.01f, -0.23f,
                        72, 46, 30, alpha);
            } finally {
                poseStack.popPose();
            }
        }
    }

    static void drawBox(VertexConsumer vc, PoseStack ps, int light,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int r, int g, int b, int a) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        // Front (-Z)
        quad(vc, m, n, light, r, g, b, a, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0, 0, -1);
        // Back (+Z)
        quad(vc, m, n, light, r, g, b, a, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0, 0, 1);
        // Left (-X)
        quad(vc, m, n, light, r, g, b, a, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1, 0, 0);
        // Right (+X)
        quad(vc, m, n, light, r, g, b, a, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1, 0, 0);
        // Top (-Y)
        quad(vc, m, n, light, r, g, b, a, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0);
        // Bottom (+Y)
        quad(vc, m, n, light, r, g, b, a, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, int light,
                             int r, int g, int b, int a,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz) {
        Meshes.normal(Meshes.vertex(vc, m, x0, y0, z0).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),n, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m, x1, y1, z1).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),n, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m, x2, y2, z2).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),n, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m, x3, y3, z3).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),n, nx, ny, nz);
    }
}

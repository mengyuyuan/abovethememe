package com.abovethememe.client;

import com.abovethememe.port.Meshes;

import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public class FloatingSwordLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private ItemStack swordStack;

    public FloatingSwordLayer(RenderLayerParent<T, M> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (cap == null || !cap.isSwordHost() || entity instanceof Player) {
            return;
        }
        if (swordStack == null) {
            swordStack = new ItemStack(ModItems.KINDNESS_SWORD.get());
        }

        float time = entity.tickCount + partialTick;
        poseStack.pushPose();
        // Model space has Y-down; Fixed sword is upright -> flip X 180 so blade tip points UP cleanly
        poseStack.translate(0.0, -entity.getBbHeight() * 0.45 - 0.85 + Math.sin(time * 0.12) * 0.08, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 4.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
        poseStack.scale(1.05f, 1.05f, 1.05f);

        Minecraft.getInstance().getItemRenderer().renderStatic(
                swordStack,
                ItemDisplayContext.FIXED,
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                buffer,
                entity.level(),
                entity.getId()
        );

        // Rotating golden halo ring circling the floating sword above Boss
        if (com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
            poseStack.popPose();
            return;
        }
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();
        int segs = 16;
        float rIn = 0.42f;
        float rOut = 0.50f;
        for (int i = 0; i < segs; i++) {
            float a0 = time * 0.07f + (i / (float) segs) * Mth.TWO_PI;
            float a1 = time * 0.07f + ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            Meshes.vertex(vc, mat, c0 * rIn, 0.1f, s0 * rIn).setColor(255, 232, 115, 165);
            Meshes.vertex(vc, mat, c0 * rOut, 0.1f, s0 * rOut).setColor(255, 232, 115, 165);
            Meshes.vertex(vc, mat, c1 * rOut, 0.1f, s1 * rOut).setColor(255, 255, 220, 165);
            Meshes.vertex(vc, mat, c1 * rIn, 0.1f, s1 * rIn).setColor(255, 255, 220, 165);
        }
        poseStack.popPose();
    }
}

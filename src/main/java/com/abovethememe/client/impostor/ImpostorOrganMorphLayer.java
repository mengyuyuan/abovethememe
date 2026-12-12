package com.abovethememe.client.impostor;

import com.abovethememe.entity.ImpostorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * True 3D geometric anatomical mutation layer for MEME-007 OOB-Impostor.
 * Replaces hidden intact heads, torsos, and arms with UV-sliced 3D cracked skulls,
 * split chest ribcages, 5-segment crooked necks, 2-segment reverse-elbow arms,
 * and recessed 3D eyeballs across Player, Villager, and Quadruped disguises.
 */
public class ImpostorOrganMorphLayer extends RenderLayer<ImpostorEntity, PlayerModel<ImpostorEntity>> {

    private final ImpostorRenderer renderer;

    public ImpostorOrganMorphLayer(ImpostorRenderer parent) {
        super(parent);
        this.renderer = parent;
    }

    /**
     * Player disguise true 3D geometric deformations locked to PlayerModel bones (Y-down space).
     */
    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ImpostorEntity entity,
                       float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        int mask = entity.getMutationMask();
        float p = entity.getMutationProgress();
        if (mask == ImpostorEntity.MUT_NONE || p <= 0.02f) {
            return;
        }
        ResourceLocation skinTex = this.renderer.getTextureLocation(entity);
        PlayerModel<ImpostorEntity> model = this.getParentModel();
        boolean headSplit = ((mask & (ImpostorEntity.MUT_JAW_UNHINGE | ImpostorEntity.MUT_PETAL_MAW)) != 0 || entity.isExposed());
        boolean torsoSplit = (mask & ImpostorEntity.MUT_RIBCAGE_SPLIT) != 0;
        boolean neckLong = (mask & ImpostorEntity.MUT_ELONGATED_NECK) != 0;
        boolean hyperArms = (mask & ImpostorEntity.MUT_HYPER_ARMS) != 0;
        boolean multiEyes = (mask & ImpostorEntity.MUT_MULTI_EYES) != 0;
        boolean darkEyes = (mask & ImpostorEntity.MUT_DARK_EYES) != 0;

        // 1. 5-segment crooked S-bend neck bridging torso top to lifted head
        if (neckLong) {
            poseStack.pushPose();
            model.body.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderSegmentedNeck(
                    poseStack, buffer, 0.64f * p, p, 178, 138, 122, ageInTicks, packedLight);
            poseStack.popPose();
        }

        // 2. Physically split 3D Player Head (4 hinged skin skull pieces + hat overlay + teeth + throat + inner eyes)
        if (headSplit) {
            poseStack.pushPose();
            model.head.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderSplitHead4Way(
                    poseStack, buffer, skinTex, 64, 64,
                    -4.0f, -8.0f, -4.0f, 8.0f, 8.0f, 8.0f,
                    0, 0, 0.0f, p, true, multiEyes, false, ageInTicks, packedLight);
            SplitOrganMeshRenderer.renderSplitHead4Way(
                    poseStack, buffer, skinTex, 64, 64,
                    -4.0f, -8.0f, -4.0f, 8.0f, 8.0f, 8.0f,
                    32, 0, 0.4f, p, false, false, false, ageInTicks, packedLight);
            poseStack.popPose();
        } else if (multiEyes) {
            poseStack.pushPose();
            model.head.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.render3dBulgingEyes(poseStack, buffer, p, false, false);
            poseStack.popPose();
        } else if (darkEyes) {
            poseStack.pushPose();
            model.head.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderDarkGlimpseEyes(
                    poseStack, buffer, p, ageInTicks, entity.getId(), SplitOrganMeshRenderer.DarkEyeHeadKind.PLAYER);
            poseStack.popPose();
        }

        // 3. Physically split 3D Chest revealing spine, 4 pairs of bloody ribs, tendons, and beating heart
        if (torsoSplit) {
            poseStack.pushPose();
            model.body.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderSplitTorso(
                    poseStack, buffer, skinTex, 64, 64,
                    -4.0f, 0.0f, -2.0f, 8.0f, 12.0f, 4.0f,
                    16, 16, p, ageInTicks, packedLight);
            poseStack.popPose();
        }

        // 4. 2-segment reverse-elbow jointed hyper-arms with 2-joint crooked skeletal fingers
        if (hyperArms) {
            poseStack.pushPose();
            model.body.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderArticulatedHyperArms(
                    poseStack, buffer, skinTex, 64, 64,
                    40, 16, false, 0.34f, 0.06f,
                    limbSwing, limbSwingAmount, partialTicks, entity.tickCount, p, packedLight);
            poseStack.popPose();
        }
    }

    /**
     * Villager disguise true 3D geometric mutations in VillagerModel Y-down poseStack.
     */
    public static void renderVillager3dMutations(ImpostorEntity entity, ModelPart vHead, ModelPart vBody,
                                                 ResourceLocation baseTex, ResourceLocation plainsTex, boolean trader,
                                                 float limbSwing, float limbSwingAmount, float partialTick,
                                                 float ageInTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        int mask = entity.getMutationMask();
        float p = entity.getMutationProgress();
        if (mask == ImpostorEntity.MUT_NONE || p <= 0.02f) {
            return;
        }
        boolean headSplit = ((mask & (ImpostorEntity.MUT_JAW_UNHINGE | ImpostorEntity.MUT_PETAL_MAW)) != 0 || entity.isExposed());
        boolean torsoSplit = (mask & ImpostorEntity.MUT_RIBCAGE_SPLIT) != 0;
        boolean neckLong = (mask & ImpostorEntity.MUT_ELONGATED_NECK) != 0;
        boolean hyperArms = (mask & ImpostorEntity.MUT_HYPER_ARMS) != 0;
        boolean multiEyes = (mask & ImpostorEntity.MUT_MULTI_EYES) != 0;
        boolean darkEyes = (mask & ImpostorEntity.MUT_DARK_EYES) != 0;

        // 1. 5-segment S-curved gaunt neck bridging shoulders up to lifted head
        if (neckLong) {
            poseStack.pushPose();
            vBody.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderSegmentedNeck(
                    poseStack, buffer, 0.60f * p, p, 166, 126, 108, ageInTicks, packedLight);
            poseStack.popPose();
        }

        // 2. Physically split Villager Head (8x10x8 + split nose!)
        if (headSplit) {
            poseStack.pushPose();
            vHead.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderSplitHead4Way(
                    poseStack, buffer, baseTex, 64, 64,
                    -4.0f, -10.0f, -4.0f, 8.0f, 10.0f, 8.0f,
                    0, 0, 0.0f, p, true, multiEyes, true, ageInTicks, packedLight);
            poseStack.popPose();
        } else if (multiEyes) {
            poseStack.pushPose();
            vHead.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.render3dBulgingEyes(poseStack, buffer, p, false, false);
            poseStack.popPose();
        } else if (darkEyes) {
            poseStack.pushPose();
            vHead.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderDarkGlimpseEyes(
                    poseStack, buffer, p, ageInTicks, entity.getId(), SplitOrganMeshRenderer.DarkEyeHeadKind.VILLAGER);
            poseStack.popPose();
        }

        // 3. Physically split Villager Torso (8x12x6, UV 16,20) revealing backbone + ribs + beating viscera
        if (torsoSplit) {
            poseStack.pushPose();
            vBody.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderSplitTorso(
                    poseStack, buffer, trader ? baseTex : plainsTex, 64, 64,
                    -4.0f, 0.0f, -3.0f, 8.0f, 12.0f, 6.0f,
                    16, 20, p, ageInTicks, packedLight);
            poseStack.popPose();
        }

        // 4. Unfolded 2-segment reverse-elbow villager robe arms + crooked skeletal fingers
        if (hyperArms) {
            poseStack.pushPose();
            vBody.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderArticulatedHyperArms(
                    poseStack, buffer, baseTex, 64, 64,
                    40, 38, true, 0.34f, 0.06f,
                    limbSwing, limbSwingAmount, partialTick, entity.tickCount, p, packedLight);
            poseStack.popPose();
        }
    }

    /**
     * Sheep & Cow true 3D geometric mutations in QuadrupedModel Y-down poseStack:
     * physically cracks open the head with sinew & blood drips, and opens a bloody beating thoracic cavity.
     */
    public static void renderQuadruped3dMutations(ImpostorEntity entity, ModelPart qHead, ModelPart qBody,
                                                   ResourceLocation baseTex, ResourceLocation furTex, boolean isSheep,
                                                   float ageInTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        int mask = entity.getMutationMask();
        float p = entity.getMutationProgress();
        if (mask == ImpostorEntity.MUT_NONE || p <= 0.02f) {
            return;
        }
        boolean headSplit = ((mask & (ImpostorEntity.MUT_PETAL_MAW | ImpostorEntity.MUT_JAW_UNHINGE)) != 0 || entity.isExposed());
        boolean multiEyes = (mask & ImpostorEntity.MUT_MULTI_EYES) != 0;
        boolean torsoSplit = (mask & ImpostorEntity.MUT_RIBCAGE_SPLIT) != 0;
        boolean bipedal = (mask & ImpostorEntity.MUT_ANIMAL_BIPEDAL) != 0;
        boolean darkEyes = (mask & ImpostorEntity.MUT_DARK_EYES) != 0;

        if (headSplit) {
            poseStack.pushPose();
            qHead.translateAndRotate(poseStack);
            if (isSheep) {
                float hingeX = 0.0f;
                float hingeY = -4.0f + 6.0f * 0.60f;
                float hingeZ = -6.0f + 8.0f * 0.92f;
                SplitOrganMeshRenderer.renderQuadrupedCrackedHead(
                        poseStack, buffer, baseTex, 64, 32,
                        -3.0f, -4.0f, -6.0f, 6.0f, 6.0f, 8.0f,
                        hingeX, hingeY, hingeZ,
                        0, 0, 0.0f, p, true, multiEyes, ageInTicks, packedLight);
                if (furTex != null) {
                    SplitOrganMeshRenderer.renderQuadrupedCrackedHead(
                            poseStack, buffer, furTex, 64, 32,
                            -3.0f, -4.0f, -4.0f, 6.0f, 6.0f, 6.0f,
                            hingeX, hingeY, hingeZ,
                            0, 0, 0.25f, p, false, false, ageInTicks, packedLight);
                }
            } else {
                // Cow head: (-4, -4, -6, 8, 8, 6)
                float hingeX = 0.0f;
                float hingeY = -4.0f + 8.0f * 0.60f;
                float hingeZ = -6.0f + 6.0f * 0.92f;
                SplitOrganMeshRenderer.renderQuadrupedCrackedHead(
                        poseStack, buffer, baseTex, 64, 32,
                        -4.0f, -4.0f, -6.0f, 8.0f, 8.0f, 6.0f,
                        hingeX, hingeY, hingeZ,
                        0, 0, 0.0f, p, true, multiEyes, ageInTicks, packedLight);
            }
            poseStack.popPose();
        } else if (multiEyes) {
            poseStack.pushPose();
            qHead.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.render3dBulgingEyes(poseStack, buffer, p, true, false);
            poseStack.popPose();
        } else if (darkEyes) {
            poseStack.pushPose();
            qHead.translateAndRotate(poseStack);
            SplitOrganMeshRenderer.renderDarkGlimpseEyes(
                    poseStack, buffer, p, ageInTicks, entity.getId(),
                    isSheep ? SplitOrganMeshRenderer.DarkEyeHeadKind.SHEEP : SplitOrganMeshRenderer.DarkEyeHeadKind.COW);
            poseStack.popPose();
        }

        // Exposed bloody ribcage, beating heart, neck blood stains, and torn shoulder sockets on animal torso
        if (torsoSplit || multiEyes || headSplit || bipedal) {
            poseStack.pushPose();
            qBody.translateAndRotate(poseStack);
            var solidVc = buffer.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(SplitOrganMeshRenderer.ORGANS_TEX));
            float zOff = isSheep ? -1.85f : 0.0f;
            if (headSplit) {
                SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        -1.5f * p, -8.5f, -7.25f + zOff, 1.5f * p, -5.0f, -5.8f + zOff,
                        96, 8, 12, 255, packedLight);
                SplitOrganMeshRenderer.drawHangingBloodDrip(solidVc, poseStack.last(),
                        -0.8f, -5.8f, -7.2f + zOff, 0.17f, ageInTicks, p, packedLight);
                SplitOrganMeshRenderer.drawHangingBloodDrip(solidVc, poseStack.last(),
                        0.9f, -6.2f, -7.2f + zOff, 0.61f, ageInTicks, p, packedLight);
            }
            if (bipedal) {
                SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        -4.2f, -6.5f, -6.6f + zOff, -2.8f, -4.5f, -5.0f + zOff,
                        118, 10, 16, 255, packedLight);
                SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        2.8f, -6.5f, -6.6f + zOff, 4.2f, -4.5f, -5.0f + zOff,
                        118, 10, 16, 255, packedLight);
            }
            if (torsoSplit) {
                // Torn bloody outer wound + recessed void cavity
                SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        -2.9f * p, -6.8f, -7.15f + zOff, 2.9f * p, 5.8f, -5.65f + zOff,
                        88, 8, 12, 255, packedLight);
                SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        -1.7f * p, -6.2f, -7.05f + zOff, 1.7f * p, 5.2f, -5.50f + zOff,
                        10, 3, 5, 255, packedLight);
                // 4 pairs of blood-rooted ivory ribs
                for (int r = 0; r < 4; r++) {
                    float ry = -5.0f + r * 2.55f;
                    SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            -1.0f, ry, -7.10f + zOff, 1.0f, ry + 0.85f, -5.55f + zOff,
                            128, 18, 22, 255, packedLight);
                    SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            -2.75f * p, ry, -7.25f + zOff, -0.65f, ry + 0.85f, -5.60f + zOff,
                            218, 208, 194, 255, packedLight);
                    SplitOrganMeshRenderer.drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            0.65f, ry, -7.25f + zOff, 2.75f * p, ry + 0.85f, -5.60f + zOff,
                            218, 208, 194, 255, packedLight);
                }
                // Stretched diagonal sinew tendons across chest wound
                SplitOrganMeshRenderer.drawFleshTendons(solidVc, poseStack.last(),
                        -2.6f * p, -5.4f, -7.22f + zOff, 2.5f * p, -0.5f, -7.18f + zOff,
                        0.34f, 134, 12, 18, packedLight);
                SplitOrganMeshRenderer.drawFleshTendons(solidVc, poseStack.last(),
                        2.5f * p, -4.6f, -7.22f + zOff, -2.4f * p, 2.6f, -7.18f + zOff,
                        0.32f, 162, 16, 22, packedLight);
                // Throbbing exposed heart & coiled viscera
                SplitOrganMeshRenderer.drawThrobbingHeartAndViscera(
                        solidVc, poseStack, 0.0f, -0.8f, -6.55f + zOff, p, ageInTicks, packedLight);
                // Animated blood drips running down belly/wool
                SplitOrganMeshRenderer.drawHangingBloodDrip(solidVc, poseStack.last(),
                        -1.0f, 5.2f, -7.20f + zOff, 0.23f, ageInTicks, p, packedLight);
                SplitOrganMeshRenderer.drawHangingBloodDrip(solidVc, poseStack.last(),
                        1.1f, 5.4f, -7.20f + zOff, 0.71f, ageInTicks, p, packedLight);
            }
            if (multiEyes) {
                float sideEyeX = isSheep ? 5.85f : 6.10f;
                SplitOrganMeshRenderer.draw3dEyeCubePx(solidVc, poseStack, sideEyeX, -2.0f, -1.0f, 1.35f * p);
                SplitOrganMeshRenderer.draw3dEyeCubePx(solidVc, poseStack, -sideEyeX, 1.0f, 1.0f, 1.25f * p);
            }
            poseStack.popPose();
        }
    }
}

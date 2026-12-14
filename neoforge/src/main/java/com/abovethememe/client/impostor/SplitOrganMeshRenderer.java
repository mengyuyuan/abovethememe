package com.abovethememe.client.impostor;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Exact UV-sliced 3D geometric deformation engine for MEME-007 OOB-Impostor.
 * Physically splits vanilla textured heads & torsos into hinged 3D skull/chest pieces,
 * builds 3D ribcages, 3D teeth, 5-segment S-curved necks, 2-segment reverse-elbow arms,
 * and recessed 3D eyeballs in ModelPart Y-down coordinate space (16 pixels = 1 block).
 */
public final class SplitOrganMeshRenderer {

    public static final ResourceLocation ORGANS_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/entity/impostor_organs.png");

    // Solid pure-white swatch UV at (62/64, 62/64) inside impostor_organs.png for clean 3D voxel coloring
    private static final float WU0 = 61.0f / 64.0f, WU1 = 63.0f / 64.0f;
    private static final float WV0 = 61.0f / 64.0f, WV1 = 63.0f / 64.0f;

    private SplitOrganMeshRenderer() {
    }

    /**
     * Physically splits any textured head box into 4 hinged 3D skull quadrants that crack open
     * outward/downward while keeping each entity's authentic exterior texture, exposing
     * inner dark-crimson lining, projecting 3D teeth, void throat core, and sunken 3D inner eyes.
     */
    public static void renderSplitHead4Way(PoseStack poseStack, MultiBufferSource buffer,
                                           ResourceLocation entityTex, int texW, int texH,
                                           float bx, float by, float bz, float bw, float bh, float bd,
                                           int baseU, int baseV, float inflatePx,
                                           float progress, boolean includeInterior, boolean withInnerEyes,
                                           boolean villagerNose, float ageInTicks, int packedLight) {
        if (progress <= 0.01f) {
            return;
        }
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        float halfW = bw * 0.5f;
        float splitY = bh * 0.52f;
        float hingeX = bx + halfW;
        float hingeY = by + splitY;
        float hingeZ = bz + bd;

        VertexConsumer texVc = buffer.getBuffer(RenderType.entityCutoutNoCull(entityTex));

        // 4 hinged skull quadrants: tighter, asymmetrically fractured cranial seams + unhinged jaw
        float[][] quads = {
                {0.0f, halfW, 0.0f, splitY, -9.0f, 12.0f, -4.5f},   // Upper-Right (-X)
                {halfW, bw, 0.0f, splitY, -7.0f, -14.0f, 3.5f},    // Upper-Left (+X)
                {0.0f, halfW, splitY, bh, 34.0f, 9.0f, 4.0f},      // Lower-Right Jaw (-X)
                {halfW, bw, splitY, bh, 38.0f, -7.0f, -3.0f}       // Lower-Left Jaw (+X)
        };

        for (int q = 0; q < 4; q++) {
            float sx0 = quads[q][0], sx1 = quads[q][1];
            float sy0 = quads[q][2], sy1 = quads[q][3];
            float rx = quads[q][4] * p, ry = quads[q][5] * p, rz = quads[q][6] * p;

            poseStack.pushPose();
            poseStack.translate(hingeX / 16.0f, hingeY / 16.0f, hingeZ / 16.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.mulPose(Axis.YP.rotationDegrees(ry));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
            poseStack.translate(-hingeX / 16.0f, -hingeY / 16.0f, -hingeZ / 16.0f);

            // Actual textured skull piece
            VertexConsumer qTexVc = buffer.getBuffer(RenderType.entityCutoutNoCull(entityTex));
            drawUvSlicedBox(qTexVc, poseStack.last(), bx, by, bz, bw, bh, bd,
                    sx0, sx1, sy0, sy1, 0.0f, bd, baseU, baseV, texW, texH, inflatePx, packedLight);

            // Split Villager nose halves attached to upper-right / upper-left face fronts
            if (villagerNose && q < 2 && inflatePx < 0.05f) {
                float nsx0 = (q == 0) ? 0.0f : 1.0f;
                float nsx1 = (q == 0) ? 1.0f : 2.0f;
                drawUvSlicedBox(qTexVc, poseStack.last(), -1.0f, -3.0f, -6.0f, 2.0f, 4.0f, 2.0f,
                        nsx0, nsx1, 0.0f, 4.0f, 0.0f, 2.0f, 24, 0, texW, texH, 0.0f, packedLight);
            }

            // Cut-plane wet arterial lining & blood-rooted jagged fangs along the cracked edge
            if (includeInterior) {
                VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
                float cutY = (q < 2) ? (by + splitY - 0.55f) : (by + splitY);
                float innerX0 = bx + sx0 + (q % 2 == 0 ? 0.30f : 0.0f);
                float innerX1 = bx + sx1 - (q % 2 == 1 ? 0.30f : 0.0f);
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        innerX0, cutY, bz + 0.35f, innerX1, cutY + 0.55f, bz + bd - 0.35f,
                        88, 8, 12, 255, packedLight);
                // Wet torn crimson lip along front cut margin
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        innerX0, cutY + (q < 2 ? 0.12f : -0.10f), bz + 0.15f,
                        innerX1, cutY + 0.45f, bz + 0.72f,
                        136, 12, 18, 255, packedLight);

                // Inner vertical side arterial lining
                float sideCutX0 = (q % 2 == 0) ? (bx + halfW - 0.45f) : (bx + halfW);
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        sideCutX0, by + sy0 + 0.35f, bz + 0.35f, sideCutX0 + 0.45f, by + sy1 - 0.35f, bz + bd - 0.35f,
                        88, 8, 12, 255, packedLight);

                // Blood-rooted staggered ivory fangs with blood-dipped tips on alternating teeth
                int toothIdx = 0;
                for (float tx = bx + sx0 + 0.52f; tx < bx + sx1 - 0.52f; tx += 1.08f) {
                    boolean bloodTipped = (toothIdx % 2 == 0);
                    float tLen = bloodTipped ? 0.98f : 0.62f;
                    float rootY0 = (q < 2) ? (by + splitY - 0.25f) : (by + splitY - 0.15f);
                    float rootY1 = (q < 2) ? (by + splitY + 0.15f) : (by + splitY + 0.25f);
                    drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            tx - 0.06f, rootY0, bz + 0.38f, tx + 0.48f, rootY1, bz + 1.08f,
                            114, 10, 14, 255, packedLight);

                    float ty0 = (q < 2) ? (by + splitY - 0.05f) : (by + splitY - tLen);
                    float ty1 = (q < 2) ? (by + splitY + tLen) : (by + splitY + 0.05f);
                    drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            tx, ty0, bz + 0.42f, tx + 0.42f, ty1, bz + 1.02f,
                            212, 200, 184, 255, packedLight);
                    if (bloodTipped) {
                        float tipY0 = (q < 2) ? (ty1 - 0.28f) : ty0;
                        float tipY1 = (q < 2) ? ty1 : (ty0 + 0.28f);
                        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                                tx + 0.04f, tipY0, bz + 0.40f, tx + 0.38f, tipY1, bz + 0.92f,
                                150, 16, 20, 255, packedLight);
                    }
                    toothIdx++;
                }

                // Animated blood drips oozing from jaw & cheek seams
                if (q == 0 || q == 2) {
                    drawHangingBloodDrip(solidVc, poseStack.last(),
                            bx + 1.0f, by + (q == 0 ? splitY - 0.1f : bh - 0.2f), bz + 0.35f,
                            q * 0.37f, ageInTicks, p, packedLight);
                } else {
                    drawHangingBloodDrip(solidVc, poseStack.last(),
                            bx + bw - 1.0f, by + (q == 1 ? splitY - 0.1f : bh - 0.2f), bz + 0.35f,
                            q * 0.29f, ageInTicks, p, packedLight);
                }
            }
            poseStack.popPose();
        }

        // Deep hollow throat void + twitching tongue/stalk + taut crimson tendons + sunken bloodshot eyes
        if (includeInterior) {
            VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
            float coreShrink = 0.95f;
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + coreShrink, by + coreShrink, bz + bd * 0.50f,
                    bx + bw - coreShrink, by + bh - coreShrink, bz + bd - 0.35f,
                    8, 2, 4, 255, packedLight);
            // Wet dark-crimson gullet wall
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW - 1.15f, by + splitY - 0.35f, bz + bd * 0.44f,
                    bx + halfW + 1.15f, by + splitY + 0.95f, bz + bd * 0.72f,
                    64, 6, 10, 255, packedLight);

            // Twitching dark-crimson tongue/stalk protruding from black throat
            float tTwitchX = Mth.sin(ageInTicks * 0.35f) * 0.45f * p;
            float tTwitchY = Mth.cos(ageInTicks * 0.52f) * 0.28f * p;
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    hingeX - 0.72f + tTwitchX * 0.4f, hingeY - 0.15f + tTwitchY * 0.4f, bz + bd * 0.18f,
                    hingeX + 0.72f + tTwitchX * 0.4f, hingeY + 0.65f + tTwitchY * 0.4f, bz + bd * 0.54f,
                    118, 12, 20, 255, packedLight);
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    hingeX - 0.35f + tTwitchX, hingeY + 0.05f + tTwitchY, bz - 0.35f * p,
                    hingeX + 0.35f + tTwitchX, hingeY + 0.48f + tTwitchY, bz + bd * 0.22f,
                    158, 18, 26, 255, packedLight);

            // Stretched trembling crimson tendon strands spanning the cracked skull & open jaw
            float tendTrem = Mth.sin(ageInTicks * 0.45f) * 0.12f * p;
            drawFleshTendons(solidVc, poseStack.last(),
                    bx + 1.2f, by + splitY - 1.4f, bz + bd * 0.22f,
                    bx + bw - 1.2f, by + splitY + 1.6f + tendTrem, bz + bd * 0.28f,
                    0.34f, 134, 12, 18, packedLight);
            drawFleshTendons(solidVc, poseStack.last(),
                    bx + bw - 1.3f, by + splitY - 1.2f, bz + bd * 0.26f,
                    bx + 1.3f, by + splitY + 1.8f - tendTrem, bz + bd * 0.22f,
                    0.30f, 162, 16, 22, packedLight);
            drawFleshTendons(solidVc, poseStack.last(),
                    hingeX - 1.8f, by + 1.5f, bz + bd * 0.28f,
                    hingeX + 1.6f, by + 2.4f + tendTrem, bz + bd * 0.24f,
                    0.28f, 134, 12, 18, packedLight);
            drawFleshTendons(solidVc, poseStack.last(),
                    hingeX - 1.4f, by + splitY - 0.6f, bz + 0.65f,
                    hingeX + 1.3f, by + bh - 1.2f - tendTrem, bz + 0.85f,
                    0.30f, 162, 16, 22, packedLight);

            if (withInnerEyes) {
                float eyeZ = bz + bd * 0.46f;
                draw3dEyeCubePx(solidVc, poseStack, hingeX - 1.15f, by + splitY - 1.25f, eyeZ, 0.72f * p, 0x00800080);
                draw3dEyeCubePx(solidVc, poseStack, hingeX + 0.95f, by + splitY - 0.55f, eyeZ, 0.55f * p, 0x00800080);
            }
        }
        if (texVc == null) {
            return;
        }
    }

    /**
     * Cracks open a quadruped head (Sheep or Cow) around an explicit shared hinge so exterior fur/wool
     * and the underlying skull move together without giant cartoon petals or wool covering the snout.
     */
    public static void renderQuadrupedCrackedHead(PoseStack poseStack, MultiBufferSource buffer,
                                                  ResourceLocation entityTex, int texW, int texH,
                                                  float bx, float by, float bz, float bw, float bh, float bd,
                                                  float hingeX, float hingeY, float hingeZ,
                                                  int baseU, int baseV, float inflatePx,
                                                  float progress, boolean includeInterior, boolean withInnerEyes,
                                                  float ageInTicks, int packedLight) {
        if (progress <= 0.01f) {
            return;
        }
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        float halfW = bw * 0.5f;
        float splitY = bh * 0.60f;

        float[][] quads = {
                {0.0f, halfW, 0.0f, splitY, -4.0f, 7.5f, -2.5f},   // Upper-Right (-X)
                {halfW, bw, 0.0f, splitY, -3.0f, -8.5f, 2.0f},     // Upper-Left (+X)
                {0.0f, halfW, splitY, bh, 40.0f, 5.0f, 2.0f},      // Lower-Right Jaw (-X)
                {halfW, bw, splitY, bh, 44.0f, -4.0f, -2.0f}       // Lower-Left Jaw (+X)
        };

        for (int q = 0; q < 4; q++) {
            float sx0 = quads[q][0], sx1 = quads[q][1];
            float sy0 = quads[q][2], sy1 = quads[q][3];
            float rx = quads[q][4] * p, ry = quads[q][5] * p, rz = quads[q][6] * p;

            poseStack.pushPose();
            poseStack.translate(hingeX / 16.0f, hingeY / 16.0f, hingeZ / 16.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.mulPose(Axis.YP.rotationDegrees(ry));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
            poseStack.translate(-hingeX / 16.0f, -hingeY / 16.0f, -hingeZ / 16.0f);

            VertexConsumer qTexVc = buffer.getBuffer(RenderType.entityCutoutNoCull(entityTex));
            drawUvSlicedBox(qTexVc, poseStack.last(), bx, by, bz, bw, bh, bd,
                    sx0, sx1, sy0, sy1, 0.0f, bd, baseU, baseV, texW, texH, inflatePx, packedLight);

            if (includeInterior) {
                VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
                float cutY = (q < 2) ? (by + splitY - 0.45f) : (by + splitY);
                float innerX0 = bx + sx0 + (q % 2 == 0 ? 0.25f : 0.0f);
                float innerX1 = bx + sx1 - (q % 2 == 1 ? 0.25f : 0.0f);
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        innerX0, cutY, bz + 0.35f, innerX1, cutY + 0.45f, bz + bd - 0.35f,
                        88, 8, 12, 255, packedLight);
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        innerX0, cutY + (q < 2 ? 0.08f : -0.08f), bz + 0.15f,
                        innerX1, cutY + 0.38f, bz + 0.65f,
                        136, 12, 18, 255, packedLight);

                float sideCutX0 = (q % 2 == 0) ? (bx + halfW - 0.40f) : (bx + halfW);
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        sideCutX0, by + sy0 + 0.35f, bz + 0.35f, sideCutX0 + 0.40f, by + sy1 - 0.35f, bz + bd - 0.35f,
                        88, 8, 12, 255, packedLight);

                int toothIdx = 0;
                for (float tx = bx + sx0 + 0.45f; tx < bx + sx1 - 0.45f; tx += 0.98f) {
                    boolean bloodTipped = (toothIdx % 2 == 0);
                    float tLen = bloodTipped ? 0.90f : 0.54f;
                    float rootY0 = (q < 2) ? (by + splitY - 0.22f) : (by + splitY - 0.12f);
                    float rootY1 = (q < 2) ? (by + splitY + 0.12f) : (by + splitY + 0.22f);
                    drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            tx - 0.05f, rootY0, bz + 0.38f, tx + 0.44f, rootY1, bz + 1.02f,
                            114, 10, 14, 255, packedLight);

                    float ty0 = (q < 2) ? (by + splitY - 0.05f) : (by + splitY - tLen);
                    float ty1 = (q < 2) ? (by + splitY + tLen) : (by + splitY + 0.05f);
                    drawSolidColoredBoxPx(solidVc, poseStack.last(),
                            tx, ty0, bz + 0.42f, tx + 0.38f, ty1, bz + 0.98f,
                            212, 200, 184, 255, packedLight);
                    if (bloodTipped) {
                        float tipY0 = (q < 2) ? (ty1 - 0.25f) : ty0;
                        float tipY1 = (q < 2) ? ty1 : (ty0 + 0.25f);
                        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                                tx + 0.04f, tipY0, bz + 0.40f, tx + 0.34f, tipY1, bz + 0.90f,
                                150, 16, 20, 255, packedLight);
                    }
                    toothIdx++;
                }

                if (q >= 2) {
                    drawHangingBloodDrip(solidVc, poseStack.last(),
                            bx + (q == 2 ? 0.85f : bw - 0.85f), by + bh - 0.15f, bz + 0.40f,
                            q * 0.33f, ageInTicks, p, packedLight);
                }
            }
            poseStack.popPose();
        }

        if (includeInterior) {
            VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
            float coreShrink = 0.80f;
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + coreShrink, by + coreShrink, bz + bd * 0.44f,
                    bx + bw - coreShrink, by + bh - coreShrink, bz + bd - 0.30f,
                    8, 2, 4, 255, packedLight);
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW - 0.95f, by + splitY - 0.25f, bz + bd * 0.38f,
                    bx + halfW + 0.95f, by + splitY + 0.80f, bz + bd * 0.68f,
                    64, 6, 10, 255, packedLight);

            // Twitching tongue & stretched snout tendons across open jaw
            float tTwitch = Mth.sin(ageInTicks * 0.35f) * 0.35f * p;
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW - 0.45f + tTwitch, by + splitY - 0.10f, bz + 0.25f,
                    bx + halfW + 0.45f + tTwitch, by + splitY + 0.55f, bz + bd * 0.46f,
                    148, 16, 22, 255, packedLight);

            float tendTrem = Mth.sin(ageInTicks * 0.45f) * 0.10f * p;
            drawFleshTendons(solidVc, poseStack.last(),
                    bx + 0.9f, by + splitY - 1.1f, bz + 0.65f,
                    bx + bw - 0.9f, by + splitY + 1.4f + tendTrem, bz + 0.85f,
                    0.30f, 134, 12, 18, packedLight);
            drawFleshTendons(solidVc, poseStack.last(),
                    bx + bw - 0.9f, by + splitY - 0.9f, bz + 0.80f,
                    bx + 0.9f, by + splitY + 1.6f - tendTrem, bz + 0.65f,
                    0.28f, 162, 16, 22, packedLight);
            drawFleshTendons(solidVc, poseStack.last(),
                    bx + halfW - 1.1f, by + 1.2f, bz + 0.9f,
                    bx + halfW + 1.1f, by + bh - 0.9f + tendTrem, bz + 1.1f,
                    0.26f, 134, 12, 18, packedLight);

            if (withInnerEyes) {
                float eyeZ = bz + bd * 0.46f;
                draw3dEyeCubePx(solidVc, poseStack, bx + halfW - 0.65f, by + splitY - 1.15f, eyeZ, 0.60f * p, 0x00800080);
            }
        }
    }

    /**
     * Splits torso down the sternum into Left & Right 3D textured halves swinging open around the rear spine,
     * revealing a bloody vertebra spine, 4 pairs of blood-rooted ivory ribs, stretched tendons, and a beating exposed heart.
     */
    public static void renderSplitTorso(PoseStack poseStack, MultiBufferSource buffer,
                                        ResourceLocation entityTex, int texW, int texH,
                                        float bx, float by, float bz, float bw, float bh, float bd,
                                        int baseU, int baseV, float progress, float ageInTicks, int packedLight) {
        if (progress <= 0.01f) {
            return;
        }
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        float halfW = bw * 0.5f;
        float hingeZ = bz + bd;

        // 2 hinged chest halves swinging open around spine
        for (int side = 0; side < 2; side++) {
            float sx0 = (side == 0) ? 0.0f : halfW;
            float sx1 = (side == 0) ? halfW : bw;
            float seamX = (side == 0) ? (bx + halfW - 0.1f) : (bx + halfW + 0.1f);
            float openYaw = (side == 0 ? 40.0f : -40.0f) * p;

            poseStack.pushPose();
            poseStack.translate(seamX / 16.0f, (by + bh * 0.5f) / 16.0f, hingeZ / 16.0f);
            poseStack.mulPose(Axis.YP.rotationDegrees(openYaw));
            poseStack.translate(-seamX / 16.0f, -(by + bh * 0.5f) / 16.0f, -hingeZ / 16.0f);

            VertexConsumer texVc = buffer.getBuffer(RenderType.entityCutoutNoCull(entityTex));
            drawUvSlicedBox(texVc, poseStack.last(), bx, by, bz, bw, bh, bd,
                    sx0, sx1, 0.0f, bh, 0.0f, bd, baseU, baseV, texW, texH, 0.0f, packedLight);

            // Cut-edge torn wet crimson meat slice along opened sternum
            VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
            float sliceX0 = (side == 0) ? (bx + halfW - 0.55f) : (bx + halfW);
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    sliceX0, by + 0.35f, bz + 0.25f, sliceX0 + 0.55f, by + bh - 0.35f, bz + bd - 0.25f,
                    118, 12, 18, 255, packedLight);
            poseStack.popPose();
        }

        VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
        // Dark hollow cavity backing
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                bx + 1.1f, by + 0.9f, bz + bd * 0.62f,
                bx + bw - 1.1f, by + bh - 0.9f, bz + bd - 0.22f,
                10, 2, 4, 255, packedLight);

        // 5 stacked pale vertebrae separated by bloody crimson discs
        for (int v = 0; v < 5; v++) {
            float vy = by + 1.1f + v * 2.0f;
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW - 0.85f, vy, bz + bd * 0.50f,
                    bx + halfW + 0.85f, vy + 1.35f, bz + bd - 0.28f,
                    196, 186, 174, 255, packedLight);
            if (v < 4) {
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        bx + halfW - 0.72f, vy + 1.35f, bz + bd * 0.52f,
                        bx + halfW + 0.72f, vy + 2.0f, bz + bd - 0.32f,
                        114, 10, 16, 255, packedLight);
            }
        }

        // 4 pairs of blood-rooted ivory ribs curving forward & outward
        for (int r = 0; r < 4; r++) {
            float ry = by + 1.6f + r * 2.35f;
            float reach = (2.85f - r * 0.16f) * p;
            // Bloody rib roots
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW - 1.1f, ry, bz + bd * 0.32f,
                    bx + halfW + 1.1f, ry + 0.82f, bz + bd * 0.56f,
                    128, 18, 22, 255, packedLight);
            // Jagged pale ivory rib arcs
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW - 0.6f - reach, ry, bz + bd * 0.20f,
                    bx + halfW - 0.7f, ry + 0.82f, bz + bd * 0.48f,
                    218, 208, 194, 255, packedLight);
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    bx + halfW + 0.7f, ry, bz + bd * 0.20f,
                    bx + halfW + 0.6f + reach, ry + 0.82f, bz + bd * 0.48f,
                    218, 208, 194, 255, packedLight);
        }

        // 4 stretched diagonal sinew tendons spanning the split chest flaps
        float flapOpen = 1.4f * p;
        drawFleshTendons(solidVc, poseStack.last(),
                bx + halfW - 1.2f - flapOpen, by + 2.0f, bz + 0.45f,
                bx + halfW + 1.2f + flapOpen, by + 4.8f, bz + 0.55f,
                0.34f, 134, 12, 18, packedLight);
        drawFleshTendons(solidVc, poseStack.last(),
                bx + halfW + 1.2f + flapOpen, by + 2.5f, bz + 0.45f,
                bx + halfW - 1.2f - flapOpen, by + 6.4f, bz + 0.55f,
                0.30f, 162, 16, 22, packedLight);
        drawFleshTendons(solidVc, poseStack.last(),
                bx + halfW - 1.0f - flapOpen, by + 5.8f, bz + 0.50f,
                bx + halfW + 1.0f + flapOpen, by + 8.8f, bz + 0.60f,
                0.32f, 134, 12, 18, packedLight);
        drawFleshTendons(solidVc, poseStack.last(),
                bx + halfW + 1.0f + flapOpen, by + 6.6f, bz + 0.50f,
                bx + halfW - 1.0f - flapOpen, by + 9.8f, bz + 0.58f,
                0.28f, 162, 16, 22, packedLight);

        // Beating exposed heart & coiled viscera inside thoracic cavity
        drawThrobbingHeartAndViscera(solidVc, poseStack, bx + halfW, by + bh * 0.42f, bz + bd * 0.42f, p, ageInTicks, packedLight);

        // 3 animated blood drips oozing down the lower sternum
        drawHangingBloodDrip(solidVc, poseStack.last(), bx + halfW - 1.1f, by + bh - 1.2f, bz + 0.45f, 0.11f, ageInTicks, p, packedLight);
        drawHangingBloodDrip(solidVc, poseStack.last(), bx + halfW, by + bh - 0.6f, bz + 0.65f, 0.47f, ageInTicks, p, packedLight);
        drawHangingBloodDrip(solidVc, poseStack.last(), bx + halfW + 1.2f, by + bh - 1.4f, bz + 0.45f, 0.79f, ageInTicks, p, packedLight);
    }

    /**
     * 5 stacked, crooked S-bending 3D neck vertebrae cuboids with raw torn crimson neck muscle & dorsal spine knobs.
     */
    public static void renderSegmentedNeck(PoseStack poseStack, MultiBufferSource buffer,
                                           float totalHeightBlocks, float progress,
                                           int rSkin, int gSkin, int bSkin, float ageInTicks, int packedLight) {
        if (progress <= 0.02f || totalHeightBlocks <= 0.02f) {
            return;
        }
        VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
        int segments = 5;
        float segH = totalHeightBlocks / segments;
        for (int i = 0; i < segments; i++) {
            float t = (i + 0.5f) / segments;
            float bendX = Mth.sin(t * Mth.PI * 1.4f) * 0.048f * progress;
            float bendZ = Mth.cos(t * Mth.PI) * 0.034f * progress;
            float yBot = -i * segH + 0.02f;
            float yTop = -(i + 1) * segH - 0.01f;
            float hw = 0.068f - 0.008f * (i % 2);
            boolean rawMuscle = (i % 2 == 1);
            int rSeg = rawMuscle ? 112 : rSkin;
            int gSeg = rawMuscle ? 12 : gSkin;
            int bSeg = rawMuscle ? 16 : bSkin;
            poseStack.pushPose();
            poseStack.translate(bendX, 0.0f, bendZ);
            drawSolidColoredBoxBlocks(solidVc, poseStack.last(),
                    -hw, yTop, -hw, hw, yBot, hw,
                    rSeg, gSeg, bSeg, 255, packedLight);
            // Bloody dark arterial notch ring between segments
            drawSolidColoredBoxBlocks(solidVc, poseStack.last(),
                    -hw * 0.88f, yBot - 0.028f, -hw * 0.88f, hw * 0.88f, yBot, hw * 0.88f,
                    78, 8, 12, 255, packedLight);
            // Protruding pale dorsal vertebra knob poking out the back (+Z)
            drawSolidColoredBoxBlocks(solidVc, poseStack.last(),
                    -0.022f, (yTop + yBot) * 0.5f - 0.022f, hw * 0.72f,
                    0.022f, (yTop + yBot) * 0.5f + 0.022f, hw + 0.036f * progress,
                    196, 186, 174, 255, packedLight);
            poseStack.popPose();
        }
        drawHangingBloodDrip(solidVc, poseStack.last(), -0.6f, -0.5f, -0.8f, 0.21f, ageInTicks, progress, packedLight);
        drawHangingBloodDrip(solidVc, poseStack.last(), 0.7f, -1.2f, -0.7f, 0.68f, ageInTicks, progress, packedLight);
    }

    /**
     * 2-segment reverse-elbow jointed hyper-arms with protruding bone fracture spurs & blood-caked claws.
     */
    public static void renderArticulatedHyperArms(PoseStack poseStack, MultiBufferSource buffer,
                                                  ResourceLocation armTex, int texW, int texH,
                                                  int baseU, int baseV, boolean villagerRobe,
                                                  float shoulderSpanX, float shoulderY,
                                                  float limbSwing, float limbSwingAmount,
                                                  float partialTick, float tickCount, float progress, int packedLight) {
        if (progress <= 0.02f) {
            return;
        }
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        float ageInTicks = tickCount + partialTick;
        float upperLenPx = 8.5f * p;
        float foreLenPx = 9.5f * p;
        float armW = villagerRobe ? 3.2f : 3.4f;
        float halfW = armW * 0.5f;
        float swing = Mth.cos(limbSwing * 0.6662f) * 18.0f * limbSwingAmount;
        float idleSway = Mth.sin(ageInTicks * 0.055f) * 3.0f;

        // Switching render types can finish the previous batch. Acquire each arm segment in draw order.
        RenderType skin = RenderType.entityCutoutNoCull(armTex);
        RenderType tissue = RenderType.entityCutoutNoCull(ORGANS_TEX);

        for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            poseStack.translate(side * shoulderSpanX, shoulderY, 0.0f);
            poseStack.mulPose(Axis.ZP.rotationDegrees(side * (9.0f * p + idleSway)));
            poseStack.mulPose(Axis.XP.rotationDegrees(18.0f * p + side * swing));

            VertexConsumer upper = buffer.getBuffer(villagerRobe ? tissue : skin);
            // Segment 1: Upper Arm
            if (villagerRobe) {
                drawSolidColoredBoxPx(upper, poseStack.last(),
                        -halfW, 0.0f, -halfW, halfW, upperLenPx, halfW,
                        86, 58, 41, 255, packedLight);
            } else {
                drawUvSlicedBox(upper, poseStack.last(),
                        -halfW, 0.0f, -halfW, armW, 12.0f, 4.0f,
                        0.0f, armW, 0.0f, Math.min(12.0f, upperLenPx), 0.0f, 4.0f,
                        baseU, baseV, texW, texH, 0.0f, packedLight);
            }

            VertexConsumer solidVc = buffer.getBuffer(tissue);
            // Reverse-jointed snapped elbow hinge with protruding fractured bone spur & arterial wound
            poseStack.translate(0.0f, upperLenPx / 16.0f, 0.0f);
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    -halfW * 0.92f, -0.75f, -halfW * 0.92f,
                    halfW * 0.92f, 0.95f, halfW * 1.15f,
                    134, 10, 16, 255, packedLight);
            drawSolidColoredBoxPx(solidVc, poseStack.last(),
                    -0.48f, -0.45f, halfW * 0.55f,
                    0.48f, 0.45f, halfW + 1.85f * p,
                    210, 200, 186, 255, packedLight);

            poseStack.mulPose(Axis.XP.rotationDegrees(-36.0f * p));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-side * 8.0f * p));

            // Segment 2: Gaunt Forearm
            if (villagerRobe) {
                drawSolidColoredBoxPx(solidVc, poseStack.last(),
                        -halfW * 0.85f, 0.0f, -halfW * 0.85f, halfW * 0.85f, foreLenPx, halfW * 0.85f,
                        66, 44, 31, 255, packedLight);
            } else {
                float drawForeLen = Math.min(8.0f, foreLenPx);
                float sy0 = 12.0f - drawForeLen;
                drawUvSlicedBox(buffer.getBuffer(skin), poseStack.last(),
                        -halfW * 0.85f, -sy0, -2.0f, armW, 12.0f, 4.0f,
                        0.0f, armW, sy0, 12.0f, 0.0f, 4.0f,
                        baseU, baseV, texW, texH, 0.0f, packedLight);
            }

            solidVc = buffer.getBuffer(tissue);
            // Segment 3: Three separate 2-joint crooked skeletal fingers tipped with blood-caked claws
            poseStack.translate(0.0f, foreLenPx / 16.0f, 0.0f);
            for (int f = -1; f <= 1; f++) {
                float fingerTwitch = Mth.sin(ageInTicks * 0.42f + f * 2.1f + side) * 5.5f * p;
                poseStack.pushPose();
                poseStack.translate(f * 0.036f, -0.01f, (f == 0 ? -0.012f : 0.01f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(f * 10.0f * p));
                poseStack.mulPose(Axis.XP.rotationDegrees(-16.0f * p + fingerTwitch));
                drawSolidColoredBoxBlocks(solidVc, poseStack.last(),
                        -0.013f, 0.0f, -0.013f, 0.013f, 0.14f * p, 0.013f,
                        188, 174, 164, 255, packedLight);
                poseStack.translate(0.0f, 0.135f * p, 0.0f);
                poseStack.mulPose(Axis.XP.rotationDegrees(-24.0f * p + fingerTwitch * 0.8f));
                drawSolidColoredBoxBlocks(solidVc, poseStack.last(),
                        -0.010f, 0.0f, -0.010f, 0.010f, 0.09f * p, 0.010f,
                        114, 8, 14, 255, packedLight);
                drawSolidColoredBoxBlocks(solidVc, poseStack.last(),
                        -0.008f, 0.09f * p, -0.008f, 0.008f, 0.14f * p, 0.008f,
                        162, 14, 20, 255, packedLight);
                if (f == 0) {
                    drawHangingBloodDrip(solidVc, poseStack.last(),
                            0.0f, 2.2f * p, 0.0f, side * 0.31f + 0.5f, ageInTicks, p, packedLight);
                }
                poseStack.popPose();
            }
            poseStack.popPose();
        }
    }

    /**
     * Spans 4 overlapping stepped cuboids between two pixel points to form taut stretched crimson sinew tendons.
     */
    public static void drawFleshTendons(VertexConsumer solidVc, PoseStack.Pose pose,
                                        float x0, float y0, float z0,
                                        float x1, float y1, float z1,
                                        float thicknessPx, int r, int g, int b, int light) {
        float half = thicknessPx * 0.5f;
        int steps = 4;
        for (int i = 0; i < steps; i++) {
            float t0 = i / (float) steps;
            float t1 = (i + 1.0f) / steps;
            float sag0 = 4.0f * t0 * (1.0f - t0) * 0.25f;
            float sag1 = 4.0f * t1 * (1.0f - t1) * 0.25f;
            float ax = Mth.lerp(t0, x0, x1);
            float ay = Mth.lerp(t0, y0, y1) + sag0;
            float az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1);
            float by = Mth.lerp(t1, y0, y1) + sag1;
            float bz = Mth.lerp(t1, z0, z1);
            drawSolidColoredBoxPx(solidVc, pose,
                    Math.min(ax, bx) - half, Math.min(ay, by) - half, Math.min(az, bz) - half,
                    Math.max(ax, bx) + half, Math.max(ay, by) + half, Math.max(az, bz) + half,
                    r, g, b, 255, light);
        }
    }

    /**
     * Draws a clinging venous blood clot and an animated dripping arterial droplet descending downward (+Y).
     */
    public static void drawHangingBloodDrip(VertexConsumer solidVc, PoseStack.Pose pose,
                                            float px, float py, float pz,
                                            float phaseOffset, float ageInTicks, float progress, int light) {
        if (progress <= 0.05f) {
            return;
        }
        drawSolidColoredBoxPx(solidVc, pose,
                px - 0.24f, py - 0.12f, pz - 0.24f,
                px + 0.24f, py + 0.42f, pz + 0.24f,
                120, 8, 14, 255, light);
        float rawCycle = (ageInTicks * 0.045f + phaseOffset) % 1.0f;
        float cycle = rawCycle < 0.0f ? rawCycle + 1.0f : rawCycle;
        float stretch = cycle < 0.35f ? (cycle / 0.35f) * 0.65f : 0.45f;
        float fall = cycle < 0.35f ? 0.0f : ((cycle - 0.35f) / 0.65f) * ((cycle - 0.35f) / 0.65f) * 2.4f * progress;
        float dy = py + 0.35f + fall;
        drawSolidColoredBoxPx(solidVc, pose,
                px - 0.18f, dy, pz - 0.18f,
                px + 0.18f, dy + 0.38f + stretch, pz + 0.18f,
                168, 12, 18, 255, light);
    }

    /**
     * Renders an asymmetrically pulsing dark-crimson heart wrapped in coiled viscera and an embedded bloodshot eye.
     */
    public static void drawThrobbingHeartAndViscera(VertexConsumer solidVc, PoseStack poseStack,
                                                    float cx, float cy, float cz,
                                                    float progress, float ageInTicks, int light) {
        if (progress <= 0.05f) {
            return;
        }
        float rawT = (ageInTicks * 0.055f) % 1.0f;
        float t = rawT < 0.0f ? rawT + 1.0f : rawT;
        float pulse = 1.0f + 0.16f * (expPeak(t, 0.14f) + 0.65f * expPeak(t, 0.32f));
        float h = 1.45f * progress * pulse;

        // Asymmetric beating crimson heart core
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                cx - h * 0.92f, cy - h * 0.85f, cz - h * 0.72f,
                cx + h * 0.85f, cy + h * 0.95f, cz + h * 0.75f,
                148, 12, 20, 255, light);
        // Upper aortic lump & coiled dark venous viscera
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                cx - h * 1.15f, cy + h * 0.25f, cz - h * 0.42f,
                cx + h * 0.35f, cy + h * 1.30f, cz + h * 0.55f,
                96, 8, 14, 255, light);
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                cx - h * 0.25f, cy - h * 1.15f, cz - h * 0.45f,
                cx + h * 1.12f, cy + h * 0.38f, cz + h * 0.48f,
                124, 14, 22, 255, light);

        // Sunken bloodshot eye embedded inside beating thoracic meat
        draw3dEyeCubePx(solidVc, poseStack, cx + 0.12f, cy - 0.10f, cz - h * 0.65f, 0.85f * progress, 0x00A000A0);
    }

    private static float expPeak(float t, float center) {
        float d = (t - center) * 14.0f;
        return (float) Math.exp(-(d * d));
    }

    public enum DarkEyeHeadKind {
        PLAYER,
        VILLAGER,
        SHEEP,
        COW
    }

    /**
     * Shader-safe pale pinpoint eyes glimpsed inside dark caves when unseen or viewed from afar.
     */
    public static void renderDarkGlimpseEyes(PoseStack poseStack, MultiBufferSource buffer,
                                            float progress, float ageInTicks, int entityId, DarkEyeHeadKind headKind) {
        if (progress <= 0.05f) {
            return;
        }
        // Periodic 2-tick natural blink per-entity so nearby impostors do not blink in unison
        if (Math.floorMod((int) Math.floor(ageInTicks) + entityId * 13, 74) < 2) {
            return;
        }
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        int alpha = Math.round(235.0f * p);
        VertexConsumer emissiveVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(
                com.abovethememe.client.vfx.CalligraphyVfxTextures.getWhitePixelRl()));
        switch (headKind) {
            case VILLAGER -> {
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        -2.15f, -5.85f, -4.22f, -1.45f, -5.25f, -4.04f,
                        246, 248, 224, alpha, 0x00F000F0);
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        1.45f, -5.85f, -4.22f, 2.15f, -5.25f, -4.04f,
                        246, 248, 224, alpha, 0x00F000F0);
            }
            case SHEEP -> {
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        -2.15f, -1.85f, -6.22f, -1.45f, -1.25f, -6.04f,
                        246, 248, 224, alpha, 0x00F000F0);
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        1.45f, -1.85f, -6.22f, 2.15f, -1.25f, -6.04f,
                        246, 248, 224, alpha, 0x00F000F0);
            }
            case COW -> {
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        -3.45f, -1.85f, -6.22f, -2.75f, -1.25f, -6.04f,
                        246, 248, 224, alpha, 0x00F000F0);
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        2.75f, -1.85f, -6.22f, 3.45f, -1.25f, -6.04f,
                        246, 248, 224, alpha, 0x00F000F0);
            }
            default -> {
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        -2.05f, -4.45f, -4.22f, -1.35f, -3.85f, -4.04f,
                        246, 248, 224, alpha, 0x00F000F0);
                drawSolidColoredBoxPx(emissiveVc, poseStack.last(),
                        1.35f, -4.45f, -4.22f, 2.05f, -3.85f, -4.04f,
                        246, 248, 224, alpha, 0x00F000F0);
            }
        }
    }

    /**
     * Recessed 3D dark-socketed gleaming eye cubes embedded directly into head/neck geometry.
     */
    public static void render3dBulgingEyes(PoseStack poseStack, MultiBufferSource buffer,
                                           float progress, boolean animalHead, boolean splitHeadOpen) {
        if (progress <= 0.04f) {
            return;
        }
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        VertexConsumer solidVc = buffer.getBuffer(RenderType.entityCutoutNoCull(ORGANS_TEX));
        if (animalHead) {
            draw3dEyeCubePx(solidVc, poseStack, -2.1f, -1.5f, -6.1f, 1.35f * p);
            draw3dEyeCubePx(solidVc, poseStack, 2.1f, -1.9f, -6.1f, 1.25f * p);
            draw3dEyeCubePx(solidVc, poseStack, 0.0f, -2.9f, -6.1f, 1.15f * p);
        } else if (!splitHeadOpen) {
            draw3dEyeCubePx(solidVc, poseStack, -1.8f, -5.2f, -4.1f, 1.35f * p);
            draw3dEyeCubePx(solidVc, poseStack, 1.8f, -4.9f, -4.1f, 1.35f * p);
            draw3dEyeCubePx(solidVc, poseStack, 0.0f, -6.8f, -4.1f, 1.20f * p);
            draw3dEyeCubePx(solidVc, poseStack, -4.1f, -4.6f, 0.5f, 1.15f * p);
        }
    }

    public static void draw3dEyeCubePx(VertexConsumer solidVc, PoseStack poseStack,
                                       float px, float py, float pz, float sizePx) {
        draw3dEyeCubePx(solidVc, poseStack, px, py, pz, sizePx, 0x00F000F0);
    }

    public static void draw3dEyeCubePx(VertexConsumer solidVc, PoseStack poseStack,
                                       float px, float py, float pz, float sizePx, int light) {
        if (sizePx <= 0.08f) {
            return;
        }
        float hs = sizePx * 0.5f;
        // Dark bruised recessed socket rim
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                px - hs * 1.28f, py - hs * 0.85f, pz - hs * 0.35f,
                px + hs * 1.28f, py + hs * 0.85f, pz + hs * 0.45f,
                22, 6, 10, 255, light);
        // Bloodshot pinkish-ivory sclera cube
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                px - hs * 0.92f, py - hs * 0.62f, pz - hs * 0.52f,
                px + hs * 0.92f, py + hs * 0.62f, pz + hs * 0.20f,
                218, 172, 168, 255, light);
        // Crimson iris ring framing pupil
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                px - hs * 0.48f, py - hs * 0.46f, pz - hs * 0.58f,
                px + hs * 0.48f, py + hs * 0.46f, pz - hs * 0.30f,
                122, 10, 16, 255, light);
        // Stark pinpoint black pupil slightly proud of sclera
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                px - hs * 0.24f, py - hs * 0.28f, pz - hs * 0.66f,
                px + hs * 0.24f, py + hs * 0.28f, pz - hs * 0.35f,
                6, 2, 4, 255, light);
        // Thin dark blood-tear streak trickling below socket
        drawSolidColoredBoxPx(solidVc, poseStack.last(),
                px - hs * 0.16f, py + hs * 0.62f, pz - hs * 0.48f,
                px + hs * 0.16f, py + hs * 1.48f, pz - hs * 0.22f,
                106, 8, 14, 255, light);
    }

    /**
     * Renders an exact pixel-space sub-box [sx0..sx1] x [sy0..sy1] x [sz0..sz1] sliced from an original
     * vanilla box (bx, by, bz, bw, bh, bd) with authentic vanilla UV net mapping on all 6 faces.
     */
    public static void drawUvSlicedBox(VertexConsumer vc, PoseStack.Pose pose,
                                       float bx, float by, float bz, float bw, float bh, float bd,
                                       float sx0, float sx1, float sy0, float sy1, float sz0, float sz1,
                                       int u, int v, int texW, int texH, float inflatePx, int light) {
        float x0 = (bx + sx0 - inflatePx) / 16.0f;
        float x1 = (bx + sx1 + inflatePx) / 16.0f;
        float y0 = (by + sy0 - inflatePx) / 16.0f; // Y-down: y0 is TOP
        float y1 = (by + sy1 + inflatePx) / 16.0f; // Y-down: y1 is BOTTOM
        float z0 = (bz + sz0 - inflatePx) / 16.0f; // -Z is FRONT
        float z1 = (bz + sz1 + inflatePx) / 16.0f; // +Z is BACK

        float tw = (float) texW;
        float th = (float) texH;

        // Front (-Z)
        quad(vc, pose,
                x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0,
                (u + bd + sx0) / tw, (v + bd + sy0) / th,
                (u + bd + sx1) / tw, (v + bd + sy1) / th,
                0, 0, -1, 255, 255, 255, 255, light);

        // Back (+Z)
        quad(vc, pose,
                x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1,
                (u + 2 * bd + bw + (bw - sx1)) / tw, (v + bd + sy0) / th,
                (u + 2 * bd + bw + (bw - sx0)) / tw, (v + bd + sy1) / th,
                0, 0, 1, 255, 255, 255, 255, light);

        // Right (-X)
        quad(vc, pose,
                x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1,
                (u + bd - sz1) / tw, (v + bd + sy0) / th,
                (u + bd - sz0) / tw, (v + bd + sy1) / th,
                -1, 0, 0, 255, 255, 255, 255, light);

        // Left (+X)
        quad(vc, pose,
                x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0,
                (u + bd + bw + sz0) / tw, (v + bd + sy0) / th,
                (u + bd + bw + sz1) / tw, (v + bd + sy1) / th,
                1, 0, 0, 255, 255, 255, 255, light);

        // Top (-Y)
        quad(vc, pose,
                x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0,
                (u + bd + sx0) / tw, (v + sz1) / th,
                (u + bd + sx1) / tw, (v + sz0) / th,
                0, -1, 0, 255, 255, 255, 255, light);

        // Bottom (+Y)
        quad(vc, pose,
                x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1,
                (u + bd + bw + sx0) / tw, (v + bd - sz0) / th,
                (u + bd + bw + sx1) / tw, (v + bd - sz1) / th,
                0, 1, 0, 255, 255, 255, 255, light);
    }

    public static void drawSolidColoredBoxPx(VertexConsumer vc, PoseStack.Pose pose,
                                             float px0, float py0, float pz0, float px1, float py1, float pz1,
                                             int r, int g, int b, int a, int light) {
        drawSolidColoredBoxBlocks(vc, pose,
                px0 / 16.0f, py0 / 16.0f, pz0 / 16.0f,
                px1 / 16.0f, py1 / 16.0f, pz1 / 16.0f,
                r, g, b, a, light);
    }

    public static void drawSolidColoredBoxBlocks(VertexConsumer vc, PoseStack.Pose pose,
                                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                                 int r, int g, int b, int a, int light) {
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, WU0, WV0, WU1, WV1, 0, 0, -1, r, g, b, a, light);
        quad(vc, pose, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, WU0, WV0, WU1, WV1, 0, 0, 1, r, g, b, a, light);
        quad(vc, pose, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, WU0, WV0, WU1, WV1, -1, 0, 0, r, g, b, a, light);
        quad(vc, pose, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, WU0, WV0, WU1, WV1, 1, 0, 0, r, g, b, a, light);
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, WU0, WV0, WU1, WV1, 0, -1, 0, r, g, b, a, light);
        quad(vc, pose, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, WU0, WV0, WU1, WV1, 0, 1, 0, r, g, b, a, light);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz,
                             int r, int g, int b, int a, int light) {
        Matrix4f m4 = p.pose();
        Matrix3f m3 = p.normal();
        Meshes.normal(Meshes.vertex(vc, m4, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x3, y3, z3).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
    }
}

package com.abovethememe.client.dayun;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.DayunTruckEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * High-craft UV-mapped articulated renderer for MEME-006 OOB-Dayun:
 * continuously transforms every truck sub-assembly (cab, chassis, doors, wheels, headlights)
 * into a towering 3.9-block Autobot Mech with overhead smash windup and volumetric headlight cones.
 */
public class DayunTruckRenderer extends EntityRenderer<DayunTruckEntity> {
    private static final ResourceLocation ATLAS_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/entity/dayun_truck.png");
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

    // UV regions inside 128x128 dayun_truck.png (normalized 0..1)
    private static final float[] UV_RED_CAB   = {0.0f, 0.0f, 0.5f, 0.5f};
    private static final float[] UV_WINDSHIELD = {0.5f, 0.0f, 1.0f, 0.25f};
    private static final float[] UV_GRILLE    = {0.5f, 0.25f, 1.0f, 0.5f};
    private static final float[] UV_BUMPER    = {0.0f, 0.5f, 0.5f, 0.75f};
    private static final float[] UV_TIRE      = {0.5f, 0.5f, 0.75f, 0.75f};
    private static final float[] UV_HEADLIGHT = {0.75f, 0.5f, 1.0f, 0.75f};
    private static final float[] UV_MECH_BLUE = {0.0f, 0.75f, 0.5f, 1.0f};
    private static final float[] UV_VISOR_RED = {0.5f, 0.75f, 1.0f, 1.0f};

    public DayunTruckRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 1.45f;
    }

    @Override
    public ResourceLocation getTextureLocation(DayunTruckEntity entity) {
        return ATLAS_TEX;
    }

    @Override
    public void render(DayunTruckEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        try {
            float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));

            int state = entity.getDayunState();
            float m = Mth.clamp(entity.getMechProgress(), 0.0f, 1.0f);
            float e = m * m * (3.0f - 2.0f * m); // smoothstep continuous morph 0..1
            float windup = Mth.clamp(entity.getSmashWindup(), 0.0f, 1.0f);
            float time = entity.tickCount + partialTick;
            float stride = state == DayunTruckEntity.STATE_MECH_CHASE_SMASH ? Mth.sin(time * 0.34f) * 26.0f : 0.0f;
            float wheelSpin = (state == DayunTruckEntity.STATE_TRUCK_CHARGE || state == DayunTruckEntity.STATE_TELEGRAPH)
                    ? (time * 32.0f) : 0.0f;

            if (state == DayunTruckEntity.STATE_FOLD_INTO_2D) {
                poseStack.scale(1.0f, 0.04f, 1.0f);
            }

            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(ATLAS_TEX));

            // 1. Torso / Cab Core: smoothly shifts from forward cab to upright Mech chest
            poseStack.pushPose();
            try {
                float cabPivotY = Mth.lerp(e, 1.45f, 2.35f);
                float cabZ = Mth.lerp(e, 1.05f, 0.0f);
                float cabPitch = Mth.lerp(e, 0.0f, -6.0f);
                float cabScaleX = Mth.lerp(e, 1.0f, 0.88f);
                float cabScaleZ = Mth.lerp(e, 1.0f, 0.78f);
                poseStack.translate(0.0f, cabPivotY, cabZ);
                poseStack.mulPose(Axis.XP.rotationDegrees(cabPitch));
                poseStack.scale(cabScaleX, 1.0f, cabScaleZ);

                PoseStack.Pose tp = poseStack.last();
                // Crimson cab body / Mech upper chest
                drawUvBox(vc, tp, -1.18f, -0.88f, -0.78f, 1.18f, 1.25f, 0.78f, UV_RED_CAB, 255, packedLight);
                // Tinted chest windshield plates (left & right split slightly during morph)
                float winSplit = e * 0.14f;
                drawUvBox(vc, tp, -1.04f - winSplit, 0.22f, 0.74f, -0.06f - winSplit, 1.02f, 0.84f, UV_WINDSHIELD, 255, packedLight);
                drawUvBox(vc, tp, 0.06f + winSplit, 0.22f, 0.74f, 1.04f + winSplit, 1.02f, 0.84f, UV_WINDSHIELD, 255, packedLight);
                // Chrome radiator abs
                drawUvBox(vc, tp, -0.68f, -0.72f, 0.75f, 0.68f, 0.08f, 0.84f, UV_GRILLE, 255, packedLight);
                // Glowing headlights / chest Reactor Core
                int headGlow = (state == DayunTruckEntity.STATE_TELEGRAPH && ((entity.tickCount / 2) % 2 == 0)) ? 255 : 230;
                drawUvBox(vc, tp, -1.08f, -0.68f, 0.76f, -0.76f, -0.36f, 0.86f, UV_HEADLIGHT, headGlow, 0xF000F0);
                drawUvBox(vc, tp, 0.76f, -0.68f, 0.76f, 1.08f, -0.36f, 0.86f, UV_HEADLIGHT, headGlow, 0xF000F0);
                // Hazard front bumper / Mech belt guard
                drawUvBox(vc, tp, -1.26f, -1.08f, 0.68f, 1.26f, -0.78f, 0.96f, UV_BUMPER, 255, packedLight);
            } finally {
                poseStack.popPose();
            }

            // 2. Pop-up Cobalt Autobot Mech Head + Glowing Crimson Visor + Twin Exhaust Stacks
            if (e > 0.12f) {
                poseStack.pushPose();
                try {
                    float headY = Mth.lerp(e, 2.35f, 3.60f);
                    poseStack.translate(0.0f, headY, 0.0f);
                    poseStack.scale(e, e, e);
                    PoseStack.Pose hp = poseStack.last();
                    drawUvBox(vc, hp, -0.38f, -0.30f, -0.38f, 0.38f, 0.42f, 0.38f, UV_MECH_BLUE, 255, packedLight);
                    // Ear antenna fins
                    drawUvBox(vc, hp, -0.48f, -0.10f, -0.14f, -0.36f, 0.56f, 0.14f, UV_GRILLE, 255, packedLight);
                    drawUvBox(vc, hp, 0.36f, -0.10f, -0.14f, 0.48f, 0.56f, 0.14f, UV_GRILLE, 255, packedLight);
                    // Glowing crimson visor
                    drawUvBox(vc, hp, -0.28f, -0.02f, 0.35f, 0.28f, 0.18f, 0.42f, UV_VISOR_RED, 255, 0xF000F0);
                    // Shoulder exhaust pipes
                    drawUvBox(vc, hp, -1.32f, -0.95f, -0.52f, -1.10f, 0.62f, -0.30f, UV_GRILLE, 255, packedLight);
                    drawUvBox(vc, hp, 1.10f, -0.95f, -0.52f, 1.32f, 0.62f, -0.30f, UV_GRILLE, 255, packedLight);
                } finally {
                    poseStack.popPose();
                }
            }

            // 3. Left & Right Rear Chassis Bed -> Unfold smoothly into Heavy Articulated Legs
            renderMorphedLeg(vc, poseStack, -1, e, stride, wheelSpin, packedLight);
            renderMorphedLeg(vc, poseStack, 1, e, -stride, wheelSpin, packedLight);

            // 4. Left & Right Cab Side Armor -> Unfold smoothly into Shoulders, Arms & Smash Fists
            renderMorphedArm(vc, poseStack, -1, e, windup, stride * 0.45f, wheelSpin, packedLight);
            renderMorphedArm(vc, poseStack, 1, e, windup, -stride * 0.45f, wheelSpin, packedLight);

            // 5. Volumetric Warm Headlight Beam Cones during Truck Ambush
            if (e < 0.35f && state != DayunTruckEntity.STATE_FOLD_INTO_2D) {
                float beamAlpha = (1.0f - e / 0.35f) * 0.28f;
                VertexConsumer tvc = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
                poseStack.pushPose();
                try {
                    poseStack.translate(0.0f, 0.90f, 1.92f);
                    drawLightBeam(tvc, poseStack.last(), -0.92f, 7.5f, beamAlpha);
                    drawLightBeam(tvc, poseStack.last(), 0.92f, 7.5f, beamAlpha);
                } finally {
                    poseStack.popPose();
                }
            }
        } finally {
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderMorphedLeg(VertexConsumer vc, PoseStack poseStack, int side,
                                         float e, float swingDeg, float wheelSpinDeg, int light) {
        poseStack.pushPose();
        try {
            // Truck position: rear cargo bed halves at z = -0.95, y = 0.85
            // Mech position: standing hip at x = side*0.58, y = 1.55, z = 0
            float hipX = Mth.lerp(e, side * 0.62f, side * 0.56f);
            float hipY = Mth.lerp(e, 0.85f, 1.55f);
            float hipZ = Mth.lerp(e, -0.95f, 0.0f);
            float unfoldPitch = Mth.lerp(e, -90.0f, 0.0f) + swingDeg;

            poseStack.translate(hipX, hipY, hipZ);
            poseStack.mulPose(Axis.XP.rotationDegrees(unfoldPitch));

            PoseStack.Pose p = poseStack.last();
            // Thigh/Cargo Half (cobalt steel & red shin)
            drawUvBox(vc, p, -0.46f, -1.52f, -0.44f, 0.46f, 0.08f, 0.44f, UV_MECH_BLUE, 255, light);
            drawUvBox(vc, p, -0.48f, -1.52f, -0.46f, 0.48f, -0.92f, 0.52f, UV_RED_CAB, 255, light);

            // Rear spinning tire mounted to outer leg/calf
            poseStack.pushPose();
            try {
                poseStack.translate(side * 0.54f, -0.95f, 0.0f);
                poseStack.mulPose(Axis.XP.rotationDegrees(wheelSpinDeg));
                drawUvBox(vc, poseStack.last(), -0.18f, -0.42f, -0.42f, 0.18f, 0.42f, 0.42f, UV_TIRE, 255, light);
            } finally {
                poseStack.popPose();
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderMorphedArm(VertexConsumer vc, PoseStack poseStack, int side,
                                         float e, float windup, float swingDeg, float wheelSpinDeg, int light) {
        poseStack.pushPose();
        try {
            // Truck: tucked alongside cab x = side*1.12, y = 1.15, z = 1.15
            // Mech: high wide shoulder x = side*1.36, y = 3.15, z = 0.0
            float sx = Mth.lerp(e, side * 1.08f, side * 1.38f);
            float sy = Mth.lerp(e, 1.10f, 3.15f);
            float sz = Mth.lerp(e, 1.15f, 0.0f);
            float armPitch = Mth.lerp(windup, -12.0f + swingDeg, -162.0f) * e;
            float armRoll = side * Mth.lerp(e, 0.0f, 10.0f);

            poseStack.translate(sx, sy, sz);
            poseStack.mulPose(Axis.XP.rotationDegrees(armPitch));
            poseStack.mulPose(Axis.ZP.rotationDegrees(armRoll));

            PoseStack.Pose p = poseStack.last();
            // Shoulder pauldron
            drawUvBox(vc, p, -0.36f, -0.35f, -0.45f, 0.36f, 0.42f, 0.45f, UV_RED_CAB, 255, light);
            if (e > 0.15f) {
                // Extended Mech arm & crimson smash fist
                poseStack.pushPose();
                try {
                    poseStack.scale(1.0f, e, e);
                    PoseStack.Pose ap = poseStack.last();
                    drawUvBox(vc, ap, -0.28f, -1.55f, -0.28f, 0.28f, -0.25f, 0.28f, UV_BUMPER, 255, light);
                    drawUvBox(vc, ap, -0.34f, -1.88f, -0.34f, 0.34f, -1.50f, 0.34f, UV_VISOR_RED, 255,
                            windup > 0.1f ? 0xF000F0 : light);
                } finally {
                    poseStack.popPose();
                }
            }
            // Front wheel folded along forearm/fender
            poseStack.pushPose();
            try {
                float wx = side * 0.22f;
                float wy = Mth.lerp(e, -0.68f, -0.82f);
                poseStack.translate(wx, wy, 0.0f);
                poseStack.mulPose(Axis.XP.rotationDegrees(wheelSpinDeg));
                drawUvBox(vc, poseStack.last(), -0.18f, -0.42f, -0.42f, 0.18f, 0.42f, 0.42f, UV_TIRE, 255, light);
            } finally {
                poseStack.popPose();
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawLightBeam(VertexConsumer vc, PoseStack.Pose pose, float cx, float len, float alpha) {
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();
        int a0 = (int) (255 * alpha);
        int a1 = 0;
        // Horizontal and vertical crossed additive-look volumetric quad
        vc.vertex(m4, cx - 0.15f, -0.12f, 0.0f).color(255, 245, 160, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, cx + 0.15f, -0.12f, 0.0f).color(255, 245, 160, a0).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, cx + 1.05f, -0.45f, len).color(255, 240, 140, a1).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, cx - 1.05f, -0.45f, len).color(255, 240, 140, a1).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 0, 1, 0).endVertex();

        vc.vertex(m4, cx, -0.18f, 0.0f).color(255, 245, 160, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 1, 0, 0).endVertex();
        vc.vertex(m4, cx, 0.18f, 0.0f).color(255, 245, 160, a0).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 1, 0, 0).endVertex();
        vc.vertex(m4, cx, 0.85f, len).color(255, 240, 140, a1).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 1, 0, 0).endVertex();
        vc.vertex(m4, cx, -0.75f, len).color(255, 240, 140, a1).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(m3, 1, 0, 0).endVertex();
    }

    public static void drawUvBox(VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 float[] uv, int tintBright, int light) {
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();
        float u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3];
        int hi = tintBright;
        int lo = (int) (tintBright * 0.82f);

        quadUv(vc, m4, m3, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, u0, v1, u1, v0, hi, light);
        quadUv(vc, m4, m3, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, u0, v1, u1, v0, lo, light);
        quadUv(vc, m4, m3, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, u0, v1, u1, v0, lo, light);
        quadUv(vc, m4, m3, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, u0, v1, u1, v0, lo, light);
        quadUv(vc, m4, m3, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, u0, v1, u1, v0, hi, light);
        quadUv(vc, m4, m3, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, u0, v1, u1, v0, lo, light);
    }

    private static void quadUv(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                               float x0, float y0, float z0,
                               float x1, float y1, float z1,
                               float x2, float y2, float z2,
                               float x3, float y3, float z3,
                               float nx, float ny, float nz,
                               float u0, float v1, float u1, float v0,
                               int shade, int light) {
        vc.vertex(m4, x0, y0, z0).color(shade, shade, shade, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x1, y1, z1).color(shade, shade, shade, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x2, y2, z2).color(shade, shade, shade, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x3, y3, z3).color(shade, shade, shade, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
    }

    public static void drawBox(VertexConsumer vc, PoseStack.Pose pose,
                               float x0, float y0, float z0, float x1, float y1, float z1,
                               int r, int g, int b, int a, int light) {
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();
        int dr = (int) (r * 0.82f);
        int dg = (int) (g * 0.82f);
        int db = (int) (b * 0.82f);
        quadCol(vc, m4, m3, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, a, light);
        quadCol(vc, m4, m3, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, dr, dg, db, a, light);
        quadCol(vc, m4, m3, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, dr, dg, db, a, light);
        quadCol(vc, m4, m3, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, dr, dg, db, a, light);
        quadCol(vc, m4, m3, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, a, light);
        quadCol(vc, m4, m3, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, dr, dg, db, a, light);
    }

    private static void quadCol(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float nx, float ny, float nz,
                                int r, int g, int b, int a, int light) {
        vc.vertex(m4, x0, y0, z0).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x1, y1, z1).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x2, y2, z2).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x3, y3, z3).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
    }
}

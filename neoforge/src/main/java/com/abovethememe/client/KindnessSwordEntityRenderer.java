package com.abovethememe.client;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.registry.ModItems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class KindnessSwordEntityRenderer extends EntityRenderer<KindnessSwordEntity> {
    private static final int MAX_TRAIL_POINTS = 16;
    private static final Map<Integer, Deque<Vec3>> FLIGHT_TRAILS = new HashMap<>();
    private ItemStack cachedStack;

    public KindnessSwordEntityRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(KindnessSwordEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (cachedStack == null) {
            cachedStack = new ItemStack(ModItems.KINDNESS_SWORD.get());
        }

        float time = entity.tickCount + partialTick;
        int state = entity.getActionState();

        Vec3 currentCenter = new Vec3(
                Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()) + 0.95,
                Mth.lerp(partialTick, entity.zo, entity.getZ())
        );

        if (!com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()
                && (state == KindnessSwordEntity.STATE_IDLE_PLANTED
                || state == KindnessSwordEntity.STATE_ALERT
                || state == KindnessSwordEntity.STATE_RISING)) {
            renderSacredGroundRing(poseStack, buffer, state == KindnessSwordEntity.STATE_ALERT ? time * 1.85f : time);
        }
        if (state == KindnessSwordEntity.STATE_IDLE_PLANTED || state == KindnessSwordEntity.STATE_ALERT) {
            FLIGHT_TRAILS.remove(entity.getId());
        } else {
            if (FLIGHT_TRAILS.size() > 32) {
                FLIGHT_TRAILS.clear();
            }
            Deque<Vec3> trail = FLIGHT_TRAILS.computeIfAbsent(entity.getId(), k -> new ArrayDeque<>());
            Vec3 tail = trail.peekLast();
            if (tail == null) {
                trail.addLast(currentCenter);
            } else {
                double distSqr = tail.distanceToSqr(currentCenter);
                if (distSqr > 64.0) {
                    trail.clear();
                    trail.addLast(currentCenter);
                } else if (distSqr > 0.015) {
                    trail.addLast(currentCenter);
                    while (trail.size() > MAX_TRAIL_POINTS) {
                        trail.removeFirst();
                    }
                }
            }
            if (!com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
                renderFlightRibbonTrail(poseStack, buffer, currentCenter, trail);
            }
        }

        poseStack.pushPose();
        try {
            if (state == KindnessSwordEntity.STATE_SLASHING) {
                float swingProgress = Mth.clamp((10.0f - entity.getSwingTicks() + partialTick) / 10.0f, 0.0f, 1.0f);
                poseStack.translate(0.0, 0.95, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getTargetYaw() - 120.0f + swingProgress * 240.0f));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + entity.getTargetPitch()));
                poseStack.mulPose(Axis.ZP.rotationDegrees(25.0f));
            } else if (state == KindnessSwordEntity.STATE_HUNTING_FLY || state == KindnessSwordEntity.STATE_RETURNING) {
                poseStack.translate(0.0, 0.95 + Math.sin(time * 0.25) * 0.06, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getTargetYaw()));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + entity.getTargetPitch()));
                poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(time * 0.28f) * 14.0f));
            } else if (state == KindnessSwordEntity.STATE_RISING) {
                float p = Mth.clamp((16.0f - entity.getRiseTicks() + partialTick) / 16.0f, 0.0f, 1.0f);
                float ease = 1.0f - (1.0f - p) * (1.0f - p) * (1.0f - p);
                float shake = p < 0.3f ? Mth.sin(time * 2.8f) * 0.03f * (1.0f - p / 0.3f) : 0.0f;
                poseStack.translate(shake, Mth.lerp(ease, 0.90f, 1.45f), 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getTargetYaw() + (1.0f - ease) * 180.0f));
                poseStack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(ease, 180.0f, 90.0f + entity.getTargetPitch())));
            } else if (state == KindnessSwordEntity.STATE_ALERT) {
                // Resonating in earth when an extreme villain enters 48-block warning aura
                float tremor = Mth.sin(time * 1.9f) * 0.015f;
                poseStack.translate(tremor, 0.90, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getTargetYaw()));
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(4.0f));
            } else {
                // Physically planted motionless blade-down into the earth
                poseStack.translate(0.0, 0.90, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getTargetYaw()));
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(4.0f));
            }
            poseStack.scale(1.4f, 1.4f, 1.4f);

            Minecraft.getInstance().getItemRenderer().renderStatic(
                    cachedStack,
                    ItemDisplayContext.FIXED,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffer,
                    entity.level(),
                    entity.getId()
            );
            if (!com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
                renderHolyBladeAura(poseStack, buffer, time,
                        state != KindnessSwordEntity.STATE_IDLE_PLANTED && state != KindnessSwordEntity.STATE_ALERT);
            }
        } finally {
            poseStack.popPose();
        }

        if (entity.getBeamTicks() > 0 && !com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
            renderManifestBeam(poseStack, buffer, entity.getBeamTicks() / 40.0f);
        }

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderHolyBladeAura(PoseStack poseStack, MultiBufferSource buffer, float time, boolean combatBoost) {
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();
        float pulse = 0.85f + 0.15f * Mth.sin(time * 0.16f);
        int a = Math.round((combatBoost ? 125 : 80) * pulse);
        float w = combatBoost ? 0.36f : 0.25f;
        float yBot = -0.35f;
        float yTop = 1.32f;

        emitDoubleQuad(vc, mat, -w, yBot, 0.0f, w, yBot, 0.0f, w * 0.22f, yTop, 0.0f, -w * 0.22f, yTop, 0.0f, 255, 240, 155, a);
        emitDoubleQuad(vc, mat, 0.0f, yBot, -w, 0.0f, yBot, w, 0.0f, yTop, w * 0.22f, 0.0f, yTop, -w * 0.22f, 255, 252, 225, a);

        // Orbiting tilted sacred body halo ring around crossguard when awakened
        if (combatBoost) {
            poseStack.pushPose();
            try {
                poseStack.translate(0.0, 0.04, 0.0);
                poseStack.mulPose(Axis.XP.rotationDegrees(62.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(time * 6.5f));
                Matrix4f ringMat = poseStack.last().pose();
                drawHorizontalRing(vc, ringMat, 0.42f, 0.48f, time * 0.04f, 20, 255, 232, 130, Math.round(145 * pulse));
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static void renderFlightRibbonTrail(PoseStack poseStack, MultiBufferSource buffer, Vec3 currentCenter, Deque<Vec3> trail) {
        if (trail.size() < 2) {
            return;
        }
        List<Vec3> pts = new ArrayList<>(trail.size() + 1);
        pts.addAll(trail);
        pts.add(currentCenter);

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();
        Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);

        int count = pts.size();
        for (int i = 0; i < count - 1; i++) {
            float t0 = i / (float) (count - 1);
            float t1 = (i + 1) / (float) (count - 1);
            Vec3 p0 = pts.get(i).subtract(currentCenter).add(0.0, 0.95, 0.0);
            Vec3 p1 = pts.get(i + 1).subtract(currentCenter).add(0.0, 0.95, 0.0);
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1.0E-5) {
                continue;
            }
            Vec3 dir = seg.normalize();
            Vec3 side = dir.cross(worldUp);
            if (side.lengthSqr() < 1.0E-4) {
                side = dir.cross(new Vec3(1.0, 0.0, 0.0));
            }
            side = side.normalize();
            Vec3 ortho = dir.cross(side).normalize();

            float w0 = 0.02f + 0.17f * t0;
            float w1 = 0.02f + 0.17f * t1;
            int a0 = Math.round(185 * t0 * t0);
            int a1 = Math.round(185 * t1 * t1);

            // Horizontal gold ribbon wing
            emitRibbonQuad(vc, mat,
                    (float) (p0.x - side.x * w0), (float) (p0.y - side.y * w0), (float) (p0.z - side.z * w0),
                    (float) (p0.x + side.x * w0), (float) (p0.y + side.y * w0), (float) (p0.z + side.z * w0),
                    (float) (p1.x + side.x * w1), (float) (p1.y + side.y * w1), (float) (p1.z + side.z * w1),
                    (float) (p1.x - side.x * w1), (float) (p1.y - side.y * w1), (float) (p1.z - side.z * w1),
                    255, 224, 102, a0, a1);

            // Orthogonal white-gold core ribbon
            float cw0 = w0 * 0.55f;
            float cw1 = w1 * 0.55f;
            emitRibbonQuad(vc, mat,
                    (float) (p0.x - ortho.x * cw0), (float) (p0.y - ortho.y * cw0), (float) (p0.z - ortho.z * cw0),
                    (float) (p0.x + ortho.x * cw0), (float) (p0.y + ortho.y * cw0), (float) (p0.z + ortho.z * cw0),
                    (float) (p1.x + ortho.x * cw1), (float) (p1.y + ortho.y * cw1), (float) (p1.z + ortho.z * cw1),
                    (float) (p1.x - ortho.x * cw1), (float) (p1.y - ortho.y * cw1), (float) (p1.z - ortho.z * cw1),
                    255, 252, 225, a0, a1);
        }
    }

    private static void renderSacredGroundRing(PoseStack poseStack, MultiBufferSource buffer, float time) {
        poseStack.pushPose();
        try {
            poseStack.translate(0.0, 0.04, 0.0);
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            Matrix4f mat = poseStack.last().pose();
            drawHorizontalRing(vc, mat, 1.04f, 1.16f, time * 0.04f, 24, 255, 225, 115, 135);
            drawHorizontalRing(vc, mat, 0.60f, 0.67f, -time * 0.06f, 18, 255, 252, 220, 170);

            // Sacred overlaid Hexagram Magic Circle (two counter-shaded triangles)
            float starRot = time * 0.025f;
            drawGroundTriangle(vc, mat, 0.96f, 0.032f, starRot, 255, 232, 130, 155);
            drawGroundTriangle(vc, mat, 0.96f, 0.032f, starRot + Mth.PI / 3.0f, 255, 248, 200, 145);
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawGroundTriangle(VertexConsumer vc, Matrix4f mat, float radius, float halfWidth, float angleOffset,
                                           int r, int g, int b, int a) {
        float[] px = new float[3];
        float[] pz = new float[3];
        for (int i = 0; i < 3; i++) {
            float ang = angleOffset + i * (Mth.TWO_PI / 3.0f);
            px[i] = Mth.cos(ang) * radius;
            pz[i] = Mth.sin(ang) * radius;
        }
        for (int i = 0; i < 3; i++) {
            int j = (i + 1) % 3;
            float dx = px[j] - px[i];
            float dz = pz[j] - pz[i];
            float len = Mth.sqrt(dx * dx + dz * dz);
            if (len < 1.0E-4f) {
                continue;
            }
            float nx = (-dz / len) * halfWidth;
            float nz = (dx / len) * halfWidth;
            emitRibbonQuad(vc, mat,
                    px[i] - nx, 0.002f, pz[i] - nz,
                    px[i] + nx, 0.002f, pz[i] + nz,
                    px[j] + nx, 0.002f, pz[j] + nz,
                    px[j] - nx, 0.002f, pz[j] - nz,
                    r, g, b, a, a);
        }
    }

    private static void emitRibbonQuad(VertexConsumer vc, Matrix4f mat,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       int r, int g, int b, int aStart, int aEnd) {
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, aStart);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, aStart);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, aEnd);
        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, aEnd);

        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, aEnd);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, aEnd);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, aStart);
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, aStart);
    }

    private static void drawHorizontalRing(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float rot,
                                           int segs, int r, int g, int b, int a) {
        for (int i = 0; i < segs; i++) {
            if (i % 3 == 2) {
                continue;
            }
            float a0 = rot + (i / (float) segs) * Mth.TWO_PI;
            float a1 = rot + ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            emitDoubleQuad(vc, mat,
                    c0 * rIn, 0.0f, s0 * rIn,
                    c0 * rOut, 0.0f, s0 * rOut,
                    c1 * rOut, 0.0f, s1 * rOut,
                    c1 * rIn, 0.0f, s1 * rIn,
                    r, g, b, a);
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
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, 0);
        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, 0);

        Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, 0);
        Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, 0);
        Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a);
        Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a);
    }

    private static void renderManifestBeam(PoseStack poseStack, MultiBufferSource buffer, float alpha) {
        poseStack.pushPose();
        try {
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            Matrix4f mat = poseStack.last().pose();
            float rOuter = 0.62f;
            float rCore = 0.26f;
            float h = 48.0f;
            int aOuter = Math.max(15, Math.min(130, (int) (alpha * 120)));
            int aCore = Math.max(25, Math.min(220, (int) (alpha * 200)));
            addBeamQuad(vc, mat, -rOuter, 0, rOuter, 0, h, aOuter);
            addBeamQuad(vc, mat, 0, -rOuter, 0, rOuter, h, aOuter);
            addBeamQuad(vc, mat, -rCore, -rCore, rCore, rCore, h, aCore);
            addBeamQuad(vc, mat, -rCore, rCore, rCore, -rCore, h, aCore);
        } finally {
            poseStack.popPose();
        }
    }

    private static void addBeamQuad(VertexConsumer vc, Matrix4f mat, float x1, float z1, float x2, float z2, float h, int a) {
        Meshes.vertex(vc, mat, x1, 0, z1).setColor(255, 255, 240, a);
        Meshes.vertex(vc, mat, x2, 0, z2).setColor(255, 255, 240, a);
        Meshes.vertex(vc, mat, x2, h, z2).setColor(255, 255, 255, 0);
        Meshes.vertex(vc, mat, x1, h, z1).setColor(255, 255, 255, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(KindnessSwordEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
    public static final class ClientCleanup {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            FLIGHT_TRAILS.clear();
        }
    }
}

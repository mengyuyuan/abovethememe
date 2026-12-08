package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class ConceptSlashVfxRenderer {
    private static final long SLASH_LIFETIME_MS = 380L;
    private static final int MAX_ACTIVE = 24;

    private record SlashArc(
            double x, double y, double z,
            float dirX, float dirY, float dirZ,
            float nx, float ny, float nz,
            float radius,
            int colorArgb,
            long spawnMs
    ) {
    }

    private static final List<SlashArc> ACTIVE_SLASHES = new CopyOnWriteArrayList<>();

    public static void spawn(double x, double y, double z,
                             float dirX, float dirY, float dirZ,
                             float nx, float ny, float nz,
                             float radius, int colorArgb) {
        if (ACTIVE_SLASHES.size() >= MAX_ACTIVE) {
            ACTIVE_SLASHES.remove(0);
        }
        ACTIVE_SLASHES.add(new SlashArc(x, y, z, dirX, dirY, dirZ, nx, ny, nz, Math.max(0.8f, radius), colorArgb, System.currentTimeMillis()));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE_SLASHES.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || ACTIVE_SLASHES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());

        Iterator<SlashArc> it = ACTIVE_SLASHES.iterator();
        while (it.hasNext()) {
            SlashArc arc = it.next();
            long age = now - arc.spawnMs();
            if (age > SLASH_LIFETIME_MS) {
                ACTIVE_SLASHES.remove(arc);
                continue;
            }
            float t = age / (float) SLASH_LIFETIME_MS;
            renderSlashArc(poseStack, vc, arc, cam, t);
        }
        bufferSource.endBatch(RenderType.lightning());
    }

    private static void renderSlashArc(PoseStack poseStack, VertexConsumer vc, SlashArc arc, Vec3 cam, float t) {
        Vector3f normal = new Vector3f(arc.nx(), arc.ny(), arc.nz());
        if (normal.lengthSquared() < 1e-6f) {
            normal.set(0.0f, 1.0f, 0.0f);
        } else {
            normal.normalize();
        }

        Vector3f forward = new Vector3f(arc.dirX(), arc.dirY(), arc.dirZ());
        // Project forward onto the slash plane
        float dot = forward.dot(normal);
        forward.sub(normal.x * dot, normal.y * dot, normal.z * dot);
        if (forward.lengthSquared() < 1e-6f) {
            forward.set(1.0f, 0.0f, 0.0f);
            float d2 = forward.dot(normal);
            forward.sub(normal.x * d2, normal.y * d2, normal.z * d2);
            if (forward.lengthSquared() < 1e-6f) {
                forward.set(0.0f, 0.0f, 1.0f);
            }
        }
        forward.normalize();

        Vector3f side = new Vector3f();
        normal.cross(forward, side).normalize();

        float alphaF = (1.0f - t) * (1.0f - t * 0.45f);
        int baseA = Math.max(0, Math.min(255, Math.round(alphaF * 245)));
        int trailA = Math.max(0, Math.min(255, Math.round(alphaF * 190)));
        int cr = (arc.colorArgb() >> 16) & 0xFF;
        int cg = (arc.colorArgb() >> 8) & 0xFF;
        int cb = arc.colorArgb() & 0xFF;

        float expand = 0.72f + 0.55f * (float) Math.sqrt(t);
        float outerR = arc.radius() * expand;
        float thickness = arc.radius() * (0.36f * (1.0f - t * 0.5f));
        float innerR = Math.max(0.15f, outerR - thickness);
        float coreInnerR = Math.max(0.2f, outerR - thickness * 0.28f);

        poseStack.pushPose();
        poseStack.translate(arc.x() - cam.x, arc.y() - cam.y, arc.z() - cam.z);
        Matrix4f mat = poseStack.last().pose();

        int segments = 32;
        float arcHalfAngle = (float) Math.toRadians(96.0);
        for (int i = 0; i < segments; i++) {
            float u0 = i / (float) segments;
            float u1 = (i + 1) / (float) segments;
            float a0 = -arcHalfAngle + u0 * (2.0f * arcHalfAngle);
            float a1 = -arcHalfAngle + u1 * (2.0f * arcHalfAngle);

            // Crescent taper at tips
            float taper0 = (float) Math.sin(u0 * Math.PI);
            float taper1 = (float) Math.sin(u1 * Math.PI);

            float rIn0 = outerR - (outerR - innerR) * taper0;
            float rIn1 = outerR - (outerR - innerR) * taper1;
            float rCore0 = outerR - (outerR - coreInnerR) * taper0;
            float rCore1 = outerR - (outerR - coreInnerR) * taper1;

            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            float ox0 = (forward.x * c0 + side.x * s0) * outerR;
            float oy0 = (forward.y * c0 + side.y * s0) * outerR;
            float oz0 = (forward.z * c0 + side.z * s0) * outerR;

            float ox1 = (forward.x * c1 + side.x * s1) * outerR;
            float oy1 = (forward.y * c1 + side.y * s1) * outerR;
            float oz1 = (forward.z * c1 + side.z * s1) * outerR;

            float ix0 = (forward.x * c0 + side.x * s0) * rIn0;
            float iy0 = (forward.y * c0 + side.y * s0) * rIn0;
            float iz0 = (forward.z * c0 + side.z * s0) * rIn0;

            float ix1 = (forward.x * c1 + side.x * s1) * rIn1;
            float iy1 = (forward.y * c1 + side.y * s1) * rIn1;
            float iz1 = (forward.z * c1 + side.z * s1) * rIn1;

            float cx0 = (forward.x * c0 + side.x * s0) * rCore0;
            float cy0 = (forward.y * c0 + side.y * s0) * rCore0;
            float cz0 = (forward.z * c0 + side.z * s0) * rCore0;

            float cx1 = (forward.x * c1 + side.x * s1) * rCore1;
            float cy1 = (forward.y * c1 + side.y * s1) * rCore1;
            float cz1 = (forward.z * c1 + side.z * s1) * rCore1;

            // Colored trailing energy wing (double-sided)
            vc.vertex(mat, ox0, oy0, oz0).color(cr, cg, cb, trailA).endVertex();
            vc.vertex(mat, ox1, oy1, oz1).color(cr, cg, cb, trailA).endVertex();
            vc.vertex(mat, ix1, iy1, iz1).color(cr / 3, cg / 3, cb / 2, 0).endVertex();
            vc.vertex(mat, ix0, iy0, iz0).color(cr / 3, cg / 3, cb / 2, 0).endVertex();

            vc.vertex(mat, ox1, oy1, oz1).color(cr, cg, cb, trailA).endVertex();
            vc.vertex(mat, ox0, oy0, oz0).color(cr, cg, cb, trailA).endVertex();
            vc.vertex(mat, ix0, iy0, iz0).color(cr / 3, cg / 3, cb / 2, 0).endVertex();
            vc.vertex(mat, ix1, iy1, iz1).color(cr / 3, cg / 3, cb / 2, 0).endVertex();

            // Pure white razor leading edge raised slightly along normal
            float lift = 0.025f;
            vc.vertex(mat, ox0 + normal.x * lift, oy0 + normal.y * lift, oz0 + normal.z * lift).color(255, 255, 255, baseA).endVertex();
            vc.vertex(mat, ox1 + normal.x * lift, oy1 + normal.y * lift, oz1 + normal.z * lift).color(255, 255, 255, baseA).endVertex();
            vc.vertex(mat, cx1 + normal.x * lift, cy1 + normal.y * lift, cz1 + normal.z * lift).color(210, 245, 255, baseA / 2).endVertex();
            vc.vertex(mat, cx0 + normal.x * lift, cy0 + normal.y * lift, cz0 + normal.z * lift).color(210, 245, 255, baseA / 2).endVertex();
        }

        poseStack.popPose();
    }
}

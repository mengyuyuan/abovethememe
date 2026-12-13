package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Client-only renderer for World Concepts (#6 Personal/Block Storm Clouds,
 * #7 Time-Stop Spheres, #8 Glowing Paired Portals).
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class WorldConceptRenderer {

    private static final java.util.Map<Integer, Boolean> CLIENT_CLOUD_ENTITIES = new java.util.concurrent.ConcurrentHashMap<>();

    private WorldConceptRenderer() {
    }

    public static void setClientCloudEntity(int entityId, String mode) {
        if (mode == null || mode.isEmpty()) {
            CLIENT_CLOUD_ENTITIES.remove(entityId);
        } else {
            CLIENT_CLOUD_ENTITIES.put(entityId, "thunder".equals(mode));
        }
    }

    @SubscribeEvent
    public static void onClientLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide) {
            WorldConceptSavedData.clearClientSnapshot();
            CLIENT_CLOUD_ENTITIES.clear();
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        WorldConceptSavedData.clearClientSnapshot();
        CLIENT_CLOUD_ENTITIES.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        var timeStops = WorldConceptSavedData.getClientTimeStops();
        var portals = WorldConceptSavedData.getClientPortals();
        var clouds = WorldConceptSavedData.getClientClouds();
        if (timeStops.isEmpty() && portals.isEmpty() && clouds.isEmpty() && CLIENT_CLOUD_ENTITIES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        String curDim = mc.level.dimension().location().toString();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(-cam.x, -cam.y, -cam.z);

            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            VertexConsumer vc = null;
            float time = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);

            // 1. Time-stop domes
            for (WorldConceptSavedData.ClientTimeStopZone z : timeStops) {
                if (!curDim.equals(z.dim())) {
                    continue;
                }
                if (player.distanceToSqr(z.x(), z.y(), z.z()) > 64.0 * 64.0) {
                    continue;
                }
                if (vc == null) {
                    vc = buf.getBuffer(RenderType.lines());
                }
                renderTimeStopRings(poseStack, vc, z.x(), z.y() + 0.5, z.z(), z.radius(), time);
            }

            // 2. Paired Portal highlights
            for (WorldConceptSavedData.ClientPortalPair p : portals) {
                if (curDim.equals(p.dimA())) {
                    BlockPos pa = BlockPos.of(p.posA());
                    if (pa.distToCenterSqr(player.getX(), player.getY(), player.getZ()) <= 64.0 * 64.0) {
                        if (vc == null) {
                            vc = buf.getBuffer(RenderType.lines());
                        }
                        renderPortalFrame(poseStack, vc, pa, time, 0.80f, 0.30f, 1.0f);
                    }
                }
                if (curDim.equals(p.dimB())) {
                    BlockPos pb = BlockPos.of(p.posB());
                    if (pb.distToCenterSqr(player.getX(), player.getY(), player.getZ()) <= 64.0 * 64.0) {
                        if (vc == null) {
                            vc = buf.getBuffer(RenderType.lines());
                        }
                        renderPortalFrame(poseStack, vc, pb, time, 0.25f, 0.90f, 1.0f);
                    }
                }
            }

            // 3. Block-mounted storm clouds
            for (WorldConceptSavedData.ClientStormCloud c : clouds) {
                if (!curDim.equals(c.dim())) {
                    continue;
                }
                BlockPos pos = BlockPos.of(c.pos());
                if (pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > 48.0 * 48.0) {
                    continue;
                }
                if (vc == null) {
                    vc = buf.getBuffer(RenderType.lines());
                }
                renderCloudCluster(poseStack, vc, pos.getX() + 0.5, pos.getY() + 2.8, pos.getZ() + 0.5, c.thunder(), time);
            }

            // 4. Entity personal storm clouds (indexed via SeverSyncPacket or worn/held weather item)
            String localCloud = com.abovethememe.core.conceptknife.ConceptItemGrafting.getGraftedWeatherMode(player);
            boolean renderedLocalCloud = false;
            if (!CLIENT_CLOUD_ENTITIES.isEmpty()) {
                var it = CLIENT_CLOUD_ENTITIES.entrySet().iterator();
                while (it.hasNext()) {
                    var e = it.next();
                    Entity ent = mc.level.getEntity(e.getKey());
                    if (ent == null || ent.isRemoved() || !(ent instanceof LivingEntity living)) {
                        it.remove();
                        continue;
                    }
                    if (!living.isAlive() || player.distanceToSqr(living) > 48.0 * 48.0) {
                        continue;
                    }
                    if (living == player) {
                        renderedLocalCloud = true;
                    }
                    if (vc == null) {
                        vc = buf.getBuffer(RenderType.lines());
                    }
                    renderCloudCluster(poseStack, vc, living.getX(), living.getY() + living.getBbHeight() + 1.35,
                            living.getZ(), Boolean.TRUE.equals(e.getValue()), time);
                }
            }
            if (!renderedLocalCloud && !localCloud.isEmpty() && player.isAlive()) {
                if (vc == null) {
                    vc = buf.getBuffer(RenderType.lines());
                }
                renderCloudCluster(poseStack, vc, player.getX(), player.getY() + player.getBbHeight() + 1.35,
                        player.getZ(), "thunder".equals(localCloud), time);
            }

            if (vc != null) {
                buf.endBatch(RenderType.lines());
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderTimeStopRings(PoseStack poseStack, VertexConsumer vc,
                                            double cx, double cy, double cz, float r, float time) {
        poseStack.pushPose();
        try {
            poseStack.translate(cx, cy, cz);
            Matrix4f mat = poseStack.last().pose();
            int segs = 28;
            float rot = time * 0.04f;
            for (int s = 0; s < segs; s++) {
                float a0 = rot + (float) (s * Math.PI * 2.0 / segs);
                float a1 = rot + (float) ((s + 1) * Math.PI * 2.0 / segs);
                float x0 = Mth.cos(a0) * r;
                float z0 = Mth.sin(a0) * r;
                float x1 = Mth.cos(a1) * r;
                float z1 = Mth.sin(a1) * r;
                float dx = x1 - x0;
                float dz = z1 - z0;
                float invLen = 1.0f / Math.max(1e-4f, Mth.sqrt(dx * dx + dz * dz));
                float nx = dx * invLen;
                float nz = dz * invLen;
                Meshes.vertex(vc, mat, x0, 0.0f, z0).setColor(0.35f, 0.92f, 1.0f, 0.72f).setNormal(nx, 0.0f, nz);
                Meshes.vertex(vc, mat, x1, 0.0f, z1).setColor(0.35f, 0.92f, 1.0f, 0.72f).setNormal(nx, 0.0f, nz);

                float hx0 = Mth.cos(a0) * r * 0.75f;
                float hy0 = Mth.sin(a0) * r * 0.75f;
                float hx1 = Mth.cos(a1) * r * 0.75f;
                float hy1 = Mth.sin(a1) * r * 0.75f;
                float hdx = hx1 - hx0;
                float hdy = hy1 - hy0;
                float hInvLen = 1.0f / Math.max(1e-4f, Mth.sqrt(hdx * hdx + hdy * hdy));
                float hnx = hdx * hInvLen;
                float hny = hdy * hInvLen;
                Meshes.vertex(vc, mat, hx0, hy0, 0.0f).setColor(1.0f, 0.85f, 0.35f, 0.50f).setNormal(hnx, hny, 0.0f);
                Meshes.vertex(vc, mat, hx1, hy1, 0.0f).setColor(1.0f, 0.85f, 0.35f, 0.50f).setNormal(hnx, hny, 0.0f);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderPortalFrame(PoseStack poseStack, VertexConsumer vc, BlockPos pos, float time,
                                          float r, float g, float b) {
        double pulse = 0.02 + 0.015 * Mth.sin(time * 0.16f);
        LevelRenderer.renderLineBox(poseStack, vc, new AABB(pos).inflate(pulse), r, g, b, 0.88f);
        LevelRenderer.renderLineBox(poseStack, vc, new AABB(pos.above()).inflate(-0.18 + pulse), b, r, 1.0f, 0.65f);
    }

    private static void renderCloudCluster(PoseStack poseStack, VertexConsumer vc,
                                           double cx, double cy, double cz, boolean thunder, float time) {
        float bob = 0.08f * Mth.sin(time * 0.09f);
        float r = thunder ? 0.35f : 0.65f;
        float g = thunder ? 0.42f : 0.75f;
        float b = thunder ? 0.60f : 0.90f;
        LevelRenderer.renderLineBox(poseStack, vc,
                new AABB(cx - 1.1, cy - 0.25 + bob, cz - 0.8, cx + 1.1, cy + 0.35 + bob, cz + 0.8),
                r, g, b, 0.75f);
        LevelRenderer.renderLineBox(poseStack, vc,
                new AABB(cx - 0.7, cy + 0.15 + bob, cz - 1.05, cx + 0.7, cy + 0.55 + bob, cz + 1.05),
                r, g, b, 0.60f);
        if (thunder && ((int) time % 18) < 4) {
            Matrix4f mat = poseStack.last().pose();
            float fx = (float) cx;
            float fy = (float) (cy - 0.25 + bob);
            float fz = (float) cz;
            Meshes.vertex(vc, mat, fx, fy, fz).setColor(1.0f, 0.95f, 0.45f, 0.95f).setNormal(0, -1, 0);
            Meshes.vertex(vc, mat, fx + 0.18f, fy - 0.85f, fz - 0.12f).setColor(1.0f, 0.95f, 0.45f, 0.95f).setNormal(0, -1, 0);
            Meshes.vertex(vc, mat, fx + 0.18f, fy - 0.85f, fz - 0.12f).setColor(1.0f, 0.95f, 0.45f, 0.95f).setNormal(0, -1, 0);
            Meshes.vertex(vc, mat, fx - 0.12f, fy - 1.75f, fz + 0.1f).setColor(0.75f, 0.90f, 1.0f, 0.95f).setNormal(0, -1, 0);
        }
    }
}

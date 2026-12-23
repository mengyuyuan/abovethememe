package com.abovethememe.client.dayun;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.network.SyncDayunTrailPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Bounded 96-entry tire-ink track buffer rendered on block surfaces ONLY for 2D players.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class DayunTireTrackRenderer {
    private static final int MAX_STAMPS = 96;
    private static final long EXPIRE_TICKS = 400L;
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/misc/white.png");

    private static final Deque<TrackStamp> STAMPS = new ArrayDeque<>();
    @Nullable
    private static ResourceKey<Level> lastDim = null;

    private record TrackStamp(float x, float y, float z, Direction face, float yaw, long gameTick) {
    }

    public static void handleTrailPacket(SyncDayunTrailPacket pkt) {
        if (pkt.clearAll()) {
            STAMPS.clear();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ResourceKey<Level> dim = mc.level != null ? mc.level.dimension() : null;
        if (lastDim != null && dim != null && !lastDim.equals(dim)) {
            STAMPS.clear();
        }
        lastDim = dim;
        long tick = mc.level != null ? mc.level.getGameTime() : 0L;
        STAMPS.addLast(new TrackStamp(pkt.x(), pkt.y(), pkt.z(), pkt.face(), pkt.yaw(), tick));
        while (STAMPS.size() > MAX_STAMPS) {
            STAMPS.removeFirst();
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STAMPS.clear();
        lastDim = null;
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        STAMPS.clear();
        lastDim = null;
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level lvl && lvl.isClientSide) {
            STAMPS.clear();
            lastDim = null;
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || STAMPS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (lastDim != null && !lastDim.equals(mc.level.dimension())) {
            STAMPS.clear();
            lastDim = mc.level.dimension();
            return;
        }
        boolean viewerIs2d = Flat2dCapabilityProvider.get(mc.player)
                .map(IFlat2dCapability::is2d)
                .orElse(false);
        if (!viewerIs2d && !mc.player.isSpectator()) {
            return;
        }

        long now = mc.level.getGameTime();
        while (!STAMPS.isEmpty() && now - STAMPS.peekFirst().gameTick() > EXPIRE_TICKS) {
            STAMPS.removeFirst();
        }
        if (STAMPS.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        VertexConsumer vc = mc.renderBuffers().bufferSource().getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        for (TrackStamp stamp : STAMPS) {
            long age = Math.max(0L, now - stamp.gameTick());
            int alpha = (int)(102 * (1 - age / (float)EXPIRE_TICKS));
            if (alpha <= 0) continue;
            poseStack.pushPose();
            try {
                // The packet follows the vehicle centre. Project ink back onto the support block.
                Direction face = stamp.face();
                poseStack.translate((face.getStepX() == 0 ? stamp.x() : Math.round(stamp.x())) - cam.x,
                        (face.getStepY() == 0 ? stamp.y() : Math.round(stamp.y())) - cam.y,
                        (face.getStepZ() == 0 ? stamp.z() : Math.round(stamp.z())) - cam.z);
                DayunPlane.track(poseStack, vc, face, stamp.yaw(), alpha);
            } finally {
                poseStack.popPose();
            }
        }
        mc.renderBuffers().bufferSource().endBatch(RenderType.entityTranslucent(WHITE_TEX));
    }
}

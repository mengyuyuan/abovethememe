package com.abovethememe.client;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.client.dayun.DayunTireTrackRenderer;
import com.abovethememe.client.desktop.ClientSharedDesktopState;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.impostor.ImpostorClientOverlayHandler;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.network.ImpostorFakeUiPacket;
import com.abovethememe.network.SyncDayunTrailPacket;
import com.abovethememe.network.SyncFlat2dPacket;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.sin.SinScoreTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class ClientHooks {
    private ClientHooks() {
    }

    public static void appendKindnessRadar(Level level, List<Component> tooltip) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || level == null) {
            return;
        }
        Player player = mc.player;
        int mySin = (int) Math.round(SinScoreTracker.getSinScore(player));
        int threshold = (int) Math.round(com.abovethememe.config.ServerConfig.SPEC.isLoaded()
                ? com.abovethememe.config.ServerConfig.PLAYER_INFECTION_SIN_THRESHOLD.get() : 100.0);
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.self_sin",
                mySin, threshold).withStyle(mySin >= threshold ? ChatFormatting.RED : ChatFormatting.GRAY));
        LivingEntity worst = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(48.0),
                        e -> e != player && e.isAlive())
                .stream()
                .max(Comparator.comparingDouble(SinScoreTracker::getSinScore))
                .orElse(null);
        if (worst != null) {
            int dist = (int) Math.round(player.distanceTo(worst));
            tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".kindness_sword.radar",
                    worst.getDisplayName(), dist).withStyle(ChatFormatting.GOLD));
        }
    }

    public static void tattoo(com.abovethememe.network.AimuPacket packet) {
        com.abovethememe.client.aimu.AimuClient.accept(packet);
        com.abovethememe.client.aimu.AimuPose.accept(packet);
        Minecraft mc=Minecraft.getInstance();
        if (packet.impact() && packet.active() && mc.player!=null && mc.player.getUUID().equals(packet.uuid())
                && mc.player.getId()==packet.entityId()) {
            mc.player.playSound(com.abovethememe.core.aimu.AimuTattoo.PULSE.get(), .48f+.09f*packet.beats(),
                    .94f+packet.beats()*.055f);
        }
    }

    public static void appendConceptOverride(List<Component> tooltip) {
        Minecraft mc = Minecraft.getInstance();
        if (!ConceptSight.canSee(mc.player)) {
            return;
        }
        boolean overrideOn = SeveredCapabilityProvider.get(mc.player)
                .map(ISeveredCapability::isConceptOverrideActive)
                .orElse(false);
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".concept_knife.override",
                overrideOn ? Component.literal("ON").withStyle(ChatFormatting.GREEN)
                        : Component.literal("OFF").withStyle(ChatFormatting.RED)));
    }

    public static void showMonologue(String translationKey) {
        if (ClientConfig.SPEC.isLoaded() && !ClientConfig.ENABLE_MONOLOGUE_OVERLAY.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !com.abovethememe.client.gui.TraitSeverScreen.readingWorld()) {
            mc.player.displayClientMessage(
                    Component.translatable(translationKey).withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC),
                    true
            );
        }
    }

    public static void syncKindness(int entityId, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            KindnessCapabilityProvider.get(living).ifPresent(cap -> cap.deserializeNBT(data));
        }
    }

    public static void syncMadubiao(int entityId, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            MadubiaoCapabilityProvider.get(living).ifPresent(cap -> {
                String veil=com.abovethememe.core.anomaly.Loan.VEIL;
                living.getPersistentData().putBoolean(veil,data.getBoolean(veil));
                boolean wasHorse = cap.isFullyTransformed();
                cap.deserializeNBT(data);
                if (wasHorse != cap.isFullyTransformed()) {
                    living.refreshDimensions();
                }
            });
        }
    }

    public static void syncBitterMelancholy(int entityId, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            BitterMelancholyCapabilityProvider.get(living).ifPresent(cap -> cap.deserializeNBT(data));
        }
    }

    public static void playEerieHorseSound(double x, double y, double z, int variant, float basePitch, float volume) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        switch (variant) {
            case 0 -> {
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_BREATHE, SoundSource.NEUTRAL, volume, basePitch, false);
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_AMBIENT, SoundSource.NEUTRAL, volume * 0.55f, basePitch * 0.78f, false);
            }
            case 1 -> {
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_AMBIENT, SoundSource.NEUTRAL, volume, basePitch, false);
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_ANGRY, SoundSource.NEUTRAL, volume * 0.72f, basePitch * 1.19f, false);
            }
            case 2 -> {
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_GALLOP, SoundSource.NEUTRAL, volume, basePitch * 0.92f, false);
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_STEP, SoundSource.NEUTRAL, volume * 0.85f, basePitch * 0.80f, false);
            }
            default -> {
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_ANGRY, SoundSource.NEUTRAL, volume, basePitch * 0.75f, false);
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_AMBIENT, SoundSource.NEUTRAL, volume * 0.9f, basePitch * 1.28f, false);
                mc.level.playLocalSound(x, y, z, SoundEvents.HORSE_BREATHE, SoundSource.NEUTRAL, volume * 0.8f, 0.58f, false);
            }
        }
    }

    public static void syncSever(int entityId, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) {
            return;
        }
        if (data.contains(ModMechanicSeverHandler.EXECUTED)) {
            if (mc.player != null && entityId == mc.player.getId()) {
                ModMechanicSeverHandler.clientExecution(mc.player, data.getBoolean(ModMechanicSeverHandler.EXECUTED));
            }
            return;
        }
        if (mc.player != null && entityId == mc.player.getId()
                && data.contains(com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.TAG_DEATH_KNIFE_AVAILABLE)) {
            com.abovethememe.client.gui.DeathScreenSlashHandler.setHasKnifeForDeath(
                    data.getBoolean(com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.TAG_DEATH_KNIFE_AVAILABLE));
            if (data.getBoolean("abovethememe:death_knife_only")) {
                return;
            }
        }
        Entity entity = mc.level.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            SeveredCapabilityProvider.get(living).ifPresent(cap -> {
                String prevDisguise = cap.getBorrowedDisguiseEntityId();
                float prevScale = cap.getCustomScaleFactor();
                boolean prevLiq = com.abovethememe.core.conceptknife.LivingLiquefactionHandler.isActivelyLiquefied(cap);
                cap.deserializeNBT(data);
                String effCloud = cap.getPersonalCloudMode();
                if (effCloud == null || effCloud.isEmpty()) {
                    effCloud = com.abovethememe.core.conceptknife.ConceptItemGrafting.getGraftedWeatherMode(living);
                }
                com.abovethememe.client.vfx.WorldConceptRenderer.setClientCloudEntity(entityId, effCloud);
                if (!prevDisguise.equals(cap.getBorrowedDisguiseEntityId())
                        || Math.abs(prevScale - cap.getCustomScaleFactor()) > 0.01f
                        || Math.abs(cap.getCustomScaleFactor() - 1.0f) > 0.01f
                        || prevLiq != com.abovethememe.core.conceptknife.LivingLiquefactionHandler.isActivelyLiquefied(cap)) {
                    living.refreshDimensions();
                }
            });
        }
    }

    public static void triggerRealityBreak(boolean desktopSplitStage) {
        DesktopTearPass.trigger(desktopSplitStage || DesktopTearPass.isInGameSplit());
    }

    public static void syncDesktopWalk(boolean active, int durationTicks, @javax.annotation.Nullable UUID hostUuid,
                                       String hostName, boolean visitingRemote) {
        DesktopWalkController.setFromServerSync(active, durationTicks, hostUuid, hostName, visitingRemote);
    }

    public static void syncDesktopRoomPresence(@javax.annotation.Nullable UUID hostUuid, int remoteVisitorCount,
                                               String hostName, boolean hostSnapshotActive, String lastVisitorName) {
        ClientSharedDesktopState.onRoomPresenceSync(hostUuid, remoteVisitorCount, hostName, hostSnapshotActive, lastVisitorName);
    }

    public static void syncRemoteDesktopLayout(com.abovethememe.network.DesktopLayoutSyncPacket pkt) {
        ClientSharedDesktopState.applyRemoteLayout(pkt);
    }

    public static void syncRemoteDesktopPeer(com.abovethememe.network.DesktopPeerSyncPacket pkt) {
        ClientSharedDesktopState.applyRemotePeer(pkt);
    }

    public static void receiveRemoteDesktopSnapshotChunk(com.abovethememe.network.DesktopSnapshotChunkPacket pkt) {
        ClientSharedDesktopState.receiveSnapshotChunk(pkt);
    }

    public static void spawnConceptSlash(double x, double y, double z,
                                         float dirX, float dirY, float dirZ,
                                         float nx, float ny, float nz,
                                         float radius, int colorArgb) {
        spawnConceptSlash(x, y, z, dirX, dirY, dirZ, nx, ny, nz, radius, colorArgb, 0);
    }

    public static void spawnConceptSlash(double x, double y, double z,
                                         float dirX, float dirY, float dirZ,
                                         float nx, float ny, float nz,
                                         float radius, int colorArgb, int style) {
        if (style == com.abovethememe.network.ConceptSlashPacket.STYLE_RULE_SEVER
                && (!ConceptSight.canSee(Minecraft.getInstance().player)
                || com.abovethememe.client.gui.TraitSeverScreen.showsCutAt(x, y, z))) return;
        com.abovethememe.client.vfx.ConceptSlashVfxRenderer.spawn(
                x, y, z, dirX, dirY, dirZ, nx, ny, nz, radius, colorArgb, style);
    }

    public static void spawnDesktopMob(int entityId) {
        DesktopWalkController.addYankedMob(entityId);
    }

    public static void openOobArchiveScreen() {
        Minecraft.getInstance().setScreen(new com.abovethememe.client.gui.OobArchiveScreen());
    }

    public static void openMinedEntityConfigScreen(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.abovethememe.block.MinedEntityBlockEntity be) {
            mc.setScreen(new com.abovethememe.client.gui.MinedEntityConfigScreen(be));
        }
    }

    public static void syncFlat2d(SyncFlat2dPacket pkt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || pkt == null) {
            return;
        }
        Entity entity = mc.level.getEntity(pkt.entityId());
        if (entity instanceof LivingEntity living) {
            Flat2dCapabilityProvider.get(living).ifPresent(cap -> {
                com.abovethememe.client.dayun.FoldFrame.receive(living,cap,pkt);
                boolean was2d = cap.is2d();
                boolean wasFree=cap.isFreeRoam();
                int wasCarrier=cap.carrierKind();
                IFlat2dCapability.SurfaceMode prevMode = cap.getSurfaceMode();
                net.minecraft.core.Direction prevFace = cap.getAttachedFace();
                cap.set2d(pkt.is2d());
                IFlat2dCapability.SurfaceMode[] modes = IFlat2dCapability.SurfaceMode.values();
                int idx = Math.max(0, Math.min(modes.length - 1, pkt.surfaceModeOrdinal()));
                cap.setSurfaceMode(modes[idx]);
                cap.setAttachedFace(pkt.attachedFace());
                cap.setAttachedBlockPos(pkt.attachedBlockPos());
                cap.setWetTicks(pkt.wetTicks());
                cap.setSplatTicks(pkt.splatTicks());
                cap.setCharTicks(pkt.charTicks());
                cap.setFacingPlaneYaw(pkt.facingPlaneYaw());
                cap.setFold(pkt.fold());
                cap.setCarrier(pkt.carrierKind(),pkt.carrierId());
                cap.setOrigami(pkt.origami());
                if (living==mc.player && (wasFree || wasCarrier!=0)!=(pkt.freeRoam() || pkt.carrierKind()!=0))
                    com.abovethememe.client.dayun.Flat2dView.freeChanged(mc,pkt.freeRoam() || pkt.carrierKind()!=0);
                cap.setFreeRoam(pkt.freeRoam());
                cap.setFlattenedByMech(pkt.flattenedByMech());
                if (living == mc.player && pkt.feet() != null && !living.isPassenger()) {
                    living.setPos(pkt.feet());
                    living.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    living.fallDistance = 0;
                }
                if (wasCarrier!=cap.carrierKind() || was2d != cap.is2d() || prevMode != cap.getSurfaceMode() || prevFace != cap.getAttachedFace()) {
                    living.refreshDimensions();
                }
                if (!cap.is2d()) {
                    com.abovethememe.client.dayun.Flat2dSurfaceTransitionTracker.removeEntity(living.getId());
                    if (living == mc.player) {
                        com.abovethememe.client.dayun.Flat2dCameraHandler.clearLocal2dState();
                    }
                }
            });
        }
    }

    public static void syncDayunTrail(SyncDayunTrailPacket pkt) {
        if (pkt != null) {
            DayunTireTrackRenderer.handleTrailPacket(pkt);
        }
    }

    public static void syncMimicry(int entityId, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            MimicryCapabilityProvider.get(living).ifPresent(cap -> cap.deserializeNBT(data));
        }
    }

    public static void handleImpostorFakeUi(ImpostorFakeUiPacket pkt) {
        if (pkt != null) {
            ImpostorClientOverlayHandler.handlePacket(pkt);
        }
    }
    public static void appendKindnessRadar(java.util.List<net.minecraft.network.chat.Component> tooltip) {
        var level=net.minecraft.client.Minecraft.getInstance().level;
        if (level!=null) appendKindnessRadar(level,tooltip);
    }
}

package com.abovethememe.capability.sever;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.SharedDesktopRoomManager;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class SeveredCapabilityEvents {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living && !living.getCapability(SeveredCapabilityProvider.CAPABILITY).isPresent()) {
            SeveredCapabilityProvider provider = new SeveredCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound("abovethememe:severed");
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(SeveredCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        try {
            SeveredCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    SeveredCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        if (event.isWasDeath()) {
                            newCap.setDelayedBurstDamage(0.0f);
                            newCap.setTimeFreezeTicks(0);
                            newCap.setHalfDeadTicks(0);
                            newCap.setNoGravityOverrideTicks(0);
                            newCap.setDesktopWalkTicks(0);
                            newCap.setPhaseWalkTicks(0);
                            newCap.setLiquidSolidifyTicks(0);
                            newCap.setSliceHalfSign(0);
                            newCap.setSplitDepth(0);
                            newCap.setMaxHealthCutFactor(1.0);
                            newCap.setSeveredJsonMask(0);
                            newCap.setEntityMineProgress(0.0f);
                            newCap.setStarvationDrainTicks(0);
                            newCap.setDrySuffocateTicks(0);
                        }
                        SeveredCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
            CompoundTag oldPd = event.getOriginal().getPersistentData();
            CompoundTag newPd = event.getEntity().getPersistentData();
            if (oldPd.getBoolean("abovethememe:keep_knife_respawn")) {
                newPd.putBoolean("abovethememe:keep_knife_respawn", true);
            }
            if (oldPd.contains("abovethememe:kept_blade_stacks", net.minecraft.nbt.Tag.TAG_LIST)) {
                newPd.put("abovethememe:kept_blade_stacks",
                        oldPd.getList("abovethememe:kept_blade_stacks", net.minecraft.nbt.Tag.TAG_COMPOUND).copy());
            }
        } finally {
            event.getOriginal().invalidateCaps();
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            boolean walking = SeveredCapabilityProvider.get(sp).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (walking || sp.getPersistentData().contains("abovethememe:desktop_anchor_x")
                    || sp.getPersistentData().hasUUID("abovethememe:desktop_anchor_rift")) {
                ConceptKnifeDispatcher.forceExitDesktopWalk(sp, true);
            }
            WorldConceptHandler.clearTimeStopPlayerTags(sp.getPersistentData());
            var pendingUnlocks = WorldConceptSavedData.get(sp.getServer()).consumePendingHudUnlocks(sp.getUUID());
            if (!pendingUnlocks.isEmpty()) {
                SeveredCapabilityProvider.get(sp).ifPresent(c -> {
                    if (c.getSeveredKeys().removeAll(pendingUnlocks)) {
                        SeveredCapabilityProvider.syncToPersistentData(sp, c);
                    }
                });
            }
            WorldConceptSavedData.syncToPlayer(sp);
        }
        ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
        SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c ->
                EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor()));
        event.getEntity().refreshDimensions();
        ConceptKnifeDispatcher.syncSever(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            WorldConceptHandler.clearTimeStopPlayerTags(sp.getPersistentData());
            WorldConceptSavedData.syncToPlayer(sp);
        }
        ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
        SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c ->
                EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor()));
        event.getEntity().refreshDimensions();
        ConceptKnifeDispatcher.syncSever(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (SharedDesktopRoomManager.getRemoteVisitorCount(sp.getUUID()) > 0) {
                SharedDesktopRoomManager.onHostLoggedOut(sp);
            }
            boolean walking = SeveredCapabilityProvider.get(sp).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (walking || SharedDesktopRoomManager.getRoomHost(sp.getUUID()) != null) {
                ConceptKnifeDispatcher.forceExitDesktopWalk(sp, true);
            }
            WorldConceptSavedData.syncToPlayer(sp);
        }
        ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
        SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c ->
                EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor()));
        event.getEntity().refreshDimensions();
        ConceptKnifeDispatcher.syncSever(event.getEntity());
    }

    @Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.register(ISeveredCapability.class);
        }
    }
}

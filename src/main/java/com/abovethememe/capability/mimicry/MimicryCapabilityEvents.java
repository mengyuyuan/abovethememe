package com.abovethememe.capability.mimicry;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncMimicryPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class MimicryCapabilityEvents {
    public static final String TAG_DIED_OF_ASSIMILATION = "abovethememe:died_of_impostor_assimilation";

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living
                && !living.getCapability(MimicryCapabilityProvider.CAPABILITY).isPresent()) {
            MimicryCapabilityProvider provider = new MimicryCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound(MimicryCapabilityProvider.TAG_MIRROR);
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(MimicryCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        // The End return is also a clone. Only a new body after death loses its infection.
        if (event.isWasDeath()) {
            event.getEntity().getPersistentData().remove(TAG_DIED_OF_ASSIMILATION);
            MimicryCapabilityProvider.get(event.getEntity()).ifPresent(fresh -> {
                fresh.copyFrom(new MimicryCapabilityImpl());
                MimicryCapabilityProvider.syncToPersistentData(event.getEntity(), fresh);
            });
            return;
        }
        event.getOriginal().reviveCaps();
        try {
            MimicryCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    MimicryCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        MimicryCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
        } finally {
            event.getOriginal().invalidateCaps();
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncToClient(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncToClient(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncToClient(sp);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof LivingEntity living) {
            MimicryCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.isAfflicted() || cap.isShell() || cap.isFullyTransformed()) {
                    ModNetwork.sendToPlayer(sp, new SyncMimicryPacket(living.getId(), cap.serializeNBT()));
                }
            });
        }
    }

    public static void syncToClient(LivingEntity living) {
        if (living == null || living.level().isClientSide) {
            return;
        }
        MimicryCapabilityProvider.get(living).ifPresent(cap -> {
            if (cap.isShell()) {
                com.abovethememe.core.impostor.ImpostorManager.trackShell(living.level().dimension(), living.getUUID());
            } else {
                com.abovethememe.core.impostor.ImpostorManager.untrackShell(living.level().dimension(), living.getUUID());
            }
            MimicryCapabilityProvider.syncToPersistentData(living, cap);
            ModNetwork.sendToTracking(living, new SyncMimicryPacket(living.getId(), cap.serializeNBT()));
        });
    }

    @Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.register(IMimicryCapability.class);
        }
    }
}

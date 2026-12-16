package com.abovethememe.capability.flat2d;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncFlat2dPacket;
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
public class Flat2dCapabilityEvents {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living
                && !living.getCapability(Flat2dCapabilityProvider.CAPABILITY).isPresent()) {
            Flat2dCapabilityProvider provider = new Flat2dCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound(Flat2dCapabilityProvider.TAG_MIRROR);
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(Flat2dCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        boolean keepAcrossDeath = !ServerConfig.SPEC.isLoaded() || ServerConfig.DAYUN_KEEP_2D_ACROSS_DEATH.get();
        if (event.isWasDeath() && !keepAcrossDeath) {
            event.getEntity().getPersistentData().remove(Flat2dCapabilityProvider.TAG_MIRROR);
            return;
        }
        event.getOriginal().reviveCaps();
        try {
            Flat2dCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    Flat2dCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        newCap.setSurfaceMode(IFlat2dCapability.SurfaceMode.STANDING_PAPER);
                        newCap.setSplatTicks(0);
                        newCap.setWetTicks(0);
                        newCap.setCharTicks(0);
                        Flat2dCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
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
            Flat2dCapabilityProvider.get(sp).ifPresent(cap -> {
                if (cap.is2d()) {
                    cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.STANDING_PAPER);
                    cap.setSplatTicks(0);
                    Flat2dCapabilityProvider.syncToPersistentData(sp, cap);
                }
            });
            Flat2dPhysicsHandler.clearManagedNoGravity(sp);
            syncToClient(sp);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof LivingEntity living) {
            Flat2dCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.is2d()) {
                    ModNetwork.sendToPlayer(sp, SyncFlat2dPacket.from(living, cap));
                }
            });
        }
    }

    public static void syncToClient(LivingEntity living) {
        if (living == null || living.level().isClientSide) {
            return;
        }
        com.abovethememe.photo.PhotoFold.changed(living);
        Flat2dCapabilityProvider.get(living).ifPresent(cap -> {
            Flat2dCapabilityProvider.syncToPersistentData(living, cap);
            SyncFlat2dPacket pkt = SyncFlat2dPacket.from(living, cap);
            ModNetwork.sendToTracking(living, pkt);
            living.refreshDimensions();
        });
    }

    @Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.register(IFlat2dCapability.class);
        }
    }
}

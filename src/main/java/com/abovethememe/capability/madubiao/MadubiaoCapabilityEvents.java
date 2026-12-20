package com.abovethememe.capability.madubiao;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class MadubiaoCapabilityEvents {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living
                && !living.getCapability(MadubiaoCapabilityProvider.CAPABILITY).isPresent()) {
            MadubiaoCapabilityProvider provider = new MadubiaoCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound(MadubiaoCapabilityProvider.TAG_MIRROR);
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(MadubiaoCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        // The End return is also a clone. Only a new body after death loses its infection.
        if (event.isWasDeath()) {
            MadubiaoCapabilityProvider.get(event.getEntity()).ifPresent(fresh -> {
                fresh.copyFrom(new MadubiaoCapabilityImpl());
                MadubiaoCapabilityProvider.syncToPersistentData(event.getEntity(), fresh);
            });
            return;
        }
        event.getOriginal().reviveCaps();
        try {
            MadubiaoCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    MadubiaoCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        MadubiaoCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
        } finally {
            event.getOriginal().invalidateCaps();
        }
    }

    @Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.register(IMadubiaoCapability.class);
        }
    }
}

package com.abovethememe.capability.bitter;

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
public class BitterMelancholyCapabilityEvents {
    public static final String TAG_DIED_OF_MELANCHOLY = "abovethememe:died_of_melancholy";

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living
                && !living.getCapability(BitterMelancholyCapabilityProvider.CAPABILITY).isPresent()) {
            BitterMelancholyCapabilityProvider provider = new BitterMelancholyCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound(BitterMelancholyCapabilityProvider.TAG_MIRROR);
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(BitterMelancholyCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        // The End return is also a clone. Only a new body after death loses its infection.
        if (event.isWasDeath()) {
            event.getEntity().getPersistentData().remove(TAG_DIED_OF_MELANCHOLY);
            BitterMelancholyCapabilityProvider.get(event.getEntity()).ifPresent(fresh -> {
                fresh.copyFrom(new BitterMelancholyCapabilityImpl());
                BitterMelancholyCapabilityProvider.syncToPersistentData(event.getEntity(), fresh);
            });
            return;
        }
        event.getOriginal().reviveCaps();
        try {
            BitterMelancholyCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    BitterMelancholyCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        BitterMelancholyCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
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
            event.register(IBitterMelancholyCapability.class);
        }
    }
}

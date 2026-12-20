package com.abovethememe.capability.kindness;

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
public class KindnessCapabilityEvents {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living && !living.getCapability(KindnessCapabilityProvider.CAPABILITY).isPresent()) {
            KindnessCapabilityProvider provider = new KindnessCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound("abovethememe:kindness");
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(KindnessCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        // The End return is also a clone. Only a new body after death loses its infection.
        if (event.isWasDeath()) {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                com.abovethememe.core.kindness.KindnessManager.releaseOnDeath(player);
            }
            KindnessCapabilityProvider.get(event.getEntity()).ifPresent(fresh -> {
                fresh.copyFrom(new KindnessCapabilityImpl());
                KindnessCapabilityProvider.syncToPersistentData(event.getEntity(), fresh);
            });
            return;
        }
        event.getOriginal().reviveCaps();
        try {
            KindnessCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    KindnessCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        KindnessCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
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
            event.register(IKindnessCapability.class);
        }
    }
}

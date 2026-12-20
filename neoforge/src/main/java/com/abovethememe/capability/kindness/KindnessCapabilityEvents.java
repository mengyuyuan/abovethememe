package com.abovethememe.capability.kindness;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class KindnessCapabilityEvents {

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
        {
            KindnessCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    KindnessCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        KindnessCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
        }
    }
}

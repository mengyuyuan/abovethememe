package com.abovethememe.capability.bitter;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class BitterMelancholyCapabilityEvents {
    public static final String TAG_DIED_OF_MELANCHOLY = "abovethememe:died_of_melancholy";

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
        {
            BitterMelancholyCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    BitterMelancholyCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        BitterMelancholyCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
        }
    }
}

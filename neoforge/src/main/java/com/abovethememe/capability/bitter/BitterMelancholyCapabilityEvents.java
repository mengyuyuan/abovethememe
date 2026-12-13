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
        if (event.isWasDeath() && event.getOriginal().getPersistentData().getBoolean(TAG_DIED_OF_MELANCHOLY)) {
            event.getEntity().getPersistentData().remove(TAG_DIED_OF_MELANCHOLY);
            event.getEntity().getPersistentData().remove(BitterMelancholyCapabilityProvider.TAG_MIRROR);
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

package com.abovethememe.capability.madubiao;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class MadubiaoCapabilityEvents {

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        {
            MadubiaoCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    MadubiaoCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        MadubiaoCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
        }
    }
}

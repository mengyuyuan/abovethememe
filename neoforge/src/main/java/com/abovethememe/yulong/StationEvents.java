package com.abovethememe.yulong;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class StationEvents {
    private StationEvents() {}

    @EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,bus=EventBusSubscriber.Bus.MOD)
    public static final class Attributes {
        @SubscribeEvent public static void create(EntityAttributeCreationEvent event) {
            event.put(com.abovethememe.registry.ModEntities.STATION_WITNESS.get(),StationWitness.attributes().build());
            event.put(com.abovethememe.registry.ModEntities.STATION_STAFF.get(),StationWitness.attributes().build());
        }
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) Xiaoshi.tick(p);
    }
    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) Xiaoshi.restore(p);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        if (e.getEntity() instanceof ServerPlayer p) Xiaoshi.copy(e.getOriginal(),p);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) Xiaoshi.restore(p);
    }
}

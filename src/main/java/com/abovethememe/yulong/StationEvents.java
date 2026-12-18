package com.abovethememe.yulong;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class StationEvents {
    private StationEvents() {}

    @Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Attributes {
        @SubscribeEvent public static void create(EntityAttributeCreationEvent event) {
            event.put(com.abovethememe.registry.ModEntities.STATION_WITNESS.get(),StationWitness.attributes().build());
            event.put(com.abovethememe.registry.ModEntities.STATION_STAFF.get(),StationWitness.attributes().build());
        }
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase==TickEvent.Phase.END && e.player instanceof ServerPlayer p) Xiaoshi.tick(p);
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

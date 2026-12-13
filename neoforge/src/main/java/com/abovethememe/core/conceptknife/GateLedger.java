package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class GateLedger extends SavedData {
    private static final String ID = "abovethememe_living_gates";
    final GateLinks links = new GateLinks();

    static GateLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(GateLedger::new, (tag, provider) -> load(tag)), ID);
    }

    static GateLedger load(CompoundTag tag) {
        var data = new GateLedger();
        data.links.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        return links.write(tag);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        GateTransit.tick(e.getServer());
    }
}

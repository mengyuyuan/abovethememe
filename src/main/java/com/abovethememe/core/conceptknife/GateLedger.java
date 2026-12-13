package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class GateLedger extends SavedData {
    private static final String ID = "abovethememe_living_gates";
    final GateLinks links = new GateLinks();

    static GateLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                GateLedger::load, GateLedger::new, ID);
    }

    static GateLedger load(CompoundTag tag) {
        var data = new GateLedger();
        data.links.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        return links.write(tag);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) GateTransit.tick(e.getServer());
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;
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


    // The two Minecraft versions expose different portal search and block-entity APIs.
    static BlockPos existing(ServerLevel level, BlockPos at) {
        return level.getPortalForcer().findClosestPortalPosition(at,level.dimension()==Level.NETHER,
                level.getWorldBorder()).orElse(null);
    }

    static CompoundTag snapshot(TheEndGatewayBlockEntity gateway) {
        return gateway.saveWithoutMetadata(gateway.getLevel().registryAccess());
    }
    static void restore(TheEndGatewayBlockEntity gateway, CompoundTag data) {
        gateway.loadWithComponents(data,gateway.getLevel().registryAccess());
    }
    static Vec3 gatewayExit(TheEndGatewayBlockEntity gateway, ServerLevel level, BlockPos pos) {
        return gateway.getPortalPosition(level,pos);
    }

    static void platform(ServerLevel level) {
        EndPlatformFeature.createEndPlatform(level,ServerLevel.END_SPAWN_POINT.below(),true);
    }
    static Vec3 respawn(ServerPlayer player, ServerLevel level) {
        var result = player.findRespawnPositionAndUseSpawnBlock(false,DimensionTransition.DO_NOTHING);
        return result.newLevel()==level ? result.pos() : null;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        GateTransit.tick(e.getServer());
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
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


    // The two Minecraft versions expose different portal search and block-entity APIs.
    static BlockPos existing(ServerLevel level, BlockPos at) {
        return level.getPortalForcer().findPortalAround(at,level.dimension()==Level.NETHER,level.getWorldBorder())
                .map(rect -> rect.minCorner).orElse(null);
    }

    static CompoundTag snapshot(TheEndGatewayBlockEntity gateway) { return gateway.saveWithoutMetadata(); }
    static void restore(TheEndGatewayBlockEntity gateway, CompoundTag data) { gateway.load(data); }

    public interface GatewayExit {
        Vec3 abovethememe$exit(ServerLevel level, BlockPos pos);
    }

    static Vec3 gatewayExit(TheEndGatewayBlockEntity gateway, ServerLevel level, BlockPos pos) {
        return ((GatewayExit)gateway).abovethememe$exit(level,pos);
    }

    static void platform(ServerLevel level) { ServerLevel.makeObsidianPlatform(level); }

    static Vec3 respawn(ServerPlayer player, ServerLevel level) {
        var pos = player.getRespawnPosition();
        if (pos == null || player.getRespawnDimension()!=level.dimension()) return null;
        return Player.findRespawnPositionAndUseSpawnBlock(level,pos,player.getRespawnAngle(),
                player.isRespawnForced(),false).orElse(null);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) GateTransit.tick(e.getServer());
    }
}

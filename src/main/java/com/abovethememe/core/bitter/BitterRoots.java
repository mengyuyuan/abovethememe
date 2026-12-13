package com.abovethememe.core.bitter;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.anomaly.AnomalyRules;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.BitterRootPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.BitterPotatoWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.world.BitterPotatoWorldData.PotatoState.*;

/** Server owns one plant. Visual dryness is observer-relative and never rewrites a farm. */
final class BitterRoots {
    private BitterRoots() {}

    static boolean afflicted(Player player) {
        return BitterMelancholyCapabilityProvider.get(player).map(cap -> cap.getStage() > 0).orElse(false);
    }

    static void update(MinecraftServer server, BitterPotatoWorldData data) {
        if (data.getState() == CONTAINED || data.getState() == ACTIVE_ITEM) return;
        long now = server.overworld().getGameTime();
        if (data.getState() == SEEKING_ROOTS && now < data.getNextScanTick()) return;

        if (data.getState() == SEEKING_ROOTS && data.getSearchOrigin() == null) {
            // Initial appearance or legacy data has no origin. An empty search must not lock
            // the anomaly to the first player's dimension before it has found a real plant.
            var players = server.getPlayerList().getPlayers();
            if (players.isEmpty()) return;
            var p = players.get(server.overworld().random.nextInt(players.size()));
            if (p.isSpectator() || !germinate(p.serverLevel(), p.blockPosition(), data)) {
                data.setSeekingRoots(now + 400);
            }
            return;
        }

        ResourceLocation id = ResourceLocation.tryParse(data.getDimensionId());
        ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null || (data.getState() == INFESTED_ROOT && !data.hasRootPos())) {
            data.setSeekingRoots(now + 400);
            return;
        }
        if (data.getState() == SEEKING_ROOTS) {
            BlockPos origin = data.getSearchOrigin();
            if (!germinate(level, origin, data)) data.seekFrom(level, origin, 400);
            return;
        }
        BlockPos root = data.getRootPos();
        if (!level.hasChunkAt(root)) return;
        if (!level.getBlockState(root).is(Blocks.POTATOES)) {
            // Water, piston, crop automation or a mob may have removed it without BreakEvent.
            drop(level, data, root);
            return;
        }
        signal(level, root);
    }

    private static void signal(ServerLevel level, BlockPos root) {
        List<ServerPlayer> audience = new ArrayList<>();
        boolean healthy = false;
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || root.distToCenterSqr(p.position()) > 32*32) continue;
            audience.add(p);
            if (!afflicted(p)) healthy = true;
        }
        if (audience.isEmpty()) return;
        var pulse = new BitterRootPacket(root, irrigated(level, root), !healthy);
        for (ServerPlayer p : audience) ModNetwork.sendToPlayer(p, pulse);
    }

    static boolean germinate(ServerLevel level, BlockPos origin, BitterPotatoWorldData data) {
        int radius = ServerConfig.BITTER_POTATO_ROOT_SEARCH_RADIUS.get();
        // Scan the nearest ring first so isolated single-crop farms work reliably. Cache
        // loaded chunk lookups per column. A retry never loads or creates a remote chunk.
        var cursor = new BlockPos.MutableBlockPos();
        int cy = Math.max(level.getMinBuildHeight() + 1, Math.min(level.getMaxBuildHeight() - 1, origin.getY()));
        for (int r = 0; r <= radius; r++) {
            int count = 0;
            BlockPos picked = null;
            for (int dx = -r; dx <= r; dx++) {
                int step = Math.abs(dx) == r ? 1 : 2*r;
                for (int dz = -r; dz <= r; dz += step) {
                    int x = origin.getX() + dx, z = origin.getZ() + dz;
                    var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                    if (chunk == null) continue;
                    for (int dy = -4; dy <= 4; dy++) {
                        cursor.set(x, cy + dy, z);
                        if (!chunk.getBlockState(cursor).is(Blocks.POTATOES)
                                || !AnomalyRules.canRoot(level, cursor)) continue;
                        if (level.random.nextInt(++count) == 0) picked = cursor.immutable();
                    }
                }
            }
            if (picked != null) {
                data.setInfestedRoot(level.dimension().location().toString(), picked);
                if (origin.distSqr(picked) < 64*64) {
                    BitterPotatoManager.spawnAshTrail(level, Vec3.atCenterOf(origin), Vec3.atCenterOf(picked));
                }
                signal(level, picked);
                return true;
            }
        }
        return false;
    }

    private static boolean irrigated(ServerLevel level, BlockPos root) {
        BlockPos bed = root.below();
        var soil = level.getBlockState(bed);
        if (level.isRainingAt(root) || soil.getOptionalValue(FarmBlock.MOISTURE).orElse(0) > 0) return true;
        // A freshly opened irrigation channel works before the first farmland random tick.
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-4, 0, -4), bed.offset(4, 1, 4))) {
            if (level.hasChunkAt(p) && level.getFluidState(p).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    static void harvest(ServerLevel level, BlockPos broken, Player harvester) {
        var data = BitterPotatoWorldData.get(level.getServer());
        if (data.getState() != INFESTED_ROOT || !data.hasRootPos()
                || !level.dimension().location().toString().equals(data.getDimensionId())) return;
        BlockPos root = data.getRootPos();
        if (!root.equals(broken)) {
            if (data.hasRetreated() || root.distManhattan(broken) != 1 || root.getY()!=broken.getY()
                    || !level.hasChunkAt(root) || !level.getBlockState(root).is(Blocks.POTATOES)
                    || irrigated(level, root)) return;
            // A disturbance can drive the anomaly along one uninterrupted row, once only.
            BlockPos next = root;
            for (int i = 1; i <= 3; i++) {
                BlockPos p = root.offset((root.getX()-broken.getX())*i, 0, (root.getZ()-broken.getZ())*i);
                if (!level.hasChunkAt(p) || !level.getBlockState(p).is(Blocks.POTATOES)
                        || !AnomalyRules.canRoot(level, p)) break;
                next = p;
                if (irrigated(level, next)) break;
            }
            if (!next.equals(root)) {
                data.retreatTo(next);
                BitterPotatoManager.spawnAshTrail(level, Vec3.atBottomCenterOf(root), Vec3.atBottomCenterOf(next));
                level.playSound(null, root, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, .63f, .64f);
                signal(level, next);
            }
            return;
        }
        // Catch the tuber straight out of the earth. The ordinary potato harvest is untouched.
        for (ItemStack box : harvester.getHandSlots()) {
            if (box.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(box)
                    && box.getCount() == 1 && !harvester.isSpectator()) {
                ContainmentBoxItem.sealBitterPotato(box);
                data.setContained();
                level.playSound(null, root, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, .72f, 1.4f);
                harvester.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID
                        + ".containment.sealed_bitter_potato").withStyle(ChatFormatting.AQUA), true);
                return;
            }
        }
        if (drop(level, data, root)) {
            harvester.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID
                    + ".bitter_potato.harvested_from_roots").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
    }

    private static boolean drop(ServerLevel level, BitterPotatoWorldData data, BlockPos root) {
        var item = new ItemEntity(level, root.getX()+.5, root.getY()+.35, root.getZ()+.5,
                new ItemStack(ModItems.BITTER_POTATO.get()));
        item.setDefaultPickUpDelay();
        if (!level.addFreshEntity(item)) return false;
        data.setActiveItem();
        BitterPotatoManager.playFaintWeepAt(level, item.getX(), item.getY(), item.getZ(), .55f);
        return true;
    }
}

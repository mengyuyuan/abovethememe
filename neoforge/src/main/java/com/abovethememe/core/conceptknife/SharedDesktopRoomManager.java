package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.SpatialRiftEntity;
import com.abovethememe.network.DesktopLayoutSyncPacket;
import com.abovethememe.network.DesktopPeerSyncPacket;
import com.abovethememe.network.DesktopRoomPresencePacket;
import com.abovethememe.network.DesktopSnapshotChunkPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative coordinator for multiplayer Shared Host Desktop Rooms.
 * Strictly server-safe: never references any client-only or AWT classes.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class SharedDesktopRoomManager {

    private static final class HostDesktopRoom {
        final UUID hostUuid;
        String hostName;
        final Set<UUID> members = ConcurrentHashMap.newKeySet();
        final Map<UUID, UUID> memberRiftUuids = new ConcurrentHashMap<>();
        final Map<UUID, WeakReference<ServerPlayer>> playerRefs = new ConcurrentHashMap<>();
        final Map<UUID, Long> lastPeerRelayMs = new ConcurrentHashMap<>();
        @Nullable
        DesktopLayoutSyncPacket lastLayout;
        boolean hostSnapshotActive = false;
        String lastVisitorName = "";
        long lastLayoutRelayMs = 0L;
        long lastClearRelayMs = 0L;
        long lastSnapshotRelayMs = 0L;
        int lastSnapshotFrameId = -1;
        int throttledFrameId = -1;
        int lastSnapshotTotalChunks = 0;
        final Set<Integer> relayedChunks = ConcurrentHashMap.newKeySet();

        // Latest completed snapshot chunks held strictly in RAM while remote visitors are present
        int assemblingFrameId = -1;
        int assemblingTotal = 0;
        @Nullable
        byte[][] assemblingChunks = null;
        int assemblingCount = 0;
        int cachedFrameId = -1;
        int cachedFrameTotal = 0;
        @Nullable
        byte[][] cachedFrameChunks = null;

        HostDesktopRoom(UUID hostUuid, String hostName) {
            this.hostUuid = hostUuid;
            this.hostName = hostName;
        }

        void clearCachedSnapshots() {
            assemblingFrameId = -1;
            throttledFrameId = -1;
            assemblingTotal = 0;
            assemblingChunks = null;
            assemblingCount = 0;
            cachedFrameId = -1;
            cachedFrameTotal = 0;
            cachedFrameChunks = null;
        }

        boolean hasMembersInRift(UUID riftId) {
            if (riftId == null) {
                return false;
            }
            for (UUID memberId : members) {
                if (riftId.equals(memberRiftUuids.get(memberId))) {
                    return true;
                }
            }
            return false;
        }

        int remoteVisitorCount() {
            int count = 0;
            for (UUID id : members) {
                if (!id.equals(hostUuid)) {
                    count++;
                }
            }
            return count;
        }
    }

    private static final ConcurrentHashMap<UUID, HostDesktopRoom> ROOMS_BY_HOST = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, UUID> PLAYER_TO_HOST = new ConcurrentHashMap<>();

    private SharedDesktopRoomManager() {
    }

    public static void joinRoom(ServerPlayer player, ServerPlayer host, @Nullable SpatialRiftEntity rift) {
        MinecraftServer server = player.server;
        UUID oldHost = PLAYER_TO_HOST.get(player.getUUID());
        if (oldHost != null && !oldHost.equals(host.getUUID())) {
            leaveRoom(player, server);
        }

        UUID hostUuid = host.getUUID();
        HostDesktopRoom room = ROOMS_BY_HOST.computeIfAbsent(hostUuid,
                id -> new HostDesktopRoom(id, host.getName().getString()));
        room.hostName = host.getName().getString();
        if (!player.getUUID().equals(hostUuid)) {
            room.lastVisitorName = player.getName().getString();
        }
        if (rift != null) {
            room.memberRiftUuids.put(player.getUUID(), rift.getUUID());
        } else {
            room.memberRiftUuids.remove(player.getUUID());
        }
        room.playerRefs.put(hostUuid, new WeakReference<>(host));
        room.playerRefs.put(player.getUUID(), new WeakReference<>(player));
        room.members.add(player.getUUID());
        PLAYER_TO_HOST.put(player.getUUID(), hostUuid);

        syncPresence(room, server);

        if (!player.getUUID().equals(hostUuid) && room.lastLayout != null) {
            safeSend(player, room.lastLayout);
        }
        if (!player.getUUID().equals(hostUuid) && room.hostSnapshotActive && room.cachedFrameChunks != null) {
            byte[][] cached = room.cachedFrameChunks;
            int fid = room.cachedFrameId;
            int total = room.cachedFrameTotal;
            if (cached != null && total == cached.length && total > 0) {
                for (int i = 0; i < total; i++) {
                    byte[] part = cached[i];
                    if (part != null) {
                        safeSend(player, new DesktopSnapshotChunkPacket(fid, i, total, part));
                    }
                }
            }
        }
        if (rift != null) {
            updateRiftLabel(rift, room);
        }
    }

    public static void leaveRoom(ServerPlayer player, @Nullable MinecraftServer server) {
        UUID playerUuid = player.getUUID();
        UUID hostUuid = PLAYER_TO_HOST.remove(playerUuid);
        if (hostUuid == null) {
            return;
        }
        HostDesktopRoom room = ROOMS_BY_HOST.get(hostUuid);
        if (room == null) {
            return;
        }
        room.members.remove(playerUuid);
        room.memberRiftUuids.remove(playerUuid);
        room.playerRefs.remove(playerUuid);
        room.lastPeerRelayMs.remove(playerUuid);
        if (room.remoteVisitorCount() == 0) {
            room.clearCachedSnapshots();
            room.hostSnapshotActive = false;
            room.lastVisitorName = "";
        }

        DesktopPeerSyncPacket leavePkt = new DesktopPeerSyncPacket(
                playerUuid, player.getName().getString(), true,
                0.0f, 0.0f, 0.0f, 0.0f, true, false, 0.0f
        );
        for (UUID memberId : room.members) {
            if (!memberId.equals(playerUuid)) {
                ServerPlayer other = resolvePlayer(server, room, memberId);
                safeSend(other, leavePkt);
            }
        }

        syncPresence(room, server);

        if (room.members.isEmpty()) {
            ROOMS_BY_HOST.remove(hostUuid, room);
        }
    }

    public static void onHostLoggedOut(ServerPlayer host) {
        UUID hostUuid = host.getUUID();
        HostDesktopRoom room = ROOMS_BY_HOST.get(hostUuid);
        if (room == null) {
            return;
        }
        MinecraftServer server = host.server;
        List<ServerPlayer> visitorsToRecall = new ArrayList<>();
        for (UUID memberId : new ArrayList<>(room.members)) {
            if (!memberId.equals(hostUuid)) {
                ServerPlayer visitor = resolvePlayer(server, room, memberId);
                if (visitor != null && visitor.isAlive()) {
                    visitorsToRecall.add(visitor);
                } else {
                    room.members.remove(memberId);
                    room.memberRiftUuids.remove(memberId);
                    room.playerRefs.remove(memberId);
                    room.lastPeerRelayMs.remove(memberId);
                    PLAYER_TO_HOST.remove(memberId, hostUuid);
                }
            }
        }
        for (ServerPlayer visitor : visitorsToRecall) {
            visitor.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.host_left",
                    host.getName().getString()).withStyle(ChatFormatting.GOLD), true);
            ConceptKnifeDispatcher.forceExitDesktopWalk(visitor, true);
        }
        room.members.clear();
        room.memberRiftUuids.clear();
        room.playerRefs.clear();
        room.lastPeerRelayMs.clear();
        room.clearCachedSnapshots();
        room.hostSnapshotActive = false;
        room.lastVisitorName = "";
        ROOMS_BY_HOST.remove(hostUuid, room);
    }

    public static void recallAllInRift(ServerLevel level, UUID riftUuid) {
        if (riftUuid == null) {
            return;
        }
        MinecraftServer server = level.getServer();
        List<ServerPlayer> membersToRecall = new ArrayList<>();
        for (HostDesktopRoom room : ROOMS_BY_HOST.values()) {
            for (UUID memberId : new ArrayList<>(room.members)) {
                if (riftUuid.equals(room.memberRiftUuids.get(memberId))) {
                    ServerPlayer sp = resolvePlayer(server, room, memberId);
                    if (sp != null) {
                        membersToRecall.add(sp);
                    } else {
                        room.members.remove(memberId);
                        room.memberRiftUuids.remove(memberId);
                        room.playerRefs.remove(memberId);
                        room.lastPeerRelayMs.remove(memberId);
                        PLAYER_TO_HOST.remove(memberId, room.hostUuid);
                    }
                }
            }
        }
        for (ServerPlayer sp : membersToRecall) {
            ConceptKnifeDispatcher.forceExitDesktopWalk(sp, true);
        }
    }

    public static boolean hasRemainingMembersInRift(@Nullable UUID riftUuid) {
        if (riftUuid == null) {
            return false;
        }
        for (HostDesktopRoom room : ROOMS_BY_HOST.values()) {
            if (room.hasMembersInRift(riftUuid)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static UUID getRoomHost(UUID playerUuid) {
        return playerUuid != null ? PLAYER_TO_HOST.get(playerUuid) : null;
    }

    public static int getRemoteVisitorCount(UUID hostUuid) {
        HostDesktopRoom room = hostUuid != null ? ROOMS_BY_HOST.get(hostUuid) : null;
        return room != null ? room.remoteVisitorCount() : 0;
    }

    public static boolean hasCachedSnapshotForHost(@Nullable UUID hostUuid) {
        HostDesktopRoom room = hostUuid != null ? ROOMS_BY_HOST.get(hostUuid) : null;
        return room != null && room.hostSnapshotActive && room.cachedFrameChunks != null;
    }

    public static void refreshRiftLabelIfPresent(SpatialRiftEntity rift) {
        for (HostDesktopRoom room : ROOMS_BY_HOST.values()) {
            if (room.hasMembersInRift(rift.getUUID())) {
                updateRiftLabel(rift, room);
                return;
            }
        }
    }

    private static boolean isActivelyDesktopWalking(@Nullable ServerPlayer sp) {
        return sp != null && sp.isAlive() && com.abovethememe.capability.sever.SeveredCapabilityProvider.get(sp)
                .map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
    }

    public static boolean relayLayout(ServerPlayer host, DesktopLayoutSyncPacket raw) {
        if (host == null || !host.isAlive()) {
            return false;
        }
        HostDesktopRoom room = ROOMS_BY_HOST.get(host.getUUID());
        if (room == null || room.remoteVisitorCount() <= 0) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        if (nowMs - room.lastLayoutRelayMs < 100L) {
            return false;
        }
        room.lastLayoutRelayMs = nowMs;
        float taskbar = Float.isFinite(raw.taskbarRatio()) ? Mth.clamp(raw.taskbarRatio(), 0.02f, 0.16f) : 0.052f;
        List<DesktopLayoutSyncPacket.WindowRect> clean = new ArrayList<>();
        if (raw.windows() != null) {
            int limit = Math.min(10, raw.windows().size());
            for (int i = 0; i < limit; i++) {
                DesktopLayoutSyncPacket.WindowRect w = raw.windows().get(i);
                if (w == null) {
                    continue;
                }
                float l = sanitizeCoord(w.left(), 0.0f);
                float r = sanitizeCoord(w.right(), 1.0f);
                float t = sanitizeCoord(w.top(), 0.0f);
                float b = sanitizeCoord(w.bottom(), 1.0f);
                if (r <= l + 0.02f || b <= t + 0.02f) {
                    continue;
                }
                String lbl = w.label() == null ? "" : w.label();
                if (lbl.length() > 32) {
                    lbl = lbl.substring(0, 32);
                }
                clean.add(new DesktopLayoutSyncPacket.WindowRect(l, r, t, b, lbl));
            }
        }
        DesktopLayoutSyncPacket sanitized = new DesktopLayoutSyncPacket(taskbar, raw.snapshotSharingEnabled(), clean);
        boolean snapshotChanged = room.hostSnapshotActive != sanitized.snapshotSharingEnabled();
        room.lastLayout = sanitized;
        room.hostSnapshotActive = sanitized.snapshotSharingEnabled();
        if (snapshotChanged) {
            syncPresence(room, host.server);
        }
        for (UUID memberId : room.members) {
            if (!memberId.equals(room.hostUuid)) {
                safeSend(resolvePlayer(host.server, room, memberId), sanitized);
            }
        }
        return true;
    }

    public static boolean relayPeerState(ServerPlayer sender, DesktopPeerSyncPacket raw) {
        if (!isActivelyDesktopWalking(sender)) {
            return false;
        }
        UUID hostUuid = PLAYER_TO_HOST.get(sender.getUUID());
        if (hostUuid == null) {
            return false;
        }
        HostDesktopRoom room = ROOMS_BY_HOST.get(hostUuid);
        if (room == null || !room.members.contains(sender.getUUID())) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        Long prevMs = room.lastPeerRelayMs.get(sender.getUUID());
        if (prevMs != null && nowMs - prevMs < 40L && !raw.leaving()) {
            return false;
        }
        room.lastPeerRelayMs.put(sender.getUUID(), nowMs);
        float nx = sanitizeRange(raw.nx(), -0.25f, 1.25f, 0.5f);
        float ny = sanitizeRange(raw.ny(), -0.25f, 1.25f, 0.8f);
        float nvx = sanitizeRange(raw.nvx(), -1.0f, 1.0f, 0.0f);
        float nvy = sanitizeRange(raw.nvy(), -1.0f, 1.0f, 0.0f);
        float slash = sanitizeRange(raw.slashProgress(), 0.0f, 1.0f, 0.0f);

        DesktopPeerSyncPacket sanitized = new DesktopPeerSyncPacket(
                sender.getUUID(), sender.getName().getString(), raw.leaving(),
                nx, ny, nvx, nvy, raw.facingRight(), raw.flying(), slash
        );
        for (UUID memberId : room.members) {
            if (!memberId.equals(sender.getUUID())) {
                safeSend(resolvePlayer(sender.server, room, memberId), sanitized);
            }
        }
        return true;
    }

    public static boolean relaySnapshotChunk(ServerPlayer host, DesktopSnapshotChunkPacket msg) {
        if (host == null || !host.isAlive()) {
            return false;
        }
        HostDesktopRoom room = ROOMS_BY_HOST.get(host.getUUID());
        if (room == null || room.remoteVisitorCount() <= 0) {
            return false;
        }
        int total = msg.totalChunks();
        int idx = msg.chunkIndex();
        byte[] bytes = msg.data();
        if (total < 0 || total > DesktopSnapshotChunkPacket.MAX_CHUNKS
                || bytes == null || bytes.length > DesktopSnapshotChunkPacket.MAX_CHUNK_BYTES) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        if (total == 0) {
            if (bytes.length > 0 || nowMs - room.lastClearRelayMs < 200L) {
                return false;
            }
            room.lastClearRelayMs = nowMs;
            room.clearCachedSnapshots();
            // Immediate clear signal when host disables snapshot sharing
            if (room.hostSnapshotActive) {
                room.hostSnapshotActive = false;
                syncPresence(room, host.server);
            }
            for (UUID memberId : room.members) {
                if (!memberId.equals(room.hostUuid)) {
                    safeSend(resolvePlayer(host.server, room, memberId), msg);
                }
            }
            return true;
        }
        if (idx < 0 || idx >= total) {
            return false;
        }
        if (msg.frameId() == room.throttledFrameId) {
            return false;
        }
        if (msg.frameId() != room.lastSnapshotFrameId) {
            if (nowMs - room.lastSnapshotRelayMs < 200L) {
                room.throttledFrameId = msg.frameId();
                return false;
            }
            room.throttledFrameId = -1;
            room.lastSnapshotFrameId = msg.frameId();
            room.lastSnapshotTotalChunks = total;
            room.relayedChunks.clear();
            room.relayedChunks.add(idx);
            room.lastSnapshotRelayMs = nowMs;

            room.assemblingFrameId = msg.frameId();
            room.assemblingTotal = total;
            room.assemblingChunks = new byte[total][];
            room.assemblingCount = 0;
        } else {
            if (total != room.lastSnapshotTotalChunks || !room.relayedChunks.add(idx)) {
                return false;
            }
        }
        if (room.assemblingFrameId == msg.frameId() && room.assemblingChunks != null
                && total == room.assemblingTotal && idx >= 0 && idx < total) {
            if (room.assemblingChunks[idx] == null) {
                room.assemblingCount++;
            }
            room.assemblingChunks[idx] = bytes.clone();
            if (room.assemblingCount >= room.assemblingTotal) {
                room.cachedFrameId = room.assemblingFrameId;
                room.cachedFrameTotal = room.assemblingTotal;
                room.cachedFrameChunks = room.assemblingChunks;
                room.assemblingChunks = null;
                room.assemblingCount = 0;
            }
        }
        if (!room.hostSnapshotActive) {
            room.hostSnapshotActive = true;
            syncPresence(room, host.server);
        }
        for (UUID memberId : room.members) {
            if (!memberId.equals(room.hostUuid)) {
                safeSend(resolvePlayer(host.server, room, memberId), msg);
            }
        }
        return true;
    }

    private static void syncPresence(HostDesktopRoom room, @Nullable MinecraftServer server) {
        int remoteCount = room.remoteVisitorCount();
        DesktopRoomPresencePacket hostPkt = new DesktopRoomPresencePacket(
                room.hostUuid, remoteCount, room.hostName, room.hostSnapshotActive, room.lastVisitorName);
        safeSend(resolvePlayer(server, room, room.hostUuid), hostPkt);

        for (UUID memberId : room.members) {
            if (!memberId.equals(room.hostUuid)) {
                safeSend(resolvePlayer(server, room, memberId), hostPkt);
            }
        }
    }

    private static void updateRiftLabel(SpatialRiftEntity rift, HostDesktopRoom room) {
        int visitors = room.remoteVisitorCount();
        if (visitors > 0) {
            rift.setCustomName(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.rift_label_multi",
                    room.hostName, visitors).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        } else {
            rift.setCustomName(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".desktop_walk.rift_label",
                    room.hostName).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        }
        rift.setCustomNameVisible(true);
    }

    @Nullable
    private static ServerPlayer resolvePlayer(@Nullable MinecraftServer server, HostDesktopRoom room, UUID uuid) {
        if (server != null) {
            ServerPlayer listed = server.getPlayerList().getPlayer(uuid);
            if (listed != null) {
                return listed;
            }
            for (ServerLevel lvl : server.getAllLevels()) {
                var p = lvl.getPlayerByUUID(uuid);
                if (p instanceof ServerPlayer sp) {
                    return sp;
                }
            }
        }
        WeakReference<ServerPlayer> ref = room.playerRefs.get(uuid);
        return ref != null ? ref.get() : null;
    }

    private static void safeSend(@Nullable ServerPlayer sp, Object packet) {
        if (sp != null && sp.connection != null) {
            ModNetwork.sendToPlayer(sp, packet);
        }
    }

    private static float sanitizeCoord(float v, float fallback) {
        return Float.isFinite(v) ? Mth.clamp(v, 0.0f, 1.0f) : fallback;
    }

    private static float sanitizeRange(float v, float min, float max, float fallback) {
        return Float.isFinite(v) ? Mth.clamp(v, min, max) : fallback;
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            if (ROOMS_BY_HOST.containsKey(sp.getUUID())) {
                onHostLoggedOut(sp);
            }
            if (PLAYER_TO_HOST.containsKey(sp.getUUID())) {
                leaveRoom(sp, sp.getServer());
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ROOMS_BY_HOST.clear();
        PLAYER_TO_HOST.clear();
    }
}

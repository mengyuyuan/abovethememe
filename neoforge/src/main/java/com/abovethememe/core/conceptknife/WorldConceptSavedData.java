package com.abovethememe.core.conceptknife;

import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncWorldConceptPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Global overworld-backed SavedData + client mirror for paired arbitrary portals,
 * local time-stop fields, and block-mounted storm clouds.
 */
public final class WorldConceptSavedData extends SavedData {

    private static final String DATA_NAME = "abovethememe_world_concepts";

    public record PortalPair(String id, String dimA, long posA, String dimB, long posB) {
    }

    public static final class TimeStopZone {
        public final String id;
        public final String dim;
        public final double x;
        public final double y;
        public final double z;
        public final float radius;
        public int remainingTicks;
        @Nullable
        public final UUID ownerUuid;
        @Nullable
        public final Long anchorBlockPos;
        @Nullable
        private transient ResourceKey<Level> cachedDimKey;

        public TimeStopZone(String id, String dim, double x, double y, double z, float radius,
                            int remainingTicks, @Nullable UUID ownerUuid, @Nullable Long anchorBlockPos) {
            this.id = id;
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = Math.max(1.5f, radius);
            this.remainingTicks = Math.max(1, remainingTicks);
            this.ownerUuid = ownerUuid;
            this.anchorBlockPos = anchorBlockPos;
        }

        @Nullable
        public ResourceKey<Level> cachedDimKey() {
            if (cachedDimKey == null && dim != null && !dim.isEmpty()) {
                cachedDimKey = resolveDimKey(dim);
            }
            return cachedDimKey;
        }
    }

    public record BlockStormCloud(String dim, long pos, boolean thunder) {
    }

    public record ClientPortalPair(String dimA, long posA, String dimB, long posB) {
    }

    public record ClientTimeStopZone(String dim, double x, double y, double z, float radius, int remainingTicks) {
    }

    public record ClientStormCloud(String dim, long pos, boolean thunder) {
    }

    private final List<PortalPair> portalPairs = new ArrayList<>();
    private final List<TimeStopZone> timeStopZones = new ArrayList<>();
    private final List<BlockStormCloud> blockStormClouds = new ArrayList<>();
    private final Map<UUID, Set<String>> pendingHudUnlocks = new HashMap<>();
    private final Set<String> lowGravityDims = new HashSet<>();
    private final Set<String> severedContagionLaws = new HashSet<>();

    private static final ConcurrentHashMap<String, ResourceKey<Level>> DIM_KEY_CACHE = new ConcurrentHashMap<>();
    private static volatile int activeTimeStopCount = 0;
    private static volatile boolean hasAnyLowGravity = false;
    private static final Set<String> ACTIVE_SEVERED_CONTAGIONS = ConcurrentHashMap.newKeySet();

    private static volatile List<ClientPortalPair> CLIENT_PORTALS = List.of();
    private static volatile List<ClientTimeStopZone> CLIENT_TIME_STOPS = List.of();
    private static volatile List<ClientStormCloud> CLIENT_CLOUDS = List.of();

    @Nullable
    public static ResourceKey<Level> resolveDimKey(@Nullable String dimStr) {
        if (dimStr == null || dimStr.isEmpty()) {
            return null;
        }
        ResourceKey<Level> cached = DIM_KEY_CACHE.get(dimStr);
        if (cached != null) {
            return cached;
        }
        ResourceLocation rl = ResourceLocation.tryParse(dimStr);
        if (rl == null) {
            return null;
        }
        ResourceKey<Level> created = ResourceKey.create(Registries.DIMENSION, rl);
        DIM_KEY_CACHE.putIfAbsent(dimStr, created);
        return created;
    }

    public static boolean hasActiveTimeStopZones() {
        return activeTimeStopCount > 0;
    }

    public void refreshActiveTimeStopCount() {
        int c = 0;
        for (TimeStopZone z : timeStopZones) {
            if (z.remainingTicks > 0) {
                c++;
            }
        }
        activeTimeStopCount = c;
    }

    public static void resetRuntimeState() {
        activeTimeStopCount = 0;
        hasAnyLowGravity = false;
        ACTIVE_SEVERED_CONTAGIONS.clear();
    }

    public static boolean hasAnySeveredContagion() {
        return !ACTIVE_SEVERED_CONTAGIONS.isEmpty();
    }

    public static boolean isContagionSevered(String lawKey) {
        return lawKey != null && ACTIVE_SEVERED_CONTAGIONS.contains(lawKey);
    }

    public boolean isContagionLawSevered(String lawKey) {
        return lawKey != null && severedContagionLaws.contains(lawKey);
    }

    public void setContagionLawSevered(String lawKey, boolean severed) {
        if (lawKey == null || lawKey.isEmpty()) {
            return;
        }
        boolean changed = severed ? severedContagionLaws.add(lawKey) : severedContagionLaws.remove(lawKey);
        if (severed) {
            ACTIVE_SEVERED_CONTAGIONS.add(lawKey);
        } else {
            ACTIVE_SEVERED_CONTAGIONS.remove(lawKey);
        }
        if (changed) {
            setDirty();
        }
    }

    public static boolean hasAnyLowGravityDim() {
        return hasAnyLowGravity;
    }

    public boolean isLowGravityDim(String dim) {
        return dim != null && lowGravityDims.contains(dim);
    }

    public void setLowGravityDim(String dim, boolean lowGrav) {
        if (dim == null || dim.isEmpty()) {
            return;
        }
        boolean changed = lowGrav ? lowGravityDims.add(dim) : lowGravityDims.remove(dim);
        hasAnyLowGravity = !lowGravityDims.isEmpty();
        if (changed) {
            setDirty();
        }
    }

    public static WorldConceptSavedData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new WorldConceptSavedData();
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return new WorldConceptSavedData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(WorldConceptSavedData::new, (tag, provider) -> WorldConceptSavedData.load(tag)), DATA_NAME
        );
    }

    public static WorldConceptSavedData load(CompoundTag tag) {
        WorldConceptSavedData data = new WorldConceptSavedData();
        ListTag pList = tag.getList("portals", Tag.TAG_COMPOUND);
        for (int i = 0; i < pList.size(); i++) {
            CompoundTag e = pList.getCompound(i);
            data.portalPairs.add(new PortalPair(
                    e.getString("id"),
                    e.getString("dimA"), e.getLong("posA"),
                    e.getString("dimB"), e.getLong("posB")
            ));
        }
        ListTag tList = tag.getList("timeStops", Tag.TAG_COMPOUND);
        for (int i = 0; i < tList.size(); i++) {
            CompoundTag e = tList.getCompound(i);
            UUID owner = e.hasUUID("owner") ? e.getUUID("owner") : null;
            Long anchor = e.contains("anchor", Tag.TAG_LONG) ? e.getLong("anchor") : null;
            data.timeStopZones.add(new TimeStopZone(
                    e.getString("id"), e.getString("dim"),
                    e.getDouble("x"), e.getDouble("y"), e.getDouble("z"),
                    e.getFloat("r"), e.getInt("rem"), owner, anchor
            ));
        }
        ListTag cList = tag.getList("clouds", Tag.TAG_COMPOUND);
        for (int i = 0; i < cList.size(); i++) {
            CompoundTag e = cList.getCompound(i);
            data.blockStormClouds.add(new BlockStormCloud(
                    e.getString("dim"), e.getLong("pos"), e.getBoolean("thunder")
            ));
        }
        ListTag uList = tag.getList("pendingHudUnlocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < uList.size(); i++) {
            CompoundTag e = uList.getCompound(i);
            if (e.hasUUID("owner")) {
                UUID owner = e.getUUID("owner");
                ListTag keys = e.getList("keys", Tag.TAG_STRING);
                Set<String> set = new HashSet<>();
                for (int k = 0; k < keys.size(); k++) {
                    set.add(keys.getString(k));
                }
                if (!set.isEmpty()) {
                    data.pendingHudUnlocks.put(owner, set);
                }
            }
        }
        ListTag gList = tag.getList("lowGravityDims", Tag.TAG_STRING);
        for (int i = 0; i < gList.size(); i++) {
            String d = gList.getString(i);
            if (!d.isEmpty()) {
                data.lowGravityDims.add(d);
            }
        }
        hasAnyLowGravity = !data.lowGravityDims.isEmpty();
        ListTag scList = tag.getList("severedContagions", Tag.TAG_STRING);
        for (int i = 0; i < scList.size(); i++) {
            String k = scList.getString(i);
            if (!k.isEmpty()) {
                data.severedContagionLaws.add(k);
            }
        }
        ACTIVE_SEVERED_CONTAGIONS.clear();
        ACTIVE_SEVERED_CONTAGIONS.addAll(data.severedContagionLaws);
        data.refreshActiveTimeStopCount();
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag pList = new ListTag();
        for (PortalPair pp : portalPairs) {
            CompoundTag e = new CompoundTag();
            e.putString("id", pp.id());
            e.putString("dimA", pp.dimA());
            e.putLong("posA", pp.posA());
            e.putString("dimB", pp.dimB());
            e.putLong("posB", pp.posB());
            pList.add(e);
        }
        tag.put("portals", pList);

        ListTag tList = new ListTag();
        for (TimeStopZone z : timeStopZones) {
            if (z.remainingTicks <= 0) {
                continue;
            }
            CompoundTag e = new CompoundTag();
            e.putString("id", z.id);
            e.putString("dim", z.dim);
            e.putDouble("x", z.x);
            e.putDouble("y", z.y);
            e.putDouble("z", z.z);
            e.putFloat("r", z.radius);
            e.putInt("rem", z.remainingTicks);
            if (z.ownerUuid != null) {
                e.putUUID("owner", z.ownerUuid);
            }
            if (z.anchorBlockPos != null) {
                e.putLong("anchor", z.anchorBlockPos);
            }
            tList.add(e);
        }
        tag.put("timeStops", tList);

        ListTag cList = new ListTag();
        for (BlockStormCloud c : blockStormClouds) {
            CompoundTag e = new CompoundTag();
            e.putString("dim", c.dim());
            e.putLong("pos", c.pos());
            e.putBoolean("thunder", c.thunder());
            cList.add(e);
        }
        tag.put("clouds", cList);

        if (!pendingHudUnlocks.isEmpty()) {
            ListTag uList = new ListTag();
            for (var entry : pendingHudUnlocks.entrySet()) {
                if (entry.getValue().isEmpty()) {
                    continue;
                }
                CompoundTag e = new CompoundTag();
                e.putUUID("owner", entry.getKey());
                ListTag keys = new ListTag();
                for (String k : entry.getValue()) {
                    keys.add(StringTag.valueOf(k));
                }
                e.put("keys", keys);
                uList.add(e);
            }
            tag.put("pendingHudUnlocks", uList);
        }
        if (!lowGravityDims.isEmpty()) {
            ListTag gList = new ListTag();
            for (String d : lowGravityDims) {
                gList.add(StringTag.valueOf(d));
            }
            tag.put("lowGravityDims", gList);
        }
        if (!severedContagionLaws.isEmpty()) {
            ListTag scList = new ListTag();
            for (String k : severedContagionLaws) {
                scList.add(StringTag.valueOf(k));
            }
            tag.put("severedContagions", scList);
        }
        return tag;
    }

    public void addPendingHudUnlock(UUID ownerId, String hudKey) {
        if (ownerId == null || hudKey == null || hudKey.isEmpty()) {
            return;
        }
        pendingHudUnlocks.computeIfAbsent(ownerId, id -> new HashSet<>()).add(hudKey);
        setDirty();
    }

    public Set<String> consumePendingHudUnlocks(UUID ownerId) {
        Set<String> removed = pendingHudUnlocks.remove(ownerId);
        if (removed == null || removed.isEmpty()) {
            return Collections.emptySet();
        }
        setDirty();
        return removed;
    }

    public List<PortalPair> getPortalPairs() {
        return portalPairs;
    }

    public List<TimeStopZone> getTimeStopZones() {
        return timeStopZones;
    }

    public List<BlockStormCloud> getBlockStormClouds() {
        return blockStormClouds;
    }

    private static void clearEndpointFlagIfUnlinked(MinecraftServer server, String dimStr, long packedPos,
                                                    String keepDimA, long keepPosA, String keepDimB, long keepPosB) {
        if ((dimStr.equals(keepDimA) && packedPos == keepPosA) || (dimStr.equals(keepDimB) && packedPos == keepPosB)) {
            return;
        }
        ResourceKey<Level> key = resolveDimKey(dimStr);
        if (key != null) {
            ServerLevel lvl = server.getLevel(key);
            if (lvl != null) {
                BlockMechanicManager.clearSpecificGraftFlag(lvl, BlockPos.of(packedPos), BlockMechanicManager.GRAFT_PORTAL_LINK);
            }
        }
    }

    public void addPortalPair(MinecraftServer server, String dimA, BlockPos posA, String dimB, BlockPos posB) {
        long pa = posA.asLong();
        long pb = posB.asLong();
        List<PortalPair> displaced = new ArrayList<>();
        portalPairs.removeIf(p -> {
            boolean match = (p.dimA().equals(dimA) && p.posA() == pa)
                    || (p.dimB().equals(dimA) && p.posB() == pa)
                    || (p.dimA().equals(dimB) && p.posA() == pb)
                    || (p.dimB().equals(dimB) && p.posB() == pb);
            if (match) {
                displaced.add(p);
            }
            return match;
        });
        if (portalPairs.size() >= 64) {
            displaced.add(portalPairs.remove(0));
        }
        for (PortalPair dp : displaced) {
            clearEndpointFlagIfUnlinked(server, dp.dimA(), dp.posA(), dimA, pa, dimB, pb);
            clearEndpointFlagIfUnlinked(server, dp.dimB(), dp.posB(), dimA, pa, dimB, pb);
        }
        portalPairs.add(new PortalPair(UUID.randomUUID().toString(), dimA, pa, dimB, pb));
        setDirty();
        syncToAll(server);
    }

    public void addTimeStopZone(MinecraftServer server, TimeStopZone zone) {
        if (timeStopZones.size() >= 24) {
            TimeStopZone evicted = timeStopZones.remove(0);
            ResourceKey<Level> key = evicted.cachedDimKey();
            if (key != null) {
                ServerLevel sl = server.getLevel(key);
                BlockPos centerPos = BlockPos.containing(evicted.x, evicted.y, evicted.z);
                if (sl != null && sl.isLoaded(centerPos)) {
                    var box = new net.minecraft.world.phys.AABB(
                            evicted.x - evicted.radius, evicted.y - evicted.radius, evicted.z - evicted.radius,
                            evicted.x + evicted.radius, evicted.y + evicted.radius, evicted.z + evicted.radius);
                    var inside = sl.getEntities((net.minecraft.world.entity.Entity) null, box, e ->
                            e.isAlive() && (evicted.ownerUuid == null || !evicted.ownerUuid.equals(e.getUUID()))
                                    && e.position().distanceToSqr(evicted.x, evicted.y, evicted.z) <= (double) evicted.radius * evicted.radius);
                    WorldConceptHandler.releaseTimeStopEntities(sl, inside);
                }
            }
        }
        timeStopZones.add(zone);
        refreshActiveTimeStopCount();
        setDirty();
        syncToAll(server);
    }

    public void addBlockStormCloud(MinecraftServer server, String dim, BlockPos pos, boolean thunder) {
        long packed = pos.asLong();
        blockStormClouds.removeIf(c -> c.dim().equals(dim) && c.pos() == packed);
        if (blockStormClouds.size() >= 64) {
            blockStormClouds.remove(0);
        }
        blockStormClouds.add(new BlockStormCloud(dim, packed, thunder));
        setDirty();
        syncToAll(server);
    }

    public static void onBlockRemovedOrCleared(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
        WorldConceptSavedData data = get(server);
        String dim = level.dimension().location().toString();
        long packed = pos.asLong();
        boolean changed = false;

        List<PortalPair> removedPairs = new ArrayList<>();
        data.portalPairs.removeIf(p -> {
            boolean match = (p.dimA().equals(dim) && p.posA() == packed) || (p.dimB().equals(dim) && p.posB() == packed);
            if (match) {
                removedPairs.add(p);
            }
            return match;
        });
        if (!removedPairs.isEmpty()) {
            changed = true;
            BlockMechanicManager.clearSpecificGraftFlag(level, pos, BlockMechanicManager.GRAFT_PORTAL_LINK);
            for (PortalPair p : removedPairs) {
                String otherDimStr = (p.dimA().equals(dim) && p.posA() == packed) ? p.dimB() : p.dimA();
                long otherPacked = (p.dimA().equals(dim) && p.posA() == packed) ? p.posB() : p.posA();
                ResourceKey<Level> key = resolveDimKey(otherDimStr);
                if (key != null) {
                    ServerLevel otherLevel = server.getLevel(key);
                    if (otherLevel != null) {
                        BlockMechanicManager.clearSpecificGraftFlag(otherLevel, BlockPos.of(otherPacked), BlockMechanicManager.GRAFT_PORTAL_LINK);
                    }
                }
            }
        }
        if (data.blockStormClouds.removeIf(c -> c.dim().equals(dim) && c.pos() == packed)) {
            changed = true;
        }
        List<TimeStopZone> removedZones = new ArrayList<>();
        if (data.timeStopZones.removeIf(z -> {
            boolean match = z.dim.equals(dim) && z.anchorBlockPos != null && z.anchorBlockPos == packed;
            if (match) {
                removedZones.add(z);
            }
            return match;
        })) {
            changed = true;
            data.refreshActiveTimeStopCount();
            for (TimeStopZone rz : removedZones) {
                var box = new net.minecraft.world.phys.AABB(
                        rz.x - rz.radius, rz.y - rz.radius, rz.z - rz.radius,
                        rz.x + rz.radius, rz.y + rz.radius, rz.z + rz.radius);
                var inside = level.getEntities((net.minecraft.world.entity.Entity) null, box, e ->
                        e.isAlive() && (rz.ownerUuid == null || !rz.ownerUuid.equals(e.getUUID()))
                                && e.position().distanceToSqr(rz.x, rz.y, rz.z) <= (double) rz.radius * rz.radius);
                WorldConceptHandler.releaseTimeStopEntities(level, inside);
            }
        }
        if (changed) {
            data.setDirty();
            syncToAll(server);
        }
    }

    @Nullable
    public PortalDestination findPortalPartner(String dim, BlockPos pos) {
        long packed = pos.asLong();
        for (PortalPair p : portalPairs) {
            if (p.dimA().equals(dim) && p.posA() == packed) {
                return new PortalDestination(p.dimB(), BlockPos.of(p.posB()));
            }
            if (p.dimB().equals(dim) && p.posB() == packed) {
                return new PortalDestination(p.dimA(), BlockPos.of(p.posA()));
            }
        }
        return null;
    }

    public record PortalDestination(String dim, BlockPos pos) {
    }

    public static void syncToPlayer(ServerPlayer sp) {
        WorldConceptSavedData data = get(sp.getServer());
        ModNetwork.sendToPlayer(sp, buildPacket(data));
    }

    public static void syncToAll(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        WorldConceptSavedData data = get(server);
        PacketDistributor.sendToAllPlayers(ModNetwork.CHANNEL.wrap(buildPacket(data)));
    }

    private static SyncWorldConceptPacket buildPacket(WorldConceptSavedData data) {
        List<ClientPortalPair> ps = new ArrayList<>(data.portalPairs.size());
        for (PortalPair p : data.portalPairs) {
            ps.add(new ClientPortalPair(p.dimA(), p.posA(), p.dimB(), p.posB()));
        }
        List<ClientTimeStopZone> ts = new ArrayList<>(data.timeStopZones.size());
        for (TimeStopZone z : data.timeStopZones) {
            if (z.remainingTicks > 0) {
                ts.add(new ClientTimeStopZone(z.dim, z.x, z.y, z.z, z.radius, z.remainingTicks));
            }
        }
        List<ClientStormCloud> cs = new ArrayList<>(data.blockStormClouds.size());
        for (BlockStormCloud c : data.blockStormClouds) {
            cs.add(new ClientStormCloud(c.dim(), c.pos(), c.thunder()));
        }
        return new SyncWorldConceptPacket(ps, ts, cs);
    }

    public static void updateClientSnapshot(List<ClientPortalPair> portals,
                                            List<ClientTimeStopZone> timeStops,
                                            List<ClientStormCloud> clouds) {
        CLIENT_PORTALS = portals == null || portals.isEmpty() ? List.of() : List.copyOf(portals);
        CLIENT_TIME_STOPS = timeStops == null || timeStops.isEmpty() ? List.of() : List.copyOf(timeStops);
        CLIENT_CLOUDS = clouds == null || clouds.isEmpty() ? List.of() : List.copyOf(clouds);
    }

    public static void clearClientSnapshot() {
        CLIENT_PORTALS = List.of();
        CLIENT_TIME_STOPS = List.of();
        CLIENT_CLOUDS = List.of();
    }

    public static List<ClientPortalPair> getClientPortals() {
        return CLIENT_PORTALS;
    }

    public static List<ClientTimeStopZone> getClientTimeStops() {
        return CLIENT_TIME_STOPS;
    }

    public static List<ClientStormCloud> getClientClouds() {
        return CLIENT_CLOUDS;
    }
}

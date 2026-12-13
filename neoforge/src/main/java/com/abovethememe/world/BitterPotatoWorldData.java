package com.abovethememe.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;

public class BitterPotatoWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_bitter_potato";

    public enum PotatoState {
        ACTIVE_ITEM,
        INFESTED_ROOT,
        SEEKING_ROOTS,
        CONTAINED
    }

    private PotatoState state = PotatoState.SEEKING_ROOTS;
    private String dimensionId = "minecraft:overworld";
    private boolean hasRootPos = false;
    private long rootPosLong = 0L;
    private long nextScanTick = 0L;
    // A dormant search is anchored to the incident, never to the next crop somebody breaks.
    @Nullable private BlockPos searchOrigin;
    private boolean retreated;

    public static BitterPotatoWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new BitterPotatoWorldData();
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            overworld = server.overworld();
        }
        if (overworld == null) {
            return new BitterPotatoWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(BitterPotatoWorldData::new, (tag, provider) -> BitterPotatoWorldData.load(tag)), DATA_NAME);
    }

    public static BitterPotatoWorldData load(CompoundTag tag) {
        BitterPotatoWorldData data = new BitterPotatoWorldData();
        String raw = tag.getString("state");
        try {
            if (!raw.isEmpty()) {
                data.state = PotatoState.valueOf(raw);
            }
        } catch (IllegalArgumentException ignored) {
            data.state = PotatoState.SEEKING_ROOTS;
        }
        if (tag.contains("dimensionId")) {
            data.dimensionId = tag.getString("dimensionId");
        }
        data.hasRootPos = tag.getBoolean("hasRootPos");
        data.rootPosLong = tag.getLong("rootPosLong");
        data.nextScanTick = tag.getLong("nextScanTick");
        if (data.state == PotatoState.SEEKING_ROOTS && tag.contains("searchOrigin")) {
            data.searchOrigin = BlockPos.of(tag.getLong("searchOrigin"));
        }
        data.retreated = tag.getBoolean("retreated");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putString("state", state.name());
        tag.putString("dimensionId", dimensionId);
        tag.putBoolean("hasRootPos", hasRootPos);
        tag.putLong("rootPosLong", rootPosLong);
        tag.putLong("nextScanTick", nextScanTick);
        if (searchOrigin != null) tag.putLong("searchOrigin", searchOrigin.asLong());
        else tag.remove("searchOrigin");
        tag.putBoolean("retreated", retreated);
        return tag;
    }

    public PotatoState getState() {
        return state;
    }

    public String getDimensionId() {
        return dimensionId;
    }

    public boolean hasRootPos() {
        return hasRootPos;
    }

    public BlockPos getRootPos() {
        return BlockPos.of(rootPosLong);
    }

    public long getNextScanTick() {
        return nextScanTick;
    }

    public void setContained() {
        searchOrigin = null;
        retreated = false;
        this.state = PotatoState.CONTAINED;
        this.hasRootPos = false;
        this.rootPosLong = 0L;
        this.nextScanTick = 0L;
        setDirty();
    }

    public void setActiveItem() {
        searchOrigin = null;
        retreated = false;
        this.state = PotatoState.ACTIVE_ITEM;
        this.hasRootPos = false;
        this.rootPosLong = 0L;
        this.nextScanTick = 0L;
        setDirty();
    }

    public void setInfestedRoot(String dimId, BlockPos pos) {
        searchOrigin = null;
        retreated = false;
        this.state = PotatoState.INFESTED_ROOT;
        this.dimensionId = dimId != null ? dimId : "minecraft:overworld";
        this.hasRootPos = true;
        this.rootPosLong = pos.asLong();
        this.nextScanTick = 0L;
        setDirty();
    }

    public void setSeekingRoots(long nextScanTick) {
        searchOrigin = null;
        retreated = false;
        this.state = PotatoState.SEEKING_ROOTS;
        this.hasRootPos = false;
        this.rootPosLong = 0L;
        this.nextScanTick = nextScanTick;
        setDirty();
    }

    public void seekFrom(ServerLevel level, BlockPos origin, long delay) {
        setSeekingRoots(level.getServer().overworld().getGameTime() + delay);
        dimensionId = level.dimension().location().toString();
        searchOrigin = origin.immutable();
    }

    @Nullable public BlockPos getSearchOrigin() {
        return searchOrigin;
    }

    public boolean hasRetreated() {
        return retreated;
    }

    public void retreatTo(BlockPos pos) {
        this.rootPosLong = pos.asLong();
        this.retreated = true;
        setDirty();
    }
}

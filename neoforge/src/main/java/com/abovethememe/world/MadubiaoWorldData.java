package com.abovethememe.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.UUID;

public class MadubiaoWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_madubiao";

    public enum AnomalyState {
        WANDERING,
        ATTACHED_TO_HOST,
        HELD_AS_ITEM,
        CONTAINED
    }

    private AnomalyState state = AnomalyState.WANDERING;
    @Nullable
    private UUID hostUuid;
    private String dimensionId = "minecraft:overworld";
    private long lastKnownPos = 0L;
    private boolean hasLastKnownPos = false;
    private boolean hostIsPlayer = false;
    private long nextSproutTick = 0L;

    public static MadubiaoWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new MadubiaoWorldData();
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            overworld = server.overworld();
        }
        if (overworld == null) {
            return new MadubiaoWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(MadubiaoWorldData::new, (tag, provider) -> MadubiaoWorldData.load(tag)), DATA_NAME);
    }

    public static MadubiaoWorldData load(CompoundTag tag) {
        MadubiaoWorldData data = new MadubiaoWorldData();
        String rawState = tag.getString("state");
        try {
            if (!rawState.isEmpty()) {
                data.state = AnomalyState.valueOf(rawState);
            }
        } catch (IllegalArgumentException ignored) {
            data.state = AnomalyState.WANDERING;
        }
        data.hostUuid = tag.hasUUID("hostUuid") ? tag.getUUID("hostUuid") : null;
        if (tag.contains("dimensionId")) {
            data.dimensionId = tag.getString("dimensionId");
        }
        data.hasLastKnownPos = tag.getBoolean("hasLastKnownPos");
        data.lastKnownPos = tag.getLong("lastKnownPos");
        data.hostIsPlayer = tag.getBoolean("hostIsPlayer");
        data.nextSproutTick = tag.getLong("nextSproutTick");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putString("state", state.name());
        if (hostUuid != null) {
            tag.putUUID("hostUuid", hostUuid);
        }
        tag.putString("dimensionId", dimensionId);
        tag.putBoolean("hasLastKnownPos", hasLastKnownPos);
        tag.putLong("lastKnownPos", lastKnownPos);
        tag.putBoolean("hostIsPlayer", hostIsPlayer);
        tag.putLong("nextSproutTick", nextSproutTick);
        return tag;
    }

    public AnomalyState getState() {
        return state;
    }

    @Nullable
    public UUID getHostUuid() {
        return hostUuid;
    }

    public String getDimensionId() {
        return dimensionId;
    }

    public boolean hasLastKnownPos() {
        return hasLastKnownPos;
    }

    public long getLastKnownPos() {
        return lastKnownPos;
    }

    public boolean isHostPlayer() {
        return hostIsPlayer;
    }

    public long getNextSproutTick() {
        return nextSproutTick;
    }

    public void setWandering(long nextSproutTick) {
        this.state = AnomalyState.WANDERING;
        this.hostUuid = null;
        this.hasLastKnownPos = false;
        this.lastKnownPos = 0L;
        this.hostIsPlayer = false;
        this.nextSproutTick = nextSproutTick;
        setDirty();
    }

    public void setAttachedToHost(UUID hostUuid, String dimensionId, boolean hostIsPlayer, @Nullable BlockPos pos) {
        this.state = AnomalyState.ATTACHED_TO_HOST;
        this.hostUuid = hostUuid;
        this.dimensionId = dimensionId;
        this.hostIsPlayer = hostIsPlayer;
        if (pos != null) {
            this.lastKnownPos = pos.asLong();
            this.hasLastKnownPos = true;
        }
        setDirty();
    }

    public void setHeldAsItem() {
        this.state = AnomalyState.HELD_AS_ITEM;
        this.hostUuid = null;
        this.hasLastKnownPos = false;
        this.lastKnownPos = 0L;
        this.hostIsPlayer = false;
        setDirty();
    }

    public void setContained() {
        this.state = AnomalyState.CONTAINED;
        this.hostUuid = null;
        this.hasLastKnownPos = false;
        this.lastKnownPos = 0L;
        this.hostIsPlayer = false;
        setDirty();
    }

    public void updateTrackingPosition(BlockPos pos, String dimensionId) {
        long packed = pos.asLong();
        if (!this.hasLastKnownPos || this.lastKnownPos != packed || !this.dimensionId.equals(dimensionId)) {
            this.lastKnownPos = packed;
            this.hasLastKnownPos = true;
            this.dimensionId = dimensionId;
            setDirty();
        }
    }
}

package com.abovethememe.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.UUID;

public class DayunWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_dayun";

    private boolean contained = false;
    @Nullable
    private UUID activeTruckUuid;
    @Nullable
    private UUID activeFlatUuid;
    private String activeFlatDim = "minecraft:overworld";
    private long activeFlatPackedPos = 0L;
    private boolean hasFlatPos = false;
    private int flatTameProgress = 0;
    private boolean flatTamed = false;
    private long nextTriggerTick = 0L;
    private int totalFlattenedCount = 0;

    public static DayunWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new DayunWorldData();
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            overworld = server.overworld();
        }
        if (overworld == null) {
            return new DayunWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(DayunWorldData::new, (tag, provider) -> DayunWorldData.load(tag)), DATA_NAME);
    }

    public static DayunWorldData load(CompoundTag tag) {
        DayunWorldData d = new DayunWorldData();
        d.contained = tag.getBoolean("contained");
        d.activeTruckUuid = tag.hasUUID("activeTruckUuid") ? tag.getUUID("activeTruckUuid") : null;
        d.activeFlatUuid = tag.hasUUID("activeFlatUuid") ? tag.getUUID("activeFlatUuid") : null;
        if (tag.contains("activeFlatDim")) {
            d.activeFlatDim = tag.getString("activeFlatDim");
        }
        d.activeFlatPackedPos = tag.getLong("activeFlatPackedPos");
        d.hasFlatPos = tag.getBoolean("hasFlatPos");
        d.flatTameProgress = Math.max(0, Math.min(100, tag.getInt("flatTameProgress")));
        d.flatTamed = tag.getBoolean("flatTamed");
        d.nextTriggerTick = tag.getLong("nextTriggerTick");
        d.totalFlattenedCount = Math.max(0, tag.getInt("totalFlattenedCount"));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putBoolean("contained", contained);
        if (activeTruckUuid != null) {
            tag.putUUID("activeTruckUuid", activeTruckUuid);
        }
        if (activeFlatUuid != null) {
            tag.putUUID("activeFlatUuid", activeFlatUuid);
        }
        tag.putString("activeFlatDim", activeFlatDim);
        tag.putLong("activeFlatPackedPos", activeFlatPackedPos);
        tag.putBoolean("hasFlatPos", hasFlatPos);
        tag.putInt("flatTameProgress", flatTameProgress);
        tag.putBoolean("flatTamed", flatTamed);
        tag.putLong("nextTriggerTick", nextTriggerTick);
        tag.putInt("totalFlattenedCount", totalFlattenedCount);
        return tag;
    }

    public boolean isContained() {
        return contained;
    }

    public void setContained(boolean contained) {
        this.contained = contained;
        if (contained) {
            this.activeTruckUuid = null;
            this.activeFlatUuid = null;
            this.hasFlatPos = false;
            this.flatTameProgress = 0;
            this.flatTamed = false;
        }
        setDirty();
    }

    @Nullable
    public UUID getActiveTruckUuid() {
        return activeTruckUuid;
    }

    public void setActiveTruckUuid(@Nullable UUID uuid) {
        this.activeTruckUuid = uuid;
        setDirty();
    }

    @Nullable
    public UUID getActiveFlatUuid() {
        return activeFlatUuid;
    }

    public void setActiveFlat(UUID flatUuid, String dimId, BlockPos pos) {
        this.activeFlatUuid = flatUuid;
        this.activeFlatDim = dimId != null ? dimId : "minecraft:overworld";
        this.activeFlatPackedPos = pos.asLong();
        this.hasFlatPos = true;
        setDirty();
    }

    public void updateFlatPosition(String dimId, BlockPos pos) {
        long packed = pos.asLong();
        if (!this.hasFlatPos || this.activeFlatPackedPos != packed || !this.activeFlatDim.equals(dimId)) {
            this.activeFlatDim = dimId != null ? dimId : "minecraft:overworld";
            this.activeFlatPackedPos = packed;
            this.hasFlatPos = true;
            setDirty();
        }
    }

    public void clearActiveFlat() {
        this.activeFlatUuid = null;
        this.hasFlatPos = false;
        this.flatTameProgress = 0;
        this.flatTamed = false;
        setDirty();
    }

    public String getActiveFlatDim() {
        return activeFlatDim;
    }

    public boolean hasFlatPos() {
        return hasFlatPos;
    }

    public BlockPos getActiveFlatPos() {
        return BlockPos.of(activeFlatPackedPos);
    }

    public int getFlatTameProgress() {
        return flatTameProgress;
    }

    public void setFlatTameProgress(int flatTameProgress) {
        this.flatTameProgress = Math.max(0, Math.min(100, flatTameProgress));
        if (this.flatTameProgress >= 100) {
            this.flatTamed = true;
        }
        setDirty();
    }

    public boolean isFlatTamed() {
        return flatTamed;
    }

    public void setFlatTamed(boolean flatTamed) {
        this.flatTamed = flatTamed;
        if (flatTamed) {
            this.flatTameProgress = 100;
        }
        setDirty();
    }

    public long getNextTriggerTick() {
        return nextTriggerTick;
    }

    public void setNextTriggerTick(long nextTriggerTick) {
        this.nextTriggerTick = nextTriggerTick;
        setDirty();
    }

    public int getTotalFlattenedCount() {
        return totalFlattenedCount;
    }

    public void incrementFlattenedCount() {
        this.totalFlattenedCount++;
        setDirty();
    }
}

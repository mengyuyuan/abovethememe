package com.abovethememe.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.UUID;

public class KindnessWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_kindness_sword";

    public enum SwordState {
        DORMANT,
        ACTIVE_ON_GROUND,
        BOUND_TO_ENTITY,
        HELD_BY_PLAYER,
        CONTAINED
    }

    private SwordState state = SwordState.DORMANT;
    @Nullable
    private UUID swordEntityUuid;
    @Nullable
    private UUID hostEntityUuid;
    private String dimensionId = "minecraft:overworld";
    private long lastKnownPos = 0L;
    private boolean hasLastKnownPos = false;
    private boolean hostIsPlayer = false;

    public static KindnessWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new KindnessWorldData();
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            overworld = server.overworld();
        }
        if (overworld == null) {
            return new KindnessWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(KindnessWorldData::new, (tag, provider) -> KindnessWorldData.load(tag)), DATA_NAME);
    }

    public static KindnessWorldData load(CompoundTag tag) {
        KindnessWorldData data = new KindnessWorldData();
        String rawState = tag.getString("state");
        try {
            if (!rawState.isEmpty()) {
                data.state = SwordState.valueOf(rawState);
            }
        } catch (IllegalArgumentException ignored) {
            data.state = SwordState.DORMANT;
        }
        data.swordEntityUuid = tag.hasUUID("swordEntityUuid") ? tag.getUUID("swordEntityUuid") : null;
        data.hostEntityUuid = tag.hasUUID("hostEntityUuid") ? tag.getUUID("hostEntityUuid") : null;
        if (tag.contains("dimensionId")) {
            data.dimensionId = tag.getString("dimensionId");
        }
        data.hasLastKnownPos = tag.getBoolean("hasLastKnownPos");
        data.lastKnownPos = tag.getLong("lastKnownPos");
        data.hostIsPlayer = tag.getBoolean("hostIsPlayer");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putString("state", state.name());
        if (swordEntityUuid != null) {
            tag.putUUID("swordEntityUuid", swordEntityUuid);
        }
        if (hostEntityUuid != null) {
            tag.putUUID("hostEntityUuid", hostEntityUuid);
        }
        tag.putString("dimensionId", dimensionId);
        tag.putBoolean("hasLastKnownPos", hasLastKnownPos);
        tag.putLong("lastKnownPos", lastKnownPos);
        tag.putBoolean("hostIsPlayer", hostIsPlayer);
        return tag;
    }

    public SwordState getState() {
        return state;
    }

    public void setDormant() {
        this.state = SwordState.DORMANT;
        this.swordEntityUuid = null;
        this.hostEntityUuid = null;
        this.hasLastKnownPos = false;
        this.lastKnownPos = 0L;
        this.hostIsPlayer = false;
        setDirty();
    }

    public void setActiveOnGround(UUID swordUuid, String dimensionId) {
        setActiveOnGround(swordUuid, dimensionId, null);
    }

    public void setActiveOnGround(UUID swordUuid, String dimensionId, @Nullable BlockPos pos) {
        this.state = SwordState.ACTIVE_ON_GROUND;
        this.swordEntityUuid = swordUuid;
        this.hostEntityUuid = null;
        this.dimensionId = dimensionId;
        this.hostIsPlayer = false;
        if (pos != null) {
            this.lastKnownPos = pos.asLong();
            this.hasLastKnownPos = true;
        }
        setDirty();
    }

    public void setBoundToEntity(UUID hostUuid, UUID swordUuid, String dimensionId) {
        setBoundToEntity(hostUuid, swordUuid, dimensionId, false, null);
    }

    public void setBoundToEntity(UUID hostUuid, UUID swordUuid, String dimensionId, boolean hostIsPlayer, @Nullable BlockPos pos) {
        this.state = SwordState.BOUND_TO_ENTITY;
        this.hostEntityUuid = hostUuid;
        this.swordEntityUuid = swordUuid;
        this.dimensionId = dimensionId;
        this.hostIsPlayer = hostIsPlayer;
        if (pos != null) {
            this.lastKnownPos = pos.asLong();
            this.hasLastKnownPos = true;
        }
        setDirty();
    }

    public void setHeldByPlayer(UUID holderUuid, String dimensionId) {
        this.state = SwordState.HELD_BY_PLAYER;
        this.hostEntityUuid = holderUuid;
        this.swordEntityUuid = null;
        this.dimensionId = dimensionId;
        this.hostIsPlayer = true;
        this.hasLastKnownPos = false;
        this.lastKnownPos = 0L;
        setDirty();
    }

    public void setContained() {
        this.state = SwordState.CONTAINED;
        this.swordEntityUuid = null;
        this.hostEntityUuid = null;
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

    public boolean hasLastKnownPos() {
        return hasLastKnownPos;
    }

    public long getLastKnownPos() {
        return lastKnownPos;
    }

    public boolean isHostPlayer() {
        return hostIsPlayer;
    }

    @Nullable
    public UUID getSwordEntityUuid() {
        return swordEntityUuid;
    }

    @Nullable
    public UUID getHostEntityUuid() {
        return hostEntityUuid;
    }

    public String getDimensionId() {
        return dimensionId;
    }
}

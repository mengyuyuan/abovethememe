package com.abovethememe.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.UUID;

public class ImpostorWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_impostor";

    private boolean contained = false;
    private int sealedCount = 0;
    private long nextWaveTick = 0L;
    private boolean silentAnchorActive = false;
    private String silentAnchorDim = "minecraft:overworld";
    private long silentAnchorPackedPos = 0L;
    @Nullable
    private UUID silentAnchorOwner;
    private int silentProgressTicks = 0;

    public static ImpostorWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new ImpostorWorldData();
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            overworld = server.overworld();
        }
        if (overworld == null) {
            return new ImpostorWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(ImpostorWorldData::new, (tag, provider) -> ImpostorWorldData.load(tag)), DATA_NAME);
    }

    public static ImpostorWorldData load(CompoundTag tag) {
        ImpostorWorldData d = new ImpostorWorldData();
        d.contained = tag.getBoolean("contained");
        d.sealedCount = Math.max(0, tag.getInt("sealedCount"));
        d.nextWaveTick = tag.getLong("nextWaveTick");
        d.silentAnchorActive = tag.getBoolean("silentAnchorActive");
        if (tag.contains("silentAnchorDim")) {
            d.silentAnchorDim = tag.getString("silentAnchorDim");
        }
        d.silentAnchorPackedPos = tag.getLong("silentAnchorPackedPos");
        d.silentAnchorOwner = tag.hasUUID("silentAnchorOwner") ? tag.getUUID("silentAnchorOwner") : null;
        d.silentProgressTicks = Math.max(0, tag.getInt("silentProgressTicks"));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putBoolean("contained", contained);
        tag.putInt("sealedCount", sealedCount);
        tag.putLong("nextWaveTick", nextWaveTick);
        tag.putBoolean("silentAnchorActive", silentAnchorActive);
        tag.putString("silentAnchorDim", silentAnchorDim);
        tag.putLong("silentAnchorPackedPos", silentAnchorPackedPos);
        if (silentAnchorOwner != null) {
            tag.putUUID("silentAnchorOwner", silentAnchorOwner);
        }
        tag.putInt("silentProgressTicks", silentProgressTicks);
        return tag;
    }

    public boolean isContained() {
        return contained;
    }

    public void setContained(boolean contained, int sealedCount) {
        this.contained = contained;
        this.sealedCount = Math.max(0, sealedCount);
        if (contained) {
            clearSilentAnchor();
        }
        setDirty();
    }

    public int getSealedCount() {
        return sealedCount;
    }

    public long getNextWaveTick() {
        return nextWaveTick;
    }

    public void setNextWaveTick(long nextWaveTick) {
        this.nextWaveTick = nextWaveTick;
        setDirty();
    }

    public boolean isSilentAnchorActive() {
        return silentAnchorActive;
    }

    public String getSilentAnchorDim() {
        return silentAnchorDim;
    }

    public BlockPos getSilentAnchorPos() {
        return BlockPos.of(silentAnchorPackedPos);
    }

    @Nullable
    public UUID getSilentAnchorOwner() {
        return silentAnchorOwner;
    }

    public int getSilentProgressTicks() {
        return silentProgressTicks;
    }

    public void setSilentProgressTicks(int silentProgressTicks) {
        this.silentProgressTicks = Math.max(0, silentProgressTicks);
        setDirty();
    }

    public void activateSilentAnchor(String dimId, BlockPos pos, @Nullable UUID ownerUuid) {
        this.silentAnchorActive = true;
        this.silentAnchorDim = dimId != null ? dimId : "minecraft:overworld";
        this.silentAnchorPackedPos = pos.asLong();
        this.silentAnchorOwner = ownerUuid;
        this.silentProgressTicks = 0;
        setDirty();
    }

    public void clearSilentAnchor() {
        this.silentAnchorActive = false;
        this.silentAnchorOwner = null;
        this.silentProgressTicks = 0;
        setDirty();
    }
}

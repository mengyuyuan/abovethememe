package com.abovethememe.capability.madubiao;

import com.abovethememe.capability.IAlienationCapability;
import net.minecraft.nbt.CompoundTag;

public interface IMadubiaoCapability extends IAlienationCapability {
    boolean hasBadge();
    void setHasBadge(boolean hasBadge);

    float getProgress();
    void setProgress(float progress);

    @Override
    default float getAlienationProgress() {
        return getProgress();
    }

    /**
     * 0 = none, 1 = 马 (0-33%), 2 = 騳 (33-99%), 3 = 骉 (100% fully transformed)
     */
    int getStage();

    boolean isFullyTransformed();
    void setFullyTransformed(boolean fullyTransformed);

    boolean isSaddled();
    void setSaddled(boolean saddled);

    int getHorseVariant();
    void setHorseVariant(int variant);

    int getPullClicks();
    void setPullClicks(int pullClicks);

    long getLastPullTick();
    void setLastPullTick(long lastPullTick);

    int getMigrationDelayTicks();
    void setMigrationDelayTicks(int ticks);

    void copyFrom(IMadubiaoCapability other);
    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);
}

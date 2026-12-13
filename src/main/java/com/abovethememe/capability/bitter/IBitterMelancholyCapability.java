package com.abovethememe.capability.bitter;

import com.abovethememe.capability.IAlienationCapability;
import net.minecraft.nbt.CompoundTag;

public interface IBitterMelancholyCapability extends IAlienationCapability {
    boolean isAfflicted();
    void setAfflicted(boolean afflicted);

    float getProgress();
    void setProgress(float progress);

    @Override
    default float getAlienationProgress() {
        return getProgress();
    }

    float getShadow();
    void setShadow(float shadow);
    int getDespairTicks();
    void setDespairTicks(int ticks);

    void copyFrom(IBitterMelancholyCapability other);
    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);
}

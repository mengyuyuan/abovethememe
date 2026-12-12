package com.abovethememe.capability.mimicry;

import com.abovethememe.capability.IAlienationCapability;
import net.minecraft.nbt.CompoundTag;

public interface IMimicryCapability extends IAlienationCapability {
    boolean isAfflicted();
    void setAfflicted(boolean afflicted);

    float getProgress();
    void setProgress(float progress);

    @Override
    default float getAlienationProgress() {
        return getProgress();
    }

    boolean isShell();
    void setShell(boolean shell);

    boolean isExposed();
    void setExposed(boolean exposed);

    String getMimicGroupId();
    void setMimicGroupId(String groupId);

    float getUncannyTiltDeg();
    void setUncannyTiltDeg(float deg);

    void resetCurableProgress();

    void copyFrom(IMimicryCapability other);
    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);
}

package com.abovethememe.capability.kindness;

import com.abovethememe.capability.IAlienationCapability;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.UUID;

public interface IKindnessCapability extends IAlienationCapability {
    boolean isInfected();
    void setInfected(boolean infected);

    boolean isSwordHost();
    void setSwordHost(boolean host);

    float getKindnessProgress();
    void setKindnessProgress(float progress);

    int getStage();
    void updateStageFromProgress();

    int getDevotionDropsLeft();
    void setDevotionDropsLeft(int dropsLeft);

    int getNextDropCooldownTicks();
    void setNextDropCooldownTicks(int ticks);

    double getSinScoreBonus();
    void setSinScoreBonus(double sin);
    void addSinScoreBonus(double delta);

    double getRedemptionScore();
    void setRedemptionScore(double redemption);
    void addRedemptionScore(double delta);

    @Nullable
    UUID getBoundSwordUuid();
    void setBoundSwordUuid(@Nullable UUID uuid);

    @Nullable
    UUID getAttractedToSwordUuid();
    void setAttractedToSwordUuid(@Nullable UUID uuid);

    long getProtectHurtUntilTick();
    void setProtectHurtUntilTick(long tick);

    long getLastHostileActionTick();
    void setLastHostileActionTick(long tick);

    boolean isAllowOverKindnessDeath();
    void setAllowOverKindnessDeath(boolean allow);

    @Override
    boolean isFullyTransformed();

    @Override
    void setFullyTransformed(boolean fullyTransformed);

    boolean hasAscendedOnce();
    void setAscendedOnce(boolean ascended);

    @Override
    default float getAlienationProgress() {
        return getKindnessProgress();
    }

    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);
    void copyFrom(IKindnessCapability other);
}

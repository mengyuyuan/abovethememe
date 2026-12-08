package com.abovethememe.capability.kindness;

import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.UUID;

public class KindnessCapabilityImpl implements IKindnessCapability {
    private boolean infected;
    private boolean swordHost;
    private float kindnessProgress;
    private int stage = 1;
    private int devotionDropsLeft;
    private int nextDropCooldownTicks = 20;
    private double sinScoreBonus;
    private double redemptionScore;
    @Nullable
    private UUID boundSwordUuid;
    @Nullable
    private UUID attractedToSwordUuid;
    private long protectHurtUntilTick;
    private long lastHostileActionTick;
    private boolean allowOverKindnessDeath;
    private boolean fullyTransformed;
    private boolean ascendedOnce;

    @Override
    public boolean isInfected() {
        return infected;
    }

    @Override
    public void setInfected(boolean infected) {
        this.infected = infected;
    }

    @Override
    public boolean isSwordHost() {
        return swordHost;
    }

    @Override
    public void setSwordHost(boolean host) {
        this.swordHost = host;
    }

    @Override
    public float getKindnessProgress() {
        return kindnessProgress;
    }

    @Override
    public void setKindnessProgress(float progress) {
        if (this.fullyTransformed) {
            this.kindnessProgress = 100.0f;
            this.stage = 3;
            return;
        }
        this.kindnessProgress = Math.max(0.0f, Math.min(100.0f, progress));
        updateStageFromProgress();
        if (this.kindnessProgress >= 100.0f && (this.infected || this.swordHost)) {
            this.fullyTransformed = true;
        }
    }

    @Override
    public int getStage() {
        return stage;
    }

    @Override
    public void updateStageFromProgress() {
        if (kindnessProgress >= 80.0f) {
            stage = 3;
        } else if (kindnessProgress >= 40.0f) {
            stage = 2;
        } else {
            stage = 1;
        }
    }

    @Override
    public int getDevotionDropsLeft() {
        return devotionDropsLeft;
    }

    @Override
    public void setDevotionDropsLeft(int dropsLeft) {
        this.devotionDropsLeft = Math.max(0, dropsLeft);
    }

    @Override
    public int getNextDropCooldownTicks() {
        return nextDropCooldownTicks;
    }

    @Override
    public void setNextDropCooldownTicks(int ticks) {
        this.nextDropCooldownTicks = Math.max(0, ticks);
    }

    @Override
    public double getSinScoreBonus() {
        return sinScoreBonus;
    }

    @Override
    public void setSinScoreBonus(double sin) {
        this.sinScoreBonus = Math.max(0.0, sin);
    }

    @Override
    public void addSinScoreBonus(double delta) {
        this.sinScoreBonus = Math.max(0.0, this.sinScoreBonus + delta);
    }

    @Override
    public double getRedemptionScore() {
        return redemptionScore;
    }

    @Override
    public void setRedemptionScore(double redemption) {
        this.redemptionScore = Math.max(0.0, redemption);
    }

    @Override
    public void addRedemptionScore(double delta) {
        this.redemptionScore = Math.max(0.0, this.redemptionScore + delta);
    }

    @Nullable
    @Override
    public UUID getBoundSwordUuid() {
        return boundSwordUuid;
    }

    @Override
    public void setBoundSwordUuid(@Nullable UUID uuid) {
        this.boundSwordUuid = uuid;
    }

    @Nullable
    @Override
    public UUID getAttractedToSwordUuid() {
        return attractedToSwordUuid;
    }

    @Override
    public void setAttractedToSwordUuid(@Nullable UUID uuid) {
        this.attractedToSwordUuid = uuid;
    }

    @Override
    public long getProtectHurtUntilTick() {
        return protectHurtUntilTick;
    }

    @Override
    public void setProtectHurtUntilTick(long tick) {
        this.protectHurtUntilTick = tick;
    }

    @Override
    public long getLastHostileActionTick() {
        return lastHostileActionTick;
    }

    @Override
    public void setLastHostileActionTick(long tick) {
        this.lastHostileActionTick = tick;
    }

    @Override
    public boolean isAllowOverKindnessDeath() {
        return allowOverKindnessDeath;
    }

    @Override
    public void setAllowOverKindnessDeath(boolean allow) {
        this.allowOverKindnessDeath = allow;
    }

    @Override
    public boolean isFullyTransformed() {
        return fullyTransformed;
    }

    @Override
    public void setFullyTransformed(boolean fullyTransformed) {
        this.fullyTransformed = fullyTransformed;
        if (fullyTransformed) {
            this.kindnessProgress = 100.0f;
            this.stage = 3;
        }
    }

    @Override
    public boolean hasAscendedOnce() {
        return ascendedOnce;
    }

    @Override
    public void setAscendedOnce(boolean ascended) {
        this.ascendedOnce = ascended;
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("infected", infected);
        tag.putBoolean("swordHost", swordHost);
        tag.putFloat("kindnessProgress", kindnessProgress);
        tag.putInt("stage", stage);
        tag.putBoolean("fullyTransformed", fullyTransformed);
        tag.putBoolean("ascendedOnce", ascendedOnce);
        tag.putInt("devotionDropsLeft", devotionDropsLeft);
        tag.putInt("nextDropCooldownTicks", nextDropCooldownTicks);
        tag.putDouble("sinScoreBonus", sinScoreBonus);
        tag.putDouble("redemptionScore", redemptionScore);
        if (boundSwordUuid != null) {
            tag.putUUID("boundSwordUuid", boundSwordUuid);
        }
        if (attractedToSwordUuid != null) {
            tag.putUUID("attractedToSwordUuid", attractedToSwordUuid);
        }
        tag.putLong("lastHostileActionTick", lastHostileActionTick);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        infected = tag.getBoolean("infected");
        swordHost = tag.getBoolean("swordHost");
        fullyTransformed = tag.getBoolean("fullyTransformed");
        ascendedOnce = tag.getBoolean("ascendedOnce");
        float rawProg = tag.getFloat("kindnessProgress");
        setKindnessProgress(Float.isFinite(rawProg) ? rawProg : 0.0f);
        devotionDropsLeft = Math.max(0, tag.getInt("devotionDropsLeft"));
        nextDropCooldownTicks = tag.contains("nextDropCooldownTicks") ? Math.max(0, tag.getInt("nextDropCooldownTicks")) : 20;
        double rawSin = tag.getDouble("sinScoreBonus");
        sinScoreBonus = (Double.isFinite(rawSin) && rawSin > 0.0) ? rawSin : 0.0;
        double rawRedemption = tag.getDouble("redemptionScore");
        redemptionScore = (Double.isFinite(rawRedemption) && rawRedemption > 0.0) ? rawRedemption : 0.0;
        boundSwordUuid = tag.hasUUID("boundSwordUuid") ? tag.getUUID("boundSwordUuid") : null;
        attractedToSwordUuid = tag.hasUUID("attractedToSwordUuid") ? tag.getUUID("attractedToSwordUuid") : null;
        lastHostileActionTick = tag.getLong("lastHostileActionTick");
    }

    @Override
    public void copyFrom(IKindnessCapability other) {
        deserializeNBT(other.serializeNBT());
    }
}

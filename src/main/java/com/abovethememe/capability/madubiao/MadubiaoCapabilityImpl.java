package com.abovethememe.capability.madubiao;

import net.minecraft.nbt.CompoundTag;

public class MadubiaoCapabilityImpl implements IMadubiaoCapability {
    private boolean hasBadge;
    private float progress;
    private boolean fullyTransformed;
    private boolean saddled;
    private int horseVariant;
    private int pullClicks;
    private long lastPullTick;
    private int migrationDelayTicks;

    @Override
    public boolean hasBadge() {
        return hasBadge;
    }

    @Override
    public void setHasBadge(boolean hasBadge) {
        this.hasBadge = hasBadge;
    }

    @Override
    public float getProgress() {
        return progress;
    }

    @Override
    public void setProgress(float progress) {
        if (this.fullyTransformed) {
            this.progress = 100.0f;
            return;
        }
        float clamped = Float.isFinite(progress) ? Math.max(0.0f, Math.min(100.0f, progress)) : 0.0f;
        this.progress = clamped;
        if (this.progress >= 100.0f && this.hasBadge) {
            this.fullyTransformed = true;
        }
    }

    @Override
    public int getStage() {
        // A former host can retain partial transformation after the badge migrated.
        if (!hasBadge && !fullyTransformed && progress <= 0.0f) {
            return 0;
        }
        if (fullyTransformed || progress >= 100.0f) {
            return 3;
        }
        if (progress >= 33.33f) {
            return 2;
        }
        return 1;
    }

    @Override
    public boolean isFullyTransformed() {
        return fullyTransformed;
    }

    @Override
    public void setFullyTransformed(boolean fullyTransformed) {
        this.fullyTransformed = fullyTransformed;
        if (fullyTransformed) {
            this.progress = 100.0f;
        }
    }

    @Override
    public boolean isSaddled() {
        return saddled;
    }

    @Override
    public void setSaddled(boolean saddled) {
        this.saddled = saddled;
    }

    @Override
    public int getHorseVariant() {
        return horseVariant;
    }

    @Override
    public void setHorseVariant(int variant) {
        this.horseVariant = variant;
    }

    @Override
    public int getPullClicks() {
        return pullClicks;
    }

    @Override
    public void setPullClicks(int pullClicks) {
        this.pullClicks = Math.max(0, pullClicks);
    }

    @Override
    public long getLastPullTick() {
        return lastPullTick;
    }

    @Override
    public void setLastPullTick(long lastPullTick) {
        this.lastPullTick = lastPullTick;
    }

    @Override
    public int getMigrationDelayTicks() {
        return migrationDelayTicks;
    }

    @Override
    public void setMigrationDelayTicks(int ticks) {
        this.migrationDelayTicks = Math.max(0, ticks);
    }

    @Override
    public void copyFrom(IMadubiaoCapability other) {
        this.hasBadge = other.hasBadge();
        this.progress = other.getProgress();
        this.fullyTransformed = other.isFullyTransformed();
        this.saddled = other.isSaddled();
        this.horseVariant = other.getHorseVariant();
        this.pullClicks = other.getPullClicks();
        this.lastPullTick = other.getLastPullTick();
        this.migrationDelayTicks = other.getMigrationDelayTicks();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("hasBadge", hasBadge);
        tag.putFloat("progress", progress);
        tag.putBoolean("fullyTransformed", fullyTransformed);
        tag.putBoolean("saddled", saddled);
        tag.putInt("horseVariant", horseVariant);
        tag.putInt("pullClicks", pullClicks);
        tag.putLong("lastPullTick", lastPullTick);
        tag.putInt("migrationDelayTicks", migrationDelayTicks);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) {
            return;
        }
        hasBadge = tag.getBoolean("hasBadge");
        fullyTransformed = tag.getBoolean("fullyTransformed");
        setProgress(tag.getFloat("progress"));
        saddled = tag.getBoolean("saddled");
        horseVariant = tag.getInt("horseVariant");
        pullClicks = Math.max(0, tag.getInt("pullClicks"));
        lastPullTick = tag.getLong("lastPullTick");
        migrationDelayTicks = Math.max(0, tag.getInt("migrationDelayTicks"));
    }
}

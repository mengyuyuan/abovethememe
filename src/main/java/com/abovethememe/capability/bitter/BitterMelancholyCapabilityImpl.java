package com.abovethememe.capability.bitter;

import net.minecraft.nbt.CompoundTag;

public class BitterMelancholyCapabilityImpl implements IBitterMelancholyCapability {
    private boolean afflicted;
    private float progress;
    private boolean fullyTransformed;
    private int despairTicks;
    private float shadow;

    @Override public float getShadow() { return shadow; }
    @Override public void setShadow(float amount) {
        shadow = Float.isFinite(amount) ? Math.max(0,Math.min(99.999f,amount)) : 0;
    }

    @Override
    public boolean isAfflicted() {
        return afflicted;
    }

    @Override
    public void setAfflicted(boolean afflicted) {
        this.afflicted = afflicted;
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
        if (this.progress >= 100.0f && this.afflicted) {
            this.fullyTransformed = true;
        }
    }

    @Override
    public int getStage() {
        if (fullyTransformed || progress >= 100.0f) {
            return 3;
        }
        if (!afflicted && progress <= 0.0f) {
            return 0;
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
            this.afflicted = true;
        }
    }

    @Override
    public int getDespairTicks() {
        return despairTicks;
    }

    @Override
    public void setDespairTicks(int ticks) {
        this.despairTicks = Math.max(0, ticks);
    }

    @Override
    public void copyFrom(IBitterMelancholyCapability other) {
        deserializeNBT(other.serializeNBT());
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("afflicted", afflicted);
        tag.putFloat("progress", progress);
        tag.putBoolean("fullyTransformed", fullyTransformed);
        tag.putInt("despairTicks", despairTicks);
        tag.putFloat("shadow", shadow);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        setShadow(tag.getFloat("shadow"));
        this.afflicted = tag.getBoolean("afflicted");
        this.fullyTransformed = tag.getBoolean("fullyTransformed");
        float raw = tag.getFloat("progress");
        setProgress(raw);
        this.despairTicks = Math.max(0, tag.getInt("despairTicks"));
    }
}

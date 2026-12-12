package com.abovethememe.capability.mimicry;

import net.minecraft.nbt.CompoundTag;

public class MimicryCapabilityImpl implements IMimicryCapability {
    private boolean afflicted;
    private float progress;
    private boolean fullyTransformed;
    private boolean shell;
    private boolean exposed;
    private String mimicGroupId = "";
    private float uncannyTiltDeg = 0.0f;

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
        if (clamped > 0.0f) {
            this.afflicted = true;
        }
        if (this.progress >= 100.0f && this.afflicted) {
            this.fullyTransformed = true;
        }
    }

    @Override
    public int getStage() {
        if (fullyTransformed || progress >= 100.0f) {
            return 4;
        }
        if (!afflicted && progress <= 0.0f) {
            return 0;
        }
        if (progress >= 70.0f) {
            return 3;
        }
        if (progress >= 35.0f) {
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
            this.afflicted = true;
            this.progress = 100.0f;
        }
    }

    @Override
    public boolean isShell() {
        return shell;
    }

    @Override
    public void setShell(boolean shell) {
        this.shell = shell;
        if (!shell) {
            this.exposed = false;
            this.mimicGroupId = "";
        }
    }

    @Override
    public boolean isExposed() {
        return exposed;
    }

    @Override
    public void setExposed(boolean exposed) {
        this.exposed = exposed;
    }

    @Override
    public String getMimicGroupId() {
        return mimicGroupId;
    }

    @Override
    public void setMimicGroupId(String groupId) {
        this.mimicGroupId = groupId == null ? "" : groupId;
    }

    @Override
    public float getUncannyTiltDeg() {
        return uncannyTiltDeg;
    }

    @Override
    public void setUncannyTiltDeg(float deg) {
        this.uncannyTiltDeg = Float.isFinite(deg) ? Math.max(-45.0f, Math.min(45.0f, deg)) : 0.0f;
    }

    @Override
    public void resetCurableProgress() {
        if (this.fullyTransformed) {
            return;
        }
        this.afflicted = false;
        this.progress = 0.0f;
        this.uncannyTiltDeg = 0.0f;
    }

    @Override
    public void copyFrom(IMimicryCapability other) {
        if (other != null) {
            deserializeNBT(other.serializeNBT());
        }
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("afflicted", afflicted);
        tag.putFloat("progress", progress);
        tag.putBoolean("fullyTransformed", fullyTransformed);
        tag.putBoolean("shell", shell);
        tag.putBoolean("exposed", exposed);
        tag.putString("mimicGroupId", mimicGroupId);
        tag.putFloat("uncannyTiltDeg", uncannyTiltDeg);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) {
            return;
        }
        this.afflicted = tag.getBoolean("afflicted");
        this.fullyTransformed = tag.getBoolean("fullyTransformed");
        setProgress(tag.getFloat("progress"));
        this.shell = tag.getBoolean("shell");
        this.exposed = tag.getBoolean("exposed");
        setMimicGroupId(tag.getString("mimicGroupId"));
        setUncannyTiltDeg(tag.getFloat("uncannyTiltDeg"));
    }
}

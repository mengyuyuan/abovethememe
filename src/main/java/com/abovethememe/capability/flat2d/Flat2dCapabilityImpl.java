package com.abovethememe.capability.flat2d;

import com.abovethememe.core.dayun.FoldMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;

public class Flat2dCapabilityImpl implements IFlat2dCapability {
    private FoldMap.Pose fold;
    @Override public FoldMap.Pose getFold() { return fold; }
    @Override public void setFold(FoldMap.Pose pose) { fold=pose; }

    private int origami;
    @Override public int origami() { return origami; }
    @Override public void setOrigami(int shape) {
        origami=is2d && !ridingSurface() && surfaceMode==SurfaceMode.STANDING_PAPER && (shape==1 || shape==2)?shape:0;
    }
    private int carrierKind,carrierId=-1;
    @Override public int carrierKind() { return carrierKind; }
    @Override public int carrierId() { return carrierId; }
    @Override public void setCarrier(int kind,int entity) {
        carrierKind=is2d && kind>=1 && kind<=5?kind:0;
        carrierId=carrierKind!=0?entity:-1;
        if (carrierKind!=0) origami=0;
    }

    private boolean freeRoam;
    @Override public boolean isFreeRoam() { return freeRoam; }
    @Override public void setFreeRoam(boolean enabled) {
        freeRoam=enabled && is2d && surfaceMode==SurfaceMode.STANDING_PAPER;
    }

    private boolean is2d = false;
    private SurfaceMode surfaceMode = SurfaceMode.STANDING_PAPER;
    private Direction attachedFace = Direction.UP;
    private BlockPos attachedBlockPos = BlockPos.ZERO;
    private int wetTicks = 0;
    private int splatTicks = 0;
    private int charTicks = 0;
    private float facingPlaneYaw = 0.0f;
    private boolean flattenedByMech = false;

    @Override
    public boolean is2d() {
        return is2d;
    }

    @Override
    public void set2d(boolean is2d) {
        this.is2d = is2d;
        if (!is2d) {
            resetTo3d();
        }
    }

    @Override
    public SurfaceMode getSurfaceMode() {
        return surfaceMode;
    }

    @Override
    public void setSurfaceMode(SurfaceMode mode) {
        if (mode!=surfaceMode) { setCarrier(0,-1); origami=0; }
        if (mode!=SurfaceMode.SURFACE_CLING) fold=null;
        if (mode!=SurfaceMode.STANDING_PAPER) freeRoam=false;
        this.surfaceMode = mode != null ? mode : SurfaceMode.STANDING_PAPER;
    }

    @Override
    public Direction getAttachedFace() {
        return attachedFace;
    }

    @Override
    public void setAttachedFace(@Nullable Direction face) {
        this.attachedFace = face != null ? face : Direction.UP;
    }

    @Override
    public BlockPos getAttachedBlockPos() {
        return attachedBlockPos;
    }

    @Override
    public void setAttachedBlockPos(@Nullable BlockPos pos) {
        this.attachedBlockPos = pos != null ? pos.immutable() : BlockPos.ZERO;
    }

    @Override
    public int getWetTicks() {
        return wetTicks;
    }

    @Override
    public void setWetTicks(int ticks) {
        this.wetTicks = Math.max(0, Math.min(6000, ticks));
    }

    @Override
    public int getSplatTicks() {
        return splatTicks;
    }

    @Override
    public void setSplatTicks(int ticks) {
        this.splatTicks = Math.max(0, Math.min(200, ticks));
    }

    @Override
    public int getCharTicks() {
        return charTicks;
    }

    @Override
    public void setCharTicks(int ticks) {
        this.charTicks = Math.max(0, Math.min(200, ticks));
    }

    @Override
    public float getFacingPlaneYaw() {
        return facingPlaneYaw;
    }

    @Override
    public void setFacingPlaneYaw(float yaw) {
        this.facingPlaneYaw = Float.isFinite(yaw) ? yaw : 0.0f;
    }

    @Override
    public boolean isFlattenedByMech() {
        return flattenedByMech;
    }

    @Override
    public void setFlattenedByMech(boolean fromMech) {
        this.flattenedByMech = fromMech;
    }

    @Override
    public void resetTo3d() {
        setCarrier(0,-1);
        origami=0;
        this.fold = null;
        this.is2d = false;
        this.freeRoam = false;
        this.surfaceMode = SurfaceMode.STANDING_PAPER;
        this.attachedFace = Direction.UP;
        this.attachedBlockPos = BlockPos.ZERO;
        this.wetTicks = 0;
        this.splatTicks = 0;
        this.charTicks = 0;
        this.facingPlaneYaw = 0.0f;
        this.flattenedByMech = false;
    }

    @Override
    public void copyFrom(IFlat2dCapability other) {
        if (other != null) {
            deserializeNBT(other.serializeNBT());
        }
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("is2d", is2d);
        if (freeRoam) tag.putBoolean("freeRoam",true);
        tag.putInt("surfaceMode", surfaceMode.ordinal());
        tag.putInt("attachedFace", attachedFace.get3DDataValue());
        tag.putLong("attachedBlockPos", attachedBlockPos.asLong());
        tag.putInt("wetTicks", wetTicks);
        tag.putInt("splatTicks", splatTicks);
        tag.putInt("charTicks", charTicks);
        tag.putFloat("facingPlaneYaw", facingPlaneYaw);
        tag.putBoolean("flattenedByMech", flattenedByMech);
        if (fold!=null && surfaceMode==SurfaceMode.SURFACE_CLING) {
            tag.putFloat("foldX",fold.x());
            tag.putFloat("foldY",fold.y());
            tag.putFloat("foldAngle",fold.angle());
            if (fold.depth()!=0) tag.putFloat("foldDepth",fold.depth());
            tag.putBoolean("section",fold.section());
            tag.putBoolean("around",fold.around());
        }
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) {
            resetTo3d();
            return;
        }
        setCarrier(0,-1);
        origami=0;
        this.is2d = tag.getBoolean("is2d");
        this.surfaceMode = SurfaceMode.fromOrdinal(tag.getInt("surfaceMode"));
        setFreeRoam(tag.getBoolean("freeRoam"));
        this.attachedFace = Direction.from3DDataValue(tag.getInt("attachedFace"));
        this.attachedBlockPos = BlockPos.of(tag.getLong("attachedBlockPos"));
        fold=surfaceMode==SurfaceMode.SURFACE_CLING && tag.contains("foldAngle") ?
                new FoldMap.Pose(tag.getFloat("foldX"),tag.getFloat("foldY"),tag.getFloat("foldAngle"),
                        tag.getBoolean("section"),tag.getBoolean("around"),tag.getFloat("foldDepth")) : null;
        setWetTicks(tag.getInt("wetTicks"));
        setSplatTicks(tag.getInt("splatTicks"));
        setCharTicks(tag.getInt("charTicks"));
        setFacingPlaneYaw(tag.getFloat("facingPlaneYaw"));
        this.flattenedByMech = tag.getBoolean("flattenedByMech");
        if (!this.is2d) {
            resetTo3d();
        }
    }
}

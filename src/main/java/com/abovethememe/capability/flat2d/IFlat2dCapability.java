package com.abovethememe.capability.flat2d;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;

public interface IFlat2dCapability {

    enum SurfaceMode {
        STANDING_PAPER,
        SURFACE_CLING,
        WALL_SPLAT,
        BOUND_BOOK;

        public static SurfaceMode fromOrdinal(int ord) {
            SurfaceMode[] vals = values();
            if (ord < 0 || ord >= vals.length) {
                return STANDING_PAPER;
            }
            return vals[ord];
        }
    }

    boolean is2d();
    void set2d(boolean is2d);

    SurfaceMode getSurfaceMode();
    void setSurfaceMode(SurfaceMode mode);

    Direction getAttachedFace();
    void setAttachedFace(@Nullable Direction face);

    BlockPos getAttachedBlockPos();
    void setAttachedBlockPos(@Nullable BlockPos pos);

    int getWetTicks();
    void setWetTicks(int ticks);

    int getSplatTicks();
    void setSplatTicks(int ticks);

    int getCharTicks();
    void setCharTicks(int ticks);

    float getFacingPlaneYaw();
    void setFacingPlaneYaw(float yaw);

    boolean isFlattenedByMech();
    void setFlattenedByMech(boolean fromMech);

    default boolean isClingingOrSplat() {
        return is2d() && getSurfaceMode() != SurfaceMode.STANDING_PAPER;
    }

    void resetTo3d();
    void copyFrom(IFlat2dCapability other);
    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);
}

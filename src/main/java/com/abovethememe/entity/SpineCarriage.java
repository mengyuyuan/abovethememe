package com.abovethememe.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public final class SpineCarriage extends DragonCarriage {
    public SpineCarriage(EntityType<?> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData() { entityData.define(START,0L); }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport) {
        glideTo(x,y,z,yaw);
    }
    @Override public double getPassengersRidingOffset() { return SEAT; }
}

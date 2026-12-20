package com.abovethememe.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public final class SpineCarriage extends DragonCarriage {
    public SpineCarriage(EntityType<?> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) { builder.define(START,0L); }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps) {
        glideTo(x,y,z,yaw);
    }
    @Override public net.minecraft.world.phys.Vec3 getPassengerRidingPosition(net.minecraft.world.entity.Entity rider) {
        return position().add(0,SEAT,0);
    }
}

package com.abovethememe.core.dayun;

import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.photo.Finger;
import net.minecraft.util.Mth;

/** Inputs to the truck's articulated mesh. A recorded pose has no entity, target or world. */
public record DayunPose(int state, float ticks, float age, int quiet, float phase,
                        float step, float weight, float spin, float smash, float reach, float rise) {
    public static DayunPose live(DayunTruckEntity truck,float partial) {
        int quiet=(int)Math.min(13,Finger.remaining(truck,5));
        float frame=quiet>0?0:partial;
        float phase=truck.getMechProgress();
        if (truck.getDayunState()==DayunTruckEntity.STATE_MECH_TRANSFORM)
            phase=Mth.clamp(phase+frame/DayunMotion.TRANSFORM_TICKS,0,1);
        return new DayunPose(truck.getDayunState(),truck.getStateTicks()+frame,
                quiet>0?truck.getStateTicks():truck.tickCount+partial,quiet,phase,
                truck.stridePhase(frame),truck.strideWeight(frame),truck.wheelRotation(frame),
                truck.smashTime(frame),truck.getSmashReach(),truck.getSmashRise());
    }
}

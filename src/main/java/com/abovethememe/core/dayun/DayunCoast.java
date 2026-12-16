package com.abovethememe.core.dayun;

import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.photo.Finger;
import com.abovethememe.photo.PhotoDayun;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/** Unpowered motion has no target. Use the movement actually allowed by terrain. */
public final class DayunCoast {
    private final Set<UUID> touching=new HashSet<>();
    private Vec3 last;
    private float previous,angle;

    public void powered() { touching.clear(); }

    public void coast(DayunTruckEntity truck,ServerLevel level,double falling,long remaining) {
        if (remaining==30) level.playSound(null,truck.blockPosition(),SoundEvents.PISTON_EXTEND,
                SoundSource.HOSTILE,.6f,.62f);
        var before=truck.position();
        var bounds=truck.getBoundingBox();
        var v=truck.getDeltaMovement();
        truck.setDeltaMovement(v.x,falling,v.z);
        truck.move(MoverType.SELF,truck.getDeltaMovement());
        var moved=truck.position().subtract(before).multiply(1,0,1);
        double drag=truck.isInWaterOrBubble()?.8:truck.onGround()?.93:.99;
        var speed=moved.scale(drag);
        if (speed.horizontalDistanceSqr()<.0004) speed=Vec3.ZERO;
        truck.setDeltaMovement(speed.x,truck.verticalCollision?0:falling,speed.z);

        var next=new HashSet<UUID>();
        double distance=moved.horizontalDistance();
        if (distance>.06) {
            var forward=moved.scale(1/distance);
            for (var target:level.getEntitiesOfClass(LivingEntity.class,bounds.minmax(truck.getBoundingBox()),DayunAmbush::canContact)) {
                if (target.position().subtract(before).dot(forward)<0 || !truck.clearCoastingPath(target)) continue;
                next.add(target.getUUID());
                if (!touching.add(target.getUUID())) continue;
                double impulse=Math.min(1.6,distance)-target.getDeltaMovement().dot(forward);
                if (impulse<=0) continue;
                if (!target.isInvisible()) PhotoDayun.contact(truck,target.position(),PhotoDayun.Contact.BUMP);
                target.push(forward.x*impulse,Math.min(.24,impulse*.22),forward.z*impulse);
                target.hurtMarked=true;
            }
        }
        touching.retainAll(next);
    }

    public void clientTick(DayunTruckEntity truck) {
        if (last==null || !Finger.quiet(truck,5)) {
            previous=angle=truck.getStateTicks()*169.9f;
        } else {
            previous=angle;
            // 0.524 blocks is the radius of the extended front wheel.
            angle+=(float)(Math.min(2,truck.position().subtract(last).horizontalDistance())*180/(.524*Math.PI));
        }
        last=truck.position();
    }

    public float rotation(float partial) { return previous+(angle-previous)*partial; }
}

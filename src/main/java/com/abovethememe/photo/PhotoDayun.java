package com.abovethememe.photo;

import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.core.dayun.DayunPose;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.DayunTruckEntity;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.entity.DayunTruckEntity.*;

/** The truck is a moving prop. Only measured appearance and contacts go on film. */
public final class PhotoDayun {
    static final int TRUCK=10,FLAT=11;
    private static final String RIG="Rig";
    private static final int WIDTH=3;
    static int flat(DayunFlatEntity e) {
        return e.getAttachedFace().get3DDataValue() | (e.isApproaching()?8:0) |
                (e.getBuckTelegraph()>0?16:0) | (e.isTamed()?32:0);
    }
    public enum Contact { CRASH, SLAM, BUMP }
    public static void crash(DayunTruckEntity truck,Entity victim) {
        if (victim.isInvisible() || truck.isInvisible()) return;
        var history=PhotoCues.recording(truck.level());
        if (history!=null) history.props.crash(truck,victim);
    }
    public static void contact(DayunTruckEntity truck,Vec3 point,Contact kind) {
        PhotoCues.object(truck,switch(kind) {
            case CRASH -> "DayunCrash";
            case SLAM -> "DayunSlam";
            case BUMP -> "DayunBump";
        },point);
    }

    static final class Track {
        private Vec3 last;
        private float wheel;
        private int state=-1,arm;
        private boolean suppressed,approaching;
        private long prior=Long.MIN_VALUE;
        private final java.util.Map<Integer,Integer> impacts=new java.util.HashMap<>();
        void crash(DayunTruckEntity truck,Entity victim) {
            Integer lastTick=impacts.put(victim.getId(),truck.tickCount);
            if (lastTick==null || lastTick<truck.tickCount-1)
                contact(truck,victim.position(),Contact.CRASH);
        }
        void sample(Entity e,PhotoProps.Page page,long tick,boolean live) {
            boolean contiguous=prior==tick-1;
            if (e instanceof DayunFlatEntity flat) {
                if (live && flat.isApproaching() && (!contiguous || !approaching))
                    PhotoCues.object(e,"DayunApproach",e.position());
                if (live) { approaching=flat.isApproaching(); prior=tick; }
                return;
            }
            var truck=(DayunTruckEntity)e;
            var pose=DayunPose.live(truck,0);
            boolean quiet=pose.quiet()>0;
            float spin=pose.spin();
            if (quiet) {
                // Server wheelRotation is client-driven during suppression. Measure the actual coast.
                spin=contiguous && last!=null?wheel+(float)(Math.min(2,e.position().subtract(last).horizontalDistance())
                        *180/(.524*Math.PI)):pose.ticks()*169.9f;
            }
            if (page.rig==null) page.rig=new PhotoDayun();
            page.rig.put(page.span,pose,spin);
            // A shutter-only sample must never consume a transition before the end-of-tick recorder.
            if (!live) return;
            if (!contiguous || state!=pose.state() || suppressed!=quiet) {
                String kind=quiet?"DayunCoast":switch(pose.state()) {
                    case STATE_TRUCK_CHARGE -> "DayunCharge";
                    case STATE_MECH_TRANSFORM -> "DayunTransform";
                    case STATE_MECH_CHASE_SMASH -> "DayunChase";
                    case STATE_FOLD_INTO_2D -> "DayunFold";
                    default -> "DayunWarning";
                };
                PhotoCues.object(e,kind,e.position());
            }
            if (pose.smash()>0 && (!contiguous || arm==0)) PhotoCues.object(e,"DayunLift",e.position());
            prior=tick;
            state=pose.state(); arm=(int)pose.smash(); suppressed=quiet;
            wheel=spin; last=e.position();
        }
    }

    // Twelve bytes per truck tick. Wheels and walking legs never drive the rig simultaneously.
    private int[] data=new int[WIDTH];
    void put(int tick,DayunPose p,float spin) {
        int i=tick*WIDTH;
        if (data.length<=i) data=Arrays.copyOf(data,Math.min(PhotoProps.LENGTH*WIDTH,Math.max(i+WIDTH,data.length*2)));
        data[i]=p.state() | Mth.clamp((int)p.ticks(),0,65535)<<3 | p.quiet()<<19 | (int)p.smash()<<23;
        data[i+1]=Mth.clamp(Math.round(p.reach()*1024),0,4095) | (Math.round(p.rise()*1024)&4095)<<12
                | Mth.clamp(Math.round(p.phase()*255),0,255)<<24;
        float turns=p.state()==STATE_TRUCK_CHARGE?spin/360:p.step()/Mth.TWO_PI;
        data[i+2]=(Math.round(turns*65536)&65535) | Mth.clamp(Math.round(p.weight()*255),0,255)<<16;
    }
    void write(CompoundTag row,int from,int until) {
        row.putIntArray(RIG,Arrays.copyOfRange(data,from*WIDTH,(until+1)*WIDTH));
    }
    static PhotoDayun read(CompoundTag row,int span) {
        var a=row.getIntArray(RIG);
        if (a.length!=(span+1)*WIDTH) return null;
        for (int i=0;i<a.length;i+=WIDTH)
            if ((a[i]&7)>STATE_FOLD_INTO_2D || a[i]>>>23>DayunMotion.END || (a[i]>>19&15)>13) return null;
        var rig=new PhotoDayun();
        rig.data=a;
        return rig;
    }

    static DayunPose pose(CompoundTag row,int tick,CompoundTag next,float u,float age) {
        int[] a=row.getIntArray(RIG);
        int i=tick*WIDTH;
        if (i<0 || i+WIDTH>a.length) return null;
        int[] b=next==null?a:next.getIntArray(RIG);
        int j=next==null?i+WIDTH:0;
        if (j+WIDTH>b.length) { b=a; j=i; u=0; }
        int state=a[i]&7,quiet=a[i]>>19&15;
        int ticks=a[i]>>3&65535,smash=a[i]>>>23;
        boolean same=state==(b[j]&7);
        float ticksAt=same?Mth.lerp(u,ticks,b[j]>>3&65535):ticks+u;
        float arm=smash==0?0:Mth.lerp(u,smash,b[j]>>>23==0?smash:b[j]>>>23);
        int r=a[i+1],s=b[j+1],x=a[i+2],y=b[j+2];
        float phase=Mth.lerp(u,r>>>24,s>>>24)/255;
        float cycle=((x&65535)+(same?u*(short)(y-x):0))/65536;
        float weight=Mth.lerp(u,x>>16&255,y>>16&255)/255;
        boolean drive=state==STATE_TRUCK_CHARGE;
        return new DayunPose(state,ticksAt,quiet==0?age:ticksAt,quiet,phase,drive?0:cycle*Mth.TWO_PI,
                weight,drive?cycle*360:0,arm,(r&4095)/1024f,(r<<8>>20)/1024f);
    }
}

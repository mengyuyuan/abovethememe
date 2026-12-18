package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.DragonKind.*;

/** A pose is evaluated in model units. The same rig supplies the live mesh and the offline turnarounds. */
public final class DragonRig {
    private DragonRig() {}

    public enum Stance { COILED, TOWING, SEATED }

    public record Pose(double time, double effort, double spread, double ignite,
                       double glance, Stance stance, boolean fine) {
        public static Pose portrait(DragonKind kind) {
            return new Pose(0, switch (kind) {
                case BICEPS, TRICEPS -> 1;
                case DELTOID, FOREARMS -> .6;
                default -> 0;
            },1,1,0,Stance.COILED,true);
        }
    }

    /** The travelling form pitches at the hips. The skull and tail have independent horizons. */
    record Gallop(double phase,double pitch,double bank,double turn,double speed,double roar,double lift) {
        double stroke(int side) { return Math.sin(phase+side*1.35); }
    }

    public record Anchors(Vector3f left, Vector3f right, Vector3f buckle, Vector3f mouth) {
        Vector3f palm(int side) { return side>0 ? left : right; }
    }

    public static Anchors draw(Cuboids base, DragonKind k, Pose pose) {
        return draw(base,k,pose,false);
    }

    static Anchors draw(Cuboids base, DragonKind k, Pose pose, boolean distant) {
        return draw(base,k,pose,distant,null);
    }

    static Anchors draw(Cuboids base, DragonKind k, Pose pose, boolean distant, Gallop run) {
        double f=pose.effort, t=pose.time;
        boolean seated=pose.stance==Stance.SEATED;
        if(run!=null) DragonTail.flight(base,k,run,pose.fine,distant);
        else if (!seated) DragonTail.draw(base,k,t,pose.stance==Stance.TOWING,pose.fine,distant);
        double twist=run!=null?(k==OBLIQUES?21:8)*Math.sin(run.phase-.35)*(.32+.68*run.speed):k==OBLIQUES?54*f:0;
        double rise=k==QUADS?4*ease(f,.64,.99)-4*f*(1-ease(f,.58,.94)):0;
        Cuboids body=base.at("trunk",0,11,0).yaw(-twist*.29)
                .pitch(run!=null?run.pitch:seated?11-18*f:k==QUADS?4:1.18*Math.sin(t*.17));
        double shoulderY=(k==QUADS?20:25)+rise;
        double shoulderZ=k==QUADS?2.3:0;
        double dip=switch(k) {
            case DELTOID -> -7-f*2.72;
            case TRAPS -> -4.2-f*1.86;
            case QUADS -> 4;
            case PECTORAL -> 1+f*1.66;
            default -> 0;
        };
        double neckHeight=12.64+dip+.36*Math.sin(t*.14);
        double thrust=switch(k) {
            case DELTOID -> 6.43+1.88*f;
            case TRAPS -> 4.42;
            case OBLIQUES -> -1.27;
            case PECTORAL -> 1.38-f;
            default -> 1.72;
        };
        if(run!=null) {
            // Extend the neck out of the shoulders on the downstroke and carry the snout high.
            neckHeight+=1.8+2.2*run.speed+1.4*run.roar;
            thrust-=Math.sin(Math.toRadians(run.pitch))*(k==DELTOID?5.8:3.1);
        }
        int rows=distant?4:8;
        for(int i=0;i<rows;i++) {
            double q=(double)i/(rows-1), depth=Math.sin(q*5.14)*2.32+shoulderZ*q;
            double curve=(k==KING?0:k==OBLIQUES?1.52:k==QUADS?0:.52)*Math.sin(q*5.65);
            if(run!=null) {
                double arc=Math.sin(q*Math.PI);
                curve+=arc*1.74*Math.sin(run.phase-1.3+q*2.4);
                depth+=arc*1.94*Math.cos(run.phase+q*2.1);
            }
            double swell=k==OBLIQUES?0:k==QUADS?.38:k==TRAPS?1.27:1;
            double w=8.65+4.18*Math.pow(q,1.7)*swell+1.21*ease(q,.31,.69);
            Cuboids row=body.at("abdomen",curve,q*shoulderY,depth).yaw(twist*q*q);
            row.box(0,0,0,w,distant?9.13:4.72,7.96+q,k.scale,SCALE);
            if(distant) {
                row.box(0,0,4.47,5.33,8.87,1.73,BONE,PLATE);
                continue;
            }
            row.at(0,0,4+q*.49).pitch(-8).box(0,0,.18,5.33,4.24,1.71,
                    mix(BONE,0xf0cba5,(i&1)*.26),PLATE);
            if(i>1 && k!=KING && k!=OBLIQUES && k!=QUADS) {
                for (int s=-1;s<=1;s+=2) {
                    row.at(s*(w*.5-.16),-.46,.23).roll(-s*21)
                            .box(0,0,0,1.63,3.31,7.49,mix(k.scale,k.shadow,(i%2)*.14),PLATE);
                }
            }
            if(k!=KING) row.at(0,.04,-4.21-q*.51).pitch(14).box(0,0,0,
                    3.7,3.73,1.79,k==BICEPS?k.mane:k.scale,i%3==0?GLYPH:PLATE);
        }
        Cuboids chest=body.at("chest",0,shoulderY,shoulderZ-1.69).yaw(twist);
        if(distant) {
            chest.scale(0,neckHeight*.5,thrust*.5-1.1,7.4,neckHeight+1.2,7.1,k.scale);
            chest.box(0,neckHeight*.5,thrust*.5+2.7,4.47,neckHeight,1.39,BONE,PLATE);
        } else for (int i=0;i<5;i++) {
            double q=(i+.48)/5;
            double bow=Math.sin(q*Math.PI)*(k==OBLIQUES?3.8:k==QUADS?3:1.55);
            Cuboids vertebra=chest.at("neck",0,neckHeight*q,thrust*q-bow);
            double w=8-q*1.82;
            vertebra.scale(0,0,0,w,neckHeight/5+1.49,w,k.scale);
            vertebra.box(0,0,w*.5,4.44,neckHeight/5+.67,1.38,BONE,PLATE);
            if(k!=KING) vertebra.at(0,.1,-w*.51).pitch(27)
                    .box(0,0,-1.27,2.51,2.24,4.71,k.mane,HAIR);
        }
        Cuboids skull=chest.at("skull",0,neckHeight,thrust);
        if(run!=null) {
            skull.yaw(-twist*.79-14*run.turn+6.1*Math.sin(run.phase+.8))
                    .pitch(-run.pitch-6-12*run.roar-11*run.lift+4.6*Math.cos(run.phase+.74))
                    .roll(-run.bank*.64+3*Math.sin(run.phase)).size(k==KING?1.4:1.23);
        } else skull.yaw(switch(k){
            case BICEPS -> -34*f;
            case OBLIQUES -> -twist*.76;
            case KING -> 111*pose.glance;
            default -> 2.42*Math.sin(t*.07);
        }).pitch(switch(k) {
            case PECTORAL -> -3-34*f;
            case DELTOID -> 8+9*f;
            case BICEPS -> 8*f;
            case TRICEPS -> 9;
            default -> 1.83*Math.sin(t*.11);
        });
        if(distant) DragonHead.silhouette(skull,k,f);
        else DragonHead.draw(skull,k,t,f,pose.fine,run);
        for (int s=-1;s<=1;s+=2) {
            switch(k) {
                case KING -> lats(chest,s,pose.spread,f);
                case TRAPS -> shrug(chest,s,f);
                case PECTORAL -> furnace(chest,s,f);
                case OBLIQUES -> flank(body,s,twist,f);
                case QUADS -> {
                    Cuboids hips=run==null?base:body.at(0,0,0)
                            .pitch(-run.pitch*.33+run.stroke(s)*(4+23*run.speed)).at(0,-11,0);
                    DragonTail.legs(hips,s,run==null?f:.47+.45*run.stroke(s),pose.fine);
                }
                default -> {
                    chest.at(s*5.22,-2.33,.06).roll(s*18)
                            .scale(0,0,0,5.46,8.77,8.38,k.scale);
                    if(k==FOREARMS) chest.at(s*5.28,-4,3.69).roll(-s*25)
                            .box(0,0,0,1.24,7.85,.46,k.mane,HAIR);
                }
            }
        }
        Vector3f buckle=body.point(0,10,6.43);
        switch(k) {
            case DELTOID, PECTORAL -> {
                Cuboids belt=body.at("girdle",0,10,.92);
                girdle(belt,15,11,false);
                buckle=belt.point(0,0,6.4);
            }
            case QUADS -> {
                Cuboids collar=chest.at("collar",0,4,-1.44);
                girdle(collar,10.5,10.6,false);
                buckle=collar.point(0,0,5.9);
            }
            case TRAPS -> {
                Cuboids yoke=chest.at("yoke",0,.34+f*3.2,0);
                girdle(yoke,32,13,true);
                buckle=yoke.point(0,0,7.48);
            }
            default -> {}
        }
        if(k==PECTORAL) {
            for(int i=0;i<6;i++) {
                double heat=ease(pose.ignite*6.7,i,i+1);
                chest.light(0,-11+i*2.89,8.06+f*1.48,1.22,3.02,1.12,
                        mix(0xbb4d16,0xffff9c,heat));
            }
        }
        if(k==KING) goldenSpine(body,pose.ignite);
        Vector3f left=DragonArms.draw(chest,k,1,f,pose.spread,t,pose.fine,seated,distant,run);
        Vector3f right=DragonArms.draw(chest,k,-1,k==BICEPS&&pose.stance==Stance.TOWING?.55*f:f,
                pose.spread,t,pose.fine,seated,distant,run);
        return new Anchors(left,right,buckle,skull.point(0,-3,10.9));
    }

    private static void lats(Cuboids p,int s,double spread,double effort) {
        for(int i=0;i<4;i++) {
            double w=(11.25-2.32*i)*(1+.23*spread-.085*effort);
            Cuboids tier=p.at("lat",s*.52,1.07-3.54*i,-.98).roll(s*(8+2.5*spread-5*effort));
            tier.box(s*w*.5,0,0,w,4.36,10.5-.32*i,i%2==0?0x423f54:0x353346,SCALE);
            tier.box(s*w*.54,-.21,-5.14+.16*i,w*.88,3.14,1.4,0x494457,PLATE);
            for(int face=-1;face<=1;face+=2) {
                double z=face*(face>0?5.28:5.89)-face*.16*i;
                tier.box(s*w*.67,.66,z,w*.57,.69,.21,COPPER,METAL);
                tier.box(s*w*.38,.03,z,.64,1.77,.24,GOLD,METAL);
                tier.box(s*w*.29,-.62,z,w*.23,.69,.22,0xd99538,METAL);
            }
        }
    }

    private static void goldenSpine(Cuboids body,double ignite) {
        for(int i=0;i<13;i++) {
            double y=.17+i*2.64;
            double z=-4.72+Math.sin(y/25*5.14)*2.32-2.21*ease(y,10,25);
            double light=ease(ignite*14.7,i,i+1.55);
            Cuboids joint=body.at("golden_spine",0,y,z);
            joint.box(0,0,0,.87,3.11,1.16,COPPER,METAL);
            joint.box(0,0,-.46,1.92,1.55,1.45,mix(COPPER,GOLD,light),METAL);
            if(light>0) joint.light(0,0,-1.25,1.32,.96,.15,mix(0xda943a,0xfff788,light));
        }
    }

    private static void shrug(Cuboids shoulders,int s,double f) {
        for(int i=0;i<4;i++) {
            double w=14.78-2.83*i;
            Cuboids step=shoulders.at("trapezius",0,1.92+i*2.49+f*(3.34-.36*i),0)
                    .roll(-s*(7+1.47*i));
            step.scale(s*w*.54,0,0,w+1.05,4.21,11.62-i*.83, mix(0x753692,0xaf55c1,i*.22));
        }
        shoulders.at("trapezius",s*6.68,-4.87,.24).roll(-s*27)
                .scale(0,0,0,6,13,8.91,0x552266);
    }

    private static void furnace(Cuboids chest,int s,double f) {
        Cuboids plate=chest.at("furnace",s*.61,.12,.64+f*1.47).yaw(s*(3+8*f));
        plate.box(s*7.18,0,1.08,14.27,7.76,12.58,0xde401b,SCALE);
        plate.box(s*6.02,-5.47,.23,11.99,4.52,11.69,0xba331a,SCALE);
        plate.box(s*4.68,-8.88,.25,9.02,3.71,9.96,0x9a2617,SCALE);
        plate.box(s*7.05,3.85,1,14.11,.78,12.69,0xffa337,METAL);
        plate.box(s*7.15,.39,7.36,13.66,4.02,.37,0xff9434,INLAY);
    }

    private static void flank(Cuboids body,int s,double twist,double f) {
        for(int i=0;i<4;i++) {
            Cuboids scale=body.at("serratus",0,9.04+i*(3.84-s*.64*f),.06).yaw(twist*(.2+.26*i));
            scale.at(s*4.88,0,.14).roll(s*(24+8*f))
                    .box(0,0,0,6.04,2.39,9.48,i%2==0?0x2d9196:0x379fa3,SCALE);
            scale.at(s*5.42,.66,4.89).roll(s*(24+8*f))
                    .box(0,0,0,5.66,.79,.34,0x95ded2,PLATE);
        }
    }

    private static void girdle(Cuboids p,double width,double depth,boolean jade) {
        int base=jade?ENAMEL:COPPER;
        p.box(0,0,0,width,3.72,depth,base,BRONZE);
        for(int s=-1;s<=1;s+=2) {
            p.box(0,s*1.78,0,width+.31,.57,depth+.32,GOLD,METAL);
            p.box(0,0,s*depth*.5,width-.24,2.91,.22,GOLD,INLAY);
            p.box(s*width*.5,0,0,.21,2.79,depth-.23,GOLD,INLAY);
        }
        p.box(0,0,depth*.5+.36,4.92,4.93,.92,GOLD,METAL);
        p.box(0,0,depth*.5+.91,4.21,4.17,.21,base,GLYPH);
    }
}

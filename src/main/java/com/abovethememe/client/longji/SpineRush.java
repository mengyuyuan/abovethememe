package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.core.longji.SpineForm.*;

/** Two apparitions share exactly the same sweep and impact. +Z lies along the sight line. */
final class SpineRush {
    private SpineRush() {}

    static void draw(Cuboids root,double t,double horizontal,double vertical,
                     boolean frog,SpineScene.Detail detail) {
        double length=Math.hypot(horizontal,vertical);
        double pitch=length>.001?-Math.toDegrees(Math.atan2(vertical,horizontal)):0;
        Cuboids track=root.at("rush",0,0,0).pitch(pitch);
        double travel=travel(t);
        double z=length*travel;
        double charge=ease(t,0,RELEASE);
        double recoil=ease(t,IMPACT,IMPACT+8);
        double show=1-ease(t,RELEASE-2,RELEASE+2);
        // Materialise over one shoulder so the caster can still see the target.
        double offset=(1.86-.33*charge)*show;
        double arc=Math.sin(Math.PI*travel)*Math.min(length*.08,frog?.91:.36);
        double y=(.14+.29*charge)*show+arc+.24*recoil;
        Cuboids head=track.at(frog?"frog":"dragon",offset,y,z+show*2.21);
        if(frog) frog(head,t,charge,travel,recoil,show);
        else dragon(track,head,offset,y,z+show*2.21,t,charge,recoil,show,detail);
        if(detail!=SpineScene.Detail.FAR) {
            SpineScene.sparks(head,t,1.25,2,17,frog?0x93ffb3:0xffcd60,charge*(1-recoil));
        }
        if(t>IMPACT) {
            Cuboids hit=track.at("impact",0,0,length).pitch(90);
            SpineScene.pulse(hit,(t-IMPACT)/13,3.54,frog?0x9bffc2:0xffe478,detail);
        }
    }

    private static void dragon(Cuboids track,Cuboids head,double offset,double y,double z,double t,
                               double charge,double recoil,double show,SpineScene.Detail detail) {
        double strength=.76+.24*charge-.32*recoil;
        Cuboids crown=head.at("crown",0,0,0).yaw(-62*show).pitch(-13*charge+16*recoil)
                .size(.154*strength);
        DragonHead.draw(crown,DragonKind.KING,t,charge,detail==SpineScene.Detail.CLOSE);
        Vector3f a=headPoint(offset,y,z);
        int count=detail==SpineScene.Detail.FAR?10:23;
        double wave=t*.33;
        for(int i=1;i<=count;i++) {
            double q=(double)i/count;
            double sway=Math.sin(9*q-wave)*Math.sin(q*Math.PI);
            double neck=show*ease(q,0,.31);
            Vector3f b=headPoint(offset+1.1*sway+neck*.83,
                    y+.65*Math.sin(8*q-wave-1.8)*Math.sin(q*Math.PI)+neck*.34,
                    z-q*(9.4-4.28*show));
            Cuboids scale=track.span("rush_scale",a,b);
            double w=(1.12-.84*Math.pow(q,1.48))*strength;
            double l=a.distance(b)+.37*w;
            scale.box(0,0,0,w,w*.88,l,mix(0x614033,0xffb83d,.31+.2*(i%2)),SCALE);
            scale.box(0,-w*.37,0,w*.95,w*.32,l,IVORY,PLATE);
            scale.at(0,w*.52,0).pitch(-27).box(0,0,0,w*.31,w*.49,l,GOLD,METAL);
            for(int s=-1;s<=1;s+=2) {
                scale.light(s*.51*w,.11*w,0,.068*w,.132*w,l,0xffe479);
                if(i==count/4 || i==count*2/3) {
                    Cuboids limb=scale.at("rush_claw",s*w*.4,0,0).roll(54*s)
                            .pitch(34+19*Math.sin(wave+i));
                    limb.box(0,-.43,0,.39,.99,.41,0xbc7739,SCALE);
                    limb=limb.at(0,-.92,0).roll(-40*s).pitch(-82);
                    limb.box(0,-.37,0,.34,.93,.34,GOLD,PLATE);
                    for(int j=-1;j<=1;j++) limb.at(j*.19,-.81,0).roll(13*j)
                            .box(0,-.16,0,.13,.43,.17,IVORY,PLATE);
                }
            }
            a=b;
        }
    }

    private static Vector3f headPoint(double x,double y,double z) {
        return new Vector3f((float)x,(float)y,(float)z);
    }

    private static void frog(Cuboids head,double t,double charge,double travel,double recoil,double show) {
        int cream=0xffefc9, green=0x7ec48f, tea=0x376f5e, pupil=0x291f2d;
        double crouch=ease(t,5,RELEASE)*(1-ease(t,RELEASE,RELEASE+2));
        double leap=Math.sin(Math.PI*travel);
        Cuboids p=head.at("milk",0,-.24*crouch,0)
                .yaw(-123*show+21*recoil).pitch(-16*leap+12*recoil)
                .size(.115*(.79+.21*charge-.16*recoil));
        p.scale(0,0,0,14.1,6.2,11,green);
        p.box(0,-1.84,.8,13.16,4.41,10.74,cream,PLATE);
        p.box(0,-.21,4.87,14.6,1.8,3.1,cream,PLATE);
        p.box(0,.35,6.46,9,.49,.2,pupil,PLATE);
        Cuboids throat=p.at("throat",0,-1.83,5.52);
        double inflate=1.1*Math.sin(Math.PI*ease(t,2,IMPACT));
        throat.box(0,0,0,6.81+2*inflate,2.65+inflate,2.07+inflate,0xfff6df,PLATE);
        for(int s=-1;s<=1;s+=2) {
            Cuboids eye=p.at("eye",s*4.21,3.55,2.73);
            eye.scale(0,0,0,5.23,5.28,5.86,green);
            eye.box(0,.03,2.78,4.15,4.27,.82,cream,PLATE);
            eye.box(-s*.43,.28,3.28,2.48,2.93-.84*crouch,.41,pupil,PLATE);
            eye.light(-s*.87,.95,3.52,.85,.87,.23,0xffffdc);
            eye.box(.86*s,2.25,-1.84,1.34,4.31,1.38,GOLD,METAL);
            eye.box(1.89*s,3.63,-1.84,2.77,1.13,1.38,GOLD,METAL);
            eye.box(2.76*s,4.54,-1.84,1.12,2.73,1.22,GOLD,METAL);
            p.box(s*5.38,.17,6.57,1.72,.82,.24,0xf4957f,PLATE);
            p.box(s*1.21,2.31,5.51,.59,.51,.22,tea,PLATE);
            p.box(s*7.2,-.61,6.52,3.94,.31,.32,GOLD,METAL);
            p.box(s*9.07,-.04,6.52,.29,1.55,.33,GOLD,METAL);
            Cuboids thigh=p.at("frog_thigh",s*6.23,-1.4,-2.67).pitch(14-79*leap);
            thigh.box(s*1.41,.36,0,4.86,5.59,7.79,green,SCALE);
            thigh.box(s*1.68,-2.43,-.13,4.34,2.64,7.77,tea,PLATE);
            Cuboids front=p.at("frog_paw",s*5,-2,3.46).pitch(-2-84*leap+26*crouch);
            front.scale(0,-1.22,0,2.45,3.63,2.91,green);
            for(int i=-1;i<=1;i++) {
                thigh.box(1.7*s+i*1.53,-3.64,2.34,1.34,1.35,4.81,cream,PLATE);
                front.box(1.14*i,-3.27,1.29,.96,1.07,3.36,cream,PLATE);
            }
        }
        p.box(0,3.09,-1.46,3.54,.18,3.57,GOLD,GLYPH);
    }
}

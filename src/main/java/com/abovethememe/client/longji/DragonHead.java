package com.abovethememe.client.longji;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.DragonKind.*;

/** Separate lower jaw, ruff, stepped whiskers and forked antlers. */
final class DragonHead {
    private DragonHead() {}

    /** At long range keep the eye, antler fork and crest profile in real 3D. */
    static void silhouette(Cuboids p,DragonKind k,double effort) {
        p.scale(0,0,0,9,7.4,9,k.scale);
        p.scale(0,-1.34,7.47,5.81,2.78,8,k.scale);
        p.at(0,-2.68,2.31).pitch(k==PECTORAL?13+21*effort:5+5*effort)
                .box(0,-.76,4.23,5.1,1.67,8.44,BONE,PLATE);
        p.box(0,1.37,-6.32,7.4,6.41,9,k.mane,HAIR);
        double w=k==PECTORAL?7.2:4.14;
        double h=k==PECTORAL?2.23:3.6;
        for(int s=-1;s<=1;s+=2) {
            p.at(3*s,.83,4.39).roll(19*s).light(0,0,0,2.76,1.38,.38,k.fire);
            Cuboids horn=p.at(2.84*s,3,-1).yaw(37*s);
            horn.box(0,h*.5,0,2,h+1.27,2,k.horn,METAL);
            horn.box(s*w*.5,h,0,w+1.71,1.72,1.84,k.horn,METAL);
            horn.box(s*w,h*1.62,0,1.68,h*1.34+1.18,1.88,k.horn,METAL);
            horn.box(s*(w+1.64),h*2.09,0,4.23,1.65,1.57,k.horn,METAL);
            for(int j=-1;j<=1;j++) p.at(s*3.41,1.17+j*2.63,-2.44)
                    .yaw(-s*33).pitch(j*21).box(0,0,-5,3.96,3.57,k==PECTORAL?17.55:12.64,k.mane,HAIR);
            p.box(s*6.12,-1.94,8.51,7.63,.61,.62,IVORY,PLATE);
        }
    }

    static void draw(Cuboids head, DragonKind k, double time, double effort, boolean fine) {
        draw(head,k,time,effort,fine,null);
    }

    static void draw(Cuboids head,DragonKind k,double time,double effort,boolean fine,DragonRig.Gallop run) {
        int mane=k.mane, top=mix(k.scale,k.trim,k==KING?.04:.26);
        int dark=k.shadow, eye=k==TRICEPS ? 0xffba40 : k.fire;
        double open=k==PECTORAL ? 12+24*effort : 5+7*effort+1.3*Math.sin(time*.23);
        if(run!=null) open+=run.roar()*(k==KING?31:14);
        // Flat crown, narrow nasal bridge and a squared nose.
        head.scale(0,0,0,8.7,6.8,8.35,k.scale);
        head.scale(0,2.28,-.42,7.5,3.2,7.6,top);
        head.scale(0,1.36,3.78,2.5,3.5,3.4,top);
        head.scale(0,-1.24,6.65,5.5,2.42,7.12,k.scale);
        head.at(0,-.06,4).pitch(10).box(0,0,2.6,2.4,1.2,5.6,top,PLATE);
        head.box(0,-1.35,10.2,5.95,2.62,2.1,top,PLATE);
        head.box(0,-2.55,6.3,5.3,.5,8.6,0x491522,PLATE);
        head.box(0,-2.92,3.3,5.1,1.6,2.5,0x3f1827,PLATE);
        Cuboids jaw=head.at("jaw",0,-2.68,2.27).pitch(open);
        jaw.box(0,-.74,4.23,4.98,1.25,8.5,BONE,PLATE);
        jaw.box(0,-.1,3.84,4.4,.36,7.59,0x9b3442,PLATE);
        jaw.box(0,-1.52,5.56,4.1,.65,5.26,k.scale,PLATE);
        jaw.at(0,-1.65,7).pitch(16).box(0,-1.92,0,1.74,4.22,1.5,IVORY,HAIR);
        for (int s=-1;s<=1;s+=2) {
            String side=s<0?"R":"L";
            head.box(s*1.83,-1.2,11.25,1.14,1,.2,0x291e2a,PLATE);
            head.box(s*2.19,-3.18,9.99,.75,1.78,.79,IVORY,PLATE);
            jaw.box(s*1.88,.37,7.4,.62,1.24,.64,IVORY,PLATE);
            jaw.at(s*1.53,-1.82,6.81).pitch(23).roll(9*s).box(0,-1.1,0,1.13,2.61,1.4,BONE,HAIR);
            if (fine) for(int i=0;i<3;i++) {
                head.box(s*2.35,-2.85,5.07+i*1.31,.52,.88,.81,BONE,PLATE);
            }
            // Each eye wraps over the corner so it can be read in dead profile and head-on.
            Cuboids socket=head.at(s*2.75,.7,4.22).roll(19*s);
            socket.box(0,0,0,3.1,1.9,.52,0x221624,PLATE);
            socket.light(0,.04,.32,2.18,1.05,.26,eye);
            socket.light(-s*.24,.08,.5,.57,.96,.13,0xfffdd3);
            head.box(s*4.35,.78,2.77,.29,1.71,2.46,0x221624,PLATE);
            head.light(s*4.53,.83,2.85,.26,.97,1.85,eye);
            head.at(s*3.1,2.21,3.94).roll(29*s).yaw(-14*s)
                    .scale(0,0,0,4.95,1.68,2.41,k==BICEPS?mane:top);
            head.at(s*4.17,2.82,2.88).pitch(15).yaw(-23*s)
                    .box(0,0,-2.25,1.62,1.36,5.8,top,HAIR);
            head.at(s*4.15,-1.29,1.8).pitch(18).yaw(-25*s)
                    .box(0,0,-1.63,1.92,1.79,5.6,k==FOREARMS?0xc5b5a8:top,HAIR);
            horn(head.at("antler_"+side,s*2.84,3.21,-1.05),k,s);
            if(run!=null) {
                // Paired feelers arc out from the nose, then stream behind the jaw.
                var thread=head.at("whisker_"+side,s*2.6,-1.48,8.93);
                var last=new org.joml.Vector3f();
                int n=fine?10:6;
                for(int j=1;j<=n;j++) {
                    double q=j/(double)n, phi=run.phase()*1.45-5*q+s*.5;
                    var next=new org.joml.Vector3f(
                            (float)(s*(11*Math.sin(q*1.77)+q*2.5*Math.sin(phi))),
                            (float)(-2.3*Math.sin(q*4.1)+q*3.5*Math.cos(phi)),
                            (float)(-q*q*(11+13*run.speed())));
                    thread.bar(last,next,.46-.29*q,q>.62?k.fire:IVORY,q>.62?LIGHT:PLATE);
                    last=next;
                }
                continue;
            }
            // Stiff sections flutter about the whisker root, preserving right angles.
            Cuboids whisker=head.at("whisker_"+side,s*2.6,-1.48,8.93)
                    .yaw(s*(22+3*Math.cos(.15*time))).roll(s*(2.7*Math.sin(.18*time)-4));
            double length=k==OBLIQUES?10.6:k==PECTORAL?6.2:8;
            double w=.42, step=k==FOREARMS?1.9:1.22;
            whisker.box(s*2,0,0,4.36,w,w,IVORY,PLATE);
            whisker.box(s*3.99,-step*.5,0,w,step+.26,w,IVORY,PLATE);
            whisker.box(s*(length+4)*.5,-step,0,length-3.74,w,w,IVORY,PLATE);
            whisker.box(s*length,.17,0,w,2*step+.48,w,IVORY,PLATE);
            if (k!=DELTOID) whisker.box(s*(length-.67),step+.18,0,1.66,w,w,IVORY,PLATE);
            if (fine && (k==KING || k==TRAPS || k==FOREARMS))
                whisker.box(s*(length-1.35),step-.26,0,w,1,w,IVORY,PLATE);
        }
        // Locks overlap like roof tiles. Larger fiery ruff, compact deltoid crest.
        double sweep=(k==PECTORAL?1.41:k==DELTOID?.82:k==QUADS?1.15:1.08);
        for (int i=0;i<5;i++) {
            int light=mix(mane,k==KING?0x665e73:k==FOREARMS?0xd6ea1d:0xffedc8,.16+.045*i);
            int color=k==PECTORAL?mix(mane,0xff741e,i*.135):mane;
            for(int s=-1;s<=1;s+=2) {
                Cuboids lock=head.at("ruff",s*3.44,2.53-1.53*i,-2.6)
                        .yaw(-s*(27+6*Math.sin(i*1.1)+5*Math.sin(time*.15-.45*i)))
                        .pitch(22-12*i+3*Math.cos(time*.14-i*.44));
                double len=(8.7+(i%2)*2.35)*sweep;
                if(run!=null) {
                    lock.pitch(8*run.speed()+10*Math.cos(run.phase()*1.86-i*.76+s*.61))
                            .yaw(s*(8*run.speed()+5*Math.sin(run.phase()+i)));
                    len*=1.12+.21*run.speed();
                }
                if(fine) {
                    Cuboids inner=head.at("ruff",s*2.44,1.91-1.57*i,-3.18)
                            .yaw(-s*16).pitch(19-12*i);
                    inner.box(0,0,-len*.48,3.41,2.61,len*1.06,
                            mix(mane,k.shadow,.25),HAIR);
                }
                lock.box(0,0,-len*.44,2.99,2.74,len,color,HAIR);
                if(fine) lock.at(0,0,-len*.83).pitch(13-5*i)
                        .box(0,0,-len*.24,1.98,1.96,len*.54,light,HAIR);
            }
            Cuboids crest=head.at("crest",0,3.16-i*1.54,-3.31)
                    .pitch(18-i*14+4*Math.sin(.14*time-.48*i));
            crest.box(0,0,-4*sweep,3.43,2.3,10*sweep,color,HAIR);
            if (fine) crest.box(0,0,-9.45*sweep,1.82,1.39,4*sweep,light,HAIR);
        }
        head.at(0,3.61,1.6).pitch(25).box(0,0,-3.11,1.74,1.58,7.9,k==FOREARMS?dark:mane,HAIR);
    }

    private static void horn(Cuboids root, DragonKind k, int s) {
        int tint=k.horn;
        double reach=k==PECTORAL?1.77:k==KING?1.31:k==TRICEPS?.87:1;
        double rise=k==PECTORAL?.51:k==DELTOID?1.18:k==TRAPS?.85:1;
        Cuboids p=root.yaw(37*s).roll(s*(k==TRICEPS?-15:0));
        double x=4.02*reach, y=3.21*rise;
        p.box(0,y*.5,0,1.89,y+1.31,1.94,tint,METAL);
        p.box(s*x*.5,y,0,x+1.58,1.56,1.68,tint,METAL);
        p.box(s*x,y*1.56,0,1.52,y*1.19+.95,1.6,tint,METAL);
        p.box(s*(x+1.56*reach),y*2.07,0,3.2*reach+1.3,1.41,1.45,tint,METAL);
        p.box(s*(x+3.14*reach),y*2.07+1.22,0,1.27,3.51,1.38,tint,METAL);
        if(k!=TRAPS) {
            p.at(s*x,y,0).yaw(-s*49).box(s*1.54,0,0,4.2,1.24,1.31,tint,METAL);
            p.at(s*x,y,0).yaw(-s*49).box(s*3.02,1.02,0,1.3,3.27,1.31,tint,METAL);
            if(k==KING || k==FOREARMS || k==QUADS)
                p.box(s*x,y*2.07+1.3,0,1.27,3.72,1.38,tint,METAL);
        }
    }
}

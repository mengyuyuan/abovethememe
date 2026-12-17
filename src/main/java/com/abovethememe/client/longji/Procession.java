package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.DragonKind.*;
import static com.abovethememe.client.longji.DragonRig.Stance.*;
import static com.abovethememe.client.longji.SpineScene.Detail;
import static com.abovethememe.core.longji.SpineForm.*;

/** Eight haulers. The one inside the coffin is doing a seated cable row. */
final class Procession {
    private Procession() {}
    private static final DragonKind[] HAULERS={DELTOID, BICEPS, OBLIQUES, TRAPS, PECTORAL, QUADS, TRICEPS, FOREARMS};
    private static final String[] CHAINS={"chain_1","chain_2","chain_3","chain_4","chain_5","chain_6","chain_7","chain_8"};
    private static final int JADE=0x347373, DARK=0x193942, EDGE=0xc58540;

    static void draw(Cuboids root,double t,Detail detail) {
        boolean near=detail==Detail.CLOSE;
        double descent=1-ease(t,0,ARRIVE);
        double land=Math.sin(Math.PI*ease(t,ARRIVE-4,ARRIVE+5));
        double lift=ease(t,OPEN,OPEN+6), open=ease(t,OPEN+3,RISE+6);
        double rise=ease(t,RISE-2,RISE+18);
        double wake=ease(t,RISE+4,GRASP);
        double spread=ease(t,RISE+7,GRASP-3);
        double grip=ease(t,GRASP-9,GRASP);
        double pull=ease(t,PULL-1,SLAM-1);
        double recoil=Math.sin(Math.PI*ease(t,SLAM-2,SLAM+8));
        double release=ease(t,SLAM+9,NINE.duration);
        double tension=ease(t,GRASP-4,PULL+2)*(1-ease(t,SLAM,SLAM+10));
        double row=pull-.13*recoil-.22*release;
        double y=descent*6.2+.28-.19*land+.09*Math.sin(.14*t)-.15*recoil;
        Cuboids tomb=root.at("coffin",0,y,descent*6);
        coffin(tomb,lift,open,wake,near);
        DragonRig.Anchors king=null;
        if(rise>.002) {
            double size=.110*(.10+.90*rise);
            // Keep the emerging spine seated below the rim, even at full extension.
            Cuboids seat=tomb.at("king",0,.98-.52*rise-.17*row,-.06);
            for(int i=0;i<6;i++) {
                double u=i/5.0;
                tomb.at("coil_in_coffin",.54*u*u,.57+u*.104,-.18+u*.84)
                        .yaw(82*u).box(0,0,0,1.02*rise,.69,.87,KING.scale,SCALE);
            }
            king=DragonRig.draw(seat.size(size),KING,new DragonRig.Pose(t,row,spread,wake,
                    ease(t,SLAM+1,SLAM+17),SEATED,detail!=Detail.FAR));
        }
        for(int i=0;i<HAULERS.length;i++) {
            int side=i<4?-1:1;
            DragonKind k=HAULERS[i];
            // Two offset ranks on each side leave the gold spine unobstructed.
            boolean high=(i&2)!=0, outer=(i&1)!=0;
            double phase=.94*i, delay=(i&3)*1.4;
            double arrival=1-ease(t,delay,ARRIVE+delay);
            double heave=ease(t,PULL+(i%3)*.72,SLAM+1);
            double swing=Math.sin(Math.PI*heave);
            double x=side*((outer?9.58:5.63)+(high?(outer?.26:-.59):0)+arrival*2.7
                    -(outer?3.07:1.60)*(heave+.11*recoil)+.19*Math.sin(.13*t+phase));
            double h=(high?(outer?6.36:6.74):(outer?.35:1.31))+arrival*(5.1+.32*(i%4))+.25*Math.sin(.17*t+phase)
                    +swing*(high?1.05:.32)-heave*(high?1.19:(outer?.24:.55))-.12*land;
            double z=(high?8.61:5.64)+(outer?-1.64:.62)+arrival*(10.4+i%3)
                    -(high?5.23:4.02)*(heave+.1*recoil)+.31*Math.cos(.13*t-phase);
            double yaw=180+side*((outer?32:17)+7*swing-10*arrival+2*Math.sin(.11*t+phase));
            double action=ease(t,ARRIVE+delay,GRASP-7+delay);
            double f=.11+.81*action-.38*swing+.07*Math.cos(.22*t+phase);
            if(k==QUADS) f=.17+.30*action+.52*ease(t,GRASP,PULL+6)-.56*heave;
            if(k==OBLIQUES) f*=.63+.37*Math.cos(.137*t);
            Cuboids actor=root.at("hauler",x,h,z).yaw(yaw)
                    .pitch(13*arrival-11*tension+23*swing)
                    .roll(side*(6*arrival+2*Math.sin(.19*t+phase)-10*swing))
                    .size((high?.078:.073)*(1-.08*heave));
            DragonRig.Anchors hooks=DragonRig.draw(actor,k,new DragonRig.Pose(t+i*4.3,
                    f,1,action,0,TOWING,near),detail==Detail.FAR);
            Vector3f start=tomb.point(side*2.15,1.13,.86-.49*(i%4));
            if(king!=null) start.lerp(king.palm(side),(float)grip);
            Vector3f end=switch(k) {
                case TRICEPS, FOREARMS, BICEPS, OBLIQUES -> hooks.palm(side);
                default -> hooks.buckle();
            };
            chain(root,CHAINS[i],start,end,.68+delay*.1,tension,t,detail);
            if(k==PECTORAL && near && action>.04) {
                Vector3f p=hooks.mouth();
                SpineScene.sparks(root.at(p.x,p.y,p.z),t,.61,2.5,14,0xffb148,action*1.19);
            }
        }
        if(detail!=Detail.FAR) {
            SpineScene.sparks(tomb,t,2.95,6.75,near?58:22,0xffce69,lift);
            SpineScene.sparks(tomb,t,1.74,3.26,near?26:12,0x96f8ec,wake);
        }
        SpineScene.pulse(root,(t-ARRIVE)/16.0,5.6,0x8ce8dc,detail);
        SpineScene.pulse(root,(t-SLAM)/19.0,11.83,0xffd364,detail);
        SpineScene.pulse(root,(t-SLAM-3)/15.0,5.3,0xfff1bf,detail);
    }

    private static void coffin(Cuboids p,double lift,double open,double wake,boolean fine) {
        // A recessed interior and a free lid, with the same squared scroll as the harnesses.
        p.box(0,.14,0,4.62,.28,3.12,DARK,BRONZE);
        p.box(0,.29,0,4.42,.13,2.96,EDGE,METAL);
        p.box(0,.38,0,3.91,.12,2.54,mix(0x17323a,0xffc24b,lift),LIGHT);
        for(int s=-1;s<=1;s+=2) {
            p.box(0,.94,s*1.33,4.18,1.28,.27,JADE,BRONZE);
            p.box(0,.89,s*1.48,3.94,.47,.08,EDGE,INLAY);
            p.box(s*2,.94,0,.29,1.28,2.67,JADE,BRONZE);
            p.box(s*2.16,.89,0,.07,.47,2.51,EDGE,INLAY);
            for(int i=0;i<2;i++) {
                double y=.47+i*.92;
                p.box(0,y,s*1.48,4.35,.1,.12,GOLD,METAL);
                p.box(s*2.17,y,0,.12,.1,2.87,GOLD,METAL);
                p.box(0,y+.09,s*1.47,4.32,.052,.11,0x8ac5ad,PLATE);
            }
            for(int j=-1;j<=1;j+=2) {
                p.box(s*2.05,.91,j*1.35,.36,1.51,.36,EDGE,BRONZE);
                p.box(s*2.05,1.53,j*1.35,.42,.22,.42,GOLD,METAL);
                if(fine) p.box(s*2.05,1.63,j*1.35,.3,.18,.3,ENAMEL,GLYPH);
            }
            Cuboids seal=p.at("seal_lock",0,.85,s*1.62).roll(45);
            seal.box(0,0,0,.96,.96,.14,DARK,BRONZE);
            seal.box(0,0,s*.09,.82,.82,.09,GOLD,GLYPH);
            seal.light(0,0,s*.14,.18,.18,.08,mix(0xb67a38,0xfff5c4,wake));
        }
        Cuboids lid=p.at("lid",0,1.75+lift*.52-open*1.84,open*3.27)
                .pitch(13*Math.sin(Math.PI*open)).yaw(8*open);
        lid.box(0,0,0,4.56,.24,3.18,JADE,BRONZE);
        lid.box(0,.16,0,4.39,.09,2.91,EDGE,METAL);
        lid.box(0,.27,0,4.11,.18,2.58,DARK,PLATE);
        for(int j=-1;j<=1;j++) {
            lid.box(1.23*j,.38,0,1.1,.12,1.1,GOLD,GLYPH);
        }
        for(int j=-1;j<=1;j+=2) lid.light(0,.35,1.12*j,3.87,.08,.06,mix(EDGE,0xfff4a2,lift));
    }

    private static void chain(Cuboids root,String name,Vector3f a,Vector3f b,double sag,
                              double tension,double time,Detail detail) {
        float distance=a.distance(b);
        if(distance<.035f) return;
        // The same number of links follows the moving endpoints through the entire pull.
        int steps=switch(detail) { case CLOSE -> 18; case MEDIUM -> 10; case FAR -> 4; };
        Vector3f from=a;
        for(int i=1;i<=steps;i++) {
            float q=(float)i/steps;
            Vector3f to=a.lerp(b,q,new Vector3f());
            to.y-=4*q*(1-q)*(float)(sag*(1-.94*tension)*Math.min(1,distance*.28));
            Cuboids link=root.span(name,from,to).roll(90*(i%2)+20+8*Math.sin(time*.17+q*6));
            double length=from.distance(to);
            double pulse=ease(time,GRASP+q*7,GRASP+q*7+3)*(1-ease(time,SLAM+1,SLAM+10));
            int color=mix(i%2==0?0xaf7135:0xe1ae5e,0xffee94,pulse);
            if(detail==Detail.CLOSE) {
                double w=Math.min(.067,length*.34), r=w*1.59;
                for(int s=-1;s<=1;s+=2) {
                    link.box(s*r,0,0,w,w,length+1.18*w,color,pulse>.5?LIGHT:METAL);
                    link.box(0,0,s*(length*.5+.42*w),2*r+w,w,w,color,METAL);
                }
            } else {
                link.box(0,0,0,.102,.15,length+.042,color,pulse>.5?LIGHT:METAL);
            }
            from=to;
        }
    }
}

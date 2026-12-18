package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.DragonKind.*;
import static com.abovethememe.client.longji.DragonRig.Stance.*;
import static com.abovethememe.client.longji.SpineScene.Detail;
import static com.abovethememe.core.longji.SpineForm.*;

/** The carrier sits on the front lip. Eight teams tension the chains, the ninth rows, the seal lands ahead. */
final class Procession {
    private Procession() {}
    private static final DragonKind[] TEAM={DELTOID,PECTORAL,BICEPS,OBLIQUES,QUADS,TRICEPS,TRAPS,FOREARMS,KING};
    private static final String[] CHAINS={"chain_1","chain_2","chain_3","chain_4","chain_5","chain_6","chain_7","chain_8"};
    private static final int JADE=0x347373, DARK=0x112834, EDGE=0xc58540;

    static DragonKind kind(int i) { return TEAM[i]; }
    private static double heave(double t,int i) { return ease(t,PULL-5+(i%3)*.61,SLAM-3); }

    static Vector3f location(double t,int i) {
        if(i==8) return new Vector3f(0,1.52f,-2.33f);
        boolean high=i>=4, outer=(i&2)!=0;
        double side=(i%2==0?-1:1), phase=.94*i;
        double arrival=1-ease(t,reveal(i),reveal(i)+11);
        double heave=heave(t,i), swing=Math.sin(Math.PI*heave);
        double x=side*((outer?6.51:3.25)+(high?(outer?.46:.28):0)-arrival*1.68
                -(outer?.84:.12)*heave+.11*Math.sin(.13*t+phase));
        double h=(high?(outer?4.89:4.74):(outer?.35:.61))-.68*arrival+.16*Math.sin(.17*t+phase)
                +swing*(high?.53:.19)-heave*(high?1.06:.22);
        double z=(high?-4.72:-2.36)+(outer?.51:-.32)+1.37*arrival
                +(high?5.79:4.57)*heave+.19*Math.cos(.13*t-phase);
        return new Vector3f((float)x,(float)h,(float)z);
    }

    static void draw(Cuboids root,double t,Detail detail,double feet,double aim,double vertical) {
        boolean near=detail==Detail.CLOSE;
        double wake=ease(t,RISE+4,GRASP), open=ease(t,OPEN,RISE+7);
        double rise=ease(t,RISE,RISE+15);
        double spread=ease(t,RISE+6,GRASP-3);
        double grip=ease(t,GRASP-9,GRASP);
        double pull=ease(t,PULL-1,SLAM-1);
        double recoil=Math.sin(Math.PI*ease(t,SLAM-2,SLAM+8));
        double release=ease(t,SLAM+9,NINE.duration);
        double tension=ease(t,GRASP-4,PULL+2)*(1-ease(t,SLAM,SLAM+10));
        double row=pull-.13*recoil-.22*release;
        double y=feet+hip(t);
        Cuboids tomb=root.at("coffin",0,y,-1.37);
        coffin(tomb,t,open,wake,near);
        DragonRig.Anchors king=null;
        if(rise>.0001) {
            double size=.129*(.13+.87*rise);
            Cuboids seat=root.at("king",0,y-.39-.59*rise-.21*row,-2.32).yaw(180);
            king=DragonRig.draw(seat.size(size),KING,new DragonRig.Pose(t,row,spread,wake,
                    ease(t,SLAM+1,SLAM+17),SEATED,detail!=Detail.FAR));
            DragonFlare.dial(root.at("halo",0,y+4.16,-5.45).pitch(90),t*.53,4.53*rise,
                    0xffbc42,rise,detail);
            if(near) DragonFlare.dial(root.at("inner_halo",0,y+4.16,-5.42).pitch(90),-t*.31,
                    3.69*rise,0xffe89d,rise,detail);
            feed(root,king.buckle(),y,t,8,detail);
        }
        for(int i=0;i<8;i++) {
            double passed=t-reveal(i);
            if(passed<=0) break;
            int side=(i%2==0?-1:1);
            DragonKind k=TEAM[i];
            boolean high=i>=4, outer=(i&2)!=0;
            double phase=.94*i, born=ease(passed,0,11);
            double heave=heave(t,i), swing=Math.sin(Math.PI*heave);
            double yaw=-side*((outer?28:13)+7*swing+71*(1-born)+2*Math.sin(.11*t+phase));
            double effort=.13+.77*ease(passed,2,11)-.36*swing+.09*Math.cos(.22*t+phase);
            if(k==QUADS) effort=.17+.30*born+.52*ease(t,GRASP,PULL+6)-.56*heave;
            if(k==OBLIQUES) effort*=.63+.37*Math.cos(.137*t);
            Vector3f pos=location(t,i);
            Cuboids actor=root.at("hauler",pos.x,pos.y,pos.z).yaw(yaw)
                    .pitch(17*(1-born)-11*tension+22*swing)
                    .roll(side*(19*(1-born)+2*Math.sin(.19*t+phase)-10*swing))
                    .size((high?.073:.069)*(.055+.945*born)*(1-.08*heave));
            DragonRig.Anchors hooks=DragonRig.draw(actor,k,new DragonRig.Pose(t+i*4.3,
                    effort,1,born,0,TOWING,near),detail==Detail.FAR);
            Vector3f start=tomb.point(side*1.84,-.49,1.14-.69*(i/2));
            if(king!=null) start.lerp(king.palm(-side),(float)grip);
            Vector3f end=switch(k) {
                case TRICEPS, FOREARMS, BICEPS, OBLIQUES -> hooks.palm(-side);
                default -> hooks.buckle();
            };
            chain(root,CHAINS[i],start,end,.4+.055*i,tension,t,detail);
            if(passed<19) {
                feed(root,hooks.buckle(),y,t,i,detail);
                Cuboids foot=root.at("summon",pos.x,pos.y,pos.z);
                SpineScene.pulse(foot,passed/18,1.77,k.trim,detail);
                if(near) SpineScene.sparks(foot,t,1.14,4.3,26,k.trim,1-ease(passed,10,19));
            }
        }
        if(detail!=Detail.FAR) {
            SpineScene.sparks(tomb,t,2.49,6.88,near?53:19,0xffce69,.57+.56*wake);
            SpineScene.sparks(tomb,t,1.45,3.26,near?27:11,0x96f8ec,wake);
        }
        SpineScene.pulse(root,(t-ARRIVE)/16,5.6,0x8ce8dc,detail);
        DragonFlare.dial(root.at("base",0,.12+.16*feet,-.96),-t*.42,2.58+.42*mass(t),
                0xfbe197,ease(t,0,12),detail);
        strike(root,t,y,aim,vertical,detail);
    }

    private static void feed(Cuboids p,Vector3f from,double y,double t,int i,Detail detail) {
        double q=(t-reveal(i))/15;
        if(q<=0 || q>=1 || detail==Detail.FAR) return;
        int tint=TEAM[i].trim;
        var end=new Vector3f((i==8?0:i%2==0?-.42f:.42f),(float)(y+(i==4?.17:i==3?.44:.83)),.05f);
        Vector3f last=from;
        for(int j=1;j<=12;j++) {
            float u=j/12f;
            var point=from.lerp(end,u,new Vector3f());
            float a=(float)Math.sin(Math.PI*u);
            point.y+=a*(1.13f+.52f*(float)Math.cos(5*u-9*q));
            point.z+=a*(float)Math.sin(4*u-6*q);
            double f=.5+.5*Math.cos(Math.PI*Math.min(1,Math.abs(q*1.66-u-.13)*2.3));
            p.bar(last,point,Math.sin(Math.PI*q)*(.018+f*.064),f>.53?IVORY:tint,LIGHT);
            last=point;
        }
    }

    private static void strike(Cuboids p,double t,double y,double z,double h,Detail detail) {
        if(t<=GRASP || t>SLAM+23) return;
        double aim=ease(t,GRASP,PULL), hit=ease(t,PULL,SLAM);
        double life=aim*(1-ease(t,SLAM,SLAM+9));
        Cuboids target=p.at("strike",0,h+.16,z);
        DragonFlare.dial(target,t*2.1,(4.7-3.7*hit)*aim,0xffc34d,life,detail);
        if(life>.02) for(int s=-1;s<=1;s+=2) {
            Vector3f a=new Vector3f(s*1.5f,(float)(y+.35),-1.2f);
            int count=detail==Detail.CLOSE?32:14;
            for(int j=1;j<=count;j++) {
                double u=j/(double)count, bow=Math.sin(u*Math.PI);
                double angle=4*u+hit*3.9;
                var b=new Vector3f((float)(s*(1.5*(1-u)+bow*3.4+u*(4.6-4*hit)*Math.cos(angle))),
                        (float)((1-u)*(y+.35)+u*(h+.44)+bow*(2.3+4.2*hit)),
                        (float)(u*z-(1-u)*1.2+u*(4.6-4*hit)*Math.sin(angle)*s));
                if(u<=aim+.001) {
                    p.bar(a,b,(.054+hit*.073)*life,((j+(int)t)%4==1)?0xffea92:0xf99e37,LIGHT);
                    if(detail!=Detail.FAR) p.at(0,.17,0).bar(a,b,.031*life,IVORY,LIGHT);
                }
                a=b;
            }
        }
        if(t>=SLAM-5 && t<SLAM+6) {
            double v=Math.sin(Math.PI*(t-SLAM+5)/11);
            if(v>.004) for(int i=0;i<9;i++)
                target.at("pillar",0,0,0).yaw(i*40+6*t).at(0,0,1.75-.16*(i%3))
                        .roll(-3+i%3*3).light(0,4*v,0,.13*v,(9+i%4)*v,.16*v,i%2==0?IVORY:GOLD);
        }
        DragonFlare.burst(target,t-SLAM,0xffb640,detail);
        SpineScene.pulse(target,(t-SLAM)/21,10,0xffd364,detail);
        SpineScene.pulse(target,(t-SLAM-3)/16,5.32,0xfff1bf,detail);
    }

    /** The seat stays fixed to the front slab. Only the two rear leaves open. */
    private static void coffin(Cuboids p,double t,double open,double wake,boolean fine) {
        int glow=mix(0x55a6a1,0xffe794,wake);
        p.box(0,-.73,0,3.54,1.11,2.96,DARK,BRONZE);
        for(int i=0;i<4;i++) {
            double y=-1.39+i*.11;
            p.box(0,y,0,3.33+i*.14,.12,2.74+i*.12,i%2==0?DARK:EDGE,i%2==0?BRONZE:METAL);
        }
        p.light(0,-1.426,0,3.2,.052,2.59,glow);
        for(int s=-1;s<=1;s+=2) {
            p.box(0,-.73,s*1.48,3.6,.86,.09,JADE,BRONZE);
            p.box(0,-.68,s*1.54,3.47,.48,.08,EDGE,INLAY);
            p.box(s*1.78,-.72,0,.21,1.02,2.95,JADE,BRONZE);
            p.box(s*1.89,-.69,0,.07,.49,2.82,EDGE,INLAY);
            for(int i=0;i<2;i++) {
                double y=-1.03+i*.71;
                p.box(0,y,s*1.53,3.74,.103,.13,GOLD,METAL);
                p.box(s*1.88,y,0,.12,.1,3.05,GOLD,METAL);
                p.light(0,y+.074,s*1.561,3.75,.031,.077,glow);
            }
            for(int j=-1;j<=1;j+=2) {
                p.box(s*1.72,-.68,j*1.42,.32,1.24,.35,EDGE,BRONZE);
                p.box(s*1.72,-.146,j*1.42,.41,.25,.42,GOLD,METAL);
                if(fine) {
                    p.box(s*1.72,.019,j*1.42,.3,.129,.3,ENAMEL,GLYPH);
                    p.box(s*1.72,-.73,j*1.613,.26,.53,.059,GOLD,GLYPH);
                }
            }
            Cuboids seal=p.at("seal_lock",0,-.68,s*1.65).roll(45);
            seal.box(0,0,0,.86,.86,.14,DARK,BRONZE);
            seal.box(0,0,s*.09,.74,.74,.09,GOLD,GLYPH);
            seal.light(0,0,s*.14,.17,.17,.067,glow);
        }
        p.box(0,-.124,1.09,3.87,.193,1.03,JADE,BRONZE);
        p.box(0,-.033,1.12,1.78,.071,.83,0x7c2331,PLATE);
        p.box(0,-.18,-.45,3.68,.13,2.12,0x19162a,BRONZE);
        for(int s=-1;s<=1;s+=2) {
            Cuboids lid=p.at("lid",s*1.84,-.08,-.49).roll(-s*open*82);
            lid.box(-s*.918,0,0,1.823,.19,2.17,DARK,BRONZE);
            lid.box(-s*.919,.106,0,1.67,.095,2.04,EDGE,METAL);
            lid.box(-s*.912,.173,0,1.51,.079,1.95,JADE,BRONZE);
            lid.box(-s*.9,.226,0,.93,.06,.93,GOLD,GLYPH);
            for(int i=0;i<2;i++) lid.light(-s*(.27+i*1.25),.216,0,.042,.04,1.86,glow);
        }
        // Nine recessed lamp sockets below the rider light from left to right.
        if(fine) for(int i=0;i<9;i++) {
            Cuboids stud=p.at("inlay",.32*(i-4),-.15,1.638).roll(45);
            stud.box(0,0,0,.156,.156,.069,GOLD,METAL);
            stud.light(0,0,.049,.115,.115,.052,mix(DARK,TEAM[i].trim,growth(t,i)));
        }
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

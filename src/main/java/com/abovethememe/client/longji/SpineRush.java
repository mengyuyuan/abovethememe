package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.core.longji.SpineForm.*;

/** One continuous spine. The tail uncoils from the caster as the head enters the server's swept path. */
final class SpineRush {
    private static final int AMBER=0xffb832, PEARL=0xfff6c3, JADE=0x79fff3;
    private SpineRush() {}

    static void draw(Cuboids root,double t,double horizontal,double vertical,boolean charged,SpineScene.Detail detail) {
        double len=Math.hypot(horizontal,vertical);
        Cuboids ray=root.at("rush",0,0,0).pitch(-Math.toDegrees(Math.atan2(vertical,horizontal)));
        double charge=ease(t,0,RELEASE), release=ease(t,RELEASE-5,RELEASE+4);
        double crash=ease(t,IMPACT,IMPACT+9);
        double size=(.29+.71*ease(t,0,12))*(1-.45*crash)*(charged?1.22:1);
        int count=detail==SpineScene.Detail.CLOSE?36:detail==SpineScene.Detail.MEDIUM?23:13;
        Vector3f head=route(0,t,len);
        double cant=Math.sin(Math.PI*ease(t,2,RELEASE));
        Cuboids crown=ray.at("crown",head.x,head.y,head.z)
                .yaw(-52*cant+6*Math.sin(t*.54)*release)
                .pitch(-14*cant+20*crash+3*Math.sin(t*.37))
                .roll(-18*cant+Math.sin(t*.62)*7).size(.16*size);
        boolean close=detail==SpineScene.Detail.CLOSE;
        double roar=ease(t,RELEASE-7,RELEASE)*(1-ease(t,IMPACT-2,IMPACT+4));
        if(detail==SpineScene.Detail.FAR) DragonHead.silhouette(crown,DragonKind.KING,roar);
        else DragonHead.draw(crown,DragonKind.KING,t,charge+2.6*roar,close);
        mane(crown,t,roar,close,charged);
        Vector3f a=head;
        for(int i=1;i<=count;i++) {
            double q=(double)i/count;
            Vector3f b=route(q,t,len);
            // +Z points towards the snout at each joint.
            Cuboids ring=ray.span("rush_scale",b,a).roll(11*Math.sin(q*15-t*.42));
            double w=(1.31-1.15*Math.pow(q,1.63))*size;
            double l=a.distance(b)+.29*w;
            ring.box(0,0,0,w,w*.88,l,i%2==0?0x433142:0x262137,SCALE);
            ring.box(0,-w*.36,0,w*.83,w*.32,l,BONE,PLATE);
            ring.at(0,w*.5,0).pitch(-38).box(0,.076*w,0,.28*w,.58*w,l*.88,AMBER,METAL);
            if(i%2==1) ring.at(0,w*.61,0).pitch(-54)
                    .light(0,.34*w,0,.126*w,.96*w,.14*w,charged?JADE:PEARL);
            for(int s=-1;s<=1;s+=2) {
                ring.light(s*.51*w,.04*w,0,.068*w,.127*w,l,AMBER);
                if(detail!=SpineScene.Detail.FAR) {
                    ring.at(s*.45*w,.25*w,0).roll(-s*32)
                            .box(0,0,0,.35*w,.3*w,l*.91,i%3==1?0xf6a32a:0xbb6934,METAL);
                    if(i%3==1) ring.at(s*.52*w,-.08*w,0).yaw(-s*28)
                            .light(0,0,-.5*w,.064*w,.12*w,1.14*w,charged?JADE:GOLD);
                }
                if(i==count/5 || i==count*3/5) claw(ring,s,t,q,release,size);
            }
            a=b;
        }
        // Two long filaments wind between vertebrae. Their angular phase travels towards the muzzle.
        if(detail!=SpineScene.Detail.FAR) {
            for(int s=-1;s<=1;s+=2) {
                Vector3f prev=head;
                for(int i=1;i<=count;i++) {
                    double q=i/(double)count, phase=15*q+t*.44;
                    float r=(float)(s*size*(.35+1.05*Math.sin(q*Math.PI)));
                    Vector3f node=route(q,t,len).add(r*(float)Math.cos(phase),r*(float)Math.sin(phase),0);
                    ray.bar(prev,node,(.055-.028*q)*size,s>0?PEARL:charged?JADE:AMBER,LIGHT);
                    prev=node;
                }
            }
            SpineScene.sparks(ray.at(head.x,head.y-.8,head.z),t,1.65,2.53,close?39:15,PEARL,charge*(1-crash));
        }
        if(t<RELEASE+7) {
            double wake=ease(t,1,13)*(1-ease(t,RELEASE+1,RELEASE+7));
            if(wake>.002) DragonFlare.dial(ray.at("aperture",0,0,.3).pitch(90),t,
                    .5+2.04*wake,charged?JADE:AMBER,wake,detail);
        }
        if(t>RELEASE) {
            SpineScene.pulse(ray.at(0,0,Math.min(len,1.9)).pitch(90),(t-RELEASE)/9,2.58,PEARL,detail);
            for(int i=0;i<3;i++) {
                double u=(t-RELEASE-2.5*i)/8;
                if(u>0 && u<1) SpineScene.pulse(ray.at(0,0,len*travel(RELEASE+2.5*i+2)).pitch(90),
                        u,1.42+i*.38,i==1?JADE:AMBER,detail);
            }
        }
        if(t>IMPACT) {
            Cuboids hit=ray.at("impact",0,0,len);
            SpineScene.pulse(hit.at(0,0,0).pitch(90),(t-IMPACT)/14,3.9,PEARL,detail);
            DragonFlare.burst(hit,t-IMPACT,charged?JADE:AMBER,detail);
        }
    }

    /** The forearm becomes the dragon spine. The snout meets the crosshair at contact,
     * then the wake unravels towards the fist. In first person the mane curls outside
     * the sightline. Keep the point of impact identical for both cameras. */
    static void fist(Cuboids root,double t,double horizontal,double vertical,SpineScene.Detail detail,
                     boolean left,boolean first) {
        int side=left?1:-1;
        double distance=Math.hypot(horizontal,vertical);
        Cuboids ray=root.at("fist",0,0,0).pitch(-Math.toDegrees(Math.atan2(vertical,horizontal)));
        boolean close=detail==SpineScene.Detail.CLOSE;
        double reach=ease(t,0,3.6), fade=ease(t,4.6,10), roar=ease(t,.3,2.7)*(1-ease(t,3.7,6));
        double power=(.46+.54*ease(t,0,2.6))*(1-.48*fade);
        double size=Math.min(1,Math.max(.48,distance/2.12))*(first?.56:1);
        double travel=Math.max(.64,distance-.81*size);
        double rim=first ? .28+Math.min(.73,.21*distance)*reach : 0;
        Vector3f head=new Vector3f((float)(side*(1.02-.76*reach+.29*fade+rim)),
                (float)(-.76+.61*reach+.24*fade-.24*rim),(float)(.46+(travel-.46)*reach));
        var skull=ray.at("crown",head.x,head.y,head.z).yaw(-side*(43-27*reach+13*fade+32*rim))
                .pitch(9-18*reach-17*fade).roll(side*(35-41*reach)).size(.087*power*size);
        if(detail==SpineScene.Detail.FAR) DragonHead.silhouette(skull,DragonKind.KING,roar);
        else DragonHead.draw(skull,DragonKind.KING,t*1.61,1.2+2.71*roar,close);
        mane(skull,t*1.4,roar,false,true);
        Vector3f prev=head;
        int count=close?13:8;
        for(int i=1;i<=count;i++) {
            double u=i/(double)count, wave=Math.sin(Math.PI*u);
            double phase=t*.61-u*5.1;
            Vector3f next=new Vector3f((float)(head.x*(1-u)+side*(1.09*u+wave*(.27+.29*Math.cos(phase)))),
                    (float)(head.y*(1-u)-.94*u+.37*wave*Math.sin(phase)),
                    (float)(head.z*(1-u)-.46*u));
            double w=(.65-.56*u)*power*size;
            double len=prev.distance(next)+w*.26;
            var ring=ray.span("rush_scale",next,prev).roll(21*Math.sin(phase));
            ring.box(0,0,0,w,w*.86,len,i%2==0?0x372038:0x292439,SCALE);
            ring.at(0,.46*w,0).pitch(-33).box(0,.16*w,0,.32*w,.6*w,len,AMBER,METAL);
            for(int s=-1;s<=1;s+=2) {
                ring.at(s*.43*w,.21*w,0).roll(-s*25).light(0,0,0,.17*w,.29*w,len,s==1?JADE:PEARL);
                if(close) ring.at(s*.69*w,0,0).yaw(-s*15)
                        .light(0,0,-.38*len,.048*w,.06*w,len*1.77,AMBER);
            }
            prev=next;
        }
        if(t>2.45 && (!first || distance>.74)) {
            var impact=ray.at("knuckle",0,0,distance).size(.74*size);
            SpineScene.pulse(impact.at(0,0,0).pitch(90),(t-2.45)/7.55,1.42,AMBER,detail);
            DragonFlare.burst(impact.at(0,0,0).size(.59),1.94*(t-2.45),JADE,detail);
        }
    }

    private static Vector3f route(double q,double t,double length) {
        double charge=ease(t,0,RELEASE-4), release=ease(t,RELEASE-5,RELEASE+3+q*6);
        double bow=Math.sin(Math.PI*q);
        double twist=q*6.8+1.45-2.18*charge;
        double radius=(.26+2.23*charge)*(1-.72*ease(q,.70,1));
        double x=radius*Math.cos(twist);
        double z=radius*Math.sin(-twist)-.94+.48*charge+.62*(1-q);
        double y=-.59+(.71+2.56*charge)*(1-q)+.31*Math.sin(q*6.28);
        double distance=length*travel(t);
        double wave=q*9.2-t*.41;
        double retreat=1-ease(t,IMPACT,IMPACT+13);
        double tail=Math.min(12.4,3.1+distance*.87)*retreat;
        return new Vector3f((float)(x*(1-release)+release*1.34*bow*Math.sin(wave)),
                (float)(y*(1-release)+release*bow*(.8+.74*Math.cos(wave))),
                (float)(z*(1-release)+release*(distance-q*tail)));
    }

    private static void claw(Cuboids link,int side,double t,double q,double lunge,double size) {
        Cuboids arm=link.at("rush_claw",side*.52*size,-.08,0).roll(side*(64-17*lunge))
                .pitch(33+12*Math.sin(t*.32+q*8)).size(size);
        arm.box(0,-.49,0,.4,1.16,.45,0x573540,SCALE);
        Cuboids wrist=arm.at(0,-1.04,0).roll(-side*49).pitch(-76-36*lunge);
        wrist.box(0,-.39,0,.37,.98,.37,0xc0732e,PLATE);
        wrist.box(0,-.69,0,.51,.21,.49,GOLD,GLYPH);
        for(int j=-1;j<=1;j++) {
            Cuboids digit=wrist.at(j*.18,-.85,0).roll(j*(19-7*lunge));
            digit.box(0,-.19,0,.14,.54,.15,IVORY,PLATE);
            digit.at(0,-.45,0).pitch(47).light(0,-.11,0,.085,.29,.088,PEARL);
        }
    }

    private static void mane(Cuboids head,double t,double roar,boolean close,boolean charged) {
        if(roar>.01) head.light(0,-3.36,6.41,3.34,roar*1.39,5.79,PEARL);
        for(int side=-1;side<=1;side+=2) {
            for(int j=-2;j<=2;j++) {
                Cuboids plume=head.at("flame",side*4.2,1.7+j*1.58,-3)
                        .yaw(-side*(21+5*Math.sin(.27*t+j)+roar*15)).pitch(j*14+6*Math.sin(t*.41+j));
                double l=(13-1.2*Math.abs(j))*(.94+.16*Math.sin(t*.48+j*.91)+.37*roar);
                plume.box(0,0,-.5*l,1.41,1.24,l,0xca702c,METAL);
                plume.light(0,.38,-.67*l,.43,.47,l,charged&&j%2==0?JADE:AMBER);
                plume.light(0,.38,-1.31*l,.19,.18,.54*l,PEARL);
            }
            Cuboids whisker=head.at("whisker",0,0,0);
            Vector3f last=new Vector3f(side*2.6f,-1.81f,9.7f);
            int n=close?19:9;
            for(int j=1;j<=n;j++) {
                double a=j/(double)n;
                Vector3f p=new Vector3f((float)(side*(2.6+a*10+3.1*Math.sin(a*5.4))),
                        (float)(-1.81+Math.sin(8*a-t*.34)*3*a-2.3*Math.sin(a*3.14)),
                        (float)(9.7-28*a*a));
                whisker.bar(last,p,.41-.32*a,j%4==1?AMBER:PEARL,LIGHT);
                last=p;
            }
        }
    }
}

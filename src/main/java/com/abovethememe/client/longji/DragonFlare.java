package com.abovethememe.client.longji;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.SpineScene.Detail;

/** Bronze seals rotate in their own plane. The geometry is short-lived and never creates world particles. */
final class DragonFlare {
    private DragonFlare() {}

    static void dial(Cuboids ring,double t,double r,int tint,double power,Detail detail) {
        if(power<.005 || r<.01) return;
        boolean near=detail==Detail.CLOSE;
        int count=near?64:32;
        for(int i=0;i<count;i++) {
            Cuboids p=ring.at("trigrams",0,0,0).yaw(i*360.0/count+t*1.27);
            double width=6.32*r/count;
            if(i%(count/8)!=0) p.light(0,0,r,width,.027*power,.032*power,tint);
            if(i%(count/8)==0) {
                Cuboids seal=p.at("seal",0,0,.95*r).pitch(-90).roll(45);
                double b=r*.116*power;
                seal.box(0,0,0,b,b,.035,tint,METAL);
                seal.box(0,0,.023,b*.78,b*.78,.022,0x294552,GLYPH);
                seal.light(0,0,.041,b*.21,b*.21,.04,IVORY);
            } else if(i%2==0)
                p.light(0,0,r*.94,width*.21,.024*power,r*.069*power,0xffefb6);
            if(near && i%8<6) {
                p.at(0,0,0).yaw(-t*2.01).light(0,.013,1.068*r,width*1.05,.012*power,.016*power,0xffe390);
                p.at(0,0,0).yaw(-t*2.01).light(0,.013,.84*r,width*.76,.026*power,.045*power,tint);
            }
        }
    }

    static void burst(Cuboids root,double t,int tint,Detail detail) {
        if(t<=0 || t>=15) return;
        double u=t/15, step=1-Math.pow(1-u,3), life=(1-u)*(1-u);
        int n=detail==Detail.FAR?12:detail==Detail.MEDIUM?24:49;
        for(int i=0;i<n;i++) {
            Cuboids p=root.at("splinter",0,0,0).yaw(137.51*i)
                    .pitch(-8-68*((i*.381966)%1));
            double z=(1.25+3.29*((i*.7236)%1))*step;
            double w=(i%4==0?.11:.052)*life;
            p.light(0,0,z,w,w,life*(.8+.41*(i%5)),i%3==0?IVORY:tint);
            if(detail==Detail.CLOSE && i%3==0)
                p.at(0,0,z+.12).roll(i*39+18*t).pitch(t*17)
                        .box(0,0,0,w*2.42,w*3.53,w*2.42,0xc68834,GLYPH);
        }
    }

    static void stomp(Cuboids p,double t,Detail detail) {
        SpineScene.pulse(p,t/15,4,0xffb026,detail);
        SpineScene.pulse(p,(t-2)/12,2.73,0xfff6c9,detail);
        burst(p,t,0xffc453,detail);
    }

    /** Nine vertebrae meet along the wearer's back, from the sacrum to the nape. */
    static void fuse(Cuboids p,double t,Detail detail) {
        for(int i=0;i<9;i++) {
            double t0=i*3+4, dock=ease(t,t0-5,t0+1), after=ease(t,t0+1,t0+5);
            if(dock<.006 || after>.998) continue;
            double h=.77+.081*i;
            double angle=(1-dock)*3.92*(i%2==0?-1:1);
            double r=.155+.89*(1-dock);
            Cuboids bone=p.at("implant",r*Math.sin(angle),h+.45*(1-dock),-r*Math.cos(angle))
                    .yaw(-Math.toDegrees(angle)).roll(123*(1-dock))
                    .size((.18+.82*dock)*(1-.74*after));
            bone.box(0,0,0,.123,.082,.068,GOLD,GLYPH);
            bone.light(0,0,-.043,.042,.05,.03,0xfff6d1);
            for(int s=-1;s<=1;s+=2) {
                bone.at(s*.043,0,0).roll(s*18).light(s*.074,0,0,.124,.018,.024,0xffc141);
            }
        }
        double lift=ease(t,0,28);
        dial(p.at("binding",0,.07+lift*1.61,0),t,.67-.34*lift,0xffc452,
                ease(t,0,5)*(1-ease(t,27,34)),detail);
        SpineScene.sparks(p,t,.71,1.9,detail==Detail.CLOSE?24:11,0xffd060,1);
        SpineScene.pulse(p,(t-23)/11,1.82,0xffe390,detail);
    }
}

package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.DragonKind.*;

/** The tail is made of rigid scales. Their local +Z follows the tangent through successive joints. */
final class DragonTail {
    private DragonTail() {}

    static void draw(Cuboids base, DragonKind k, double time, boolean flying, boolean fine, boolean distant) {
        int count=distant?8:flying?17:32;
        Vector3f a=node(0,flying,time);
        for(int i=1;i<=count;i++) {
            double t=(double)i/count;
            Vector3f b=node(t,flying,time);
            Cuboids cell=base.span("coil",a,b);
            double w=9.19-2.37*t-4.94*ease(t,.62,1);
            double l=a.distance(b)+w*(flying?.34:.35);
            double d=w*.83;
            int tint=(i&1)==0?k.scale:mix(k.scale,k.shadow,.13);
            cell.scale(0,.04*w,0,w,d,l,tint);
            if(distant) {
                a=b;
                continue;
            }
            cell.box(0,-d*.47,0,w*.87,w*.25,l-.04,BONE,PLATE);
            if(k==KING||k==FOREARMS) {
                double y=.12*w*Math.sin(1.38*i);
                for(int s=-1;s<=1;s+=2)
                    cell.box(s*w*.5,y,0,.14,w*.16,l-.18,k.trim,METAL);
            } else if(fine && (k==QUADS || k==OBLIQUES || k==TRAPS || k==TRICEPS)) {
                cell.box(0,w*.46,0,w*.61,.18,l*.81,mix(k.scale,k.trim,.72),GLYPH);
            } else {
                cell.at(0,w*.5,0).pitch(-17).box(0,0,0,w*.39,w*.24,l*.82,k==BICEPS?k.trim:k.mane,HAIR);
            }
            if(fine && (i&1)==0) {
                for(int s=-1;s<=1;s+=2)
                    cell.box(s*w*.5,w*.14,0,.19,d*.54,l*.54,
                            k==KING||k==FOREARMS?k.trim:mix(k.scale,k.trim,.4),GLYPH);
            }
            a=b;
        }
    }

    /** Follow the tangent of a travelling wave. Building along -Z keeps the belly down
     * even when the chest is almost level or a front claw is driving into a turn. */
    static void flight(Cuboids root,DragonKind k,DragonRig.Gallop run,boolean fine,boolean distant) {
        int count=distant?9:fine?23:16;
        Vector3f a=new Vector3f(0,11,0);
        double reach=k==KING?86:68;
        for(int i=1;i<=count;i++) {
            double q=i/(double)count;
            double omega=run.phase()-q*7.3;
            double sway=(6+9*run.speed())*Math.sin(omega)+22*run.turn()*q;
            double y=11-6.4*ease(q,0,.25)+q*(9.1*Math.sin(omega-1.2)+5-8*run.lift());
            Vector3f b=new Vector3f((float)(sway*q),(float)y,(float)(-reach*q));
            Cuboids link=root.span("wake_tail",b,a).roll(12*Math.cos(omega));
            double width=(9.7-6.2*q)*(1-.82*ease(q,.65,1));
            double length=a.distance(b)+.29*width;
            link.scale(0,0,0,width,.89*width,length,mix(k.scale,k.shadow,(i&1)*.21));
            if(!distant) {
                link.box(0,-.43*width,0,.72*width,.23*width,length,BONE,PLATE);
                double fin=width*(.59+.24*Math.sin(omega+.36));
                link.at("fin",0,.37*width,0).pitch(-37)
                        .box(0,fin*.36,0,.34*width,fin,length*.69,k==KING?GOLD:k.mane,HAIR);
                if(fine && i%2==0) {
                    for(int s=-1;s<=1;s+=2) link.at(s*.4*width,.22*width,0).roll(-s*31)
                            .box(0,0,0,.26*width,.46*width,length*.7,k.trim,GLYPH);
                }
                if(k==KING || q>.67) link.light(0,.49*width,0,.19*width,.14*width,length,k.fire);
            }
            a=b;
        }
    }

    private static Vector3f node(double t,boolean flying,double time) {
        if(flying) {
            double wave=1.3*Math.PI*t*1.76-time*.15;
            return new Vector3f((float)(t*10*Math.sin(wave)),
                    (float)(10.5-6.2*ease(t,0,.19)+4.25*t*Math.sin(wave-.87)),(float)(-51*t));
        }
        double a=10.68*(t-.072), radius=(9.8+3.41*t+4.71*ease(t,.61,.98))*ease(t,-.016,.149);
        double h=6.04+4.64*(1-ease(t,-.03,.14))-3.95*t-.91*ease(t,.67,1);
        return new Vector3f((float)(radius*Math.sin(a)),(float)h,(float)(-radius*Math.cos(a)));
    }

    static void legs(Cuboids root, int s, double effort, boolean fine) {
        // A squat flattens the haunch before take-off. Solve the hock back to the planted foot.
        double compress=effort*(1-ease(effort,.58,.94));
        double lift=4*ease(effort,.64,.99);
        double x=s*10.4;
        Vector3f hip=new Vector3f((float)(x*.68), (float)(26-4*compress+lift), -4);
        Vector3f knee=new Vector3f((float)(x*1.13), (float)(20-6*compress+lift*.38), (float)(7.65+compress));
        Vector3f hock=new Vector3f((float)x, (float)(10+lift*.43), (float)(1.3-compress*2));
        Vector3f ankle=new Vector3f((float)x, 6.8f, 6.9f);
        Cuboids top=root.span(s==1?"thigh_L":"thigh_R",hip,knee);
        double len=hip.distance(knee);
        top.scale(0,0,0,10.6,10.7,len+4,0x407b37);
        for (int r=-1;r<=1;r++) {
            Cuboids muscle=top.at(3.46*r,4.63-1.1*Math.abs(r),0).roll(-r*18);
            muscle.box(0,0,0,3.82,4.4+.88*compress,len+1.6,r==0?0xadd449:0x7db33b,HAIR);
            if(fine) muscle.box(0,2.18,0,2.25,.46,len*.73,r==0?0xc9ec60:0x9bc249,PLATE);
        }
        top.box(5*s,0,0,3.2,7.6,len*.95,0x6aa340,SCALE);
        root.scale(knee.x,knee.y,knee.z,6.8,6.62,6.1,0x6c9f36);
        root.box(knee.x,knee.y,knee.z+3,4.28,4.1,.56,0xc4eb5a,GLYPH);
        if (fine) for(int i=-1;i<=1;i++) {
            root.at(knee.x+i*1.49,knee.y+2.22,knee.z+2.51).roll(-31*i).pitch(17)
                    .box(0,1.12,0,1.68,2.94,1.39,0x9ec937,HAIR);
        }
        root.bar(knee,hock,5.09,0x327039,SCALE);
        root.bar(hock,ankle,4.59,0x498537,SCALE);
        Cuboids foot=root.at(s==1?"foot_L":"foot_R",ankle.x,ankle.y,ankle.z).pitch(lift*3);
        foot.scale(0,.48,.68,6.83,3.96,5.86,0x32713e);
        for(int i=-1;i<=1;i++) {
            foot.scale(i*2.27,.01,3.13,2.13,3.49,3.89,0x4f9536);
            foot.box(i*2.27,-.54,5.01,1.81,2.39,2.14,IVORY,PLATE);
        }
    }
}

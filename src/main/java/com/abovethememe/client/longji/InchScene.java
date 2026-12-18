package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;

/** A local strike axis runs from the surface under the crosshair to the opposite face.
 * Positions outside that frame (the flying dragon) are relative to the point of contact. */
public final class InchScene {
    private InchScene() {}

    // Successive rows grow from the upper arm down to the knuckles. Leave gaps for the skin.
    static void gauntlet(Cuboids root,double half,double padding,double wind,double power,int side) {
        double width=half+padding, depth=2+padding;
        for(int face=0;face<4;face++) {
            double w=face%2==0?width:depth, r=face%2==0?depth:width;
            var flank=root.at(0,0,0).yaw(90*face);
            for(int i=0;i<6;i++) {
                double span=ease(wind,.103*i,.103*i+.34);
                if(span<.005) continue;
                double y=.21-1.68*i;
                for(int k=-1;k<=1;k+=2) {
                    var scale=flank.at(k*w*.465,y,r+.04).roll(-k*21).pitch(-8);
                    scale.scale(0,0,0,.78*w*span,1.31*span,.25,0x34202a);
                    scale.box(0,-.35,.125,.78*w*span,.61*span,.16,mix(COPPER,GOLD,power+.05*i),METAL);
                    scale.light(0,-.61,.20,.74*w*span,.113*span,.093,mix(GOLD,IVORY,power));
                }
            }
            var cuff=flank.at(0,-8.12,r+.18);
            cuff.box(0,0,0,1.94*w,.42,.17,0xba6f28,INLAY);
            cuff.light(0,-.22,.035,1.93*w,.103,.169,0xffdb69);
            if(wind>.36) {
                var tail=flank.at("ink",side*w*.62,-9.86,r+.22).pitch(7+3*power);
                double len=(2.9+2*power+.51*face)*(wind-.36);
                tail.scale(0,len*.5,0,.42,len,.22,0x241a26);
                tail.light(.05,.32*len,.128,.107,len*.78,.08,GOLD);
            }
        }
        for(int k=-1;k<=1;k++) {
            var knuckle=root.at(k*.59*half,-10.17,1.21);
            knuckle.box(0,0,0,.52*half,.28,1.54,0x533024,BRONZE);
            knuckle.light(0,-.147,.22,.43*half,.071,.74,mix(GOLD,IVORY,power));
        }
    }

    public static void impact(Cuboids.Sink sink,double t,Vector3f through,Vector3f home,
                              int rank,boolean critical,boolean lethal,boolean close) {
        if(t<0 || t>=23) return;
        var origin=new Cuboids(sink);
        double length=through.length(), power=(rank-1)/8.0;
        var path=origin.at("pressure",0,0,0)
                .yaw(Math.toDegrees(Math.atan2(through.x,through.z)))
                .pitch(-Math.toDegrees(Math.atan2(through.y,Math.hypot(through.x,through.z))));
        if(t<4.4) {
            double fade=1-ease(t,.62,4.4);
            var flash=path.at("pulse",0,0,-.043);
            flash.light(0,0,0,.156*fade,.156*fade,.1*fade,IVORY);
            for(int i=0;i<7+rank;i++) {
                var p=path.at("fleck",0,0,-.05).roll(i*137.51).pitch(-18-i%4*10);
                double r=.084+(.26+.087*(i%4)+.21*power)*ease(t,-.48,4.6);
                p.light(0,r,-.026*t,.019*fade,(.095+.069*(i%3))*fade,.017*fade,i%3==1?IVORY:GOLD);
                if(i%2==0) p.at("ink",0,r*.82,-.025*t).roll(12).scale(0,0,0,.042*fade,.23*fade,.027,0x20191f);
            }
        }
        // Open jaw on the way into contact, snap shut, fragment into the exit jet.
        if(critical && t<6.8) {
            double bite=ease(t,.45,2.56), scale=(.52+.48*ease(t,0,.97))*(1-ease(t,3.65,6.8));
            if(scale>.005) {
                var head=path.at("skull",0,.12+.085*(1-bite),-.68+.45*bite)
                        .pitch(11+6*bite).roll(-9+12*bite).size(.052*scale);
                if(close) DragonHead.draw(head,DragonKind.KING,t,4.7*(1-bite),true);
                else DragonHead.silhouette(head,DragonKind.KING,3*(1-bite));
            }
        }
        if(t>=3 && t<10.5) {
            double u=(t-3)/7.5, fade=1-ease(u,.23,1);
            double force=1+.38*power+(critical?.33:0);
            var jet=path.at(0,0,length+.018);
            // Broken crescents of compressed air roll out from the far surface.
            int count=close?39:19;
            for(int i=0;i<count;i++) {
                double a=360.0*i/count;
                if(Math.cos(5*Math.toRadians(a)+1.6*u)<-.61) continue;
                var vane=jet.at(0,0,.04+u*.87*force).roll(a+16*u);
                double r=(.09+(.67+.056*Math.cos(i*2.2))*ease(u,-.06,1))*force;
                vane.at(0,r,0).pitch(-17+7*Math.sin(i)).box(0,0,0,
                        5.9*r/count,(.012+.015*(i%3))*fade,.12*fade,0xefdbc1,HAIR);
            }
            int hairs=(close?13:6)+rank;
            for(int i=0;i<hairs;i++) {
                double progress=Math.min(1,u*(1.2+.065*(i%7)));
                double stretch=(1.03+.23*(i%4))*force;
                double head=stretch*(1-Math.pow(1-progress,2)), tail=stretch*progress*progress;
                if(head-tail<.002) continue;
                var lance=jet.at("jet",0,0,0).roll(137.51*i+rank*11).pitch(-6-6*(i%5));
                double w=(.013+.005*(i%3))*fade;
                lance.light(0,.034,.5*(tail+head),w,w,head-tail,i%4==0?IVORY:GOLD);
            }
        }
        if(lethal && t>=2) recall(origin,through,home,t,close);
    }

    // One continuous arc through the body, around the shoulder and down into the back.
    private static Vector3f point(float u,Vector3f through,Vector3f home,Vector3f side) {
        // No influence from the moving player until the snout has cleared the exit.
        // Matching tangents keep even a vertical final blow smooth at the join.
        if(u<=.2f) return new Vector3f(through).mul(5*u);
        float v=(u-.2f)*1.25f, r=1-v;
        float arc=3*r*v*v;
        var p=new Vector3f(through).mul(r*r*(r+7*v)+.31f*arc)
                .fma(v*v*v+.69f*arc,home)
                .fma(arc*3.84f,side);
        p.y+=arc*(4.12f+.51f*(float)Math.sin(4*Math.PI*v));
        return p;
    }

    private static void recall(Cuboids origin,Vector3f through,Vector3f home,double t,boolean close) {
        var side=new Vector3f(through.z,0,-through.x);
        if(side.lengthSquared()<.0001) side.set(1,0,0);
        else side.normalize();
        double u=(t-2)/14.4;
        int links=close?23:12;
        var p=point((float)Math.min(u,1),through,home,side);
        double size=(.57+.43*ease(u,0,.22))*(1-ease(u,.85,1.04));
        if(u<1 && size>.01) {
            var nose=point((float)Math.min(u+.018,1),through,home,side);
            var head=origin.span("skull",p,nose).roll(-22*Math.sin(5*u)).size(.042*size);
            if(close) DragonHead.draw(head,DragonKind.KING,t,1.5,true);
            else DragonHead.silhouette(head,DragonKind.KING,1);
        }
        for(int i=1;i<=links;i++) {
            double f=(double)i/links, prev=u-f*.415;
            if(prev<0) break;
            var q=point((float)Math.min(1,prev),through,home,side);
            double l=p.distance(q);
            double w=(.23-.187*f)*(1-ease(prev,.86,1));
            if(l>.001 && w>.002) {
                var link=origin.span("rush_scale",q,p).roll(24*Math.sin(21*prev));
                link.scale(0,0,0,w,w*.81,l+.19*w,mix(COPPER,GOLD,1-f*.6));
                link.box(0,-.32*w,0,.57*w,.27*w,l+.16*w,BONE,PLATE);
                link.at(0,.4*w,0).pitch(-36).light(0,.24*w,0,.17*w,.67*w,.57*l,0xffde81);
                if(close) for(int s=-1;s<=1;s+=2)
                    link.at(s*.44*w,.12*w,0).yaw(-s*32).box(0,0,-.27*w,.22*w,.21*w,.82*w,IVORY,METAL);
            }
            p=q;
        }
        if(u>.94 && u<1.4) {
            double f=.155*(1-ease(u,1,1.4));
            origin.at("pulse",home.x,home.y,home.z).light(0,0,0,f,f,f,GOLD);
        }
    }
}

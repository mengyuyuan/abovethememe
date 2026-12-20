package com.abovethememe.client.longji;

import com.abovethememe.core.longji.SpineForm;
import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;

/** All poses are a pure function of the server clock. The local +Z axis is the cast direction. */
public final class SpineScene {
    private SpineScene() {}

    public enum Detail {
        CLOSE, MEDIUM, FAR;
        public static Detail at(double distance) {
            return distance<30 ? CLOSE : distance<57 ? MEDIUM : FAR;
        }
    }

    public static double opacity(SpineForm form,double t) {
        if(form==SpineForm.PUNCH) return ease(t,0,1.1)*(1-ease(t,4.2,form.duration));
        return ease(t,0,form==SpineForm.NINE?8:4)*
                (1-ease(t,form.duration-(form==SpineForm.NINE?17:10),form.duration));
    }

    public static void draw(Cuboids.Sink sink,SpineForm form,double t,
                            double horizontal,double vertical,Detail detail) {
        draw(sink,form,t,horizontal,vertical,detail,SpineForm.lift(t),false);
    }

    public static void draw(Cuboids.Sink sink,SpineForm form,double t,double horizontal,double vertical,
                            Detail detail,double lift,boolean charged) {
        if(t<0 || t>=form.duration) return;
        Cuboids root=new Cuboids(sink);
        switch(form) {
            case NINE -> Procession.draw(root,t,detail,lift,horizontal,vertical);
            case DRAGON -> SpineRush.draw(root,t,horizontal,vertical,charged,detail);
            case FUSE -> DragonFlare.fuse(root,t,detail);
            case STOMP -> DragonFlare.stomp(root,t,detail);
            case PUNCH -> SpineRush.fist(root,t,horizontal,vertical,detail,false,false);
        }
    }

    /** Paired jade-and-bronze arms. A swing advances one fist while the other guards.
     * Coordinates are relative to the host feet, independent of its skeleton or skin. */
    static void bracers(Cuboids.Sink sink,double h,double w,double age,double swing,boolean left) {
        double scale=Math.max(.34,Math.min(2.4,.32*h+.58*w));
        var root=new Cuboids(sink).at("bracers",0,1.501-.64*h,0).pitch(180).size(scale);
        double radius=w*.5/scale;
        double beat=ease(swing,0,.28)*(1-ease(swing,.32,.92));
        for(int side=-1;side<=1;side+=2) {
            double jab=side==(left?1:-1)?beat:-.18*beat;
            double breath=.036*Math.sin(age*.16+side);
            var shoulder=new Vector3f((float)(side*radius),.04f,0);
            var elbow=new Vector3f((float)(side*(radius+.27-.07*jab)),
                    (float)(-.31+breath+.23*jab),(float)(.08+.42*jab));
            double x=side*(radius+.13-.22*jab), y=breath+.06+.09*jab, z=.43+.54*jab;
            var wrist=new Vector3f((float)x,(float)y,(float)z);
            root.bar(shoulder,elbow,.24,0x3c2326,PLATE);
            root.bar(elbow,wrist,.29,0x235955,SCALE);
            var cuff=root.span("cuff",elbow,wrist);
            cuff.box(0,0,0,.33,.33,.2,COPPER,BRONZE);
            cuff.box(0,0,.01,.35,.35,.12,GOLD,GLYPH);
            cuff.light(0,0,-.072,.345,.345,.032,0x80f2c9);
            var fist=root.at("knuckles",x,y,z).yaw(-side*(18+10*jab)).roll(-side*(14-12*jab));
            fist.box(0,0,0,.37,.34,.32,0x48252b,INLAY);
            for(int i=0;i<4;i++) {
                double dx=(i-1.5)*.095;
                fist.box(dx,.043,.132,.086,.23,.14,0xffbd5b,METAL);
                fist.light(dx,.09,.204,.064,.047,.015,0xffedb2);
            }
            fist.box(-side*.125,-.095,.157,.17,.109,.141,0xaff3d7,GLYPH);
        }
    }

    /** A widening broken seal: alternating tall and short engraved ticks, no spawned particles. */
    static void pulse(Cuboids root,double t,double reach,int tint,Detail detail) {
        if(t<=0 || t>=1) return;
        int n=detail==Detail.CLOSE?44:24;
        double r=.36+reach*(1-Math.pow(1-t,2.1));
        double h=(.07+.15*(1-t))*(1-t);
        for(int i=0;i<n;i++) {
            Cuboids mark=root.at("seal",0,0,0).yaw(i*360.0/n+t*15);
            double w=r*5/n;
            mark.light(0,.06,r,w,h,.07,tint);
            if(i%2==0) mark.light(0,.07,r+.16,w*.27,h*1.24,i%4==0?.57:.24,0xffe8a1);
            if(i%4==0) mark.at(0,.12,r).pitch(-46-8*Math.cos(i))
                    .light(0,0,.32,.055,h,.74*(1-t),0xffbd4c);
        }
    }

    static void sparks(Cuboids root,double t,double radius,double height,int count,int tint,double strength) {
        if(strength<=0) return;
        for(int i=0;i<count;i++) {
            double f=(t*(.019+i%3*.005)+i*.618034)%1;
            double w=(.026+.016*(i%3))*Math.sin(Math.PI*f)*strength;
            if(w<.006) continue;
            root.at("sparks",0,0,0).yaw(i*137.51+t*1.43)
                    .at(0,height*f,radius*(.52+.15*(i%4)+.15*Math.sin(5*f)))
                    .roll(-24+11*Math.cos(i+f*5)).light(0,0,0,w,w*(i%4==0?7:2),w,tint);
        }
    }
}

package com.abovethememe.client.longji;

import com.abovethememe.core.longji.SpineForm;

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

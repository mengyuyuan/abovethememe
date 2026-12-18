package com.abovethememe.client.longji;

import com.abovethememe.core.longji.CarriageMotion.Frame;
import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.SpineScene.Detail;

/** Two articulated traces and a vanguard. Each dragon pulls the next link, leaving the
 * centre aisle free. +Z is the direction of travel, +X the driver's left. */
public final class CarriageScene {
    private CarriageScene() {}
    private static final String[] REINS={"rein0","rein1","rein2","rein3","rein4","rein5","rein6","rein7","rein8"};
    private static final double[] LANES={3.12,5.55,6.47,4.56,0};
    private static final double[] HEIGHT={.58,1.85,.89,2.61,3.45};
    private static final double[] DEPTH={3.24,5.72,9.38,12.01,15.83};

    public static void draw(Cuboids.Sink sink,double t,double pace,double turn,boolean giant,Detail detail) {
        draw(sink,t,new Frame(pace,turn,turn,0,0,0,t*.31),giant,detail,null);
    }

    static void draw(Cuboids.Sink sink,double age,Frame f,boolean giant,Detail detail,CarriageWake wake) {
        Cuboids root=new Cuboids(sink);
        boolean near=detail==Detail.CLOSE;
        Cuboids hull=CarriageHull.draw(root,f,giant,detail);
        Vector3f[] last={hull.point(-1.57,-.56,2.54),hull.point(1.57,-.56,2.54)};
        double pace=f.pace();
        double pull=Math.min(1,.09+.78*pace+.39*f.surge()+.08*f.lift());
        for(int i=0;i<9;i++) {
            var kind=Procession.kind(i);
            boolean king=i==8;
            int rank=i/2, side=king?0:i%2==0?-1:1, lane=i%2;
            double birth=age-(4-rank)*1.45-(side>0?.67:0);
            double emerge=ease(birth,0,11);
            if(emerge<.003) continue;
            // A rising wave runs from the lead pair back to the coffin. Use the integral of
            // speed for the stroke, with slow phase drift so adjacent riders never march in lockstep.
            double beat=f.phase()-.94*(4-rank)+side*.94+.49*Math.sin(.049*age+2.4*i);
            double turn=f.lean()+(f.turn()-f.lean())*(.22+.31*rank);
            double stride=.3+.7*pace;
            double plunge=Math.sin(beat)*stride;
            double launch=Math.sin(Math.PI*emerge);
            double span=LANES[rank]*(.92+.08*pace);
            double drift=(.15+.31*pace)*Math.sin(.71*beat+i*.51);
            double z=DEPTH[rank]+pace*(.47+.26*rank)+f.surge()*(.54+.22*rank)
                    +.48*plunge+side*turn*span*.33;
            double bend=-turn*z*z*.0147;
            double x=side*span+bend+drift;
            double y=HEIGHT[rank]+(.16+.41*pace)*Math.sin(beat+.91)+side*turn*.49
                    +(.31+.14*rank)*f.lift()-.22*f.land()+.37*f.surge();
            // Spawn from two ribbons at the bow, then unfurl at different heights.
            z=.71+(z-.71)*emerge;
            x=side*1.36+(x-side*1.36)*emerge+side*launch*.77;
            y=.83+(y-.83)*emerge+launch*(1.27+.17*rank);
            double yaw=(rank<2?8:rank==2?0:-11)*side-(8+4.82*rank)*turn+6.7*plunge;
            double roll=(13+2*rank)*turn+6.2*stride*Math.cos(beat)+side*launch*19;
            double pitch=26+33*pace+7.6*plunge+11*f.surge()-13*f.lift()+21*launch;
            double roar=Math.min(1,launch+Math.max(0,f.surge())+Math.max(0,Math.sin(beat+.4))*.46*pace);
            double scale=(king?.091:.0565)*(.17+.83*emerge);
            var dragon=root.at("runner",x,y,z).yaw(yaw).roll(roll).size(scale);
            var run=new DragonRig.Gallop(beat,pitch,roll,f.turn(),pace,roar,f.lift());
            double effort=.46+.13*pace+(.14+.21*pace)*Math.cos(beat);
            var a=DragonRig.draw(dragon,kind,new DragonRig.Pose(age+i*5.67,effort,.75+.25*pace,
                    .83+.17*pace,0,DragonRig.Stance.TOWING,near && (rank<2 || king)),detail==Detail.FAR,run);
            if(wake!=null) wake.runner(i,dragon.point(0,11,0),a.mouth(),beat,emerge);
            if(king) {
                for(int k=-1;k<=1;k+=2) hitch(root,REINS[i],last[(k+1)/2],a.palm(k),k,rank,pull,f,detail);
            } else {
                Vector3f knot=dragon.point(-side*21,10+4*Math.cos(beat),-1.44);
                var shackle=root.at("hitch",knot.x,knot.y,knot.z).yaw(yaw).roll(45+roll);
                shackle.box(0,0,0,.26,.26,.119,COPPER,METAL);
                shackle.light(0,0,0,.175,.175,.147,mix(kind.fire,0xffedab,.63));
                // Short crossbar from the harness to the inner trace. No long reins through faces.
                root.at("brace",0,0,0).bar(knot,a.buckle(),.057,0xd69841,METAL);
                hitch(root,REINS[i],last[lane],knot,side,rank,pull,f,detail);
                last[lane]=knot;
            }
        }
    }

    private static void hitch(Cuboids root,String name,Vector3f a,Vector3f b,int side,int rank,
                              double pull,Frame f,Detail detail) {
        double len=a.distance(b);
        if(len<.02) return;
        int links=switch(detail) { case CLOSE -> 14; case MEDIUM -> 9; case FAR -> 4; };
        double sag=Math.min(.77,len*.154)*(1-.78*pull);
        double phase=f.phase()*1.29-rank*.58+side*.18;
        Vector3f from=a;
        for(int j=1;j<=links;j++) {
            float q=(float)j/links;
            double arch=4*q*(1-q);
            Vector3f to=a.lerp(b,q,new Vector3f());
            to.x+=arch*(.25*f.lean()+side*.076*Math.sin(phase-4.7*q));
            to.y+=arch*(-sag+.091*Math.sin(phase+3.71*q));
            double length=from.distance(to);
            double heat=Math.pow(.5+.5*Math.cos(f.phase()*1.67+(rank+q)*1.24),12)*(.32+.68*f.pace());
            var link=root.span(name,from,to).roll(90*(j%2)+22+16*Math.sin(phase+q*5));
            int color=mix(j%2==0?0xac6836:0xd5984e,0xfff4b7,heat);
            int tile=heat>.5?LIGHT:METAL;
            if(detail==Detail.CLOSE) {
                double w=Math.min(.051,length*.31+.001), r=1.4*w;
                for(int s=-1;s<=1;s+=2) {
                    link.box(s*r,0,0,w,w,length+1.31*w,color,tile);
                    link.box(0,0,s*(length*.5+.46*w),2*r+w,w,w,color,tile);
                }
            } else link.box(0,0,0,.076,.099,length+.038,color,tile);
            from=to;
        }
    }
}

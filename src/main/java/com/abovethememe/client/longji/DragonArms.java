package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.DragonKind.*;

/** Hinged arm chains. A tow link is fixed to the moving palm, never the character root. */
final class DragonArms {
    private DragonArms() {}

    static Vector3f draw(Cuboids shoulders, DragonKind k, int s, double f, double spread,
                         double time, boolean fine, boolean rowing, boolean distant, DragonRig.Gallop run) {
        String side=s<0?"R":"L";
        double shoulderX=8, shoulderY=0, shoulderZ=0, upper=8, lower=8, radius=2, hand=1;
        // roll is lateral abduction, pitch is flexion. The axes point down from the shoulder.
        double lift=24, forward=9, bend=25, inward=16, twist=0;
        switch(k) {
            case DELTOID -> {
                shoulderX=11.3; shoulderY=1.1+f*1.5; shoulderZ=f*1.57;
                radius=1.52; upper=10; lower=6.8; lift=12; forward=-8+6*f; bend=19; inward=11; hand=.84;
            }
            case PECTORAL -> {
                shoulderX=11; shoulderY=-.8; radius=1.6; upper=9.4;
                forward=-14-27*f; lift=17; bend=17; inward=11; hand=.79;
            }
            case BICEPS -> {
                shoulderX=6.32; shoulderY=.96; radius=2.77;
                lift=81; upper=11.92; lower=12.81; forward=11; hand=1.19;
                bend=20; inward=0; twist=-4*f;
            }
            case OBLIQUES -> {
                shoulderX=7.07; radius=1.56; hand=.95; upper=9;
                lift=33+f*(s>0?22:-19); forward=12+f*(s>0?45:-25);
                bend=18+f*(s>0?18:43); inward=19+f*11; twist=s*41*f;
            }
            case QUADS -> {
                shoulderX=4.62; shoulderY=-1.47; shoulderZ=3.7; lift=3;
                radius=1.15; upper=10.22; lower=10.36; hand=.71;
                forward=13+13*f; bend=5-9*f; inward=6;
            }
            case TRICEPS -> {
                shoulderX=8.61; radius=2.45; upper=10.7;
                lift=11; forward=5-14*f; bend=67*(1-f); inward=4; hand=.95;
            }
            case TRAPS -> {
                shoulderX=11.41; shoulderY=-2.31+2.8*f; upper=8.6; lower=7.6; radius=2.35;
                lift=17; forward=-5; bend=16; inward=13;
            }
            case KING -> {
                shoulderX=10.82+1.88*spread; radius=2.84; upper=9; lower=8.52; hand=1.18;
                lift=rowing?23+39*spread-15*f:29+12*spread;
                forward=rowing?64-103*f:6; bend=rowing?19+82*f:18;
                inward=rowing?25+30*f:42; twist=rowing?-38:0;
            }
            case FOREARMS -> {
                shoulderX=9.07; radius=2.41; upper=7.47; lower=10.38; hand=1.41;
                lift=28; forward=7+9*f; bend=19+26*f; inward=31+13*f; twist=61*f;
            }
        }
        if(run!=null) {
            // The outside claw reaches while the other folds behind the breastplate.
            double stroke=run.stroke(s), drag=Math.cos(run.phase()+s*1.35);
            double drive=.24+.76*run.speed();
            shoulderZ+=1.86*drive*stroke;
            shoulderY+=1.23*drive*drag;
            lift=lift*.45+(k==KING?33:17)+drive*(8*drag+9*s*run.turn());
            forward=run.pitch()*.61+5+forward*.22+drive*(38*stroke-8*drag);
            bend=36+drive*(23*drag-13*stroke)+(k==BICEPS?22:0);
            inward=13+inward*.44+10*stroke;
            twist=-s*12-18*drag;
        }
        Cuboids b=shoulders.at("upper_"+side,s*shoulderX,shoulderY,shoulderZ)
                .roll(s*lift).pitch(-forward+1.7*Math.sin(.14*time+s));
        int mid=mix(k.scale,k.trim,k==KING?.025:.17);
        double width=radius*2;
        b.scale(0,-upper*.48,0,width,upper+.76,width,k.scale);
        if(k==DELTOID) {
            Cuboids cap=b.at(0,-.71,0).pitch(-14+f*30).roll(-s*15);
            cap.scale(0,0,0,12.62,15.38,14.94,k.scale);
            cap.scale(0,.59,0,15.22,11.24,12.58,mid);
            cap.scale(0,.52,0,10.33,18.01,10.76,k.scale);
            cap.box(0,5.1,6,9.98,3.17,2.38,mid,PLATE);
            cap.box(0,7.78,.14,7.71,3.93,7.91,mid,SCALE);
            for(int r=-1;r<=1;r+=2) cap.box(0,1.37,7.51*r,9.33,6.66,1.41,k.scale,SCALE);
            if(fine) cap.box(s*7.51,.14,0,.61,6.61,7.13,mid,GLYPH);
        } else if(k==BICEPS) {
            // The epicondyle stays in place, the peak rises perpendicular to the humerus.
            double peak=4.27+1.49*f;
            b.scale(0,-5.51,.32,8.51,12.13,8.94,k.scale);
            b.scale(s*1.08,-5.31,.69,peak*1.78,9.26,10.74,mid);
            b.scale(s*2.51,-5.4,.39,peak*1.48,7.89,9.52,k.scale);
            b.at(s*1.46,-5.42,0).roll(-s*lift).box(0,0,6.14,5.39,5.61,.38,k.trim,GLYPH);
            b.at(s*1.46,-5.42,0).roll(-s*lift).box(0,0,-4.63,4.93,4.93,.45,k.trim,GLYPH);
        } else if(k==TRICEPS) {
            // Two long heads and their distal horseshoe. Keep the bright seam on the outer elbow.
            for(int edge=-1;edge<=1;edge+=2) {
                b.at(edge*(2.47-.37*f),-3.55,-1.1).roll(-edge*13)
                        .box(0,0,0,3.94,10.4,7.3,edge==s?mid:k.scale,SCALE);
            }
            for(int i=0;i<3;i++) {
                double w=8.27-i*1.42;
                b.at(.54*s,-.37-i*3.57,-.64).roll(19*s)
                        .scale(0,0,0,w,3.35,9.39-i*.96,mix(k.trim,k.scale,.19+i*.24));
            }
            b.scale(0,-9.33,-1.8,6.1,3.12,4.6,mid);
            for(int i=0;i<5;i++) {
                int glow=mix(0x4d96ec,0xddffff,Math.max(0,1-Math.abs(f*5-i)));
                b.light(s*(1.57-i*.24),.13-i*2.13,4.34-i*.31,.87,2.21,1.16,glow);
                b.light(s*(1.21-i*.12),-.31-i*2.13,-5.71+i*.38,.67,2.19,.81,glow);
            }
        } else {
            double span=width*(k==QUADS?1.76:1.33);
            b.scale(0,0,0,span,span,span,mid);
            if(k==KING) {
                b.box(0,-.26,0,span+.06,1.13,span+.14,COPPER,METAL);
            } else if(k==OBLIQUES||k==QUADS||k==TRAPS)
                b.box(0,0,span*.5,span*.83,span*.83,.39,k.trim,GLYPH);
            if(k==FOREARMS||k==TRAPS||k==KING)
                b.scale(0,-upper*.54,.68,width*1.24,upper*.67,width*1.19,k.scale);
        }
        Cuboids fore=b.at("fore_"+side,0,-upper,0);
        if(k==BICEPS && run==null) {
            // Curl in the plane of the silhouette, with a little real depth at the wrist.
            fore.pitch(forward).roll(-s*lift).roll(s*(9+168*f)).pitch(-17).yaw(s*twist);
        } else fore.pitch(-bend).roll(-s*inward).yaw(s*twist);
        fore.scale(0,-.42*lower,0,width*.89,lower*1.08,width*.88,k.scale);
        fore.scale(0,-.27*lower,.12,width*1.08,lower*.52,width*1.06,mid);
        if(k==FOREARMS) forearm(fore,f,lower);
        else if(k==BICEPS) {
            fore.box(.06,-3.9,.07,4.14,6.2,4.92,k.scale,PLATE);
            fore.box(s*2.37,-3.2,.26,.62,5.21,1.72,k.trim,HAIR);
        }
        if(!distant && (k==OBLIQUES||k==TRICEPS||k==KING||k==FOREARMS)) {
            double cuff=(k==FOREARMS?7.42:width+.93);
            cuff(fore.at(0,-lower+.82,0),cuff,k==TRICEPS?0xac6a29:ENAMEL);
        }
        Cuboids paw=fore.at("paw_"+side,0,-lower-.52,0).roll(run!=null?9*s*run.stroke(s):k==BICEPS?s*69*f:0).size(hand);
        if(run!=null) paw.pitch(-17-20*run.stroke(s));
        if(distant) {
            paw.scale(0,-1,0,5,3.77,4.2,k.scale);
            paw.box(0,-2.94,.8,4.7,1.3,2.71,IVORY,PLATE);
            return paw.point(0,-1.92,.94);
        }
        double curl=run!=null?.53-.42*run.stroke(s):k==FOREARMS?f:rowing||k==BICEPS?.94:.19;
        paw.scale(0,-.74,0,4.75,2.77,3.5,k.scale);
        for(int finger=-1;finger<=1;finger++) {
            double hold=ease(curl,0.1+.09*finger,.88+.1*finger);
            Cuboids digit=paw.at(finger*1.51,-1.55,-1.12).pitch(-12-59*hold);
            digit.box(0,-.91,0,1.34,2.52,1.52,k.scale,PLATE);
            digit.at(0,-2.02,0).pitch(-22-37*hold).box(0,-.57,0,1.06,1.67,1.24,IVORY,PLATE);
        }
        paw.at(-s*2.14,-1,1.07).roll(-s*23).box(0,-.61,0,1.22,2.18,1.48,mid,PLATE);
        paw.box(-s*2.23,-2.44,1.31,1.01,1.46,1.02,IVORY,PLATE);
        return paw.point(0,-1.92,.94);
    }

    private static void forearm(Cuboids fore,double f,double lower) {
        fore.scale(0,-4.43,0,9.39,9.44,8.22,0x737e19);
        for(int r=-1;r<=1;r++) {
            Cuboids tendon=fore.at(r*(3.47-.28*f),-4.63,0).roll(-12*r);
            int c=r==0?0xc1d321:0x9cae17;
            tendon.box(0,0,0,3.38,lower*.9,9.54-1.49*Math.abs(r),c,HAIR);
            tendon.box(0,.74,0,2.42,5.7,10.79-Math.abs(r)*1.71,c,PLATE);
            tendon.light(0,1.22,5.39-Math.abs(r)*.85,.65,3.81,.32,0xe1f041);
        }
    }

    static void cuff(Cuboids p,double width,int tint) {
        p.box(0,0,0,width,2.32,width,tint,BRONZE);
        for(int s=-1;s<=1;s+=2) {
            p.box(0,s*1.16,0,width+.32,.52,width+.32,GOLD,METAL);
            p.box(0,0,s*width*.5,width*.93,1.85,.17,GOLD,INLAY);
            p.box(s*width*.5,0,0,.17,1.85,width*.93,GOLD,INLAY);
        }
    }
}

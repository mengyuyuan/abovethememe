package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.SkinMesh.Part.*;
import static com.abovethememe.core.longji.SpineForm.*;

/** A seated, two-layer player rig. The skin pass and the luminous pass evaluate identical joint transforms. */
public final class RiderRig {
    private final SkinMesh skin;
    private final double t, mass, clench, hit, breathe;
    private final boolean standing;
    private final double[] stage=new double[COUNT];

    RiderRig(SkinMesh skin,double t) {
        this.skin=skin;
        this.t=t;
        for(int i=0;i<COUNT;i++) stage[i]=growth(t,i);
        mass=mass(t);
        clench=ease(t,RISE+3,GRASP+4)*(1-ease(t,PULL,SLAM));
        hit=Math.sin(Math.PI*ease(t,PULL-1,SLAM+5));
        standing=t>=NINE.duration;
        breathe=Math.sin(t*.214)*(.17+.26*mass);
    }

    public static void skin(SkinMesh mesh,double t,double lift) {
        new RiderRig(mesh,t).pose(new Cuboids(null),lift);
    }

    public static void ornament(Cuboids.Sink out,double t,double lift) {
        new RiderRig(null,t).pose(new Cuboids(out),lift);
    }

    private double pulse(int i) {
        return Math.sin(Math.PI*ease(t,reveal(i),reveal(i)+13));
    }

    private void pose(Cuboids p,double lift) {
        double sit=ease(t,-.1,9)*(1-ease(t,195,207));
        double shock=0;
        for(int i=0;i<COUNT;i++) shock+=pulse(i);
        // The seated close-up expands into the same scale as the walking model on the last beat.
        double stand=ease(t,185,207);
        double scale=.0625*(1+.28*mass+stand*(BODY_SCALE-1.28));
        Cuboids pelvis=p.at("rider",0,lift+hip(t)*(1-stand)+scale*12*stand,0).size(scale);
        Cuboids spine=pelvis.at("body",0,1.34*sit,-.23*sit)
                .pitch(sit*(7.6+1.3*breathe-9*clench+13*hit-3.8*shock))
                .roll(2.7*Math.sin(.16*t)*sit+1.2*shock);
        double shoulderY=10.08+breathe+1.05*stage[6]+.47*shock;
        double shoulderX=5.69+1.16*stage[0]+1.06*stage[1]+1.39*stage[8];
        trunk(spine,sit);
        for(int s=-1;s<=1;s+=2) {
            leg(pelvis,s,sit);
            torso(spine,s,shoulderY);
            arm(spine,s,shoulderX,shoulderY,sit);
        }
        Cuboids head=spine.at("face",0,12.08+breathe*.53+.67*stage[6],.29*sit)
                .yaw(sit*(5*Math.sin(.178*t)+shock*(ranks(t)%2==0?8:-8)))
                .pitch(sit*(-5.4+5*mass-9*clench-6*shock+2.1*Math.sin(.29*t)))
                .roll(sit*(3.18*Math.sin(.17*t)+5*mass));
        face(head,shock);
    }

    void trunk(Cuboids spine,double sit) {
        if(skin!=null) {
            skin.box(spine,BODY,5,7,0,3.49,0,8+1.83*stage[3],7.12,4+1.79*stage[3],241);
            skin.box(spine,BODY,0,5,0,8.92+breathe*.4,0,8.03+2.66*stage[1]+2.31*stage[8],
                    6.2+breathe,4.04+1.21*stage[1]+1.09*stage[8],245);
        } else if(sit>.03) {
            double belt=8.68+1.9*stage[3];
            spine.box(0,1.03,0,belt,1.22,4.72+1.8*stage[3],0x352239,BRONZE);
            spine.box(0,1.03,2.5+.9*stage[3],2.27,1.83,.47,GOLD,GLYPH);
            spine.light(0,1.03,2.81+.9*stage[3],.42,.42,.27,0xffee99);
            for(int i=0;i<9;i++) {
                double v=stage[i];
                spine.box(0,1.85+1.11*i,-2.49-(i>=4?1.14*stage[8]:.85*stage[3]),
                        1.09,.84,.65,mix(0x775035,GOLD,v),METAL);
            }
        }
    }

    void torso(Cuboids p,int s,double y) {
        double chest=stage[1], abs=stage[3], trap=stage[6], wide=stage[8];
        double u=s>0?4:0;
        if(skin!=null) {
            if(chest>.01) {
                Cuboids pec=p.at("pectorals",s*(2.15+.52*chest),8.58+breathe*.58,.24).roll(s*7);
                skin.patch(pec,BODY,u,4,0,5,0,.63,1.52,4.05+1.04*chest,3.1+1.32*chest,
                        1.15+3.34*chest+.73*pulse(1),255);
                skin.patch(pec,BODY,u,4,4,1,0,-1.33,1.79,3.89+.67*chest,1.05,2.08*chest+1,209);
            }
            if(abs>.01) for(int j=0;j<3;j++) {
                skin.patch(p,BODY,u+1,2,5+j*2,2,s*(1.16+.12*abs),6.06-1.51*j,1.97+.67*abs,
                        1.81+.51*abs,1.23+.14*abs,.45+.99*abs,248-j*9);
                skin.patch(p.at(s*(3.41+.49*abs),5.84-1.32*j,.13).roll(-s*21),BODY,
                        s>0?6:0,2,5+j*2,2,0,0,.73,1.38+.83*abs,1.57,2.24+1.41*abs,238);
            }
            if(trap>.01) {
                Cuboids collar=p.at("trapezius",s*4.39,y-.36,-.71).roll(-s*(21+8*trap));
                skin.patch(collar,BODY,u,4,0,3,0,0,0,5.29+trap,2.24+1.33*trap,4.01+trap,247);
            }
            if(wide>.01) {
                Cuboids back=p.at("lats",s*(3.87+wide),7.26,-1.22).roll(-s*22);
                skin.patch(back,BODY,u,4,0,9,0,0,0,2.99+1.07*wide,6.4+2*wide,3+2.75*wide,230);
            }
        } else {
            for(int i=0;i<COUNT;i++) {
                double q=pulse(i);
                if(q<.015) continue;
                double px=s*switch(i) {case 0,2,5,7 -> 7.7; case 3,4 -> 3.1; default -> 4.21;};
                double py=switch(i) {case 3,7 -> 4.4; case 4 -> 1.9; case 2,5 -> 7.45; default -> 10.1;};
                Cuboids spark=p.at("pulse",px,py,i==4?7.72:3.45).roll(t*6);
                for(int j=0;j<5;j++) spark.at(0,0,0).roll(72*j)
                        .light(0,1.4+q*1.78,0,.147*q,2.16*q,.13,Procession.kind(i).trim);
            }
        }
    }

    private void leg(Cuboids hip,int s,double sit) {
        double quad=stage[4];
        Cuboids thigh=hip.at("thigh",s*(1.97+.88*quad),1.74*sit,0)
                .yaw(s*(18+7*quad)*sit).pitch(-sit*(86.8+4*clench-5.4*hit));
        thigh(thigh,s,sit);
    }

    void thigh(Cuboids thigh,int s,double sit) {
        var part=s>0?LEFT_LEG:RIGHT_LEG;
        double quad=stage[4];
        Cuboids knee=thigh.at("calf",0,-6.38,0).pitch((86+3.35*Math.sin(t*.173+s)+8*clench)*sit);
        if(skin!=null) {
            double width=4+2.62*quad;
            skin.box(thigh,part,0,6,0,-2.95,0,width,6.48+quad,4+2.54*quad+.66*pulse(4),255);
            skin.box(knee,part,6,4,0,-1.61,.05,4+1.15*quad,4.53,4+.99*quad,235);
            skin.box(knee,part,10,2,0,-4.81,.37*sit,4.02+1.01*quad,2.36,4+.78*sit+quad,251);
        } else if(quad>.02) {
            knee.box(0,-3.47,0,4.47+quad,.6*quad,4.48+quad,GOLD,INLAY);
        }
    }

    private void arm(Cuboids p,int s,double x,double y,double sit) {
        double shoulder=stage[0];
        double flex=clench+.56*pulse(2)+.24*pulse(5)+.23*pulse(7);
        Cuboids arm=p.at("deltoid",s*x,y,0).roll(s*(
                (16+5*Math.sin(.23*t+s)+9*shoulder)*sit+38*flex-13*hit))
                .pitch(-12*sit+9*clench);
        upper(arm,s,sit,flex);
    }

    void upper(Cuboids arm,int s,double sit,double flex) {
        var part=s>0?LEFT_ARM:RIGHT_ARM;
        double shoulder=stage[0], biceps=stage[2], tri=stage[5], wrist=stage[7];
        Cuboids elbow=arm.at("elbow",0,standing?-4.58:-5.69,0).roll(s*(4-87*flex)*sit)
                .pitch(-39*sit-18*hit-21*flex+(standing?0:4*Math.sin(t*.174)));
        if(skin!=null) {
            double cap=3.99+2.77*shoulder+.56*pulse(0);
            skin.box(arm,part,0,4,0,0,0,cap,4.04+1.96*shoulder,4.04+2.57*shoulder,253);
            skin.box(arm,part,4,3,0,-3.81,0,4+1.02*biceps+.76*tri,4.5,4+biceps+tri,235);
            if(biceps>.01) skin.box(arm,part,3,4,0,-3.42,1.67,3.83+1.9*biceps,
                    3.87+.69*biceps,2.24+1.85*biceps+flex*.91,255);
            if(tri>.01) skin.box(arm.at("triceps",s*1.41,-3.47,-1.16).roll(-s*9),part,3,3,0,0,0,
                    2.94+tri*1.05,3.92+tri,3.04+1.51*tri,225);
            skin.box(elbow,part,6,4,0,-1.68,0,4+2.18*wrist,4.59,4+1.91*wrist,252);
            skin.box(elbow,part,10,2,0,-4.85,0,4+1.02*wrist,2.76+1.11*mass,4+.71*mass,245);
        } else if(sit>.02 || standing) {
            elbow.box(0,-3.19,0,4.39+2.07*wrist,.86+.49*wrist,4.38+1.9*wrist,GOLD,INLAY);
            elbow.light(0,-3.23,2.29+.96*wrist,.65,.48,.16,0xffec94);
        }
    }

    void face(Cuboids head,double shock) {
        double onset=ease(t,3,17), point=onset*(.47+.53*mass);
        if(skin!=null) {
            if(!standing) skin.box(head,HEAD,0,8,0,4,0,8,8,8,255);
            // Narrow the same hair texels towards a point. No separate hat or cone asset.
            if(point>.002) for(int j=0;j<7;j++) {
                double width=7.5-j*1.135;
                double h=point*(.93+.07*shock);
                skin.patch(head,HEAD,j*.48,8-j*.96,0,1,0,7.99+h*(j+.5),-.083*j*point,
                        width,h+.042,width,251-j*2);
            }
            return;
        }
        if(onset<.002) return;
        double gape=onset*(.61+.35*shock+.44*clench+.15*Math.sin(.49*t));
        Cuboids mouth=head.at("mouth",.12,1.37,4.44).roll(-4);
        mouth.box(0,0,0,2.77,gape+.31,.13,0x330f22,SCALE);
        mouth.box(0,.29*gape,.09,2.49,.27,.13,0xfff1cd,PLATE);
        mouth.box(.13,-.32*gape,.09,1.59,.32,.14,0xd15769,PLATE);
        // A string of saliva adheres to one corner. The last bead detaches, falls, and is replaced.
        double phase=(t*.058)%1, pinch=ease(phase,.46,.68)*(1-ease(phase,.69,.86));
        double length=onset*(1.92+1.74*mass+1.06*Math.sin(phase*Math.PI)+.7*hit);
        Vector3f root=new Vector3f(.82f,(float)(-.19*gape),.21f);
        Vector3f prev=root;
        for(int i=1;i<=8;i++) {
            double u=i/8.0;
            Vector3f b=new Vector3f(root).add(
                    (float)(u*u*(.59*Math.sin(.29*t-1.79*u)+.83*hit)+.16*Math.sin(3*u)),
                    (float)(-u*length),(float)(.37*u+.27*u*u*Math.cos(.27*t)+.83*u*clench));
            double r=(.348-.14*u)*onset*(1-.66*pinch*u);
            if(i==1) mouth.light(.83,-.33*gape,.24,.57*onset,.44*onset,.46*onset,0x95f6ff);
            streak(mouth,prev,b,r);
            prev=b;
        }
        double a=ease(phase,.6,1);
        bead(mouth,prev,.412*onset*(1-.48*pinch));
        if(a>0) {
            Vector3f falling=new Vector3f(prev).add((float)(a*.59*Math.sin(.26*t)),
                    (float)(-.26*a-5.78*a*a),(float)(.32*a));
            bead(mouth,falling,.42*onset*(1-a*a));
        }
    }

    private static void streak(Cuboids p,Vector3f a,Vector3f b,double w) {
        p.bar(a,b,w,0x68daed,LIGHT);
        p.at(-w*.38,0,w*.35).bar(a,b,w*.45,0xf2ffff,LIGHT);
    }

    private static void bead(Cuboids p,Vector3f pos,double r) {
        Cuboids drop=p.at("drool",pos.x,pos.y,pos.z);
        drop.light(0,0,0,r*1.52,r*2.03,r*1.7,0x96edff);
        drop.light(-r*.31,r*.29,r*.83,r*.66,r*.71,r*.28,0xffffff);
    }
}

package com.abovethememe.client.vfx;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.network.AuthorCalligraphyVfxPacket.*;
import static java.lang.Math.*;

/** A world-space ash current and botanical growth at the reconstruction front. */
final class BrushSoulImpacts {
    private static final Vec3 Y = new Vec3(0,1,0), X = new Vec3(1,0,0);
    private static final double TAU = PI*2, SEED_ANGLE = 2.39996322973;
    private BrushSoulImpacts() {}

    static void draw(ImpactCanvas c, AuthorCalligraphyVfxPacket p, float t) {
        if (!(t > 0 && t < 1)) return;
        double start = ((p.seed() >>> 8) & 0xffff) / 65536.0 * TAU;
        switch (p.phase()) {
            case PHASE_DEATH_ENTITY_ASH, PHASE_DEATH_BLOCK_ASH, PHASE_DEATH_SKY_WITHER -> perish(c,p,t,start);
            case PHASE_LIFE_RECONSTRUCT -> rebirth(c,p,t,start);
            case PHASE_IMPRINT_IMPACT -> imprint(c,p,t,start);
            default -> { }
        }
    }

    private static double ease(double a, double b, double t) {
        double x = max(0, min(1, (t-a)/(b-a)));
        return x*x*(3-2*x);
    }
    private static double fract(double x) { return x-floor(x); }
    private static Vec3 radial(double theta) { return new Vec3(cos(theta),0,sin(theta)); }
    private static Vec3 across(Vec3 n) { return n.cross(abs(n.y)>.98?X:Y).normalize(); }
    private static Vec3 orbit(Vec3 axis, Vec3 up, double a) {
        return axis.scale(cos(a)).add(up.scale(sin(a)));
    }

    // Grain leaves the disintegrating boundary, drifts briefly, then accelerates towards
    // the tip. The source moves down the body; a block erodes from each of its six faces.
    private static void perish(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t, double seed) {
        boolean sky = p.phase()==PHASE_DEATH_SKY_WITHER, block = p.phase()==PHASE_DEATH_BLOCK_ASH;
        double h = sky ? 9 : block ? 1 : min(12,max(.38,p.lookY()));
        double w = sky ? 22 : block ? 1 : min(8,max(.32,p.lookX()));
        double size = sky ? 2.8 : min(2,sqrt(w));
        int count = c.count(sky?315:block?(p.durationTicks()<40?66:214):277);
        for (int i=0; i<count; i++) {
            double f=fract(i*.754877666+seed), g=fract(i*.569840296+seed);
            double k=fract(i*.30313151+.74*seed), a=seed+i*SEED_ANGLE;
            double start = (block?.075:.02) + f*(sky?.67:block?.296:.696);
            double duration = (block?.41:sky?.24:.203) + (block?.17:.071)*k;
            double u = (t-start)/duration;
            if(u<=0||u>=1) continue;
            double pull=pow(u,2.16), lift=sin(PI*u), fog=ease(0,.14,u)*(1-ease(.77,1,u));
            Vec3 d=radial(a);
            Vec3 source;
            if(block) {
                double face=(i%2==0?.5:-.5), x=g-.5, y=f-.5;
                source = switch ((i/2)%3) {
                    case 0 -> c.at(face,x,y);
                    case 1 -> c.at(x,face,y);
                    default -> c.at(x,y,face);
                };
            } else {
                source=d.scale(w*(sky ? sqrt(g) : .27+.28*g)).add(0,h*((sky?.53:1)-f),0);
            }
            Vec3 drift = d.scale((.13+k*.8)*size).add(.32*size*sin(6*u+a),(.27+.85*g)*size,.16*size*cos(7*u+a));
            Vec3 q=source.add(drift.scale(lift)).lerp(c.tip,pull);
            Vec3 along=c.tip.subtract(q).normalize();
            double r=size*(.009+.019*k)*(1-.84*pull);
            int tone = i%9==0?0xc6bba9:i%3==0?0x79736b:0x252429;
            if (block && i%4==0) {
                double pigment=.73*(1-pull);
                tone = ((int)(41+p.lookX()*197*pigment)<<16) | ((int)(40+p.lookY()*197*pigment)<<8)
                        | (int)(39+p.lookZ()*197*pigment);
            }
            double flutter=.3+.7*abs(cos(17*u+i));
            Vec3 flap=radial(a+13*u).scale(r*flutter).add(0,r*sin(19*u+i),0);
            Vec3 trailing=q.subtract(along.scale(r*(.7+u*4)));
            c.quad(q.add(flap),q.subtract(flap),trailing.subtract(flap.scale(.33)),trailing,tone,.96*fog);
            if(i%3==0) c.plume(trailing.subtract(along.scale(size*.22*lift)),q,
                    .097*size*lift,.024*size,tone,.36*fog,i);
            if(i%5==0) {
                double radius=size*(.18+.38*g)*lift;
                c.puff(q,radius,radius*(.54+k),a+1.1*u,i%4==0?0x938a7f:0x302e2e,.34*fog,i/5);
            }
        }
    }

    // Each plant grows along its own bend. Leaves unfurl at successive nodes,
    // with unequal blades, a raised midrib and a darker underside.
    private static void rebirth(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t, double seed) {
        double w=min(4.5,max(.55,p.lookX())), h=min(8,max(.78,p.lookY()));
        double spread=.57+.62*w, scale=min(1.84,.73+h*.18);
        double env=ease(0,.12,t)*(1-ease(.68,1,t));
        double front=ease(.19,.86,t);
        for (int i=0;i<c.count(25);i++) {
            double a=seed+i*SEED_ANGLE, k=fract(seed+i*.419);
            Vec3 origin=radial(a).scale((.05+.58*k)*spread);
            Vec3 q=origin.add(0,.08+front*h*(.72+.35*k),0);
            double s=(.22+.49*k)*scale;
            c.puff(q,s,s*(.65+k),a+.48*t,i%3==0?0xe1f9a0:0x72c25b,env*.225,i);
            if(i%2==0) c.plume(origin,q,.23*scale,.51*scale,0x9bda67,env*.25,i/2);
        }
        for (int i=0;i<c.count(13);i++) {
            double k=fract(seed+i*.6180339), f=fract(i*.38577+seed*.43), a=i*SEED_ANGLE+seed;
            double grow=ease(.024+.17*k,.39+.29*f,t);
            if(grow<.01) continue;
            Vec3 axis=radial(a), side=radial(a+PI*.5);
            double bend=(f-.43)*.97, height=(.39+1.1*k*k)*scale;
            Vec3 foot=axis.scale(spread*(.24+.66*f));
            Vec3 prev=foot;
            double base=.021*scale*(1+k);
            for(int j=1;j<=9;j++) {
                double u=min(grow,j/9.);
                double sway=(.034*sin(5*t+seed+i)+.056*cos(10*t+a))*u*u;
                Vec3 node=foot.add(axis.scale(scale*(.35*u+.105*sin(u*4.2))))
                        .add(side.scale(scale*(bend*u*u+.087*sin(5*u)+sway)))
                        .add(0,height*(u-.11*u*u*u),0);
                c.beam(prev,node,base*(1.08-u*.78),base*(1-u*.78),j<4?0x59482b:0x49612b,env);
                Vec3 offset=axis.scale(base*.24);
                c.line(prev.add(offset),node.add(offset),base*.17,0xafbc68,.64*env);
                double leaf=ease(j/9.-.022,j/9.+.125,grow);
                if(j>=2 && j%2==0 && leaf>.01) {
                    double len=scale*(.23+.22*k)*(1.15-u*.47)*leaf;
                    double theta=a+j*2.101+.6*sin(i+j);
                    blade(c,node,theta,len,leaf,env,seed+i+j);
                }
                prev=node;
                if(u>=grow) break;
            }
            c.spark(prev,.033*scale,0xe0f6ad,env*(1-.87*grow));
        }
        for (int i=0;i<c.count(65);i++) {
            double f=fract(i*.739+seed), u=(t-.59*f)/.41;
            if(u<=0 || u>=1) continue;
            Vec3 q=radial(i*SEED_ANGLE+seed+.21*sin(6*u+i)).scale(spread*(.31+.84*fract(i*.386)))
                    .add(0,.055+u*(.45+f)*h,0);
            c.spark(q,scale*(.012+.034*f),i%3==0?0xe6f3b7:0xbcd975,sin(u*PI)*env);
        }
    }

    private static void blade(ImpactCanvas c,Vec3 base,double a,double len,double open,double env,double phase) {
        Vec3 d=radial(a), side=radial(a+PI*.5);
        Vec3 left=base,ridge=base,right=base;
        double tilt=.21+.24*sin(phase);
        for(int j=1;j<=5;j++) {
            double f=j*.2, arch=sin(f*PI);
            Vec3 q=base.add(d.scale(len*f*open)).add(0,len*(.22*arch+(.95-.86*open+tilt)*f),0);
            double half=len*.227*pow(arch,.72)*open;
            Vec3 l=q.add(side.scale(half)).add(0,-.23*half,0);
            Vec3 r=q.subtract(side.scale(.86*half)).add(0,-.49*half,0);
            c.quad(left,l,q,ridge,j>3?0x86a54b:0x66863a,env*.96);
            c.quad(ridge,q,r,right,j>3?0x56732a:0x344f22,env*.98);
            c.line(ridge,q,len*.017,0xc5d883,env*.68);
            left=l; right=r; ridge=q;
        }
    }

    private static void imprint(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t, double seed) {
        Vec3 n=c.dir(), v=across(n), w=v.cross(n);
        boolean copy="摹".equals(p.customText()), seal="印".equals(p.customText());
        boolean wash="涤".equals(p.customText());
        if(!copy && !seal && !wash && !"赋".equals(p.customText())) return;
        int color=copy?0x98b7d1:seal?0xa04235:wash?0xadd4cf:0xc2ab67;
        for(int i=0;i<c.count(94);i++) {
            double k=fract(i*.377+seed), f=fract(i*.7927+seed);
            double u=(t-.36*f)/.64;
            if(u<=0 || u>=1) continue;
            double a=seed+i*SEED_ANGLE, fade=sin(PI*u);
            Vec3 q, drift;
            if(copy) {
                Vec3 axis=orbit(v,w,a);
                q=axis.scale((.3+.92*k)*(1-.79*u)).add(n.scale((u-.35)*(p.targetEntityId()<0?2:.85)));
                drift=axis.scale(.41).subtract(n.scale(.43));
            } else {
                Vec3 axis=radial(a+.41*u);
                double y=wash?1-1.8*u:seal?(k-.5)*1.43:-1.14+2.2*u;
                q=axis.scale(wash?.44+u*k:seal?.43+1.34*pow(1-u,2):.39+.34*k).add(0,y,0);
                drift=seal?axis.scale(.49):Y.scale(wash?.41:-.39).add(axis.scale(.12));
            }
            c.plume(q.add(drift.scale(.4+k)),q,.24,.071,color,.53*fade,i);
            if(i%4==0)c.puff(q,.29,.24,a+u,color,.32*fade,i/4);
            c.spark(q,.016+.031*k,i%4==0?0xe9dbc4:color,fade*.91);
        }
    }
}

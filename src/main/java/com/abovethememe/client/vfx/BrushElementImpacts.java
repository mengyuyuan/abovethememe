package com.abovethememe.client.vfx;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** Seeded world-space motion. Lower detail removes emitters without shifting their neighbours. */
final class BrushElementImpacts {
    private static final double TAU = 2 * PI;
    private static final double DIVE = 34.0 / 66.0;
    private static final Vec3 CLOUD = new Vec3(9, 27, -7);

    private BrushElementImpacts() {}

    static void draw(ImpactCanvas c, AuthorCalligraphyVfxPacket p, float t) {
        if (!(t > 0 && t < 1)) return;
        long seed = p.seed();
        switch (p.phase()) {
            case AuthorCalligraphyVfxPacket.PHASE_WATER_SUBMERGE ->
                    breakers(c, t, seed, max(10, min(20, p.lookX())));
            case AuthorCalligraphyVfxPacket.PHASE_WIND_FLAY -> wind(c, t, seed);
            case AuthorCalligraphyVfxPacket.PHASE_FIRE_ASH -> {
                boolean block = p.customText() != null && p.customText().startsWith("@fireblock:");
                if (!block || p.lookY() > .5f) fire(c, t, seed, block ? .93 : .62, block);
            }
            case AuthorCalligraphyVfxPacket.PHASE_LIGHTNING_DRAGON -> storm(c, t, seed);
            case AuthorCalligraphyVfxPacket.PHASE_LIGHTNING_SNAKES ->
                    discharge(c, t, seed, max(8, min(18, p.lookX())));
            default -> { }
        }
    }

    private static double ease(double a, double b, double t) {
        double x = max(0, min(1, (t-a)/(b-a)));
        return x*x*(3-2*x);
    }

    private static double fract(double x) {
        return x - floor(x);
    }

    private static double noise(long seed, int index) {
        long n = seed + (index + 1L) * 0x9e3779b97f4a7c15L;
        n = (n ^ n >>> 30) * 0xbf58476d1ce4e5b9L;
        n = (n ^ n >>> 27) * 0x94d049bb133111ebL;
        return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
    }

    private static Vec3 polar(double a, double r, double y) {
        return new Vec3(cos(a)*r, y, sin(a)*r);
    }

    // Each breaking wave has its own speed, skew and undertow. Spray separates from
    // the crest with tangential momentum and falls back under gravity.
    private static void breakers(ImpactCanvas c, double t, long seed, double extent) {
        double env = ease(0,.14,t) * (1-ease(.76,1,t));
        if (env < .01) return;
        double radius = extent * (.35 + .65 * env);
        int groups = min(9, max(4,c.count(9)));
        int samples = min(14, max(7,c.count(14)));
        for (int i = 0; i < groups; i++) {
            int k = i*1024;
            double age = fract(t*(1.62+noise(seed,k)) + i*.38197);
            double growth = sin(PI*age) * env;
            double az = TAU*noise(seed,51) + i*2.4 + t*1.38 + age*.62;
            double base = radius*(.95-.57*age);
            double tilt = noise(seed,k+1)*4-2;
            double span = .42+.76*noise(seed,k+2);
            for (int j = 0; j < samples; j++) {
                int id = k+16+j*8;
                double s = (j+.5)/samples;
                double a = az + (s-.5)*span;
                double foam = noise(seed,id);
                double h = growth * sin(PI*s) * (2.7 + .48*sin(a*12-13*t)
                        + .36*cos(a*23+20*t) + .64*foam);
                double r = base + (s-.5)*tilt + .29*sin(9*a - t*12) + .4*foam;
                Vec3 toe = polar(a,r+1.35,.14);
                Vec3 lip = polar(a+.052,r-.27*h,.24+h);
                double weight = growth*(.56+.44*foam);
                double wide = 1.15 + r*span/samples;
                c.puff(toe.lerp(lip,.36),wide, .62+h*.46, .4*sin(a*5),0x103d44,.67*weight,(j+3*i)&3);
                c.plume(toe,lip,wide*2,wide*1.36,0x336f72,weight,(j+i)&3);
                c.puff(lip,wide*.85,.21+h*.19,tilt*.16,0x9ac6c2,.85*weight,j&3);
                Vec3 spill = polar(a+.19,r-.74*h,.18);
                c.plume(lip,spill,wide,.54,0xd7e5dd,weight*(.38+.58*foam),(j+2)&3);
                double f = fract(t*(4.4+noise(seed,id+1)*2)+noise(seed,id+2));
                double speed = 1.2+2*noise(seed,id+3);
                Vec3 drop = lip.add(polar(a-1.01,-speed*f,(4.9+foam)*f-(5.2+h)*f*f));
                Vec3 tail = drop.add(polar(a-1.01,speed*.067,.067*((10.4+2*h)*f-4.9-foam)));
                double light = weight*sin(PI*f);
                c.line(tail,drop,.028+.044*foam,0xf1fff8,light);
                if (foam>.55) c.puff(drop,.52,.32,a,0xe0f4f0,.53*light,j&3);
            }
        }

        // Torn-off, aerated streaks on the existing waterspout. Keep them discontinuous.
        double height = 14*ease(.02,.25,t)*(1-ease(.78,1,t));
        int count = min(126,max(22,c.count(126)));
        for (int i=0;i<count;i++) {
            double u = fract(t*(.87+noise(seed,i+7)*.77)+noise(seed,i+908));
            double a = TAU*noise(seed,i+610)+t*9+u*3;
            double r = 5.5-4.1*u+sin(u*PI)*1.24 + noise(seed,i+503)*.9;
            Vec3 pos = polar(a,r,.18+u*height);
            Vec3 end = polar(a+.43,r+.82,u*height+1.07);
            double alpha = env*sqrt(sin(PI*u));
            c.plume(pos,end,1.52,.38,0x91b9b8,.53*alpha,i&3);
            c.puff(pos,1.25,.7,.62*sin(a),i%3==0 ? 0xe0ebe6 : 0x356066,.45*alpha,(i+1)&3);
        }
    }

    // A gust carries low dust much further than the scattered leaves. Pressure
    // changes travel along the whole corridor and bend nearby streamlines together.
    private static void wind(ImpactCanvas c, double t, long seed) {
        Vec3 dir = c.dir();
        Vec3 fwd = new Vec3(dir.x,0,dir.z).normalize();
        if (fwd.lengthSqr()<.01) fwd = new Vec3(0,0,1);
        Vec3 right = new Vec3(-fwd.z,0,fwd.x);
        double env = ease(0,.08,t)*(1-ease(.78,1,t));
        int count = min(118, max(21,c.count(118)));
        for (int i=0;i<count;i++) {
            int k = i*16;
            double speed = 2.16+noise(seed,k)*1.79;
            double u = fract(t*speed+noise(seed,k+1));
            double x = u*30-3.5;
            double lateral = (noise(seed,k+2)-.5)*16;
            double spin = noise(seed,k+3)*TAU;
            double altitude = noise(seed,k+4);
            double size = .67+noise(seed,k+5);
            double weight = env*sin(PI*u);
            Vec3 last = null;
            for (int j=0;j<6;j++) {
                double v = j*.2;
                double along = x-v*5.2*size;
                double front = .27*along-16*t+.17*lateral;
                double eddy = front*1.81+spin+.28*sin(4*front);
                double shift = lateral+1.66*sin(front)+.9*cos(eddy);
                double rise = .25+altitude*altitude*(2.7+1.68*sin(front)+1.24*(1+sin(eddy)));
                Vec3 pos = fwd.scale(along).add(right.scale(shift)).add(0,rise,0);
                if (j==0) {
                    boolean dust = rise<1.48;
                    c.puff(pos,2.13*size,(dust?.74:1.14)*size,.44*sin(eddy),
                            dust?0xa59d8c:0xc9d5d5,weight*(dust?.36:.23),i&3);
                    if (i%4==0) {
                        Vec3 chord = fwd.scale(.19).add(0,.12*sin(78*t+spin),0);
                        Vec3 cross = right.scale(.086*cos(59*t+i)).add(0,.075*sin(59*t+i),0);
                        c.quad(pos.subtract(chord),pos.add(cross),pos.add(chord),pos.subtract(cross),
                                i%3==0?0xb69153:0x67503a,weight);
                    }
                } else {
                    double w = weight*(1.09-v)*size;
                    c.plume(last,pos,.94*size,.51*size,0xd6e0dd,.57*w,(i+j)&3);
                    if (i%4==1) c.line(last,pos,.035*size,0xf3f6ee,.47*w);
                }
                last = pos;
            }
        }
    }

    // Convection: dark smoke expands downwind behind the flames, then the
    // bright combustion zone fragments into progressively colder lofted sparks.
    private static void fire(ImpactCanvas c, double t, long seed, double size, boolean block) {
        double burn = ease(.13,.49,t)*(1-ease(.58,.88,t));
        double smoke = ease(.11,.37,t)*(1-ease(.84,1,t));
        double breeze = TAU*noise(seed,276);
        int count = min(84,max(17,c.count(84)));
        for (int i=0;i<count;i++) {
            double u = fract(t*(1.42+noise(seed,i)*.63)+noise(seed,i+111));
            double twist = TAU*noise(seed,i+316)+3.4*u;
            double r = (.32+u*1.93)*noise(seed,i+424);
            Vec3 pos = polar(twist,r,1.26+u*8.6).add(polar(breeze,u*u*3.42,0));
            double wide = size*(.57+u*1.87);
            c.puff(pos,wide,wide*.89,twist+u*1.3,u<.25?0x78412b:i%4==1?0x645b54:0x292728,
                    .56*smoke*sin(PI*u),i&3);
        }
        int flames = min(45,max(12,c.count(45)));
        for (int i=0; i<flames && burn>.01; i++) {
            int k = i*13;
            double a = noise(seed,k)*TAU;
            double radial = sqrt(noise(seed,k+1));
            double time = t*(24+noise(seed,k+2)*10)+a;
            double power = .8+.21*sin(time)+.13*cos(time*1.73);
            double h = size*burn*power*(5.7-3.3*radial+noise(seed,k+3)*1.44);
            double radius = size*(.28+radial*1.68)*(.5+.5*burn);
            Vec3 foot = polar(a,radius,block ? .085 : .18+.42*noise(seed,i+81));
            Vec3 last = foot;
            double w = (.69+noise(seed,k+4)*.9)*size;
            double alpha = burn*(.71+.29*power)*(block ? .86 : .42);
            c.puff(foot,w,.63,0,0xe4440c,alpha*.54,i&3);
            for (int j=1;j<=5;j++) {
                double u = j*.2;
                double curl = time-5.6*u+.48*sin(u*14-time);
                Vec3 pos = polar(a,radius*(1-.46*u),.08+h*u)
                        .add(polar(curl,.13+.29*u,0)).add(polar(breeze,u*u*.88,0));
                double width = w*(1.23-u)*(.97+.24*cos(curl*1.34));
                c.plume(last,pos,width*2.1,width*1.34,j<3?0xff7112:0xe93408,alpha,(i+j)&3);
                c.plume(last,pos,width*.86,width*.44,j<3?0xffedb0:0xffac34,
                        alpha*(1.16-.59*u),(i+j+2)&3);
                if (j==2 || j==4) c.puff(pos,width*.71,width*.84,curl,
                        j==2?0xffb124:0xee560b,.54*alpha,(i+j)&3);
                last = pos;
            }
        }
        double glow = ease(.04,.17,t)*(1-ease(.86,1,t));
        int embers = min(156,c.count(156));
        for (int i=0;i<embers;i++) {
            double f = fract(t*(2.5+noise(seed,i+183)*2.7)+noise(seed,i+600));
            double a = TAU*noise(seed,i+378)+f*1.35;
            double speed = 3.5+noise(seed,i+714)*8.9;
            Vec3 at = polar(a,(.5+noise(seed,i)*1.3)*(1+f),.22+speed*f-4.2*f*f)
                    .add(polar(breeze,2.8*f*f,0));
            double light = glow*sqrt(sin(PI*f));
            c.line(at,at.add(polar(a-1,-.12,-.035*(speed-8.4*f))),.036,
                    f<.35?0xffde89:0xff7024,light);
            if (i%3==0) c.spark(at,.103,0xff8724,light*.67);
        }
    }

    // Backlight the rain below the cloud where the mesh emerges. A stepped
    // leader connects to the ground only as the head reaches the strike site.
    private static void storm(ImpactCanvas c, double t, long seed) {
        double env = ease(0,.09,t)*(1-ease(DIVE,.72,t));
        if (env<.01) return;
        double pulse = .35+.65*pow(max(0,cos(29*t)),6);
        int count = min(128,max(24,c.count(128)));
        for (int i=0;i<count;i++) {
            double a = TAU*noise(seed,i);
            double r = 2+noise(seed,i+311)*12;
            double lift = noise(seed,i+129);
            Vec3 base = CLOUD.add(polar(a+t*.32,r,5*lift-1.7));
            double size = 2.6+3.6*noise(seed,i+505);
            c.puff(base,size*1.5,size*.62,.29*sin(a),i%6==0?0x8baac5:0x243342,
                    env*(i%6==0?pulse:.53),i&3);
            double fall = fract(2.91*t+noise(seed,i+177));
            Vec3 rain = base.add(2*fall,-25*fall,fall);
            c.line(rain,rain.add(.126,-1.52,.063),.028,0xc4daeb,.49*env*sin(PI*fall));
        }
        for (int i=0;i<min(10,c.count(10));i++) {
            Vec3 fork = CLOUD.add(polar(i*2.4,8+9*noise(seed,i),-2*noise(seed,i+33)));
            arc(c,CLOUD,fork,seed+i*33L,18,.124,env*(.25+.65*pow(max(0,cos(t*42+i)),6)));
        }
        double lead = ease(.39,DIVE,t);
        if (lead>.001) {
            Vec3 end = CLOUD.scale(1-lead);
            arc(c,CLOUD,end,seed,41,.22+.21*lead,env*lead);
            c.puff(end,2.82,3.32,.1,0xa7d4ff,.73*env*lead,2);
        }
    }

    private static void arc(ImpactCanvas c, Vec3 from, Vec3 to, long seed, int n, double width, double alpha) {
        Vec3 last = from;
        double scale = from.distanceTo(to)*.12;
        double a = noise(seed,52)*TAU;
        for (int j=1;j<=n;j++) {
            double u = j/(double)n;
            double bend = scale*sin(PI*u);
            Vec3 at = from.lerp(to,u).add(polar(a,bend*(sin(u*12+a)+.84*noise(seed,j)),
                    bend*.45*(noise(seed,66+j)-.5)));
            double w = width*(1-.67*u);
            c.line(last,at,w*1.68,0x7fbfff,.53*alpha);
            c.line(last,at,w*.52,0xf4fcff,alpha);
            last = at;
        }
    }

    // Return stroke followed by a short-lived blast of dust and ionised vapour.
    // Longer terrain-following snakes are drawn by CalligraphyLightningVfx.
    private static void discharge(ImpactCanvas c, double t, long seed, double extent) {
        double fade = 1-ease(.72,1,t);
        double flash = 1-ease(0,.18,t);
        if (flash>.01) {
            arc(c,CLOUD,Vec3.ZERO,seed,41,.44,flash);
            c.spark(new Vec3(0,.77,0),2.2,0xe5f6ff,.9*flash);
        }
        int count = min(92,max(22,c.count(92)));
        for (int i=0;i<count;i++) {
            double a = TAU*noise(seed,i);
            double r = (.37+.63*noise(seed,i+102))*extent;
            double u = ease(0,.53,t);
            Vec3 v = polar(a,r*(1-pow(1-u,3)),.16+u*(.19+1.62*noise(seed,i+256)));
            c.puff(v,1.49+u,1.21+u*.58,a+t*2,flash>.4?0xb4d2e6:0x6c7373,
                    .22*fade*ease(0,.045,t)*(1-ease(.29,.69,t)),i&3);
            double jump = fract(t*(1.62+noise(seed,i+450))+noise(seed,i+351));
            Vec3 mote = polar(a,r*.72*jump,.16+(4+6*noise(seed,i+66))*jump*(1-jump));
            c.line(mote,mote.add(polar(a,-.19,.42*(2*jump-1))),.045,0xb4d8ee,fade*sin(PI*jump));
        }
        int branches = min(11,max(3,c.count(11)));
        for (int i=0;i<branches;i++) {
            double a = TAU*noise(seed,277+i);
            double pulse = fract(t*86/8+noise(seed,i+420));
            double r = extent*(.16+.53*noise(seed,66+i))*ease(0,.18,t);
            Vec3 base = polar(a,r,.18);
            Vec3 end = base.add(polar(a+.64,1.38+3.6*noise(seed,i+287),.34+noise(seed,i+154)));
            arc(c,base,end,seed+83*i,12,.106,fade*(1-pulse*pulse));
            c.puff(base,.86,.47,a,0x9dd1ff,.61*fade*(1-pulse),i&3);
        }
    }
}

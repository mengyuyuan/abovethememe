package com.abovethememe.client.longji;

import com.abovethememe.core.longji.CarriageMotion;
import com.abovethememe.core.longji.CarriageMotion.Frame;
import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;

/** All light is emitted in the existing additive pass. No particles, entities or persistent
 * renderer state are allocated per trail. Distances below are in blocks. */
final class CarriageWake {
    private final Vector3f[] base=new Vector3f[9], muzzle=new Vector3f[9];
    private final double[] phase=new double[9], size=new double[9];
    private final boolean close;
    private final Vector3f eye,normal=new Vector3f(),span=new Vector3f(),dir=new Vector3f();
    private GhostMesh.Vertex out;

    CarriageWake(Vector3f eye,boolean close) {
        this.eye=eye;
        this.close=close;
    }

    void runner(int i,Vector3f hips,Vector3f chin,double beat,double emerge) {
        base[i]=hips;
        muzzle[i]=chin;
        phase[i]=beat;
        size[i]=emerge;
    }

    void emit(GhostMesh.Vertex out,CarriageMotion path,Frame f,float partial,double age,boolean giant) {
        this.out=out;
        for(int i=0;i<9;i++) if(base[i]!=null) {
            double appear=Math.sin(Math.PI*size[i]);
            if(i==8) crown(f,appear);
            if(close || i==8) streamer(i,f,appear);
        }
        if(!close) return;
        double speed=f.pace();
        double flash=Math.max(f.land(),Math.max(0,f.surge()));
        if(age<16 || flash>.025) {
            // Wave sheets at the runners' feet. A second, wider compression wave on landing.
            double u=age<16?age/16:1-flash;
            double r=.61+4.24*u, strength=Math.sin(Math.PI*u);
            for(int s=-1;s<=1;s+=2) {
                Vector3f a=null;
                for(int j=0;j<=18;j++) {
                    double q=j/18., phi=q*2.51+.3;
                    Vector3f b=vec(s*r*Math.sin(phi),.17+.21*u*Math.sin(q*5),r*Math.cos(phi)-1.41);
                    if(a!=null) line(a,b,.076+.54*u,0xffc373,.94*strength*Math.sin(Math.PI*q));
                    a=b;
                }
            }
        }
        for(int s=-1;s<=1;s+=2) {
            int count=Math.min(19,path.length());
            double spread=giant?1.51:1.24;
            if(speed>.024 && count>1) {
                Vector3f a=null;
                for(int j=0;j<count;j++) {
                    double q=j/(count-1.);
                    Vector3f b=path.wake(j,partial,s*(spread+.38*q),giant?.57:.27,giant?-3.52:-2.81);
                    b.y+=.28f*(float)(q*Math.sin(5*q-f.phase())+q*q);
                    if(a!=null) {
                        double k=(1-q*q)*speed;
                        line(a,b,.84-.37*q,0x3ac9bc,.51*k);
                        line(a,b,.126-.089*q,0xffcd74,1.42*k);
                    }
                    a=b;
                }
            }
            for(int j=0;j<27;j++) {
                double q=fract(age*(.033+.003*(j%7))+j*.6181), energy=Math.max(speed,flash);
                if(energy<.025) break;
                double dx=s*(spread+q*(.36+.95*Math.cos(j*35.7)))+f.lean()*q*q*1.7;
                double dy=.17+.23*Math.sin(j*4.5)+q*q*(1.26+.77*Math.sin(j));
                double dz=1.44-q*(3+6.39*speed);
                var a=vec(dx,dy,dz);
                var b=vec(dx+.11*s*q,dy+.24*q,dz-.11-.76*speed*(1-q));
                line(a,b,.051+.062*q,j%3==0?0x78ffeb:0xffba52,1.39*energy*(1-q*q));
            }
        }
    }

    /** A broken solar disc just behind the leader. The inner arcs advance against the rim. */
    private void crown(Frame f,double appear) {
        Vector3f hub=base[8];
        double r=(1.84+appear*.72+.22*f.pace())*size[8];
        for(int arc=0;arc<(close?2:1);arc++) {
            Vector3f a=null;
            int n=close?108:54;
            for(int j=0;j<=n;j++) {
                double q=(double)j/n;
                double phi=6.2831853*q+f.phase()*(arc==0?.078:-.145);
                double rad=r*(arc==0?1:.871);
                double x=rad*Math.cos(phi),y=rad*Math.sin(phi);
                var b=vec(hub.x+x,hub.y+1.61+y,hub.z+.46+x*(.39+f.turn()*.41)-y*.22);
                int div=n/9;
                if(a!=null && j%div!=0 && (arc==0 || j%div>div/2)) {
                    line(a,b,arc==0?.139:.073,0xffb34c,.91+.32*appear);
                    if(close && arc==0) line(a,b,.43,0xff933b,.23);
                }
                if(j>0 && j%div==0) {
                    var tip=vec(b.x+x*.134,b.y+y*.134,b.z);
                    line(b,tip,.16,0xffed9c,1.21);
                }
                a=b;
            }
        }
    }

    private void streamer(int i,Frame f,double appear) {
        double beat=phase[i], pace=f.pace(), grow=size[i], side=i%2==0?-1:1;
        var kind=Procession.kind(i);
        int c=mix(kind.trim,kind.fire,i==8?.69:.32);
        int strands=i==8?3:1;
        for(int k=0;k<strands;k++) {
            var a=muzzle[i];
            int n=close?18:9;
            for(int j=1;j<=n;j++) {
                double q=j/(double)n, u=Math.min(1,q*1.44);
                double phi=beat*1.24-q*6.74+k*2.094;
                double spread=(.47+.31*pace+.32*appear)*Math.sin(q*2.65)*grow;
                double x=lerp(muzzle[i].x,base[i].x,u)+spread*(side+Math.sin(phi))+q*q*f.lean()*1.38;
                double y=lerp(muzzle[i].y,base[i].y,u)+spread*Math.cos(phi)+.47*q;
                double z=lerp(muzzle[i].z,base[i].z,u)-q*(1.6+3.12*pace+2*appear);
                var b=vec(x,y,z);
                double strength=(.31+.59*pace+.58*appear)*Math.sin(q*Math.PI)*grow;
                line(a,b,.093+.096*(1-q),c,strength);
                if(i==8 || appear>.24) line(a,b,.58,c,strength*.28);
                a=b;
            }
        }
    }

    private void line(Vector3f a,Vector3f b,double width,int rgb,double brightness) {
        if(brightness<.015) return;
        normal.set(a).lerp(b,.5f).negate().add(eye);
        float d=normal.lengthSquared();
        if(d<.52f) return;
        normal.normalize();
        normal.cross(dir.set(b).sub(a),span);
        if(span.lengthSquared()<.000001f) return;
        span.normalize((float)(width*.5));
        double v=brightness*Math.min(1,(d-.52)*.5);
        int r=Math.min(255,(int)((rgb>>16)*v)),g=Math.min(255,(int)(((rgb>>8)&255)*v)),
                blue=Math.min(255,(int)((rgb&255)*v));
        for(int j=0;j<4;j++) {
            Vector3f p=j==1||j==2?b:a;
            int s=j<2?-1:1;
            out.emit(p.x+span.x*s,p.y+span.y*s,p.z+span.z*s,r,g,blue,255,
                    .526f,.5f-.31f*s,normal.x,normal.y,normal.z);
        }
    }

    private static double lerp(double a,double b,double q) { return a+(b-a)*q; }
    private static double fract(double f) { return f-Math.floor(f); }
    private static Vector3f vec(double x,double y,double z) { return new Vector3f((float)x,(float)y,(float)z); }
}

package com.abovethememe.client.vfx;

/**
 * Secondary geometry of the six Concept Knife forms. Local axes: edge, cut normal, travel.
 * Every scintilla is evaluated analytically, so the cut looks the same at low and high fps.
 * This class deliberately has no game or GL dependencies.
 */
public final class ConceptCutMesh {
    @FunctionalInterface public interface Sink {
        void vertex(float x, float y, float z, int rgb, float alpha);
    }

    private static final float TAU = (float)(2*Math.PI);
    private static final int DARK = 0x090716, ICE = 0xD9FAFF, GOLD = 0xFFE3A1;
    private final Sink sink;
    private final int tint, seed;
    private final float t, open, light, detail;

    private ConceptCutMesh(Sink sink, float time, int rgb, int seed, float detail) {
        this.sink = sink;
        t = time;
        tint = rgb & 0xFFFFFF;
        this.seed = seed;
        this.detail = detail;
        open = 1 - (float)Math.pow(1 - Math.min(time*2.9f,1),3);
        light = (0.45f + 0.55f*s(0,.07f,t))*(1-s(.42f,1,t));
    }

    public static void draw(Sink sink, int style, float time, int rgb, int seed, float quality) {
        if (style < 0 || style > 5 || !(time >= 0 && time < 1) || !Float.isFinite(quality)) return;
        var m = new ConceptCutMesh(sink, time, rgb, seed, Math.max(.25f,Math.min(1,quality)));
        switch (style) {
            case 0 -> { m.fissure(.075f,1,.8f); m.splinters(23,1); }
            case 1 -> { m.fissure(.57f,1.1f,1); m.fissure(-.57f,1.1f,1); m.splinters(34,1.1f); }
            case 2 -> { m.orbits(); m.fissure(-.21f,.96f,.6f); m.splinters(18,.72f); }
            case 3 -> m.chronometer();
            case 4 -> { m.fold(); m.fissure(1.48f,1.04f,.64f); }
            case 5 -> { m.horizon(); m.fissure(.03f,1.48f,1.22f); m.splinters(48,1.35f); }
        }
    }

    private float unit(int i) {
        int x = seed + i * 0x9E3779B9;
        x = (x ^ x >>> 16) * 0x7FEB352D;
        x = (x ^ x >>> 15) * 0x846CA68B;
        return ((x ^ x >>> 16) & 0xFFFFFF) / 16777216f;
    }
    private static float c(float v) { return (float)Math.cos(v); }
    private static float sn(float v) { return (float)Math.sin(v); }
    private static float s(float a, float b, float t) {
        float v = Math.max(0,Math.min(1,(t-a)/(b-a)));
        return v*v*(3-2*v);
    }
    private void v(float x, float y, float z, int rgb, float a) {
        sink.vertex(x,y,z,rgb, Math.max(0,Math.min(1,a*light)));
    }
    private void line(float x, float y, float z, float X, float Y, float Z, float w, int rgb, float a) {
        float dx=X-x, dy=Y-y, k=w/(float)Math.sqrt(dx*dx + dy*dy + .0000001f);
        float u=-dy*k, b=dx*k;
        v(x-u,y-b,z,rgb,a); v(X-u,Y-b,Z,rgb,a); v(X+u,Y+b,Z,rgb,a); v(x+u,y+b,z,rgb,a);
    }

    // A black seam opens behind a travelling point. The two spectral lips separate out of the cut plane.
    private void fissure(float angle, float reach, float power) {
        float cos=c(angle), sin=sn(angle);
        float left = -.92f + s(.46f,1,t)*1.66f;
        float right = -.66f + 1.68f*open;
        float px=0, py=0, pz=0, pw=0;
        int n = 14 + (int)(detail*24);
        for (int i=0; i<=n; i++) {
            float u=i/(float)n, x=(left + (right-left)*u)*reach;
            float bell=Math.max(0,sn(u*TAU*.5f));
            float y=.055f*(1-x*x)+.022f*(unit(i+52)-.5f)*bell*power;
            float X=x*cos-y*sin, Y=x*sin+y*cos, Z=-.04f + .14f*x*x + .035f*sn(u*TAU);
            float w=power*bell*(.016f+.036f*(1-s(.29f,.82f,t)))*(.82f+unit(i)*.32f);
            if (i>0) {
                for (int sign=-1;sign<=1;sign+=2) {
                    float ax=px-sign*sin*pw, ay=py+sign*cos*pw, az=pz+sign*pw*.64f;
                    float bx=X-sign*sin*w, by=Y+sign*cos*w, bz=Z+sign*w*.64f;
                    int edge=sign==1 ? tint : ICE;
                    v(px,py,pz,DARK,.98f); v(X,Y,Z,DARK,.98f);
                    v(bx,by,bz,DARK,.86f); v(ax,ay,az,DARK,.86f);
                    v(ax,ay,az,edge,.58f); v(bx,by,bz,edge,.58f);
                    v(bx-sign*sin*w*2,by+sign*cos*w*2,bz,edge,0);
                    v(ax-sign*sin*pw*2,ay+sign*cos*pw*2,az,edge,0);
                    line(ax,ay,az,bx,by,bz,.0046f*power,edge,.99f);
                }
                if (i%5==2 && bell>.2f) {
                    float d = (i%2==0?1:-1)*bell*(.08f+unit(i+34)*.21f)*power;
                    float fx=X-d*sin+d*.36f*cos, fy=Y+d*cos+d*.36f*sin;
                    line(X,Y,Z,fx,fy,Z-.07f,.004f,ICE,.93f);
                    line(fx,fy,Z-.07f,fx-d*.48f*sin-.04f,fy+d*.48f*cos,Z-.13f,.002f,tint,.76f);
                }
            }
            px=X; py=Y; pz=Z; pw=w;
        }
        float flare=(.12f+.13f*(1-open))*(1-s(.18f,.45f,t));
        if (flare>0) {
            line(px-sin*flare,py+cos*flare,pz,px+sin*flare,py-cos*flare,pz,.005f,ICE,1);
            line(px-.13f*cos,py-.13f*sin,pz,px+.13f*cos,py+.13f*sin,pz,.006f,0xFFFFFF,1);
        }
    }

    // Spinning glass with a bright edge and a shaded triangular facet. Ballistic fall after the initial burst.
    private void splinters(int amount,float scale) {
        for (int i=0;i<(int)(amount*detail);i++) {
            float p=Math.max(0,t-unit(5*i)*.19f);
            if (p<=0) continue;
            float f=1-(1-p)*(1-p), sign=i%2==0 ? -1:1;
            float x=(unit(5*i+1)*2-1)*(.6f+f*.64f)*scale;
            float y=(sign*(.17f+unit(5*i+2)*.64f)*f-.3f*p*p)*scale;
            float z=(unit(5*i+3)*2-1)*f*.68f;
            float spin=unit(5*i+4)*TAU + sign*p*6;
            float size=(.023f+.069f*unit(i+8))*(1-p*.65f);
            float dx=c(spin)*size, dy=sn(spin)*size;
            float k=.25f*c(spin*1.6f);
            v(x-dx,y-dy,z,DARK,.68f); v(x+dy*k,y-dx*k,z+size*.46f,tint,.81f);
            v(x+dx,y+dy,z,ICE,.94f); v(x-dy*k,y+dx*k,z-size*.27f,DARK,.72f);
            line(x-dx,y-dy,z,x+dx,y+dy,z,.0028f,i%3==0?ICE:tint,.92f);
        }
    }

    private void orbits() {
        for (int orbit=0;orbit<3;orbit++) {
            float tilt=orbit*1.0472f-.9f, a0=(orbit==1?-1:1)*(.7f*open+t*.76f)+orbit*2.1f;
            float rad=(.38f+.4f*open)*(1-orbit*.11f);
            int count=12+(int)(detail*18);
            for(int i=0;i<count;i++) {
                float a=a0+TAU*i/count, b=a+TAU*(i%5==4?.34f:.86f)/count;
                float r=rad+(i%5==4?.08f*s(.16f,.63f,t):0);
                float x=r*c(a), y=r*sn(a), X=r*c(b), Y=r*sn(b);
                float f=c(tilt), g=sn(tilt);
                line(x*f,y,x*g,X*f,Y,X*g,.005f,orbit==1?GOLD:tint,.9f);
                if(i%5==0) {
                    line(x*f*.95f,y*.95f,x*g*.95f,x*f*1.11f,y*1.11f,x*g*1.11f,.009f,ICE,1);
                }
            }
        }
    }

    private void chronometer() {
        // Clock hands race backwards, both arrest, then the dial comes apart in alternating sectors.
        float snap=1-(float)Math.pow(1-s(0,.33f,t),3);
        float split=s(.47f,.95f,t), rad=.31f+open*.55f;
        int steps=detail>.55f?60:36;
        for(int i=0;i<steps;i++) {
            boolean main=i%(steps/12)==0;
            float offset=(i/(steps/12)%2==0?-1:1)*split;
            float a=TAU*i/steps+.46f*(1-snap)+offset*.12f, b=a+TAU*.92f/steps;
            float r=rad+offset*.075f, f=c(a), g=sn(a), z=offset*.31f+g*.15f;
            line(f*r,g*r,z,r*c(b),r*sn(b),z,.0042f,tint,.9f);
            float inner=r-(main?.136f:.046f);
            line(f*inner,g*inner,z,f*r,g*r,z,main?.012f:.0033f,main?GOLD:ICE,.93f);
            if(main) line(f*(r+.035f),g*(r+.035f),z,f*(r+.064f),g*(r+.064f),z,.006f,ICE,1);
        }
        for (int j=0;j<2;j++) {
            float a=(j==0?1.17f:-.68f)+(1-snap)*(j==0?5.4f:2.7f);
            float x=c(a)*rad, y=sn(a)*rad, k=j==0?.89f:.62f;
            line(-x*.19f,-y*.19f,-.01f,x*k,y*k,.08f,.018f,DARK,.86f);
            line(-x*.19f,-y*.19f,-.01f,x*k,y*k,.08f,.007f,j==0?ICE:GOLD,.99f);
        }
        if(split>0) splinters(20,1);
    }

    private void fold() {
        for(int i=0;i<6;i++) {
            float p=Math.max(0,Math.min(1,(t-i*.032f)*1.23f));
            if (p==0) continue;
            float a=TAU*.125f+p*.97f+i*.12f;
            float r=.95f*(1-p*p)*(.52f+.48f*open)+.06f;
            float z=.7f-i*.28f;
            for(int k=0;k<4;k++) {
                float b=a+k*TAU*.25f, x=r*c(b), y=r*sn(b);
                line(x,y,z,-y,x,z,.006f,i%2==0?tint:ICE,.94f);
                line(x,y,z,x*.90f,y*.90f,z-.25f,.003f,tint,.58f);
            }
        }
    }

    private void horizon() {
        int n=7+(int)(detail*9);
        for(int i=-n;i<=n;i++) {
            float x=i*1.35f/n;
            float phase=s(0,.31f,t-.055f*(x+1.35f));
            if (phase<=0) continue;
            float h=(.12f+unit(i+48)*.54f)*phase*(1-s(.44f,.98f,t));
            for(int sign=-1;sign<=1;sign+=2){
                float y=sign*h, z=unit(i+58)*.3f;
                float w=.57f/n;
                v(x-w,0,z,tint,.40f); v(x+w,0,z,tint,.4f);
                v(x+w+.18f*y,y,z-.21f,tint,0); v(x-w+.18f*y,y,z-.21f,tint,0);
                line(x-w,0,z,x-w+.14f*y,y*.8f,z-.17f,.002f,ICE,.74f);
            }
        }
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.client.vfx.BrushProfile;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Moving brush strokes, atmospheric falloff and the displaced ink in the author’s view. */
final class InkArt {
    static final int BLACK=0x121525, WORD=0xF0F2FA, FAINT=0xC9D4DF, RED=0xFFB280, LACQUER=0xAE4A32,
            JADE=0xA4F3F1, PALE=0xFFF8E7, GOLD=0xF4C996, GOLDLIGHT=0xFFE3AE;
    private InkArt() {}

    static void box(ThreadCanvas c,float x,float y,float w,float h,int rgb,float alpha) {
        if (w<=0 || h<=0 || alpha<=.004f) return;
        int col=color(rgb,alpha);
        c.quad(x,y,x,y+h,x+w,y+h,x+w,y,col,col,col,col);
    }

    static void dot(ThreadCanvas c,float x,float y,float radius,int rgb,float a) {
        if (a<.01f) return;
        int col=color(rgb,a);
        float u=x+radius,v=y;
        for (int i=1;i<=12;i++) {
            float angle=-i*.5235988f,dx=x+radius*cos(angle),dy=y+radius*sin(angle);
            c.quad(x,y,u,v,dx,dy,x,y,col,col,col,col);
            u=dx;
            v=dy;
        }
    }

    static void ring(ThreadCanvas c,float x,float y,float radius,float progress,float width,int ink,float a) {
        float u=x+radius,v=y;
        for (int i=1;i<=42;i++) {
            float t=i/42f,q=t*progress*6.283185f;
            float r=radius+sin(q*5)*.24f+sin(q*3)*.27f;
            float px=x+r*cos(q),py=y+r*sin(q)*.92f;
            c.line(u,v,px,py,width*(.7f+.35f*sin(t*4.4f)),ink,a*(1-.72f*t*t));
            u=px; v=py;
        }
    }

    static void brush(ThreadCanvas c,float x,float y,float u,float v,float w,int ink,float a) {
        float dx=u-x,dy=v-y;
        if (a<=.01f || dx*dx+dy*dy<.12f) return;
        float oldX=x,oldY=y;
        for (int i=1;i<=18;i++) {
            float t=i/18f, px=x+dx*t,py=y+dy*t+w*(.2f*sin(t*5)+.04f*sin(t*18));
            float weight=w*(.28f+.72f*sin((float)Math.PI*(.15f+t*.85f)));
            c.fade(oldX,oldY,px,py,weight,ink,a,a*(1-.32f*t*t));
            if (i>5) c.fade(oldX,oldY+weight*.63f,px,py+weight*.61f,.31f,ink,a*.45f,a*.28f);
            oldX=px;oldY=py;
        }
        dot(c,x,y,w*.46f,ink,.87f*a);
    }

    static void seal(ThreadCanvas c,float x,float y,String mark,int ink,float a) {
        veil(c,x,y,15,11,INK,a*.85f);
        c.center(mark,x,y,ink==BLACK?FAINT:ink,a);
        brush(c,x-5,y+7,x+5,y+6,1.14f,ink,.94f*a);
    }

    static void tip(ThreadCanvas c,float x,float y,float amount,float a,int side) {
        // Orthographic silhouette of the held brush, small enough to leave the words legible.
        float lean=.55f*side, lift=.835f;
        float unit=(39-5*amount)/22.86f;
        float nx=lift*unit*1.46f,ny=lean*unit*1.46f;
        c.fade(x+1,y+2,x+lean*36+2,y-lift*36+2,3.5f,BLACK,.26f*a,.03f);
        for(int i=1;i<BrushProfile.size();i++) {
            var start=BrushProfile.get(i-1);
            var end=BrushProfile.get(i);
            if(start.y()==end.y() || start.y()==18.53f) continue;
            float s0=(19.08f-start.y())*unit,s1=(19.08f-end.y())*unit;
            float x0=x+lean*s0,y0=y-lift*s0,x1=x+lean*s1,y1=y-lift*s1;
            float w0=start.radius(),w1=end.radius();
            int first=color(start.color(),a),last=color(end.color(),a);
            c.quad(x0-nx*w0,y0-ny*w0,x0+nx*w0,y0+ny*w0,x1+nx*w1,y1+ny*w1,x1-nx*w1,y1-ny*w1,
                    first,first,last,last);
        }
        c.fade(x+lean*7-.7f,y-lift*7,x+lean*24-.7f,y-lift*24,.55f,GOLDLIGHT,.82f*a,.21f*a);
        dot(c,x,y,.8f+amount,RED,a*(.6f+amount*.4f));
    }

    /** Soft light only behind the word. Never fills a rectangular menu over the world. */
    static void veil(ThreadCanvas c,float x,float y,float rx,float ry,int rgb,float a) {
        if(a<=.001f || rx<=0 || ry<=0) return;
        int centre=color(rgb,a),edge=color(rgb,0);
        float u=x+rx,v=y;
        for (int i=1;i<=20;i++) {
            float angle=-i*.31415927f;
            float px=x+rx*cos(angle),py=y+ry*sin(angle);
            c.quad(x,y,u,v,px,py,x,y,centre,edge,edge,centre);
            u=px; v=py;
        }
    }

    static void air(ThreadCanvas c,float w,float h,float x,float y,float a,boolean around) {
        c.shadeWorld(w,h,a*(around?.89f:.68f),0);
        // Keep the subject and its silhouette exposed to actual world light.
        float spread=around?.29f:.32f;
        veil(c,w*.16f,h*.46f,w*spread,h*.8f,INK,a*(around?.64f:.54f));
        veil(c,w*.84f,h*.49f,w*spread,h*.8f,INK,a*(around?.67f:.54f));
        veil(c,w*.5f,h*.01f,w*.71f,h*.20f,INK,.63f*a);
        veil(c,w*.5f,h*.94f,w*.7f,h*.22f,INK,.7f*a);
        for (int i=0;i<27;i++) {
            float seed=hash(i+9);
            float t=(seed+c.time*(.068f+.065f*hash(i+30)))%1f;
            float q=i*2.399963f+t*.34f;
            float r=w*(.015f+t*(.24f+.24f*hash(i+75)));
            float px=x+cos(q)*r+sin(c.time*1.6f+seed*8)*3,py=y+sin(q)*r*h/w-15*t;
            float alpha=a*sin(t*3.14159f)*(.28f+seed*.55f);
            c.splinter(px,py,q+.6f,1+seed*1.6f,.33f,seed+c.time*.12f,seed>.72f?GOLDLIGHT:PALE,alpha);
            if(i%6==0) c.glow(px,py,6,JADE,.15f*alpha);
        }
    }

    static float hash(int n) {
        int value=n*0x1f1f1f1f+0x72f8c947;
        value^=value>>>16;value*=0x45d9f3b;
        return (value&1023)/1023f;
    }

    /** One curved, tapering and fraying stroke. The ends always coincide with the word and the surface. */
    static void trace(ThreadCanvas c,float x,float y,float u,float v,float bend,float head,int ink,float a) {
        if(a<.015f || head<=0) return;
        float lastX=x,lastY=y;
        float dist=(float)Math.hypot(u-x,v-y);
        if(dist<1) return;
        for(int i=1;i<=27;i++) {
            float t=head*i/27f;
            float cross=sin(t*3.141593f)*(bend+sin(t*5.5f+c.time*1.7f)*2);
            float px=mix(x,u,t)-(v-y)*cross/dist,py=mix(y,v,t)+(u-x)*cross/dist;
            float alpha=a*(.12f+.88f*sin(.12f+t*2.9f));
            c.fade(lastX,lastY,px,py,.42f+t*t*.68f,ink,alpha,alpha);
            if(i%4==0) dot(c,px,py,.43f+t*.34f,ink,alpha);
            lastX=px;lastY=py;
        }
        c.glow(lastX,lastY,5.5f,ink,.48f*a);
    }

    static void sky(ThreadCanvas c,int w,int h,float power,boolean night,boolean storm,float a) {
        if (night||storm) {
            c.fade(w*.5f,0,w*.5f,h*.83f,w,night?0x090F28:0x1B2A3F,.83f*a,0);
            if (night) for(int i=0;i<52;i++) {
                float px=w*hash(i*7),py=h*hash(i+16)*.4f;
                float light=(.46f+.3f*sin(c.time*1.2f+i))*a;
                dot(c,px,py,.47f+hash(i+72)*.35f,PALE,light);
            }
        }
        for(int k=0;k<34;k++) {
            float speed=storm?.73f:.12f*(float)Math.sqrt(power);
            float f=(hash(k+3)+c.time*speed)%1f;
            float x=w*(.33f+hash(k+87)*.34f)-f*(storm?26:5);
            float y=h*(.1f+.75f*f);
            float light=sin(f*3.141593f)*a;
            if(storm) c.fade(x,y,x-2.8f,y+10,.64f,JADE,.0f,.63f*light);
            else c.splinter(x,y,f*6+k,1.3f,.49f,c.time+f,PALE,.56f*light);
        }
    }
}

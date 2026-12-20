package com.abovethememe.client.gui;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** A single filament runs from the pierced end of the leaf to one point on the recipient. */
final class PaperArt {
    private PaperArt() {}
    private static final int FOIL=0xF9D69E, ICE=0xB4E7FF, MIST=0x84A7F4;

    record Sheet(float cx,float cy,float scale,float roll,int side) {
        float x(float u,float v) { return cx+scale*(u+roll*v); }
        float y(float u,float v) { return cy+scale*(v-roll*u); }
        float eyeX() { return x(-side*35,0); }

        void edge(ThreadCanvas c,float u,float v,float a,float b,float width,int color,float opacity) {
            c.line(x(u,v),y(u,v),x(a,b),y(a,b),width*scale,color,opacity);
        }
        void leaf(ThreadCanvas c,float l,float r,float t,float b,int lt,int lb,int rb,int rt) {
            c.quad(x(l,t),y(l,t),x(l,b),y(l,b),x(r,b),y(r,b),x(r,t),y(r,t),lt,lb,rb,rt);
        }
    }

    static Sheet pose(int w,int h,int side,float t,float unfold) {
        float s=Math.min(w/470f,h/312f);
        return new Sheet(w*.5f+side*(Math.min(w*.278f,h*.493f)+s*1.85f*sin(t*1.17f)),
                h*.649f+s*(3.45f*sin(t*1.52f)+.8f*cos(t*2.51f)+15*(1-unfold)),s*(.83f+.17f*unfold),
                side*(.104f+.026f*sin(t*1.21f)),side);
    }

    /** Both ends fold into the eye of the thread. The eye itself never jumps on release. */
    static void sheet(ThreadCanvas c,Sheet p,float fold,float opacity) {
        if (opacity<.01f || fold>=1) return;
        float s=p.scale, eye=-p.side*35, a=opacity*(1-smooth((fold-.72f)/.28f));
        float flat=1-smooth(fold*1.3f), length=1-smooth((fold-.16f)/.84f);
        float l=mix(eye,-40,length),r=mix(eye,40,length);
        float height=16*flat+.49f*length;
        float leftTip=p.side>0?l:r,rightTip=p.side>0?r:l;
        float upper=-height, lower=height;
        int edge=color(ICE,.7f*a), dark=color(0x0C1329,a*.96f);
        int rim=color(FOIL,.95f*a), inner=color(0x263758,.97f*a);
        // A sliver of the pearl reverse is visible at the free edge.
        p.leaf(c,l+.8f*length,r+.8f*length,upper+1.15f*flat,lower+1.15f*flat,edge,dark,edge,edge);
        p.leaf(c,l,r,upper,lower,inner,dark,color(0x142540,.96f*a),color(0x394C70,.97f*a));
        float beam=.5f+.5f*cos(c.time*1.7f);
        for (int i=-1;i<=1;i+=2) {
            float y=i*height;
            p.edge(c,l,y,r,y,.54f,ICE,.76f*a);
            p.edge(c,leftTip,y,leftTip+p.side*13*length,y,.76f,FOIL,.95f*a);
            p.edge(c,rightTip,y,rightTip-p.side*6*length,y,.76f,FOIL,.9f*a);
            p.edge(c,rightTip,y,rightTip,y-i*4.4f*flat,.7f,FOIL,.95f*a);
            p.edge(c,leftTip,y,leftTip,y-i*4.4f*flat,.7f,FOIL,.95f*a);
            p.edge(c,eye,y*.83f,eye,i*4.8f*flat,.4f,FOIL,.5f*a);
        }
        // A tiny folded corner and a single gold eyelet, without a frame around the inscription.
        float tip=rightTip-7*p.side*length;
        c.quad(p.x(tip,upper),p.y(tip,upper),p.x(rightTip,upper+7*flat),p.y(rightTip,upper+7*flat),
                p.x(rightTip,upper),p.y(rightTip,upper),p.x(tip,upper),p.y(tip,upper),edge,rim,rim,edge);
        diamond(c,p.eyeX(),p.cy,3.15f*s,FOIL,a);
        c.glint(p.eyeX(),p.cy,s*(3.6f+beam+fold*7),FOIL,a);
        if (fold>.01f) {
            float x=mix(rightTip,eye,fold);
            c.glow(p.x(x,0),p.y(x,0),10*s,FOIL,a*fold);
        }
    }

    private static void diamond(ThreadCanvas c,float x,float y,float r,int rgb,float a) {
        c.line(x-r,y,x,y-r,r*.21f,rgb,a);
        c.line(x,y-r,x+r,y,r*.21f,rgb,a);
        c.line(x+r,y,x,y+r,r*.21f,rgb,a);
        c.line(x,y+r,x-r,y,r*.21f,rgb,a);
    }

    /** The preview and transfer share exactly the same path. Only its tension changes. */
    static Silk path(float x,float y,float u,float v,float scale,float time,float tension) {
        float slack=Math.min(Math.abs(x-u)*.139f,scale*17);
        return new Silk(x,y,u,v,slack*(.93f+.093f*sin(time*1.92f))*(1-tension));
    }

    /** A silver edge closes from the tips inward. Only a fresh graft leaves a gold knot. */
    static void closeSeam(ThreadCanvas c,float x,float y,float u,float v,float t,float s) {
        float z=smooth((t-.14f)/.46f),a=1-smooth((t-.68f)/.32f);
        var wire=path(x,y,u,v,s,c.time,z);
        c.silk(wire,smooth(t/.64f),1,0xded6ff,.83f*a,.86f*s,false,0);
        float cx=wire.atX(z),cy=wire.atY(z);
        c.glint(cx,cy,5*s,0xe7ecff,a);
        float open=1-smooth((t-.38f)/.46f);
        for(int side=-1;side<=1;side+=2) {
            float tip=12*s*open;
            float dx=3.4f*side*s*open;
            c.fade(u-tip*.46f,v+tip,u+dx,v,.94f*s,0xd2c5ff,0,a);
            c.fade(u+dx,v,u+tip*.46f,v-tip,.94f*s,0xe7ebff,a,0);
        }
        float shut=smooth((t-.52f)/.4f);
        c.glow(u,v,(5+8*shut)*s,0xc8bdff,.72f*a*shut);
        c.glint(u,v,(2+7*shut)*s,PEARL,a);
    }

    static void sew(ThreadCanvas c,float x,float y,float u,float v,float t,float a,
                    float scale,boolean preview,boolean compact) {
        if (a<.015f) return;
        float tight=preview ? 0 : smooth(t/.41f);
        float start=preview ? 0 : smooth((t-.31f)/.43f);
        float end=preview ? ease(t) : 1;
        var line=path(x,y,u,v,scale,c.time,tight);
        float head=preview ? end : smooth((t-.125f)/.50f);
        float size=scale*(compact?.68f:1);
        float pulse=preview ? .42f : smooth(t/.20f);
        // A feathered core and its rim share a centreline over the entire length.
        c.silk(line,start,end,INK,a*.56f,size*1.75f,false,0);
        c.silk(line,start,end,preview?SILVER:WARM,a,size*(preview?.76f:.96f),false,0);
        if (preview) {
            float f=c.time*.52f;
            head=f-(float)Math.floor(f);
        }
        if (head>=start && head<=end) {
            float px=line.atX(head),py=line.atY(head);
            float fire=preview ? .63f*sin(3.141593f*head) : pulse*(1-smooth((t-.57f)/.22f));
            c.silk(line,Math.max(start,head-.095f),head,PEARL,fire*a,size*1.13f,false,0);
            c.glow(px,py,size*(preview?4:9),preview?ICE:FOIL,fire*a*.69f);
            c.glint(px,py,size*(preview?2.8f:6.3f),PEARL,fire*a);
        }
        float hit=preview ? 0 : sin(3.141593f*smooth((t-.495f)/.47f));
        float px=line.atX(end),py=line.atY(end);
        c.glow(px,py,size*(5+hit*13),hit>.01f?FOIL:MIST,a*(.3f+.58f*hit));
        c.glint(px,py,size*(3.9f+.46f*sin(c.time*3)+hit*8),PEARL,a);
        if (hit>.01f) diamond(c,px,py,size*(3+4*hit),WARM,.82f*a*hit);
    }
}

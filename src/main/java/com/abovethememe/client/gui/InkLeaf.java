package com.abovethememe.client.gui;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Two translucent leaves behind the existing hit areas. The spine follows the actual column break. */
final class InkLeaf {
    private InkLeaf() {}

    static void show(ThreadCanvas c,InkLayout b,boolean spread,boolean index,float appear,float leave,
                     float turn,boolean backwards) {
        boolean low=AnomalyHud.reduced();
        float alpha=appear*(1-leave);
        if(alpha<=.01f) return;
        float extent=low?1:ease(appear)*(1-smooth(leave));
        float mid=b.mid(), hinge=index?b.columnX()-11:mid;
        float top=b.top()+(spread?20:3),bottom=b.bottom()+3;
        float lift=low?0:sin(c.time*1.46f)*1.35f;
        float depth=Math.min(9,b.half()*.04f);
        for(int side=-1;side<=1;side+=2) {
            float x0=hinge,yt=top,yb=bottom;
            for(int i=1;i<=16;i++) {
                float f=i/16f;
                float x=mix(hinge,mid+side*(b.half()+4),f*extent);
                float arch=(float)Math.sin(f*Math.PI*.94)*depth;
                float t=top-arch*.45f+(lift-3)*f, v=bottom-arch*.45f+(lift-5)*f;
                int seam=side<0?0x16171f:0x24232c;
                int dark=color(seam,(.47f-.18f*f)*alpha),light=color(0x161721,(.45f-.18f*f)*alpha);
                if(side>0) c.quad(x0,yt,x0,yb,x,v,x,t,dark,light,light,dark);
                else c.quad(x,t,x,v,x0,yb,x0,yt,dark,light,light,dark);
                float gleam=.35f+.16f*sin(f*5+c.time*.8f);
                c.line(x0,yt,x,t,.55f,PALE,alpha*gleam);
                c.line(x0,yb,x,v,.55f,GOLDLIGHT,alpha*gleam);
                c.line(x0,yb+1.5f,x,v+1.5f,.4f,FAINT,alpha*.25f);
                if(i==16) {
                    c.fade(x,t,x,v,.75f,PALE,.25f*alpha,.04f*alpha);
                    c.line(x,t,x-side*6,t+1,.75f,GOLDLIGHT,.62f*alpha);
                }
                x0=x; yt=t; yb=v;
            }
        }
        if(index || !spread) {
            c.fade(hinge,top,hinge,bottom,1.5f,INK,.8f*alpha,.32f*alpha);
            c.fade(hinge+1,top,hinge+1,bottom,.47f,GOLDLIGHT,.13f*alpha,.04f*alpha);
        }
        if(low || turn>=1 || turn<0) return;
        float side=backwards?-1:1, k=smooth(turn),curl=sin(k*3.141593f);
        float a=curl*.73f*alpha, edge=mid+side*b.half()*cos(k*3.141593f);
        float l=Math.min(mid,edge),r=Math.max(mid,edge);
        int paper=color(0xa59779,.28f*a),fold=color(0xd7ccb4,.44f*a);
        c.quad(l,top-12*curl,l,bottom-6*curl,r,bottom-8*curl,r,top-13*curl,paper,paper,fold,fold);
        c.fade(edge,top-14*curl,edge,bottom-9*curl,1.12f,GOLDLIGHT,.52f*a,.04f*a);
        c.fade(edge,top-14*curl,mid,top,.86f,GOLDLIGHT,.56f*a,.05f*a);
        c.glint(edge,top-14*curl,4,GOLDLIGHT,a);
    }
}

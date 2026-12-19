package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptBranch;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

/** All coordinates are in GUI pixels. Submit the glass and the silk together, then draw the lettering. */
final class ThreadCanvas {
    static final int PEARL = 0xF3FAFF, ICE = 0x96F3FF, GOLD = 0xFFDB9C, NIGHT = 0x070D1F;
    private static final float PI = (float)Math.PI;
    private final GuiGraphics gui;
    private final ThreadMesh mesh;
    private final List<Label> labels = new ArrayList<>();
    private final List<Prize> prizes = new ArrayList<>();
    private record Prize(ItemStack item,float x,float y,float scale) {}
    final Font font;
    final float time;
    private record Label(String value, float x, float y, int color) {}

    ThreadCanvas(GuiGraphics gui, Font font, long now) {
        this.gui = gui;
        this.mesh = new ThreadMesh(gui);
        this.font = font;
        time = Math.floorMod(now,600000L) * .001f;
    }

    static long clock() { return System.nanoTime()/1_000_000; }
    static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max,v)); }
    static float unit(float v) { return clamp(v,0,1); }
    static float ease(float t) { float x = 1-unit(t); return 1-x*x*x; }
    static float sin(float t) { return (float)Math.sin(t); }
    static float cos(float t) { return (float)Math.cos(t); }
    static float mix(float a, float b, float t) { return a + (b-a)*t; }
    static int color(int rgb, float alpha) { return (Math.round(unit(alpha)*255)<<24) | (rgb & 0xFFFFFF); }

    void submit() {
        mesh.submit();
        for (Label l : labels) {
            gui.pose().pushPose();
            gui.pose().translate(l.x,l.y,0);
            gui.drawString(font,l.value,0,0,l.color,true);
            gui.pose().popPose();
        }
        for (Prize p:prizes) {
            gui.pose().pushPose();
            gui.pose().translate(p.x,p.y,0);
            gui.pose().scale(p.scale,p.scale,1);
            gui.renderItem(p.item,-8,-8);
            gui.pose().popPose();
        }
    }

    void receipt(ItemStack item,float x,float y,float scale) {
        prizes.add(new Prize(item,x,y,scale));
    }

    void text(String value, float x, float y, int rgb, float opacity) {
        if (opacity > .025f && !value.isEmpty()) labels.add(new Label(value,x,y,color(rgb,opacity)));
    }

    void center(String value, float x, float y, int rgb, float opacity) {
        text(value,x - font.width(value)*.5f,y - 4,rgb,opacity);
    }

    String fit(String value, int width) {
        if (font.width(value) <= width) return value;
        return font.plainSubstrByWidth(value,Math.max(0,width-font.width("…"))) + "…";
    }

    void quad(float x0,float y0,float x1,float y1,float x2,float y2,float x3,float y3,int c0,int c1,int c2,int c3) {
        mesh.vertex(x0,y0,c0);
        mesh.vertex(x1,y1,c1);
        mesh.vertex(x2,y2,c2);
        mesh.vertex(x3,y3,c3);
    }

    void shade(float x, float y, float w, float h, int left, int right) {
        quad(x,y, x,y+h, x+w,y+h, x+w,y,left,left,right,right);
    }

    void line(float x,float y,float u,float v,float weight,int rgb,float alpha) {
        if (alpha <= .006f || weight <= 0) return;
        float dx = u-x, dy = v-y;
        float s = weight*.5f / (float)Math.sqrt(.00001f+dx*dx+dy*dy);
        float nx = -dy*s, ny = dx*s;
        int c = color(rgb,alpha);
        quad(x-nx,y-ny, x+nx,y+ny, u+nx,v+ny, u-nx,v-ny,c,c,c,c);
    }

    void gem(float x, float y, float r, int rgb, float alpha) {
        int c = color(rgb,alpha);
        quad(x,y-r, x-r,y, x,y+r, x+r,y, c,c,c,c);
    }

    void glow(float x, float y, float r, int rgb, float alpha) {
        if (alpha <= .008f || r <= 0) return;
        int c = color(rgb,alpha), edge = color(rgb,0);
        float px = x+r, py = y;
        for (int i=1; i<=12; i++) {
            float t = -i*(PI/6), u = x+cos(t)*r, v = y+sin(t)*r;
            quad(x,y,px,py,u,v,x,y,c,edge,edge,c);
            px = u; py = v;
        }
    }

    void spark(float x,float y,float r,int rgb,float alpha) {
        glow(x,y,r*2.1f,rgb,.38f*alpha);
        int c = color(PEARL,alpha), edge = color(rgb,0);
        quad(x-r,y, x,y+.85f, x+r,y, x,y-.85f,edge,c,edge,c);
        quad(x,y-r*1.4f, x-.75f,y, x,y+r*1.4f, x+.75f,y,edge,c,edge,c);
    }

    void arc(float cx,float cy,float r,float start,float length,float thickness,int rgb,float alpha) {
        int n = Math.max(2,(int)(Math.abs(length)*r/3));
        float x=cx+r*cos(start),y=cy+r*sin(start);
        for (int i=1; i<=n; i++) {
            float a=start+length*i/n, u=cx+r*cos(a), v=cy+r*sin(a);
            line(x,y,u,v,thickness,rgb,alpha);
            x=u; y=v;
        }
    }

    /** Fine silk with a travelling bead. All hit tests use this same curve. */
    record Silk(float x, float y, float u, float v, float bow, float turn) {
        Silk(float x,float y,float u,float v,float bow) { this(x,y,u,v,bow,1); }
        float atX(float t) { return mix(x,u,t); }
        float atY(float t) {
            float r=unit(t/turn);
            return mix(y,v,r*r*(3-2*r)) + 4*t*(1-t)*bow;
        }
        float at(float mx) { return unit((mx-x)/(Math.abs(u-x)<.01f?.01f:u-x)); }
        int steps(float length) { return (int)clamp((Math.abs(u-x)+Math.abs(v-y))*length/5,10,40); }

        // Return the first intersection along the pointer segment. The knots are for browsing.
        // Reject motion along the local tangent, including trips to and from the label.
        float crossing(float ax,float ay,float dx,float dy) {
            final float miss=Float.POSITIVE_INFINITY;
            if (Math.max(ax,ax+dx)<Math.min(x,u) || Math.min(ax,ax+dx)>Math.max(x,u)) return miss;
            float move=dx*dx+dy*dy;
            if (move<.0001f) return miss;
            float px=x,py=y;
            int n=steps(1);
            for (int i=1;i<=n;i++) {
                float t=(float)i/n, qx=atX(t), qy=atY(t), sx=qx-px, sy=qy-py;
                float det=dx*sy-dy*sx;
                if (det*det>.126f*move*(sx*sx+sy*sy)) {
                    float k=((px-ax)*sy-(py-ay)*sx)/det;
                    float s=((px-ax)*dy-(py-ay)*dx)/det;
                    float along=(i-1+s)/n;
                    if (k>=0 && k<=1 && s>=0 && s<=1 && along>.17f && along<.96f) return k;
                }
                px=qx;
                py=qy;
            }
            return miss;
        }

        float distance(float mx,float my) {
            if (mx<Math.min(x,u)-3 || mx>Math.max(x,u)+3 || Math.abs(u-x)<4) return Float.MAX_VALUE;
            float t=at(mx);
            float r=unit(t/turn);
            float dy=(v-y)*6*r*(1-r)/turn+4*(1-2*t)*bow;
            return Math.abs(atY(t)-my)/(float)Math.sqrt(1+dy*dy/((u-x)*(u-x)));
        }
    }

    void silk(Silk path, float begin, float end, int rgb, float alpha, float width, boolean pulse, float seed) {
        if (alpha <= .01f || begin>=end) return;
        int n = path.steps(end-begin);
        float x = path.atX(begin), y = path.atY(begin);
        for (int i=1; i<=n; i++) {
            float t = mix(begin,end,i/(float)n);
            float u = path.atX(t), v = path.atY(t);
            float a = alpha*(.74f+.26f*sin(PI*t));
            line(x,y,u,v,width+3.8f,rgb,a*.135f);
            line(x,y,u,v,width,rgb,a);
            x=u; y=v;
        }
        if (pulse) {
            float t=(time*(.35f+.07f*cos(seed*13))+seed)%1;
            if (t>begin && t<end) {
                float k = Math.max(begin,t-.09f);
                line(path.atX(k),path.atY(k),path.atX(t),path.atY(t),width+.3f,PEARL,alpha*.87f);
                spark(path.atX(t),path.atY(t),3.2f,rgb,alpha);
            }
        }
    }

    /** A feathered elliptical shadow. The outer rim is transparent even above bright snow or sky. */
    void mist(float x,float y,float rx,float ry,int rgb,float intensity) {
        if (intensity<.009f) return;
        float px=rx, py=0;
        int clear=color(rgb,0), inside=color(rgb,intensity), mid=color(rgb,intensity*.42f);
        for (int i=1;i<=16;i++) {
            float angle=-i*PI/8;
            float u=rx*cos(angle), v=ry*sin(angle);
            float ax=x+px*.47f,ay=y+py*.34f,bx=x+u*.47f,by=y+v*.34f;
            float cx=x+px*.72f,cy=y+py*.62f,dx=x+u*.72f,dy=y+v*.62f;
            quad(x,y,ax,ay,bx,by,x,y,inside,inside,inside,inside);
            quad(ax,ay,cx,cy,dx,dy,bx,by,inside,mid,mid,inside);
            quad(cx,cy,x+px,y+py,x+u,y+v,dx,dy,mid,clear,clear,mid);
            px=u; py=v;
        }
    }

    void wash(float x,float y,float w,float h,float opacity) {
        mist(x+w*.5f,y+h*.5f,w*.82f,h*.99f,NIGHT,opacity);
    }

    void orbit(float x,float y,float rx,float ry,float tilt,float start,float angle,int rgb,float a) {
        float ct=cos(tilt),st=sin(tilt),u=0,v=0;
        for (int i=0;i<=20;i++) {
            float t=i*.05f;
            float dx=rx*cos(start+angle*t),dy=ry*sin(start+angle*t);
            float px=x+dx*ct-dy*st,py=y+dx*st+dy*ct;
            if (i>0) line(u,v,px,py,.35f+t*.48f,rgb,a*t);
            u=px; v=py;
        }
        spark(u,v,2.4f,rgb,a);
    }

    void diamond(float x,float y,float r,int rgb,float alpha) {
        for(int i=0;i<4;i++) {
            float t=PI*i*.5f;
            line(x+cos(t)*r,y+sin(t)*r,x-sin(t)*r,y+cos(t)*r,.82f,rgb,alpha);
        }
    }

    void sigil(ConceptBranch kind,float x,float y,float r,int rgb,float alpha) {
        float q = r*.56f;
        switch (kind) {
            case SKILL -> {
                line(x-r,y+r,x+q,y-q,1.6f,rgb,alpha);
                line(x-q,y,x,y+q,1,rgb,alpha);
                line(x+q,y-q,x+r,y-r,.8f,PEARL,alpha);
            }
            case TRAIT -> {
                diamond(x,y,r,rgb,alpha);
                gem(x,y,r*.38f,PEARL,alpha);
            }
            case SOUND -> {
                for(int i=-2;i<=2;i++) {
                    float a=i==0?r:Math.abs(i)==1?q:q*.51f;
                    line(x+i*q,y-a,x+i*q,y+a,1.1f,rgb,alpha);
                }
            }
            case ACT -> {
                line(x-q,y-r,x+q,y,1.14f,rgb,alpha);
                line(x+q,y,x-q,y+r,1.14f,rgb,alpha);
                gem(x-q,y,1.1f,PEARL,alpha);
            }
            case EFFECT -> {
                spark(x,y,r,rgb,alpha);
                gem(x+q,y-q,1.1f,PEARL,alpha);
            }
            case FORM -> {
                diamond(x,y-q*.6f,r*.79f,rgb,alpha);
                line(x-r*.8f,y,x,y+r,1,rgb,alpha);
                line(x,y+r,x+r*.8f,y,1,rgb,alpha);
            }
            case RELATION, GRAFT -> {
                diamond(x-q*.75f,y,q*1.15f,rgb,alpha);
                diamond(x+q*.75f,y,q*1.15f,rgb,alpha);
                if (kind==ConceptBranch.GRAFT) line(x,y-r,x,y+r,1.1f,PEARL,alpha);
            }
            case LAW -> {
                arc(x,y,r,-2.7f,5.38f,.85f,rgb,alpha);
                line(x-r,y,x+q,y,1.1f,rgb,alpha);
                gem(x,y,1.3f,PEARL,alpha);
            }
            case DATA -> {
                for (int i=-1;i<=1;i++) {
                    float k = (i+1)*q*.7f;
                    line(x+i*q,y+q,x+i*q,y-k,1.2f,rgb,alpha);
                }
            }
        }
    }
}

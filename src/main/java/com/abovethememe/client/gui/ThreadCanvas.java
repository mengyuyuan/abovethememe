package com.abovethememe.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

/** One batch for the floating threads, then real game glyphs and any returned paper. */
final class ThreadCanvas {
    static final int PEARL = 0xFBFCFF, SILVER = 0xD8E5F2, WARM = 0xFFE4B4, INK = 0x0D1524;
    private static final float PI = (float)Math.PI;
    private final GuiGraphics gui;
    private final boolean shadows;
    private final ThreadMesh mesh;
    private final List<Label> labels = new ArrayList<>();
    private final List<Prize> prizes = new ArrayList<>();
    private record Prize(ItemStack item, float x, float y, float scale) {}
    private record Label(String value, float x, float y, int color, float scale) {}
    float opacity=1;
    final Font font;
    final float time, pixel;

    ThreadCanvas(GuiGraphics gui, Font font, long elapsed) {
        this(gui,font,elapsed,true);
    }

    ThreadCanvas(GuiGraphics gui, Font font, long elapsed, boolean shadows) {
        this.shadows=shadows;
        this.gui = gui;
        this.mesh = new ThreadMesh(gui);
        this.font = font;
        this.time = elapsed * .001f;
        pixel = 1f / Math.max(1f,(float)Minecraft.getInstance().getWindow().getGuiScale());
    }

    static long clock() { return System.nanoTime()/1_000_000; }
    static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max,v)); }
    static float unit(float v) { return clamp(v,0,1); }
    static float ease(float t) { float x = 1-unit(t); return 1-x*x*x; }
    static float smooth(float t) { t=unit(t); return t*t*(3-2*t); }
    static float sin(float t) { return (float)Math.sin(t); }
    static float cos(float t) { return (float)Math.cos(t); }
    static float mix(float a, float b, float t) { return a + (b-a)*t; }
    static int color(int rgb, float alpha) { return (Math.round(unit(alpha)*255)<<24) | (rgb & 0xFFFFFF); }

    void submit() {
        mesh.submit();
        for (Label l : labels) {
            gui.pose().pushPose();
            gui.pose().translate(l.x,l.y,0);
            if (l.scale!=1) gui.pose().scale(l.scale,l.scale,1);
            gui.drawString(font,l.value,0,0,l.color,shadows);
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
        text(value,x,y,rgb,opacity,1);
    }

    void text(String value, float x, float y, int rgb, float opacity, float scale) {
        opacity*=this.opacity;
        if (opacity <= .025f || value.isEmpty()) return;
        // Round to physical pixels, not to the coarser GUI grid, to keep moving type stable.
        labels.add(new Label(value,Math.round(x/pixel)*pixel,Math.round(y/pixel)*pixel,color(rgb,opacity),scale));
    }

    void center(String value, float x, float y, int rgb, float opacity) {
        text(value,x - font.width(value)*.5f,y - 4,rgb,opacity);
    }

    String fit(String value, int width) {
        if (font.width(value) <= width) return value;
        return font.plainSubstrByWidth(value,Math.max(0,width-font.width("…"))) + "…";
    }

    /** Mirrored props still need clockwise vertices in clip space on culling GUI layers. */
    void face(float x0,float y0,float x1,float y1,float x2,float y2,float x3,float y3,int c0,int c1,int c2,int c3) {
        if ((x2-x0)*(y3-y1)-(y2-y0)*(x3-x1)>0)
            quad(x0,y0,x3,y3,x2,y2,x1,y1,c0,c3,c2,c1);
        else quad(x0,y0,x1,y1,x2,y2,x3,y3,c0,c1,c2,c3);
    }

    void quad(float x0,float y0,float x1,float y1,float x2,float y2,float x3,float y3,int c0,int c1,int c2,int c3) {
        mesh.vertex(x0,y0,c0);
        mesh.vertex(x1,y1,c1);
        mesh.vertex(x2,y2,c2);
        mesh.vertex(x3,y3,c3);
    }

    /** Keep the centre clear and let the light fall off gradually towards the edge. */
    void tetherLight(float x, float y, float w, float h) {
        for (int i=-1;i<=1;i++)
            InkArt.veil(this,x+w*.27f*i,y,w*.62f,h*.95f,INK,.79f*opacity);
    }

    void word(String label, float cx, float cy, int width, boolean chosen, boolean hot) {
        int tone=chosen ? WARM : hot ? PEARL : SILVER;
        String shown=fit(label,width-3);
        float span=Math.min(width*.47f,font.width(shown)*.56f+1);
        if (hot || chosen) {
            InkArt.veil(this,cx,cy,span+10,13,INK,.41f*opacity);
            fade(cx-span,cy+6,cx,cy+6,.82f,tone,.04f,.89f);
            fade(cx,cy+6,cx+span,cy+6,.82f,tone,.89f,.04f);
            if (hot) {
                float x=cx+sin(time*3)*span*.83f;
                glint(x,cy+6,2.5f,tone,.86f);
            }
        }
        center(shown,cx,cy-(hot?.65f:0),tone,chosen||hot?1:.81f);
    }

    void shadeWorld(float w, float h, float alpha, float focus) {
        float cx = w*.5f, cy = h*.46f;
        float rx = w*.74f, ry = h*.78f;
        float px = 1, py = 0;
        int clear = color(INK, .025f*alpha);
        int mid = color(INK, (.31f+.055f*focus)*alpha);
        int outer = color(INK, (.70f+.035f*focus)*alpha);
        for (int i=1;i<=36;i++) {
            float t = PI*i/18, ux=cos(t), uy=sin(t);
            float lastX = rx*px, lastY = ry*py, x = rx*ux, y = ry*uy;
            float ax = cx+lastX*.52f, ay = cy+lastY*.52f, bx = cx+x*.52f, by = cy+y*.52f;
            quad(cx,cy,bx,by,ax,ay,cx,cy,clear,mid,mid,clear);
            quad(ax,ay,bx,by,cx+x,cy+y,cx+lastX,cy+lastY,mid,mid,outer,outer);
            px=ux;
            py=uy;
        }
    }

    void fade(float x,float y,float u,float v,float weight,int rgb,float a,float b) {
        if (weight<=0 || a<=.005f && b<=.005f) return;
        float dx=u-x,dy=v-y;
        float half=Math.max(pixel,weight)*.5f/(float)Math.sqrt(.00001f+dx*dx+dy*dy);
        float nx=-dy*half,ny=dx*half;
        int start=color(rgb,a),end=color(rgb,b);
        quad(x-nx,y-ny,x+nx,y+ny,u+nx,v+ny,u-nx,v-ny,start,start,end,end);
    }

    void line(float x,float y,float u,float v,float weight,int rgb,float a) {
        fade(x,y,u,v,weight,rgb,a,a);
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

    /** A small irregular sliver, folded along its axis. The two facets exchange light as it turns. */
    void splinter(float x, float y, float angle, float radius, float halfWidth, float roll, int rgb, float alpha) {
        if (alpha <= .01f || radius <= .02f) return;
        float u=cos(angle), v=sin(angle);
        float tx=x+u*radius, ty=y+v*radius, bx=x-u*radius, by=y-v*radius;
        float px=x-u*radius*.23f, py=y-v*radius*.23f;
        float dx=-v*halfWidth,dy=u*halfWidth;
        int tip=color(PEARL,alpha), base=color(rgb,alpha*.6f);
        int cold=color(0x7C91AA,alpha*(.56f-roll*.26f)), hot=color(rgb,alpha*(.82f+roll*.18f));
        quad(tx,ty,bx,by,px+dx,py+dy,tx,ty,tip,base,cold,tip);
        quad(tx,ty,px-dx,py-dy,bx,by,tx,ty,tip,hot,base,tip);
    }

    void glint(float x, float y, float size, int rgb, float a) {
        if (a<.01f || size<=0) return;
        glow(x,y,size*1.35f,rgb,a*.38f);
        int mid=color(PEARL,a), end=color(rgb,0);
        float half=Math.max(pixel,.14f*size);
        quad(x-size,y,x,y+half,x+size,y,x,y-half,end,mid,end,mid);
        quad(x,y-size*.72f,x-half,y,x,y+size*.72f,x+half,y,end,mid,end,mid);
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

        float slope(float t) {
            float r=unit(t/turn);
            return (v-y)*6*r*(1-r)/turn+4*(1-2*t)*bow;
        }

        float distance(float mx,float my) {
            if (mx<Math.min(x,u)-3 || mx>Math.max(x,u)+3 || Math.abs(u-x)<4) return Float.MAX_VALUE;
            float t=at(mx), dy=slope(t);
            return Math.abs(atY(t)-my)/(float)Math.sqrt(1+dy*dy/((u-x)*(u-x)));
        }
    }

    // Share each cross-section between neighbouring segments. The feather is one physical
    // pixel wide at any GUI scale, even through the steep part of a hanging thread.
    void silk(Silk path, float begin, float end, int rgb, float alpha, float width, boolean pulse, float seed) {
        if (alpha<=.01f || begin>=end) return;
        int n=path.steps(end-begin);
        float x=0,y=0,px=0,py=0,ex=0,ey=0;
        float clock=time*(.31f+.047f*cos(seed*11))+seed;
        float head=clock-(float)Math.floor(clock);
        int edge=color(rgb,0),last=0;
        float core=Math.max(pixel*.24f,width*.5f-pixel*.26f);
        float soft=core+pixel*.89f;
        for (int i=0;i<=n;i++) {
            float t=mix(begin,end,i/(float)n);
            float u=path.atX(t), v=path.atY(t);
            float dx=path.u-path.x,dy=path.slope(t);
            float inv=1f/(float)Math.sqrt(.000001f+dx*dx+dy*dy);
            float nx=-dy*inv,ny=dx*inv;
            float light=pulse?smooth(1-Math.abs(t-head)/.14f):0;
            float scale=.77f+.23f*sin(t*PI)+light*.4f;
            float qx=nx*core*scale,qy=ny*core*scale,fx=nx*soft*scale,fy=ny*soft*scale;
            float a=alpha*(.63f+.37f*smooth(t*4)+light*.29f);
            int next=color(light>.52f ? PEARL : rgb,a);
            if (i>0) {
                quad(x-ex,y-ey,x-px,y-py,u-qx,v-qy,u-fx,v-fy,edge,last,next,edge);
                quad(x-px,y-py,x+px,y+py,u+qx,v+qy,u-qx,v-qy,last,last,next,next);
                quad(x+px,y+py,x+ex,y+ey,u+fx,v+fy,u+qx,v+qy,last,edge,edge,next);
            }
            last=next;
            x=u; y=v;
            px=qx; py=qy;
            ex=fx; ey=fy;
        }
        if (pulse && head>begin && head<end) {
            float fade=smooth((head-begin)*9)*smooth((end-head)*9);
            glow(path.atX(head),path.atY(head),2.75f,rgb,.65f*alpha*fade);
        }
    }

    /** A second much finer fibre slips out of the main strand and rejoins it. */
    void wisp(Silk path, float reach, int rgb, float a, float seed, float lift) {
        if (a<.01f || reach<.01f) return;
        int n=path.steps(reach);
        float x=path.x,y=path.y,opacity=0;
        float drift=time*1.54f+seed;
        for (int i=1;i<=n;i++) {
            float t=reach*i/n;
            float f=sin(t*PI);
            float bend=f*lift*(.58f+.42f*sin(t*6.28f+drift));
            float dx=path.u-path.x,dy=path.slope(t);
            float k=bend/(float)Math.sqrt(.01f+dx*dx+dy*dy);
            float u=path.atX(t)-dy*k,v=path.atY(t)+dx*k;
            float b=a*f*(.72f+.28f*sin(t*7-drift));
            fade(x,y,u,v,.30f,rgb,opacity,b);
            x=u; y=v; opacity=b;
        }
    }
}

package com.abovethememe.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import static com.abovethememe.client.gui.ThreadCanvas.*;
import static com.abovethememe.client.gui.InkArt.*;

/** Project words into the writer's view. The input surface follows the same projected origin as the ink. */
final class InkPage {
    private record Spot(int x,int y,int w,int h,Runnable select,Runnable drop,String word) {
        boolean contains(double u,double v) { return u>=x && v>=y && u<x+w && v<y+h; }
    }
    private final List<Spot> hits=new ArrayList<>();
    private final List<InkHeadings.Letter> letters=new ArrayList<>();
    private final long born=clock();
    private long emerging=born,ending=-1,markTime=-10000;
    private int markX,markY;
    private float anchorX,anchorY,catchX=22,catchY=23;
    private boolean anchored,floating,pointing,backwards;
    private float open,fold;
    private Spot held;
    private float fromX,fromY;
    String hint="";
    int mx,my;
    long now;
    InkLayout book;
    private int sw,sh;

    void fit(int w,int h,boolean inspect) {
        sw=w; sh=h;
        book=InkLayout.fit(w,h,inspect);
        hits.clear();
        held=null;
        anchored=false;
    }

    void target(float x,float y,float rx,float ry) {
        anchored=true;
        anchorX=clamp(x,8,sw-8);
        anchorY=clamp(y,8,sh-8);
        catchX=clamp(rx,18,sw*.27f);
        catchY=clamp(ry,20,sh*.37f);
    }

    void leaves(ThreadCanvas c,boolean spread,boolean index) {
        // The scene stays open between the two columns while annotating an entity or a block.
        if(floating) return;
        WorldWriting.gather(c,sw,sh,index?book.columnX()-11:book.mid(),sh*.44f,now-born);
        InkLeaf.show(c,book,spread,index,smooth((now-born)/370f),fold,
                emerging==born?1:(now-emerging)/365f,backwards);
    }

    float x() { return anchorX; }
    float y() { return anchorY; }
    float presence() { return open*(1-fold); }
    void turn(boolean reverse) {
        backwards=reverse;
        emerging=clock();
        hits.clear();
        held=null;
    }

    void absorb() {
        if(ending<0) ending=clock();
        hits.clear();
        held=null;
    }
    boolean closing() { return ending>=0; }
    boolean finished() { return ending>=0 && clock()-ending>=670; }

    boolean press(double x,double y) {
        if(closing()) return true;
        for (var hit:hits) if (hit.contains(x,y)) {
            markX=(int)x;
            markY=(int)y;
            markTime=clock();
            if(hit.drop!=null) {
                held=hit;
                fromX=(float)x; fromY=(float)y;
            } else hit.select.run();
            return true;
        }
        return false;
    }
    boolean holding() { return held!=null; }
    boolean release(double x,double y) {
        if(held==null) return false;
        var choice=held;held=null;
        if(Math.hypot(x-fromX,y-fromY)<5) choice.select.run();
        else if(inside(x,y)) choice.drop.run();
        return true;
    }
    private boolean inside(double x,double y) {
        return Math.hypot((x-anchorX)/catchX,(y-anchorY)/catchY)<=1.05;
    }

    ThreadCanvas begin(GuiGraphics g,int w,int h,int x,int y) {
        mx=x; my=y;
        now=clock();
        open=ease((now-emerging)/460f);
        fold=closing()?smooth((now-ending)/640f):0;
        floating=anchored;
        if(!anchored) { anchorX=w*.5f; anchorY=h*.48f; }
        anchored=false;
        var c=new ThreadCanvas(g,Minecraft.getInstance().font,now%600000,true);
        air(c,w,h,anchorX,anchorY,ease((now-born)/390f)*(1-fold),floating);
        c.opacity=smooth(open)*unit(1-fold*1.75f);
        hits.clear();letters.clear();
        pointing=false;
        hint="";
        return c;
    }

    void header(ThreadCanvas c,int page,String title,String sub) {
        float x=book.x(page),y=book.top()+19;
        int w=book.width();
        float size=Math.min(17,(w-12f)/title.length());
        float length=title.length()*size;
        float mid=x+length*.5f;
        veil(c,mid,y,length+22,26,INK,c.opacity*.6f);
        letters(c,title,mid,y,size,PALE,.99f,page+2,false);
        if(!sub.isBlank() && w>length+27) {
            String caption=c.fit(sub,(int)(w-length-10));
            c.text(caption,x+w-c.font.width(caption),y-1,FAINT,.88f);
        }
    }

    void letters(ThreadCanvas c,String value,float x,float y,float size,int rgb,float a,int seed,boolean gather) {
        if(value.isEmpty() || a<=.015f) return;
        float delay=hash(seed)*.18f;
        boolean low=AnomalyHud.reduced();
        float age=low?3:(now-emerging)/570f;
        float fade=closing()?(now-ending)/610f:0;
        for(int index=0;index<value.length();index++) {
            float lag=delay+index*.033f;
            float t=unit((age-lag)*1.38f);
            float back=closing()?smooth((fade-lag*.58f)*1.29f):0;
            float reach=ease(t)*(1-back);
            float px=x+(index-(value.length()-1)*.5f)*size;
            float py=y+(low?0:.59f*sin(c.time*.95f+index*.83f+seed));
            if (gather && !low) {
                float arch=sin(reach*3.141593f);
                px=mix(anchorX,px,reach)+arch*13*cos(seed+index);
                py=mix(anchorY,py,reach)+arch*(20*sin(index*1.85f+seed)-12);
                if(arch>.08f) c.glow(px,py,size*.88f,rgb,arch*.39f);
            } else {
                py+=(1-reach)*(backwards?-6:6);
            }
            float visible=smooth(unit(reach*3f))*a;
            if(visible>.04f) letters.add(new InkHeadings.Letter(value.substring(index,index+1),
                    px,py,size*(.48f+reach*.52f),color(rgb,visible)));
        }
    }

    /** Words hover on staggered arcs, leaving the actual mesh visible between them. */
    void orbit(ThreadCanvas c,String text,int side,int index,int count,boolean active,
               String tip,Runnable select,Runnable transfer) {
        float p=count<=1?0:index/(float)(count-1)-.5f;
        // Fit the whole arc above the editor. Clamping individual words would stack the last two.
        float high=32f, low=book.footer()-(count==5?54:66);
        float vertical=Math.min(low-high,sh*(count==5?.50f:.405f));
        float middle=clamp(sh*(count==5?.411f:.423f)+(anchorY-sh*.5f)*.16f+(side>0?-6:3),
                high+vertical*.5f,low-vertical*.5f);
        float angle=p*2.7f;
        float size=clamp(Math.min(sw/37f,sh/20f),11.5f,19f);
        float width=size*text.length();
        float gap=clamp(sw*.155f+cos(angle)*sw*.071f+sin(1.8f*index+side)*sw*.023f,68,sw*.34f);
        float tipX=clamp(sw*.5f+(anchorX-sw*.5f)*.36f+side*gap,
                31+width*.5f,sw-31-width*.5f);
        float tipY=middle+p*vertical;
        float dx=clamp((mx-sw*.5f)/sw,-.5f,.5f),dy=clamp((my-sh*.5f)/sh,-.5f,.5f);
        float cx=tipX+sin(c.time*.63f+index+side)*1.65f-dx*(3+index);
        float cy=tipY+sin(c.time*1.28f+index*2.02f+side)*1.8f-dy*(2+index);
        int hw=(int)(width*.53f+8),hh=Math.min(13,(int)(vertical/Math.max(1,count-1)*.44f));
        Spot spot=new Spot(Math.round(cx)-hw,Math.round(cy)-hh,hw*2,hh*2,select,transfer,text);
        hits.add(spot);
        boolean hot=spot.contains(mx,my) && held==null;
        if(hot) { pointing=true; hint=tip; }
        if(held!=null && held.word.equals(text)) return;
        int ink=hot?GOLDLIGHT:active?JADE:WORD;
        float a=hot||active?1:.91f;
        float weight=hot?1.13f:active?1.06f:1;
        veil(c,cx,cy,width+23,28,INK,presence()*.67f);
        if(hot || active || open<1 || closing()) {
            float strength=hot?.78f:active?.46f:.65f;
            trace(c,anchorX,anchorY,cx-side*width*.54f,cy,(14+12*p)*side,presence(),ink,strength*presence());
        }
        letters(c,text,cx,cy,size*weight,ink,a,13*index+side*5,true);
        if(active || hot) {
            float off=side*width*.61f;
            c.glint(cx+off,cy,hot?3.2f:2.3f,ink,presence());
            c.glow(cx+off,cy,12,ink,.41f*presence());
        }
    }

    void finish(GuiGraphics g,ThreadCanvas c,String instructions) {
        String echo=InkEcho.impress(c,book,born);
        if(!echo.isEmpty()) hint=echo;
        if(held!=null) {
            boolean hot=inside(mx,my);
            trace(c,anchorX,anchorY,mx,my,10,1,hot?JADE:GOLDLIGHT,.97f);
            c.glow(mx,my,24,hot?JADE:GOLDLIGHT,.38f);
            letters(c,held.word,mx,my-10,16,hot?JADE:GOLDLIGHT,1,0,false);
            hint=hot?"松开落笔":"把「"+held.word+"」送入目标";
        }
        float t=unit((now-markTime)/340f);
        if(t<1) c.glow(markX,markY,5+11*t,GOLDLIGHT,.55f*(1-t));
        int mid=book.mid(),y=Math.min(sh-30,book.bottom()+13);
        String text=c.fit(hint.isEmpty()?instructions:hint,Math.min(sw-36,book.half()*2+44));
        if(!text.isBlank() && (!hint.isEmpty() || now-emerging<4000 || AnomalyHud.full())) {
            veil(c,mid,y,Math.max(82,c.font.width(text)*.9f),18,INK,presence()*.88f);
            c.center(text,mid,y,hint.isEmpty()?FAINT:GOLDLIGHT,hint.isEmpty()?.89f:1);
        }
        if (closing()) {
            float pulse=sin(fold*3.14159f);
            c.glow(anchorX,anchorY,42,pulse>.60f?PALE:JADE,pulse*.66f);
            c.glint(anchorX,anchorY,17*pulse,PALE,pulse);
        }
        c.submit();
        InkHeadings.draw(g,letters);
    }

    void pen() { pointing=true; }
    void nib(GuiGraphics g,int width,boolean writing) {
        if ((!pointing && !writing) || mx<0 || my<0 || held!=null || closing()) return;
        var c=new ThreadCanvas(g,Minecraft.getInstance().font,now%600000,false);
        InkArt.tip(c,mx+2,my-1,writing?1:1-unit((now-markTime)/200f),.95f,mx>width-30?-1:1);
        c.submit();
    }

    boolean over(int x,int y,int w,int h) {
        return mx>=x && my>=y && mx<x+w && my<y+h;
    }

    boolean hit(int x,int y,int w,int h,String info,Runnable action) {
        hits.add(new Spot(x,y,w,h,action,null,""));
        if (!over(x,y,w,h) || held!=null) return false;
        pointing=true;
        if (!info.isBlank()) hint=info;
        return true;
    }

    boolean word(ThreadCanvas c,String s,int x,int cy,int w,boolean accent,String info,Runnable action) {
        boolean hot=hit(x,cy-8,w,16,info,action);
        int tint=hot?GOLDLIGHT:accent?JADE:WORD;
        float mid=x+w*.5f;
        String text=c.fit(s,w-1);
        float size=c.font.width(text)*.56f;
        veil(c,mid,cy,size+18,14,INK,presence()*(hot||accent?.57f:.32f));
        if(hot || accent) {
            brush(c,mid-size,cy+6,mid+size,cy+5.5f,hot?1.75f:1,tint,(hot?.89f:.66f)*presence());
            c.glow(mid,cy,size+3,tint,(hot?.21f:.13f)*presence());
        }
        c.center(text,mid,cy,tint,1);
        return hot;
    }

    void ribbon(ThreadCanvas c,int row,boolean right,String s,boolean selected,String info,Runnable action) {
        int x=book.mid()+(right?book.half()+4:-book.half()-22);
        int step=Math.min(44,(book.height()-9)/4);
        int y=book.top()+8+row*step,h=step-3;
        boolean hot=hit(x-2,y,22,h,info,action);
        float cx=x+9+(right?1:-1)*(hot?-3:0);
        int ink=hot?GOLDLIGHT:selected?JADE:WORD;
        float light=hot||selected?1:.75f;
        veil(c,cx,y+h*.5f,22,h*.9f,INK,.72f*presence());
        for(int i=0;i<s.length();i++) {
            float cy=y+h*.5f+(i-(s.length()-1)*.5f)*12;
            letters(c,s.substring(i,i+1),cx,cy,hot||selected?12.8f:11.4f,ink,light,row+i,false);
        }
        if(hot || selected) c.glint(cx+(right?-1:1)*9,y+h*.5f,2.5f,ink,presence());
    }

    int wrap(ThreadCanvas c,String s,int x,int y,int width,int count,int ink) {
        int from=0;
        for (int i=0;i<count && from<s.length();i++) {
            int newline=s.indexOf('\n',from);
            String rest=s.substring(from,newline<0?s.length():newline);
            String part=i==count-1?c.fit(rest,width):c.font.plainSubstrByWidth(rest,width);
            if (!part.isEmpty()) c.text(part,x,y,ink,1);
            from+=part.length()+(part.length()==rest.length() && newline>=0?1:0);
            y+=12;
        }
        return y;
    }

    void row(ThreadCanvas c,String title,String detail,int page,int cy,boolean active,String info,Runnable action) {
        int x=book.x(page),w=book.width();
        boolean hot=hit(x,cy-8,w,16,info,action);
        if (active || hot) {
            veil(c,x+w*.36f,cy,w*.69f,14,hot?GOLD:JADE,.18f*presence());
            c.glint(x+1,cy,2.35f,hot?GOLDLIGHT:JADE,presence());
        }
        String tail=c.fit(detail,w/2);
        int room=w-c.font.width(tail)-10;
        c.text(c.fit(title,room),x+7,cy-4,hot?GOLDLIGHT:active?JADE:WORD,1);
        if (!tail.isEmpty()) c.text(tail,x+w-c.font.width(tail)-1,cy-4,hot?GOLDLIGHT:FAINT,1);
    }
}

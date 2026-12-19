package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptBranch;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.abovethememe.core.conceptknife.WavePicker;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.abovethememe.client.gui.ThreadCanvas.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** A live view of the same authoritative rows as TraitSeverScreen, with no separate cut protocol. */
final class ConceptThreads {
    private static final ConceptBranch[] BRANCHES = ConceptBranch.values();
    private final TraitSeverScreen owner;
    private final Map<ConceptBranch,List<TraitEntry>> groups = new EnumMap<>(ConceptBranch.class);
    private final List<Stroke> strokes = new ArrayList<>();
    private long opened = clock();
    private long unfolded, hoveredAt;
    private int page, mask;
    private OpenTraitSeverScreenPacket data;
    private ConceptBranch active;
    private TraitEntry hovered;
    private Layout layout;
    private Fold closing;

    ConceptThreads(TraitSeverScreen screen, OpenTraitSeverScreenPacket packet) {
        owner = screen;
        refresh(packet,false);
    }

    static boolean supports(OpenTraitSeverScreenPacket data) {
        return switch (data.targetMode()) {
            case MODE_ENTITY, MODE_BLOCK, MODE_ITEM_ENTITY, MODE_OFFHAND_ITEM -> true;
            default -> false;
        };
    }

    void refresh(OpenTraitSeverScreenPacket packet, boolean same) {
        if (!same) {
            active = null;
            page = 0;
            strokes.clear();
            closing = null;
            collapsed = null;
            opened = clock();
            resetPointer();
        }
        data = packet;
        frame = 0;
        if (!same) layout = null;
        List<TraitEntry> entries = new ArrayList<>(packet.entries());
        owner.expandWaves(entries);
        groups.clear();
        mask = 0;
        for (var row : entries) {
            int bits = ConceptBranch.classify(row, packet.targetMode());
            mask |= bits;
            for (var kind : BRANCHES) if ((kind.bit() & bits) != 0)
                groups.computeIfAbsent(kind,k -> new ArrayList<>()).add(row);
        }
        if (active != null && !groups.containsKey(active)) active = null;
        hovered = null;
        if (same) for (var stroke : strokes) stroke.confirm(entries,packet);
    }

    /** A single geometry snapshot for drawing and picking. Only the player can move the cutting edge. */
    static final class Layout {
        final int w,h,mask;
        final ThreadSight.Anchor anchor;
        final Node[] nodes=new Node[BRANCHES.length];
        final float dx,dy,time,enter;
        final Silk[] wires;
        final float[] release;

        Layout(int w,int h,int mask,ThreadSight.Anchor p,Layout previous,
               float time,float age,float dt,float mx,float my) {
            this.w=w;
            this.h=h;
            this.mask=mask;
            this.anchor=p;
            this.time=time;
            enter=unit(age/530f);
            wires=new Silk[rows()];
            release=new float[rows()];
            float follow=1-(float)Math.exp(-dt*7);
            float offsetX=clamp((p.x()-cx())*.40f,-w*.046f,w*.046f);
            float offsetY=clamp((p.y()-cy())*.35f,-h*.055f,h*.055f);
            if(previous!=null && previous.w==w && previous.h==h) {
                dx=mix(previous.dx,offsetX,follow);
                dy=mix(previous.dy,offsetY,follow);
            } else {
                dx=offsetX;
                dy=offsetY;
            }
            float pointerX=clamp(mx/cx()-1,-1,1),pointerY=clamp(my/cy()-1,-1,1);
            float size=clamp(Math.min(w/530f,h/300f),.54f,1.45f);
            for (var kind:BRANCHES) {
                if ((mask & kind.bit())==0) continue;
                int i=kind.ordinal();
                int index=Integer.bitCount(mask & (kind.bit()-1));
                int side=(index & 1)==0 ? -1 : 1;
                int count=(Integer.bitCount(mask)+(side<0?1:0))/2;
                float gap=clamp((h-130f)/Math.max(2,count-1),22,60);
                float slot=index/2-(count-1)*.5f;
                float angle=slot/Math.max(1,(count-1)*.5f);
                float phase=i*2.39996f+side;
                float drift=time*(1.23f+.25f*cos(phase))+phase;
                float depth=.5f+.5f*sin(drift*.72f+phase);
                float scale=clamp((gap-19)/22,.22f,1)*size;
                float radius=clamp(w*.161f,45,172);
                float radial=radius*(1-angle*angle*.23f)+size*(8*cos(drift)+4*sin(phase));
                float ox=dx+(depth-.4f)*pointerX*12*size;
                float oy=dy+(depth-.4f)*pointerY*8*size;
                float x=cx()+side*radial+ox;
                float y=cy()+slot*gap+oy+scale*(6.6f*sin(drift)+2.2f*cos(drift*1.73f));
                float near=unit(1-(float)Math.hypot(mx-x,my-y)/38f);
                x+=(mx-x)*near*.32f;
                y+=(my-y)*near*.27f;
                float reach=(w*.5f-leafWidth()-72);
                x=cx()+side*clamp((x-cx())*side,38,reach);
                y=clamp(y,52,h-78);
                float startX=p.x()+side*(4+Math.min(14,p.span()*.36f))*(.9f-angle*angle*.29f);
                float startY=p.y()+angle*p.span()+1.7f*sin(drift);
                float t=unit((age-index*20)/350f);
                float bloom=ease(t)+.12f*sin(t*3.14159f)*t;
                float swing=sin(t*3.14159f)*side;
                x=mix(startX,x,bloom)+swing*9*angle;
                y=mix(startY,y,bloom)-swing*size*17;
                float bow=size*(sin(drift*1.53f)*5+side*6*cos(phase)+angle*4);
                var root=new Silk(startX,startY,x-side*(20*bloom),y,bow*bloom);
                nodes[i]=new Node(x,y,side,depth,ease(t),root);
            }
        }

        int mask() { return mask; }
        float cx() { return w*.5f; }
        float cy() { return h*.5f-13; }
        int leafWidth() { return Math.round(clamp(w*.227f-12,48,190)); }
        int rows() { return Math.max(3,Math.min(12,(h-119)/19)); }
        float pitch() { return clamp((h-115f)/rows(),16,31); }
        float healthWidth() { return clamp(w*.235f,78,152); }
        Node node(ConceptBranch kind) { return nodes[kind.ordinal()]; }
        float pagerX(int side) {return cx()+side*(cx()-leafWidth()*.5f-12);}
        float pagerY() {return 31;}

        void unfold(Node node,int count,long elapsed,float mx,float my) {
            float size=clamp(w/534f,.52f,1.2f);
            for (int i=0;i<count;i++) {
                float k=i-(count-1)*.5f;
                float angle=k/Math.max(1,count*.5f);
                float phase=i*1.71f+node.side;
                float clock=time*(1.47f+.27f*cos(phase))+phase;
                float outside=6+size*(4+3.8f*sin(clock)+angle*angle*8);
                float x=cx()+node.side*(cx()-leafWidth()-outside);
                float spread=(count-1)*pitch()*.5f;
                float center=clamp(node.y,53+spread,h-74-spread);
                float y=center+k*pitch()+size*(2.1f*sin(clock)+1.3f*cos(clock*.8f+1.4f));
                float sx=node.x+node.side*20;
                float sy=node.y+angle*4;
                // Lift the entire wave slightly, so neighbouring filaments keep their order.
                float bow=size*(3.5f*sin(time*1.72f+node.side)+angle*4);
                var wire=new Silk(sx,sy,x,y,bow,.75f);
                float d=wire.distance(mx,my);
                float t=wire.at(mx);
                float attraction=unit(1-d/16f)*4*t*(1-t);
                bow+=clamp((my-wire.atY(t))*.36f*attraction,-3,3);
                wires[i]=new Silk(sx,sy,x,y,bow,.75f);
                release[i]=ease((elapsed-i*12)/230f);
            }
        }
    }

    record Node(float x,float y,int side,float depth,float alpha,Silk root) {}

    private void branches(ThreadCanvas c,float reveal) {
        var p=layout.anchor;
        float x=p.x(),y=p.y();
        float r=(12+Math.min(p.span()*.90f,32))*reveal;
        float spin=c.time*1.43f;
        float opacity=.56f*reveal;
        c.orbit(x,y,r,r*.36f,.36f+.18f*cos(c.time),spin,3.47f,ICE,opacity);
        c.orbit(x,y,r*1.13f,r*.40f,-.67f+.12f*sin(c.time),-spin,2.76f,0xDEC6FF,opacity);
        if (layout.enter<1) {
            float a=1-layout.enter;
            c.spark(x,y,19*a,GOLD,reveal);
            c.arc(x,y,r*(1.4f+layout.enter),spin,6.28f,.8f,PEARL,a*reveal);
        }
        for (var kind:BRANCHES) {
            Node node=layout.node(kind);
            if (node==null || node.alpha<=0) continue;
            boolean selected=kind==active;
            float a=node.alpha*(active==null || selected ? 1 : .65f);
            int rgb=kind.tint;
            Silk s=node.root;
            float bend=5.4f*sin(c.time*1.86f+kind.ordinal()*2.4f);
            for (int j=-1;j<=1;j+=2) {
                var strand=new Silk(s.x()-node.side*3,s.y()+j*3,s.u(),s.v(),s.bow()+bend+j*5);
                c.silk(strand,0,1,rgb,a*(selected?.51f:.30f),.44f,false,0);
            }
            c.silk(s,0,1,rgb,a*(.74f+node.depth*.26f),selected?1.58f:.82f,true,kind.ordinal()*.193f);
            c.spark(s.x(),s.y(),(selected?4.2f:2.5f)+.55f*sin(c.time*3+kind.ordinal()),rgb,a);
        }
        for (var kind:BRANCHES) {
            Node node=layout.node(kind);
            if (node==null || node.alpha<=0) continue;
            int rgb=kind.tint;
            boolean selected=kind==active;
            float t=unit(node.alpha*1.75f-.75f);
            float a=t*(active==null || selected?1:.85f);
            float h=node.y,v=node.x,glyph=v-13*node.side;
            float angle=kind.ordinal()*2.4f+c.time*(selected?1.63f:.68f);
            float size=selected?9.7f:7+node.depth*1.55f;
            float halo=size*(2.25f+.15f*sin(c.time*2+angle));
            c.mist(v,h,41,15,NIGHT,(selected?.81f:.68f)*t);
            c.glow(glyph,h,halo,rgb,(selected?.46f:.20f)*a);
            c.glow(glyph,h,size*1.16f,NIGHT,.86f*t);
            c.arc(glyph,h,size,angle,1.92f,.64f,rgb,a);
            c.arc(glyph,h,size,angle+3.14f,1.92f,.64f,rgb,a);
            c.gem(glyph+size*cos(angle),h+size*sin(angle),1.2f,PEARL,a);
            c.sigil(kind,glyph,h,selected?4.7f:4,rgb,a);
            float tx=v+6*node.side;
            if (selected) {
                c.orbit(glyph,h,size*1.45f,size*.74f,-.57f,-angle,3.85f,GOLD,a);
                c.diamond(glyph,h,size*1.35f,rgb,.47f*a);
                c.spark(v+node.side*20,h,4.6f,rgb,a);
                c.shade(tx-12,h+7,12,.72f,color(rgb,0),color(rgb,a));
                c.shade(tx,h+7,12,.72f,color(rgb,a),color(rgb,0));
            }
            c.center(kind.label,tx,h,selected?PEARL:rgb,a);
        }
    }


    private List<TraitEntry> rows() { return groups.getOrDefault(active,List.of()); }
    private int pages() { return Math.max(1,(rows().size()+layout.rows()-1)/layout.rows()); }
    private int count() { return Math.min(layout.rows(),rows().size()-page*layout.rows()); }
    private TraitEntry row(int i) { return rows().get(page*layout.rows()+i); }

    private ConceptBranch branchAt(float mx,float my) {
        for (var kind : BRANCHES) {
            if (!groups.containsKey(kind)) continue;
            Node n=layout.node(kind);
            if (n==null || n.alpha<.96f) continue;
            if (Math.abs(n.x-mx)<23 && Math.abs(n.y-my)<9) return kind;
            var root=n.root;
            if (root.at(mx)>.36f && root.distance(mx,my)<3.4f) return kind;
        }
        return null;
    }

    private int leafAt(float mx,float my) {
        if (active==null) return -1;
        Node n = layout.node(active);
        int closest=-1;
        float distance=4.2f;
        for (int i=0;i<count();i++) {
            Silk wire=layout.wires[i];
            if (wire==null || layout.release[i]<.78f) continue;
            if ((mx-wire.u())*n.side >= -4 && Math.abs(wire.v()-my) <= Math.min(9,layout.pitch()*.49f)) return i;
            float d = wire.distance(mx,my);
            if (!row(i).severed() && wire.at(mx)>.23f && d<distance) {
                closest = i;
                distance = d;
            }
        }
        return closest;
    }

    private void select(ConceptBranch kind,long now) {
        if (kind==null || active==kind) return;
        active=kind;
        page=0;
        unfolded=now;
        hovered=null;
        var player=Minecraft.getInstance().player;
        if (player!=null) player.playSound(SoundEvents.AMETHYST_BLOCK_HIT,.105f,1.24f+kind.ordinal()*.055f);
    }

    private record Fold(Silk[] wires,float[] release,long start,int rgb) {
        boolean paint(ThreadCanvas c,long now) {
            float t=unit((now-start)/225f);
            if (t>=1) return false;
            for (int i=0;i<wires.length;i++) {
                var path=wires[i];
                if (path==null || release[i]==0) continue;
                float k=release[i]*(1-ease(t));
                c.silk(path,0,k,rgb,(1-t)*.63f,.67f,false,0);
                c.spark(path.atX(k),path.atY(k),2.5f,rgb,(1-t)*.7f);
            }
            return true;
        }
    }

    private void fold(Layout old,long now) {
        if (old!=null && active!=null) closing=new Fold(old.wires,old.release,now,active.tint);
    }

    private record Point(float x,float y,long time) {}
    private final java.util.ArrayDeque<Point> trail=new java.util.ArrayDeque<>();
    private Point pointer;
    private long frame;
    private ConceptBranch collapsed;

    void resetPointer() {
        pointer=null;
        trail.clear();
    }

    private static boolean command(TraitEntry row) {
        return WavePicker.page(row) || ActionRouteScreen.editable(row) || ItemLooks.switchRow(row);
    }

    /** Mouse events, never animation ticks, perform the intersection. A fast flick may skip the wire entirely between frames. */
    void move(double mouseX,double mouseY) {
        long now=clock();
        float x=(float)mouseX,y=(float)mouseY;
        Point from=pointer;
        if (from!=null && x==from.x && y==from.y) return;
        pointer=new Point(x,y,now);
        trail.addLast(pointer);
        while (trail.size()>40 || trail.getFirst().time<now-125) trail.removeFirst();
        if (from==null || active==null || layout==null || !groups.containsKey(active)) return;
        // When a server response has just rearranged the list, use the next painted layout.
        if (frame==0 || frame<unfolded || page>=pages()) return;
        float dx=x-from.x,dy=y-from.y;
        float first=Float.POSITIVE_INFINITY;
        int cut=-1;
        for (int i=0;i<count();i++) {
            var row=row(i);
            Silk path=layout.wires[i];
            if (path==null || layout.release[i]<.98f || row.severed() || command(row) || pending(row)) continue;
            float hit=path.crossing(from.x,from.y,dx,dy);
            if (hit<first) { first=hit; cut=i; }
        }
        if (cut<0) return;
        var row=row(cut);
        Silk path=layout.wires[cut];
        var stroke=new Stroke(row,path,from.x+dx*first,active.tint,0,dx,dy);
        strokes.add(stroke);
        owner.fireCutEntry(row,from.x,from.y,x,y);
    }

    private boolean pending(TraitEntry entry) {
        for (var stroke:strokes) if (stroke.matches(entry) && stroke.confirmed==0) return true;
        return false;
    }

    private void blade(ThreadCanvas c,long now,float reveal) {
        while (!trail.isEmpty() && trail.getFirst().time<now-125) trail.removeFirst();
        Point prev=null;
        for (Point pt:trail) {
            if (prev!=null) {
                float t=unit(1-(now-pt.time)/125f);
                c.line(prev.x,prev.y,pt.x,pt.y,4.2f*t,ICE,.16f*t);
                c.line(prev.x,prev.y,pt.x,pt.y,1.1f*t,PEARL,.85f*t);
            }
            prev=pt;
        }
        if (pointer==null) return;
        float x=pointer.x,y=pointer.y;
        float a=reveal*(hovered!=null && !command(hovered) && !hovered.severed()?1:.62f);
        c.glow(x,y,8,ICE,.34f*a);
        c.spark(x,y,4,PEARL,a);
        c.line(x+2,y-2,x+8,y-9,.72f,PEARL,a);
    }

    void draw(GuiGraphics gui,int w,int h,int mx,int my) {
        long now=clock();
        var c=new ThreadCanvas(gui,Minecraft.getInstance().font,now);
        var anchor=ThreadSight.project(data.targetMode(),data.entityId(),data.targetPos(),w,h);
        if (layout==null || layout.w!=w || layout.h!=h) {
            resetPointer();
            closing=null;
        }
        if (pointer==null) pointer=new Point(mx,my,now);
        float dt=clamp((now-frame)*.001f,0,.16f);
        frame=now;
        var previous=layout;
        layout=new Layout(w,h,mask,anchor,previous,c.time,now-opened,dt,mx,my);
        var touched=branchAt(mx,my);
        if (collapsed!=touched) {
            collapsed=null;
            if (touched!=null && touched!=active) fold(previous,now);
            select(touched,now);
        }
        page=Math.min(page,pages()-1);
        if (active!=null) layout.unfold(layout.node(active),count(),now-unfolded,mx,my);
        int hot=leafAt(mx,my);
        TraitEntry current=hot<0 ? null : row(hot);
        if (current!=hovered) { hovered=current; hoveredAt=now; }
        float t=ease((now-opened)/320f);
        // Retain the moving world. Only the periphery falls into shadow.
        float edge=w*.39f;
        c.shade(0,0,edge,h,color(NIGHT,.44f*t),color(NIGHT,0));
        c.shade(w-edge,0,edge,h,color(NIGHT,0),color(NIGHT,.44f*t));
        if (closing!=null && !closing.paint(c,now)) closing=null;
        branches(c,t);
        header(c,mx,my,t);
        if (active!=null) leaves(c,hot,now,t);
        footer(c,mx,my,now,t);
        for (int i=strokes.size()-1;i>=0;i--) {
            if (!strokes.get(i).paint(c,layout,now)) strokes.remove(i);
        }
        blade(c,now,t);
        c.submit();
    }


    private boolean healthAt(float x,float y) {
        return data.targetMode()==MODE_ENTITY && Math.abs(x-layout.cx())<=layout.healthWidth()*.5f && Math.abs(y-28)<=6;
    }

    private float cutFraction(float x) { return clamp(.5f+(layout.cx()-x)/layout.healthWidth(),.05f,1); }

    private void header(ThreadCanvas c, int mx, int my, float alpha) {
        int w=layout.w;
        float cx=layout.cx();
        String subject = c.fit(data.entityName(),w-160);
        float r=c.font.width(subject)*.5f;
        c.wash(cx-r-24,6,2*r+48,17,.72f*alpha);
        c.center(subject,cx,14,PEARL,alpha);
        for (int i : new int[]{-1,1}) {
            float u=cx+i*(r+8);
            c.gem(u,14,1.7f,GOLD,alpha);
            c.line(u+4*i,14,u+14*i,14,.6f,GOLD,alpha*.62f);
        }
        c.wash(3,5,60,17,.66f*alpha);
        c.center("F  搜索",33,13,mx<63 && my<=23 ? GOLD : ICE,alpha);
        c.wash(w-81,5,79,17,.72f*alpha);
        c.center("Tab  精确解构",w-41,13,mx>=w-80 && my<=23 ? GOLD:ICE,alpha);
        if (data.targetMode()!=MODE_ENTITY) return;
        float length=layout.healthWidth();
        float x=cx-length*.5f;
        float end=x+length*unit(data.currentHp()/Math.max(1,data.maxHp()));
        int rgb = data.barColor() | 0x604050;
        c.line(x,28,x+length,28,4,NIGHT,.76f*alpha);
        c.line(x,28,end,28,2.4f,rgb,alpha);
        c.line(x,27,end,27,.65f,PEARL,.72f*alpha);
        c.gem(x,28,2.3f,PEARL,alpha);
        c.gem(x+length,28,2.3f,PEARL,alpha);
        if (healthAt(mx,my)) {
            float hp = com.abovethememe.item.SeveredHealthBarItem.previewCut(data.currentHp(),cutFraction(mx));
            c.line(mx,22,mx,34,1,PEARL,alpha);
            c.line(mx,28,x+length,28,2.2f,GOLD,.73f*alpha);
            c.wash(cx-52,33,104,14,.82f*alpha);
            c.center(String.format(java.util.Locale.ROOT,"切下 %.1f HP",hp),cx,40,GOLD,alpha);
        }
    }

    private static final java.util.regex.Pattern GLOSS = java.util.regex.Pattern.compile(" +\\([A-Za-z][A-Za-z\\s-]+\\)$");

    private String shortName(TraitEntry row) {
        String s = owner.entryTitle(row);
        int end = s.startsWith("[") ? s.indexOf(']') : s.startsWith("【") ? s.indexOf('】') : -1;
        String label = end>0 && end<s.length()-1 ? s.substring(end+1).trim() : s;
        if (label.isEmpty()) label=s;
        if (label.chars().anyMatch(ch -> ch>=0x4e00 && ch<=0x9fff)) label=GLOSS.matcher(label).replaceFirst("");
        if (ActionRouteScreen.editable(row)) label="调整 · "+label;
        return label;
    }

    private void leaves(ThreadCanvas c,int hot,long now,float alpha) {
        Node node=layout.node(active);
        int side=node.side, rgb=active.tint, count=count();
        int lw=layout.leafWidth();
        for (int i=0;i<count;i++) {
            var row=row(i);
            boolean selected=hot==i;
            Silk s=layout.wires[i];
            float t=layout.release[i];
            float a=alpha*t*(row.severed()?.52f:selected?1:.93f);
            if (t<=0) continue;
            boolean breaking=false;
            for (var cut:strokes) if (cut.matches(row) && (cut.confirmed==0 || now-cut.start<440)) { breaking=true; break; }
            if (!breaking && !row.severed()) {
                c.silk(s,0,t,rgb,a*(hot<0 || selected?1:.61f),selected?1.23f:.74f,selected || hot<0,i*.353f);
                if (selected) {
                    c.silk(new Silk(s.x(),s.y(),s.u(),s.v(),s.bow()+3.8f,s.turn()),0,t,rgb,.48f*a,.61f,false,0);
                    c.spark(s.atX(.71f),s.atY(.71f),3.65f,rgb,a);
                }
            }
            float x=s.atX(t),y=s.atY(t);
            float ink=unit((t-.61f)/.39f)*a;
            String name=c.fit(shortName(row),lw-8);
            float width=c.font.width(name);
            float tx=side>0?x+7:x-7-width;
            c.mist(tx+width*.5f,y,width*.82f+13,14,NIGHT,ink*(selected?.9f:.76f));
            if (selected) {
                float from=side>0?tx-5:tx-10;
                c.shade(from,y+6.9f,width+15,.75f,color(rgb,side>0?a:0),color(rgb,side>0?0:a));
                c.glow(x,y,11,rgb,a*.67f);
                c.diamond(x,y,4.6f,rgb,a);
            }
            c.gem(x,y,selected?2.2f:1.68f,row.severed()?0xBBBDCC:selected?PEARL:rgb,a);
            c.text(name,tx,y-4,selected?PEARL:row.severed()?0xC3BDD4:0xE4F3FF,ink);
            if (row.severed()) c.line(tx,y,tx+width,y,.8f,0xCEB4C9,a);
            if (selected && !row.severed()) c.spark(x,y,3.4f+sin(c.time*5),rgb,a);
        }
        if (pages()>1) {
            float x=layout.pagerX(side),y=layout.pagerY();
            c.wash(x-37,y-7,74,14,.75f*alpha);
            c.center("<  "+(page+1)+" / "+pages()+"  >",x,y,rgb,alpha);
        }
    }


    private void footer(ThreadCanvas c,int mx,int my,long now,float alpha) {
        int w=layout.w, h=layout.h;
        float x=layout.cx();
        int foot = h - (Minecraft.getInstance().player.isCreative() ? 27 : 47);
        if (hovered!=null) {
            float t=ease((now-hoveredAt)/112f)*alpha;
            String verb=hovered.severed()?"已切断":WavePicker.page(hovered)?"点击选波":
                    ActionRouteScreen.editable(hovered)?"点击调整":ItemLooks.switchRow(hovered)?"点击切换":"划过丝线切下";
            String s=shortName(hovered);
            var guide=owner.guide(hovered);
            String use = !guide.use().isEmpty()?guide.use():hovered.detail();
            if (use==null) use="";
            use=owner.mappedKeys(use.replace('\n',' '));
            String detail=c.fit(use,Math.min(w-36,(int)(w*.77)));
            String label=c.fit(s,w-108)+"  ·  "+verb;
            float half=Math.max(c.font.width(label),c.font.width(detail))*.5f+18;
            c.wash(x-half,foot-28,half*2,29,.86f*t);
            c.center(label,x,foot-20,hovered.severed()?0xB9BDCE:GOLD,t);
            c.center(detail,x,foot-7,PEARL,t);
            return;
        }
        String caption=active==null ? "触碰丝线，展开概念" :
                active.label+"  "+rows().size()+"  ·  "+(pages()>1?"滚轮翻页  ·  ":"")+"划过丝线切下  ·  右键收束";
        if (groups.isEmpty()) caption="没有可展开的特性";
        float r=c.font.width(caption)*.5f+18;
        c.wash(x-r,foot-17,r*2,15,.69f*alpha);
        c.center(caption,x,foot-10,active==null?ICE:active.tint,alpha);
    }

    boolean scroll(double delta) {
        if (layout!=null && active!=null && delta!=0 && pages()>1) {
            int next=Math.max(0,Math.min(pages()-1,page-(int)Math.signum(delta)));
            if (next!=page) { fold(layout,clock()); page=next; hovered=null; frame=0; unfolded=clock()-70; }
        }
        return true;
    }

    boolean click(double mouseX,double mouseY,int button) {
        if (layout==null || frame==0) return true;
        float x=(float)mouseX,y=(float)mouseY;
        if (button==1) {
            if (active==null) owner.onClose();
            else { fold(layout,clock()); collapsed=active; active=null; hovered=null; }
            return true;
        }
        if (button!=0) return true;
        if (x<=63 && y<=23) { owner.precision(true); return true; }
        if (x>=layout.w-80 && y<=23) { owner.precision(false); return true; }
        if (healthAt(x,y)) {
            float left=layout.cx()-layout.healthWidth()*.5f;
            var path=new Silk(left,28,left+layout.healthWidth(),28,0);
            strokes.add(new Stroke(null,path,x,0xFF7593,data.currentHp(),0,-1));
            owner.fireCutHealthBar(cutFraction(x),x,21,x,35);
            return true;
        }
        if (active!=null) {
            var n=layout.node(active);
            float pager=layout.pagerX(n.side);
            if (pages()>1 && Math.abs(y-layout.pagerY())<8 && Math.abs(x-pager)<31)
                return scroll(x>pager?-1:1);
            int i=leafAt(x,y);
            if (i>=0) {
                var entry=row(i);
                if (entry.severed() || !command(entry)) return true;
                var wire=layout.wires[i];
                boolean fold=WavePicker.page(entry);
                owner.fireCutEntry(entry,wire.x(),wire.y(),wire.u(),wire.v());
                if (fold) refresh(data,true);
                return true;
            }
        }
        select(branchAt(x,y),clock());
        return true;
    }


    /** Give an immediate knife response. Only an authoritative change can produce the flying paper. */
    private static final class Stroke {
        final long start=clock();
        final TraitEntry entry;
        final Silk wire;
        final float split, oldHp, dirX, dirY;
        final int rgb;
        final int[] before=new int[36];
        private int destination=-1;
        private ItemStack reward=ItemStack.EMPTY;
        long confirmed;
        boolean gathered;

        Stroke(TraitEntry entry,Silk wire,float x,int rgb,float oldHp,float dx,float dy) {
            float length=(float)Math.hypot(dx,dy);
            dirX=dx/length;
            dirY=dy/length;
            this.entry=entry;
            this.wire=wire;
            this.rgb=rgb;
            this.oldHp=oldHp;
            split=wire.at(x);
            var player=Minecraft.getInstance().player;
            if (player!=null) for (int i=0;i<before.length;i++)
                before[i]=countReward(player.getInventory().getItem(i));
        }

        private static int countReward(ItemStack stack) {
            if (stack.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem ||
                    stack.getItem() instanceof com.abovethememe.item.SeveredHealthBarItem) return stack.getCount();
            return 0;
        }

        private void findReward() {
            var player=Minecraft.getInstance().player;
            if (player==null || !reward.isEmpty()) return;
            for (int i=0;i<before.length;i++) {
                var stack=player.getInventory().getItem(i);
                if (countReward(stack)>before[i]) {
                    destination=i;
                    reward=stack.copyWithCount(1);
                    return;
                }
            }
        }

        boolean matches(TraitEntry other) {
            return entry!=null && other.kind()==entry.kind() && other.traitBit()==entry.traitBit()
                    && Objects.equals(other.keyId(),entry.keyId());
        }

        void confirm(List<TraitEntry> rows,OpenTraitSeverScreenPacket response) {
            if (confirmed!=0) return;
            boolean changed = entry==null ? response.currentHp()<oldHp :
                    rows.stream().noneMatch(row -> matches(row) && !row.severed());
            if (changed) confirmed=Math.max(start+118,clock());
        }

        boolean paint(ThreadCanvas c,Layout layout,long now) {
            long age=now-start;

            float retreat=unit((age-22)/401f);
            float x=wire.atX(split), y=wire.atY(split);
            if (retreat<1) {
                float spring=ease(retreat);
                float a=split*(1-spring),b=mix(split,1,spring);
                float whip=sin(retreat*12.2f)*14*(1-retreat);
                float opacity=1-retreat;
                float sx=wire.atX(a)-dirY*whip,sy=wire.atY(a)+dirX*whip;
                float ex=wire.atX(b)+dirY*whip,ey=wire.atY(b)-dirX*whip;
                var left=new Silk(wire.x(),wire.y(),sx,sy,-whip*.65f);
                var right=new Silk(ex,ey,wire.u(),wire.v(),whip*.65f);
                c.silk(left,0,1,rgb,opacity,1.34f,false,0);
                c.silk(right,0,1,rgb,opacity,1.34f,false,0);
                c.spark(sx,sy,6,rgb,opacity);
                c.spark(ex,ey,6,rgb,opacity);
                float strike=ease(age/104f);
                float fade=1-unit((age-76)/171f);
                float u=x+dirX*(strike*54-24),v=y+dirY*(strike*54-24);
                float fx=x-dirX*24*fade,fy=y-dirY*24*fade;
                c.line(fx,fy,u,v,6.1f,rgb,.25f*fade);
                c.line(fx,fy,u,v,1.53f,PEARL,fade);
                c.spark(x,y,13*strike,rgb,fade);
                c.arc(x,y,4+spring*19,-retreat*2,6.28f,.83f,rgb,fade*.6f);
                for(int i=0;i<12;i++) {
                    float angle=i*2.4f;
                    float r=(10+(i*7)%19)*spring;
                    float px=x+r*cos(angle),py=y+r*sin(angle)+10*retreat*retreat;
                    c.line(px,py,px+cos(angle)*3,py+sin(angle)*3,.94f,(i&1)==0?PEARL:rgb,opacity);
                }
            }
            if (confirmed==0) return age<2400;
            if (now<confirmed) return true;
            findReward();
            float t=unit((now-confirmed)/600f);
            if (t>=1) return false;
            float k=t*t*(3-2*t);
            boolean hotbar=destination>=0 && destination<9;
            float goal=layout.cx()+(hotbar?(destination-4)*20:0);
            float px=mix(x,goal,k),py=mix(y,layout.h-(hotbar?11:-12),k)-sin(t*3.14159f)*35;
            float tail=unit(t-.045f),j=tail*tail*(3-2*tail);
            float tx=mix(x,goal,j),ty=mix(y,layout.h-(hotbar?11:-12),j)-sin(tail*3.14159f)*35;
            c.line(tx,ty,px,py,3.7f,rgb,.25f*(1-t));
            c.line(tx,ty,px,py,1.12f,PEARL,.86f*(1-t));
            float a=unit((1-t)*5);
            if (t>.72f && !gathered) {
                gathered=true;
                var player=Minecraft.getInstance().player;
                if (player!=null) player.playSound(SoundEvents.BOOK_PAGE_TURN,.18f,1.53f);
            }
            float r=(.45f+.62f*ease(t*5))*(1-.13f*k);
            c.glow(px,py,18*r,rgb,.64f*a);
            if (!reward.isEmpty()) c.receipt(reward,px,py,r);
            else c.spark(px,py,6*r,rgb,a);
            if (hotbar && t>.73f) {
                float pulse=(t-.73f)/.27f;
                c.arc(goal,layout.h-11,6+pulse*9,pulse*2,6.28f,.96f,GOLD,1-pulse);
            }
            c.spark(px+4*r,py-6*r,4.3f,rgb,a);
            return true;
        }
    }
}

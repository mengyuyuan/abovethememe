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
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.abovethememe.client.gui.ThreadCanvas.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** A live view of the same authoritative rows as TraitSeverScreen, with no separate cut protocol. */
final class ConceptThreads {
    private static final ConceptBranch[] BRANCHES = ConceptBranch.values();
    private final ThreadMatter matter = new ThreadMatter();
    private final TraitSeverScreen owner;
    private final Map<ConceptBranch,List<TraitEntry>> groups = new EnumMap<>(ConceptBranch.class);
    private final Set<TraitEntry> graftedLaws = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Stroke> strokes = new ArrayList<>();
    private long opened = clock();
    private long unfolded, hoveredAt;
    private int page, mask;
    private float focus;
    private OpenTraitSeverScreenPacket data;
    private ConceptBranch active;
    private TraitEntry hovered;
    private Layout layout;
    private Fold closing;
    private record Origin(int id,float x,float y,long time) {}
    private static Origin pendingSlot;
    private Origin origin;

    static void liftFromSlot(int id,float x,float y) {
        pendingSlot=new Origin(id,x,y,clock());
    }

    ConceptThreads(TraitSeverScreen screen, OpenTraitSeverScreenPacket packet) {
        owner = screen;
        refresh(packet,false);
    }

    TraitEntry hover() { return hovered; }

    void filterChanged() {
        resetPointer();
        page=0;
        refresh(data,true);
        if (owner.searching()) pointFirst();
    }

    void pointFirst() {
        if (groups.isEmpty()) return;
        var requested=owner.searchBranch();
        var next=requested!=null && groups.containsKey(requested) ? requested :
                groups.containsKey(ConceptBranch.INFECTION) ? ConceptBranch.INFECTION : groups.keySet().iterator().next();
        if (active!=next) select(next,clock());
    }

    void refresh(OpenTraitSeverScreenPacket packet, boolean same) {
        if (!same) {
            active = null;
            focus = 0;
            page = 0;
            strokes.clear();
            closing = null;
            collapsed = null;
            opened = clock();
            origin=packet.targetMode()==MODE_CONTAINER_SLOT && pendingSlot!=null
                    && pendingSlot.id==packet.entityId() && opened-pendingSlot.time<2000 ? pendingSlot : null;
            pendingSlot=null;
            resetPointer();
        }
        matter.reset();
        data = packet;
        frame = 0;
        if (!same) layout = null;
        List<TraitEntry> entries = owner.strands();
        groups.clear();
        graftedLaws.clear();
        mask = 0;
        for (var row : entries) {
            int bits = ConceptBranch.classify(row, packet.targetMode());
            if (ConceptBranch.graftedLaw(bits)) graftedLaws.add(row);
            mask |= bits;
            for (var kind : BRANCHES) if ((kind.bit() & bits) != 0)
                groups.computeIfAbsent(kind,k -> new ArrayList<>()).add(row);
        }
        if (packet.targetMode()==MODE_SELF || packet.targetMode()==MODE_ENTITY) {
            prioritizePlayerRows(groups.get(ConceptBranch.TRAIT),groups.get(ConceptBranch.GRAFT));
        }
        if (active != null && !groups.containsKey(active)) active = null;
        hovered = null;
        if (!same) {
            active=openingBranch(packet.targetMode(),mask);
            if (active!=null) unfolded=opened+(active==ConceptBranch.LAW ? 230 : 300);
        }
        if (same) for (var stroke : strokes) stroke.confirm(packet.entries(),packet);
    }

    static ConceptBranch openingBranch(int mode, int mask) {
        if (mode==MODE_WORLD) return (mask & ConceptBranch.LAW.bit())!=0 ? ConceptBranch.LAW : null;
        if (mode==MODE_SELF || mode==MODE_ENTITY) {
            if ((mask & ConceptBranch.INFECTION.bit())!=0) return ConceptBranch.INFECTION;
        } else if (mode!=MODE_BLOCK) return null;
        return (mask & ConceptBranch.GRAFT.bit())!=0 ? ConceptBranch.GRAFT : null;
    }

    // Keep the player's own bars together even when cutting creative mode removes
    // unrelated rows (e.g. the immunity entry). Preserve order within each group.
    static void prioritizePlayerRows(List<TraitEntry> traits,List<TraitEntry> grafts) {
        if (traits==null || traits.stream().noneMatch(ConceptThreads::playerBar)) return;
        var attached=grafts==null ? java.util.Set.of() : java.util.Set.copyOf(grafts);
        traits.sort(java.util.Comparator.comparingInt(row ->
                attached.contains(row) ? 0 : playerBar(row) ? 1 : 2));
    }

    private static boolean playerBar(TraitEntry row) {
        return row.kind()==KIND_HUD_TRAIT && row.keyId()!=null && row.keyId().startsWith("hud:");
    }

    /** A single geometry snapshot for drawing and picking. Only the player can move the cutting edge. */
    static final class Layout {
        final int w,h;
        // Fixed locations in a shallow volume around the subject. The left and right
        // fans are deliberately asymmetric. Hidden branches leave their space vacant.
        private record Place(float x, float y, float depth) {}
        private static final Place[] PLACES = new Place[BRANCHES.length];
        static {
            for (var kind : BRANCHES) PLACES[kind.ordinal()] = switch (kind) {
                case SKILL    -> new Place(-.72f, -.94f, .84f);
                case FORM     -> new Place(-.93f, -.52f, .19f);
                case EFFECT   -> new Place(-.62f, -.14f, .73f);
                case INFECTION -> new Place(-.92f, .24f, .91f);
                case RELATION -> new Place(-.75f,  .59f, .39f);
                case LAW      -> new Place(-.54f,  .92f, .10f);
                case GRAFT    -> new Place( .50f, -.99f, .68f);
                case TRAIT    -> new Place( .81f, -.61f, .96f);
                case ACT      -> new Place( .62f, -.14f, .12f);
                case SOUND    -> new Place( .88f,  .28f, .79f);
                case DATA     -> new Place( .60f,  .83f, .42f);
            };
        }
        final ThreadSight.Anchor anchor;
        Silk stem;
        final Node[] nodes=new Node[BRANCHES.length];
        final float dx,dy,time;
        final Silk[] wires;
        final float[] release;

        Layout(int w,int h,int mask,ThreadSight.Anchor p,Layout previous,
               float time,float age,float dt,float mx,float my,ConceptBranch selected) {
            this.w=w;
            this.h=h;
            this.anchor=p;
            this.time=time;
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
            float size=clamp(Math.min(w/534f,h/300f),.55f,1.45f);
            float reach=cx()-leafWidth()-37-24*clamp(w/534f,.52f,1.2f);
            float radius=Math.min(reach,clamp(w*.189f,44,190));
            float spread=clamp((h-115)*.5f,46,159);
            for (var kind:BRANCHES) {
                if ((mask & kind.bit())==0) continue;
                int i=kind.ordinal();
                Place place=PLACES[i];
                int side=place.x<0 ? -1 : 1;
                float angle=place.y;
                float depth=place.depth;
                float phase=i*2.39996f+side*.68f;
                float drift=time*(.82f+.16f*cos(phase))+phase;
                Node old=previous==null ? null : previous.node(kind);
                float weight=old==null ? 0 : old.weight;
                weight=mix(weight,kind==selected?1:0,1-(float)Math.exp(-dt*12));
                // Depth controls both parallax and the amplitude of the slow idle motion.
                // Avoid moving the whole group when a label is expanded or removed.
                float z=depth-.46f;
                float sway=size*(.54f+.58f*depth)*(1-.79f*weight);
                float x=cx()+dx+place.x*radius+pointerX*z*24*size
                        +sway*(5.2f*cos(drift)+1.6f*sin(drift*1.61f));
                float y=cy()+dy+angle*spread+pointerY*z*13*size
                        +sway*(4.4f*sin(drift)+1.1f*cos(drift*1.73f));
                float near=smooth(1-(float)Math.hypot(mx-x,my-y)/36f);
                x+=(mx-x)*near*.18f;
                y+=(my-y)*near*.16f;
                x=cx()+side*clamp((x-cx())*side,35,reach);
                y=clamp(y,43,h-64);
                // Keep the attachment on the projected body. Let the lettering settle as
                // the cursor approaches it, without moving the cut line under a still hand.
                float sx=p.x()+side*Math.min(p.radius(),radius*.42f)*(.98f-.32f*angle*angle);
                float sy=p.y()+angle*p.span()+1.2f*sin(drift+.85f);
                float t=unit((age-i*17)/385f);
                float bloom=ease(t)+.077f*sin(t*3.14159f)*t;
                float swing=sin(t*3.14159f)*side;
                x=mix(sx,x,bloom)+swing*6*angle;
                y=mix(sy,y,bloom)-swing*size*13;
                if (old!=null && t>=1 && old.alpha>=1) {
                    float settle=1-(float)Math.exp(-dt*(17-10*near));
                    x=mix(old.x,x,settle);
                    y=mix(old.y,y,settle);
                }
                float bow=size*(sin(drift*1.23f)*4.8f+side*5*cos(phase)+angle*4+4.5f)*(1-.84f*weight);
                var root=new Silk(sx,sy,x-side*(17*bloom),y,bow*bloom);
                nodes[i]=new Node(x,y,side,depth,ease(t),weight,root);
            }
        }

        float cx() { return w*.5f; }
        float cy() { return h*.5f-10; }
        int leafWidth() { return Math.round(clamp(w*.18f-4,54,180)); }
        int rows() { return Math.max(3,Math.min(12,(h-119)/19)); }
        float pitch() { return clamp((h-115f)/rows(),16,31); }
        float healthWidth() { return clamp(w*.176f,72,130); }
        Node node(ConceptBranch kind) { return nodes[kind.ordinal()]; }
        float pagerX(int side) {return cx()+side*(cx()-leafWidth()*.5f-12);}
        float pagerY() {return 32;}

        void unfold(Node node,int count,long elapsed,float mx,float my) {
            float size=clamp(w/534f,.52f,1.2f);
            // Start splitting past the outermost label. A single gently bowed stem
            // reaches this point, so hovering does not shuffle the rest of the fan.
            float neck=node.x+node.side*16;
            float sx=neck;
            for (var other:nodes) {
                if (other==null || other.side!=node.side) continue;
                float edge=other.x+node.side*16;
                if ((edge-sx)*node.side>0) sx=edge;
            }
            stem=Math.abs(neck-sx)<1 ? null : new Silk(neck,node.y,sx,node.y,
                    Math.min(3,Math.abs(neck-sx)*.09f)*sin(time*1.42f+node.side));
            float spread=(count-1)*pitch()*.5f;
            float center=clamp(node.y,53+spread,h-74-spread);
            for (int i=0;i<count;i++) {
                float k=i-(count-1)*.5f;
                float angle=k/Math.max(1,count*.5f);
                float phase=i*1.71f+node.side;
                float drift=time*(1.18f+.27f*cos(phase))+phase;
                float outside=6+size*(4+13*angle*angle+3*sin(angle*4+node.side)+1.8f*sin(drift));
                float x=cx()+node.side*(cx()-leafWidth()-outside);
                float y=center+k*pitch()+size*(1.65f*sin(drift)+1.15f*cos(drift*.8f+1.4f));
                float sy=node.y+angle*(stem==null ? Math.min(6,2+count*.46f) : .7f);
                // A shared wave maintains separation between adjacent strands.
                float bow=size*(3.3f*sin(time*1.56f+node.side)+angle*4+2);
                // End all vertical bends at the same horizontal position. Unequal label
                // lengths or bobbing endpoints must not make the longer strands cross.
                float lane=cx()-leafWidth()-6-22*size-Math.abs(sx-cx());
                float turn=clamp(lane*.9f/Math.max(1,Math.abs(x-sx)),.35f,.78f);
                var wire=new Silk(sx,sy,x,y,bow,turn);
                float d=wire.distance(mx,my);
                float t=wire.at(mx);
                float attraction=unit(1-d/16f)*4*t*(1-t);
                bow+=clamp((my-wire.atY(t))*.36f*attraction,-3,3);
                wires[i]=new Silk(sx,sy,x,y,bow,turn);
                release[i]=ease((elapsed-i*15-(stem==null ? 0 : 72))/262f);
            }
        }
    }

    record Node(float x,float y,int side,float depth,float alpha,float weight,Silk root) {}

    private void branches(ThreadCanvas c) {
        for (var kind:BRANCHES) {
            Node n=layout.node(kind);
            if (n==null || n.alpha<=0) continue;
            float weight=n.weight;
            float a=n.alpha*(1-focus*.37f*(1-weight))*(.67f+.33f*Math.max(n.depth,weight));
            var s=n.root;
            float phase=kind.ordinal()*2.57f;
            float pull=1-weight*.77f;
            int tone=kind==ConceptBranch.INFECTION ? 0xFF9FAF : weight>.32f ? WARM : SILVER;
            if (!inspectingStack()) {
                c.wisp(s,1,tone,.55f*a,phase,(7+2*cos(phase))*pull);
                c.wisp(s,1,PEARL,.31f*a,-phase,-(5+sin(phase))*pull);
            }
            c.silk(s,0,1,tone,a*(.72f+.16f*n.depth+.2f*weight),.34f+.27f*n.depth+.32f*weight,true,phase*.13f);
            c.glow(s.x(),s.y(),2.25f+weight*1.4f,tone,.55f*a);
            // The initial contact travels from the selected node back into its subject.
            if (kind==active) {
                float t=unit((frame-unfolded)/368f);
                if (t<1) c.glint(s.atX(1-t),s.atY(1-t),4.6f,WARM,sin(t*3.14159f));
            }
        }
        for (var kind:BRANCHES) {
            var n=layout.node(kind);
            if (n==null || n.alpha<=0) continue;
            float weight=n.weight;
            int side=n.side;
            float t=smooth((n.alpha-.44f)/.56f);
            float a=t*(1-focus*.25f*(1-weight))*(.76f+.24f*Math.max(n.depth,weight));
            float x=n.x,y=n.y;
            float phase=kind.ordinal()*2.39996f+c.time*.96f;
            float turn=sin(phase);
            float gx=n.root.u(),gy=n.root.v();
            float slant=side*(.23f+.17f*turn+.34f*weight)-1.57f;
            float r=3.45f+3.2f*n.depth+weight*1.5f;
            c.glow(gx,gy,r*1.3f,weight>.35f?WARM:SILVER,(.18f+.29f*weight)*a);
            c.splinter(gx,gy,slant,r,(1.4f+.65f*turn)+.6f*weight,turn,weight>.35f?WARM:SILVER,a);
            if (weight>.01f) {
                c.splinter(gx-3.6f*side,gy+1.8f,slant+.32f*side,3.1f*weight,.7f,-turn,WARM,a*weight);
                c.glint(gx,gy,3.7f,WARM,a*weight);
                c.fade(x-11*side,y+6,x+14*side,y+6,.47f,WARM,a*weight,0);
            }
            // The two-character inscriptions float on the strand with a small optical gap.
            String first=kind.label.substring(0,1),last=kind.label.substring(1);
            int ink=kind==ConceptBranch.INFECTION ? 0xFFB6C4 : weight>.26f ? WARM : PEARL;
            float tx=x+side*1.2f;
            float gap=.7f+weight;
            // A stable scale per depth plane keeps the glyphs from pulsating.
            float scale=c.pixel>.55f ? 1 : n.depth>.7f ? 1.12f : n.depth<.26f ? .91f : 1;
            c.text(first,tx-gap-c.font.width(first)*scale,y-4*scale-weight,ink,a,scale);
            c.text(last,tx+gap,y-4*scale-weight,ink,a,scale);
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
        leavingKnot=false;
        active=kind;
        page=0;
        unfolded=now;
        hovered=null;
        var player=Minecraft.getInstance().player;
        if (player!=null) player.playSound(SoundEvents.AMETHYST_BLOCK_HIT,.06f,1.5f);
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
                c.glint(path.atX(k),path.atY(k),2.5f,rgb,(1-t)*.7f);
            }
            return true;
        }
    }

    private void fold(Layout old,long now) {
        if (old!=null && active!=null) closing=new Fold(old.wires,old.release,now,WARM);
    }

    private record Point(float x,float y,long time) {}
    private final java.util.ArrayDeque<Point> trail=new java.util.ArrayDeque<>();
    private Point pointer;
    private long frame;
    private ConceptBranch collapsed;

    private boolean leavingKnot;

    void resetPointer() {
        leavingKnot=false;
        pointer=null;
        trail.clear();
    }

    private static boolean command(TraitEntry row) {
        return WavePicker.page(row) || ActionRouteScreen.editable(row) || ItemLooks.switchRow(row)
                || row.kind()==KIND_WORLD_TRAIT && "world:open".equals(row.keyId());
    }

    // Moving out from the category to read a label can intersect several other
    // curved strands. A transverse stroke or a return from the labels cuts as usual.
    static boolean towardNames(Node knot,float x,float y,float dx,float dy) {
        if (dx*knot.side<=0) return false;
        float rx=x-knot.x, ry=y-knot.y;
        float cross=rx*dy-ry*dx;
        return rx*dx+ry*dy>0 && cross*cross<=(64+.12f*(rx*rx+ry*ry))*(dx*dx+dy*dy);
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
        if (owner.pointing() || from==null || active==null || layout==null || !groups.containsKey(active)) return;
        // When a server response has just rearranged the list, use the next painted layout.
        if (frame==0 || frame<unfolded || page>=pages()) return;
        float dx=x-from.x,dy=y-from.y;
        Node knot=layout.node(active);
        if ((from.x-knot.x)*knot.side<=16) leavingKnot=true;
        leavingKnot=leavingKnot && towardNames(knot,x,y,dx,dy);
        if (leavingKnot) return;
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
        var kind=matter.kind(row,active);
        var stroke=new Stroke(row,path,from.x+dx*first,kind.ink,0,dx,dy);
        stroke.weightless=kind==ThreadMatter.Kind.WEIGHT;
        strokes.add(stroke);
        owner.fireCutEntry(row,from.x,from.y,x,y);
    }

    boolean hasLocalCutAt(double x, double y, double z) {
        if (!livingTarget() || strokes.isEmpty()) return false;
        var level = Minecraft.getInstance().level;
        var target = level == null ? null : level.getEntity(data.entityId());
        if (target == null || !target.getBoundingBox().inflate(.45).contains(x,y,z)) return false;
        for (var stroke : strokes) if (stroke.confirmed==0) return true;
        return false;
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
                c.fade(prev.x,prev.y,pt.x,pt.y,.83f*t,PEARL,.42f*t,.84f*t);
            }
            prev=pt;
        }
        if (pointer==null) return;
        float x=pointer.x,y=pointer.y;
        boolean live=hovered!=null && !command(hovered) && !hovered.severed();
        int rgb=live ? WARM : PEARL;
        float a=reveal*(live ? 1 : .88f);
        c.fade(x,y+.7f,x+7.1f,y-7.1f,1.4f,INK,a,.15f*a);
        c.splinter(x+3.9f,y-4.2f,2.30f,5.8f,1.1f,.49f,rgb,a);
        if (live) c.glint(x,y,3.6f,rgb,.85f*a);
    }

    private float glanceX,glanceY;
    private float iconSize;

    private boolean inspectingStack() {
        return data.targetMode()==MODE_CONTAINER_SLOT || data.targetMode()==MODE_OFFHAND_ITEM;
    }

    private ThreadSight.Anchor subject(GuiGraphics gui,int w,int h,int mx,int my,long now) {
        if (inspectingStack()) {
            float age=(now-opened)*.001f, lift=smooth(age/.36f);
            iconSize=mix(16,Math.min(92,Math.min(h*.225f,w*.124f)),lift);
            float x=mix(origin==null ? w*.5f : origin.x*w,w*.5f+clamp((mx-w*.5f)*.035f,-4,4),lift);
            float y=mix(origin==null ? h*.72f : origin.y*h,h*.468f+sin(age*1.66f)*3, lift)
                    -sin(lift*3.141593f)*9;
            // Attach inside the icon. A diagonal tool is mostly transparent at the edge of its square.
            return new ThreadSight.Anchor(x,y,iconSize*.073f,iconSize*.04f);
        }
        if (data.targetMode()!=MODE_SELF)
            return ThreadSight.project(data.targetMode(),data.entityId(),data.targetPos(),w,h);
        var mc=Minecraft.getInstance();
        if (mc.player==null || !mc.options.getCameraType().isFirstPerson())
            return ThreadSight.project(MODE_ENTITY,data.entityId(),data.targetPos(),w,h);
        // Project a local reflection in first person. Use the equipped player directly,
        // with the same pose isolation as the precision inspector. Never switch cameras.
        var player=mc.player;
        float seconds=(now-opened)*.001f;
        float reveal=ease(seconds/.4f);
        int cx=w/2;
        // A player on a wall or floor has a rotated collision box, but the portrait faces the viewer.
        boolean flat=com.abovethememe.client.dayun.Flat2dPose.flatPortrait(player);
        float height=flat ? player.getType().getHeight() : Math.max(.85f,player.getBbHeight());
        float width=flat ? player.getType().getWidth() : Math.max(.6f,player.getBbWidth());
        int scale=Math.max(1,Math.round(Math.min(Math.min(h*.425f,191)/height,w*.111f/width)));
        float cy=h*.465f+3.1f*sin(seconds*1.52f)+(1-reveal)*14;
        int feet=Math.round(cy+height*scale*.5f);
        float follow=frame==0 ? 1 : 1-(float)Math.exp(-.009f*(now-frame));
        glanceX=mix(glanceX,clamp((cx-mx)*.16f,-22,22),follow);
        glanceY=mix(glanceY,clamp((cy-my)*.10f,-10,10),follow);
        TraitSeverScreen.drawPortrait(gui,player,cx,feet,scale,
                glanceX+2.7f*sin(seconds*.92f)+(1-reveal)*24,glanceY);
        return new ThreadSight.Anchor(cx,cy,height*scale*.345f,width*scale*.48f);
    }

    void release() { matter.reset(); }

    void draw(GuiGraphics gui,int w,int h,int mx,int my) {
        long now=clock();
        var anchor=subject(gui,w,h,mx,my,now);
        matter.glass.before(gui,anchor.x(),anchor.y(),now);
        var c=new ThreadCanvas(gui,Minecraft.getInstance().font,now-opened);
        if (layout==null || layout.w!=w || layout.h!=h) {
            resetPointer();
            closing=null;
        }
        if (pointer==null) pointer=new Point(mx,my,now);
        float dt=clamp((now-frame)*.001f,0,.16f);
        frame=now;
        var previous=layout;
        layout=new Layout(w,h,mask,anchor,previous,c.time,now-opened,dt,mx,my,active);
        var touched=branchAt(mx,my);
        if (collapsed!=touched) {
            collapsed=null;
            if (touched!=null && touched!=active) fold(previous,now);
            select(touched,now);
        }
        page=Math.min(page,pages()-1);
        matter.frame(data,c.time);
        if (active!=null) {
            layout.unfold(layout.node(active),count(),now-unfolded,mx,my);
            for (int i=0;i<count();i++) {
                var line=layout.wires[i];
                if (line!=null) layout.wires[i]=matter.tension(line,matter.kind(row(i),active),mx,my,layout.release[i]);
            }
        }
        int hot=leafAt(mx,my);
        TraitEntry current=hot<0 ? null : row(hot);
        if (current!=hovered) { hovered=current; hoveredAt=now; }
        float t=ease((now-opened)/320f);
        focus=mix(focus,active==null ? 0 : 1,1-(float)Math.exp(-dt*10));
        c.shadeWorld(w,h,t,focus);
        if (inspectingStack() && !data.previewItem().isEmpty()) {
            c.glow(anchor.x(),anchor.y(),iconSize*2.15f,INK,.89f*t);
            c.glow(anchor.x(),anchor.y(),iconSize*.8f,INK,.86f*t);
            c.glow(anchor.x(),anchor.y(),iconSize*.65f,0x86BDFF,.31f*t);
            c.receipt(data.previewItem(),anchor.x(),anchor.y(),iconSize/16);
        }
        if (closing!=null && !closing.paint(c,now)) closing=null;
        if (data.targetMode()==MODE_WORLD) {
            // Latitude and orbit, drawn on the same focal plane as the strands.
            float x=anchor.x(),y=anchor.y(),r=Math.min(h,w)*.081f;
            c.glow(x,y,r*1.6f,INK,.63f*t);
            for (int i=0;i<3;i++) {
                float phi=.43f*i-.4f, b=i==0?1:.24f+.13f*sin(c.time*.45f+i);
                float oldX=x+r*cos(phi),oldY=y+r*sin(phi);
                for (int j=1;j<=48;j++) {
                    float a=j*.1308997f;
                    float px=x+r*(cos(a)*cos(phi)-b*sin(a)*sin(phi));
                    float py=y+r*(cos(a)*sin(phi)+b*sin(a)*cos(phi));
                    c.line(oldX,oldY,px,py,.56f,i==1?WARM:PEARL,t*(.52f+.42f*sin(c.time+i+a)));
                    oldX=px; oldY=py;
                }
            }
            c.glint(x,y,4.2f,WARM,t);
        }
        branches(c);
        header(c,mx,my,t);
        owner.margins(c,mx,my,t);
        if (active!=null) leaves(c,hot,now,t);
        footer(c,now,t);
        for (int i=strokes.size()-1;i>=0;i--) {
            if (!strokes.get(i).paint(c,layout,now)) strokes.remove(i);
        }
        blade(c,now,t);
        c.submit();
    }


    private boolean livingTarget() {
        return data.targetMode()==MODE_ENTITY || data.targetMode()==MODE_SELF;
    }

    private boolean healthAt(float x,float y) {
        return livingTarget() && Math.abs(x-layout.cx())<=layout.healthWidth()*.5f && Math.abs(y-28)<=6;
    }

    private float cutFraction(float x) { return clamp(.5f+(layout.cx()-x)/layout.healthWidth(),.05f,1); }

    private void header(ThreadCanvas c,int mx,int my,float alpha) {
        float cx=layout.cx();
        float nearTop=smooth(1-(my-22)/37f)*alpha;
        float skin=alpha*(1-focus*.2f)+.15f*nearTop;
        if (!owner.searching()) c.center(c.fit(data.entityName(),layout.w-164),cx,16,PEARL,skin);
        if (owner.pointing()) nearTop=alpha;
        if (nearTop>.02f) {
            c.center(owner.searching()?"收起搜索":"F  搜索",32,14,mx<63 && my<=23 ? WARM : SILVER,nearTop);
            c.center(owner.pointing()?"Tab  恢复划切":"Tab  点选",layout.w-43,14,mx>=layout.w-80 && my<=23 ? WARM : SILVER,nearTop);
        }
        if (!livingTarget()) return;
        float length=layout.healthWidth();
        float x=cx-length*.5f, right=x+length;
        float end=x+length*unit(data.currentHp()/Math.max(1,data.maxHp()));
        float rise=smooth(1-Math.abs(my-28)/20f)*smooth(1-Math.max(0,Math.abs(cx-mx)-length*.5f)/20f);
        float width=.95f+rise*1.2f;
        c.line(x,28,right,28,width+1.2f,INK,.54f*skin);
        c.line(x,28,end,28,width,0xEE9996,skin);
        c.fade(x,28-width*.35f,end,28-width*.35f,.36f,PEARL,.62f*skin,.09f*skin);
        c.line(end,26.7f,end,29.3f,.5f,PEARL,skin);
        matter.pulse(c,x,end,skin);
        if (healthAt(mx,my)) {
            float hp = com.abovethememe.item.SeveredHealthBarItem.previewCut(data.currentHp(),cutFraction(mx));
            c.line(mx,24,mx,32,.65f,PEARL,alpha);
            c.line(mx,28,right,28,width,WARM,.85f*alpha);
            c.center(String.format(java.util.Locale.ROOT,"切下 %.1f HP",hp),cx,40,WARM,alpha);
        }
    }

    private static final java.util.regex.Pattern STAGE = java.util.regex.Pattern.compile(" +\\(Stage (\\d+)\\)$");
    private static final java.util.regex.Pattern GLOSS = java.util.regex.Pattern.compile(" +\\([A-Za-z][A-Za-z/\\s-]+\\)$");

    private String shortName(TraitEntry row) {
        String s = owner.entryTitle(row);
        if (s.startsWith("[已嫁接法则] ")) s=s.substring("[已嫁接法则] ".length());
        int end = s.startsWith("[") ? s.indexOf(']') : s.startsWith("【") ? s.indexOf('】') : -1;
        String label = end>0 && end<s.length()-1 ? s.substring(end+1).trim() : s;
        if (label.isEmpty()) label=s;
        if (playerBar(row)) {
            return switch (row.keyId()) {
                case "hud:backpack" -> "主背包 · 27 格";
                case "hud:hotbar_all" -> "快捷栏 · 9 格";
                case "hud:hotbar_slot" -> "快捷栏单格" + (s.contains("#") ? " "+s.substring(s.indexOf('#')).replace(")","") : "");
                case "hud:hunger" -> "饥饿条";
                case "hud:air" -> "氧气条";
                case "hud:xp" -> "经验条";
                case "hud:gamemode" -> row.severed() ? "模式核心" : label.replace("游戏模式：","");
                default -> label;
            };
        }
        if ("world:open".equals(row.keyId())) return "世界与时空";
        if (row.kind()==KIND_BIO_PASSIVE || row.kind()==KIND_HUD_TRAIT) {
            if ("bio:voice".equals(row.keyId())) return "生物叫声";
            if ("bio:silent_footsteps".equals(row.keyId())) return "脚步与振动";
        }
        if (label.chars().anyMatch(ch -> ch>=0x4e00 && ch<=0x9fff)) {
            label=GLOSS.matcher(label).replaceFirst("");
            label=STAGE.matcher(label).replaceFirst(" · $1 阶");
        }
        // Native tool titles repeat the inspected item's registry key. Retain the source
        // on grafts so two different tools with the same action can still be distinguished.
        if (row.keyId()!=null && row.keyId().startsWith("tool_rating:") && !row.keyId().startsWith("tool_rating:take/")
                && !row.sourceItem().isEmpty() && label.endsWith(" · "+row.sourceItem())) {
            label=label.substring(0,label.length()-row.sourceItem().length()-3);
        }
        if (ActionRouteScreen.editable(row)) label="调整 · "+label;
        return label;
    }

    private void leaves(ThreadCanvas c,int hot,long now,float alpha) {
        Node node=layout.node(active);
        int side=node.side, count=count();
        int lw=layout.leafWidth();
        if (layout.stem!=null && count>0) {
            c.silk(layout.stem,0,ease((now-unfolded)/105f),WARM,alpha*.81f,.68f,true,.24f);
        }
        for (int i=0;i<count;i++) {
            var row=row(i);
            float t=layout.release[i];
            if (t<=0) continue;
            boolean selected=hot==i;
            float lit=selected ? ease((now-hoveredAt)/135f) : 0;
            Silk s=layout.wires[i];
            float a=alpha*t*(row.severed()?.53f:selected||hot<0?1:.77f);
            boolean breaking=false;
            for (var cut:strokes) {
                if (cut.matches(row) && (cut.confirmed==0 || now-cut.start<440)) {
                    breaking=true;
                    break;
                }
            }
            boolean locked=ConceptBranch.infection(row) && row.severed();
            if (!breaking && (!row.severed() || locked)) {
                var material=matter.kind(row,active);
                c.silk(s,0,t,selected?PEARL:material.ink,a*(.86f+.14f*lit),.57f+.35f*lit,selected,i*.353f);
                if (t>.95f) matter.ornament(c,data,material,s,lit,a,now);
                if (selected) {
                    c.wisp(s,t,WARM,a*.66f*lit,i,3.2f);
                    c.glint(s.atX(.8f),s.atY(.8f),2.2f,WARM,a*lit);
                }
            }
            float x=s.atX(t),y=s.atY(t);
            float ink=smooth((t-.58f)/.42f)*a;
            String text=shortName(row);
            if (active==ConceptBranch.INFECTION && c.font.width(text)>lw-8) text=text.replace(" · "," ");
            String name=c.fit(text,lw-8);
            float width=c.font.width(name);
            float tx=side>0?x+7:x-7-width;
            if (row.severed() && !locked) {
                c.fade(tx,y,tx+width,y,.55f,SILVER,.84f*ink,ink);
            } else if (!breaking) {
                c.splinter(x,y,-1.14f+lit*.25f,2.65f+lit*1.8f,1+lit*.32f,.6f,selected?WARM:PEARL,a);
                if (selected) {
                    c.glow(x,y,6.8f,WARM,.38f*lit);
                    c.fade(x+side*5,y+6,x+side*(width+10)*lit,y+6,.5f,WARM,.92f*lit,0);
                }
            }
            int tint=active==ConceptBranch.INFECTION?0xFFCCD4:graftedLaws.contains(row)?0xFFE2B5:row.severed()?SILVER:PEARL;
            c.text(name,tx,y-4-lit,selected?WARM:tint,ink);
        }
        if (pages()>1) {
            float x=layout.pagerX(side),y=layout.pagerY();
            boolean near=pointer!=null && Math.abs(pointer.x-x)<31 && Math.abs(pointer.y-y)<9;
            c.center((page+1)+" / "+pages(),x,y,near?WARM:SILVER,alpha*.92f);
            for (int sign : new int[]{-1,1}) {
                float a=alpha*(near?.94f:.65f);
                c.line(x+21*sign,y-2,x+23*sign,y,.72f,PEARL,a);
                c.line(x+21*sign,y+2,x+23*sign,y,.72f,PEARL,a);
            }
        }
    }

    /** Only a deliberate pause reveals the description. The precise view retains all the text. */
    private void footer(ThreadCanvas c,long now,float alpha) {
        int h=layout.h;
        int foot=h-(Minecraft.getInstance().player.isCreative() ? 28 : 49);
        if (groups.isEmpty()) {
            c.center("没有可展开的特性",layout.cx(),foot-8,SILVER,alpha);
            return;
        }
        if (hovered==null || !strokes.isEmpty()) return;
        float a=ease((now-hoveredAt-260)/180f)*alpha;
        if (a<=.01f) return;
        boolean infection=ConceptBranch.infection(hovered);
        String verb=hovered.severed() ? (infection?"完全异化":"已切断") : "world:open".equals(hovered.keyId()) ? "点击查看世界规则" :
                WavePicker.page(hovered) ? "点击选波" :
                ActionRouteScreen.editable(hovered) ? "点击调整" : ItemLooks.switchRow(hovered) ? "点击切换" : owner.pointing() ? "点击切下" : "划过丝线切下";
        if (graftedLaws.contains(hovered) && !ActionRouteScreen.editable(hovered) && !ItemLooks.switchRow(hovered))
            verb=owner.pointing()?"已嫁接法则 · 点击取回":"已嫁接法则 · 划断取回";
        String title=shortName(hovered);
        String label=c.font.width(title)>layout.leafWidth()-8 ? c.fit(title,layout.w-124)+"   ·   "+verb : verb;
        var guide=owner.guide(hovered);
        String use=!infection && !playerBar(hovered) && !guide.use().isEmpty()?guide.use():hovered.detail();
        if ("bio:voice".equals(hovered.keyId())) use="取走叫声，目标将不再发声";
        if ("bio:silent_footsteps".equals(hovered.keyId())) use="走动时不再发声，也不会触发幽匿感测体";
        if (use==null || hovered.severed() && !infection) use="";
        if (hovered.severed() && "hud:gamemode".equals(hovered.keyId())) {
            int current=hovered.title().indexOf("当前");
            if (current>=0) use=hovered.title().substring(current);
        }
        int end=use.length();
        for (char ch : new char[]{'\n','。','！','；'}) {
            int stop=use.indexOf(ch);
            if (stop>0) end=Math.min(end,stop);
        }
        String detail=c.fit(owner.mappedKeys(use.substring(0,end).strip()),Math.min(layout.w-36,(int)(layout.w*.63f)));
        float y=foot-6+(1-a)*3;
        c.center(label,layout.cx(),detail.isBlank()?y:y-12,WARM,a);
        if (!detail.isBlank()) c.center(detail,layout.cx(),y,PEARL,a);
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
            if (owner.searching()) { owner.toggleSearch(); return true; }
            if (active==null) owner.onClose();
            else { fold(layout,clock()); collapsed=active; active=null; hovered=null; }
            return true;
        }
        if (button!=0) return true;
        if (x<=63 && y<=23) { owner.toggleSearch(); return true; }
        if (x>=layout.w-80 && y<=23) { owner.togglePointing(); return true; }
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
                if (entry.severed() || pending(entry) || !command(entry) && !owner.pointing()) return true;
                var wire=layout.wires[i];
                if (!command(entry)) {
                    var kind=matter.kind(entry,active);
                    var stroke=new Stroke(entry,wire,wire.atX(.76f),kind.ink,0,0,-1);
                    stroke.weightless=kind==ThreadMatter.Kind.WEIGHT;
                    strokes.add(stroke);
                }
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
        boolean gathered,weightless;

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
                    stack.getItem() instanceof com.abovethememe.item.SeveredHealthBarItem ||
                    stack.getItem() instanceof com.abovethememe.item.SeveredHudBarItem) return stack.getCount();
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

        // Start each strand at its real knot and peel it back along the original curve.
        // Opposite sides of the incision carry opposite impulses from the player's hand.
        private void unwind(ThreadCanvas c, float end, float t) {
            float span=(split-end)*(1-ease(t));
            float sign=end==0 ? -1 : 1;
            float strength=sin(t*10.5f)*13*(1-t)*(1-t)*sign;
            float x=wire.atX(end), y=wire.atY(end);
            int steps=Math.max(4,(int)(wire.steps(1)*Math.abs(span)));
            float fade=1-smooth(t);
            for (int i=1;i<=steps;i++) {
                float f=(float)i/steps;
                float k=end+span*f;
                float wave=strength*f*sin(4.7f*f-t*7);
                float px=wire.atX(k)-dirY*wave+dirX*strength*f*.62f;
                float py=wire.atY(k)+dirX*wave+dirY*strength*f*.62f;
                if (weightless) py-=f*32*ease(t);
                c.line(x,y,px,py,.56f+.36f*f,rgb,fade);
                x=px; y=py;
            }
            c.glint(x,y,4.8f,rgb,fade);
        }

        private void incision(ThreadCanvas c, float x, float y, long age) {
            float t=unit(age/325f);
            unwind(c,0,t);
            unwind(c,1,t);
            float strike=ease(age/113f);
            float fade=1-smooth((age-48)/178f);
            float cx=x+dirX*(strike*22-12),cy=y+dirY*(strike*22-12);
            float length=30*strike+7;
            float angle=(float)Math.atan2(dirY,dirX);
            c.splinter(cx,cy,angle,length,1.67f*fade,.64f,PEARL,fade);
            c.splinter(cx-dirY*2.4f,cy+dirX*2.4f,angle+.055f,length*.74f,.72f,.32f,rgb,fade*.84f);
            c.glint(x,y,10.5f,rgb,fade);
            for (int i=0;i<6;i++) {
                float d=(i%2==0?1:-1)*(8+i*2.1f)*ease(t);
                float turn=angle+.45f*(i-2.5f);
                float px=x+cos(turn)*d,py=y+sin(turn)*d+t*t*6;
                c.splinter(px,py,turn,2.65f*(1-t),.56f,.7f,i%2==0?PEARL:rgb,1-t);
            }
        }

        boolean paint(ThreadCanvas c,Layout layout,long now) {
            long age=now-start;
            float x=wire.atX(split),y=wire.atY(split);
            if (age<325) incision(c,x,y,age);
            if (confirmed==0) return age<2400;
            if (now<confirmed) return true;
            findReward();
            float t=unit((now-confirmed)/623f);
            if (t>=1) return false;
            boolean hotbar=destination>=0 && destination<9;
            float goal=layout.cx()+(hotbar?(destination-4)*20:0);
            float ground=layout.h-(hotbar?11:-12);
            // Return along the filament before the sheet catches the air and falls into its slot.
            float slip=1-ease(t/.32f);
            float k=smooth((t-.12f)/.88f);
            float px=mix(wire.atX(split*slip),goal,k);
            float py=mix(wire.atY(split*slip),ground,k)-sin(k*3.14159f)*28;
            float tail=unit(t-.085f),q=1-ease(tail/.32f),j=smooth((tail-.12f)/.88f);
            float tx=mix(wire.atX(split*q),goal,j);
            float ty=mix(wire.atY(split*q),ground,j)-sin(j*3.14159f)*28;
            c.fade(tx,ty,px,py,.9f,SILVER,0,.89f*(1-t));
            if (t>.72f && !gathered) {
                gathered=true;
                var player=Minecraft.getInstance().player;
                if (player!=null) player.playSound(SoundEvents.BOOK_PAGE_TURN,.18f,1.53f);
            }
            float r=(.33f+.78f*ease(t/.4f))*(1-.13f*k);
            float a=unit((1-t)*6);
            c.glow(px,py,13*r,rgb,.46f*a);
            if (!reward.isEmpty() && t<.44f && !AnomalyHud.reduced()) {
                float unfold=ease(t/.31f);
                var sheet=new PaperArt.Sheet(px,py,.235f*r,-.44f*(1-unfold),1);
                PaperArt.sheet(c,sheet,1-unfold,1-smooth((t-.33f)/.11f));
            }
            if (!reward.isEmpty() && (t>=.32f || AnomalyHud.reduced())) c.receipt(reward,px,py,r);
            else c.glint(px,py,5*r,rgb,a);
            if (hotbar && t>.76f) {
                float pulse=(t-.76f)/.24f;
                c.glow(goal,layout.h-11,13+6*pulse,WARM,.56f*(1-pulse));
                c.fade(goal-9,layout.h-20,goal,layout.h-20,.75f,WARM,0,1-pulse);
                c.fade(goal,layout.h-20,goal+9,layout.h-20,.75f,WARM,1-pulse,0);
            }
            return true;
        }
    }
}

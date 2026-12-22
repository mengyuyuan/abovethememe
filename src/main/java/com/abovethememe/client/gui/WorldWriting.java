package com.abovethememe.client.gui;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.BrushTraces.Mark;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** A record is put back into the scene at the time of reading. No invisible entities or chunk tickets. */
public final class WorldWriting {
    private WorldWriting() {}
    private record Line(Mark mark,String sentence,long born,InkGround.Site site) {}
    private record View(Line line,float x,float y,float base,float depth,float score,Vec3 at) {}
    private record Bounds(float x,float y,float w,float h) {
        boolean touches(Bounds b) { return Math.abs(b.x-x)<w+b.w+6 && Math.abs(b.y-y)<h+b.h+7; }
    }
    private static List<Line> lines=List.of();
    private static String dimension="";
    private static Line focus,returning;
    private static long aimed,opened,erased;
    private static int worldId;
    private static boolean erasing;
    private static String revision="";

    public static void accept(BrushTraces update) {
        var mc=Minecraft.getInstance();
        long now=clock();
        boolean same=valid(mc) && update.dimension().equals(dimension);
        worldId=System.identityHashCode(mc.level);
        dimension=update.dimension();
        List<Line> incoming=new ArrayList<>();
        for(var m:update.marks()) {
            Line keep=null;
            if(same) for(var prev:lines) if(prev.mark.equals(m)) { keep=prev; break; }
            incoming.add(keep==null?new Line(m,TraceStory.tell(m),now,InkGround.locate(m)):keep);
        }
        if(!same || !incoming.contains(focus)) focus=null;
        if(!same) returning=null;
        lines=List.copyOf(incoming);
    }

    private static boolean valid(Minecraft mc) {
        return mc.level!=null && mc.player!=null && worldId==System.identityHashCode(mc.level)
                && dimension.equals(mc.level.dimension().location().toString()) && BrushTraces.held(mc.player);
    }

    public static boolean act(boolean erase) {
        var mc=Minecraft.getInstance();
        if(mc.screen!=null || mc.player==null || mc.level==null || !BrushTraces.held(mc.player)) return false;
        Mark m=valid(mc) && focus!=null && clock()-aimed<=300 && !mc.options.hideGui ? focus.mark:null;
        if(erase) {
            if(m==null || m.entry().locked()) return false;
            ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG,m.id(),"",""));
        } else mc.setScreen(new TraceEditor(null,SceneFocus.scan(m)));
        focus=null;
        return true;
    }

    public static void answer(com.abovethememe.core.authorbrush.InkReply reply) {
        if (InkMoment.receive(reply)) return;
        if (com.abovethememe.core.authorbrush.SuspendedInk.receive(Minecraft.getInstance().level,reply)) return;
        if (Minecraft.getInstance().screen instanceof TraceEditor editor) editor.answer(reply);
    }

    static Mark mark(int id) {
        if (valid(Minecraft.getInstance())) for (Line line:lines) if (line.mark.id()==id) return line.mark;
        return null;
    }

    static void absorb(AuthorInk receipt,String correction) {
        for(var line:lines) if(line.mark.id()==receipt.count()) {
            returning=line;
            revision=correction;
            erasing=receipt.kind()==AuthorInk.Kind.REDACT;
            erased=clock();
            if(focus==line) focus=null;
            return;
        }
    }

    static boolean current(Mark mark) {
        return valid(Minecraft.getInstance()) && lines.stream().anyMatch(line->line.mark.equals(mark));
    }

    static String sentence(int id) {
        if(!valid(Minecraft.getInstance())) return null;
        for(var line:lines) if(line.mark.id()==id) return line.sentence;
        return null;
    }

    private static View project(Line line,int w,int h,long now) {
        var level=Minecraft.getInstance().level;
        var actor=line.mark.body()<0 || level==null ? null : level.getEntity(line.mark.body());
        Vec3 at=line.site.at();
        boolean onBody=actor!=null && actor.isAlive() && !actor.isInvisibleTo(Minecraft.getInstance().player)
                && actor.blockPosition().distSqr(line.mark.pos())<=64;
        if(onBody) at=actor.getPosition(ThreadMesh.partial()).add(0,actor.getBbHeight()*.57,0);
        else if(line.site.water() && !AnomalyHud.reduced()) at=at.add(0,.025*sin(now%600000*.0028f+line.mark.id()),0);
        var base=ThreadMesh.project(at,w,h);
        // TNT can remove the block under the crosshair. Keep the original focus column and
        // extend it down to the new floor so aiming at the crater rim also selects the sentence.
        var event=onBody?base:ThreadMesh.project(Vec3.atCenterOf(line.mark.pos()),w,h);
        if(base==null || base.z<.55f || base.z>BrushTraces.RANGE+1) return null;
        float x=base.x;
        float offset=clamp(h*.51f/base.z,10,h*.18f);
        float root=event==null || event.z<.55f ? base.y : Math.min(base.y,event.y);
        float y=root-offset+(AnomalyHud.reduced()?0:.55f*sin((now%600000)*.0012f+line.mark.id()*.81f));
        if(x<11 || x>w-11 || y<10 || y>h-18) return null;
        float dy=clamp(h*.5f,y-5,Math.max(base.y,event==null?base.y:event.y)+6)-h*.5f;
        float dx=Math.max(0,Math.abs(x-w*.5f)-14);
        float score=(float)Math.hypot(dx,dy);
        return new View(line,x,y,base.y,base.z,score,at);
    }

    /** Pull the actual visible words into the opening spine, never make up a nearby event. */
    static void gather(ThreadCanvas c,int w,int h,float spine,float middle,long elapsed) {
        if(elapsed<0 || elapsed>595 || lines.isEmpty() || AnomalyHud.reduced() || !valid(Minecraft.getInstance())) return;
        int n=0;
        for(var line:lines) {
            var v=project(line,w,h,clock());
            if(v==null) continue;
            int i=0,glyph=0;
            while(i<line.sentence.length() && glyph<6) {
                int code=line.sentence.codePointAt(i);
                i+=Character.charCount(code);
                if(Character.isWhitespace(code)) continue;
                float u=smooth((elapsed-glyph*22f-n*50f)/365f);
                float q=sin(u*3.1415927f);
                float x=mix(v.x+(glyph-2.5f)*7,spine,u)+q*12*sin(line.mark.id()+glyph*.44f);
                float y=mix(v.y,middle+n*9-18,u)-q*(14+glyph*1.57f);
                c.text(new String(Character.toChars(code)),x,y,GOLDLIGHT,.74f*(1-u),.80f-.30f*u);
                glyph++;
            }
            if(++n>=3) break;
        }
    }

    static void draw(GuiGraphics g,int w,int h) {
        var mc=Minecraft.getInstance();
        com.abovethememe.client.InkPortrait.remember(mc);
        if(!valid(mc)) { focus=null; return; }
        long now=clock();
        var c=new ThreadCanvas(g,mc.font,now%600000);
        var moment=InkMoment.sight(mc);
        if (moment!=null) InkMoment.draw(c,moment,w,h);
        var views=new ArrayList<View>();
        for(Line line:lines) {
            if(returning!=null && line.mark.id()==returning.mark.id() && now-erased<810) continue;
            var p=project(line,w,h,now);
            if(p!=null) views.add(p);
        }
        // Stable ordering for stacked events. In particular, an explosion takes priority over its incidental hits.
        views.sort(Comparator.comparingDouble(p->p.score + p.depth*.32 + rank(p.line.mark)*4
                -(p.line==focus?2:0)));
        var occupied=new ArrayList<Bounds>(6);
        Line chosen=null;
        for(var v:views) {
            if(occupied.size()>=(AnomalyHud.full()?6:3)) break;
            boolean inspect=mc.crosshairPickEntity!=null && rank(v.line.mark)>=2;
            boolean selected=moment==null && chosen==null && v.score<9 && !v.line.mark.entry().locked()
                    && (!inspect || Math.abs(v.y-h*.5f)<9);
            if (!selected && (moment!=null || chosen!=null || !occupied.isEmpty() || v.score>53)) {
                if (v.depth<28 && occupied.size()<6) {
                    var bead=new Bounds(v.x,v.base,8,8);
                    if (occupied.stream().noneMatch(bead::touches)) {
                        occupied.add(bead);
                        c.glint(v.x,v.base,1.45f,FAINT,.38f);
                    }
                }
                continue;
            }
            if(rank(v.line.mark)>=2 && v.depth>19 && !selected) continue;
            // Keep the brush controls and the vanilla hotbar legible while panning.
            if(!selected && (v.y>h-35 || v.y<46 && v.x<203)) continue;
            float f=clamp(1.07f-v.depth*.013f,.72f,1.04f);
            float scale=selected?1:f*.92f;
            float pad=selected?18:7;
            int limit=(int)(Math.min(w*.50f,selected?230:159)/scale);
            String sentence=v.line.sentence;
            String first=c.font.plainSubstrByWidth(sentence,limit);
            String second=first.length()==sentence.length()?"":c.fit(sentence.substring(first.length()),limit);
            float width=Math.max(c.font.width(first),c.font.width(second))*scale*.5f;
            float x=clamp(v.x,width+7,w-width-7),y=v.y;
            if(selected) y=clamp(Math.min(v.y,h*.5f-28),25,h-45);
            var bounds=new Bounds(x,y,width,second.isEmpty()?pad:pad+7);
            boolean blocked=false;
            for(var prior:occupied) if(bounds.touches(prior)) { blocked=true; break; }
            if(blocked) continue;
            occupied.add(bounds);
            if(selected) {
                chosen=v.line;
                if(chosen!=focus) opened=now;
            }
            float a=ease((now-v.line.born)/600f)*(selected?1:clamp(1-v.depth/54,.35f,.86f));
            float stem=selected?1:.5f;
            InkGround.mark(c,v.line.mark,v.line.site,v.at,v.x,v.base,w,h,v.depth,a,(now-v.line.born)*.001f);
            if(Math.abs(v.base-y)<h*.56f) {
                trace(c,v.x,v.base,x,y+7,6,1,selected?GOLDLIGHT:PALE,.43f*stem*a);
                c.glint(v.x,v.base,selected?3:1.7f,PALE,a*.78f);
            }
            veil(c,x,y,width*1.52f+32,second.isEmpty()?21:31,INK,a*.76f);
            int ink=selected?PALE:switch(v.line.mark.entry().categoryName()) {
                case "EXPLOSION" -> 0xf3d4b1;
                case "DEATH" -> now-v.line.born<1900 ? 0xf2c9bc : 0xe0caca;
                default -> WORD;
            };
            c.text(first,x-c.font.width(first)*scale*.5f,y-(second.isEmpty()?4:10)*scale,ink,a,scale);
            if(!second.isEmpty()) c.text(second,x-c.font.width(second)*scale*.5f,y+scale,ink,a,scale);
            if(selected) {
                float t=ease((now-opened)/240f);
                int bottom=second.isEmpty()?8:13;
                brush(c,x-width,y+bottom,x-width+2*width*t,y+bottom-1,1.1f,GOLDLIGHT,.84f*t);
                String key=ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
                String help=v.line.mark.entry().timestamp()+"   "+key+" 改写    Shift+"+key+" 涂掉";
                if(!AnomalyHud.full() && now-opened>3800) continue;
                veil(c,x,y+bottom+8,102,13,INK,.65f*t);
                c.center(c.fit(help,w-16),clamp(x,74,w-74),y+bottom+9,GOLDLIGHT,t);
            }
        }
        focus=chosen;
        if(chosen!=null) aimed=now;
        if(returning!=null) {
            float t=unit((now-erased)/930f);
            var v=project(returning,w,h,now);
            if(t>=1 || v==null) returning=null;
            else {
                int limit=(int)Math.min(w*.5f,230);
                String first=c.font.plainSubstrByWidth(returning.sentence,limit);
                String rest=c.fit(returning.sentence.substring(first.length()),limit);
                float y=clamp(Math.min(v.y,h*.5f-28),25,h-45);
                var player=mc.player;
                int side=(player.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT)
                        == (player.getMainHandItem().getItem() instanceof com.abovethememe.item.AuthorBrushItem)?1:-1;
                float penX=w*(.5f+side*.233f),penY=h*.735f;
                dissolve(c,v,first,w,y-(rest.isEmpty()?0:6),t,penX,penY);
                if(!rest.isEmpty()) dissolve(c,v,rest,w,y+5,t,penX,penY);
                float u=smooth((t-.37f)/.59f);
                if(!erasing && !revision.isBlank()) {
                    String word=c.fit(revision,112);
                    float light=sin(3.14159f*u);
                    float px=mix(penX,v.x,u),py=mix(penY,v.base,u)-light*42;
                    trace(c,penX,penY,v.x,v.base,-42,u,GOLDLIGHT,.6f*light);
                    c.center(word,px,py,GOLDLIGHT,light);
                    c.glow(px,py,12,GOLDLIGHT,.52f*light);
                }
                c.glow(erasing?penX:v.x,erasing?penY:v.base,23,erasing?GOLDLIGHT:JADE,sin(t*3.14f)*.66f);
            }
        }
        c.submit();
    }

    private static void dissolve(ThreadCanvas c,View v,String text,int width,float y,float t,float penX,float penY) {
        float len=c.font.width(text),cursor=clamp(v.x-len*.5f,7,width-len-7);
        if(t<.65f) {
            float tip=cursor+len*ease(t/.32f),a=1-smooth((t-.31f)/.34f);
            brush(c,cursor-2,y+1,tip,y-1,3.25f,INK,a);
            brush(c,cursor-1,y+1,tip,y-2,.8f,GOLDLIGHT,a);
            c.glint(tip,y-2,3.3f,GOLDLIGHT,a);
        }
        for(int i=0;i<text.length();) {
            float k=smooth((t-.28f*i/text.length()-.1f)*(erasing?1.66f:2.45f));
            String letter=text.substring(i,i+Character.charCount(text.codePointAt(i)));
            float x=mix(cursor,penX,k);
            float yy=mix(y-5,penY,k)-sin(k*3.14f)*(13+8*sin(i*1.4f));
            c.text(letter,x,yy,GOLDLIGHT,1-k,1-k*.52f);
            cursor+=c.font.width(letter);
            i+=letter.length();
        }
    }

    private static int rank(Mark m) {
        return switch(m.entry().categoryName()) {
            case "EXPLOSION","DEATH" -> 0;
            case "DAMAGE","ITEM","ANOMALY" -> 1;
            default -> 2;
        };
    }
}

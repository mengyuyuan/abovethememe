package com.abovethememe.client.gui;

import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import com.abovethememe.core.authorbrush.AuthorInk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Short, text-free pen strokes on the actual changed cells. No particles or helper entities. */
final class InkWitness {
    private InkWitness() {}
    private record Stroke(int level, long start, AuthorInk ink, Vec3 from) {}
    private static final ArrayDeque<Stroke> active=new ArrayDeque<>();

    static void accept(AuthorInk ink) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || ink.path()==null) return;
        Vec3 start=null;
        if (ink.path()==AuthorInk.Path.BELL) start=Vec3.atCenterOf(ink.sites().get(0));
        else if (ink.path()==AuthorInk.Path.TURN && mc.level.getEntity(ink.target()) instanceof net.minecraft.world.entity.player.Player p)
            start=AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc,p.getUUID(),1);
        if (active.size()>=6) active.removeFirst();
        active.addLast(new Stroke(System.identityHashCode(mc.level),clock(),ink,start));
    }

    private static boolean visible(Minecraft mc,Vec3 point) {
        var eye=mc.gameRenderer.getMainCamera().getPosition();
        var result=mc.level.clip(new ClipContext(eye,point,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
        return result.getType()==HitResult.Type.MISS || result.getLocation().distanceToSqr(point)<.8;
    }

    static void draw(GuiGraphics g,int w,int h) {
        if (active.isEmpty()) return;
        var mc=Minecraft.getInstance();
        int level=System.identityHashCode(mc.level);
        long now=clock();
        active.removeIf(s->s.level!=level || now-s.start>1000);
        if (active.isEmpty() || mc.level==null || mc.player==null) return;
        boolean quiet=AnomalyHud.reduced();
        var c=new ThreadCanvas(g,mc.font,now-active.getFirst().start,false);
        for (var stroke:active) {
            var ink=stroke.ink;
            float t=unit((now-stroke.start)/940f);
            var path=ink.path();
            boolean wall=path==AuthorInk.Path.WALL, rise=path==AuthorInk.Path.RISE;
            int first=path==AuthorInk.Path.BELL?1:0;
            for (int i=first;i<ink.sites().size();i++) {
                float f=unit(t*1.22f-(wall?i*.011f:0));
                if (f<=0 || f>=1) continue;
                var site=ink.sites().get(i);
                var point=rise?Vec3.atBottomCenterOf(site).add(0,.12+1.62*smooth(f),0):Vec3.atCenterOf(site);
                var at=ThreadMesh.project(point,w,h);
                if (at==null || at.z<.45 || at.x< -64 || at.x>w+64 || at.y< -64 || at.y>h+64 || !visible(mc,point)) continue;
                float alpha=sin(f*3.14159f);
                float radius=clamp(.32f*h/at.z,3,50);
                if (quiet) {
                    c.fade(at.x-radius*.23f,at.y,at.x+radius*.23f,at.y,1,JADE,alpha,alpha);
                } else if (wall) {
                    // Each restored block closes from its two exposed corners.
                    for (int side=-1;side<=1;side+=2) {
                        double u=.5*(1-ease(f));
                        var corner=point.add(side*u,u,side*u);
                        line(c,w,h,corner,corner.add(-side*.47*alpha,0,0),JADE,alpha);
                        line(c,w,h,corner,corner.add(0,-.57*alpha,0),GOLDLIGHT,alpha);
                        line(c,w,h,corner,corner.add(0,0,-side*.47*alpha),JADE,alpha);
                    }
                } else if (rise) {
                    // A lifting stroke follows the feet, apron and head of the returned villager.
                    float r=radius*(.38f+.58f*alpha);
                    for (int side=-1;side<=1;side+=2) {
                        c.fade(at.x-side*r,at.y+.12f*r,at.x,at.y,1.4f,JADE,0,alpha);
                        c.fade(at.x-side*.46f*r,at.y+.44f*r,at.x,at.y,.8f,GOLDLIGHT,0,alpha);
                    }
                    c.glow(at.x,at.y,r,JADE,.38f*alpha);
                } else {
                    if (stroke.from!=null && visible(mc,stroke.from)) trail(c,w,h,stroke.from,point,f,alpha);
                    if (f>.48f) {
                        float contact=unit((f-.48f)*2);
                        ring(c,at.x,at.y,3+radius*ease(contact),contact,1.2f,GOLDLIGHT,alpha);
                    }
                }
            }
        }
        c.submit();
    }

    private static void line(ThreadCanvas c,int w,int h,Vec3 a,Vec3 b,int color,float alpha) {
        var start=ThreadMesh.project(a,w,h);
        var end=ThreadMesh.project(b,w,h);
        if (start==null || end==null || start.z<.4 || end.z<.4) return;
        c.fade(start.x,start.y,end.x,end.y,2.1f,BLACK,alpha*.37f,0);
        c.fade(start.x,start.y,end.x,end.y,1.05f,color,alpha,alpha*.16f);
    }

    private static void trail(ThreadCanvas c,int w,int h,Vec3 from,Vec3 to,float f,float alpha) {
        float head=unit(f*1.72f);
        double lift=Math.min(1.15,from.distanceTo(to)*.14);
        Vec3 prior=null;
        for (int j=0;j<=16;j++) {
            float u=j/16f, k=unit(head-(1-u)*.56f);
            Vec3 tip=from.lerp(to,k).add(0,lift*sin(k*3.14159f),0);
            if (prior!=null && k>0) line(c,w,h,tip,prior,j<12?JADE:GOLDLIGHT,alpha*u);
            prior=tip;
        }
        var p=ThreadMesh.project(prior,w,h);
        if (p!=null && p.z>.45) c.glow(p.x,p.y,12,GOLDLIGHT,.8f*alpha);
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.AuthorInk.Kind;
import com.abovethememe.item.AuthorBrushItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** The server supplies the successful action. Project a brief trail onto the moving subject locally. */
public final class InkEcho {
    private static AuthorInk stroke;
    private static long born;
    private static int writer, dimension;
    private InkEcho() {}

    public static void accept(AuthorInk receipt) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null) return;
        if (receipt.path()!=null) { InkWitness.accept(receipt); return; }
        String revision=mc.screen instanceof TraceEditor active ? active.revision(receipt) : "";
        if(mc.screen instanceof AuthorManuscriptScreen manuscript) manuscript.confirmStroke(receipt);
        if(receipt.kind()==Kind.ITEM && mc.screen instanceof AuthorItemAnnotationScreen editor) editor.received();
        if (receipt.kind()==Kind.REDACT || receipt.kind()==Kind.EDIT) WorldWriting.absorb(receipt,revision);
        if (receipt.kind()==Kind.FAILED) return;
        stroke=receipt;
        born=clock();
        writer=mc.player.getId();
        dimension=System.identityHashCode(mc.level);
    }

    private static boolean playing() {
        if(stroke==null) return false;
        var mc=Minecraft.getInstance();
        if(clock()-born>=1450 || mc.player==null || mc.player.getId()!=writer
                || dimension!=System.identityHashCode(mc.level)) stroke=null;
        return stroke!=null;
    }

    private static String mark() {
        return switch(stroke.kind()) {
            case STUDY,CAPTURE -> "录";
            case REPLAY -> "摹";
            case UNDO -> "撤";
            case ERASE, REDACT -> "消";
            case ZONE -> "界";
            default -> "批";
        };
    }

    static String impress(ThreadCanvas c,InkLayout book,long opened) {
        if(!playing() || born<opened || stroke.kind()==Kind.REDACT || stroke.kind()==Kind.EDIT) return "";
        float t=unit((clock()-born)/1450f),a=1-smooth((t-.79f)/.21f);
        float x=book.mid(),y=book.bottom()+19;
        String result=switch(stroke.kind()) {
            case EDIT -> "新的一行已写回现实";
            case REDACT -> "旧事已抹去";
            case FAILED -> "";
            case SUBJECT -> "新的一行已写回现实";
            case BLOCK -> "方块已落印";
            case CAPTURE -> "已收为人物手稿";
            case ERASE -> "批注已抹去";
            case UNDO -> "底稿已复原   方块 "+stroke.count()+"   生灵 "+stroke.revived();
            case ITEM -> "朱批已落印";
            case ZONE -> "天地已改写";
            case STUDY -> "摹本已入卷";
            case REPLAY -> "复写已落笔";
        };
        if(book.gap()>0) {
            y=book.body()+16*ease(t*5);
            ring(c,x,y,9+ease(t*3)*16,unit(5*t),1.7f,GOLDLIGHT,a*(1-t));
            seal(c,x,y,mark(),RED,a);
        }
        return result;
    }

    static void draw(GuiGraphics g,int w,int h) {
        if(!playing() || stroke.kind()==Kind.REDACT || stroke.kind()==Kind.EDIT) return;
        var mc=Minecraft.getInstance();
        long elapsed=clock()-born;
        var c=new ThreadCanvas(g,mc.font,elapsed,false);
        float t=unit(elapsed/1450f), a=(1-smooth((t-.63f)/.37f));
        var player=mc.player;
        boolean brushRight=(player.getMainArm()==HumanoidArm.RIGHT)
                ==(player.getMainHandItem().getItem() instanceof AuthorBrushItem);
        int side=brushRight?1:-1;
        float penX=w*(.50f+side*.233f),penY=h*.735f;
        float x=w*.5f,y=h*.49f;
        Kind kind=stroke.kind();
        if(kind==Kind.UNDO) {
            for(var p:stroke.sites()) {
                var pt=ThreadMesh.project(Vec3.atCenterOf(p),w,h);
                if(pt==null || pt.x<0 || pt.y<0 || pt.x>w || pt.y>h) continue;
                float radius=clamp(.36f*h/pt.z,4,48);
                float f=unit(t*1.45f-(p.asLong()&7)*.037f);
                float px=pt.x,py=pt.y-(1-ease(f))*radius*.67f;
                float r=radius*(1.2f-smooth(f)*.85f);
                for(int i=-1;i<=1;i+=2) {
                    c.fade(px,py-r*.54f,px+i*r,py,1.1f,GOLDLIGHT,a*.86f,a*.46f);
                    c.fade(px+i*r,py,px,py+r*.54f,.8f,PALE,a*.46f,a*.86f);
                    c.fade(px+i*r,py,px+i*r,py+r*1.1f,1,PALE,a*.7f,0);
                }
                dust(c,px,py,r*.6f,1-f,a);
            }
            ring(c,x,y,ease(t)*32+7,1-t,1.8f,PALE,a);
        } else if(kind==Kind.ZONE) {
            for(int i=0;i<3;i++)
                ring(c,x,y,h*(.07f+.5f*ease(t))*(1-i*.066f),unit(t*4),2-i*.6f,GOLDLIGHT,.77f*a);
        } else {
            var entity=stroke.target()>0?mc.level.getEntity(stroke.target()):null;
            Vec3 anchor=entity!=null && entity!=player
                    ? entity.position().add(0,entity.getBbHeight()*.58,0)
                    : stroke.sites().isEmpty()?null:Vec3.atCenterOf(stroke.sites().get(0));
            if(anchor!=null) {
                var p=ThreadMesh.project(anchor,w,h);
                if(p!=null) { x=clamp(p.x,10,w-10); y=clamp(p.y,14,h-14); }
            }
            if(kind==Kind.ITEM && entity==null) { x=w-penX; y=h*.73f; }
            boolean inward=kind==Kind.STUDY || kind==Kind.CAPTURE || kind==Kind.ERASE;
            float end=unit(t*1.43f);
            float lastX=0,lastY=0;
            for(int i=0;i<=36;i++) {
                float v=i/36f,u=smooth(clamp(end-.49f*(1-v),0,1));
                float k=inward?1-u:u;
                float px=mix(penX,x,k)+sin(k*6.28f)*12*side;
                float py=mix(penY,y,k)-h*.185f*sin(k*3.141593f);
                if(i>0) {
                    c.fade(lastX,lastY,px,py,4*v+.5f,BLACK,.72f*v*a,.83f*v*a);
                    c.fade(lastX,lastY-1,px,py-1,.4f+v,GOLDLIGHT,.5f*v*a,v*a);
                    if(i%5==0) dot(c,px+sin(i*7+t*6)*5,py+cos(i*3+t*8)*6,1.6f*v,RED,v*a);
                }
                lastX=px;lastY=py;
            }
            c.glow(lastX,lastY,13,GOLDLIGHT,a*.57f);
            dot(c,lastX,lastY,1.8f,PALE,a);
            float fx=inward?penX:x,fy=inward?penY:y;
            float impact=unit((t-.43f)*4);
            if(impact>0) {
                ring(c,fx,fy,8+ease(impact)*17,impact,1.6f,GOLDLIGHT,a);
                seal(c,fx,fy-10,mark(),RED,a*impact);
                dust(c,fx,fy,25,impact,a);
            }
        }
        c.submit();
    }

    private static void dust(ThreadCanvas c,float x,float y,float radius,float u,float a) {
        for(int i=0;i<8;i++) {
            float angle=i*2.4f,length=radius*(.4f+(i%4)*.2f)*ease(u);
            c.splinter(x+cos(angle)*length,y+sin(angle)*length,angle,1.3f+u*2,.69f,u+i,
                    (i&1)==0?PALE:GOLDLIGHT,a*.83f);
        }
    }
}

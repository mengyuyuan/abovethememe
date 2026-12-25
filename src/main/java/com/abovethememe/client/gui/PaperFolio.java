package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.PaperContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** First-person vellum anchored in hand space. Text uses the same Minecraft glyphs as the HUD. */
public final class PaperFolio {
    private PaperFolio() {}
    // Vanilla's hand projection is 70 degrees, independently of the camera's world FOV.
    private static final float SPAN=1.400415f;
    private static final float WIDTH=.226f, HEIGHT=WIDTH*656/512;
    private static final int COLS=8, ROWS=6;
    private static final Vector3f palm=new Vector3f();
    private static final Vector3f vertexPos=new Vector3f();
    private static final Matrix4f toHand=new Matrix4f();
    private static float eyeX,eyeY;
    private static long seen,released,checked;
    private static java.lang.ref.WeakReference<ItemStack> selected=new java.lang.ref.WeakReference<>(null);
    private static PaperContent content;

    static void clear() {
        seen=checked=released=0;
        selected.clear();
        content=null;
    }

    static void release(long now) {
        if (content!=null && now-seen<300) released=now;
    }

    public static boolean releasing() {
        return released!=0 && clock()-released<290;
    }

    static float originX(int w,int h,int side) {
        return w*.5f+h*(seen==0 ? side*.34f : eyeX);
    }

    static float originY(int h) {
        return h*(seen==0 ? .58f : .5f-eyeY);
    }

    public static void draw(PoseStack poses,MultiBufferSource buffers,HumanoidArm arm,float swing,boolean held) {
        if (!held && !releasing()) return;
        var mc=Minecraft.getInstance();
        var player=mc.player;
        if (player==null || arm!=player.getMainArm() || mc.options.hideGui || mc.screen!=null) return;
        long now=clock();
        long elapsed=released==0 ? 1000 : now-released;
        boolean fold=elapsed<290;
        ItemStack stack=player.getMainHandItem();
        if (!fold) {
            if (!held || elapsed<510) return;
            if (selected.get()!=stack || now-checked>=200) {
                if (selected.get()!=stack) selected=new java.lang.ref.WeakReference<>(stack);
                checked=now;
                content=PaperContent.read(stack);
            }
        }
        if (content==null || !PaperTitle.prepare(content)) return;
        int side=arm==HumanoidArm.RIGHT ? 1 : -1;
        poses.last().pose().transformPosition(-.5f*side,.75f,-.125f,palm);
        // Since 1.21 the arm stack contains the inverse camera rotation. Project the grip
        // in view space and put the finished mesh back into the same space as the sleeve.
        Matrix4f view=ThreadMesh.handView();
        view.transformPosition(palm);
        view.invert(toHand);
        if (!palm.isFinite() || !toHand.isFinite() || palm.z>-.1f) return;
        float t=(now%600000)*.001f;
        float strike=sin((float)Math.sqrt(Math.max(0,swing))*(float)Math.PI);
        float roll=side*(.11f+.015f*sin(1.68f*t)-.49f*strike);
        float range=-palm.z*SPAN;
        float scale=clamp(1.075f/-palm.z,.8f,1.13f);
        float c=cos(roll), s=sin(roll);
        // Pivot around the same bottom corner through the whole swing, including on the left arm.
        float dx=side*WIDTH*.38f, dy=HEIGHT*.451f;
        float x=palm.x/range+scale*(dx*c-dy*s);
        float y=palm.y/range+scale*(dx*s+dy*c);
        float depth=Math.max(.15f,-palm.z+.105f);
        float a=fold ? 1-smooth((elapsed-185)/105f) : smooth((elapsed-510)/170f);
        if (a<.01f) return;
        float shut=fold ? smooth(elapsed/290f) : 0;
        if (!fold || seen==0) {
            eyeX=x-scale*side*WIDTH*.456f*c;
            eyeY=y-scale*side*WIDTH*.456f*s;
        }
        seen=now;
        float cx=mix(x,eyeX,shut);
        float cy=mix(y,eyeY,shut);
        var mesh=new Page(buffers.getBuffer(RenderType.entityTranslucentEmissive(PaperTitle.ID)),
                cx,cy,depth,c,s,roll,scale,t,side,a,shut);
        mesh.draw(buffers);
    }

    private record Page(VertexConsumer out,float cx,float cy,float depth,float cos,float sin,float roll,float scale,
                        float time,int side,float opacity,float shut) {
        private void draw(MultiBufferSource buffers) {
            for (int j=0;j<ROWS;j++) for(int i=0;i<COLS;i++) {
                corner(i,j+1);
                corner(i+1,j+1);
                corner(i+1,j);
                corner(i,j);
            }
            float fade=opacity*(1-smooth(shut*2.1f));
            if (fade<.02f) return;
            // Name and highlights float clear of the rim and stay legible on either arm.
            float drift=.004f*ThreadCanvas.sin(time*2.45f);
            float h=PaperTitle.nameHeight();
            float offset=HEIGHT*.5f+.011f+h*.5f+drift;
            if (cy+scale*(offset+h*.5f)>.48f) offset=-offset;
            var window=Minecraft.getInstance().getWindow();
            float limit=.5f*window.getWidth()/Math.max(1,window.getHeight())-.014f;
            float margin=limit-Math.abs(cx-offset*sin*scale);
            float shift=Math.max(0,PaperTitle.nameWidth()*.5f-margin/scale);
            // A moving catch of light traces the printed outer ring.
            float phi=time*1.24f;
            layer(.053f*ThreadCanvas.cos(phi),.024f+.053f*ThreadCanvas.sin(phi),
                    .021f,.021f,0,657,108,108,0xFFF1BA,fade,.046f);
            for (int i=0;i<5;i++) {
                float phase=((time*.36f+i*.23f)%1);
                float x=(i%2==0 ? 1:-1)*(WIDTH*.5f+.008f+.008f*ThreadCanvas.sin(time*2+i));
                float y=HEIGHT*(phase-.48f);
                float pulse=ThreadCanvas.sin(phase*3.141593f);
                float radius=(.013f+.017f*pulse)*(i%2==0 ? 1 : .67f);
                layer(x,y,radius,radius,0,657,108,108,0xFFF1BB,fade*pulse,.012f);
            }
            // Finish the page before changing vertex buffers for the game font.
            letters(buffers,fade,-side*shift,offset);
        }

        private void letters(MultiBufferSource buffers,float fade,float shift,float offset) {
            int ink=PaperEtching.ink(content), dark=0x17283B;
            print(buffers,fade,"特性纸",226,76,171,52,dark);
            print(buffers,fade,content.category(),387,76,102,45,ink);
            print(buffers,fade,content.field(),105,457,100,46,ink);
            print(buffers,fade,content.value(),317,457,258,45,dark);
            print(buffers,fade,"来源",105,526,100,46,ink);
            print(buffers,fade,content.source().isEmpty()?"未记录":content.source(),317,526,258,45,dark);
            print(buffers,fade,PaperTitle.code(),213,588,306,26,dark);
            print(buffers,fade,"印",425,586,44,43,0xFFF9E2,-.12f);
            String[] lines=PaperTitle.heading();
            for (int i=0;i<lines.length;i++)
                text(buffers,fade,lines[i],shift,offset+.044f*((lines.length-1)*.5f-i),
                        PaperTitle.nameWidth(),.036f,0,0xFFF4D4,true);
        }

        private void print(MultiBufferSource buffers,float fade,String value,int u,int v,int w,int h,int rgb) {
            print(buffers,fade,value,u,v,w,h,rgb,0);
        }

        private void print(MultiBufferSource buffers,float fade,String value,int u,int v,int w,int h,int rgb,float angle) {
            float x=u/512f-.5f, y=.5f-v/656f;
            float bend=bend(x+.5f,.5f-y);
            float unit=WIDTH/(512*(1-arch(x,y,bend)));
            float sx=1-smooth((shut-.25f)/.75f), sy=1-smooth(shut*1.34f);
            text(buffers,fade,value,(u-256)*unit*sx,(328-v+(.34f*bend-.023f*x*x)*512/WIDTH)*unit*sy,
                    w*unit*sx,h*unit*sy,angle,rgb,false);
        }

        private void text(MultiBufferSource buffers,float fade,String value,float x,float y,
                          float w,float h,float angle,int rgb,boolean title) {
            int width=Minecraft.getInstance().font.width(value);
            if (width<=0) return;
            // Compensate for perspective at a constant depth just in front of the bowed surface.
            float d=depth*.9f;
            float size=Math.min(w/width,h/8f)*d*SPAN*scale;
            Matrix4f pose=new Matrix4f(toHand)
                    .translate((cx+(x*cos-y*sin)*scale)*d*SPAN,(cy+(x*sin+y*cos)*scale)*d*SPAN,-d)
                    .rotateZ(roll+angle).scale(size,-size,size);
            ThreadMesh.paperText(buffers,pose,value,-width*.5f,color(rgb,fade),title);
        }

        private float bend(float u,float v) {
            return (.75f-.5f*v)*.010f*ThreadCanvas.sin(time*2.25f+4.5f*u+v);
        }

        private float arch(float x,float y,float bend) {
            return .058f*x*x+bend+.038f*x*side-.07f*y;
        }

        private void corner(int i,int j) {
            float u=i/(float)COLS, v=j/(float)ROWS;
            float x=u-.5f, y=.5f-v;
            float bend=bend(u,v);
            float arch=arch(x,y,bend);
            float px=x*WIDTH*(1-smooth((shut-.25f)/.75f));
            float py=(y*HEIGHT+.34f*bend-.023f*x*x)*(1-smooth(shut*1.34f));
            float shade=.99f-arch*.72f+.041f*ThreadCanvas.sin(8*u+time*1.3f);
            int tint=Math.round(clamp(shade,.79f,1)*255);
            vertex(px,py,arch,u*511+.5f,v*655+.5f,tint*0x010101,opacity);
        }

        private void layer(float x,float y,float w,float h,int u,int v,int du,int dv,int rgb,float a,float dz) {
            vertex(x-w/2,y-h/2,dz,u,v+dv,rgb,a);
            vertex(x+w/2,y-h/2,dz,u+du,v+dv,rgb,a);
            vertex(x+w/2,y+h/2,dz,u+du,v,rgb,a);
            vertex(x-w/2,y+h/2,dz,u,v,rgb,a);
        }

        private void vertex(float x,float y,float z,float u,float v,int rgb,float a) {
            float d=depth*(1-z);
            float px=(cx*d+(x*cos-y*sin)*scale*depth)*SPAN;
            float py=(cy*d+(x*sin+y*cos)*scale*depth)*SPAN;
            toHand.transformPosition(px,py,-d,vertexPos);
            ThreadMesh.paperVertex(out,vertexPos.x,vertexPos.y,vertexPos.z,u/512f,v/768f,color(rgb,a));
        }
    }
}

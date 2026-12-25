package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.PaperContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Shared vellum, glyphs and starlight for the first-person arm and the player model. */
public final class PaperFolio {
    private PaperFolio() {}
    // Vanilla's hand projection is 70 degrees, independently of the camera's world FOV.
    private static final float SPAN=1.400415f;
    private static final float WIDTH=.211f, HEIGHT=WIDTH*656/512;
    private static final float TAU=(float)(Math.PI*2);
    private static final int COLS=8, ROWS=6;
    private static final Vector3f palm=new Vector3f();
    private static final Vector3f vertexPos=new Vector3f();
    private static final Matrix4f toHand=new Matrix4f();
    private static final Matrix4f letterPose=new Matrix4f();
    private static float eyeX,eyeY;
    private static long seen,released,checked,raised;
    private static java.lang.ref.WeakReference<ItemStack> selected=new java.lang.ref.WeakReference<>(null);
    private static PaperTitle heldTitle;

    static void clear() {
        seen=checked=released=0;
        selected.clear();
        heldTitle=null;
    }

    static void release(long now) {
        if (heldTitle!=null && now-seen<300) released=now;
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
                heldTitle=PaperTitle.prepare(heldTitle,PaperContent.read(stack));
            }
        }
        if (heldTitle==null) return;
        int side=arm==HumanoidArm.RIGHT ? 1 : -1;
        poses.last().pose().transformPosition(-.5f*side,.75f,-.125f,palm);
        // Since 1.21 the arm stack contains the inverse camera rotation. Project the grip
        // in view space and put the finished mesh back into the same space as the sleeve.
        Matrix4f view=ThreadMesh.handView();
        view.transformPosition(palm);
        view.invert(toHand);
        if (!palm.isFinite() || !toHand.isFinite() || palm.z>-.1f) return;
        if (seen==0 || now-seen>1000) raised=now;
        float t=(now-raised)*.001f;
        float breath=sin(t*1.92f);
        float strike=sin((float)Math.sqrt(Math.max(0,swing))*(float)Math.PI);
        float roll=side*(.093f+.038f*sin(1.57f*t)-.34f*strike);
        float range=-palm.z*SPAN;
        float scale=clamp(1.075f/-palm.z,.8f,1.13f);
        float c=cos(roll), s=sin(roll);
        // The base moves with the palm. Keep air beneath the entire curved lower edge.
        float dx=side*WIDTH*(.18f+.026f*sin(.87f*t)+.24f*strike);
        float dy=HEIGHT*.5f+.067f+.009f*breath;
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
        var mesh=new Page(buffers.getBuffer(RenderType.entityTranslucentEmissive(heldTitle.texture)),
                cx,cy,depth,c,s,roll,scale,t,side,a,shut,dx,dy,heldTitle,null,true);
        mesh.draw(buffers);
    }

    static void world(MultiBufferSource buffers,PaperTitle art,Matrix4f plane,float time,int side,
                      float alpha,float shut,float dx,float dy,boolean heading) {
        if (alpha<.01f) return;
        new Page(buffers.getBuffer(RenderType.entityTranslucentEmissive(art.texture)),
                0,0,1,1,0,0,1,time,side,alpha,shut,dx,dy,art,plane,heading).draw(buffers);
    }

    private record Page(VertexConsumer out,float cx,float cy,float depth,float cos,float sin,float roll,float scale,
                        float time,int side,float opacity,float shut,float dx,float dy,
                        PaperTitle art,Matrix4f plane,boolean showName) {
        private void draw(MultiBufferSource buffers) {
            for (int j=0;j<ROWS;j++) for(int i=0;i<COLS;i++) {
                corner(i,j+1);
                corner(i+1,j+1);
                corner(i+1,j);
                corner(i,j);
            }
            float fade=opacity*(1-smooth(shut*2.1f));
            if (fade<.02f) return;
            // One bright knot at the centre, a faint reflection over the hand.
            float pulse=ThreadCanvas.sin(time*1.92f);
            layer(0,.0095f,.086f+.008f*pulse,.092f,112,657,108,108,0xFFEAA7,fade*.66f,plane==null?.05f:.013f);
            star(0,.0095f,.078f+.009f*pulse,fade,plane==null?.075f:.018f);
            layer(-dx,-dy+.008f,.079f,.019f,112,657,108,108,0xFFE3A0,fade*.62f,.04f);
            for (int i=0;i<5;i++) {
                float u=(time*.49f+i*.20f)%1;
                float y=-dy+.006f+u*.059f;
                float x=-dx+.017f*ThreadCanvas.sin(i*12.3f+time*1.7f+u*3.2f);
                star(x,y,.013f,fade*ThreadCanvas.sin(u*TAU*.5f),.04f);
            }
            orbit(fade);
            // Complete the texture batch before submitting the vanilla font.
            letters(buffers,fade);
        }

        private void star(float x,float y,float size,float alpha,float z) {
            layer(x,y,size*.85f,size,0,657,108,108,0xFFF0B2,alpha,z);
        }

        // The near sweep bends in front of the page. Its two ends turn away behind the deckle.
        private float arcY(float a) {
            return .054f*ThreadCanvas.sin(a)-.066f*ThreadCanvas.cos(a)-.006f+
                    .008f*ThreadCanvas.sin(1.31f*time+a);
        }

        private void orbit(float fade) {
            int n=52;
            float span=plane==null ? 4.42f : TAU;
            for(int i=0;i<n;i++) {
                float a=span*(i/(float)n-.5f);
                float b=span*((i+1)/(float)n-.5f);
                orbitEdge(a,-1,fade);
                orbitEdge(b,-1,fade);
                orbitEdge(b,1,fade);
                orbitEdge(a,1,fade);
            }
            // A finer second thread leaves the writing at the turn of the orbit.
            for(int i=0;i<n;i++) {
                float a=span*(i/(float)n-.5f);
                float b=span*((i+1)/(float)n-.5f);
                traceEdge(a,-1,fade);
                traceEdge(b,-1,fade);
                traceEdge(b,1,fade);
                traceEdge(a,1,fade);
            }
            for (int i=0;i<8;i++) {
                float a=span*((time*.12f+i/8f)%1-.5f);
                float fadeIn=plane==null ? smooth((2.2f-Math.abs(a))*2.9f) : 1;
                float y=i%2==0?traceY(a):arcY(a)+.013f;
                float x=(i%2==0?.161f:.151f)*ThreadCanvas.sin(a);
                float size=i%2==0?.028f:.017f;
                if (plane==null) star(x*.84f,y*.84f,size*fadeIn,fade*fadeIn,.16f);
                else star(x,y,size,fade,.008f+(i%2==0?.13f:.11f)*ThreadCanvas.cos(a));
            }
        }

        private float traceY(float a) {
            return arcY(a)-.009f-.022f*ThreadCanvas.sin(2*a+.83f*time);
        }

        private void traceEdge(float a,int edge,float fade) {
            float x=.161f*ThreadCanvas.sin(a), y=traceY(a)+edge*.009f;
            if (plane!=null) {
                vertex(x,y,.13f*ThreadCanvas.cos(a),310,711-52*edge,0xC6F8FF,fade*.88f);
                return;
            }
            float z=.057f+.096f*ThreadCanvas.cos(a);
            float alpha=smooth((2.21f-Math.abs(a))*3.8f);
            vertex(x*(1-z),y*(1-z),z,310,711-52*edge,0xC6F8FF,fade*alpha*.88f);
        }

        private void orbitEdge(float a,int edge,float fade) {
            float rear=ThreadCanvas.cos(a);
            float x=.151f*ThreadCanvas.sin(a);
            float y=arcY(a)+edge*(.014f+.008f*rear);
            if (plane!=null) {
                vertex(x,y,.11f*rear,250,711-52*edge,0xFFFFFF,fade*.97f);
                return;
            }
            float z=.034f+.102f*rear;
            float alpha=smooth((2.21f-Math.abs(a))*3.8f);
            vertex(x*(1-z),y*(1-z),z,250,711-52*edge,0xFFFFFF,fade*alpha*.97f);
        }

        private void letters(MultiBufferSource buffers,float fade) {
            int ink=art.ink;
            // Short lines of fixed writing, the orbiting ring and the free strand share the same alphabet.
            for(int i=0;i<4;i++) {
                boolean top=i<2;
                float y=top ? .101f-(i%2)*.013f : -.112f+(i%2)*.013f;
                float x=side*.002f*ThreadCanvas.sin(i*2.3f+time);
                float w=(i==0||i==3) ? .125f : .151f;
                text(buffers,art.verse(i),x,y*foldHeight(),w,.011f*foldHeight(),0,ink,fade*.75f,false);
            }
            for(int i=0;i<24;i++) {
                float a=TAU*i/24+.25f*time;
                text(buffers,art.rune(i),.053f*ThreadCanvas.sin(a),(.0095f+.053f*ThreadCanvas.cos(a))*foldHeight(),
                        .011f,.0118f,-a,ink,fade*.98f,false);
            }
            for(int i=0;i<24;i++) {
                float a=TAU*((i/24f+time*.06f)%1-.5f);
                if (plane==null && Math.abs(a)>2.19f) continue;
                float c=ThreadCanvas.cos(a),s=ThreadCanvas.sin(a);
                float alpha=plane==null ? fade*smooth((2.19f-Math.abs(a))/.24f) : fade;
                float angle=(float)Math.atan2(.054f*c+.066f*s+.008f*ThreadCanvas.cos(1.31f*time+a),.151f*c);
                text(buffers,art.rune(i+24),.151f*s,arcY(a),.012f+.006f*c,.013f+.005f*c,angle,
                        i%4==0 ? 0xFFE3A7 : 0xEFFFFF,alpha,false,.012f+.11f*c);
            }
            if (showName) heading(buffers,fade);
        }

        private void heading(MultiBufferSource buffers,float fade) {
            float h=art.nameHeight();
            float offset=HEIGHT*.5f+.021f+h*.5f+.003f*ThreadCanvas.sin(time*1.8f);
            if (cy+scale*(offset+h*.5f)>.48f) offset=-offset;
            if (plane!=null) {
                var lines=art.heading();
                for (int i=0;i<lines.length;i++)
                    text(buffers,lines[i],0,offset+.046f*((lines.length-1)*.5f-i),
                            .35f,.037f,0,0xFFF2CB,fade,true);
                return;
            }
            var window=Minecraft.getInstance().getWindow();
            float limit=.5f*window.getWidth()/Math.max(1,window.getHeight())-.014f;
            float x=cx-offset*sin*scale;
            float margin=limit-Math.abs(x);
            float shift=Math.max(0,art.nameWidth()*.5f-margin/scale);
            var lines=art.heading();
            for (int i=0;i<lines.length;i++)
                text(buffers,lines[i],-Math.copySign(shift,x),offset+.035f*((lines.length-1)*.5f-i),
                        art.nameWidth(),.028f,0,0xFFF2CB,fade,true);
        }

        private void text(MultiBufferSource buffers,FormattedCharSequence value,float x,float y,
                          float w,float h,float angle,int rgb,float alpha,boolean title) {
            text(buffers,value,x,y,w,h,angle,rgb,alpha,title,.012f);
        }

        private void text(MultiBufferSource buffers,FormattedCharSequence value,float x,float y,
                          float w,float h,float angle,int rgb,float alpha,boolean title,float z) {
            if(alpha<.025f) return;
            int width=Minecraft.getInstance().font.width(value);
            if (width<=0) return;
            if (plane!=null) {
                float size=Math.min(w/width,h/8f);
                Matrix4f pose=letterPose.set(plane).translate(x,y,z).rotateZ(angle).scale(size,-size,size);
                ThreadMesh.paperText(buffers,pose,value,-width*.5f,color(rgb,alpha),title);
                return;
            }
            float d=depth*.83f;
            float size=Math.min(w/width,h/8f)*d*SPAN*scale;
            Matrix4f pose=letterPose.set(toHand)
                    .translate((cx+(x*cos-y*sin)*scale)*d*SPAN,(cy+(x*sin+y*cos)*scale)*d*SPAN,-d)
                    .rotateZ(roll+angle).scale(size,-size,size);
            ThreadMesh.paperText(buffers,pose,value,-width*.5f,color(rgb,alpha),title);
        }

        private float bend(float u,float v) {
            return (.75f-.5f*v)*.010f*ThreadCanvas.sin(time*2.25f+4.5f*u+v);
        }

        private float arch(float x,float y,float bend) {
            return .058f*x*x+bend+(.046f+.06f*ThreadCanvas.sin(time*1.24f))*x*side-.07f*y;
        }

        private float foldHeight() {
            return 1-smooth(shut*1.34f);
        }

        private void corner(int i,int j) {
            float u=i/(float)COLS, v=j/(float)ROWS;
            float x=u-.5f, y=.5f-v;
            float bend=bend(u,v);
            float arch=arch(x,y,bend);
            float px=x*WIDTH*(1-smooth((shut-.25f)/.75f));
            float py=(y*HEIGHT+.34f*bend-.023f*x*x)*foldHeight();
            float shade=.99f-arch*.72f+.041f*ThreadCanvas.sin(8*u+time*1.3f);
            int tint=Math.round(clamp(shade,.79f,1)*255);
            vertex(px,py,plane==null?arch:arch*.12f,u*511+.5f,v*655+.5f,tint*0x010101,opacity);
        }

        private void layer(float x,float y,float w,float h,int u,int v,int du,int dv,int rgb,float a,float dz) {
            vertex(x-w/2,y-h/2,dz,u,v+dv,rgb,a);
            vertex(x+w/2,y-h/2,dz,u+du,v+dv,rgb,a);
            vertex(x+w/2,y+h/2,dz,u+du,v,rgb,a);
            vertex(x-w/2,y+h/2,dz,u,v,rgb,a);
        }

        private void vertex(float x,float y,float z,float u,float v,int rgb,float a) {
            if (plane!=null) {
                plane.transformPosition(x,y,z,vertexPos);
                ThreadMesh.paperVertex(out,vertexPos.x,vertexPos.y,vertexPos.z,u/512f,v/768f,color(rgb,a));
                return;
            }
            float d=depth*(1-z);
            float px=(cx*d+(x*cos-y*sin)*scale*depth)*SPAN;
            float py=(cy*d+(x*sin+y*cos)*scale*depth)*SPAN;
            toHand.transformPosition(px,py,-d,vertexPos);
            ThreadMesh.paperVertex(out,vertexPos.x,vertexPos.y,vertexPos.z,u/512f,v/768f,color(rgb,a));
        }
    }
}

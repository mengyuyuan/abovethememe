package com.abovethememe.client.slice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import static com.abovethememe.client.slice.SkinPattern.*;

/**
 * A single closed box, textured directly from the wearer. Normalized cuts share their
 * positions across adjacent panels, even where unrelated parts of the skin atlas meet.
 */
final class SkinWrap {
    private final AbstractClientPlayer player;
    private final PoseStack.Pose pose;
    private final VertexConsumer vertices;
    private final SkinGlint material;
    private final int r,g,b,light;
    private final float time,x,y,z;
    private final boolean slim;

    SkinWrap(AbstractClientPlayer player,PoseStack stack,MultiBufferSource buffers,float time,
             SkinGlint material,int dye,int light,float width,float height,float depth) {
        this.player=player;
        this.pose=stack.last();
        this.vertices=buffers.getBuffer(RenderType.entityTranslucentCull(GateRenderer.skin(player)));
        this.slim=GateRenderer.slim(player);
        this.material=material;
        this.time=time;
        this.light=light;
        x=width; y=height; z=depth;
        r=material.channel(material.red,dye,16);
        g=material.channel(material.green,dye,8);
        b=material.channel(material.blue,dye,0);
    }

    void draw() {
        layout(y>x,slim,this::panel);
    }

    @FunctionalInterface
    interface Panels {
        void add(Direction side,SkinPattern patch,float left,float right,float top,float bottom);
    }

    static void layout(boolean tall,boolean slim,Panels panels) {
        // One face across the full width of the opening, not one per portal cell.
        float neck=tall ? .405f : .46f, waist=tall ? .73f : .75f;
        float sleeve=slim ? 3f/14 : .25f;
        panels.add(Direction.SOUTH,FACE,0,1,0,neck);
        panels.add(Direction.SOUTH,RIGHT,0,sleeve,neck,waist);
        panels.add(Direction.SOUTH,CHEST,sleeve,1-sleeve,neck,waist);
        panels.add(Direction.SOUTH,LEFT,1-sleeve,1,neck,waist);
        panels.add(Direction.SOUTH,RIGHT_LEG,0,.5f,waist,1);
        panels.add(Direction.SOUTH,LEFT_LEG,.5f,1,waist,1);

        panels.add(Direction.NORTH,NAPE,0,1,0,neck);
        panels.add(Direction.NORTH,LEFT_BACK,0,sleeve,neck,waist);
        panels.add(Direction.NORTH,BACK,sleeve,1-sleeve,neck,waist);
        panels.add(Direction.NORTH,RIGHT_BACK,1-sleeve,1,neck,waist);
        panels.add(Direction.NORTH,LEFT_CALF,0,.5f,waist,1);
        panels.add(Direction.NORTH,RIGHT_CALF,.5f,1,waist,1);

        panels.add(Direction.WEST,RIGHT_EAR,0,1,0,neck);
        panels.add(Direction.WEST,RIGHT_SIDE,0,1,neck,waist);
        panels.add(Direction.WEST,RIGHT_SEAM,0,1,waist,1);
        panels.add(Direction.EAST,LEFT_EAR,0,1,0,neck);
        panels.add(Direction.EAST,LEFT_SIDE,0,1,neck,waist);
        panels.add(Direction.EAST,LEFT_SEAM,0,1,waist,1);
        panels.add(Direction.UP,CROWN,0,1,0,1);
        panels.add(Direction.DOWN,RIGHT_SOLE,0,.5f,0,1);
        panels.add(Direction.DOWN,LEFT_SOLE,.5f,1,0,1);
    }

    private void panel(Direction side,SkinPattern patch,float left,float right,float top,float bottom) {
        float shade=switch(side) {
            case EAST,WEST -> .87f;
            case DOWN -> .73f;
            default -> 1;
        };
        int rows=patch.h>8 ? 6 : patch.h;
        boolean outer=patch.visible(player,true);
        for (int row=0;row<rows;row++) {
            float a=row/(float)rows, d=(row+1)/(float)rows;
            float v0=Mth.lerp(a,top,bottom), v1=Mth.lerp(d,top,bottom);
            float w0=material.wave(time,v0), w1=material.wave(time,v1);
            // Pin the UV endpoints of every island so waves never pull in atlas neighbours.
            float t0=a+.035f*w0*Mth.sin(a*Mth.PI);
            float t1=d+.035f*w1*Mth.sin(d*Mth.PI);
            for (int layer=0;layer<=(outer?1:0);layer++) {
                boolean extra=layer==1;
                float u0=patch.u(extra,slim,0), u1=patch.u(extra,slim,1);
                float f0=patch.v(extra,t0), f1=patch.v(extra,t1);
                float scale=extra ? 1.003f : 1;
                point(side,left,v1,u0,f1,w1,shade,scale);
                point(side,right,v1,u1,f1,w1,shade,scale);
                point(side,right,v0,u1,f0,w0,shade,scale);
                point(side,left,v0,u0,f0,w0,shade,scale);
            }
        }
    }

    private void point(Direction side,float s,float t,float u,float v,float wave,float shade,float scale) {
        float a=s-.5f, h=.5f-t;
        float px,py,pz;
        switch (side.getAxis()) {
            case Z -> { px=a*side.getStepZ(); py=h; pz=.5f*side.getStepZ(); }
            case X -> { px=.5f*side.getStepX(); py=h; pz=-a*side.getStepX(); }
            default -> { px=a; py=.5f*side.getStepY(); pz=-h*side.getStepY(); }
        }
        float k=shade*(.945f+.055f*wave);
        int alpha=material.alpha+Math.round(17*wave);
        GateRenderer.vertex(vertices,pose,px*x*scale,py*y*scale,pz*z*scale,u,v,
                Math.round(r*k),Math.round(g*k),Math.round(b*k),alpha,light);
    }
}

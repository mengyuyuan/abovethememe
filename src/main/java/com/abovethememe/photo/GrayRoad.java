package com.abovethememe.photo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Only local camera coordinates repeat. Nothing in this scene is a block, a collision or a chunk. */
final class GrayRoad {
    private static double x,z,lastX,lastZ,stride;
    private static final int PERIOD=24;
    private final VertexConsumer vertices;
    private final PoseStack pose;
    private final float eyeX,eyeZ;

    static void clear() { x=z=lastX=lastZ=stride=0; }

    static void start(double u,double v) {
        x=lastX=u; z=lastZ=v; stride=0;
    }

    static void move(Input input) {
        var mc=Minecraft.getInstance();
        if (mc.player==null) return;
        lastX=x;
        lastZ=z;
        Vec3 f=Vec3.directionFromRotation(0,mc.player.getYRot());
        double rate=mc.options.keySprint.isDown()?.28:.195;
        Vec3 delta=f.scale(input.forwardImpulse).add(f.z*input.leftImpulse,0,-f.x*input.leftImpulse);
        if (delta.lengthSqr()>1) delta=delta.normalize();
        x+=delta.x*rate;
        z+=delta.z*rate;
        stride+=delta.length()*rate;
        input.forwardImpulse=input.leftImpulse=0;
        input.up=input.down=input.left=input.right=false;
        input.jumping=false;
    }

    static void render(PoseStack stack,float partial) {
        var mc=Minecraft.getInstance();
        Vec3 eye=mc.gameRenderer.getMainCamera().getPosition();
        double a=Viewer.lost()?Mth.lerp(partial,lastX,x):eye.x;
        double b=Viewer.lost()?Mth.lerp(partial,lastZ,z):eye.z;
        a-=Math.floor((a+12)/PERIOD)*PERIOD;
        b-=Math.floor((b+12)/PERIOD)*PERIOD;
        var buffers=mc.renderBuffers().bufferSource();
        buffers.endBatch();
        // The ordinary world has finished rendering. Draw only the grey apparition over it.
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT,false);
        stack.pushPose();
        stack.translate(-a,-1.62-Math.sin(stride*3.5)*.032,-b);
        var road=new GrayRoad(buffers.getBuffer(RenderType.debugQuads()),stack,(float)a,(float)b);
        road.box(-85,-4,-85,170,80,170,191);
        road.box(-80,-1,-80,160,1,160,135);
        for (int i=-2;i<=2;i++) for (int j=-2;j<=2;j++) {
            int tx=i*PERIOD,tz=j*PERIOD;
            road.place(tx,tz);
        }
        stack.popPose();
        buffers.endBatch(RenderType.debugQuads());
    }

    private GrayRoad(VertexConsumer v,PoseStack pose,float x,float z) {
        this.vertices=v;
        this.pose=pose;
        eyeX=x;
        eyeZ=z;
    }
    private void place(int x,int z) {
        if (Math.hypot(x-eyeX,z-eyeZ)>47) return;
        box(x-1,.008f,z-12,2,.034f,24,96);
        box(x-12,.003f,z-1,24,.024f,2,104);
        // A missing paving stone and a crooked post recur at exactly the same interval.
        for (int i=-12;i<12;i++) {
            int s=Math.floorMod(i*457,13);
            if (i!=3) box(x-.92f,.045f,z+i,1.82f,.014f,.95f,107+s);
        }
        if (Math.hypot(x-eyeX,z-eyeZ)<22) {
            for (int n=0;n<38;n++) {
                float a=x+1.4f+(n*73%58)*.12f;
                float b=z+(n*457%120)*.16f-9;
                if ((n&1)==0) a=2*x-a;
                box(a,0,b,.052f,.12f+(n%5)*.035f,.06f,77);
                box(a+.1f,0,b-.1f,.049f,.18f+(n%4)*.023f,.04f,88);
                if (n%4==1) box(a-.12f,.013f,b-.13f,.35f,.093f,.32f,123);
            }
        }
        well(x+3,z+7);
        tree(x-4,z+6);
        tree(x+8,z-5);
        for (int i=0;i<6;i++) {
            box(x-7+i,0,z+10,.28f,1.16f,.28f,74);
            box(x-7+i,.37f,z+10,1,.14f,.13f,92);
            box(x-7+i,.84f,z+10,1,.14f,.13f,87);
        }
        box(x-10,0,z-9,6,3,5,120);
        for (int i=0;i<4;i++) box(x-10.5f+i*.75f,3+i*.54f,z-9.5f,7-i*1.5f,.58f,6,65+i*4);
        box(x-9.4f,0,z-3.98f,1.25f,2.12f,.04f,52);
        box(x-6.9f,1.25f,z-3.98f,1.5f,1.2f,.04f,167);
    }
    private void tree(int x,int z) {
        box(x-.45f,0,z-.4f,2.4f,.009f,2.1f,106);
        box(x,0,z,.86f,5,.86f,63);
        for (int n=0;n<12;n++) {
            int side=n&3;
            float dx=side==0?-2.31f:side==1?2.7f:-1.75f+(n*5%9)*.42f;
            float dz=side==2?-2.27f:side==3?2.7f:-1.6f+(n*7%9)*.42f;
            box(x+dx,2.82f+(n%3)*.3f,z+dz,.8f,.79f,.77f,72+(n%5)*6);
        }
        box(x-2,3,z-2,5,1.1f,5,95);
        box(x-2,4,z-1,5,1,3,85);
        box(x-1,4,z-2,3,1,5,80);
        box(x-1,5,z-1,3,1,3,91);
        box(x,6,z,1,1,1,96);
    }
    private void well(int x,int z) {
        box(x-.4f,0,z-.35f,4.56f,.024f,4.13f,105);
        box(x,0,z,3,.8f,3,68);
        for (int layer=0;layer<3;layer++) for (int i=0;i<4;i++) {
            float edge=i*.75f;
            int gray=87+(layer*7+i*5)%22;
            box(x+edge,.03f+layer*.26f,z-.03f,.72f,.236f,.12f,gray);
            box(x-.03f,.03f+layer*.26f,z+edge,.12f,.236f,.72f,gray);
        }
        box(x+.24f,.8f,z+.24f,2.52f,.01f,2.52f,41);
        for (int i=0;i<4;i++) {
            box(x+(i%2)*2.7f,.81f,z+(i/2)*2.7f,.28f,2.15f,.28f,67);
            box(x+(i%2)*2.64f,.8f,z+(i/2)*2.64f,.36f,.21f,.36f,135);
        }
        box(x+.06f,2.38f,z+1.4f,2.88f,.18f,.18f,83);
        box(x+.04f,2.18f,z+1.36f,.12f,.5f,.24f,59);
        box(x-.34f,2.96f,z-.34f,3.68f,.32f,3.68f,88);
        box(x+.14f,3.28f,z+.14f,2.72f,.32f,2.72f,97);
        box(x+1.47f,1.25f,z+1.47f,.05f,1.71f,.05f,40);
        box(x+1.21f,1,z+1.21f,.56f,.46f,.56f,65);
    }

    private void box(float x,float y,float z,float w,float h,float d,int base) {
        float a=x+w,b=y+h,c=z+d;
        float dist=(float)Math.hypot(x+w*.5-eyeX,z+d*.5-eyeZ);
        float fade=w>100?0:Mth.clamp((dist-3)/29,0,1);
        int top=Math.round(Mth.lerp(fade,base+12,199));
        int front=Math.round(Mth.lerp(fade,base,199)),side=Math.round(Mth.lerp(fade,base-14,199));
        vert(x,b,z,top);vert(x,b,c,top);vert(a,b,c,top);vert(a,b,z,top);
        vert(x,y,z,side);vert(a,y,z,side);vert(a,y,c,side);vert(x,y,c,side);
        vert(x,y,z,front);vert(x,b,z,front);vert(a,b,z,front);vert(a,y,z,front);
        vert(a,y,c,front);vert(a,b,c,front);vert(x,b,c,front);vert(x,y,c,front);
        vert(x,y,c,side);vert(x,b,c,side);vert(x,b,z,side);vert(x,y,z,side);
        vert(a,y,z,side);vert(a,b,z,side);vert(a,b,c,side);vert(a,y,c,side);
    }
    private void vert(float x,float y,float z,int tone) { PhotoClient.vertex(vertices,pose,x,y,z,tone); }
}

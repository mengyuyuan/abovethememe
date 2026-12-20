package com.abovethememe.client.yulong;

import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.client.shader.ShaderCompatBridge;
import com.abovethememe.registry.ModBlocks;
import com.abovethememe.yulong.ModuleType;
import com.abovethememe.yulong.Transit;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import static java.lang.Math.*;

/** Only the two free-floating optical instruments use curved geometry. The
 * architecture, portal surrounds and decks are ordinary, placeable city blocks. */
final class YulongOptics {
    private static final int PORCELAIN=1,TITANIUM=2,DARK=3,BRASS=4,GUIDE=7,GLACIER=11;
    private static final BlockPos[] CORES={new BlockPos(0,65,0),new BlockPos(0,65,96)};
    private static final AABB[] SIGHTS={new AABB(-4,66,-4,5,76,5),new AABB(-7,67,89,8,83,104)};
    private static final boolean[] visible=new boolean[2];
    private static VertexBuffer instrument;
    private static ClientLevel owner;
    private YulongOptics() {}

    private record P(double r,double h,int m,double ao,double normal) {}
    private static P p(double r,double h,int m,double ao) {return new P(r,h,m,ao,Double.NaN);}
    private static P p(double r,double h,int m) {return p(r,h,m,1);}
    private static P n(double r,double h,int m,double ao,double angle) {return new P(r,h,m,ao,angle);}

    @FunctionalInterface interface Sink {
        void vertex(float x,float y,float z,float u,float v,int material,int ao,int axis,float nx,float ny,float nz);
    }

    private static void point(Sink sink,P p,int axis,double u,double normal,int material) {
        double s=sin(u*2*PI),c=cos(u*2*PI);
        sink.vertex((float)(s*p.r),(float)p.h,(float)(c*p.r),(float)u,(float)p.h,
                material,(int)round(p.ao*255),axis,(float)(s*cos(normal)),(float)sin(normal),(float)(c*cos(normal)));
    }

    private static void ring(Sink sink,int axis,int sides,P... curve) {
        for(int j=0;j<curve.length-1;j++) {
            P a=curve[j],b=curve[j+1];
            double slope=atan2(a.r-b.r,b.h-a.h);
            double na=Double.isFinite(a.normal)?toRadians(a.normal):slope;
            double nb=Double.isFinite(b.normal)?toRadians(b.normal):slope;
            for(int k=0;k<sides;k++) {
                double u=k/(double)sides,v=(k+1.)/sides;
                point(sink,a,axis,u,na,a.m);point(sink,a,axis,v,na,a.m);
                point(sink,b,axis,v,nb,a.m);point(sink,b,axis,u,nb,a.m);
            }
        }
    }

    static void emit(Sink sink) {
        for(int j=0;j<3;j++) {
            double r=2.44+j*.64,w=.12+j*.035;
            ring(sink,j,96,p(r,-w*.54,TITANIUM,.89),p(r,-w*.22,GUIDE),
                    p(r,w*.31,DARK,.71),p(r,w*.48,TITANIUM,.91),
                    p(r-w*.33,w*.93,PORCELAIN,.98),p(r-w*.66,w,TITANIUM,.96),
                    p(r-w*.89,w,BRASS,.95),p(r-w*1.1,w,PORCELAIN,.97),
                    p(r-w*1.45,w*.76,TITANIUM,.78),p(r-w*1.6,w*.5,DARK,.78),
                    p(r-w*1.6,-w*.45,GUIDE),p(r-w*1.6,-w*.62,TITANIUM,.81),
                    p(r-w*1.22,-w,PORCELAIN,.91),p(r-w*.45,-w,TITANIUM,.98),
                    p(r,-w*.54,TITANIUM));
        }
        P[] sphere=new P[33];
        for(int i=0;i<sphere.length;i++) {
            double lat=-90+i*180./(sphere.length-1);
            sphere[i]=n(1.68*cos(toRadians(lat)),1.68*sin(toRadians(lat)),GLACIER,1,lat);
        }
        ring(sink,3,64,sphere);
    }

    static boolean shaded(int z) {return visible[z==0?0:1];}

    static void tick(ClientLevel level) {
        if(owner!=level && owner!=null) {
            if(instrument!=null)instrument.close();
            instrument=null;
            owner=null;
            visible[0]=visible[1]=false;
        }
    }

    static void show(Matrix4f view,Matrix4f projection,Vec3 eye,Frustum frustum,float partial) {
        visible[0]=visible[1]=false;
        var level=Minecraft.getInstance().level;
        var shader=ModShaders.yulongOptics;
        if(level==null || level.dimension()!=Transit.YULONG || shader==null ||
                ShaderCompatBridge.isShaderPackActive())return;
        for(int i=0;i<2;i++) {
            BlockPos core=CORES[i];
            visible[i]=eye.distanceToSqr(.5,70,core.getZ()+.5)<105*105 &&
                    (frustum==null || frustum.isVisible(SIGHTS[i])) && level.hasChunkAt(core) &&
                    level.getBlockState(core).is(ModBlocks.station(ModuleType.CORE));
        }
        if(!visible[0] && !visible[1])return;
        owner=level;
        if(instrument==null)instrument=StationDisplay.upload();
        shader.safeGetUniform("Clock").set((level.getGameTime()%72000+partial)*.05f);
        boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),blend=GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),write=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
        RenderSystem.disableCull();RenderSystem.disableBlend();
        try {
            instrument.bind();
            for(int i=0;i<2;i++) if(visible[i]) {
                float scale=i==0?1:1.78f;
                float x=(float)(eye.x-.5),y=(float)(eye.y-66-4.9*scale),z=(float)(eye.z-CORES[i].getZ()-.5);
                shader.safeGetUniform("Eye").set(x/scale,y/scale,z/scale);
                instrument.drawWithShader(new Matrix4f(view).translate(-x,-y,-z).scale(scale),projection,shader);
            }
        } finally {
            VertexBuffer.unbind();
            if(cull)RenderSystem.enableCull();
            if(blend)RenderSystem.enableBlend();
            if(!depth)RenderSystem.disableDepthTest();
            if(!write)RenderSystem.depthMask(false);
        }
    }
}

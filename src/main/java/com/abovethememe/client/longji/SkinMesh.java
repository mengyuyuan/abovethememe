package com.abovethememe.client.longji;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Segment a 64-unit Minecraft skin without reloading it. Base and second layer share the same joints. */
public final class SkinMesh {
    enum Part {
        HEAD(0,0,32,0,8,8,8,64), BODY(16,16,16,32,8,12,4,2),
        RIGHT_ARM(40,16,40,32,4,12,4,8), LEFT_ARM(32,48,48,48,4,12,4,4),
        RIGHT_LEG(0,16,0,32,4,12,4,32), LEFT_LEG(16,48,0,48,4,12,4,16);
        final int u,v,outerU,outerV,width,height,depth,layer;
        Part(int u,int v,int outerU,int outerV,int w,int h,int d,int layer) {
            this.u=u; this.v=v; this.outerU=outerU; this.outerV=outerV;
            width=w; height=h; depth=d; this.layer=layer;
        }
    }

    private final GhostMesh.Vertex out;
    private final boolean slim;
    private final int layers;
    private final Vector3f center=new Vector3f(),point=new Vector3f(),normal=new Vector3f();
    private final Vector3f[] axes={new Vector3f(),new Vector3f(),new Vector3f()};
    private final float[] radii=new float[3];

    public SkinMesh(GhostMesh.Vertex out,boolean slim,int layers) {
        this.out=out;
        this.slim=slim;
        this.layers=layers;
    }

    /** top and rows are in the original unwrap, before the muscle has expanded. */
    void box(Cuboids origin,Part part,double top,double rows,double x,double y,double z,
             double sx,double sy,double sz,int brightness) {
        int w=part.width-(slim && (part==Part.LEFT_ARM || part==Part.RIGHT_ARM)?1:0);
        if(w==3) sx*=.79;
        patch(origin,part,0,w,top,rows,x,y,z,sx,sy,sz,brightness);
    }

    void patch(Cuboids origin,Part part,double col,double cols,double top,double rows,
               double x,double y,double z,double sx,double sy,double sz,int brightness) {
        Matrix4f m=origin.m;
        m.transformPosition((float)x,(float)y,(float)z,center);
        axes[0].set(m.m00(),m.m01(),m.m02());
        axes[1].set(m.m10(),m.m11(),m.m12());
        axes[2].set(m.m20(),m.m21(),m.m22());
        int w=part.width-(slim && (part==Part.LEFT_ARM || part==Part.RIGHT_ARM)?1:0);
        int d=part.depth;
        for(int k=0;k<2;k++) {
            if(k==1 && (part.layer&layers)==0) break;
            float pad=k==0?0:(part==Part.HEAD?.35f:.168f);
            radii[0]=(float)(sx*.5)+pad;
            radii[1]=(float)(sy*.5)+Math.min((float)(sy*.1),pad);
            radii[2]=(float)(sz*.5)+pad;
            float u=k==0?part.u:part.outerU, v=k==0?part.v:part.outerV;
            float l=(float)col,r=(float)(col+cols),y0=(float)(v+d+top),y1=y0+(float)rows;
            // Face winding is outward. The left side of the texture is the character's right.
            face(2,0,1,1,1,u+d+l,y0,u+d+r,y1,brightness);
            face(2,0,1,-1,-1,u+2*d+2*w-r,y0,u+2*d+2*w-l,y1,brightness);
            face(0,2,1,1,-1,u+d+w,y0,u+d*2+w,y1,brightness);
            face(0,2,1,-1,1,u,y0,u+d,y1,brightness);
            face(1,0,2,1,1,u+d+l,v,u+d+r,v+d,brightness);
            face(1,0,2,-1,1,u+d+w+l,v+d,u+d+w+r,v,brightness);
        }
    }

    private void face(int a,int u,int v,int side,int horizontal,float left,float top,float right,float bottom,int bright) {
        normal.set(axes[a]).mul(side).normalize();
        float x=horizontal*radii[u], y=(a==1?-side:1)*radii[v], z=side*radii[a];
        float dv=Math.copySign(.022f,bottom-top);
        left+=.022f; right-=.022f; top+=dv; bottom-=dv;
        vertex(a,u,v,z,-x,-y,left,bottom,bright);
        vertex(a,u,v,z,x,-y,right,bottom,bright);
        vertex(a,u,v,z,x,y,right,top,bright);
        vertex(a,u,v,z,-x,y,left,top,bright);
    }

    private void vertex(int a,int u,int v,float z,float x,float y,float s,float t,int c) {
        point.set(center).fma(z,axes[a]).fma(x,axes[u]).fma(y,axes[v]);
        out.emit(point.x,point.y,point.z,c,c,c,255,s/64,t/64,normal.x,normal.y,normal.z);
    }
}

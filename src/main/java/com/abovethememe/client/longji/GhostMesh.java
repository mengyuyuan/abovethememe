package com.abovethememe.client.longji;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;

/**
 * One atlas and one material for the entire apparition. With uniform scaling the three
 * column directions give both face normals and exact camera half-space tests. No
 * temporary buffers or vertex objects per face. Thin distant ornament is culled here.
 */
public final class GhostMesh implements Cuboids.Sink {
    @FunctionalInterface
    public interface Vertex {
        void emit(float x,float y,float z,int r,int g,int b,int a,float u,float v,float nx,float ny,float nz);
    }
    private final Vertex out;
    private final SpineGlow glow;
    private final float alpha;
    private final Vector3f eye;
    private final Vector3f center=new Vector3f(),delta=new Vector3f();
    private final Vector3f[] axis={new Vector3f(),new Vector3f(),new Vector3f()};
    private final float[] radius=new float[3];
    private float invDistance;
    private float tint;
    private final boolean hand;
    private int red,green,blue,opacity;

    public GhostMesh(Vertex vertex,Vector3f eye,double opacity) {
        this(vertex,eye,opacity,null);
    }

    GhostMesh(Vertex vertex,Vector3f eye,double opacity,SpineGlow glow) {
        this(vertex,eye,opacity,glow,false);
    }

    GhostMesh(Vertex vertex,Vector3f eye,double opacity,SpineGlow glow,boolean hand) {
        this.hand=hand;
        this.glow=glow;
        this.eye=eye;
        this.alpha=(float)opacity;
        out=vertex;
    }

    @Override public void box(String part,Matrix4f m,float x,float y,float z,
                              float w,float h,float d,int color,int tile) {
        m.transformPosition(x,y,z,center);
        eye.sub(center,delta);
        float d2=delta.lengthSquared();
        if(d2<.0001f || alpha<=.001f) return;
        boolean luminous=tile==LIGHT;
        tint=switch(part) {
            case "pressure" -> .27f;
            case "jet","ink" -> .68f;
            default -> 1f;
        };
        float s2=m.m00()*m.m00()+m.m01()*m.m01()+m.m02()*m.m02();
        // Projected area: discard details that would cover less than a pixel at long range.
        if(!luminous && (w*h+w*d+h*d)*s2<d2*4e-6f) return;
        float s=(float)Math.sqrt(s2),inv=1/s;
        axis[0].set(m.m00(),m.m01(),m.m02()).mul(inv);
        axis[1].set(m.m10(),m.m11(),m.m12()).mul(inv);
        axis[2].set(m.m20(),m.m21(),m.m22()).mul(inv);
        radius[0]=.5f*w*s; radius[1]=.5f*h*s; radius[2]=.5f*d*s;
        if(luminous && glow!=null && d2>1.1f)
            glow.record(part,center,Math.max(w,Math.max(h,d))*s,color,alpha);
        invDistance=1/(float)Math.sqrt(d2);
        for(int a=0;a<3;a++) {
            float dot=delta.dot(axis[a]);
            if(Math.abs(dot)<=radius[a]) continue;
            float facing=Math.abs(dot)*invDistance;
            float sign=dot<0?-1:1;
            shade(color,tile,axis[a].y*sign,facing,d2);
            if(opacity==0) continue;
            if(a==0) face(0,2,1,-sign,tile,sign);
            else if(a==1) face(1,0,2,-sign,tile,sign);
            else face(2,0,1,sign,tile,sign);
        }
    }

    private void shade(int color,int tile,float up,float facing,float d2) {
        boolean light=tile==LIGHT;
        float rim=(1-facing)*(1-facing);
        float diffuse=light?1.15f:.94f+.21f*up+.18f*rim;
        float glow=light?12:tile==METAL?10+rim*53:5+rim*50;
        red=Math.min(255,(int)((color>>16)*diffuse+glow*.87f));
        green=Math.min(255,(int)(((color>>8)&255)*diffuse+glow*1.24f));
        blue=Math.min(255,(int)((color&255)*diffuse+glow*1.39f));
        float veil=light?248:tile==METAL||tile==INLAY||tile==GLYPH?211:149+rim*51;
        // Fade the part crossing the viewer, not the whole scene.
        opacity=(int)(alpha*tint*veil*(hand || d2>1.44f?1:ease(d2,.05,1.44)));
    }

    private void face(int a,int u,int v,float flip,int tile,float sign) {
        float l=(tile+.030f)/8f, r=(tile+.970f)/8f;
        float du=flip*radius[u],dv=radius[v];
        Vector3f n=axis[a],i=axis[u],j=axis[v];
        float nx=sign*n.x,ny=sign*n.y,nz=sign*n.z;
        float x=center.x+nx*radius[a],y=center.y+ny*radius[a],z=center.z+nz*radius[a];
        float ix=i.x*du,iy=i.y*du,iz=i.z*du;
        float jx=j.x*dv,jy=j.y*dv,jz=j.z*dv;
        out.emit(x-ix-jx,y-iy-jy,z-iz-jz,red,green,blue,opacity,l,.97f,nx,ny,nz);
        out.emit(x+ix-jx,y+iy-jy,z+iz-jz,red,green,blue,opacity,r,.97f,nx,ny,nz);
        out.emit(x+ix+jx,y+iy+jy,z+iz+jz,red,green,blue,opacity,r,.03f,nx,ny,nz);
        out.emit(x-ix+jx,y-iy+jy,z-iz+jz,red,green,blue,opacity,l,.03f,nx,ny,nz);
    }
}

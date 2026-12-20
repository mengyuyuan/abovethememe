package com.abovethememe.client.longji;

import org.joml.Vector3f;

/** Reuse luminous joints from the skinned mesh. A capped set of additive quads, no framebuffer pass. */
final class SpineGlow {
    private static final int CAP=96;
    private final float[] centers=new float[CAP*4];
    private final int[] colors=new int[CAP];
    private int used;

    void record(String name,Vector3f p,float size,int rgb,float opacity) {
        if(used>=CAP || size<.012f || opacity<.06f) return;
        float scale=switch(name) {
            case "skull","crown" -> 4.7f;
            case "golden_spine","seal_lock","implant","pulse" -> 5.9f;
            case "flame","rush_scale" -> 1.62f;
            case "trigrams","inlay","pinion","hitch" -> 2.65f;
            case "backbone" -> 3.43f;
            case "pillar" -> 0.52f;
            default -> name.startsWith("chain_") ? 2.68f : 0;
        };
        if(scale<=0) return;
        // Skip most repeating links. Only the knots at the harness and palms need a bloom.
        if((name.equals("trigrams") || name.startsWith("chain_")) && size<.24f) return;
        float radius=Math.min(name.equals("pillar")?2.67f:1.32f,size*scale);
        if(radius<.08f) return;
        int i=used*4;
        centers[i]=p.x;centers[i+1]=p.y;centers[i+2]=p.z;centers[i+3]=radius;
        float strength=switch(name) {
            case "trigrams" -> .22f;
            case "rush_scale","flame" -> .27f;
            case "crown" -> .4f;
            default -> .57f;
        };
        colors[used++]=rgb|((int)(255*opacity*strength)<<24);
    }

    boolean any() { return used>0; }

    void emit(GhostMesh.Vertex out,Vector3f eye) {
        Vector3f normal=new Vector3f(),right=new Vector3f(),up=new Vector3f(),corner=new Vector3f();
        for(int i=0;i<used;i++) {
            int j=i*4;
            float x=centers[j],y=centers[j+1],z=centers[j+2],d=centers[j+3];
            normal.set(eye).sub(x,y,z);
            if(normal.lengthSquared()<.19) continue;
            normal.normalize();
            right.set(normal.z,0,-normal.x);
            if(right.lengthSquared()<.001f) right.set(1,0,0);
            right.normalize();
            normal.cross(right,up);
            int c=colors[i];
            float k=(c>>>24)/255f;
            int r=(int)(((c>>16)&255)*k),g=(int)(((c>>8)&255)*k),b=(int)((c&255)*k);
            for(int n=0;n<4;n++) {
                float u=n==1 || n==2?1:0,v=n<2?1:0;
                corner.set(x,y,z).fma(.13f*d,normal).fma(d*(u-.5f),right).fma(d*(.5f-v),up);
                out.emit(corner.x,corner.y,corner.z,r,g,b,255,u,v,normal.x,normal.y,normal.z);
            }
        }
    }
}

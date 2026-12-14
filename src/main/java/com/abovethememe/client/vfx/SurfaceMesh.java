package com.abovethememe.client.vfx;

import com.abovethememe.client.vfx.CalligraphyEntityDissolveRenderer.CapturedBucket;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Subdivide the current pose without inventing a second model or changing its texture coordinates. */
abstract class SurfaceMesh {
    final Vector3f[] local = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};

    static float noise(int key) {
        key = (key ^ (key>>>16))*0x7feb352d;
        key = (key ^ (key>>>15))*0x846ca68b;
        return ((key ^ (key>>>16))>>>8)*0x1p-24f;
    }

    final void pose(CapturedBucket b, int base, Matrix4f inverse) {
        for (int i=0;i<4;i++) {
            int p=base+i;
            inverse.transformPosition(local[i].set(b.px[p],b.py[p],b.pz[p]));
        }
    }

    static void append(CapturedBucket b, CapturedBucket out, int base, int i,
                       float u, float v, float t, boolean materialUv) {
        out.appendVertex(i,sample(b.px,base,u,v),sample(b.py,base,u,v),sample(b.pz,base,u,v),
                sample(b.pr,base,u,v),sample(b.pg,base,u,v),sample(b.pb,base,u,v),sample(b.pa,base,u,v),
                sample(b.pu,base,u,v),sample(b.pv,base,u,v),b.pl[base+i],
                sample(b.pnx,base,u,v),sample(b.pny,base,u,v),sample(b.pnz,base,u,v));
        if (out.onset==null || out.onset.length<out.px.length)
            out.onset=out.onset==null ? new float[out.px.length] : java.util.Arrays.copyOf(out.onset,out.px.length);
        int index = 4*out.quadCount+i;
        out.onset[index]=t;
        // Each interior face gets the full procedural texture. A small
        // patch of the original skin atlas would stretch into a flat tint.
        if (materialUv) {
            if (out.tissueUv==null) out.tissueUv=new int[out.px.length];
            if (index>=out.tissueUv.length) out.tissueUv=java.util.Arrays.copyOf(out.tissueUv,out.px.length);
            out.tissueUv[index]=(Math.round(65535*u)<<16) | Math.round(65535*v);
        }
    }

    static float mix(float a,float b,float c,float d,float u,float v) {
        return (a+u*(b-a))*(1-v)+(d+u*(c-d))*v;
    }

    static float sample(float[] data,int base,float u,float v) {
        return mix(data[base],data[base+1],data[base+2],data[base+3],u,v);
    }

    private static int sample(int[] data,int base,float u,float v) {
        return Math.round(mix(data[base],data[base+1],data[base+2],data[base+3],u,v));
    }
}

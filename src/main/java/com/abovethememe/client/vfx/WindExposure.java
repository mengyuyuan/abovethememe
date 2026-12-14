package com.abovethememe.client.vfx;

import java.util.Arrays;
import org.joml.Vector3f;

/**
 * Parallel projection looking down the gust. One grid shared by a body's moving
 * parts, raised equipment and the nearby collision shapes. No camera axes.
 */
final class WindExposure {
    private static final int W = 40, H = 48;
    private final float[] front = new float[W * H], guard = new float[W * H], wall = new float[W * H];
    final float dx, dz;
    private float width, height, scaleX, scaleY;
    private final Vector3f[] rect = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};

    WindExposure(float x, float z) {
        float len = (float)Math.hypot(x, z);
        dx = len > .0001f ? x / len : 1;
        dz = len > .0001f ? z / len : 0;
    }

    void reset(float width, float height) {
        this.width = Math.max(.35f, width);
        this.height = Math.max(.5f, height);
        scaleX = W / Math.max(1.7f, width * 2.25f);
        scaleY = H / (this.height * 1.44f);
        Arrays.fill(front, Float.POSITIVE_INFINITY);
        Arrays.fill(guard, Float.POSITIVE_INFINITY);
        Arrays.fill(wall, Float.POSITIVE_INFINITY);
    }

    private float across(float x, float z) { return (dx*z - dz*x) * scaleX + W*.5f; }
    private float up(float y) { return y * scaleY + H*.15f; }
    private float along(float x, float z) { return dx*x + dz*z; }

    void project(Vector3f[] quad, boolean shield) {
        float[] map = shield ? guard : front;
        triangle(map, quad[0], quad[1], quad[2]);
        triangle(map, quad[0], quad[2], quad[3]);
    }

    private void triangle(float[] map, Vector3f a, Vector3f b, Vector3f c) {
        float u = across(a.x,a.z), v = up(a.y), d = along(a.x,a.z);
        float bu = across(b.x,b.z)-u, bv = up(b.y)-v, bd = along(b.x,b.z)-d;
        float cu = across(c.x,c.z)-u, cv = up(c.y)-v, cd = along(c.x,c.z)-d;
        float det = bu*cv-bv*cu;
        if (Math.abs(det)<.0001f) return;
        int x0 = Math.max(0,(int)Math.floor(u+Math.min(0,Math.min(bu,cu))));
        int x1 = Math.min(W-1,(int)Math.floor(u+Math.max(0,Math.max(bu,cu))));
        int y0 = Math.max(0,(int)Math.floor(v+Math.min(0,Math.min(bv,cv))));
        int y1 = Math.min(H-1,(int)Math.floor(v+Math.max(0,Math.max(bv,cv))));
        for (int y=y0;y<=y1;y++) for (int x=x0;x<=x1;x++) {
            float s = ((x+.5f-u)*cv - (y+.5f-v)*cu)/det;
            float t = ((y+.5f-v)*bu - (x+.5f-u)*bv)/det;
            if (s<-.0001f || t<-.0001f || s+t>1.0001f) continue;
            int i = x+y*W;
            map[i] = Math.min(map[i], d+s*bd+t*cd);
        }
    }

    private void screen(float ax, float az, float bx, float bz, float low, float high, float[] map) {
        rect[0].set(ax,low,az);
        rect[1].set(ax,high,az);
        rect[2].set(bx,high,bz);
        rect[3].set(bx,low,bz);
        triangle(map,rect[0],rect[1],rect[2]);
        triangle(map,rect[0],rect[2],rect[3]);
    }

    // Only the two windward faces can be first in a parallel horizontal projection.
    void obstacle(float x0, float y0, float z0, float x1, float y1, float z1) {
        float x = dx>=0 ? x0 : x1, z = dz>=0 ? z0 : z1;
        if (along(x,z)>width || y1<-.03f) return;
        if (Math.abs(dx)>.0001f) screen(x,z0,x,z1,y0,y1,wall);
        if (Math.abs(dz)>.0001f) screen(x0,z,x1,z,y0,y1,wall);
    }

    // Custom blocking items with no captured shield layer still cast a directional shadow.
    void blockingPlane(float lookX, float lookZ, boolean left) {
        float len = (float)Math.hypot(lookX, lookZ);
        if (len<.001f) return;
        float fx = lookX/len, fz = lookZ/len;
        float offset = width*(left ? .17f : -.17f), half = width*.55f;
        float x = fx*width*.81f - fz*offset, z = fz*width*.81f + fx*offset;
        screen(x+fz*half,z-fx*half,x-fz*half,z+fx*half,height*.28f,height*.92f,guard);
    }

    private int index(float x, float y, float z) {
        int u=(int)Math.floor(across(x,z)), v=(int)Math.floor(up(y));
        return u<0 || u>=W || v<0 || v>=H ? -1 : v*W+u;
    }

    private static float saturate(float f) { return Math.min(1,Math.max(0,f)); }

    boolean shielded(float x, float y, float z) {
        int i=index(x,y,z);
        return i>=0 && guard[i]+.012f<along(x,z);
    }

    // Integrate the sheltered fraction of elapsed time. A turn or a lowered
    // shield can change the rate but can never restore an already lost patch.
    float sheltered(float x, float y, float z, float nx, float nz) {
        float d = along(x,z);
        float factor = .025f + .24f*saturate(.5f+d/width) + .045f*saturate(y/height)
                + .13f*saturate(.5f+.5f*along(nx,nz));
        int i = index(x,y,z);
        if (i>=0) {
            factor += .16f*saturate((d-front[i]-.045f)*4/width);
            if (wall[i]+.02f<d) factor += .53f;
            if (guard[i]+.012f<d) factor += .64f;
        }
        return Math.min(.92f,factor);
    }

    static float delay(float accumulated, float dt, float shelter) {
        return Math.min(.267f,accumulated + Math.max(0,dt)*shelter);
    }

    static final float MIDDLE = .269f, LAST = .53f;

    static int layer(float progress, float start) {
        float t = progress-start;
        return t<0 ? 0 : t<MIDDLE ? 1 : t<LAST ? 2 : 3;
    }
}

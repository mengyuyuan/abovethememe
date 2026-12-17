package com.abovethememe.client.longji;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Local axes +Y up, +Z snout, +X creature's left. Box dimensions are full extents.
 * The sink consumes the transform immediately. No level, Minecraft client or GL state here. */
public final class Cuboids {
    public static final int SCALE=0, PLATE=1, HAIR=2, METAL=3, GLYPH=4, BRONZE=5, LIGHT=6, INLAY=7;
    static final int GOLD=0xf9b950, COPPER=0xb67939, BONE=0xffe2bd, IVORY=0xfff1d9, ENAMEL=0x388079;
    private static final float DEG=(float) (Math.PI / 180);

    @FunctionalInterface
    public interface Sink {
        void box(String part, Matrix4f transform, float x, float y, float z,
                 float width, float height, float depth, int color, int tile);
    }

    final Sink sink;
    final String name;
    final Matrix4f m;

    public Cuboids(Sink sink) {
        this(sink, "root", new Matrix4f());
    }

    private Cuboids(Sink sink, String name, Matrix4f matrix) {
        this.sink=sink;
        this.name=name;
        this.m=matrix;
    }

    Cuboids at(String label, double x, double y, double z) {
        return new Cuboids(sink, label, new Matrix4f(m).translate((float)x,(float)y,(float)z));
    }

    Cuboids at(double x, double y, double z) {
        return at(name,x,y,z);
    }

    Cuboids pitch(double degrees) { m.rotateX((float)degrees*DEG); return this; }
    Cuboids yaw(double degrees) { m.rotateY((float)degrees*DEG); return this; }
    Cuboids roll(double degrees) { m.rotateZ((float)degrees*DEG); return this; }
    Cuboids size(double scale) { m.scale((float)scale); return this; }
    Vector3f point(double x, double y, double z) {
        return m.transformPosition((float)x,(float)y,(float)z,new Vector3f());
    }

    void box(double x, double y, double z, double w, double h, double d, int color, int tile) {
        sink.box(name,m,(float)x,(float)y,(float)z,(float)w,(float)h,(float)d,color,tile);
    }

    void scale(double x, double y, double z, double w, double h, double d, int color) {
        box(x,y,z,w,h,d,color,SCALE);
    }

    void light(double x, double y, double z, double w, double h, double d, int color) {
        box(x,y,z,w,h,d,color,LIGHT);
    }

    // Construct a local frame along the spine of a link. Both endpoints are in this part's coordinates.
    Cuboids span(String label, Vector3f a, Vector3f b) {
        Vector3f mid = a.lerp(b,.5f,new Vector3f());
        float dx=b.x-a.x, dy=b.y-a.y, dz=b.z-a.z;
        return at(label,mid.x,mid.y,mid.z)
                .yaw(Math.toDegrees(Math.atan2(dx,dz)))
                .pitch(-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
    }

    void bar(Vector3f a, Vector3f b, double width, int tint, int tile) {
        double len=a.distance(b);
        if (len>.0001) span(name,a,b).box(0,0,0,width,width,len+width*.45,tint,tile);
    }

    static double ease(double value, double from, double to) {
        double t=Math.max(0,Math.min(1,(value-from)/(to-from)));
        return t*t*(3-2*t);
    }

    static int mix(int a,int b,double t) {
        double v=Math.max(0,Math.min(1,t));
        int r=(int)((a>>16)*(1-v)+(b>>16)*v);
        int g=(int)(((a>>8)&255)*(1-v)+((b>>8)&255)*v);
        int blue=(int)((a&255)*(1-v)+(b&255)*v);
        return (r<<16)|(g<<8)|blue;
    }
}

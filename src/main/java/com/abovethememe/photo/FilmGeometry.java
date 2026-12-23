package com.abovethememe.photo;

import java.nio.*;
import java.util.*;

/** A read-only view of a submitted draw. No native buffer is retained beyond the draw call. */
final class FilmGeometry {
    final ByteBuffer bytes;
    final int stride,colour,uv,count,primitive;
    static final int QUADS=0, TRIANGLES=1, STRIP=2, FAN=3;
    FilmGeometry(ByteBuffer source,int stride,int colour,int uv,int vertices,int primitive) {
        bytes=source.slice().asReadOnlyBuffer().order(ByteOrder.nativeOrder());
        this.stride=stride;
        this.colour=colour;
        this.uv=uv;
        this.primitive=primitive;
        if (stride<12 || colour>stride-4 || uv>stride-8 || vertices<3 || vertices>65536 ||
                vertices>bytes.limit()/stride) throw new IllegalArgumentException("vertex range");
        count=switch (primitive) {
            case QUADS -> vertices/4;
            case TRIANGLES -> vertices/3;
            case STRIP,FAN -> vertices-2;
            default -> 0;
        };
    }
    int vertex(int face,int corner) {
        if (primitive==QUADS) return 4*face+corner;
        int k=Math.min(corner,2);
        if (primitive==TRIANGLES) return 3*face+k;
        if (primitive==FAN) return k==0?0:face+k;
        return face+((face&1)==1 && k<2?1-k:k);
    }
    float x(int v) { return bytes.getFloat(v*stride); }
    float y(int v) { return bytes.getFloat(v*stride+4); }
    float z(int v) { return bytes.getFloat(v*stride+8); }
    float u(int v) { return uv<0?0:bytes.getFloat(v*stride+uv); }
    float w(int v) { return uv<0?0:bytes.getFloat(v*stride+uv+4); }
    int colour(int v) {
        if (colour<0) return -1;
        int pos=v*stride+colour;
        return (bytes.get(pos+3)<<24)|((bytes.get(pos)&255)<<16)|((bytes.get(pos+1)&255)<<8)|(bytes.get(pos+2)&255);
    }
    boolean same(int a,int b) { return x(a)==x(b) && y(a)==y(b) && z(a)==z(b); }
    private float area(int a,int b,int c) {
        float ax=x(a)-x(b),ay=y(a)-y(b),az=z(a)-z(b);
        float bx=x(c)-x(b),by=y(c)-y(b),bz=z(c)-z(b);
        float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;
        return x*x+y*y+z*z;
    }
    float area(int face) {
        int a=vertex(face,0),b=vertex(face,1),c=vertex(face,2),d=vertex(face,3);
        return area(a,b,c)+(primitive==QUADS?area(a,d,c):0);
    }
    // A second bloom or outline pass often submits exactly the same surface.
    long signature() {
        long h=count;
        for (int i=0;i<count;i+=Math.max(1,count/9)) {
            int v=vertex(i,0);
            h=31*h+Float.floatToIntBits(x(v));
            h=31*h+Float.floatToIntBits(y(v));
            h=31*h+Float.floatToIntBits(z(v));
        }
        return h;
    }
    // Make the selection once, then follow the same vertices through each pose.
    // Keep some spatially distributed small details as well as the largest surfaces.
    int[] select(int limit) {
        int n=Math.min(count,limit);
        int[] result=new int[n*4];
        if (count<=limit) {
            for (int i=0;i<n;i++) assign(result,i,i);
            return result;
        }
        long[] area=new long[count];
        for (int i=0;i<count;i++) area[i]=((long)Float.floatToIntBits(area(i))<<32)|i;
        Arrays.sort(area);
        int large=n-n/6;
        for (int i=0;i<large;i++) assign(result,i,(int)area[count-1-i]);
        for (int i=large;i<n;i++) assign(result,i,(int)area[(i-large)*(count-large)/(n-large)]);
        return result;
    }
    private void assign(int[] out,int slot,int face) {
        for (int k=0;k<4;k++) out[4*slot+k]=vertex(face,k);
    }
    int join(int first,int next) {
        if (primitive!=QUADS) return 0;
        int a=first*4,b=next*4;
        if (same(a+3,b) && same(a+2,b+1)) return 1;
        if (same(a+1,b) && same(a+2,b+3)) return 2;
        return 0;
    }
    boolean ribbons() {
        if (primitive!=QUADS || count<24) return false;
        int n=0;
        for (int i=0;i<Math.min(32,count-1);i++) if (join(i,i+1)!=0) n++;
        return n*4>=Math.min(32,count-1)*3;
    }
    // Resample runs of connected quads along their edges, without ever
    // bridging a gap from the end of one beam or ring to the start of another.
    int[] ribbons(int limit) {
        int[] out=new int[limit*4];
        int used=0;
        for (int first=0;first<count && used<limit;) {
            int end=first+1;
            int link=end<count?join(first,end):0;
            if (link!=0) while(end<count && join(end-1,end)==link) end++;
            int n=Math.min(end-first,Math.round((float)end*limit/count)-used);
            for (int i=0;i<n;i++) {
                int a=first+i*(end-first)/n,b=first+(i+1)*(end-first)/n-1;
                assign(out,used,a);
                out[4*used+2]=4*b+2;
                int edge=link==1?3:1;
                out[4*used+edge]=4*b+edge;
                used++;
            }
            first=end;
        }
        return Arrays.copyOf(out,4*used);
    }
}

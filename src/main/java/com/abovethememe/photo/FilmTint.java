package com.abovethememe.photo;

import java.nio.ByteBuffer;
import java.util.*;

/** Runs of identical face colours. Marker 2 is distinct from the old rest pose (0) and zlib (120). */
final class FilmTint {
    // The eyes pipeline adds RGB directly, whereas the recording stores straight alpha.
    static int light(int color) {
        int a=color>>>24;
        return 0xff000000|((color>>16&255)*a/255<<16)|((color>>8&255)*a/255<<8)|(color&255)*a/255;
    }
    static byte[] runs(List<FilmArt.Quad> faces) {
        return encode(faces.size(),i->faces.get(i).color());
    }
    static byte[] runs(int[] colors) {
        return encode(colors.length,i->colors[i]);
    }
    private static byte[] encode(int n,java.util.function.IntUnaryOperator at) {
        if (n==0) return new byte[0];
        var buffer=ByteBuffer.allocate(Math.min(48,n*6));
        int color=at.applyAsInt(0);
        for (int i=1;i<=n;i++) {
            int next=i==n?0:at.applyAsInt(i);
            if (i<n && color==next) continue;
            if (buffer.remaining()<6)
                buffer=ByteBuffer.allocate(Math.min(n*6,buffer.capacity()*2)).put(buffer.flip());
            buffer.putShort((short)i).putInt(color);
            color=next;
        }
        return Arrays.copyOf(buffer.array(),buffer.position());
    }
    static byte[] attach(byte[] xyz,byte[] runs,byte[] rest) {
        if (xyz==null || Arrays.equals(runs,rest)) return xyz;
        if (xyz.length+runs.length+3>FilmPose.MAX) return null;
        return ByteBuffer.allocate(xyz.length+runs.length+3).put((byte)2).putShort((short)runs.length)
                .put(runs).put(xyz).array();
    }
    static int offset(byte[] bytes,int faces) {
        if (bytes.length==0 || bytes.length>FilmPose.MAX) return -1;
        if (bytes[0]!=2) return 0;
        if (bytes.length<10) return -1;
        var buffer=ByteBuffer.wrap(bytes);
        int length=Short.toUnsignedInt(buffer.getShort(1));
        if (length%6!=0 || length>faces*6 || length+3>=bytes.length) return -1;
        int count=0;
        for (int i=3;i<length+3;i+=6) {
            int end=Short.toUnsignedInt(buffer.getShort(i));
            if (end<=count || end>faces) return -1;
            count=end;
        }
        return count==faces?length+3:-1;
    }
    static int[] colors(FilmPose.Base base,byte[] bytes) {
        int n=base.rest().length/12,offset=offset(bytes,n);
        if (offset<0) return null;
        var buffer=offset==0?ByteBuffer.wrap(base.tint()):ByteBuffer.wrap(bytes,3,offset-3);
        var result=new int[n];
        int first=0;
        while (buffer.hasRemaining()) {
            int end=Short.toUnsignedInt(buffer.getShort());
            Arrays.fill(result,first,end,buffer.getInt());
            first=end;
        }
        return result;
    }
    static int mix(int a,int b,float alpha) {
        if (a==b || alpha<=0) return a;
        if (alpha>=1) return b;
        int result=0;
        for (int shift=0;shift<32;shift+=8) {
            int start=(a>>>shift)&255;
            result|=Math.round(start+(((b>>>shift)&255)-start)*alpha)<<shift;
        }
        return result;
    }
}

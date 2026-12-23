package com.abovethememe.photo;

import java.util.*;

/** Repeated UV islands share the high resolution part of a bounded material atlas. */
final class FilmSwatches {
    record Tile(int source,int x,int y,int width,int height) {}
    private record Island(int a,int b,int c,int d,int mask) {}
    private static int uv(FilmGeometry data,int v) {
        return (FilmArt.fixed(data.u(v),FilmUv.UNIT)<<16)|(FilmArt.fixed(data.w(v),FilmUv.UNIT)&65535);
    }
    static List<Tile> pack(FilmGeometry data,int[] vertices,short[] mapped,boolean fx) {
        int n=vertices.length/4;
        var groups=new LinkedHashMap<Island,Integer>();
        int[] group=new int[n];
        float[] weights=new float[n];
        Integer[] first=new Integer[n];
        for (int i=0;i<n;i++) {
            int a=vertices[4*i],b=vertices[4*i+1],c=vertices[4*i+2],d=vertices[4*i+3];
            // Procedural materials sometimes encode the selected channel in vertex alpha.
            var key=new Island(uv(data,a),uv(data,b),uv(data,c),uv(data,d),fx?0:data.colour(a)>>>24);
            int id=groups.computeIfAbsent(key,k->groups.size());
            group[i]=id;
            if (first[id]==null) first[id]=i;
            weights[id]+=(float)Math.sqrt(data.area(a/4));
        }
        int size=fx?96:192;
        var order=new Integer[groups.size()];
        Arrays.setAll(order,i->i);
        Arrays.sort(order,Comparator.comparingDouble(i->-weights[i]));
        var tiles=new Tile[order.length];
        for (int i=0;i<order.length;i++) {
            int x,y,w,h;
            if (!fx && i<6) {
                w=64;h=48;x=i%3*w;y=i/3*h;
            } else if (!fx) {
                w=h=6;x=(i-6)%32*w;y=96+(i-6)/32*h;
            } else {
                w=h=size/(int)Math.ceil(Math.sqrt(order.length));
                x=i%(size/w)*w;y=i/(size/w)*h;
            }
            tiles[order[i]]=new Tile(first[order[i]],x,y,w,h);
        }
        for (int i=0;i<mapped.length/8;i++) {
            var tile=tiles[group[i%n]];
            for (int k=0;k<4;k++) {
                float x=tile.x+(k==1||k==2?tile.width-.5f:.5f);
                float y=tile.y+(k>=2?tile.height-.5f:.5f);
                mapped[i*8+2*k]=FilmArt.fixed(x/size,FilmUv.UNIT);
                mapped[i*8+2*k+1]=FilmArt.fixed(y/size,FilmUv.UNIT);
            }
        }
        return List.of(tiles);
    }
}

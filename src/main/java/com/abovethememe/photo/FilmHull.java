package com.abovethememe.photo;

import java.util.*;

/** Intersect three pairs of orthographic silhouettes. Greedy rectangles retain the original view UVs. */
final class FilmHull {
    private final int n;
    private final float center,height,span;
    private final boolean[] volume;
    private final List<FilmArt.Ink> views;
    private final List<FilmArt.Quad> faces=new ArrayList<>();

    private FilmHull(int n,List<FilmArt.Ink> views,float center,float height,float span) {
        this.n=n;this.views=views;this.center=center;this.height=height;this.span=span;
        volume=new boolean[n*n*n];
        Arrays.fill(volume,true);
    }
    static FilmArt build(String label,int shape,List<FilmArt.Ink> views,float center,float height,float span) {
        if (views.size()!=6 || !(span>0 && span<60)) return null;
        for (int n=views.get(0).width()/2;n>=8;n/=2) {
            var hull=new FilmHull(n,views,center,height,span);
            for (int s=0;s<3;s++) hull.carve(s==2?4:s);
            if (!hull.surface()) continue;
            if (!hull.faces.isEmpty()) return new FilmArt(label,shape,views,List.of(new FilmArt.Frame(0,hull.faces)));
            break;
        }
        // A paper-thin object can be invisible in two projections. Keep its largest visible image.
        int best=-1,count=0;
        for (int s=0;s<views.size();s++) {
            int pixels=0;
            for (int value:views.get(s).rgba()) if ((value>>>24)>=32) pixels++;
            if (pixels>count) { best=s;count=pixels; }
        }
        if (best<0) return null;
        var hull=new FilmHull(2,List.of(views.get(best)),center,height,span);
        hull.quad(best,0,0,0,1,2,2);
        return new FilmArt(label,shape,hull.views,List.of(new FilmArt.Frame(0,hull.faces)));
    }
    static FilmArt icon(String label,FilmArt.Ink ink) {
        for (int value:ink.rgba()) if ((value>>>24)>=32) {
            var hull=new FilmHull(2,List.of(ink),.5f,.5f,1);
            hull.quad(0,0,0,0,1,2,2);
            return new FilmArt(label,1,hull.views,List.of(new FilmArt.Frame(0,hull.faces)));
        }
        return null;
    }
    // Coordinates in each camera's frame, left to right, bottom to top, near to far.
    private static int axis(int s,int axis,int u,int v,int d,int edge) {
        return switch (axis) {
            case 0 -> switch (s) { case 1 -> edge-d; case 2 -> edge-u; case 3 -> d; default -> u; };
            case 1 -> switch (s) { case 4 -> edge-d; case 5 -> d; default -> v; };
            default -> switch (s) {
                case 0 -> edge-d; case 1 -> edge-u; case 2 -> d;
                case 3 -> u; case 4 -> edge-v; default -> v;
            };
        };
    }
    private int index(int s,int u,int v,int d) {
        return axis(s,0,u,v,d,n-1)+n*(axis(s,1,u,v,d,n-1)+n*axis(s,2,u,v,d,n-1));
    }
    private boolean ink(int s,int u,int v) {
        var ink=views.get(s);
        int k=ink.width()/n;
        for (int y=0;y<k;y++) for (int x=0;x<k;x++)
            if ((ink.rgba()[(ink.height()-1-v*k-y)*ink.width()+u*k+x]>>>24)>=32) return true;
        return false;
    }
    private void carve(int s) {
        for (int v=0;v<n;v++) for (int u=0;u<n;u++) {
            if (ink(s,u,v) || (s==4?ink(5,u,n-1-v):ink(s+2,n-1-u,v))) continue;
            for (int d=0;d<n;d++) volume[index(s,u,v,d)]=false;
        }
    }
    private boolean surface() {
        var mask=new boolean[n*n];
        for (int s=0;s<6;s++) for (int d=0;d<n;d++) {
            for (int v=0;v<n;v++) for (int u=0;u<n;u++)
                mask[v*n+u]=volume[index(s,u,v,d)] && (d==0 || !volume[index(s,u,v,d-1)]);
            for (int v=0;v<n;v++) for (int u=0;u<n;u++) {
                if (!mask[v*n+u]) continue;
                int end=u+1,top=v+1;
                while (end<n && mask[v*n+end]) end++;
                more: while (top<n) {
                    for (int x=u;x<end;x++) if (!mask[top*n+x]) break more;
                    top++;
                }
                if (faces.size()>=FilmArt.QUADS) return false;
                quad(s,s,u,v,d,end,top);
                for (int y=v;y<top;y++) Arrays.fill(mask,y*n+u,y*n+end,false);
            }
        }
        return true;
    }
    private void quad(int s,int layer,int left,int bottom,int depth,int right,int top) {
        var points=new short[20];
        for (int j=0;j<4;j++) {
            int u=j==0 || j==3?left:right,v=j<2?bottom:top;
            for (int a=0;a<3;a++) points[j*5+a]=FilmArt.fixed((a==1?height:center)+
                    (axis(s,a,u,v,depth,n)/(float)n-.5f)*span,512);
            points[j*5+3]=FilmArt.fixed(u/(float)n,16384);
            points[j*5+4]=FilmArt.fixed(1-v/(float)n,16384);
        }
        faces.add(new FilmArt.Quad(layer,-1,points));
    }
}

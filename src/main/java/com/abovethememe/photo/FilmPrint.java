package com.abovethememe.photo;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A persistent layout for one draw, separated from its moving points. */
final class FilmPrint {
    private final int count,slots;
    private final int[] selected;
    private final short[] uv;
    private final boolean ribbons,baked,fx;
    FilmAtlas.Layer layer;
    private boolean combined;

    FilmPrint(ResourceLocation texture,FilmGeometry source,FilmPaint material,boolean fx,int limit) {
        this.fx=fx;
        count=source.count;
        ribbons=fx && source.ribbons();
        slots=fx?limit:Math.min(limit,count);
        selected=ribbons?source.ribbons(slots):source.select(slots);
        uv=new short[slots*8];
        FilmArt.Ink paint=null;
        if (material.custom() && source.primitive==FilmGeometry.QUADS) {
            paint=material.bake(source,selected,uv,fx);
        }
        baked=paint!=null;
        if (!baked) {
            for (int j=0;j<slots*4;j++) {
                int v=selected[j%selected.length];
                uv[j*2]=FilmArt.fixed(source.u(v),FilmUv.UNIT);
                uv[j*2+1]=FilmArt.fixed(source.w(v),FilmUv.UNIT);
            }
        }
        layer=texture.equals(FilmAtlas.WHITE.texture())?FilmAtlas.WHITE:new FilmAtlas.Layer(texture,null,paint);
    }
    int size() { return slots; }
    void highlights(FilmGeometry source,FilmPaint material) {
        if (combined || !baked || fx || count!=source.count || !material.additive()) return;
        combined=true;
        var halo=material.bake(source,selected,new short[uv.length],false);
        var base=layer.paint();
        if (halo==null || halo.rgba().length!=base.rgba().length) return;
        var pixels=base.rgba().clone();
        for (int i=0;i<pixels.length;i++) {
            int a=pixels[i],b=halo.rgba()[i];
            if ((a>>>24)==0) continue;
            for (int shift=0;shift<=16;shift+=8) {
                int value=(a>>shift&255)+(b>>shift&255);
                pixels[i]=(pixels[i]&~(255<<shift))|(Math.min(255,value)<<shift);
            }
        }
        layer=new FilmAtlas.Layer(layer.texture(),null,new FilmArt.Ink(base.width(),base.height(),pixels,true,false));
    }
    boolean compatible(FilmGeometry source) {
        return count==source.count || fx;
    }
    List<FilmArt.Quad> stamp(FilmGeometry source,Matrix4f space) {
        int[] picks=source.count==count?selected:ribbons?source.ribbons(slots):source.select(slots);
        var points=new ArrayList<FilmArt.Quad>(slots);
        var pos=new Vector3f();
        for (int face=0;face<slots;face++) {
            short[] xyz=new short[20];
            boolean present=face*4<picks.length;
            int colour=0;
            if (present) {
                colour=baked && !fx?-1:source.colour(picks[face*4]);
                if (baked && fx) {
                    // The portable renderer uses alpha blending in place of additive light.
                    int a=colour>>>24;
                    colour=(Math.min(253,layer.paint().additive()?a*3:a)<<24)|(colour&0xffffff);
                }
            }
            for (int k=0;k<4;k++) {
                int index=face*4+k,offset=k*5;
                if (present) {
                    int v=picks[index];
                    space.transformPosition(source.x(v),source.y(v),source.z(v),pos);
                    if (!pos.isFinite() || Math.abs(pos.x)>64 || Math.abs(pos.y)>64 || Math.abs(pos.z)>64) colour=0;
                    xyz[offset]=FilmArt.fixed(pos.x,512);
                    xyz[offset+1]=FilmArt.fixed(pos.y,512);
                    xyz[offset+2]=FilmArt.fixed(pos.z,512);
                }
                // Animated atlas offsets are not part of the shape.
                xyz[offset+3]=!baked && present && !fx?FilmArt.fixed(source.u(picks[index]),FilmUv.UNIT):uv[index*2];
                xyz[offset+4]=!baked && present && !fx?FilmArt.fixed(source.w(picks[index]),FilmUv.UNIT):uv[index*2+1];
            }
            points.add(new FilmArt.Quad(0,colour,xyz));
        }
        return points;
    }
}

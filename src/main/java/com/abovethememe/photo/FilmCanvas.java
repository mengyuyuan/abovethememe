package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.*;
import java.nio.ByteBuffer;

final class FilmCanvas {
    static boolean coloured(VertexFormat format) {
        return format.getElements().contains(DefaultVertexFormat.ELEMENT_COLOR)
                && !format.getElements().contains(DefaultVertexFormat.ELEMENT_UV0);
    }
    private static final BufferBuilder tiles=new BufferBuilder(96*1024);
    static FilmGeometry read(ByteBuffer data,VertexFormat format,int count,int mode) {
        int at=0,rgba=-1,uv=-1;
        for (var e:format.getElements()) {
            if (at==0 && !e.equals(DefaultVertexFormat.ELEMENT_POSITION)) return null;
            if (e.equals(DefaultVertexFormat.ELEMENT_COLOR)) rgba=at;
            if (e.equals(DefaultVertexFormat.ELEMENT_UV0)) uv=at;
            at+=e.getByteSize();
        }
        if (uv<0 && rgba<0) return null;
        return new FilmGeometry(data,format.getVertexSize(),rgba,uv,count,mode);
    }
    static void begin() { tiles.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY); }
    static void upload(VertexBuffer vbo) { vbo.upload(tiles.end()); }
    static void vertex(FilmGeometry source,int v,float x,float y,boolean fx) {
        int pos=v*source.stride;
        var bytes=source.bytes;
        int rgba=fx?-1:source.colour(v);
        tiles.vertex(x,y,-1).color(rgba>>16&255,rgba>>8&255,rgba&255,rgba>>>24).uv(source.u(v),source.w(v))
                .overlayCoords(bytes.getShort(pos+24),bytes.getShort(pos+26)).uv2(bytes.getShort(pos+28),bytes.getShort(pos+30))
                .normal(bytes.get(pos+32)/127f,bytes.get(pos+33)/127f,bytes.get(pos+34)/127f).endVertex();
    }
}

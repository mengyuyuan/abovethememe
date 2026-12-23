package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.*;
import java.nio.ByteBuffer;

final class FilmCanvas {
    static boolean coloured(VertexFormat format) {
        return format.contains(VertexFormatElement.COLOR) && !format.contains(VertexFormatElement.UV0);
    }
    private static final ByteBufferBuilder pool=new ByteBufferBuilder(96*1024);
    private static BufferBuilder tiles;
    static FilmGeometry read(ByteBuffer data,VertexFormat format,int count,int mode) {
        if (format.getOffset(VertexFormatElement.POSITION)!=0 ||
                !format.contains(VertexFormatElement.UV0) && !format.contains(VertexFormatElement.COLOR)) return null;
        return new FilmGeometry(data,format.getVertexSize(),format.getOffset(VertexFormatElement.COLOR),
                format.getOffset(VertexFormatElement.UV0),count,mode);
    }
    static void begin() { tiles=new BufferBuilder(pool,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY); }
    static void upload(VertexBuffer vbo) { vbo.upload(tiles.buildOrThrow()); }
    static void vertex(FilmGeometry source,int v,float x,float y,boolean fx) {
        int pos=v*source.stride;
        var bytes=source.bytes;
        int rgba=fx?-1:source.colour(v);
        tiles.addVertex(x,y,-1).setColor(rgba>>16&255,rgba>>8&255,rgba&255,rgba>>>24).setUv(source.u(v),source.w(v))
                .setUv1(bytes.getShort(pos+24),bytes.getShort(pos+26)).setUv2(bytes.getShort(pos+28),bytes.getShort(pos+30))
                .setNormal(bytes.get(pos+32)/127f,bytes.get(pos+33)/127f,bytes.get(pos+34)/127f);
    }
}

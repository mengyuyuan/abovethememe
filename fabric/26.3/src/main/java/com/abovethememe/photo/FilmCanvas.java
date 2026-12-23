package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.rendertype.RenderType;

/** RenderPearl finishes the vertex builder after its feature group submitted the material. */
public final class FilmCanvas {
    static boolean coloured(VertexFormat format) {
        boolean colour=false;
        for (var element:format.getElements()) {
            if (DefaultVertexFormat.UV0_SEMANTIC_NAME.equals(element.name())) return false;
            if (DefaultVertexFormat.COLOR_SEMANTIC_NAME.equals(element.name())) colour=true;
        }
        return colour;
    }
    public interface Target { void above$photoMaterial(RenderType type); }

    static FilmGeometry read(ByteBuffer data,VertexFormat format,int count,int mode) {
        int position=-1,rgba=-1,uv=-1;
        for (var element:format.getElements()) {
            String name=element.name();
            if (DefaultVertexFormat.POSITION_SEMANTIC_NAME.equals(name)) position=element.offset();
            if (DefaultVertexFormat.COLOR_SEMANTIC_NAME.equals(name)) rgba=element.offset();
            if (DefaultVertexFormat.UV0_SEMANTIC_NAME.equals(name)) uv=element.offset();
        }
        if (position!=0 || uv<0 && rgba<0) return null;
        return new FilmGeometry(data,format.getVertexSize(),rgba,uv,count,mode);
    }
}

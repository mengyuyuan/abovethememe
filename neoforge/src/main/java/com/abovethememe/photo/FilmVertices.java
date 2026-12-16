package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.*;
import java.util.List;

final class FilmVertices implements VertexConsumer {
    private final List<FilmArt.Quad> faces;
    private final short[] points=new short[20];
    private int index,color=-1,material;
    void layer(int layer) { finish(); material=layer; }
    private boolean open;
    FilmVertices(List<FilmArt.Quad> faces) { this.faces=faces; }

    void finish() {
        if (!open) return;
        open=false;
        if (++index==4) {
            if (faces!=null && faces.size()<FilmArt.QUADS) faces.add(new FilmArt.Quad(material,color,points.clone()));
            index=0;
        }
    }
    @Override public VertexConsumer addVertex(float x,float y,float z) {
        finish();
        open=true;
        points[index*5]=FilmArt.fixed((float)x,512);
        points[index*5+1]=FilmArt.fixed((float)y,512);
        points[index*5+2]=FilmArt.fixed((float)z,512);
        return this;
    }
    @Override public VertexConsumer setUv(float u,float v) {
        points[index*5+3]=FilmArt.fixed(u,16384);
        points[index*5+4]=FilmArt.fixed(v,16384);
        return this;
    }
    @Override public VertexConsumer setColor(int r,int g,int b,int a) {
        color=a<<24|r<<16|g<<8|b;
        return this;
    }
    @Override public VertexConsumer setNormal(float x,float y,float z) { return this; }
    @Override public VertexConsumer setUv1(int u,int v) { return this; }
    @Override public VertexConsumer setUv2(int u,int v) { return this; }
    static void draw(VertexConsumer v,PoseStack pose,float x,float y,float z,int rgb,float u,float w,int light,
                     float nx,float ny,float nz) {
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        v.addVertex(pose.last().pose(),x,y,z).setColor(r,g,b,rgb>>>24).setUv(u,w)
                .setOverlay(overlay).setLight(light).setNormal(pose.last(),nx,ny,nz);
    }
}

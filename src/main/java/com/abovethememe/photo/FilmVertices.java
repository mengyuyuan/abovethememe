package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.*;
import java.util.List;

final class FilmVertices extends FilmFaces implements VertexConsumer {
    FilmVertices(List<FilmArt.Quad> faces) { super(faces); }
    @Override public VertexConsumer vertex(double x,double y,double z) {
        finish();
        open=true;
        points[index*5]=FilmArt.fixed((float)x,512);
        points[index*5+1]=FilmArt.fixed((float)y,512);
        points[index*5+2]=FilmArt.fixed((float)z,512);
        return this;
    }
    @Override public VertexConsumer uv(float u,float v) {
        points[index*5+3]=FilmArt.fixed(u,16384);
        points[index*5+4]=FilmArt.fixed(v,16384);
        return this;
    }
    @Override public VertexConsumer color(int r,int g,int b,int a) {
        color=a<<24|r<<16|g<<8|b;
        return this;
    }
    @Override public VertexConsumer normal(float x,float y,float z) { return this; }
    @Override public VertexConsumer overlayCoords(int u,int v) { return this; }
    @Override public VertexConsumer uv2(int u,int v) { return this; }
    @Override public void endVertex() { finish(); }
    @Override public void defaultColor(int r,int g,int b,int a) {}
    @Override public void unsetDefaultColor() {}
    static void draw(VertexConsumer v,PoseStack pose,float x,float y,float z,int rgb,float u,float w,int light,
                     float nx,float ny,float nz) {
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        v.vertex(pose.last().pose(),x,y,z).color(r,g,b,rgb>>>24).uv(u,w)
                .overlayCoords(overlay).uv2(light).normal(pose.last().normal(),nx,ny,nz).endVertex();
    }
}

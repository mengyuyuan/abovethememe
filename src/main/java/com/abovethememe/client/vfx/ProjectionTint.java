package com.abovethememe.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Preserve the source UVs and light while tinting the projected strike silver-blue. */
record ProjectionTint(VertexConsumer out, float opacity) implements VertexConsumer {
    public VertexConsumer vertex(double x,double y,double z) { out.vertex(x,y,z); return this; }
    public VertexConsumer color(int r,int g,int b,int a) {
        out.color((r*3+110)/4,(g*3+215)/4,(b*3+255)/4,(int)(a*opacity));
        return this;
    }
    public VertexConsumer uv(float u,float v) { out.uv(u,v); return this; }
    public VertexConsumer overlayCoords(int u,int v) { out.overlayCoords(u,v); return this; }
    public VertexConsumer uv2(int u,int v) { out.uv2(u,v); return this; }
    public VertexConsumer normal(float x,float y,float z) { out.normal(x,y,z); return this; }
    public void endVertex() { out.endVertex(); }
    public void defaultColor(int r,int g,int b,int a) { out.defaultColor(r,g,b,(int)(a*opacity)); }
    public void unsetDefaultColor() { out.unsetDefaultColor(); }
}

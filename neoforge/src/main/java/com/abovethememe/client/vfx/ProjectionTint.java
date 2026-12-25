package com.abovethememe.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Preserve the source UVs and light while tinting the projected strike silver-blue. */
record ProjectionTint(VertexConsumer out, float opacity) implements VertexConsumer {
    public VertexConsumer addVertex(float x,float y,float z) { out.addVertex(x,y,z); return this; }
    public VertexConsumer setColor(int r,int g,int b,int a) {
        out.setColor((r*3+110)/4,(g*3+215)/4,(b*3+255)/4,(int)(a*opacity));
        return this;
    }
    public VertexConsumer setUv(float u,float v) { out.setUv(u,v); return this; }
    public VertexConsumer setUv1(int u,int v) { out.setUv1(u,v); return this; }
    public VertexConsumer setUv2(int u,int v) { out.setUv2(u,v); return this; }
    public VertexConsumer setNormal(float x,float y,float z) { out.setNormal(x,y,z); return this; }
}

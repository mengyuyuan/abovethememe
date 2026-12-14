package com.abovethememe.client.egg;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;

/** Read the baked model's UVs once. Works with mirrored faces and non-player texture layouts. */
final class HeadUV implements VertexConsumer {
    private final CheekMesh mesh = new CheekMesh();
    private float x, y, z, u, v;

    static CheekMesh capture(ModelPart.Cube cube) {
        HeadUV read = new HeadUV();
        cube.compile(new PoseStack().last(), read, 0, 0, 1, 1, 1, 1);
        return read.mesh;
    }

    @Override public VertexConsumer vertex(double x, double y, double z) {
        this.x = (float)x * 16;
        this.y = (float)y * 16;
        this.z = (float)z * 16;
        return this;
    }

    @Override public VertexConsumer uv(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override public VertexConsumer normal(float nx, float ny, float nz) {
        mesh.corner(x, y, z, u, v, nx, nz);
        return this;
    }

    @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
    @Override public VertexConsumer uv2(int u, int v) { return this; }
    @Override public void endVertex() {}
    @Override public void defaultColor(int r, int g, int b, int a) {}
    @Override public void unsetDefaultColor() {}
}

package com.abovethememe.client.slice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;

/** The fluid renderer emits section-local block vertices. Move them into the player's render pose. */
final class FluidVertices implements VertexConsumer {
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final float x0,y0,z0;
    private final int dye;
    private final boolean lava;
    float top;
    FluidVertices(VertexConsumer out, PoseStack.Pose pose, BlockPos origin, int dye, boolean lava) {
        this.out=out;
        this.pose=pose;
        this.dye=dye;
        this.lava=lava;
        x0=(origin.getX() & 15)+.5f;
        y0=origin.getY() & 15;
        z0=(origin.getZ() & 15)+.5f;
    }

    private int tint(int color,int shift) {
        return dye<0 ? color : (color*2+((dye>>shift)&255)*3)/5;
    }

    @Override public VertexConsumer vertex(double x,double y,double z) {
        float height=(float)y-y0;
        top=Math.max(top,height);
        out.vertex(pose.pose(),(float)x-x0,height,(float)z-z0);
        return this;
    }

    @Override public VertexConsumer color(int r,int g,int b,int a) {
        out.color(tint(r,16),tint(g,8),tint(b,0),lava ? a : Math.min(a,192));
        return this;
    }
    @Override public VertexConsumer uv(float u,float v) {
        out.uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY);
        return this;
    }
    @Override public VertexConsumer overlayCoords(int u,int v) { return this; }
    @Override public VertexConsumer uv2(int u,int v) {
        out.uv2(lava ? LightTexture.FULL_BRIGHT : u | (v<<16));
        return this;
    }
    @Override public VertexConsumer normal(float x,float y,float z) {
        out.normal(pose.normal(),x,y,z);
        return this;
    }
    @Override public void endVertex() { out.endVertex(); }
    @Override public void defaultColor(int r,int g,int b,int a) { out.defaultColor(r,g,b,a); }
    @Override public void unsetDefaultColor() { out.unsetDefaultColor(); }
}

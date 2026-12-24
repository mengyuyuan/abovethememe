package com.abovethememe.port;

import com.mojang.blaze3d.vertex.*;

/** A batch owns its current builder until it is submitted or aborted. */
public final class Meshes {
    private static BufferBuilder active;
    public static BufferBuilder begin(VertexFormat.Mode mode, VertexFormat format) {
        abort();
        return active = Tesselator.getInstance().begin(mode,format);
    }
    public static boolean building(BufferBuilder builder) { return builder!=null && builder==active; }
    public static MeshData end(BufferBuilder builder) {
        if (active == builder) active = null;
        return builder.build();
    }
    public static void abort() {
        if (active == null) return;
        BufferBuilder batch = active;
        active = null;
        try (var abandoned = batch.build()) {
            // Last batch failed before upload.
        } catch (IllegalStateException broken) {
            Tesselator.getInstance().clear();
        }
    }
    public static VertexConsumer vertex(VertexConsumer target,double x,double y,double z) {
        return target.addVertex((float)x,(float)y,(float)z);
    }
    public static VertexConsumer vertex(VertexConsumer target,org.joml.Matrix4f pose,double x,double y,double z) {
        return target.addVertex(pose,(float)x,(float)y,(float)z);
    }

    public static VertexConsumer normal(VertexConsumer target,org.joml.Matrix3f transform,float x,float y,float z) {
        var normal = transform.transform(x,y,z,new org.joml.Vector3f()).normalize();
        return target.setNormal(normal.x,normal.y,normal.z);
    }
    public static void preview(net.minecraft.client.gui.GuiGraphics graphics, int x, int bottom, int scale,
                               float dx,float dy,net.minecraft.world.entity.LivingEntity living) {
        float height = living.getBbHeight();
        if (com.abovethememe.client.gui.TraitSeverScreen.isRenderingEntityPreview()
                && com.abovethememe.client.dayun.Flat2dPose.flatPortrait(living))
            height = living.getType().getHeight();
        int half = Math.max(1,Math.round(height*scale/2));
        int width = Math.max(scale,Math.round(living.getBbWidth()*scale));
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(
                graphics,x-width,bottom-2*half-16,x+width,bottom+16,scale,
                (height-living.getBbHeight())*.5f,x-dx,bottom-half-dy,living);
    }
}

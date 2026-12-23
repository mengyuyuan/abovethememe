package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.DayunFlatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Render bridge for both the live vehicle and recorded photo frames. */
public class DayunFlatRenderer extends EntityRenderer<DayunFlatEntity> {
    // The same physical strip leaks through to the street. Depth testing stays on:
    // the other side of the wall must reveal nothing, even in the paper view.
    private static final RenderType REFLECTOR = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"textures/misc/white.png"));

    static void reflect(PoseStack.Pose pose, MultiBufferSource buffers, float time) {
        VertexConsumer out = buffers.getBuffer(REFLECTOR);
        float glint = 1.28f*Mth.sin(time*.14f);
        strip(out,pose,-1.19f,1.19f,.031f,.11f,0x120e0c,108);
        for (int i=0; i<8; i++) {
            float x = (i-3.5f)*.29f;
            float light = Math.max(0,1-Math.abs(glint-x)*1.75f);
            boolean red = (i&1)==0;
            strip(out,pose,x-.17f,x+.17f,.033f,.19f,red?0xff2109:0xffc987,(int)(12+43*light));
            strip(out,pose,x-.136f,x+.136f,.036f,.065f,red?0xc52d15:0xe2ceab,(int)(165+83*light));
            strip(out,pose,x-.129f,x+.129f,.038f,.022f,red?0xff7041:0xfff9e8,(int)(96+156*light));
        }
        strip(out,pose,glint-.21f,glint+.21f,.041f,.012f,0xfff2cf,187);
    }

    private static void strip(VertexConsumer out, PoseStack.Pose pose, float left, float right,
                              float y, float z, int color, int alpha) {
        corner(out,pose,left, y, z,color,alpha);
        corner(out,pose,right,y, z,color,alpha);
        corner(out,pose,right,y,-z,color,alpha);
        corner(out,pose,left, y,-z,color,alpha);
    }

    private static void corner(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z,
                               int rgb, int a) {
        point(out, pose, x, y, z, .5f, .5f, rgb, a);
    }

    static void point(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z,
                      float u, float v, int rgb, int a) {
        int r=rgb>>16, g=(rgb>>8)&255, b=rgb&255;
        Meshes.normal(Meshes.vertex(out,pose.pose(),x,y,z).setColor(r,g,b,a).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0),pose.normal(),0,1,0);
    }

    public DayunFlatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(DayunFlatEntity entity) {
        return DayunPlane.texture(entity.getAttachedFace());
    }

    @Override
    public void render(DayunFlatEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        DayunPlane.draw(entity.getAttachedFace(), Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot()),
                entity.isApproaching(), entity.getBuckTelegraph() > 0, entity.isTamed(), entity.tickCount + partialTick,
                poseStack, buffer, entity, partialTick);
    }

    public static void draw(Direction face, float yaw, boolean approaching, boolean buck, boolean tamed, float age,
                            PoseStack poseStack, MultiBufferSource buffer) {
        DayunPlane.draw(face, yaw, approaching, buck, tamed, age, poseStack, buffer, null, 0);
    }
}

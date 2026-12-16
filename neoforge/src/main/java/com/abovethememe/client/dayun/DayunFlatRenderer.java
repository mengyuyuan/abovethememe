package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.entity.DayunFlatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders the Direction-B Overworld 2D-layer Dayun flat sticker using crisp 128x64 artwork.
 * Only the moving reflector is visible to 3D players during an approach. The body flashes orange on rodeo buck telegraph and emerald when tamed.
 */
public class DayunFlatRenderer extends EntityRenderer<DayunFlatEntity> {
    private static final ResourceLocation FLAT_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/entity/dayun_flat.png");

    // The same physical strip leaks through to the street. Depth testing stays on:
    // the other side of the wall must reveal nothing, even in the paper view.
    private static final RenderType REFLECTOR = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"textures/misc/white.png"));

    private static void reflect(PoseStack.Pose pose, MultiBufferSource buffers, float time) {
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
        int r=rgb>>16, g=(rgb>>8)&255, b=rgb&255;
        Meshes.normal(Meshes.vertex(out,pose.pose(),x,y,z).setColor(r,g,b,a).setUv(.5f,.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0),pose.normal(),0,1,0);
    }

    public DayunFlatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(DayunFlatEntity entity) {
        return FLAT_TEX;
    }

    @Override
    public void render(DayunFlatEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        draw(entity.getAttachedFace(),Mth.rotLerp(partialTick,entity.yRotO,entity.getYRot()),entity.isApproaching(),
                entity.getBuckTelegraph()>0,entity.isTamed(),entity.tickCount+partialTick,poseStack,buffer);
    }

    public static void draw(Direction face,float yaw,boolean approaching,boolean buck,boolean tamed,float age,
                            PoseStack poseStack,MultiBufferSource buffer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        boolean viewerIs2d = Flat2dCapabilityProvider.get(mc.player)
                .map(IFlat2dCapability::is2d)
                .orElse(false);
        boolean showBody = viewerIs2d || mc.player.isSpectator();
        if (!showBody && !approaching) {
            return;
        }

        poseStack.pushPose();
        try {
            if (!approaching) poseStack.translate(0.0f, 0.03f, 0.0f);
            switch (face) {
                case NORTH -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
                case SOUTH -> poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                case WEST -> poseStack.mulPose(Axis.ZP.rotationDegrees(90.0f));
                case EAST -> poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0f));
                case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                case UP -> {}
            }
            if (approaching && face.getAxis()!=Direction.Axis.Y)
                yaw = face.getAxis()==Direction.Axis.X ? 0 : 90;
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw + 90.0f));

            if (approaching) reflect(poseStack.last(),buffer,age);
            if (!showBody) return;

            int r = 255, g = 255, b = 255;
            if (buck && ((int)age / 2) % 2 == 0) {
                r = 255;
                g = 175;
                b = 65;
            } else if (tamed) {
                r = 140;
                g = 255;
                b = 175;
            }

            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(FLAT_TEX));
            PoseStack.Pose pose = poseStack.last();
            Matrix4f m4 = pose.pose();
            Matrix3f m3 = pose.normal();

            float hx = 1.25f;
            float hz = 0.65f;
            Meshes.normal(Meshes.vertex(vc, m4, -hx, 0.02f, hz).setColor(r, g, b, 255).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
            Meshes.normal(Meshes.vertex(vc, m4, hx, 0.02f, hz).setColor(r, g, b, 255).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
            Meshes.normal(Meshes.vertex(vc, m4, hx, 0.02f, -hz).setColor(r, g, b, 255).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
            Meshes.normal(Meshes.vertex(vc, m4, -hx, 0.02f, -hz).setColor(r, g, b, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
        } finally {
            poseStack.popPose();
        }
    }
}

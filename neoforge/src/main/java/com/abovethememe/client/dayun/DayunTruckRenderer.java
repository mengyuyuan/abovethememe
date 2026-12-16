package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.entity.DayunTruckEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Cab-over six-wheeler. The same chassis, cab and running gear stay visible throughout the fold. */
public class DayunTruckRenderer extends EntityRenderer<DayunTruckEntity> {
    private static final ResourceLocation ATLAS_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"textures/entity/dayun_assembly.png");
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft","textures/misc/white.png");

    public DayunTruckRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=1.5f;
    }

    @Override public ResourceLocation getTextureLocation(DayunTruckEntity entity) { return ATLAS_TEX; }

    @Override public boolean shouldRender(DayunTruckEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z) {
        return entity.shouldRender(x,y,z) && frustum.isVisible(entity.getBoundingBox().inflate(3.6,2.0,3.6));
    }

    @Override public void render(DayunTruckEntity entity, float yaw, float partial,
                                  PoseStack poses, MultiBufferSource buffers, int light) {
        var viewer=net.minecraft.client.Minecraft.getInstance().getCameraEntity();
        draw(com.abovethememe.core.dayun.DayunPose.live(entity,partial),Mth.rotLerp(partial,entity.yRotO,entity.getYRot()),
                viewer==null || viewer.distanceToSqr(entity)<38*38,poses,buffers,light);
        super.render(entity,yaw,partial,poses,buffers,light);
    }

    public static void draw(com.abovethememe.core.dayun.DayunPose truck,float yaw,boolean detail,
                            PoseStack poses,MultiBufferSource buffers,int light) {
        poses.pushPose();
        try {
            poses.mulPose(Axis.YP.rotationDegrees(-yaw));
            int state=truck.state();
            int quiet=truck.quiet();
            float phase=truck.phase();
            if (state==DayunTruckEntity.STATE_FOLD_INTO_2D) {
                float fold=DayunMotion.smooth(truck.ticks()/DayunMotion.FOLD_TICKS);
                poses.scale(1+.12f*fold,1-.986f*fold,1+.12f*fold);
            }
            var mesh=new DayunRig(poses,buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS_TEX)),light,truck,detail);
            mesh.render();
            if (quiet<=12 && phase<.22f && state!=DayunTruckEntity.STATE_FOLD_INTO_2D) {
                var rays=buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
                poses.translate(0,.81,2.84);
                float intensity=.17f*(1-phase/.22f);
                if (quiet>0) intensity*=1-quiet/13f;
                drawLightBeam(rays,poses.last(),-.88f,6.5f,intensity);
                drawLightBeam(rays,poses.last(), .88f,6.5f,intensity);
            }
        } finally {
            poses.popPose();
        }
    }

    private static void drawLightBeam(VertexConsumer vc, PoseStack.Pose pose, float cx, float len, float alpha) {
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();
        int a0 = (int) (255 * alpha);
        int a1 = 0;
        // Horizontal and vertical crossed additive-look volumetric quad
        Meshes.normal(Meshes.vertex(vc, m4, cx - 0.15f, -0.12f, 0.0f).setColor(255, 245, 160, a0).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
        Meshes.normal(Meshes.vertex(vc, m4, cx + 0.15f, -0.12f, 0.0f).setColor(255, 245, 160, a0).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
        Meshes.normal(Meshes.vertex(vc, m4, cx + 1.05f, -0.45f, len).setColor(255, 240, 140, a1).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);
        Meshes.normal(Meshes.vertex(vc, m4, cx - 1.05f, -0.45f, len).setColor(255, 240, 140, a1).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 0, 1, 0);

        Meshes.normal(Meshes.vertex(vc, m4, cx, -0.18f, 0.0f).setColor(255, 245, 160, a0).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 1, 0, 0);
        Meshes.normal(Meshes.vertex(vc, m4, cx, 0.18f, 0.0f).setColor(255, 245, 160, a0).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 1, 0, 0);
        Meshes.normal(Meshes.vertex(vc, m4, cx, 0.85f, len).setColor(255, 240, 140, a1).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 1, 0, 0);
        Meshes.normal(Meshes.vertex(vc, m4, cx, -0.75f, len).setColor(255, 240, 140, a1).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0),m3, 1, 0, 0);
    }

    public static void drawUvBox(VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 float[] uv, int tintBright, int light) {
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();
        float u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3];
        int hi = tintBright;
        int lo = (int) (tintBright * 0.82f);

        quadUv(vc, m4, m3, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, u0, v1, u1, v0, hi, light);
        quadUv(vc, m4, m3, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, u0, v1, u1, v0, lo, light);
        quadUv(vc, m4, m3, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, u0, v1, u1, v0, lo, light);
        quadUv(vc, m4, m3, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, u0, v1, u1, v0, lo, light);
        quadUv(vc, m4, m3, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, u0, v1, u1, v0, hi, light);
        quadUv(vc, m4, m3, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, u0, v1, u1, v0, lo, light);
    }

    private static void quadUv(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                               float x0, float y0, float z0,
                               float x1, float y1, float z1,
                               float x2, float y2, float z2,
                               float x3, float y3, float z3,
                               float nx, float ny, float nz,
                               float u0, float v1, float u1, float v0,
                               int shade, int light) {
        Meshes.normal(Meshes.vertex(vc, m4, x0, y0, z0).setColor(shade, shade, shade, 255).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x1, y1, z1).setColor(shade, shade, shade, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x2, y2, z2).setColor(shade, shade, shade, 255).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x3, y3, z3).setColor(shade, shade, shade, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
    }

    public static void drawBox(VertexConsumer vc, PoseStack.Pose pose,
                               float x0, float y0, float z0, float x1, float y1, float z1,
                               int r, int g, int b, int a, int light) {
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();
        int dr = (int) (r * 0.82f);
        int dg = (int) (g * 0.82f);
        int db = (int) (b * 0.82f);
        quadCol(vc, m4, m3, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, a, light);
        quadCol(vc, m4, m3, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, dr, dg, db, a, light);
        quadCol(vc, m4, m3, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, dr, dg, db, a, light);
        quadCol(vc, m4, m3, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, dr, dg, db, a, light);
        quadCol(vc, m4, m3, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, a, light);
        quadCol(vc, m4, m3, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, dr, dg, db, a, light);
    }

    private static void quadCol(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float nx, float ny, float nz,
                                int r, int g, int b, int a, int light) {
        Meshes.normal(Meshes.vertex(vc, m4, x0, y0, z0).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x1, y1, z1).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x2, y2, z2).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, m4, x3, y3, z3).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),m3, nx, ny, nz);
    }
}

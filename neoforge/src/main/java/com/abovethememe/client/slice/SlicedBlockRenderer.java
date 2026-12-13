package com.abovethememe.client.slice;

import com.abovethememe.port.Meshes;

import com.abovethememe.entity.slice.SlicedBlockEntity;
import com.abovethememe.util.SutherlandHodgmanClipper;
import com.abovethememe.util.SutherlandHodgmanClipper.ClipVertex;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class SlicedBlockRenderer extends EntityRenderer<SlicedBlockEntity> {
    public SlicedBlockRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(SlicedBlockEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        BlockState state = entity.getBlockState();
        if (state.isAir()) {
            return;
        }
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        RandomSource rand = RandomSource.create(42L);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));

        poseStack.pushPose();
        poseStack.translate(0.0, 0.5, 0.0);
        if (entity.getFreezeHoverTicks() <= 0 && entity.getHalfSign() > 0 && !entity.onGround()) {
            float spin = (entity.tickCount + partialTick) * 6.0f;
            poseStack.mulPose(Axis.ZP.rotationDegrees(Math.min(35.0f, spin)));
        }

        Matrix4f poseMat = poseStack.last().pose();
        Matrix3f normMat = poseStack.last().normal();
        float nx = entity.getNx();
        float ny = entity.getNy();
        float nz = entity.getNz();
        int sign = entity.getHalfSign();
        boolean highlightFreeze = entity.getFreezeHoverTicks() > 0;

        List<ClipVertex> cutEdges = new ArrayList<>();
        renderQuads(model.getQuads(state, null, rand), poseMat, normMat, vc, packedLight, nx, ny, nz, sign, highlightFreeze, cutEdges);
        for (Direction dir : Direction.values()) {
            renderQuads(model.getQuads(state, dir, rand), poseMat, normMat, vc, packedLight, nx, ny, nz, sign, highlightFreeze, cutEdges);
        }
        renderCrossSectionCap(cutEdges, poseMat, normMat, vc, packedLight, nx, ny, nz, sign, highlightFreeze);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderQuads(List<BakedQuad> quads, Matrix4f poseMat, Matrix3f normMat, VertexConsumer vc,
                                    int packedLight, float nx, float ny, float nz, int sign, boolean highlightFreeze,
                                    List<ClipVertex> cutEdgesOut) {
        int stride = (DefaultVertexFormat.BLOCK.getVertexSize()/4);
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            if (data.length < stride * 4) {
                continue;
            }
            Vec3i faceN = quad.getDirection().getNormal();
            ClipVertex[] verts = new ClipVertex[4];
            for (int i = 0; i < 4; i++) {
                int base = i * stride;
                float x = Float.intBitsToFloat(data[base]) - 0.5f;
                float y = Float.intBitsToFloat(data[base + 1]) - 0.5f;
                float z = Float.intBitsToFloat(data[base + 2]) - 0.5f;
                int col = data[base + 3];
                int r = col & 0xFF;
                int g = (col >> 8) & 0xFF;
                int b = (col >> 16) & 0xFF;
                int a = (col >> 24) & 0xFF;
                if (a == 0) {
                    r = g = b = a = 255;
                }
                float u = Float.intBitsToFloat(data[base + 4]);
                float v = Float.intBitsToFloat(data[base + 5]);
                verts[i] = new ClipVertex(x, y, z, u, v, r, g, b, a, packedLight, faceN.getX(), faceN.getY(), faceN.getZ(), false);
            }

            List<ClipVertex[]> clipped = SutherlandHodgmanClipper.clipQuad(verts, nx, ny, nz, 0.0f, sign);
            for (ClipVertex[] outQuad : clipped) {
                for (ClipVertex v : outQuad) {
                    if (v.isCutEdge()) {
                        cutEdgesOut.add(v);
                    }
                    int r = (v.isCutEdge() || highlightFreeze) ? 255 : v.r();
                    int g = (v.isCutEdge() || highlightFreeze) ? 255 : v.g();
                    int b = (v.isCutEdge() || highlightFreeze) ? 255 : v.b();
                    int light = v.isCutEdge() ? LightTexture.FULL_BRIGHT : v.light();
                    Meshes.normal(Meshes.vertex(vc, poseMat, v.x(), v.y(), v.z())
                            .setColor(r, g, b, v.a())
                            .setUv(v.u(), v.v())
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light)
                            ,normMat, v.nx(), v.ny(), v.nz())
                            ;
                }
            }
        }
    }

    private static void renderCrossSectionCap(List<ClipVertex> rawEdges, Matrix4f poseMat, Matrix3f normMat,
                                              VertexConsumer vc, int packedLight,
                                              float nx, float ny, float nz, int sign, boolean highlightFreeze) {
        if (rawEdges.size() < 3) {
            return;
        }
        List<ClipVertex> unique = new ArrayList<>();
        for (ClipVertex cand : rawEdges) {
            boolean dup = false;
            for (ClipVertex existing : unique) {
                float dx = cand.x() - existing.x();
                float dy = cand.y() - existing.y();
                float dz = cand.z() - existing.z();
                if (dx * dx + dy * dy + dz * dz < 1.0E-5f) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                unique.add(cand);
            }
        }
        if (unique.size() < 3) {
            return;
        }

        float cx = 0.0f, cy = 0.0f, cz = 0.0f, cu = 0.0f, cv = 0.0f;
        for (ClipVertex v : unique) {
            cx += v.x();
            cy += v.y();
            cz += v.z();
            cu += v.u();
            cv += v.v();
        }
        float inv = 1.0f / unique.size();
        cx *= inv;
        cy *= inv;
        cz *= inv;
        cu *= inv;
        cv *= inv;

        Vec3 norm = new Vec3(nx, ny, nz).normalize();
        Vec3 seed = Math.abs(norm.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
        Vec3 uAxis = norm.cross(seed).normalize();
        Vec3 vAxis = norm.cross(uAxis).normalize();

        final float fcx = cx, fcy = cy, fcz = cz;
        unique.sort(Comparator.comparingDouble(v -> {
            Vec3 rel = new Vec3(v.x() - fcx, v.y() - fcy, v.z() - fcz);
            return Math.atan2(rel.dot(vAxis), rel.dot(uAxis));
        }));

        float cnx = -nx * sign;
        float cny = -ny * sign;
        float cnz = -nz * sign;
        int cr = highlightFreeze ? 235 : 195;
        int cg = highlightFreeze ? 255 : 225;
        int cb = highlightFreeze ? 255 : 235;

        int n = unique.size();
        for (int i = 0; i < n; i++) {
            ClipVertex a = unique.get(i);
            ClipVertex b = unique.get((i + 1) % n);
            emitCapVert(vc, poseMat, normMat, fcx, fcy, fcz, cu, cv, cr, cg, cb, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
            emitCapVert(vc, poseMat, normMat, a.x(), a.y(), a.z(), a.u(), a.v(), 240, 255, 255, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
            emitCapVert(vc, poseMat, normMat, b.x(), b.y(), b.z(), b.u(), b.v(), 240, 255, 255, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
            emitCapVert(vc, poseMat, normMat, fcx, fcy, fcz, cu, cv, cr, cg, cb, LightTexture.FULL_BRIGHT, cnx, cny, cnz);

            emitCapVert(vc, poseMat, normMat, fcx, fcy, fcz, cu, cv, cr, cg, cb, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
            emitCapVert(vc, poseMat, normMat, b.x(), b.y(), b.z(), b.u(), b.v(), 240, 255, 255, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
            emitCapVert(vc, poseMat, normMat, a.x(), a.y(), a.z(), a.u(), a.v(), 240, 255, 255, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
            emitCapVert(vc, poseMat, normMat, fcx, fcy, fcz, cu, cv, cr, cg, cb, LightTexture.FULL_BRIGHT, cnx, cny, cnz);
        }
    }

    private static void emitCapVert(VertexConsumer vc, Matrix4f poseMat, Matrix3f normMat,
                                    float x, float y, float z, float u, float v,
                                    int r, int g, int b, int light, float nx, float ny, float nz) {
        Meshes.normal(Meshes.vertex(vc, poseMat, x, y, z)
                .setColor(r, g, b, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                ,normMat, nx, ny, nz)
                ;
    }

    @Override
    public ResourceLocation getTextureLocation(SlicedBlockEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

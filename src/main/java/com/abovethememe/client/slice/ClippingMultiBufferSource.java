package com.abovethememe.client.slice;

import com.abovethememe.util.SutherlandHodgmanClipper;
import com.abovethememe.client.dayun.SurfaceMesh;
import com.abovethememe.util.SutherlandHodgmanClipper.ClipVertex;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.List;

public class ClippingMultiBufferSource implements MultiBufferSource {
    private static final int MAX_CUT_SEGMENTS = 256;

    private final MultiBufferSource delegate;
    private final float nx, ny, nz, planeD;
    private final int keepSign;
    private final List<float[]> cutSegments = new ArrayList<>();

    public ClippingMultiBufferSource(MultiBufferSource delegate, float nx, float ny, float nz, float planeD, int keepSign) {
        this.delegate = delegate;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.planeD = planeD;
        this.keepSign = keepSign;
    }

    public List<float[]> getCutSegments() {
        return cutSegments;
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        VertexConsumer inner = delegate.getBuffer(renderType);
        if (renderType.mode() != VertexFormat.Mode.QUADS
                || !com.abovethememe.client.shader.ShaderCompatBridge.isEntityVertexFormat(renderType.format())) {
            return inner;
        }
        return new ClippingVertexConsumer(inner, nx, ny, nz, planeD, keepSign, cutSegments);
    }

    public static VertexConsumer fold(VertexConsumer original,RenderType renderType,SurfaceMesh mesh) {
        if (renderType.mode()!=VertexFormat.Mode.QUADS
                || !com.abovethememe.client.shader.ShaderCompatBridge.isEntityVertexFormat(renderType.format()))
            return original;
        var consumer=new ClippingVertexConsumer(original,0,0,0,0,1,List.of());
        consumer.mesh=mesh;
        return consumer;
    }

    private static class ClippingVertexConsumer implements VertexConsumer {
        private SurfaceMesh mesh;
        private final VertexConsumer delegate;
        private final float nx, ny, nz, planeD;
        private final int keepSign;
        private final List<float[]> cutSegments;
        private final ClipVertex[] quad = new ClipVertex[4];
        private int count = 0;

        private float vx, vy, vz, vu, vv, vnx, vny = 1.0f, vnz;
        private int vr = 255, vg = 255, vb = 255, va = 255, vlight = LightTexture.FULL_BRIGHT;
        private int voverlay = 0;
        private boolean vertexColorSet = false;
        private boolean hasDefaultColor = false;
        private int defR = 255, defG = 255, defB = 255, defA = 255;

        ClippingVertexConsumer(VertexConsumer delegate, float nx, float ny, float nz, float planeD, int keepSign,
                               List<float[]> cutSegments) {
            this.delegate = delegate;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.planeD = planeD;
            this.keepSign = keepSign;
            this.cutSegments = cutSegments;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.vx = (float) x;
            this.vy = (float) y;
            this.vz = (float) z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            this.vr = r;
            this.vg = g;
            this.vb = b;
            this.va = a;
            this.vertexColorSet = true;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.vu = u;
            this.vv = v;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            this.voverlay = (u & 0xFFFF) | ((v & 0xFFFF) << 16);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            this.vlight = (u & 0xFFFF) | ((v & 0xFFFF) << 16);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            this.vnx = x;
            this.vny = y;
            this.vnz = z;
            return this;
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                           float texU, float texV, int overlayUV, int lightmapUV, float normalX, float normalY, float normalZ) {
            this.vx = x;
            this.vy = y;
            this.vz = z;
            this.vr = (int) (red * 255.0f);
            this.vg = (int) (green * 255.0f);
            this.vb = (int) (blue * 255.0f);
            this.va = (int) (alpha * 255.0f);
            this.vertexColorSet = true;
            this.vu = texU;
            this.vv = texV;
            this.voverlay = overlayUV;
            this.vlight = lightmapUV;
            this.vnx = normalX;
            this.vny = normalY;
            this.vnz = normalZ;
            endVertex();
        }

        @Override
        public void endVertex() {
            int cr = (!vertexColorSet && hasDefaultColor) ? defR : vr;
            int cg = (!vertexColorSet && hasDefaultColor) ? defG : vg;
            int cb = (!vertexColorSet && hasDefaultColor) ? defB : vb;
            int ca = (!vertexColorSet && hasDefaultColor) ? defA : va;
            vertexColorSet = false;
            quad[count++] = new ClipVertex(vx, vy, vz, vu, vv, cr, cg, cb, ca, vlight, vnx, vny, vnz, false);
            if (count == 4) {
                count = 0;
                List<ClipVertex[]> clipped = mesh!=null?mesh.map(quad):SutherlandHodgmanClipper.clipQuad(quad, nx, ny, nz, planeD, keepSign);
                for (ClipVertex[] out : clipped) {
                    ClipVertex cutA = null;
                    ClipVertex cutB = null;
                    for (ClipVertex cv : out) {
                        if (cv.isCutEdge()) {
                            if (cutA == null) {
                                cutA = cv;
                            } else if (cutB == null) {
                                float dx = cv.x() - cutA.x();
                                float dy = cv.y() - cutA.y();
                                float dz = cv.z() - cutA.z();
                                if (dx * dx + dy * dy + dz * dz > 1e-6f) {
                                    cutB = cv;
                                }
                            }
                        }
                        int r = cv.isCutEdge() ? 255 : cv.r();
                        int g = cv.isCutEdge() ? 215 : cv.g();
                        int b = cv.isCutEdge() ? 255 : cv.b();
                        int light = cv.isCutEdge() ? LightTexture.FULL_BRIGHT : cv.light();
                        delegate.vertex(cv.x(), cv.y(), cv.z())
                                .color(r, g, b, cv.a())
                                .uv(cv.u(), cv.v())
                                .overlayCoords(voverlay & 0xFFFF, (voverlay >> 16) & 0xFFFF)
                                .uv2(light & 0xFFFF, (light >> 16) & 0xFFFF)
                                .normal(cv.nx(), cv.ny(), cv.nz())
                                .endVertex();
                    }
                    if (cutA != null && cutB != null && cutSegments.size() < MAX_CUT_SEGMENTS) {
                        cutSegments.add(new float[]{
                                cutA.x(), cutA.y(), cutA.z(),
                                cutB.x(), cutB.y(), cutB.z()
                        });
                    }
                }
            }
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            this.hasDefaultColor = true;
            this.defR = r;
            this.defG = g;
            this.defB = b;
            this.defA = a;
        }

        @Override
        public void unsetDefaultColor() {
            this.hasDefaultColor = false;
        }
    }
}

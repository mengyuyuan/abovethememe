package com.abovethememe.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure 3D Sutherland-Hodgman polygon clipper against plane n.x*x + n.y*y + n.z*z + d >= 0 (or <= 0).
 * Used for real-time arbitrary-angle slicing of both BakedModel block quads and LivingEntity quads.
 */
public final class SutherlandHodgmanClipper {
    private SutherlandHodgmanClipper() {
    }

    public record ClipVertex(
            float x, float y, float z,
            float u, float v,
            int r, int g, int b, int a,
            int light,
            float nx, float ny, float nz,
            boolean isCutEdge
    ) {
        public ClipVertex lerp(ClipVertex other, float t, boolean markCutEdge) {
            return new ClipVertex(
                    x + (other.x - x) * t,
                    y + (other.y - y) * t,
                    z + (other.z - z) * t,
                    u + (other.u - u) * t,
                    v + (other.v - v) * t,
                    (int) (r + (other.r - r) * t),
                    (int) (g + (other.g - g) * t),
                    (int) (b + (other.b - b) * t),
                    (int) (a + (other.a - a) * t),
                    light,
                    nx + (other.nx - nx) * t,
                    ny + (other.ny - ny) * t,
                    nz + (other.nz - nz) * t,
                    markCutEdge
            );
        }
    }

    public static float signedDistance(ClipVertex v, float nx, float ny, float nz, float d, int keepSign) {
        float dist = v.x * nx + v.y * ny + v.z * nz + d;
        return keepSign >= 0 ? dist : -dist;
    }

    /**
     * Clips a 4-vertex quad against the plane and returns 0, 1, or 2 output 4-vertex quads.
     */
    public static List<ClipVertex[]> clipQuad(ClipVertex[] quad, float nx, float ny, float nz, float d, int keepSign) {
        List<ClipVertex> poly = new ArrayList<>(6);
        if (quad.length < 3) {
            return List.of();
        }
        int count = quad.length;
        for (int i = 0; i < count; i++) {
            ClipVertex curr = quad[i];
            ClipVertex prev = quad[(i + count - 1) % count];
            float dCurr = signedDistance(curr, nx, ny, nz, d, keepSign);
            float dPrev = signedDistance(prev, nx, ny, nz, d, keepSign);
            boolean currIn = dCurr >= -1e-4f;
            boolean prevIn = dPrev >= -1e-4f;

            if (currIn != prevIn) {
                float denom = dPrev - dCurr;
                float t = Math.abs(denom) < 1e-6f ? 0.5f : Math.max(0.0f, Math.min(1.0f, dPrev / denom));
                poly.add(prev.lerp(curr, t, true));
            }
            if (currIn) {
                poly.add(curr);
            }
        }

        if (poly.size() < 3) {
            return List.of();
        }

        List<ClipVertex[]> result = new ArrayList<>(2);
        if (poly.size() == 3) {
            result.add(new ClipVertex[]{poly.get(0), poly.get(1), poly.get(2), poly.get(2)});
        } else if (poly.size() == 4) {
            result.add(new ClipVertex[]{poly.get(0), poly.get(1), poly.get(2), poly.get(3)});
        } else {
            // Fan-triangulate 5+ vertex polygon into valid 4-vertex quads
            result.add(new ClipVertex[]{poly.get(0), poly.get(1), poly.get(2), poly.get(3)});
            if (poly.size() == 5) {
                result.add(new ClipVertex[]{poly.get(0), poly.get(3), poly.get(4), poly.get(4)});
            } else {
                result.add(new ClipVertex[]{poly.get(0), poly.get(3), poly.get(4), poly.get(5)});
            }
        }
        return result;
    }
}

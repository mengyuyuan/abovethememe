package com.abovethememe.client.vfx;

import java.util.ArrayList;

/** Lit octagonal bands for the writing and ash passes. The contact point never moves off the stroke. */
final class BrushSilhouette {
    private BrushSilhouette() {}

    record Vertex(float d, float u, float v, float flex, int r, int g, int b) {}

    private static final float[] LIGHT = { .84f, .72f, .64f, .71f, .91f, 1.18f, .97f, .82f };
    static final Vertex[] QUADS = bake();

    private static Vertex[] bake() {
        var mesh = new ArrayList<Vertex>();
        var bands = BrushProfile.BANDS;
        for (int i = 1; i < bands.length; i++) {
            BrushProfile a = bands[i - 1], b = bands[i];
            if (a.y() == b.y() && a.radius() == b.radius() && a.offset() == b.offset()) continue;
            // The final suspended ink pearl is separate from the hair.
            if (a.y() == 18.53f && b.y() == 18.33f) continue;
            for (int face = 0; face < 8; face++) {
                mesh.add(point(a, face, face));
                mesh.add(point(a, face, face + 1));
                mesh.add(point(b, face, face + 1));
                mesh.add(point(b, face, face));
            }
        }
        return mesh.toArray(Vertex[]::new);
    }

    private static Vertex point(BrushProfile ring, int face, int edge) {
        double angle = Math.PI * (edge - .5) / 4.0;
        float unit = 1.02f / 22.86f;
        float r = ring.radius() * unit / .9238795f;
        float d = (19.08f - ring.y()) * unit;
        float u = r * (float) Math.cos(angle) + (ring.offset() + .19f) * unit;
        float v = r * (float) Math.sin(angle);
        float flex = d > .033f && d < .205f ? .012f * (float) Math.sin(Math.PI * (d - .033f) / .172f) : 0;
        int color = ring.color();
        if (ring.y() == 18.99f && face != 5 && face != 6) color = 0x241126;
        if (ring.y() == 11.58f && face == 6) color = 0xC1472D;
        float scale = LIGHT[face];
        return new Vertex(d, u, v, flex, lit(color >> 16, scale), lit(color >> 8, scale), lit(color, scale));
    }

    private static int lit(int color, float light) {
        return Math.min(255, Math.round((color & 255) * light));
    }
}

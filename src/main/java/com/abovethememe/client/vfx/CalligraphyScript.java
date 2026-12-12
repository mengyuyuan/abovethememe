package com.abovethememe.client.vfx;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell.StrokeSample;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Compiled brush paths shared by the hand, the brush tip and wet ink mesh. All
 * distances and pressure normals are evaluated once, not once per layer per frame.
 */
final class CalligraphyScript {
    private static final Map<AuthorCalligraphySpell, CalligraphyScript> SPELLS =
            new EnumMap<>(AuthorCalligraphySpell.class);

    static {
        for (AuthorCalligraphySpell spell : AuthorCalligraphySpell.values()) {
            float width = spell.glyph().length() == 1 ? 0.093f : 0.064f;
            SPELLS.put(spell, new CalligraphyScript(spell.strokes(), width, spell));
        }
    }

    // Hand-lettered one-character annotations, on a 100 x 100 brush grid.
    // Only exact wire tokens select them. Other text uses the localized font path.
    private static final Map<String, CalligraphyScript> ANNOTATIONS = Map.of(
        "@raw:摹", annotation(0.052f,
            pen(15,13, 47,12, 86,10), pen(36,5, 37,19), pen(66,4, 63,18),
            pen(29,23, 30,42), pen(29,23, 54,21, 72,20, 71,40),
            pen(31,32, 69,30), pen(30,42, 70,40),
            pen(11,51, 45,49, 89,47), pen(48,43, 40,53, 24,63, 5,70),
            pen(59,49, 71,57, 83,62, 96,63),
            pen(64,57, 48,62, 33,63), pen(28,71, 68,69),
            pen(16,81, 48,79, 84,77), pen(50,63, 51,86, 48,96, 39,91)),
        "@raw:赋", annotation(0.059f,
            pen(12,17, 12,68), pen(12,17, 35,14, 35,39, 34,66),
            pen(24,28, 23,55, 19,74, 6,92), pen(26,69, 38,85),
            pen(45,18, 63,16), pen(39,35, 62,33, 91,30),
            pen(58,36, 58,76), pen(60,52, 71,50), pen(45,49, 45,78),
            pen(38,83, 56,78, 75,71), pen(71,6, 72,36, 77,63, 85,82, 94,91, 95,76),
            pen(82,10, 90,20)),
        "@raw:印", annotation(0.088f,
            pen(43,10, 34,17, 14,23), pen(14,23, 14,49, 15,77, 32,69, 45,64),
            pen(16,43, 44,39), pen(55,21, 74,18, 89,17, 89,47, 86,70, 74,65),
            pen(55,21, 55,60, 55,94)),
        "@raw:涤", annotation(0.073f,
            pen(11,13, 24,23), pen(6,40, 20,47), pen(10,83, 18,77, 28,54),
            pen(54,4, 47,17, 31,31), pen(48,16, 74,14, 62,30, 48,41, 29,48),
            pen(44,23, 60,34, 77,42, 95,45),
            pen(30,60, 59,58, 91,55), pen(61,46, 61,74, 59,94, 48,89),
            pen(47,66, 40,76, 24,88), pen(73,65, 84,74, 93,84))
    );

    static CalligraphyScript forWriting(AuthorCalligraphySpell spell, String wireText) {
        return ANNOTATIONS.getOrDefault(wireText, SPELLS.get(spell));
    }

    private static CalligraphyScript annotation(float radius, float[][]... strokes) {
        return new CalligraphyScript(List.of(strokes), radius, null);
    }

    private static float[][] pen(int... xy) {
        float[][] grid = new float[xy.length / 2][2];
        for (int i = 0; i < grid.length; i++) {
            grid[i][0] = (xy[2 * i] - 50) * 0.019f;
            grid[i][1] = (50 - xy[2 * i + 1]) * 0.019f;
        }
        return AuthorCalligraphySpell.smoothStroke(grid, 4);
    }

    final Stroke[] strokes;
    final boolean annotation;

    private CalligraphyScript(List<float[][]> lines, float radius, AuthorCalligraphySpell source) {
        annotation = source == null;
        strokes = new Stroke[lines.size()];
        float total = 0;
        for (int i = 0; i < lines.size(); i++) {
            Stroke stroke = new Stroke(lines.get(i), radius, i);
            strokes[i] = stroke;
            if (annotation) {
                if (i > 0) total += 0.065f;
                stroke.start = total;
                total += stroke.length + 0.11f;
                stroke.end = total;
            } else {
                stroke.start = source.strokeStartProgress(i);
                stroke.end = source.strokeEndProgress(i);
            }
        }
        if (annotation) {
            for (Stroke s : strokes) {
                s.start /= total;
                s.end /= total;
            }
        }
    }

    StrokeSample sample(float progress) {
        for (int i = 0; i < strokes.length; i++) {
            Stroke s = strokes[i];
            if (progress < s.start && i > 0) {
                Stroke before = strokes[i - 1];
                float[] a = before.pts[before.pts.length - 1], b = s.pts[0];
                float t = (progress - before.end) / Math.max(1e-6f, s.start - before.end);
                t = t * t * (3 - 2 * t);
                return new StrokeSample(Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]),
                        b[0] - a[0], b[1] - a[1], false, i - 1, 1);
            }
            if (progress <= s.end || i == strokes.length - 1) {
                float t = s.fraction(progress);
                int j = 1;
                while (j < s.u.length - 1 && s.u[j] < t) j++;
                float[] a = s.pts[j - 1], b = s.pts[j];
                float f = (t - s.u[j - 1]) / Math.max(1e-6f, s.u[j] - s.u[j - 1]);
                float inv = 1.0f / Math.max(1e-6f, (s.u[j] - s.u[j - 1]) * s.length);
                return new StrokeSample(Mth.lerp(f, a[0], b[0]), Mth.lerp(f, a[1], b[1]),
                        (b[0] - a[0]) * inv, (b[1] - a[1]) * inv, true, i, t);
            }
        }
        return new StrokeSample(0, 0, 0, 0, false, 0, 1);
    }

    static final class Stroke {
        final float[][] pts;
        final float[] u, nx, ny;
        final float length;
        float start, end;

        Stroke(float[][] points, float width, int strokeIndex) {
            pts = points;
            int n = points.length;
            u = new float[n];
            nx = new float[n];
            ny = new float[n];
            for (int i = 1; i < n; i++) {
                u[i] = u[i - 1] + (float) Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]);
            }
            length = Math.max(u[n - 1], 1e-6f);
            for (int i = 0; i < n; i++) {
                float t = u[i] /= length;
                float[] a = pts[Math.max(0, i - 1)], b = pts[Math.min(i + 1, n - 1)];
                float dx = b[0] - a[0], dy = b[1] - a[1];
                float invLen = 1.0f / Math.max(1e-6f, (float) Math.hypot(dx, dy));
                // Set the nib, press, let the trailing bristles split, then lift to a hairline.
                float pressure = 0.77f + 0.34f * Mth.sin(Math.min(1, t / 0.25f) * Mth.HALF_PI)
                        - 0.28f * t + 0.085f * Mth.sin(t * 10.0f + strokeIndex * 2.4f);
                pressure *= 1.0f - 0.86f * Mth.clamp((t - 0.76f) / 0.24f, 0, 1);
                float nibWidth = width * pressure * (0.81f + 0.24f * Math.abs(dy * invLen));
                nx[i] = -dy * invLen * nibWidth;
                ny[i] = dx * invLen * nibWidth;
            }
        }

        float fraction(float progress) {
            return Mth.clamp((progress - start) / Math.max(1e-6f, end - start), 0.0f, 1.0f);
        }
    }
}

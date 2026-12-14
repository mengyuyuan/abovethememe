package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.shader.ShaderCompatBridge;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Wet ink, dry brush, mineral pigment and carved seal. Work in the plane of the
 * original manuscript so spectators see the same trajectory as its author.
 * Geometry layers share one stroke texture and a single submission per glyph.
 */
final class CalligraphyInkArt {
    private static final int INK = 0x100F16;
    private static final int GOLD = 0xFFE6AC;
    private static final int CINNABAR = 0xE23F29;

    private CalligraphyInkArt() {}

    private static float ease(float lo, float hi, float t) {
        float x = Mth.clamp((t - lo) / (hi - lo), 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static int blend(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255));
        int g = Math.round(Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255));
        int blue = Math.round(Mth.lerp(t, a & 255, b & 255));
        return (r << 16) | (g << 8) | blue;
    }

    private static void vertex(BufferBuilder bb, Matrix4f mat, float x, float y, float z, int rgb, float alpha,
                               float u, float v) {
        Meshes.vertex(bb, mat, x, y, z)
                .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Mth.clamp(Math.round(alpha), 0, 255))
                .setUv(u, v);
    }

    private static BufferBuilder begin(int texture) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        return Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    static Matrix4f writingPlane(Matrix4f mat, Vec3 right, Vec3 up, float scale) {
        Vec3 normal = right.cross(up);
        return new Matrix4f(mat).mul(new Matrix4f(
                (float) right.x, (float) right.y, (float) right.z, 0,
                (float) up.x, (float) up.y, (float) up.z, 0,
                (float) normal.x, (float) normal.y, (float) normal.z, 0,
                0, 0, 0, 1)).scale(scale);
    }

    static float sealX(CalligraphyScript script, AuthorCalligraphySpell spell, float textHalfWidth) {
        if (textHalfWidth > 0) return textHalfWidth + 0.12f;
        return script.annotation || spell.glyph().length() == 1 ? 1.02f : 1.44f;
    }

    static void write(Matrix4f mat, CalligraphyScript script, AuthorCalligraphySpell spell,
                      float textHalfWidth, float written, float surge, float alpha, float detail, float phase) {
        if (alpha < 0.003f || written <= 0.001f) return;
        int pigment = spell.primaryGlowColor(), shade = spell.secondaryGlowColor();
        float sx = sealX(script, spell, textHalfWidth);
        float dry = ease(0.03f, 0.85f, written);
        // Keep the page clear around the strokes. A seal and the final vermilion
        // correction are enough to indicate the instant of completion.
        BufferBuilder bb = begin(CalligraphyVfxTextures.getInkStrokeId());
        if (textHalfWidth <= 0) {
            float ignition = ease(0, 0.12f, surge) * (1 - ease(0.14f, 0.6f, surge));
            boolean packed = ShaderCompatBridge.isShaderPackActive();
            int ink = packed ? blend(pigment, 0xfff1d4, .37f) : blend(INK, shade, 0.10f + ignition * 0.38f);
            int light = blend(pigment, GOLD, 0.37f + ignition * 0.4f);
            // Wider translucent wash spreads after contact. A narrow mineral
            // edge and the ink body are offset, so the dark mark stays legible.
            if (detail > 0.5f) {
                lines(bb, mat, script, written, 1.36f + dry * 0.37f, -0.13f, shade, 96 * alpha);
            }
            lines(bb, mat, script, written, 1.30f + ignition * 0.08f, 0.08f, packed ? INK : light, (packed ? 244 : 189) * alpha);
            lines(bb, mat, script, written, 1.00f, -0.035f, ink, 255 * alpha);
            if (detail > 0.5f) {
                lines(bb, mat, script, written, 0.105f, -0.46f, light, (108 + ignition * 72) * alpha);
            }
        } else {
            // An inscription underlined by a second, shorter red revision mark.
            float t = ease(0.35f, 1.0f, written);
            if (t > 0) {
                flourish(bb, mat, textHalfWidth, -0.43f, t, 0.046f, INK, 205 * alpha);
                flourish(bb, mat, textHalfWidth, -0.415f, t, 0.019f, pigment, 208 * alpha);
                flourish(bb, mat, textHalfWidth, -0.52f, ease(0.70f, 1, written), 0.027f, CINNABAR, 226 * alpha);
            }
        }

        if (surge > 0.07f && surge < 0.61f) {
            float t = ease(0.07f, 0.61f, surge);
            float sealAlpha = 235 * (1 - t) * alpha;
            for (int i = 0; i < (detail > 0.5f ? 11 : 5); i++) {
                float a = i * 2.399963f + phase;
                float d = 0.19f + t * (0.17f + (i % 5) * 0.058f);
                float dx = Mth.cos(a), dy = Mth.sin(a);
                float radius = (0.013f + (i % 3) * 0.009f) * (1 - t);
                float outer = d + (0.063f + 0.037f * (i % 4)) * (1 - t);
                int color = i % 3 == 0 ? GOLD : CINNABAR;
                vertex(bb, mat, sx + dx*d - dy*radius, -0.68f + dy*d + dx*radius, 0, color, sealAlpha, 0, 0);
                vertex(bb, mat, sx + dx*d + dy*radius, -0.68f + dy*d - dx*radius, 0, color, sealAlpha, 0, 1);
                vertex(bb, mat, sx + dx*outer + dy*radius*0.18f, -0.68f + dy*outer - dx*radius*0.18f,
                        0, color, sealAlpha, 1, 1);
                vertex(bb, mat, sx + dx*outer - dy*radius*0.18f, -0.68f + dy*outer + dx*radius*0.18f,
                        0, color, sealAlpha, 1, 0);
            }
        }
        ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);
    }

    private static void lines(BufferBuilder bb, Matrix4f mat, CalligraphyScript script, float t,
                              float width, float offset, int color, float opacity) {
        float top = offset + width, bottom = offset - width;
        for (CalligraphyScript.Stroke s : script.strokes) {
            if (t <= s.start) break;
            float end = s.fraction(t);
            float x0 = s.pts[0][0], y0 = s.pts[0][1], dx0 = s.nx[0], dy0 = s.ny[0];
            for (int i = 1; i < s.u.length; i++) {
                float u0 = s.u[i - 1], u1 = Math.min(end, s.u[i]);
                if (u1 <= u0) break;
                float f = (u1 - u0) / Math.max(1.0e-6f, s.u[i] - u0);
                float x1 = Mth.lerp(f, x0, s.pts[i][0]), y1 = Mth.lerp(f, y0, s.pts[i][1]);
                float dx1 = Mth.lerp(f, dx0, s.nx[i]), dy1 = Mth.lerp(f, dy0, s.ny[i]);
                vertex(bb, mat, x0 + dx0*top, y0 + dy0*top, 0, color, opacity, u0, 0);
                vertex(bb, mat, x0 + dx0*bottom, y0 + dy0*bottom, 0, color, opacity, u0, 1);
                vertex(bb, mat, x1 + dx1*bottom, y1 + dy1*bottom, 0, color, opacity, u1, 1);
                vertex(bb, mat, x1 + dx1*top, y1 + dy1*top, 0, color, opacity, u1, 0);
                if (u1 >= end) break;
                x0 = x1;
                y0 = y1;
                dx0 = dx1;
                dy0 = dy1;
            }
        }
    }

    private static void flourish(BufferBuilder bb, Matrix4f mat, float half, float y, float t,
                                 float w, int color, float alpha) {
        float x0 = -half, y0 = y, u0 = 0;
        for (int i = 1; i <= 24 && u0 < t; i++) {
            float u = Math.min(t, i / 24.0f);
            float x = (2*u - 1) * half;
            float h = y + 0.034f * Mth.sin(u * 8.0f) + 0.11f * u * u;
            vertex(bb, mat, x0, y0 + w, 0, color, alpha, u0, 0);
            vertex(bb, mat, x0, y0 - w, 0, color, alpha, u0, 1);
            vertex(bb, mat, x, h - w, 0, color, alpha, u, 1);
            vertex(bb, mat, x, h + w, 0, color, alpha, u, 0);
            x0 = x;
            y0 = h;
            u0 = u;
        }
    }

    static void stamp(Matrix4f mat, float sx, float surge, float alpha) {
        if (surge <= 0 || alpha < 0.01f) return;
        float strike = ease(0, 0.095f, surge);
        float bounce = ease(0.095f, 0.16f, surge) - ease(0.16f, 0.25f, surge);
        float radius = 0.185f * (1.92f - 0.92f * strike + 0.085f * bounce);
        float opacity = 255 * alpha * ease(0, 0.07f, surge);
        Matrix4f seal = new Matrix4f(mat).translate(sx, -0.68f, 0.01f + 0.42f * (1 - strike))
                .rotateZ(-0.081f + 0.19f * (1 - strike)).scale(radius);
        BufferBuilder bb = begin(CalligraphyVfxTextures.getSealId());
        vertex(bb, seal, -1, -1, 0, 0xFFFFFF, opacity, 0, 1);
        vertex(bb, seal, 1, -1, 0, 0xFFFFFF, opacity, 1, 1);
        vertex(bb, seal, 1, 1, 0, 0xFFFFFF, opacity, 1, 0);
        vertex(bb, seal, -1, 1, 0, 0xFFFFFF, opacity, 0, 0);
        ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);
    }

    static Vec3 flight(Vec3 start, Vec3 end, Vec3 right, Vec3 up, float t) {
        double radius = Math.min(1.9, start.distanceTo(end) * 0.11);
        return start.lerp(end, t).add(right.scale(radius * Mth.sin(t * Mth.TWO_PI) * 0.40))
                .add(up.scale(radius * 4 * t * (1 - t)));
    }

    /** Twin ink tails trace the arc rather than using a screen-space smear. */
    static void trail(Matrix4f mat, Vec3 camera, Vec3 start, Vec3 end, Vec3 right, Vec3 up,
                      float motion, int pigment, float detail) {
        if (motion < 0.015f || motion > 0.995f || start.distanceToSqr(end) < 0.25) return;
        int n = detail > 0.5f ? 16 : 8;
        float strength = ease(0.01f, 0.24f, motion) * (1 - ease(0.62f, 1.0f, motion));
        float lo = Math.max(0, motion - 0.43f);
        BufferBuilder bb = begin(CalligraphyVfxTextures.getInkStrokeId());
        for (int pass = 0; pass < (detail > 0.5f ? 3 : 2); pass++) {
            int color = pass == 0 ? INK : (pass == 1 ? pigment : GOLD);
            float span = pass == 0 ? 0.15f : pass == 1 ? 0.049f : 0.022f;
            Vec3 prev = null, edge = null;
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n;
                float t = Mth.lerp(u, lo, motion);
                float twist = t * 11.0f + (pass == 2 ? 2.8f : 0.0f);
                Vec3 dir = right.scale(Mth.cos(twist)).add(up.scale(Mth.sin(twist)));
                Vec3 pos = flight(start, end, right, up, t).subtract(camera)
                        .add(dir.scale((1 - u) * 0.38f));
                Vec3 d = dir.scale(span * (0.21f + 0.79f * u));
                if (prev != null) {
                    float prevU = (i - 1) / (float) n;
                    trailPoint(bb, mat, prev.add(edge), color, strength, prevU, 0);
                    trailPoint(bb, mat, prev.subtract(edge), color, strength, prevU, 1);
                    trailPoint(bb, mat, pos.subtract(d), color, strength, u, 1);
                    trailPoint(bb, mat, pos.add(d), color, strength, u, 0);
                }
                prev = pos;
                edge = d;
            }
        }
        ShaderCompatBridge.drawVfxBuffer(Meshes.end(bb), ShaderCompatBridge.VfxRenderMode.SEE_THROUGH);
    }

    private static void trailPoint(BufferBuilder bb, Matrix4f mat, Vec3 pos, int rgb, float a, float u, float v) {
        vertex(bb, mat, (float) pos.x, (float) pos.y, (float) pos.z, rgb, 235 * a * u, u, v);
    }
}

package com.abovethememe.client.desktop;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.List;

public final class DesktopVfxRenderer {
    private static final ResourceLocation CONCEPT_KNIFE_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/item/concept_knife.png");

    private DesktopVfxRenderer() {
    }

    public static void drawSlashRibbon(GuiGraphics g, float x0, float y0, float x1, float y1,
                                       float fade, int outerRgb, float maxHalfWidth) {
        if (fade <= 0.02f) {
            return;
        }
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 2.0f) {
            return;
        }
        float nx = -dy / len;
        float ny = dx / len;
        // Slight crescent bend outward
        float arcBow = Math.min(22.0f, len * 0.14f);

        int or = (outerRgb >> 16) & 0xFF;
        int og = (outerRgb >> 8) & 0xFF;
        int ob = outerRgb & 0xFF;
        int outerA = Math.round(fade * 195.0f);
        int coreA = Math.round(fade * 255.0f);

        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            int segs = 20;
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                float taper0 = Mth.sin(u0 * Mth.PI);
                float taper1 = Mth.sin(u1 * Mth.PI);

                float cx0 = Mth.lerp(u0, x0, x1) + nx * arcBow * taper0;
                float cy0 = Mth.lerp(u0, y0, y1) + ny * arcBow * taper0;
                float cx1 = Mth.lerp(u1, x0, x1) + nx * arcBow * taper1;
                float cy1 = Mth.lerp(u1, y0, y1) + ny * arcBow * taper1;

                float hw0 = Math.max(0.4f, maxHalfWidth * taper0);
                float hw1 = Math.max(0.4f, maxHalfWidth * taper1);
                emitQuad(bb, mat, cx0 - nx * hw0, cy0 - ny * hw0, cx0 + nx * hw0, cy0 + ny * hw0,
                        cx1 + nx * hw1, cy1 + ny * hw1, cx1 - nx * hw1, cy1 - ny * hw1, or, og, ob, outerA);

                float cw0 = Math.max(0.25f, hw0 * 0.42f);
                float cw1 = Math.max(0.25f, hw1 * 0.42f);
                emitQuad(bb, mat, cx0 - nx * cw0, cy0 - ny * cw0, cx0 + nx * cw0, cy0 + ny * cw0,
                        cx1 + nx * cw1, cy1 + ny * cw1, cx1 - nx * cw1, cy1 - ny * cw1, 255, 255, 255, coreA);
            }

            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    public static void drawDimensionalScar(GuiGraphics g, float x0, float y0, float x1, float y1, float lifeRatio) {
        float fade = Mth.clamp(lifeRatio * 1.4f, 0.0f, 1.0f);
        if (fade <= 0.02f) {
            return;
        }
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 6.0f) {
            return;
        }
        float nx = -dy / len;
        float ny = dx / len;

        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            int segs = 12;
            int darkA = Math.round(fade * 215.0f);
            int rimA = Math.round(fade * 235.0f);
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                float jag0 = Mth.sin(i * 3.7f) * 3.5f * Mth.sin(u0 * Mth.PI);
                float jag1 = Mth.sin((i + 1) * 3.7f) * 3.5f * Mth.sin(u1 * Mth.PI);

                float cx0 = Mth.lerp(u0, x0, x1) + nx * jag0;
                float cy0 = Mth.lerp(u0, y0, y1) + ny * jag0;
                float cx1 = Mth.lerp(u1, x0, x1) + nx * jag1;
                float cy1 = Mth.lerp(u1, y0, y1) + ny * jag1;

                float w0 = 3.8f * Mth.sin(u0 * Mth.PI) * fade;
                float w1 = 3.8f * Mth.sin(u1 * Mth.PI) * fade;
                // Neon cyan-violet rim
                emitQuad(bb, mat, cx0 - nx * (w0 + 1.8f), cy0 - ny * (w0 + 1.8f), cx0 + nx * (w0 + 1.8f), cy0 + ny * (w0 + 1.8f),
                        cx1 + nx * (w1 + 1.8f), cy1 + ny * (w1 + 1.8f), cx1 - nx * (w1 + 1.8f), cy1 - ny * (w1 + 1.8f),
                        130, 235, 255, rimA);
                // Deep void interior crack
                emitQuad(bb, mat, cx0 - nx * w0, cy0 - ny * w0, cx0 + nx * w0, cy0 + ny * w0,
                        cx1 + nx * w1, cy1 + ny * w1, cx1 - nx * w1, cy1 - ny * w1,
                        10, 4, 24, darkA);
            }

            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    public static void drawShockwaveRing(GuiGraphics g, float cx, float cy, float radius, float thickness,
                                         int rgb, float alphaNorm) {
        if (alphaNorm <= 0.02f || radius <= 1.0f) {
            return;
        }
        int r = (rgb >> 16) & 0xFF;
        int gr = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int a = Math.round(Mth.clamp(alphaNorm, 0.0f, 1.0f) * 240.0f);

        float rIn = Math.max(0.5f, radius - thickness);
        float rOut = radius + thickness * 0.5f;
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int segs = 28;
            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                emitQuad(bb, mat,
                        cx + c0 * rIn, cy + s0 * rIn,
                        cx + c0 * rOut, cy + s0 * rOut,
                        cx + c1 * rOut, cy + s1 * rOut,
                        cx + c1 * rIn, cy + s1 * rIn,
                        r, gr, b, a);
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    public static void drawVoidVortex(GuiGraphics g, float cx, float cy, float radius, boolean hovered, boolean pulse, long now) {
        float spin = (now % 60000L) * 0.0045f;
        float activeScale = hovered ? 1.16f : (pulse ? 1.28f : 1.0f);
        float rOuter = radius * activeScale;

        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            // Dark abyss core
            int segs = 24;
            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                bb.vertex(mat, cx, cy, 0.0f).color(8, 3, 20, 235).endVertex();
                bb.vertex(mat, cx + Mth.cos(a0) * rOuter, cy + Mth.sin(a0) * rOuter, 0.0f).color(22, 8, 52, 0).endVertex();
                bb.vertex(mat, cx + Mth.cos(a1) * rOuter, cy + Mth.sin(a1) * rOuter, 0.0f).color(22, 8, 52, 0).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());

            // Rotating cyan/violet event-horizon arcs
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int arm = 0; arm < 3; arm++) {
                float armBase = spin + arm * (Mth.TWO_PI / 3.0f);
                for (int k = 0; k < 8; k++) {
                    float u0 = k / 8.0f;
                    float u1 = (k + 1) / 8.0f;
                    float ang0 = armBase + u0 * 1.45f;
                    float ang1 = armBase + u1 * 1.45f;
                    float rad0 = rOuter * (0.95f - u0 * 0.55f);
                    float rad1 = rOuter * (0.95f - u1 * 0.55f);
                    float w0 = 2.0f * (1.0f - u0 * 0.6f);
                    float w1 = 2.0f * (1.0f - u1 * 0.6f);
                    int r = hovered ? 140 : (pulse ? 110 : 85);
                    int gr = pulse ? 255 : 220;
                    int b = 255;
                    int al = Math.round((1.0f - u0 * 0.5f) * (hovered ? 245.0f : 195.0f));
                    emitQuad(bb, mat,
                            cx + Mth.cos(ang0) * (rad0 - w0), cy + Mth.sin(ang0) * (rad0 - w0),
                            cx + Mth.cos(ang0) * (rad0 + w0), cy + Mth.sin(ang0) * (rad0 + w0),
                            cx + Mth.cos(ang1) * (rad1 + w1), cy + Mth.sin(ang1) * (rad1 + w1),
                            cx + Mth.cos(ang1) * (rad1 - w1), cy + Mth.sin(ang1) * (rad1 - w1),
                            r, gr, b, al);
                }
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    public static void drawDustParticles(GuiGraphics g, List<DesktopSandboxState.DustParticle> particles) {
        if (particles.isEmpty()) {
            return;
        }
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (DesktopSandboxState.DustParticle p : particles) {
                float ratio = p.life / (float) Math.max(1, p.maxLife);
                int alpha = Math.max(0, Math.min(255, Math.round(235.0f * ratio * ratio)));
                int r = (p.color >> 16) & 0xFF;
                int gr = (p.color >> 8) & 0xFF;
                int b = p.color & 0xFF;
                float rad = Math.max(1.2f, p.size * 0.5f * (0.4f + 0.6f * ratio));
                if (p.diamond) {
                    emitQuad(bb, mat, p.x, p.y - rad * 1.4f, p.x + rad * 1.1f, p.y,
                            p.x, p.y + rad * 1.4f, p.x - rad * 1.1f, p.y, r, gr, b, alpha);
                } else {
                    emitQuad(bb, mat, p.x - rad, p.y - rad, p.x + rad, p.y - rad,
                            p.x + rad, p.y + rad, p.x - rad, p.y + rad, r, gr, b, alpha);
                }
            }
            BufferUploader.drawWithShader(bb.end());
        } finally {
            if (bb.building()) {
                bb.discard();
            }
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    public static void drawConceptKnifeCursor(GuiGraphics g, float mx, float my,
                                              List<DesktopSandboxState.CursorTrailPoint> trail,
                                              float swingProgress, long now) {
        // Smooth tapered energy ribbon along cursor velocity history
        int sz = trail.size();
        if (sz >= 2) {
            Matrix4f mat = g.pose().last().pose();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            try {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                for (int i = 0; i < sz - 1; i++) {
                    DesktopSandboxState.CursorTrailPoint p0 = trail.get(i);
                    DesktopSandboxState.CursorTrailPoint p1 = trail.get(i + 1);
                    long age = now - p1.spawnMs();
                    if (age > 180L) {
                        continue;
                    }
                    float u = (i + 1) / (float) sz;
                    float fade = (1.0f - age / 180.0f) * u;
                    float dx = p1.x() - p0.x();
                    float dy = p1.y() - p0.y();
                    float d = (float) Math.hypot(dx, dy);
                    if (d < 0.4f) {
                        continue;
                    }
                    float nx = -dy / d;
                    float ny = dx / d;
                    float hw = 2.6f * fade;
                    int a = Math.round(fade * 175.0f);
                    emitQuad(bb, mat,
                            p0.x() - nx * hw * 0.6f, p0.y() - ny * hw * 0.6f,
                            p0.x() + nx * hw * 0.6f, p0.y() + ny * hw * 0.6f,
                            p1.x() + nx * hw, p1.y() + ny * hw,
                            p1.x() - nx * hw, p1.y() - ny * hw,
                            115, 240, 255, a);
                }
                BufferUploader.drawWithShader(bb.end());
            } finally {
                if (bb.building()) {
                    bb.discard();
                }
                RenderSystem.enableCull();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
            }
        }

        // Crisp spatial cut-point cross at exact cursor + upright 「刀」 typographic glyph beside it
        PoseStack pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(mx, my, 240.0f);
            g.fill(-6, 0, 7, 1, 0xCC66EEFF);
            g.fill(0, -6, 1, 7, 0xCC66EEFF);
            g.fill(-2, 0, 3, 1, 0xFFFFFFFF);
            g.fill(0, -2, 1, 3, 0xFFFFFFFF);

            float bob = Mth.sin(now * 0.005f) * 1.4f;
            float punch = swingProgress > 0.0f ? (1.0f + 0.28f * Mth.sin(swingProgress * Mth.PI)) : 1.0f;
            pose.translate(7.0f, 5.0f + bob, 0.0f);
            pose.scale(punch, punch, 1.0f);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            g.blit(CONCEPT_KNIFE_TEX, 0, 0, 18, 18, 0.0f, 0.0f, 32, 32, 32, 32);
        } finally {
            RenderSystem.disableBlend();
            pose.popPose();
        }
    }

    private static void emitQuad(BufferBuilder bb, Matrix4f mat,
                                 float x0, float y0, float x1, float y1,
                                 float x2, float y2, float x3, float y3,
                                 int r, int g, int b, int a) {
        bb.vertex(mat, x0, y0, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, x1, y1, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, x2, y2, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, x3, y3, 0.0f).color(r, g, b, a).endVertex();
    }
}

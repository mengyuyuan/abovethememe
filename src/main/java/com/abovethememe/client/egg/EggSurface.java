package com.abovethememe.client.egg;

import com.abovethememe.client.shader.ModShaders;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Keep the separate framebuffer isolated from the player's level, projection and input. */
public final class EggSurface {
    public static void world(Matrix4f projection, Runnable draw) {
        var mc = Minecraft.getInstance();
        var mv = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        mv.pushPose();
        try {
            mv.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1,1,1,1);
            draw.run();
        } finally {
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
        }
    }

    static void blit(GuiGraphics gui, int tex, int vision, float age, int x, int y, int w, int h) {
        gui.flush();
        var mat = gui.pose().last().pose();
        int texture = RenderSystem.getShaderTexture(0);
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        try {
            var shader = ModShaders.eggVision;
            if (vision >= 0 && shader != null) {
                shader.safeGetUniform("Vision").set((float) vision);
                shader.safeGetUniform("Age").set(age);
                RenderSystem.setShader(() -> shader);
            } else RenderSystem.setShader(GameRenderer::getPositionTexShader);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            b.vertex(mat, x, y+h, 0).uv(0,0).endVertex();
            b.vertex(mat, x+w, y+h, 0).uv(1,0).endVertex();
            b.vertex(mat, x+w, y, 0).uv(1,1).endVertex();
            b.vertex(mat, x, y, 0).uv(0,1).endVertex();
            BufferUploader.drawWithShader(b.end());
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
    }
}

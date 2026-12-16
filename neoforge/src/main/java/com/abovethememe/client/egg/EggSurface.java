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
        mv.pushMatrix();
        try {
            mv.identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1,1,1,1);
            draw.run();
        } finally {
            mv.popMatrix();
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
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            b.addVertex(mat, x, y+h, 0).setUv(0,0);
            b.addVertex(mat, x+w, y+h, 0).setUv(1,0);
            b.addVertex(mat, x+w, y, 0).setUv(1,1);
            b.addVertex(mat, x, y, 0).setUv(0,1);
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
    }
}

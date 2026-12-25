package com.abovethememe.client.gui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** One GUI batch for the filaments, their soft edges and the knife stroke. */
final class ThreadMesh {
    private final GuiGraphics gui;
    private final Matrix4f pose;
    private final VertexConsumer vertices;

    ThreadMesh(GuiGraphics gui) {
        this.gui = gui;
        pose = gui.pose().last().pose();
        vertices = gui.bufferSource().getBuffer(RenderType.gui());
    }

    static org.joml.Matrix4f handView() {
        return com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix();
    }

    static Vector3f paperPin(Vector3f source) {
        var clip=new org.joml.Vector4f(source,1).mul(handView())
                .mul(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
        if (!clip.isFinite() || clip.w<.045f) return null;
        return new Vector3f((1+clip.x/clip.w)*.5f,(1-clip.y/clip.w)*.5f,clip.w);
    }

    static void paperVertex(VertexConsumer out,float x,float y,float z,float u,float v,int color) {
        out.addVertex(x,y,z).setColor(color).setUv(u,v).setOverlay(0xA0000).setLight(0xF000F0).setNormal(0,0,1);
    }

    private static final Style SCRIPT=Style.EMPTY.withFont(ResourceLocation.fromNamespaceAndPath("minecraft","alt"));

    static FormattedCharSequence script(String glyphs) {
        return FormattedCharSequence.forward(glyphs,SCRIPT);
    }

    static void paperText(MultiBufferSource buffers,Matrix4f pose,FormattedCharSequence text,float x,int color,boolean title) {
        var font=Minecraft.getInstance().font;
        int outline=(color&0xFF000000)|0x192331;
        if (title)
            font.drawInBatch8xOutline(text,x,-4,color,outline,pose,buffers,0xF000F0);
        else
            font.drawInBatch(text,x,-4,color,false,pose,buffers,Font.DisplayMode.NORMAL,0,0xF000F0);
    }

    void vertex(float x, float y, int color) {
        vertices.addVertex(pose,x,y,0).setColor(color);
    }

    void submit() { gui.flush(); }

    static float partial() { return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true); }

    static Vector3f project(Vec3 world, int width, int height) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        var delta = world.subtract(camera.getPosition());
        return project(new Vector3f((float)delta.x,(float)delta.y,(float)delta.z),
                camera.getLookVector(),camera.getUpVector(),mc.options.fov().get(),width,height);
    }

    // The camera quaternion uses different local forward axes on 1.20 and 1.21.
    // Its world-space view and up vectors give the same projection on both versions.
    static Vector3f project(Vector3f delta, Vector3f forward, Vector3f up, float fov, int width, int height) {
        float depth=delta.dot(forward);
        if (depth<=.045f) return null;
        float scale=(float)(.5*height/(Math.tan(Math.toRadians(fov*.5))*depth));
        var right=forward.cross(up,new Vector3f());
        return new Vector3f(width*.5f+delta.dot(right)*scale,height*.5f-delta.dot(up)*scale,depth);
    }
}

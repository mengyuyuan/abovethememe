package com.abovethememe.client.gui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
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

    void vertex(float x, float y, int color) {
        vertices.addVertex(pose,x,y,0).setColor(color);
    }

    void submit() { gui.flush(); }

    static float partial() { return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true); }

    static Vector3f project(Vec3 world, int width, int height) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        var delta = world.subtract(camera.getPosition());
        var point = new Vector3f((float)delta.x,(float)delta.y,(float)delta.z)
                .rotate(camera.rotation().conjugate(new Quaternionf()));
        if (point.z >= -.045f) return null;
        float focal = (float)(.5 * height / Math.tan(Math.toRadians(mc.options.fov().get() * .5)));
        return point.set(width * .5f - point.x * focal / point.z, height * .5f + point.y * focal / point.z, -point.z);
    }
}

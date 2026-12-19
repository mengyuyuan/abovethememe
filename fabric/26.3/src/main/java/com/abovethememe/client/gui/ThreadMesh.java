package com.abovethememe.client.gui;

import com.abovethememe.fabric.client.render.Actors;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** One immutable GUI state, packed as XY + ARGB. No per-segment render state or backend calls. */
final class ThreadMesh {
    private final GuiGraphicsExtractor gui;
    private int[] vertices = new int[3072];
    private int count;

    ThreadMesh(GuiGraphicsExtractor gui) { this.gui = gui; }

    void vertex(float x, float y, int color) {
        if (count == vertices.length) vertices = Arrays.copyOf(vertices,count * 2);
        vertices[count++] = Float.floatToRawIntBits(x);
        vertices[count++] = Float.floatToRawIntBits(y);
        vertices[count++] = color;
    }

    void submit() {
        if (count > 0) gui.guiRenderState.addGuiElement(new Strands(vertices,count,new Matrix3x2f(gui.pose()),
                gui.scissorStack.peek(),new ScreenRectangle(0,0,gui.guiWidth(),gui.guiHeight())));
    }

    private record Strands(int[] vertices, int count, Matrix3x2f pose, ScreenRectangle scissorArea,
                           ScreenRectangle bounds) implements GuiElementRenderState {
        public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        public void buildVertices(VertexConsumer out) {
            for (int i = 0; i < count; i += 3) {
                float x = Float.intBitsToFloat(vertices[i]);
                float y = Float.intBitsToFloat(vertices[i+1]);
                out.addVertex(pose.m00()*x + pose.m10()*y + pose.m20(),
                        pose.m01()*x + pose.m11()*y + pose.m21(),0).setColor(vertices[i+2]);
            }
        }
    }

    static float partial() { return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true); }

    static Vector3f project(Vec3 world, int width, int height) {
        var camera = Actors.camera();
        var delta = world.subtract(camera.pos);
        var clip = new Vector4f((float)delta.x,(float)delta.y,(float)delta.z,1)
                .mul(camera.viewRotationMatrix).mul(camera.projectionMatrix);
        if (clip.w < .045f) return null;
        return new Vector3f((1+clip.x/clip.w)*.5f*width,(1-clip.y/clip.w)*.5f*height,clip.w);
    }
}

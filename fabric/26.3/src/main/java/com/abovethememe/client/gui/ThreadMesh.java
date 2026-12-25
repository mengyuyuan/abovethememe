package com.abovethememe.client.gui;

import com.abovethememe.fabric.client.render.Actors;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import com.abovethememe.fabric.client.render.MultiBufferSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** One immutable GUI state, packed as XY + ARGB. No per-segment render state or backend calls. */
final class ThreadMesh {
    private final GuiGraphicsExtractor gui;
    private int[] vertices = new int[3072];
    private int count;

    ThreadMesh(GuiGraphicsExtractor gui) { this.gui = gui; }

    static org.joml.Matrix4f handView() {
        return com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
    }

    static Vector3f paperPin(Vector3f source) {
        var c=Actors.camera();
        var clip=new Vector4f(source,1).mul(c.viewRotationMatrix).mul(c.projectionMatrix);
        if (!clip.isFinite() || clip.w<.045f) return null;
        return new Vector3f((1+clip.x/clip.w)*.5f,(1-clip.y/clip.w)*.5f,clip.w);
    }

    static void paperVertex(VertexConsumer out,float x,float y,float z,float u,float v,int color) {
        out.addVertex(x,y,z).setColor(color).setUv(u,v).setOverlay(0xA0000).setLight(0xF000F0).setNormal(0,0,1);
    }

    private static final Style SCRIPT=Style.EMPTY.withFont(new FontDescription.Resource(Identifier.withDefaultNamespace("alt")));

    static FormattedCharSequence script(String glyphs) {
        return FormattedCharSequence.forward(glyphs,SCRIPT);
    }

    static void paperText(MultiBufferSource buffers,Matrix4f pose,FormattedCharSequence text,float x,int color,boolean title) {
        var font=Minecraft.getInstance().font;
        int outline=(color&0xFF000000)|0x192331;
        var visitor=new Font.GlyphVisitor() {
            @Override public void acceptRenderable(net.minecraft.client.gui.font.TextRenderable glyph) {
                glyph.render(pose,buffers.getBuffer(glyph.renderType(Font.DisplayMode.NORMAL)),0xF000F0,false);
            }
        };
        if (title) {
            font.prepare8xTextOutline(text,x,-4,outline).visit(visitor);
            pose.translate(0,0,.03f);
        }
        font.prepareText(text,x,-4,color,false,false,0).visit(visitor);
    }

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

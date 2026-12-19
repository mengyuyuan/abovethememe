package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.vertex.*;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.joml.*;

/** UI meshes participate in the same clipping, ordering and render passes as vanilla widgets. */
public final class GuiMeshes {
    private GuiMeshes() {}
    public static void register() { PictureInPictureRendererRegistry.register(ctx->new Renderer()); }
    public static Matrix4f matrix(GuiGraphicsExtractor graphics) {
        var p=graphics.pose();
        return new Matrix4f().m00(p.m00()).m01(p.m01()).m10(p.m10()).m11(p.m11()).m30(p.m20()).m31(p.m21());
    }
    public static void entity(GuiGraphicsExtractor gui,int x,int bottom,int scale,Vector3f translation,
                               Quaternionf rotation,Quaternionf camera,LivingEntity entity) {
        var state=Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(entity,1);
        state.shadowPieces.clear();
        state.outlineColor=0;
        state.nameTag=null;
        int half=java.lang.Math.max(1,java.lang.Math.round(state.boundingBoxHeight*scale*.5f));
        int padding=java.lang.Math.max(4,scale/2);
        int width=java.lang.Math.max(scale,java.lang.Math.round(state.boundingBoxWidth*scale));
        translation=new Vector3f(translation).add(0,half/(float)scale,0);
        gui.entity(state,scale,translation,rotation,camera,x-width,bottom-2*half-padding,x+width,bottom+padding);
    }

    private record Colors(MultiBufferSource.Recorded stream,boolean triangles,ScreenRectangle scissorArea,
                          ScreenRectangle bounds) implements GuiElementRenderState {
        public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        public void buildVertices(VertexConsumer out) { stream.emitGui(out,triangles); }
    }
    public static void colors(GuiGraphicsExtractor gui,MultiBufferSource.Recorded stream,boolean triangles) {
        if (!stream.empty()) gui.guiRenderState.addGuiElement(new Colors(stream,triangles,gui.scissorStack.peek(),
                new ScreenRectangle(0,0,gui.guiWidth(),gui.guiHeight())));
    }

    /** A short-lived buffer for the layered 3D parts of a developed photograph. */
    public static final class Preview implements MultiBufferSource {
        private final Map<RenderType,MultiBufferSource.Recorded> streams=new LinkedHashMap<>();
        @Override public VertexConsumer getBuffer(RenderType layer) {
            return streams.computeIfAbsent(layer,l->new MultiBufferSource.Recorded());
        }
        public void finish(GuiGraphicsExtractor gui,int x,int y,int w,int h) {
            if (streams.isEmpty() || w<=0 || h<=0) return;
            var pose=new Matrix3x2f(gui.pose());
            var scissor=gui.scissorStack.peek();
            var bounds=PictureInPictureRenderState.getBounds(x,y,x+w,y+h,pose,scissor);
            if (bounds!=null) gui.guiRenderState.addPicturesInPictureState(new Display(
                    x,y,x+w,y+h,pose,scissor,bounds,streams));
        }
    }
    private record Display(int x0,int y0,int x1,int y1,Matrix3x2fc pose,ScreenRectangle scissorArea,
            ScreenRectangle bounds,Map<RenderType,MultiBufferSource.Recorded> streams) implements PictureInPictureRenderState {
        @Override public float scale() {return 1;}
    }
    private static final class Renderer extends PictureInPictureRenderer<Display> {
        @Override public Class<Display> getRenderStateClass() {return Display.class;}
        @Override protected float getTranslateY(int height,int scale) {return height*.5f;}
        @Override protected String getTextureLabel() {return "Above the Meme photograph";}
        @Override protected void renderToTexture(Display display,PoseStack poses,SubmitNodeCollector collector) {
            poses.translate(-.5*(display.x0+display.x1),-.5*(display.y0+display.y1),0);
            display.streams.forEach((layer,stream)->{
                if (!stream.empty()) collector.submitCustomGeometry(poses,layer,stream::emit);
            });
        }
    }

    public record Step(int index,Runnable task) {}
    public record Marker(Runnable task,ScreenRectangle bounds) implements GuiElementRenderState {
        public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        public ScreenRectangle scissorArea() { return null; }
        public void buildVertices(VertexConsumer out) {}
    }
    public static void after(GuiGraphicsExtractor gui,Runnable task) {
        gui.nextStratum();
        gui.guiRenderState.addGuiElement(new Marker(task,new ScreenRectangle(0,0,gui.guiWidth(),gui.guiHeight())));
        gui.nextStratum();
    }

}

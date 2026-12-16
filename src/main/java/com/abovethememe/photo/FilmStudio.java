package com.abovethememe.photo;

import com.abovethememe.client.egg.EggSurface;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/** Photograph the local public renderer into a transparent target. No screen, world background or HUD readback. */
final class FilmStudio {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final int LIGHT=LightTexture.FULL_BRIGHT,OVERLAY=OverlayTexture.NO_OVERLAY;
    private static TextureTarget target;
    interface Painter { void draw(PoseStack pose,MultiBufferSource buffers); }

    static void clear() {
        if (target!=null) { target.destroyBuffers();target=null; }
    }
    static FilmArt actor(Entity mob) {
        if (mob==null || mob.isInvisible()) return null;
        float h=mob.getBbHeight(),w=mob.getBbWidth();
        float span=Math.max(.25f,Math.max(1.28f*h,1.8f*w));
        var renderer=mc.getEntityRenderDispatcher().getRenderer(mob);
        var views=render(64,6,span,(pose,out)->{
            pose.translate(0,-h/2,0);
            pose.mulPose(Axis.YP.rotationDegrees(FilmObjects.facing(mob)));
            renderer.render(mob,mob.getYRot(),1,pose,out,LIGHT);
        });
        return FilmHull.build(mob.getType().getDescription().getString(),1,views,0,h/2,span);
    }
    static FilmArt block(BlockState state) {
        var block=state.getBlock();
        var tile=block instanceof EntityBlock factory?factory.newBlockEntity(BlockPos.ZERO,state):null;
        if (tile!=null) tile.setLevel(mc.level);
        var renderer=tile==null?null:mc.getBlockEntityRenderDispatcher().getRenderer(tile);
        var views=render(32,6,1,(pose,out)->{
            pose.translate(-.5,-.5,-.5);
            mc.getBlockRenderer().renderSingleBlock(state,pose,out,LIGHT,OVERLAY);
            if (renderer!=null) renderer.render(tile,1,pose,out,LIGHT,OVERLAY);
        });
        return FilmHull.build(block.getName().getString(),FilmCapture.shape(state),views,.5f,.5f,1);
    }
    static FilmArt item(ItemStack item) {
        var views=render(60,1,1,(pose,out)->mc.getItemRenderer().renderStatic(item,ItemDisplayContext.GUI,
                LIGHT,OVERLAY,pose,out,mc.level,0));
        return FilmHull.icon(item.getHoverName().getString(),views.get(0));
    }
    private static List<FilmArt.Ink> render(int size,int count,float span,Painter painter) {
        var buffers=mc.renderBuffers().bufferSource();
        buffers.endBatch();
        if (target==null) target=new TextureTarget(192,128,true,Minecraft.ON_OSX);
        float half=span*.5f;
        var projection=new Matrix4f().setOrtho(-half,half,-half,half,.01f,160);
        EggSurface.world(projection,()->{
            target.setClearColor(0,0,0,0);
            target.clear(Minecraft.ON_OSX);
            for (int side=0;side<count;side++) {
                target.bindWrite(false);
                RenderSystem.viewport(side%3*size,target.height-(1+side/3)*size,size,size);
                var pose=new PoseStack();
                pose.translate(0,0,-span-1);
                pose.mulPose(side<4?Axis.YP.rotationDegrees(-90*side):Axis.XP.rotationDegrees(side==4?90:-90));
                try { painter.draw(pose,buffers); }
                finally { buffers.endBatch(); }
            }
        });
        var result=new ArrayList<FilmArt.Ink>();
        // Vanilla screenshots force every pixel opaque, which would turn the visual hull into a cube.
        try (var image=new NativeImage(target.width,target.height,false)) {
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0,false);
            image.flipY();
            for (int side=0;side<count;side++) {
                var pixels=new int[size*size];
                for (int y=0;y<size;y++) for (int x=0;x<size;x++)
                    pixels[y*size+x]=image.getPixelRGBA(side%3*size+x,side/3*size+y);
                result.add(new FilmArt.Ink(size,size,pixels));
            }
        }
        return result;
    }
}

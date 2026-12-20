package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.vertex.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.*;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.renderer.feature.phase.TranslucentFeatureRenderPhase;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Submit ordinary draws to the frame. Only materialize vertices when a feature actually reads
 * them (cut planes, photographic capture, the ink dissolve and offscreen film exposures). */
public final class Scene {
    private Scene() {}
    private static final BlockDisplayContext BLOCK=BlockDisplayContext.create();

    public static SubmitNodeCollector collector(MultiBufferSource out) {
        if (out instanceof MultiBufferSource.BufferSource stream && stream.collector()!=null) return stream.collector();
        return new Capture(out);
    }

    public static void item(ItemStack stack,ItemDisplayContext mode,int light,int overlay,PoseStack poses,
                            MultiBufferSource out,Level world,int seed) {
        if (stack.isEmpty()) return;
        var state=new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state,stack,mode,world,null,seed);
        state.submit(poses,collector(out),light,overlay,0);
    }

    public static void block(BlockState block,PoseStack poses,MultiBufferSource out,int light,int overlay) {
        var state=new BlockModelRenderState();
        new BlockModelResolver(Minecraft.getInstance().getModelManager()).update(state,block,BLOCK);
        state.submit(poses,collector(out),light,overlay,0);
    }

    public static <E extends BlockEntity,S extends BlockEntityRenderState> void tile(BlockEntityRenderer<E,S> renderer,
                   E tile,float partial,PoseStack poses,MultiBufferSource out,int light,int overlay) {
        var state=renderer.createRenderState();
        var camera=Actors.camera();
        renderer.extractRenderState(tile,state,partial,camera.pos,null);
        state.lightCoords=light;
        renderer.submit(state,poses,collector(out),camera);
    }

    @SuppressWarnings({"rawtypes","unchecked"})
    public static Identifier texture(EntityRenderer renderer,Entity entity,float partial) {
        if (renderer instanceof LivingEntityRenderer living)
            return living.getTextureLocation((LivingEntityRenderState)renderer.createRenderState(entity,partial));
        if (renderer instanceof Actors.Direct direct) return direct.getTextureLocation(entity);
        return null;
    }

    @SuppressWarnings({"rawtypes","unchecked"})
    public static void actor(EntityRenderer renderer,Entity actor,float yaw,float partial,PoseStack poses,
                             MultiBufferSource out,int light) {
        var state=renderer.createRenderState(actor,partial);
        if (state instanceof Actors.Direct.State<?> direct) direct.yaw=yaw;
        state.lightCoords=light;
        renderer.submit(state,poses,collector(out),Actors.camera());
    }

    public static void entity(Entity actor,double x,double y,double z,float yaw,float partial,
                              PoseStack poses,MultiBufferSource out,int light,boolean shadow) {
        var dispatcher=Minecraft.getInstance().getEntityRenderDispatcher();
        var state=dispatcher.extractEntity(actor,partial);
        state.lightCoords=light;
        if (!shadow) state.shadowPieces.clear();
        if (state instanceof Actors.Direct.State<?> direct) direct.yaw=yaw;
        dispatcher.submit(state,Actors.camera(),x,y,z,poses,collector(out));
    }

    public static Identifier texture(RenderType type) {
        var binding=type.state.textures.get("Sampler0");
        return binding==null?null:binding.location();
    }

    /** Immediate geometry collector. Collision outlines, labels and shadows stay out of the saved model. */
    public static class Capture extends SubmitNodeCollection implements SubmitNodeCollector {
        protected final MultiBufferSource out;
        public Capture(MultiBufferSource out) {
            super(false,new TranslucentFeatureRenderPhase());
            this.out=out;
        }
        @Override public OrderedSubmitNodeCollector order(int n) {return this;}
        @Override public <S> void submitModel(Model<? super S> model,S state,PoseStack poses,RenderType type,
                                               int light,int overlay,int color,UvMapping uv,int outline) {
            var vertices=out.getBuffer(type);
            if (uv!=null) vertices=uv.wrap(vertices);
            model.setupAnim(state);
            model.renderToBuffer(poses,vertices,light,overlay,color);
        }
        @Override public void submitCustomGeometry(PoseStack poses,RenderType type,CustomGeometryRenderer emit) {
            emit.render(poses.last(),out.getBuffer(type));
        }
        @Override public void submitBlockModel(PoseStack poses,RenderType type,List<BlockStateModelPart> parts,
                                               int[] colors,int light,int overlay,int outline) {
            var instance=new QuadInstance();
            instance.setLightCoords(light);
            instance.setOverlayCoords(overlay);
            var target=out.getBuffer(type);
            for (var part:parts) {
                for (Direction side:Direction.values()) emit(part.getQuads(side),instance,poses,colors,target);
                emit(part.getQuads(null),instance,poses,colors,target);
            }
        }
        private static int tint(int[] colors,BakedQuad quad) {
            int idx=quad.materialInfo().tintIndex();
            return idx>=0 && idx<colors.length?colors[idx]:-1;
        }
        private static void emit(List<BakedQuad> quads,QuadInstance instance,PoseStack poses,int[] colors,VertexConsumer target) {
            for(var quad:quads) {
                instance.setColor(tint(colors,quad));
                target.putBakedQuad(poses.last(),quad,instance);
            }
        }
        @Override public void submitItem(PoseStack poses,ItemDisplayContext mode,int light,int overlay,int outline,
                                         int[] colors,ItemQuads quads,ItemStackRenderState.FoilType foil) {
            var instance=new QuadInstance();
            instance.setLightCoords(light);
            instance.setOverlayCoords(overlay);
            for (var quad:quads.all()) {
                instance.setColor(tint(colors,quad));
                out.getBuffer(quad.materialInfo().itemRenderType()).putBakedQuad(poses.last(),quad,instance);
            }
        }
    }

    private static final java.util.concurrent.atomic.AtomicLong textureIds=new java.util.concurrent.atomic.AtomicLong();
    public static Identifier register(String name,net.minecraft.client.renderer.texture.AbstractTexture texture) {
        Identifier key=Identifier.fromNamespaceAndPath("abovethememe","dynamic/"+name+"/"+textureIds.incrementAndGet());
        Minecraft.getInstance().getTextureManager().register(key,texture);
        return key;
    }

    public static float sunAngle(float partial) {
        var probe=Minecraft.getInstance().gameRenderer.mainCamera().attributeProbe();
        return probe.getValue(net.minecraft.world.attribute.EnvironmentAttributes.SUN_ANGLE,partial)
                * ((float)Math.PI/180f);
    }

    public static void lineBox(PoseStack stack, VertexConsumer out, net.minecraft.world.phys.AABB box,
                               float r,float g,float b,float a) {
        int color=net.minecraft.util.ARGB.colorFromFloat(a,r,g,b);
        var p=stack.last();
        for (int axis=0;axis<3;axis++) {
            int step=1<<axis;
            float dx=axis==0?1:0,dy=axis==1?1:0,dz=axis==2?1:0;
            for (int corner=0;corner<8;corner++) {
                if ((corner&step)!=0) continue;
                for (int end=corner;end<=corner+step;end+=step) {
                    out.addVertex(p,(float)((end&1)==0?box.minX:box.maxX),
                            (float)((end&2)==0?box.minY:box.maxY),(float)((end&4)==0?box.minZ:box.maxZ))
                            .setColor(color).setNormal(p,dx,dy,dz).setLineWidth(2);
                }
            }
        }
    }

}

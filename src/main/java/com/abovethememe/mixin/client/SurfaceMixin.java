package com.abovethememe.mixin.client;

import com.abovethememe.client.render.ItemSurface;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ItemRenderer.class)
public abstract class SurfaceMixin {
    @Unique private LivingEntity above$wearer;
    @Unique private ItemSurface above$surface;

    @WrapMethod(method="renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void above$held(LivingEntity entity,ItemStack stack,ItemDisplayContext display,boolean left,PoseStack pose,
                            MultiBufferSource buffers,Level level,int light,int overlay,int seed,Operation<Void> next) {
        var old=above$wearer;
        above$wearer=display.firstPerson() || display==ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || display==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND ? entity : null;
        try { next.call(entity,stack,display,left,pose,buffers,level,light,overlay,seed); }
        finally { above$wearer=old; }
    }

    @WrapMethod(method="render")
    private void above$paint(ItemStack stack,ItemDisplayContext display,boolean left,PoseStack pose,
                             MultiBufferSource buffers,int light,int overlay,BakedModel model,Operation<Void> next) {
        var old=above$surface;
        above$surface=ItemSurface.of((ItemRenderer)(Object)this,stack,above$wearer,buffers);
        try { next.call(stack,display,left,pose,buffers,light,overlay,model); }
        finally { above$surface=old; }
    }

    @WrapOperation(method="renderModelLists",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/entity/ItemRenderer;renderQuadList(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;Lnet/minecraft/world/item/ItemStack;II)V"))
    private void above$surfaceQuads(ItemRenderer renderer,PoseStack pose,VertexConsumer target,List<BakedQuad> faces,
                                    ItemStack stack,int light,int overlay,Operation<Void> next) {
        var view=above$surface;
        if (view==null || view.stack()!=stack || faces.isEmpty()) {
            next.call(renderer,pose,target,faces,stack,light,overlay);
            return;
        }
        for (int start=0;start<faces.size();) {
            var sprite=faces.get(start).getSprite();
            int end=start+1;
            while (end<faces.size() && faces.get(end).getSprite()==sprite) end++;
            var live=view.live(sprite);
            var texture=live==null ? view.material(sprite) : null;
            var type=RenderType.entityTranslucent(texture==null ? sprite.atlasLocation() : texture);
            var buffer=ItemRenderer.getFoilBufferDirect(view.buffers(),type,true,stack.hasFoil());
            List<BakedQuad> batch=faces.subList(start,end);
            if (texture!=null || live!=null) {
                batch=new ArrayList<>(end-start);
                for (int i=start;i<end;i++) batch.add(ItemSurface.remap(faces.get(i),live));
            }
            next.call(renderer,pose,buffer,batch,stack,light,overlay);
            start=end;
        }
    }

    @Inject(method="onResourceManagerReload",at=@At("HEAD"))
    private void above$clear(ResourceManager resources,CallbackInfo ci) { ItemSurface.clear(); }
}

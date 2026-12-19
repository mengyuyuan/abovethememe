package com.abovethememe.fabric.client.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Select one variant per block. Reuse its parts on every face, including unculled quads.
 * An item's layers each own a different tint palette, even when they share a sprite. */
public final class ModelFaces {
    private ModelFaces() {}

    public static final class Block {
        private final BlockStateModel model;
        private final List<BlockStateModelPart> parts=new ArrayList<>(1);
        Block(BlockState state, RandomSource random) {
            model=Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
            model.collectParts(random,parts);
        }
        public TextureAtlasSprite particle() { return model.particleMaterial().sprite(); }
        public List<BakedQuad> quads(Direction side) {
            if (parts.size()==1) return parts.getFirst().getQuads(side);
            if (parts.isEmpty()) return List.of();
            List<BakedQuad> result=new ArrayList<>();
            for (var part:parts) result.addAll(part.getQuads(side));
            return result;
        }
    }

    public static Block block(BlockState state,RandomSource random) { return new Block(state,random); }

    public static int tint(BlockState state, BlockAndTintGetter level, BlockPos pos, int index) {
        if (index<0) return -1;
        var source=Minecraft.getInstance().getBlockColors().getTintSource(state,index);
        if (source==null) return -1;
        return level==null || pos==null ? source.color(state) : source.colorInWorld(state,level,pos);
    }

    public static ItemStackRenderState item(ItemStack stack) {
        var mc=Minecraft.getInstance();
        var layers=new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(layers,stack,ItemDisplayContext.NONE,mc.level,null,0);
        return layers;
    }

    public record Face(BakedQuad quad,int tint) {}

    public static List<Face> capture(BlockState state, ItemStack stack) {
        List<Face> faces=new ArrayList<>();
        if (state!=null) {
            var model=block(state,RandomSource.create(42));
            for (var part:model.parts) {
                for (var side:Direction.values()) addBlock(faces,state,part.getQuads(side));
                addBlock(faces,state,part.getQuads(null));
            }
        } else {
            var item=item(stack);
            for (int i=0;i<item.activeLayerCount;i++) {
                var layer=item.layers[i];
                var colors=layer.tintLayers;
                for (var quad:layer.quads.all()) {
                    int index=quad.materialInfo().tintIndex();
                    int color=colors!=null && index>=0 && index<colors.size()?colors.getInt(index):-1;
                    faces.add(new Face(quad,color));
                }
            }
        }
        return faces;
    }
    private static void addBlock(List<Face> out,BlockState state,List<BakedQuad> quads) {
        for(var q:quads) out.add(new Face(q,tint(state,null,null,q.materialInfo().tintIndex())));
    }
}

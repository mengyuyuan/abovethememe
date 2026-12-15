package com.abovethememe.client.render;

import com.abovethememe.client.vfx.GraftedBlockWorldRenderer;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockSurfaces;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;

/** Draw the actual state's model with its current orientation, neighbor connections
 * and model data. A position carries paint, never a replacement block state. */
public final class WorldSurface {
    private WorldSurface() {}
    private static final Direction[] SIDES={null,Direction.NORTH,Direction.SOUTH,Direction.WEST,
            Direction.EAST,Direction.UP,Direction.DOWN};
    private static final float[] WHITE={1,1,1,1};
    public static void render(Minecraft mc,PoseStack poses,MultiBufferSource.BufferSource buffers,Frustum frustum) {
        var world=mc.level;
        if (world==null || BlockSurfaces.CLIENT.isEmpty()) return;
        var models=mc.getBlockRenderer();
        var used=new HashSet<RenderType>();
        var random=RandomSource.create(42L);
        int[] lights=new int[4];
        for (var entry:BlockSurfaces.CLIENT.entrySet()) {
            var pos=BlockPos.of(entry.getKey());
            if (!world.hasChunkAt(pos) || !frustum.isVisible(new AABB(pos).inflate(1))) continue;
            var state=world.getBlockState(pos);
            if (!entry.getValue().matches(state)) continue;
            if (BlockMechanicManager.hasFlag(world,pos,BlockMechanicManager.BLOCK_OPACITY|BlockMechanicManager.BLOCK_TRANSPARENCY)
                    || BlockMechanicManager.hasGraftFlag(world,pos,BlockMechanicManager.GRAFT_FLOW_WATER
                    |BlockMechanicManager.GRAFT_FLOW_LAVA|BlockMechanicManager.GRAFT_TRANSPARENT
                    |BlockMechanicManager.GRAFT_OPAQUE)) continue;
            var ink=ItemSurface.world(entry.getValue().paint(),buffers);
            var model=models.getBlockModel(state);
            var offset=state.getOffset(world,pos);
            poses.pushPose();
            try {
                poses.translate(pos.getX()+offset.x,pos.getY()+offset.y,pos.getZ()+offset.z);
                var data=model.getModelData(world,pos,state,GraftedBlockWorldRenderer.modelData(pos));
                long seed=state.getSeed(pos);
                for (var side:SIDES) {
                    if (side!=null && !Block.shouldRenderFace(state,world,pos,side,pos.relative(side))) continue;
                    random.setSeed(seed);
                    for (var face:model.getQuads(state,side,random,data,null)) {
                        var tile=face.getSprite();
                        var live=ink==null ? null : ink.live(tile);
                        var texture=live!=null || ink==null ? null : ink.material(tile);
                        var type=RenderType.entityCutout(texture==null ? tile.atlasLocation() : texture);
                        var quad=live!=null ? ItemSurface.remap(face,live)
                                : texture!=null ? ItemSurface.local(face) : face;
                        int light=LevelRenderer.getLightColor(world,state,side==null ? pos : pos.relative(side));
                        java.util.Arrays.fill(lights,light);
                        float shade=world.getShade(face.getDirection(),face.isShade());
                        used.add(type);
                        buffers.getBuffer(type).putBulkData(poses.last(),quad,WHITE,shade,shade,shade,
                                1f,lights,OverlayTexture.NO_OVERLAY,false);
                    }
                }
            } catch (RuntimeException | LinkageError incompatible) {
                models.renderSingleBlock(state,poses,buffers,LevelRenderer.getLightColor(world,pos),OverlayTexture.NO_OVERLAY);
            } finally {
                poses.popPose();
            }
        }
        for (var type:used) buffers.endBatch(type);
    }
}

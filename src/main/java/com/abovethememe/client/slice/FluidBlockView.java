package com.abovethememe.client.slice;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** Render a moving, isolated source through the game's fluid renderer. Never place a source or send fluid ticks. */
record FluidBlockView(Level level, BlockPos origin, FluidState fluid) implements BlockAndTintGetter {
    static void draw(AbstractClientPlayer p, ISeveredCapability cap, int form, float pt, float melt,
                     PoseStack stack, MultiBufferSource buffers, int light) {
        draw(p,cap.getPigment(),form,p.tickCount+pt,melt,stack,buffers,light);
    }
    static void draw(AbstractClientPlayer p,int tint,int form,float time,float melt,
                     PoseStack stack,MultiBufferSource buffers,int light) {
        boolean lava=form==LivingLiquefactionHandler.LIQUID_LAVA;
        FluidState state=(lava ? Fluids.LAVA : Fluids.WATER).defaultFluidState();
        BlockPos pos=p.blockPosition();
        var view=new FluidBlockView(p.level(),pos,state);
        stack.pushPose();
        try {
            float amount=Mth.clamp(melt*1.6f,.04f,1);
            stack.scale(amount,amount,amount);
            var layer=RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS,false);
            var vertices=new FluidVertices(buffers.getBuffer(layer),stack.last(),pos,tint,lava);
            Minecraft.getInstance().getBlockRenderer().renderLiquid(pos,view,vertices,state.createLegacyBlock(),state);
            if (!ClientConfig.useFormSkins()) return;
            if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(layer);
            float height=vertices.top>0 ? vertices.top : state.getOwnHeight();
            // Keep the footprint on the block grid. Rotate the texture by quarter turns.
            stack.translate(0,height*.5f,0);
            stack.mulPose(Axis.YP.rotationDegrees(-p.getDirection().toYRot()));
            new SkinWrap(p,stack,buffers,time,lava ? SkinGlint.LAVA : SkinGlint.WATER,
                    tint,lava ? LightTexture.FULL_BRIGHT : light,1.006f,height+.006f,1.006f).draw();
        } finally { stack.popPose(); }
    }

    @Override public BlockState getBlockState(BlockPos pos) {
        return pos.equals(origin) ? fluid.createLegacyBlock() : Blocks.AIR.defaultBlockState();
    }
    @Override public FluidState getFluidState(BlockPos pos) {
        return pos.equals(origin) ? fluid : Fluids.EMPTY.defaultFluidState();
    }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return level.getBlockTint(pos,resolver); }
    @Override public float getShade(Direction dir, boolean shade) { return level.getShade(dir,shade); }
    @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
}

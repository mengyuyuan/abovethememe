package com.abovethememe.client.slice;

import com.abovethememe.core.conceptknife.LivingGate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;

/** Draw the game's live block models and animated portal shaders without writing blocks to the level. */
final class GateMesh {
    private final PoseStack stack;
    private final MultiBufferSource buffers;

    GateMesh(PoseStack stack, MultiBufferSource buffers) {
        this.stack=stack;
        this.buffers=buffers;
    }

    void draw(AbstractClientPlayer p, int kind, float time, float yaw, float side) {
        if (kind == LivingGate.END) end(p,time);
        else if (kind == LivingGate.GATEWAY) gateway(p,time);
        else nether(p,time,yaw,side);
    }

    private void nether(AbstractClientPlayer p, float time, float yaw, float side) {
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        var opening=Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS,Direction.Axis.X);
        // The default item pass can be flushed after the skin and fail its depth test.
        // Submit the live model on one atlas layer, then overlay the portrait.
        var layer=RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS,false);
        MultiBufferSource portal=ignored -> buffers.getBuffer(layer);
        for (int x=-1; x<1; x++) for (int y=0; y<3; y++) {
            stack.pushPose();
            try {
                stack.translate(x,y+.015f,-.5f);
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(opening,stack,portal,
                        LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            } finally { stack.popPose(); }
        }
        if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(layer);
        stack.translate(0,1.515,side*.132f);
        if (side<0) stack.mulPose(Axis.YP.rotationDegrees(180));
        SkinGlint.portal(p,stack,buffers,time,1.76f,2.88f);
    }

    private void end(AbstractClientPlayer p, float time) {
        var vc=buffers.getBuffer(RenderType.endPortal());
        face(vc,Direction.UP,1.5f,.09f,.13f);
        face(vc,Direction.DOWN,1.5f,.09f,.13f);
        stack.translate(0,.137,0);
        stack.mulPose(Axis.XP.rotationDegrees(-90));
        SkinGlint.portal(p,stack,buffers,time,1.89f,2.82f);
    }

    private void gateway(AbstractClientPlayer p, float time) {
        stack.translate(0,.515,0);
        var vc=buffers.getBuffer(RenderType.endGateway());
        for (var d : Direction.values()) face(vc,d,.5f,-.5f,.5f);
        for (var d : Direction.Plane.HORIZONTAL) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(-d.toYRot()));
            stack.translate(0,0,.506);
            SkinGlint.portal(p,stack,buffers,time,.75f,.94f);
            stack.popPose();
        }
    }

    private void face(VertexConsumer vc, Direction d, float r, float lo, float hi) {
        var matrix=stack.last().pose();
        if (d.getAxis()==Direction.Axis.Y) {
            float y=d==Direction.UP?hi:lo, z=r*d.getStepY();
            GateRenderer.position(vc,matrix,-r,y,-z);
            GateRenderer.position(vc,matrix,-r,y,z);
            GateRenderer.position(vc,matrix,r,y,z);
            GateRenderer.position(vc,matrix,r,y,-z);
        } else {
            float x=r*d.getStepX(), z=r*d.getStepZ();
            GateRenderer.position(vc,matrix,x-z,lo,z+x);
            GateRenderer.position(vc,matrix,x+z,lo,z-x);
            GateRenderer.position(vc,matrix,x+z,hi,z-x);
            GateRenderer.position(vc,matrix,x-z,hi,z+x);
        }
    }
}

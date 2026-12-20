package com.abovethememe.client.yulong;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,value=Dist.CLIENT)
public final class StationDisplay {
    private StationDisplay() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        XiaoshiClient.tick();
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        XiaoshiClient.hud(event.getGuiGraphics());
    }
    @SubscribeEvent public static void projection(RenderLevelStageEvent event) {
        if (event.getStage()==RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            YulongOptics.show(new org.joml.Matrix4f(event.getModelViewMatrix()).mul(event.getPoseStack().last().pose()),
                    event.getProjectionMatrix(),event.getCamera().getPosition(),event.getFrustum(),event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        if (event.getStage()==RenderLevelStageEvent.Stage.AFTER_PARTICLES)
            XiaoshiClient.world(event.getPoseStack(),event.getCamera().getPosition(),event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    static VertexBuffer upload() {
        var format=DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL;
        try(var storage=new ByteBufferBuilder(768*1024)) {
            var b=new BufferBuilder(storage,VertexFormat.Mode.QUADS,format);
            YulongOptics.emit((x,y,z,u,v,mat,ao,axis,nx,ny,nz)-> b.addVertex(x,y,z)
                    .setUv(u,v).setColor(mat,ao,axis,255).setNormal(nx,ny,nz));
            var vb=new VertexBuffer(VertexBuffer.Usage.STATIC);
            try {
                vb.bind();
                vb.upload(b.buildOrThrow());
                return vb;
            } catch(RuntimeException e) {
                vb.close();
                throw e;
            } finally {
                VertexBuffer.unbind();
            }
        }
    }

    static void vertex(com.mojang.blaze3d.vertex.PoseStack stack, com.mojang.blaze3d.vertex.VertexConsumer vc,
                       float x, float y, float z, int alpha) {
        pixel(stack,vc,x,y,z,0x48ffd2,alpha);
    }

    static void pixel(com.mojang.blaze3d.vertex.PoseStack stack, com.mojang.blaze3d.vertex.VertexConsumer vc,
                      float x, float y, float z, int rgb, int alpha) {
        var pose=stack.last();
        vc.addVertex(pose.pose(),x,y,z).setColor((rgb>>>16)&255,(rgb>>>8)&255,rgb&255,alpha).setUv(.5f,.5f)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(0xf000f0).setNormal(pose,0,1,0);
    }
}

package com.abovethememe.client.yulong;

import com.abovethememe.AboveTheMemeMod;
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
        if (event.getStage()==RenderLevelStageEvent.Stage.AFTER_PARTICLES)
            XiaoshiClient.world(event.getPoseStack(),event.getCamera().getPosition(),event.getPartialTick().getGameTimeDeltaPartialTick(false));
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

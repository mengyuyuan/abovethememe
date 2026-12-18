package com.abovethememe.client.yulong;

import com.abovethememe.AboveTheMemeMod;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,value=Dist.CLIENT)
public final class StationDisplay {
    private StationDisplay() {}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase==TickEvent.Phase.END) XiaoshiClient.tick();
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        XiaoshiClient.hud(event.getGuiGraphics());
    }
    @SubscribeEvent public static void projection(RenderLevelStageEvent event) {
        if (event.getStage()==RenderLevelStageEvent.Stage.AFTER_PARTICLES)
            XiaoshiClient.world(event.getPoseStack(),event.getCamera().getPosition(),event.getPartialTick());
    }

    static void vertex(com.mojang.blaze3d.vertex.PoseStack stack, com.mojang.blaze3d.vertex.VertexConsumer vc,
                       float x, float y, float z, int alpha) {
        pixel(stack,vc,x,y,z,0x48ffd2,alpha);
    }

    static void pixel(com.mojang.blaze3d.vertex.PoseStack stack, com.mojang.blaze3d.vertex.VertexConsumer vc,
                      float x, float y, float z, int rgb, int alpha) {
        var pose=stack.last();
        vc.vertex(pose.pose(),x,y,z).color((rgb>>>16)&255,(rgb>>>8)&255,rgb&255,alpha).uv(.5f,.5f)
                .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .uv2(0xf000f0).normal(pose.normal(),0,1,0).endVertex();
    }
}

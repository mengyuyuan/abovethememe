package com.abovethememe.photo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;
import com.mojang.blaze3d.vertex.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@net.neoforged.fml.common.EventBusSubscriber(modid="abovethememe",value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class PhotoClient {
    @SubscribeEvent public static void step(ClientTickEvent.Post e) {

        Viewer.tick();
    }
    @SubscribeEvent public static void move(MovementInputUpdateEvent e) { Viewer.move(e.getInput()); }
    @SubscribeEvent public static void click(PlayerInteractEvent.LeftClickEmpty e) {
        if (!e.getEntity().isUsingItem() && PhotoCuts.camera(e.getEntity().getMainHandItem()))
            Viewer.send("settings",new CompoundTag());
    }
    @SubscribeEvent public static void resident(RenderLivingEvent.Pre<?,?> event) {
        if (Viewer.replaced(event.getEntity())) event.setCanceled(true);
    }
    @SubscribeEvent public static void inventory(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen screen)
            Viewer.inventory(event.getGuiGraphics(),screen);
    }
    static void drawPlayer(net.minecraft.client.gui.GuiGraphics g,net.minecraft.world.entity.LivingEntity actor,
            int x,int y,int scale,float yaw,float pitch) {
        var q=new org.joml.Quaternionf().rotateZ((float)Math.PI);
        if (actor instanceof com.abovethememe.client.slice.PhotoDouble past && past.shaped())
            q.rotateX((float)Math.toRadians(pitch));
        q.rotateY((float)Math.toRadians(yaw));
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(g,x,y,scale,
                new org.joml.Vector3f(),q,new org.joml.Quaternionf(),actor);
    }
    @SubscribeEvent public static void quit(ClientPlayerNetworkEvent.LoggingOut e) { Viewer.clear(); Viewer.fingers.clear(); }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e) { Viewer.hud(e.getGuiGraphics()); }
    @SubscribeEvent public static void world(RenderLevelStageEvent e) {
        if (e.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY || e.getStage()==RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
            Viewer.brush(e.getPoseStack(),e.getCamera().getPosition(),e.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY);
        if (e.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            Viewer.render(e.getPoseStack(),e.getCamera().getPosition());
            Shutter.world(e.getPoseStack(),e.getCamera().getPosition(),e.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        if (e.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            if (Viewer.lost()) GrayRoad.render(e.getPoseStack(),e.getPartialTick().getGameTimeDeltaPartialTick(false));
            else Viewer.shutter();
        }
    }
    @SubscribeEvent public static void silence(net.neoforged.neoforge.client.event.sound.PlaySoundEvent e) {
        if (Viewer.lost() && Minecraft.getInstance().screen==null && e.getSound()!=null &&
                e.getSound().getSource()!=net.minecraft.sounds.SoundSource.MASTER) e.setSound(null);
    }
    @SubscribeEvent public static void lostAction(InputEvent.InteractionKeyMappingTriggered e) {
        if (Viewer.lost() || PhotoView.active()) { e.setSwingHand(false); e.setCanceled(true); }
    }
    @SubscribeEvent public static void lostHand(RenderHandEvent e) {
        if (Viewer.lost() || PhotoView.active()) e.setCanceled(true);
    }

    @SubscribeEvent public static void frame(RenderItemInFrameEvent e) {
        if (Viewer.frame(e.getItemFrameEntity(),e.getItemStack(),e.getPoseStack(),e.getMultiBufferSource(),e.getPackedLight())) e.setCanceled(true);
    }
    static void skin(VertexConsumer v,PoseStack pose,float x,float y,float z,int rgb,int light) {
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        v.addVertex(pose.last().pose(),x,y,z).setColor(r,g,b,255).setUv(.5f,.5f).setOverlay(overlay).setLight(light).setNormal(pose.last(),0,0,-1);
    }
    static void weather(VertexConsumer v,PoseStack pose,float x,float y,float z,float u,float w,int argb,int light) {
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        v.addVertex(pose.last().pose(),x,y,z).setColor(argb).setUv(u,w).setOverlay(overlay).setLight(light).setNormal(pose.last(),0,0,-1);
    }
    static void corner(VertexConsumer v,PoseStack pose,float x,float y,float u,float w,int light) {
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        v.addVertex(pose.last().pose(),-x,y,-.008f).setColor(255,255,255,255).setUv(u,w).setOverlay(overlay).setLight(light).setNormal(pose.last(),0,0,-1);
    }
    static void strip(VertexConsumer v,PoseStack stack,float a,float b,float c,float d,int light,int alpha) {
        for (int i=0;i<4;i++) {
            float x=i==0 || i==3?a:c, y=i<2?b:d;
            v.addVertex(stack.last().pose(),x,y,0).setColor(light,light,light-18,alpha);
        }
    }
    static void ink(VertexConsumer v,PoseStack pose,float x,float y,float z,int color) {
        v.addVertex(pose.last().pose(),x,y,z).setColor(color);
    }
    static void vertex(VertexConsumer v,PoseStack pose,float x,float y,float z,int gray) {
        v.addVertex(pose.last().pose(),x,y,z).setColor(gray,gray,gray,255);
    }
}

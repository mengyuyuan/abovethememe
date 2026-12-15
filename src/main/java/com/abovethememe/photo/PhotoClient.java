package com.abovethememe.photo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;
import com.mojang.blaze3d.vertex.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="abovethememe",value=net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class PhotoClient {
    @SubscribeEvent public static void step(net.minecraftforge.event.TickEvent.ClientTickEvent e) {
        if (e.phase!=net.minecraftforge.event.TickEvent.Phase.END) return;
        Viewer.tick();
    }
    @SubscribeEvent public static void cleanScene(RenderLivingEvent.Pre<?,?> event) {
        if (Viewer.backdrop()) event.setCanceled(true);
    }
    @SubscribeEvent public static void move(MovementInputUpdateEvent e) { Viewer.move(e.getInput()); }
    @SubscribeEvent public static void click(PlayerInteractEvent.LeftClickEmpty e) {
        if (!e.getEntity().isUsingItem() && e.getEntity().getMainHandItem().getItem() instanceof CameraItem)
            Viewer.send("settings",new CompoundTag());
    }
    @SubscribeEvent public static void inventory(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen screen)
            Viewer.inventory(event.getGuiGraphics(),screen);
    }
    static void drawPlayer(net.minecraft.client.gui.GuiGraphics g,net.minecraft.world.entity.LivingEntity actor,
            int x,int y,int scale,float yaw) {
        var q=new org.joml.Quaternionf().rotateZ((float)Math.PI).rotateY((float)Math.toRadians(yaw));
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(g,x,y,scale,
                q,new org.joml.Quaternionf(),actor);
    }
    @SubscribeEvent public static void quit(ClientPlayerNetworkEvent.LoggingOut e) { Viewer.clear(); Viewer.fingers.clear(); }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e) { Viewer.hud(e.getGuiGraphics()); }
    @SubscribeEvent public static void world(RenderLevelStageEvent e) {
        if (e.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES) Viewer.render(e.getPoseStack(),e.getCamera().getPosition());
        if (e.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL) Viewer.shutter();
    }

    @SubscribeEvent public static void frame(RenderItemInFrameEvent e) {
        if (Viewer.frame(e.getItemFrameEntity(),e.getItemStack(),e.getPoseStack(),e.getMultiBufferSource(),e.getPackedLight())) e.setCanceled(true);
    }
    static void skin(VertexConsumer v,PoseStack pose,float x,float y,float z,int rgb,int light) {
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        v.vertex(pose.last().pose(),x,y,z).color(r,g,b,255).uv(.5f,.5f).overlayCoords(overlay).uv2(light).normal(pose.last().normal(),0,0,-1).endVertex();
    }
    static void corner(VertexConsumer v,PoseStack pose,float x,float y,float u,float w,int light) {
        int overlay=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        v.vertex(pose.last().pose(),-x,y,-.008f).color(255,255,255,255).uv(u,w).overlayCoords(overlay).uv2(light).normal(pose.last().normal(),0,0,-1).endVertex();
    }
    static void strip(VertexConsumer v,PoseStack stack,float a,float b,float c,float d,int light,int alpha) {
        for (int i=0;i<4;i++) {
            float x=i==0 || i==3?a:c, y=i<2?b:d;
            v.vertex(stack.last().pose(),x,y,0).color(light,light,light-18,alpha).endVertex();
        }
    }
    private static void vertex(VertexConsumer v,PoseStack pose,float x,float y,float z,int gray) {
        v.vertex(pose.last().pose(),x,y,z).color(gray,gray,gray,255).endVertex();
    }
    static void horizon(PoseStack stack,Vec3 eye,CompoundTag clock) {
        if (!clock.contains("Area")) return;
        var mc=Minecraft.getInstance();
        var known=new java.util.HashSet<Long>();
        for (long key:clock.getLongArray("Area")) known.add(key);
        int x=mc.player.blockPosition().getX()>>4, z=mc.player.blockPosition().getZ()>>4;
        var buffer=mc.renderBuffers().bufferSource();
        var v=buffer.getBuffer(RenderType.debugQuads());
        for (int i=-5;i<=5;i++) for (int j=-5;j<=5;j++) {
            if (known.contains(ChunkPos.asLong(x+i,z+j))) continue;
            float a=(float)((x+i)*16-eye.x), b=(float)((z+j)*16-eye.z);
            int distance=Math.max(Math.abs(i),Math.abs(j));
            int shade=Math.min(188,121+10*distance);
            int[] heights=clock.getCompound("Rim").getIntArray(Long.toString(ChunkPos.asLong(x+i,z+j)));
            int cells=heights.length==16?16:1;
            int edge=cells==16?4:16;
            for (int k=0;k<cells;k++) {
                int h=cells==16?heights[k]:clock.getInt("Horizon");
                float y=(float)(h-eye.y);
                float u=a+4*(k&3),w=b+4*(k>>2);
                int tone=shade+Math.floorMod(h,7)*2;
                vertex(v,stack,u,y,w,tone);
                vertex(v,stack,u,y,w+edge,tone);
                vertex(v,stack,u+edge,y,w+edge,tone);
                vertex(v,stack,u+edge,y,w,tone);
                for (int side=0;side<4;side++) {
                    float x0=u+(side==1 || side==2?edge:0), z0=w+(side>=2?edge:0);
                    float x1=u+(side<2?edge:0), z1=w+(side==1 || side==2?edge:0);
                    vertex(v,stack,x0,y,z0,tone-22);
                    vertex(v,stack,x1,y,z1,tone-22);
                    vertex(v,stack,x1,y-100,z1,tone-54);
                    vertex(v,stack,x0,y-100,z0,tone-54);
                }
            }
        }
        buffer.endBatch(RenderType.debugQuads());
    }
}

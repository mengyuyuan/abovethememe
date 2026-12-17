package com.abovethememe.photo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** Carry the moving print across the level swap. Never keep a second ClientLevel alive. */
final class PhotoPass {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final PhotoPlate outside=new PhotoPlate(), print=new PhotoPlate();
    private static final PhotoPlate travel=new PhotoPlate();
    private static CompoundTag request;
    static net.minecraft.resources.ResourceLocation printImage() { return print.image; }
    private static long begin,sent,ready;
    private static int frames;
    private static boolean returning;

    static boolean enter(CompoundTag card,CompoundTag destination) {
        if (busy()) return true;
        if (!card.hasUUID("Id") || card.getBoolean("Ordinary") || card.getBoolean("Inside") ||
                card.getBoolean("Gap") || mc.level==null || mc.level.dimension()==Photos.STUDIO) return false;
        clear();
        request=destination.copy();
        begin=System.nanoTime();
        PhotoCrossing.start(mc.player,card,begin);
        Viewer.send("approach",request);
        return true;
    }
    static boolean busy() { return request!=null || returning; }
    static boolean approaching() { return request!=null; }
    static void depart() {
        if (outside.image==null) { clear();return; }
        print.close();
        returning=true;
        request=null;
        sent=System.nanoTime();
        ready=frames=0;
    }
    static float progress() { return PhotoFade.ease((System.nanoTime()-begin)/(double)PhotoCrossing.NANOS,0,1); }
    static void cancel() {
        if (request!=null && sent==0) {
            Viewer.send("fold",request);
            clear();
        }
    }
    static void clear() {
        outside.close();
        finish();
    }
    private static void finish() {
        PhotoCrossing.stopLocal();
        travel.close();
        if (returning) outside.close();
        returning=false;
        print.close();
        request=null;
        begin=sent=ready=0;
        frames=0;
    }
    static void tick() {
        if (!busy()) return;
        if (sent==0 && !(mc.screen instanceof PhotoScreen)) cancel();
        // A server may decline admission or a third party may veto a teleport.
        else if (sent!=0 && System.nanoTime()-sent>8000000000L && mc.screen==null &&
                mc.level!=null && mc.level.dimension()!=Photos.STUDIO) clear();
    }
    static void world() {
        if (!busy() || mc.level==null || mc.player==null) return;
        if (sent==0) {
            if (outside.image==null && mc.level.dimension()!=Photos.STUDIO) outside.take(1280);
            travel.take(1920);
            return;
        }
        var n=Viewer.clock();
        boolean arrived=returning?mc.level.dimension()!=Photos.STUDIO:
                mc.level.dimension()==Photos.STUDIO && n.getBoolean("Inside") && n.hasUUID("Id") &&
                request.getUUID("Id").equals(n.getUUID("Id"));
        if (ready==0 && arrived && mc.screen==null && mc.level.hasChunkAt(mc.player.blockPosition()) &&
                ++frames>=3) ready=System.nanoTime();
        if (ready!=0 && System.nanoTime()-ready>550000000L) finish();
    }

    static boolean zoom(GuiGraphics g,int x,int y) {
        if (!busy() || sent!=0) return false;
        g.flush();
        double dpi=mc.getWindow().getGuiScale();
        float t=progress();
        if (print.take(1920,(int)Math.round((x-117)*dpi),(int)Math.round((y-66)*dpi),
                (int)Math.round(234*dpi),(int)Math.round(132*dpi))) {
            int w=g.guiWidth(),h=g.guiHeight();
            if (travel.image!=null) {
                draw(g,travel,0,0,w,h,1);
                float dissolve=PhotoFade.ease(t,.95,.999);
                if (dissolve>0) {
                    double cover=Math.max((w+4)/234.,(h+4)/132.);
                    int a=(int)Math.ceil(117*cover),b=(int)Math.ceil(66*cover);
                    draw(g,print,w/2-a,h/2-b,2*a,2*b,dissolve);
                }
                if (t<1) return true;
            } else {
                if (outside.image!=null) draw(g,outside,0,0,w,h,1);
                double scale=Math.pow(Math.max((w+4)/234.,(h+4)/132.),t);
                int a=(int)Math.ceil(117*scale),b=(int)Math.ceil(66*scale);
                int mid=y+Math.round(t*35);
                g.fill(x-a-4,mid-b-4,x+a+4,mid+b+9,0xffeee9db);
                draw(g,print,x-a,mid-b,2*a,2*b,1);
                if (t<1) return true;
            }
        }
        travel.close();
        PhotoCrossing.stopLocal();
        sent=System.nanoTime();
        Viewer.send(request.hasUUID("Subject")?"enterFocus":"enter",request);
        mc.setScreen(null);
        return true;
    }
    static boolean overlay(GuiGraphics g) {
        if (sent==0 || !returning && print.image==null) return false;
        int w=g.guiWidth(),h=g.guiHeight();
        double scale=Math.max((w+4)/234.,(h+4)/132.);
        int a=(int)Math.ceil(117*scale),b=(int)Math.ceil(66*scale);
        float alpha=ready==0?1:1-PhotoFade.ease((System.nanoTime()-ready)/1000000.,100,490);
        if (alpha<=0) { finish();return false; }
        if (returning) draw(g,outside,0,0,w,h,alpha);
        else draw(g,print,w/2-a,h/2-b,2*a,2*b,alpha);
        return true;
    }
    private static void draw(GuiGraphics g,PhotoPlate layer,int x,int y,int w,int h,float alpha) {
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1,1,1,alpha);
        g.blit(layer.image,x,y,w,h,0,0,layer.width,layer.height,layer.width,layer.height);
        g.flush();
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    // This side of the paper is the visitor's own last unobstructed view.
    static boolean window(PoseStack pose,Vec3 eye) {
        var n=Viewer.clock();
        if (outside.image==null || Viewer.lost() || !n.contains("EdgeX") || PhotoView.active()) return false;
        var at=new Vec3(n.getDouble("EdgeX"),n.getDouble("EdgeY"),n.getDouble("EdgeZ")).subtract(eye);
        if (at.lengthSqr()>1600) return false;
        var buffers=mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(at.x,at.y+1.33+.028*Math.sin(mc.player.tickCount*.045),at.z);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-n.getFloat("EdgeYaw")));
        float h=Math.min(.79f,.87f*outside.height/outside.width);
        var frame=RenderType.debugQuads();
        var paper=buffers.getBuffer(frame);
        PhotoClient.strip(paper,pose,-.91f,-h-.11f,.91f,-h,238,245);
        PhotoClient.strip(paper,pose,-.91f,h,.91f,h+.04f,238,245);
        for (int side:new int[]{-1,1}) PhotoClient.strip(paper,pose,.87f*side,-h,.91f*side,h,238,245);
        buffers.endBatch(frame);
        var layer=RenderType.entityTranslucent(outside.image);
        var v=buffers.getBuffer(layer);
        for (int i=0;i<4;i++) {
            int u=i==0 || i==3?0:1,t=i<2?1:0;
            PhotoClient.weather(v,pose,(u*2-1)*.87f,(1-2*t)*h,0,u,t,0xffffffff,0xf000f0);
        }
        buffers.endBatch(layer);
        pose.popPose();
        return true;
    }
}

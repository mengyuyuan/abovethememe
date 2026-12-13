package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.network.ShadowRidePacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,value=Dist.CLIENT)
public final class ShadowRideRenderer {
    private ShadowRideRenderer() {}

    private record Link(int host,long end) {}
    private record Print(Vec3 point,Vec3 axis,long end) {}
    private static final Map<Integer,Link> LINKS = new HashMap<>();
    private static final ArrayDeque<Print> PRINTS = new ArrayDeque<>();
    private static final RenderType INK = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"textures/misc/white.png"));

    public static void accept(ShadowRidePacket packet) {
        var level = Minecraft.getInstance().level;
        if (level==null) return;
        if (packet.host()<0) {
            LINKS.remove(packet.rider());
            return;
        }
        LINKS.put(packet.rider(),new Link(packet.host(),level.getGameTime()+60));
        if (packet.print()!=null) {
            Vec3 axis = new Vec3(Math.cos(packet.heading()),0,Math.sin(packet.heading()));
            PRINTS.addLast(new Print(packet.print(),axis,level.getGameTime()+42));
            while (PRINTS.size()>64) PRINTS.removeFirst();
        }
    }

    @SubscribeEvent public static void off(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    private static void clear() {
        LINKS.clear();
        PRINTS.clear();
    }

    private static boolean attached(Player p) {
        if (p==null || !LINKS.containsKey(p.getId()) || !p.isAlive() || p.isSpectator()
                || p.isPassenger() || !p.getMainHandItem().is(Items.INK_SAC)) return false;
        var c = Flat2dCapabilityProvider.get(p).orElse(null);
        return c!=null && c.is2d() && c.getSurfaceMode()==IFlat2dCapability.SurfaceMode.SURFACE_CLING
                && c.getAttachedFace()==Direction.UP;
    }

    @SubscribeEvent
    public static void input(MovementInputUpdateEvent event) {
        if (!attached(event.getEntity())) return;
        var input = event.getInput();
        input.forwardImpulse=input.leftImpulse=0;
        input.left=input.right=input.up=input.down=false;
        // The ordinary 2D handler still reads the jump key to send DETACH_JUMP.
        input.jumping=false;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (LINKS.isEmpty() && PRINTS.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if (mc.level==null) { clear(); return; }
        long now=mc.level.getGameTime();
        LINKS.values().removeIf(link->link.end<=now);
        while (!PRINTS.isEmpty() && PRINTS.getFirst().end<=now) PRINTS.removeFirst();
        if (attached(mc.player)) mc.player.setDeltaMovement(Vec3.ZERO);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || LINKS.isEmpty() && PRINTS.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null) return;
        var buffers=mc.renderBuffers().bufferSource();
        var pose=event.getPoseStack().last();
        var eye=event.getCamera().getPosition();
        float pt=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var ink=buffers.getBuffer(INK);
        for (var link:LINKS.entrySet()) {
            if (!(mc.level.getEntity(link.getKey()) instanceof Player rider) || !attached(rider)
                    || rider.isInvisibleTo(mc.player) || rider.position().distanceToSqr(eye)>48*48) continue;
            var host=mc.level.getEntity(link.getValue().host);
            if (host==null || host.isInvisibleTo(mc.player)) continue;
            var a=host.getPosition(pt);
            var delta=rider.getPosition(pt).subtract(a);
            if (delta.lengthSqr()>3 || Math.abs(delta.y)>.1) continue;
            var d=delta.multiply(1,0,1).normalize();
            double length=delta.horizontalDistance();
            Vec3 origin=a.add(0,.007,0).subtract(eye);
            // Soft outer stain and a denser core running from both heels into the paper.
            for(int sign:new int[]{-1,1}) {
                Vec3 heel=origin.add(-d.z*sign*.083,0,d.x*sign*.083);
                strip(ink,pose,heel,d,-.04,length*.59,.09,.124,49);
                strip(ink,pose,heel,d,0,length*.56,.062,.081,98);
            }
            strip(ink,pose,origin,d,length*.40,length*.9,.16,.23,72);
            strip(ink,pose,origin,d,length*.48,length*.94,.11,.15,80);
        }
        for (var stamp:PRINTS) {
            var p=stamp.point.subtract(eye).add(0,.012,0);
            if (p.lengthSqr()>48*48) continue;
            int alpha=(int)(196*Math.min(1,(stamp.end-mc.level.getGameTime()-pt)/30));
            if (alpha<=0) continue;
            strip(ink,pose,p,stamp.axis,-.148,.15,.068,.083,alpha/4);
            strip(ink,pose,p,stamp.axis,-.14,-.061,.052,.064,alpha);
            for(int i=0;i<4;i++) strip(ink,pose,p,stamp.axis,-.035+i*.045,-.003+i*.045,.073,.069,alpha);
        }
        buffers.endBatch(INK);
    }

    private static void strip(VertexConsumer out,PoseStack.Pose pose,Vec3 start,Vec3 axis,
                              double from,double to,double w1,double w2,int alpha) {
        var near=start.add(axis.scale(from));
        var far=start.add(axis.scale(to));
        var side=new Vec3(-axis.z,0,axis.x);
        vertex(out,pose,near.add(side.scale(-w1)),alpha);
        vertex(out,pose,near.add(side.scale(w1)),alpha);
        vertex(out,pose,far.add(side.scale(w2)),alpha);
        vertex(out,pose,far.add(side.scale(-w2)),alpha);
    }

    private static void vertex(VertexConsumer out,PoseStack.Pose pose,Vec3 at,int alpha) {
        Meshes.vertex(out, pose.pose(),(float)at.x,(float)at.y,(float)at.z).setColor(8,11,17,alpha)
                .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                .setNormal(pose,0,1,0);
    }
}

package com.abovethememe.client;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Marks follow observed client motion, never a travelling server entity or a world block. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID,value=Dist.CLIENT)
public final class MadubiaoEchoes {
    private MadubiaoEchoes() {}
    private static final RenderType INK=RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"textures/misc/white.png"));
    private static final Map<Integer,Trail> TRAILS=new HashMap<>();
    private static final ArrayDeque<Stamp> MARKS=new ArrayDeque<>();
    private record Stamp(Vec3 point,Vec3 axis,long end) {}
    private static final class Trail {
        final UUID id;
        long seen;
        Vec3 last,axis=Vec3.ZERO,reflection;
        double stride;
        int count,echo;
        float lag;
        Trail(LivingEntity e) { id=e.getUUID(); last=e.position(); lag=e.getYRot(); }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) { TRAILS.clear(); MARKS.clear(); }
    }

    @SubscribeEvent public static void expire(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (TRAILS.isEmpty() && MARKS.isEmpty()) return;
        var level=Minecraft.getInstance().level;
        if (level==null) return;
        long now=level.getGameTime();
        TRAILS.values().removeIf(t->now-t.seen>3 || now<t.seen);
        while (!MARKS.isEmpty() && MARKS.peekFirst().end<=now) MARKS.removeFirst();
    }

    private static void stamp(LivingEntity e,Trail trail,double distance,long now) {
        var point=e.position().add(trail.axis.scale(distance));
        int sign=(trail.count++&1)==0?1:-1;
        point=point.add(-trail.axis.z*.146*sign,0,trail.axis.x*.146*sign);
        var floor=BlockPos.containing(point.add(0,-.04,0));
        var level=e.level();
        if (!level.hasChunkAt(floor) || Math.abs(point.y-floor.getY()-1)>.035
                || !level.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP)
                || !level.getBlockState(floor.above()).getCollisionShape(level,floor.above()).isEmpty()) return;
        MARKS.add(new Stamp(point,trail.axis,now+71));
        while (MARKS.size()>144) MARKS.removeFirst();
    }

    @SubscribeEvent public static void trace(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var e=Port.living(event);
        if (!e.level().isClientSide || !e.isAlive() || e.isSpectator()) return;
        var mc=Minecraft.getInstance();
        if (mc.player==null || e.distanceToSqr(mc.player)>32*32 || e.isInvisibleTo(mc.player)) return;
        if (com.abovethememe.photo.Finger.visualQuiet(e,5)) return;
        var cap=MadubiaoCapabilityProvider.get(e).orElse(null);
        if (cap==null || cap.getStage()==0 || cap.getStage()==3 && !(e instanceof Creeper && e.hurtTime>0)) return;
        var t=TRAILS.get(e.getId());
        if (t==null || !t.id.equals(e.getUUID())) {
            if (TRAILS.size()>=64) return;
            TRAILS.put(e.getId(),t=new Trail(e));
        }
        t.seen=e.level().getGameTime();
        var delta=e.position().subtract(t.last).multiply(1,0,1);
        t.last=e.position();
        t.lag=Mth.approachDegrees(t.lag,e.getYRot(),4.5f);
        if (cap.getStage()==3) return;
        if ((e.tickCount+e.getId())%5==0) {
            t.reflection=null;
            Vec3 ahead=Vec3.directionFromRotation(0,e.getYRot());
            for (int i=1;i<=3;i++) {
                var p=BlockPos.containing(e.position().add(ahead.scale(.46*i)).add(0,-.2,0));
                var fluid=e.level().getFluidState(p);
                if (fluid.is(FluidTags.WATER) && fluid.isSource() && e.level().getBlockState(p.above()).isAir()) {
                    t.reflection=new Vec3(p.getX()+.5,p.getY()+fluid.getHeight(e.level(),p)+.008,p.getZ()+.5);
                    break;
                }
            }
        }
        if (!e.onGround() || e.isPassenger() || delta.lengthSqr()>1.8 || e.isInWater()) {
            t.stride=0;
            t.echo=0;
            return;
        }
        if (delta.lengthSqr()>.00055) {
            t.axis=delta.normalize();
            t.stride+=delta.length();
            if (t.stride>.66) {
                stamp(e,t,0,t.seen);
                t.stride=0;
                t.echo=cap.getStage()==2?12:0;
            }
        } else if (t.echo>0 && --t.echo%4==0) {
            stamp(e,t,.16*(12-t.echo),t.seen);
        }
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || TRAILS.isEmpty() && MARKS.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null) return;
        var pose=event.getPoseStack().last();
        var eye=event.getCamera().getPosition();
        var buffers=mc.renderBuffers().bufferSource();
        var ink=buffers.getBuffer(INK);
        float pt=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var mark:MARKS) {
            int a=(int)(158*Mth.clamp((mark.end-mc.level.getGameTime()-pt)/35f,0f,1f));
            var p=mark.point.subtract(eye).add(0,.008,0);
            if (a<=0 || p.lengthSqr()>34*34) continue;
            var d=mark.axis;
            var side=new Vec3(-d.z,0,d.x);
            // Tapered crescent open at the heel, with a recessed centre.
            strip(ink,pose,p,d,-.103,.065,.086,.11,a/4);
            strip(ink,pose,p,d,.064,.12,.102,.05,a);
            for (int sign:new int[]{-1,1}) {
                strip(ink,pose,p.add(side.scale(.083*sign)),d,-.125,.067,.018,.027,a);
                strip(ink,pose,p.add(side.scale(.051*sign)),d,-.109,-.067,.022,.013,a/2);
            }
        }
        for (var entry:TRAILS.entrySet()) {
            var trail=entry.getValue();
            if (!(mc.level.getEntity(entry.getKey()) instanceof LivingEntity e) || !trail.id.equals(e.getUUID())
                    || e.isInvisibleTo(mc.player) || !e.isAlive()) continue;
            var cap=MadubiaoCapabilityProvider.get(e).orElse(null);
            if (cap==null || cap.getStage()==0 || com.abovethememe.photo.Finger.visualQuiet(e,5)) continue;
            var center=e.getPosition(pt).subtract(eye);
            var axis=Vec3.directionFromRotation(0,trail.lag);
            double time=e.tickCount+pt+e.getId()*7;
            if (trail.reflection!=null && cap.getStage()<3) {
                var p=trail.reflection.subtract(eye);
                int a=(int)(135*Math.max(0,Math.sin(time*.079)));
                if (a>0) {
                    var side=new Vec3(-axis.z,0,axis.x);
                    strip(ink,pose,p,axis,-.19,.07,.184,.145,a);
                    strip(ink,pose,p,axis,.07,.34,.145,.085,a);
                    for(int s:new int[]{-1,1}) strip(ink,pose,p.add(side.scale(s*.107)),axis,-.36,-.185,.012,.065,a);
                }
            }
            if (cap.getStage()==2 && e.onGround() && !e.isPassenger() && center.lengthSqr()>1) {
                var floor=e.blockPosition().below();
                if (Math.abs(e.getY()-floor.getY()-1)<.035 && mc.level.getBlockState(floor).isFaceSturdy(mc.level,floor,Direction.UP)) {
                    var root=center.add(0,.009,0);
                    strip(ink,pose,root,axis,-.21,.34,.16,.21,69);
                    strip(ink,pose,root,axis,.34,.65,.21,.094,66);
                }
            }
            if (e==mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            var ps=event.getPoseStack();
            if (cap.getStage()==2 && e!=mc.player && Math.sin(time*.071)>.46) {
                float fade=(float)((Math.sin(time*.071)-.46)/.54);
                ps.pushPose();
                ps.translate(center.x,center.y+e.getBbHeight()*.65,center.z);
                ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-trail.lag));
                ps.translate(.25*fade,0,fade*.32);
                ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(16+8*fade));
                int alpha=(int)(fade*164);
                box(ink,ps,-.11f,-.19f,-.3f,.11f,.14f,.1f,alpha/2);
                box(ink,ps,-.142f,-.06f,.03f,.142f,.225f,.31f,alpha);
                box(ink,ps,-.11f,-.07f,.28f,.11f,.115f,.57f,alpha);
                for (int side:new int[]{-1,1}) {
                    float x=.088f*side;
                    box(ink,ps,x-.035f,.217f,.052f,x+.035f,.368f,.13f,alpha);
                    x=.143f*side;
                    MadubiaoVisualLayer.drawBox(ink,ps,0xf000f0,x-.006f,.081f,.208f,x+.006f,.112f,.254f,206,162,119,alpha);
                }
                ps.popPose();
            }
            if (e instanceof Creeper && cap.getStage()==3 && e.hurtTime>0) {
                ps.pushPose();
                ps.translate(center.x,center.y+.94,center.z);
                ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-e.yBodyRot));
                float f=(float)Math.sin(Math.PI*e.hurtTime/11);
                ps.scale(.93f+f*.44f,.9f+f*.48f,1+f*.23f);
                for (int i=-2;i<=2;i++) MadubiaoVisualLayer.drawBox(ink,ps,0xf000f0,-.405f,-.34f,i*.278f-.14f,
                        .405f,.34f,i*.278f+.14f,165,191,126,(int)(f*123));
                ps.popPose();
            }
        }
        buffers.endBatch(INK);
    }
    private static void box(VertexConsumer v,PoseStack p,float x,float y,float z,float a,float b,float c,int alpha) {
        MadubiaoVisualLayer.drawBox(v,p,0xf000f0,x,y,z,a,b,c,37,24,20,alpha);
    }
    private static void strip(VertexConsumer out,PoseStack.Pose pose,Vec3 base,Vec3 axis,
                              double a,double b,double wa,double wb,int alpha) {
        var left=new Vec3(-axis.z,0,axis.x);
        var start=base.add(axis.scale(a));
        var end=base.add(axis.scale(b));
        v(out,pose,start.subtract(left.scale(wa)),alpha);
        v(out,pose,start.add(left.scale(wa)),alpha);
        v(out,pose,end.add(left.scale(wb)),alpha);
        v(out,pose,end.subtract(left.scale(wb)),alpha);
    }
    private static void v(VertexConsumer out,PoseStack.Pose pose,Vec3 p,int alpha) {
        Meshes.vertex(out, pose.pose(),(float)p.x,(float)p.y,(float)p.z).setColor(27,20,19,alpha)
                .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                .setNormal(pose,0,1,0);
    }
}

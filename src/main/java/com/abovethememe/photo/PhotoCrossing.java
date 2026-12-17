package com.abovethememe.photo;

import com.abovethememe.client.slice.PhotoDouble;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** One short world-space crossing per visitor. Never move a remote player or reuse a replay as a visitor. */
public final class PhotoCrossing {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<UUID,PhotoCrossing> visitors=new HashMap<>();
    static final long NANOS=1_380_000_000L;
    private final AbstractClientPlayer owner;
    private final PhotoDouble walker;
    private final UUID photo;
    private final Vec3 start,ahead;
    private final float yaw;
    private final double span;
    private final long begin;
    private final ResourceLocation paper;
    private long folded;
    private boolean arrived;

    private PhotoCrossing(AbstractClientPlayer who,CompoundTag card,long now) {
        owner=who;
        photo=card.getUUID("Id");
        start=who.position();
        yaw=who.getYRot();
        ahead=Vec3.directionFromRotation(0,yaw);
        var eye=who.getEyePosition();
        var wall=who.level().clip(new ClipContext(eye,eye.add(ahead.scale(2.85)),ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,who));
        span=Math.max(.32,eye.distanceTo(wall.getLocation())-.12);
        begin=now;
        paper=Viewer.texture(card,"Cover",128,72);
        walker=new PhotoDouble(mc.level,who.getGameProfile());
        walker.dress(com.abovethememe.client.slice.PaperPlayer.surface(who),SkinExposure.flags(who));
        for (var slot:EquipmentSlot.values()) walker.setItemSlot(slot,who.getItemBySlot(slot).copy());
        walker.moveTo(start.x,start.y,start.z,yaw,0);
        walker.yHeadRot=walker.yHeadRotO=walker.yBodyRot=walker.yBodyRotO=yaw;
        walker.setOnGround(true);
    }
    static void start(AbstractClientPlayer player,CompoundTag card,long now) {
        if (player==null || !card.hasUUID("Id") || card.getByteArray("Cover").length!=PhotoCatalog.BYTES ||
                mc.level==null || mc.level.dimension()==Photos.STUDIO) return;
        visitors.put(player.getUUID(),new PhotoCrossing(player,card,now));
    }
    static void receive(CompoundTag n) {
        if (mc.level==null || !n.hasUUID("Visitor") || !n.hasUUID("Id")) return;
        var id=n.getUUID("Visitor");
        if (mc.player==null || id.equals(mc.player.getUUID())) return;
        if (n.contains("Finish")) {
            var pass=visitors.get(id);
            if (pass!=null && pass.photo.equals(n.getUUID("Id"))) {
                pass.arrived=n.getBoolean("Finish");
                pass.folded=System.nanoTime();
            }
        } else if (mc.level.getPlayerByUUID(id) instanceof AbstractClientPlayer guest && !guest.isInvisibleTo(mc.player))
            start(guest,n,System.nanoTime());
    }
    static void clear() { visitors.clear(); }
    static void stopLocal() { if (mc.player!=null) visitors.remove(mc.player.getUUID()); }
    static boolean replaces(AbstractClientPlayer p) {
        var pass=visitors.get(p.getUUID());
        return pass!=null && p==pass.owner && pass.folded==0 && !p.isInvisible()
                && mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(pass.start)<=96*96;
    }
    static void tick() {
        long now=System.nanoTime();
        visitors.values().removeIf(a->a.owner.level()!=mc.level || now-a.begin>3*NANOS ||
                a.folded!=0 && now-a.folded>360_000_000L);
    }
    private double elapsed() { return Math.min(1,(System.nanoTime()-begin)/(double)NANOS); }
    private double step(double t) { return PhotoFade.ease(t,.10,.90); }
    public static PhotoView.Shot camera(Entity who,boolean third,boolean front,Vec3 initial,float angle,float tilt) {
        if (who==null || who!=mc.player || mc.level==null) return null;
        var pass=visitors.get(who.getUUID());
        if (pass==null || pass.owner!=who) return null;
        double t=pass.elapsed();
        float follow=PhotoFade.ease(t,0,.38);
        var center=pass.start.add(pass.ahead.scale(pass.span)).add(0,1.31,0);
        // Match the print's projection to the screen before handing off to the full-frame capture.
        double aspect=(double)mc.getWindow().getWidth()/Math.max(1,mc.getWindow().getHeight());
        double fit=Math.min(1.146,2.04/aspect)/Math.tan(Math.toRadians(mc.options.fov().get()*.5));
        double lens=Math.min(fit,pass.span+(third && !front?initial.distanceTo(who.getEyePosition()):0));
        var end=center.subtract(pass.ahead.scale(lens));
        var track=initial.add(pass.ahead.scale(pass.step(t)*Math.max(0,pass.span-lens))).add(0,-.31*follow,0);
        var position=track.lerp(end,PhotoFade.ease(t,third?.48:.24,.91));
        float yaw=net.minecraft.util.Mth.rotLerp(follow,angle,pass.yaw);
        return new PhotoView.Shot(position,yaw,tilt*(1-follow));
    }
    static void render(PoseStack stack,Vec3 eye) {
        if (visitors.isEmpty()) return;
        var out=mc.renderBuffers().bufferSource();
        for (var pass:visitors.values()) if (pass.owner.level()==mc.level) pass.draw(stack,eye,out);
    }
    private void draw(PoseStack pose,Vec3 eye,MultiBufferSource.BufferSource out) {
        boolean self=owner==mc.player;
        double t=elapsed();
        float fade=folded==0?1:1-PhotoFade.ease((System.nanoTime()-folded)/1e6,0,330);
        if (fade<=0 || eye.distanceToSqr(start)>96*96 || !self && owner.isInvisibleTo(mc.player)) return;
        double distance=span*step(t);
        var center=start.add(ahead.scale(span)).add(0,1.31,0);
        var pos=center.subtract(eye);
        var image=self?PhotoPass.printImage():null;
        float open=PhotoFade.ease(t,0,.24)*fade;
        pose.pushPose();
        pose.translate(pos.x,pos.y,pos.z);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(.11f+.89f*open,.014f+.986f*open,1);
        var frame=RenderType.debugQuads();
        var edge=out.getBuffer(frame);
        PhotoClient.strip(edge,pose,-2.12f,-1.30f,2.12f,-1.145f,246,255);
        PhotoClient.strip(edge,pose,-2.12f,1.145f,2.12f,1.22f,246,255);
        for (int side:new int[]{-1,1}) PhotoClient.strip(edge,pose,2.04f*side,-1.145f,2.12f*side,1.145f,246,255);
        out.endBatch(frame);
        var layer=RenderType.entityCutoutNoCull(image==null?paper:image);
        double face=eye.subtract(center).dot(ahead)>0?1:-1;
        var v=out.getBuffer(layer);
        for (int i=0;i<4;i++) {
            int u=i==0 || i==3?0:1,b=i<2?1:0;
            PhotoClient.weather(v,pose,(u*2-1)*2.04f,(1-2*b)*1.146f,0,face<0?1-u:u,b,0xffffffff,LightTexture.FULL_BRIGHT);
        }
        out.endBatch(layer);
        pose.popPose();
        if ((!arrived && folded!=0) || self && (mc.options.getCameraType().isFirstPerson() || t>.92)
                || owner.isInvisible()) return;
        // Continue the stride into the print, with the physical plane occluding the outer half.
        float depth=PhotoFade.ease(distance,span-.41,span);
        float size=(1-.72f*depth)*fade*(self?1-PhotoFade.ease(t,.69,.92):1);
        var feet=start.add(ahead.scale(distance+.038*face*depth)).add(0,(1-size)*1.10,0).subtract(eye);
        walker.tickCount=owner.tickCount;
        walker.walkAnimation.update((float)(distance*4.3)-walker.walkAnimation.position(),1);
        walker.walkAnimation.setSpeed(.85f*(float)Math.sin(Math.PI*Math.min(1,t/.94)));
        pose.pushPose();
        pose.translate(feet.x,feet.y,feet.z);
        pose.scale(size,size,size);
        var renderer=mc.getEntityRenderDispatcher().getRenderer(walker);
        renderer.render(walker,yaw,1,pose,out,LevelRenderer.getLightColor(mc.level,BlockPos.containing(center)));
        out.endBatch();
        pose.popPose();
    }
}

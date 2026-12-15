package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import com.abovethememe.client.render.UsePose;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Optical cues only. The server names the figures that actually left the scene. */
public final class Shutter {
    private static final Minecraft mc=Minecraft.getInstance();
    private record Lean(Vec3 direction,int ticks) {}
    private record Image(LivingEntity subject,Vec3 base,float yaw) {}
    private record Shot(PhotoLens lens,List<Image> images,UUID print,int tick) {}
    private static final Map<Entity,Lean> focused=new IdentityHashMap<>();
    private static final List<Shot> shots=new ArrayList<>();
    private static Level world;
    private static float partial;

    static void clear() {
        focused.clear();
        for (var shot:shots) if (shot.print!=null) Viewer.releasePreview(shot.print);
        shots.clear();
        world=null;
    }

    private static void checkWorld() {
        if (world!=mc.level) {
            clear();
            world=mc.level;
        }
    }

    static boolean take(CompoundTag n) {
        checkWorld();
        if (mc.player==null || world==null || !n.hasUUID("Id") || world.dimension()!=Level.OVERWORLD) return false;
        boolean photographer=n.getInt("Operator")==mc.player.getId();
        var lens=new PhotoLens(new Vec3(n.getDouble("EyeX"),n.getDouble("EyeY"),n.getDouble("EyeZ")),
                n.getFloat("Yaw"),n.getFloat("Pitch"),n.getDouble("Tangent"),n.getDouble("Aspect"));
        List<Image> figures=new ArrayList<>();
        for (int id:n.getIntArray("Figures")) {
            if (!(world.getEntity(id) instanceof LivingEntity subject) || subject==mc.player ||
                    subject.isInvisibleTo(mc.player)) continue;
            figures.add(new Image(subject,subject.position(),subject.getYRot()));
        }
        if (photographer || !figures.isEmpty()) shots.add(new Shot(lens,figures,photographer?n.getUUID("Id"):null,mc.player.tickCount));
        return photographer;
    }

    static void tick() {
        checkWorld();
        if (mc.player==null || mc.level==null) return;
        int now=mc.player.tickCount;
        shots.removeIf(s->{
            if (now>=s.tick && now-s.tick<(s.print==null?10:38)) return false;
            if (s.print!=null) Viewer.releasePreview(s.print);
            return true;
        });
        if (world.dimension()!=Level.OVERWORLD) return;
        // Test only while someone uses a camera. Remote FOV is an estimate, never a capture decision.
        if (now%3!=0) return;
        Set<Entity> seen=null;
        for (var eye:mc.level.players()) {
            var item=eye.getUseItem();
            if (!eye.isUsingItem() || !PhotoCuts.camera(item) || eye.isInvisibleTo(mc.player) ||
                    PhotoPort.tag(item).getLong("QuietUntil")>world.getGameTime()) continue;
            var axis=eye.getViewVector(1);
            var origin=eye.getEyePosition();
            if (seen==null) seen=Collections.newSetFromMap(new IdentityHashMap<>());
            for (var e:mc.level.entitiesForRendering()) {
                if (e==eye || !(e instanceof LivingEntity target) || !target.isAlive() || target.isSpectator() ||
                        target.isInvisibleTo(eye) || seen.contains(e)) continue;
                Vec3 ray=target.getBoundingBox().getCenter().subtract(origin);
                double dot=axis.dot(ray);
                if (dot<.1 || ray.lengthSqr()>96*96 || dot*dot<ray.lengthSqr()*.42 || !eye.hasLineOfSight(e)) continue;
                seen.add(e);
                var old=focused.get(e);
                var toward=ray.multiply(-1,0,-1).normalize();
                focused.put(e,new Lean(toward,old==null?1:Math.min(9,old.ticks+3)));
            }
        }
        var it=focused.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next();
            if (seen!=null && seen.contains(entry.getKey())) continue;
            if (entry.getValue().ticks<=3 || entry.getKey().isRemoved()) it.remove();
            else entry.setValue(new Lean(entry.getValue().direction,entry.getValue().ticks-3));
        }
    }

    public static Vec3 shadow(Entity subject,float pt) {
        var lean=focused.get(subject);
        if (lean==null || Viewer.backdrop()) return null;
        return lean.direction.scale(.24*smooth((lean.ticks+pt)/9f));
    }

    private static float smooth(float p) {
        p=Mth.clamp(p,0,1);
        return p*p*(3-2*p);
    }

    public static void aim(HumanoidModel<?> model,LivingEntity actor,float pt) {
        if (!actor.isUsingItem() || !PhotoCuts.camera(actor.getUseItem())) return;
        float u=smooth((actor.getTicksUsingItem()+pt)/5);
        boolean right=UsePose.right(actor);
        for (int side=0;side<2;side++) {
            boolean main=side==0;
            if (!main && !actor.getItemInHand(actor.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND?
                    net.minecraft.world.InteractionHand.OFF_HAND:net.minecraft.world.InteractionHand.MAIN_HAND).isEmpty()) continue;
            var arm=right==main?model.rightArm:model.leftArm;
            float sign=right==main?-1:1;
            arm.xRot+=u*((main?-2.02f:-1.89f)+model.head.xRot*.86f-arm.xRot);
            arm.yRot+=u*(model.head.yRot*.82f+sign*(main?.045f:.32f)-arm.yRot);
            arm.zRot+=u*(sign*.05f-arm.zRot);
        }
    }

    public static boolean lens(HumanoidModel<?> model,LivingEntity p,ItemStack item,HumanoidArm arm,
                               PoseStack pose,MultiBufferSource out,int light) {
        if (!p.isUsingItem() || !PhotoCuts.camera(item) || !PhotoCuts.camera(p.getUseItem()) ||
                (arm==HumanoidArm.RIGHT)!=UsePose.right(p)) return false;
        float u=smooth((p.getTicksUsingItem()+partial)/5);
        pose.pushPose();
        try {
            model.head.translateAndRotate(pose);
            pose.translate((arm==HumanoidArm.RIGHT?-1:1)*(.055+.23*(1-u)),.48-.695*u,-.41-.20*u);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180));
            pose.scale(.61f,.61f,.61f);
            mc.getItemRenderer().renderStatic(item,net.minecraft.world.item.ItemDisplayContext.FIXED,light,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,pose,out,p.level(),p.getId());
            if (u>.9 && !Viewer.backdrop() && focused.containsKey(mc.player) &&
                    PhotoPort.tag(item).getLong("QuietUntil")<=p.level().getGameTime() &&
                    p.getViewVector(partial).dot(mc.player.getEyePosition().subtract(p.getEyePosition()).normalize())>.64) {
                pose.translate(0,-.055,.052);
                float r=.024f+.035f*(float)Math.pow(.5+.5*Math.cos(.43*(p.tickCount+partial)),4);
                var v=out.getBuffer(net.minecraft.client.renderer.RenderType.debugQuads());
                PhotoClient.strip(v,pose,-r*3,-r*.18f,r*3,r*.18f,251,165);
                PhotoClient.strip(v,pose,-r*.18f,-r*2,r*.18f,r*2,248,160);
                PhotoClient.strip(v,pose,-r,-r,r,r,255,235);
            }
        } finally { pose.popPose(); }
        return true;
    }

    static void world(PoseStack stack,Vec3 eye,float pt) {
        partial=pt;
        if (mc.level!=world || world==null || Viewer.backdrop() || mc.player==null) return;
        if (shots.isEmpty()) return;
        var out=mc.renderBuffers().bufferSource();
        for (var shot:shots) {
            float t=(mc.player.tickCount-shot.tick+pt)/10f;
            if (t<0 || t>=1) continue;
            float fold=smooth(t),width=1-.993f*smooth(t*1.32f);
            for (var figure:shot.images) {
                if (!figure.subject.isRemoved()) continue;
                Vec3 at=figure.base.lerp(shot.lens.eye(),.23*fold*fold).subtract(eye);
                if (at.lengthSqr()<.16) continue;
                stack.pushPose();
                try {
                    stack.translate(at.x,at.y+figure.subject.getBbHeight()*.5*fold*fold,at.z);
                    stack.scale(width,1-fold*fold,width);
                    draw(figure,stack,out);
                } finally { stack.popPose(); }
            }
        }
        out.endBatch();
    }

    private static void draw(Image image,PoseStack stack,MultiBufferSource out) {
        var e=image.subject;
        mc.getEntityRenderDispatcher().getRenderer(e).render(e,image.yaw,1,stack,out,LightTexture.FULL_BRIGHT);
    }

    static void paper(GuiGraphics g,int w,int h) {
        if (mc.player==null || world!=mc.level) return;
        for (int i=shots.size()-1;i>=0;i--) {
            var shot=shots.get(i);
            if (shot.print==null) continue;
            var card=PhotoCatalog.cards.get(shot.print);
            if (card==null || card.getByteArray("Cover").length!=PhotoCatalog.BYTES) continue;
            float t=mc.player.tickCount-shot.tick+partial;
            if (t<5 || t>=38) continue;
            int width=Math.min(128,w/3),height=width*9/16;
            int x=12,y=h-height-58+(int)((1-smooth((t-5)/7)+smooth((t-30)/8))*(height+68));
            int right=x+width,bottom=y+height;
            g.fill(x-3,y-2,right+6,bottom+11,0x480c0e13);
            g.fill(x-4,y-4,right+4,bottom+9,0xffeae4d7);
            g.fill(x-1,y-1,right+1,bottom+1,0xffb3ac9d);
            g.fill(x,y,right,bottom,0xffe2dcca);
            int reveal=(int)((height+12)*smooth((t-10)/15));
            g.enableScissor(x,y,right,bottom);
            try {
                if (reveal>0) {
                    g.enableScissor(x,Math.max(y,bottom-reveal),right,bottom);
                    try { Viewer.cover(g,card,x,y,width,height); }
                    finally { g.disableScissor(); }
                    for (int k=0;k<12;k++) {
                        int row=bottom-reveal+k;
                        g.fill(x,row,right,row+1,((12-k)*20<<24)|0xe2dcca);
                    }
                }
                if (t>=10 && !shot.images.isEmpty()) figures(g,shot,x,y,width,height);
            } finally { g.disableScissor(); }
            break;
        }
    }

    private static void figures(GuiGraphics g,Shot shot,int x,int y,int w,int h) {
        var lens=shot.lens;
        Vec3 axis=lens.forward(),right=Vec3.directionFromRotation(0,lens.yaw()+90),up=right.cross(axis);
        for (var figure:shot.images) {
            Vec3 delta=figure.base.subtract(lens.eye());
            double depth=delta.dot(axis);
            if (depth<.25) continue;
            double scale=h/(2*depth*lens.tangent());
            int px=x+w/2+(int)(delta.dot(right)*w/(2*depth*lens.tangent()*lens.aspect()));
            int py=y+h/2-(int)(delta.dot(up)*scale);
            PhotoClient.drawPlayer(g,figure.subject,px,py,(int)Math.max(1,Math.min(96,scale)),lens.yaw(),lens.pitch());
        }
    }
}

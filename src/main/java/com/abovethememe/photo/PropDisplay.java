package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** Reuse only the vanilla rendering models. These actors never join a world or receive ticks. */
final class PropDisplay {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<Integer,Entity> models=new HashMap<>();
    private static final net.minecraft.resources.ResourceLocation ORBS=
            net.minecraft.resources.ResourceLocation.tryParse("minecraft:textures/entity/experience_orb.png");
    private static final int[] XP_STEPS={1,3,7,17,37,73,149,307,617,1237,2477};
    static void clear() { models.clear(); }
    static void lightning(long seed,Vec3 offset,PoseStack pose,MultiBufferSource out) {
        var bolt=(LightningBolt)models.computeIfAbsent(100,k->new LightningBolt(EntityType.LIGHTNING_BOLT,mc.level));
        bolt.seed=seed;
        pose.pushPose();
        try {
            pose.translate(offset.x,offset.y,offset.z);
            mc.getEntityRenderDispatcher().getRenderer(bolt).render(bolt,0,0,pose,out,LightTexture.FULL_BRIGHT);
        } finally { pose.popPose(); }
    }
    static void releaseOldLevel() {
        if (!models.isEmpty() && models.values().iterator().next().level()!=mc.level) clear();
    }

    private static Entity model(int kind,int count) {
        int key=kind,value=1;
        if (kind==PhotoProps.XP) {
            for (int step:XP_STEPS) if (count>=step) value=step;
            key=-value;
        }
        var e=models.get(key);
        if (e!=null && e.level()==mc.level) return e;
        if (e!=null) clear();
        e=switch (kind) {
            case PhotoProps.TRIDENT -> new ThrownTrident(EntityType.TRIDENT,mc.level);
            case PhotoProps.SPECTRAL -> new SpectralArrow(EntityType.SPECTRAL_ARROW,mc.level);
            case PhotoProps.XP -> new ExperienceOrb(mc.level,0,0,0,value);
            case PhotoProps.FUSE -> new net.minecraft.world.entity.item.PrimedTnt(EntityType.TNT,mc.level);
            default -> new Arrow(EntityType.ARROW,mc.level);
        };
        models.put(key,e);
        return e;
    }

    static Entity vehicle(CompoundTag row,PhotoProps.Pose p) {
        int key=row.getInt("Kind");
        if (key==PhotoRide.BOAT && (row.getInt("Style") & PhotoRide.CHEST)!=0) key+=10;
        var model=models.computeIfAbsent(key,k->RideDisplay.create(k));
        model.setPos(p.at());
        model.setYRot(model.yRotO=p.yaw()); model.setXRot(model.xRotO=p.pitch());
        model.tickCount=(int)p.age();
        model.xOld=p.at().x; model.yOld=p.at().y; model.zOld=p.at().z;
        RideDisplay.configure(model,row,p);
        return model;
    }

    private static void draw(UUID photo,CompoundTag row,PhotoProps.Pose p,PoseStack pose,
                             MultiBufferSource buffer,int light,boolean flat) {
        int kind=row.getInt("Kind");
        if (kind==PhotoProps.FALL) {
            var tag=row.getCompound("Falling");
            pose.translate(-.5,0,-.5);
            if (FilmObjects.absent(tag.getString("Name"),net.minecraft.core.registries.BuiltInRegistries.BLOCK)) {
                FilmDisplay.falling(photo,tag,pose,buffer,light,p.age());
            } else {
                var state=PistonDisplay.state(tag);
                if (state.getRenderShape()==net.minecraft.world.level.block.RenderShape.MODEL)
                    mc.getBlockRenderer().renderSingleBlock(state,pose,buffer,light,OverlayTexture.NO_OVERLAY);
            }
            return;
        }
        if (kind==PhotoProps.FUSE) {
            var model=(net.minecraft.world.entity.item.PrimedTnt)model(kind,1);
            model.setPos(p.at());
            model.setFuse(p.state());
            model.tickCount=(int)p.age();
            mc.getEntityRenderDispatcher().getRenderer(model).render(model,0,p.age()-model.tickCount,pose,buffer,light);
            return;
        }
        boolean drop=kind==PhotoProps.DROP;
        if (drop || kind==PhotoProps.THROWN) {
            var stack=FilmDisplay.item(photo,row.getString("Item"));
            if (stack.isEmpty()) return;
            if (row.contains("Tint") && PhotoAlchemy.bottle(stack)) PhotoPort.tint(stack,row.getInt("Tint"));
            double phase=(row.getUUID("Object").hashCode()&255)*Math.PI/128;
            if (drop) {
                pose.translate(0,.22+.075*Math.sin(p.age()*.1+phase),0);
                pose.mulPose(Axis.YP.rotation((float)(p.age()*.05+phase)));
            } else {
                if (!flat) pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                pose.scale(.5f,.5f,.5f);
            }
            int n=row.getInt("N"),copies=drop?(n>48?5:n>32?4:n>16?3:n>1?2:1):1;
            for (int i=0;i<copies;i++) {
                mc.getItemRenderer().renderStatic(stack,drop?ItemDisplayContext.GROUND:ItemDisplayContext.FIXED,
                        light,OverlayTexture.NO_OVERLAY,pose,buffer,mc.level,0);
                pose.translate((i%2==0?.065:-.045),.023,.05);
            }
            return;
        }
        if (kind==PhotoDayun.TRUCK) {
            if (p.truck()!=null) com.abovethememe.client.dayun.DayunTruckRenderer.draw(p.truck(),p.yaw(),
                    !flat && p.at().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition())<38*38,pose,buffer,light);
            return;
        }
        if (kind==PhotoDayun.FLAT) {
            int flags=p.state();
            com.abovethememe.client.dayun.DayunFlatRenderer.draw(net.minecraft.core.Direction.from3DDataValue(flags&7),
                    p.yaw(),(flags&8)!=0,(flags&16)!=0,(flags&32)!=0,p.age(),pose,buffer);
            return;
        }
        if (kind>=PhotoRide.BOAT) {
            if (kind==PhotoRide.HORSE && !row.getBoolean("DrawMount")) return;
            var ride=vehicle(row,p);
            mc.getEntityRenderDispatcher().getRenderer(ride).render(ride,p.yaw(),p.age()-ride.tickCount,pose,buffer,light);
            return;
        }
        Entity e=model(kind,row.getInt("N"));
        e.setPos(p.at());
        e.setYRot(e.yRotO=p.yaw()); e.setXRot(e.xRotO=p.pitch());
        e.tickCount=(int)p.age();
        if (kind==PhotoProps.XP) {
            light=LightTexture.FULL_BRIGHT;
            if (flat) pose.mulPose(new org.joml.Quaternionf(mc.getEntityRenderDispatcher().cameraOrientation()).conjugate());
        }
        mc.getEntityRenderDispatcher().getRenderer(e).render(e,p.yaw(),p.age()-e.tickCount,pose,buffer,light);
    }

    static void world(CompoundTag clock,double frame,Vec3 eye,PoseStack pose,MultiBufferSource out) {
        if (!clock.contains(PhotoProps.KEY)) return;
        var rows=clock.getList(PhotoProps.KEY,10);
        for (Tag raw:rows) {
            var row=(CompoundTag)raw;
            if (row.getInt("Kind")==PhotoProps.MIST) continue;
            var p=PhotoProps.pose(rows,row,frame);
            if (p==null || p.at().distanceToSqr(eye)>96*96) continue;
            var d=p.at().subtract(eye);
            pose.pushPose();
            try {
                pose.translate(d.x,d.y,d.z);
                draw(clock.getUUID("Id"),row,p,pose,out,LevelRenderer.getLightColor(mc.level,BlockPos.containing(p.at())),false);
            } finally { pose.popPose(); }
        }
    }

    // GUI shaders do not consistently light the world orb renderer. Use its icon at the recorded age.
    private static void orb(GuiGraphics gui,int count,float age,float scale) {
        int icon=((ExperienceOrb)model(PhotoProps.XP,count)).getIcon();
        float size=Math.max(3,scale*.3f)/16;
        gui.pose().translate(0,-.17*scale,0);
        gui.pose().scale(size,size,1);
        gui.setColor(.54f+.43f*(float)Math.sin(age/2),1,.15f+.12f*(float)Math.cos(age/2),1);
        try { gui.blit(ORBS,-8,-8,(icon%4)*16f,(icon/4)*16f,16,16,64,64); }
        finally { gui.setColor(1,1,1,1); }
    }

    // The print and the hanging photo use the same fixed optical axis, independent of the viewer.
    static void project(CompoundTag clock,double frame,Vec3 eye,Vec3 aim,Vec3 right,PoseStack pose,
                        MultiBufferSource out,int light,GuiGraphics gui,int cx,int cy) {
        if (!clock.contains(PhotoProps.KEY)) return;
        boolean wall=gui==null;
        var rows=clock.getList(PhotoProps.KEY,10);
        double halfX=wall?.45:117,halfY=wall?.253125:66;
        double sy=halfY/Math.max(.1,clock.getDouble("Tangent"));
        double sx=halfX/Math.max(.1,clock.getDouble("Tangent")*clock.getDouble("Aspect"));
        var up=right.cross(aim);
        for (Tag raw:rows) {
            var row=(CompoundTag)raw;
            if (row.getInt("Kind")==PhotoProps.MIST) continue;
            var p=PhotoProps.pose(rows,row,frame);
            if (p==null) continue;
            var d=p.at().subtract(eye);
            double depth=d.dot(aim);
            if (depth<.5 || depth>96) continue;
            double x=d.dot(right)*sx/depth,y=d.dot(up)*sy/depth;
            float scale=(float)(sy/depth);
            if (Math.abs(x)>halfX || Math.abs(y)>halfY) continue;
            if (wall && (Math.abs(x)+scale*.55>halfX || Math.abs(y)+scale*.55>halfY)) continue;
            int kind=row.getInt("Kind");
            pose.pushPose();
            try {
                if (wall) {
                    pose.translate(-x,y,-.05);
                    pose.scale(scale,scale,.005f);
                } else {
                    pose.translate(cx+x,cy-y,210);
                    if (kind==PhotoProps.XP) {
                        orb(gui,row.getInt("N"),p.age(),scale);
                        continue;
                    }
                    pose.scale(-scale,-scale,scale);
                }
                if (kind!=PhotoProps.XP && kind!=PhotoProps.THROWN) {
                    pose.mulPose(Axis.XP.rotationDegrees(-clock.getFloat("Pitch")));
                    pose.mulPose(Axis.YP.rotationDegrees(clock.getFloat("Yaw")));
                }
                draw(clock.getUUID("Id"),row,p,pose,out,light,true);
            } finally { pose.popPose(); }
        }
        if (!wall) gui.flush();
    }
}

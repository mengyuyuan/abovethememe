package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Evaluate a recorded effect at the playhead. No world entities, damage or ticking particles. */
final class PhotoPlayback {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<String,ResourceLocation> sprites=new HashMap<>();

    static void action(LivingEntity actor,CompoundTag anchor,double frame) {
        int now=Mth.floor(frame);
        int hurt=now-anchor.getInt("HurtAt");
        actor.hurtTime=anchor.contains("HurtAt") && hurt>=0?Math.max(0,10-hurt):0;
        if (!anchor.getBoolean("PastAnimal")) return;
        if (actor instanceof com.abovethememe.mixin.PhotoSheepMixin sheep)
            sheep.above$photoGrazing(anchor.contains("GrazeAt")?Mth.clamp(40-(now-anchor.getInt("GrazeAt")),0,40):0);
        actor.deathTime=anchor.contains("DeathAt")?Mth.clamp(now-anchor.getInt("DeathAt")+1,0,20):0;
        if (anchor.contains("SwingAt")) {
            double phase=(frame-anchor.getInt("SwingAt"))/6;
            actor.attackAnim=actor.oAttackAnim=phase>=0 && phase<1?(float)phase:0;
        }
    }

    private static boolean explicit(ListTag rows,CompoundTag cue,String name) {
        for (Tag raw:rows) {
            var other=(CompoundTag)raw;
            if (other.getInt("T")==cue.getInt("T") && name.equals(other.getString("Sound"))
                    && point(other).distanceToSqr(point(cue))<.01) return true;
        }
        return false;
    }
    // Some effects are sounded by the vanilla client only. Use the local event when no sound was recorded.
    static void sound(CompoundTag last,CompoundTag clock) {
        if (mc.level==null || mc.player==null || mc.isPaused() || !clock.contains(PhotoCues.KEY)
                || !clock.getBoolean("Inside") && !(mc.screen instanceof PhotoScreen)) return;
        var rows=clock.getList(PhotoCues.KEY,10);
        for (int i=rows.size()-1;i>=0;i--) {
            var r=rows.getCompound(i);
            String kind=r.getString("Cue");
            boolean burst=kind.equals("Burst"),bolt=kind.equals("Bolt");
            if ((!burst && !bolt && !kind.equals("Sound")) || r.getInt("Age")!=0) continue;
            String name=burst?"minecraft:entity.generic.explode":bolt?"minecraft:entity.lightning_bolt.thunder":r.getString("Sound");
            boolean accent=name.equals("minecraft:entity.generic.explode") || name.equals("minecraft:entity.lightning_bolt.thunder");
            if (!PhotoCues.audible(last,clock,r.getInt("T"),accent) || ((burst || bolt) && explicit(rows,r,name))) continue;
            var id=ResourceLocation.tryParse(name);
            SoundSource source;
            try { source=burst?SoundSource.BLOCKS:bolt?SoundSource.WEATHER:SoundSource.valueOf(r.getString("Bus")); }
            catch (IllegalArgumentException ignored) { continue; }
            if (!PhotoCues.soundAllowed(id,source) || !BuiltInRegistries.SOUND_EVENT.containsKey(id)) continue;
            var pos=point(r);
            if (!clock.getBoolean("Inside")) {
                // The preview has its own camera in studio coordinates.
                var offset=pos.subtract(clock.getDouble("EyeX"),clock.getDouble("EyeY"),clock.getDouble("EyeZ"));
                pos=mc.player.getEyePosition().add(offset.yRot((clock.getFloat("Yaw")-mc.player.getYRot())*Mth.DEG_TO_RAD));
            }
            float volume=burst||bolt?2:r.getFloat("Volume"),pitch=burst?.86f:bolt?1:r.getFloat("Pitch");
            if (volume>0 && pitch>0 && Float.isFinite(volume) && Float.isFinite(pitch))
                mc.level.playLocalSound(pos.x,pos.y,pos.z,BuiltInRegistries.SOUND_EVENT.get(id),
                        source,Math.min(4,volume),Mth.clamp(pitch,.5f,2f),false);
        }
    }

    private interface Sprite { void draw(ResourceLocation image,Vec3 delta,float radius); }
    private static Vec3 point(CompoundTag r) {
        return new Vec3(r.getDouble("X"),r.getDouble("Y"),r.getDouble("Z"));
    }
    private static ResourceLocation sprite(String type,int phase) {
        String key=switch (type) {
            case "explosion","explosion_emitter" -> "explosion_"+phase;
            case "heart","flame" -> type;
            case "damage_indicator" -> "damage";
            case "crit","electric_spark" -> "spark_"+(phase/2);
            case "end_rod" -> "glitter_"+(7-phase/2);
            case "splash" -> "splash_"+(phase/4);
            case "happy_villager" -> "glitter_"+(phase/2);
            default -> "generic_"+(7-phase/2);
        };
        return sprites.computeIfAbsent(key,k->ResourceLocation.tryParse("minecraft:textures/particle/"+k+".png"));
    }
    private static void sample(CompoundTag clock,double frame,Vec3 eye,Sprite draw) {
        for (Tag raw:clock.getList(PhotoCues.KEY,10)) {
            var r=(CompoundTag)raw;
            String kind=r.getString("Cue");
            if ("Sound".equals(kind) || "Bolt".equals(kind)) continue;
            double age=frame-r.getInt("T")+r.getInt("Age");
            if (age<0 || age>=PhotoCues.duration(kind)) continue;
            Vec3 center=point(r).subtract(eye);
            if (!(center.lengthSqr()<96*96)) continue;
            String type=switch (kind) {
                case "Love" -> "heart";
                case "Burst" -> "explosion_emitter";
                case "Impact" -> "crit";
                default -> r.getString("Type");
            };
            boolean blast=type.startsWith("explosion");
            int count=switch(kind) {
                case "Burst" -> 9;
                case "Love" -> 7;
                case "Impact" -> 6;
                case "DayunSlam" -> 24;
                case "DayunCrash" -> 11;
                case "DayunBump" -> 5;
                default -> Mth.clamp(r.getInt("Count"),1,32);
            };
            if (center.lengthSqr()>32*32) count=Math.min(count,4);
            // A stable per-emitter sequence keeps pause, replay and reverse deterministic.
            long seed=Double.doubleToLongBits(r.getDouble("Y"))^kind.hashCode()^r.getInt("Seed");
            for (int i=0;i<count;i++) {
                double phase=(age-(blast?i*.65:0))/(blast?14:PhotoCues.duration(kind));
                if (phase<0 || phase>=1) continue;
                double a=i*2.39996323+(seed&255),v=Math.sin(i*13.17+((seed>>>8)&255));
                double x=Math.cos(a),z=Math.sin(a);
                double spread=blast?(i==0?0:.42+phase*1.7):.15+.45*phase;
                Vec3 at;
                if (kind.startsWith("Dayun")) {
                    double radius=kind.equals("DayunSlam")?.44+phase*1.68:.28+phase*.74;
                    at=center.add(x*radius,.09+(.34+v*.22)*Math.sin(phase*Math.PI),z*radius);
                } else if (kind.equals("Dust")) {
                    double drift=age*Mth.clamp(r.getFloat("Speed"),-1,1);
                    at=center.add(x*(r.getFloat("DX")+drift),v*(r.getFloat("DY")+drift)+phase*.52,
                            z*(r.getFloat("DZ")+drift));
                } else {
                    at=center.add(x*spread,v*spread+(kind.equals("Love")?phase*.75:0),z*spread);
                }
                if (!Double.isFinite(at.lengthSqr())) continue;
                float radius=(float)((blast?.95:type.equals("heart")?.15:.095)*Math.min(1,(1-phase)*4));
                draw.draw(sprite(type,(int)(phase*16)),at,radius);
            }
        }
    }
    static void world(CompoundTag clock,double frame,Vec3 eye,PoseStack pose,MultiBufferSource out) {
        if (!clock.contains(PhotoCues.KEY)) return;
        for (Tag raw:clock.getList(PhotoCues.KEY,10)) {
            var row=(CompoundTag)raw;
            double age=frame-row.getInt("T")+row.getInt("Age");
            if (!"Bolt".equals(row.getString("Cue")) || age<0 || age>=3) continue;
            PropDisplay.lightning(row.getLong("Fork"),point(row).subtract(eye),pose,out);
        }
        sample(clock,frame,eye,(image,d,r)->{
            pose.pushPose();
            pose.translate(d.x,d.y,d.z);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            var v=out.getBuffer(RenderType.entityTranslucent(image));
            PhotoClient.corner(v,pose,-r,r,0,0,LightTexture.FULL_BRIGHT);
            PhotoClient.corner(v,pose,r,r,1,0,LightTexture.FULL_BRIGHT);
            PhotoClient.corner(v,pose,r,-r,1,1,LightTexture.FULL_BRIGHT);
            PhotoClient.corner(v,pose,-r,-r,0,1,LightTexture.FULL_BRIGHT);
            pose.popPose();
        });
    }
    static void preview(CompoundTag clock,double frame,GuiGraphics g,int x,int y,
                        Vec3 eye,Vec3 forward,Vec3 right,Vec3 up,double sx,double sy) {
        if (!clock.contains(PhotoCues.KEY)) return;
        for (Tag raw:clock.getList(PhotoCues.KEY,10)) {
            var row=(CompoundTag)raw;
            double age=frame-row.getInt("T")+row.getInt("Age");
            if (!"Bolt".equals(row.getString("Cue")) || age<0 || age>=3) continue;
            var at=point(row).subtract(eye);
            double depth=at.dot(forward);
            if (depth<.5) continue;
            var random=new Random(row.getLong("Fork"));
            double u=x+at.dot(right)*sx/depth,v=y-at.dot(up)*sy/depth;
            if (Math.abs(u-x)>150 || v>y+95) continue;
            for (int i=0;i<180 && v>=y-66;i++,v--) {
                int a=(int)u,b=(int)v;
                g.fill(a-2,b,a+3,b+1,0x68789fff);
                g.fill(a,b,a+1,b+1,0xfff1faff);
                u+=random.nextDouble()*1.9-.95;
            }
        }
        sample(clock,frame,eye,(image,d,r)->{
            double depth=d.dot(forward);
            if (depth<.5) return;
            int size=Mth.clamp((int)Math.round(2*r*sy/depth),1,150);
            int u=(int)Math.round(d.dot(right)*sx/depth),v=(int)Math.round(d.dot(up)*sy/depth);
            if (Math.abs(u)<117+size && Math.abs(v)<66+size)
                g.blit(image,x+u-size/2,y-v-size/2,size,size,0,0,1,1,1,1);
        });
    }
}

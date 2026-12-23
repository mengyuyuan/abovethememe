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
    private static final Map<ResourceLocation,ResourceLocation> images=new HashMap<>();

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
    static boolean previewing;
    static void sound(CompoundTag last,CompoundTag clock) {
        if (mc.level==null || mc.player==null || mc.isPaused() || !clock.contains(PhotoCues.KEY)
                || !clock.getBoolean("Inside") && !Viewer.viewingPrint(mc.screen) && !PhotoPane.listening(clock)) return;
        var rows=clock.getList(PhotoCues.KEY,10);
        for (int i=rows.size()-1;i>=0;i--) {
            var r=rows.getCompound(i);
            String kind=r.getString("Cue");
            boolean burst=kind.equals("Burst"),bolt=kind.equals("Bolt"),splash=PhotoCues.splash(kind);
            boolean implied=burst || bolt || splash;
            if ((!implied && !kind.equals("Sound")) || r.getInt("Age")!=0) continue;
            String name=burst?"minecraft:entity.generic.explode":bolt?"minecraft:entity.lightning_bolt.thunder":
                    splash?"minecraft:entity.splash_potion.break":r.getString("Sound");
            boolean accent=name.equals("minecraft:entity.generic.explode") || name.equals("minecraft:entity.lightning_bolt.thunder")
                    || name.equals("minecraft:entity.splash_potion.break");
            if (!PhotoCues.audible(last,clock,r.getInt("T"),accent) || (implied && explicit(rows,r,name))) continue;
            var id=ResourceLocation.tryParse(name);
            SoundSource source;
            try { source=burst?SoundSource.BLOCKS:bolt?SoundSource.WEATHER:splash?SoundSource.NEUTRAL:SoundSource.valueOf(r.getString("Bus")); }
            catch (IllegalArgumentException ignored) { continue; }
            if (!PhotoCues.soundAllowed(id,source) || !BuiltInRegistries.SOUND_EVENT.containsKey(id)) continue;
            var pos=point(r);
            if (!clock.getBoolean("Inside")) {
                // The preview has its own camera in studio coordinates.
                var offset=pos.subtract(clock.getDouble("EyeX"),clock.getDouble("EyeY"),clock.getDouble("EyeZ"));
                pos=mc.player.getEyePosition().add(offset.yRot((clock.getFloat("Yaw")-mc.player.getYRot())*Mth.DEG_TO_RAD));
            }
            float volume=burst||bolt?2:splash?1:r.getFloat("Volume"),pitch=burst?.86f:bolt||splash?1:r.getFloat("Pitch");
            if (volume>0 && pitch>0 && Float.isFinite(volume) && Float.isFinite(pitch)) {
                previewing=!clock.getBoolean("Inside");
                try {
                    mc.level.playLocalSound(pos.x,pos.y,pos.z,BuiltInRegistries.SOUND_EVENT.get(id),
                            source,Math.min(4,volume),Mth.clamp(pitch,.5f,2f),false);
                } finally { previewing=false; }
            }
        }
    }

    interface Sprite { void draw(ResourceLocation image,Vec3 delta,float radius,int color); }
    private static Vec3 point(CompoundTag r) {
        return new Vec3(r.getDouble("X"),r.getDouble("Y"),r.getDouble("Z"));
    }
    private static net.minecraft.client.particle.SpriteSet strip(String type) {
        var id=ResourceLocation.tryParse(type.indexOf(':')<0?"minecraft:"+type:type);
        return id==null?null:((SparkRecorder.Atlas)mc.particleEngine).above$strip(id);
    }
    private static ResourceLocation frame(net.minecraft.client.particle.SpriteSet set,int phase) {
        if (set==null) return null; // Logical emitters without a sprite are not pictures.
        var name=set.get(phase,15).contents().name();
        if (name.getPath().equals("missingno")) return null;
        return images.computeIfAbsent(name,k->ResourceLocation.tryParse(k.getNamespace()+":textures/particle/"+k.getPath()+".png"));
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
    // Evaluate each visible mote from the original event. No live emitters survive a seek.
    private static void burst(CompoundTag row,Vec3 center,double age,Sprite draw) {
        double scale=Mth.clamp(row.getFloat("Radius")*.25,.32,3);
        int seed=row.getInt("Seed");
        boolean distant=center.lengthSqr()>32*32;
        if (age<20) {
            int count=distant?4:9;
            for (int i=0;i<count;i++) {
                double phase=(age-i*.65)/14;
                if (phase<0 || phase>=1) continue;
                double angle=i*2.399963+(seed&255);
                double rise=Math.sin(i*13.17+((seed>>>8)&255));
                double spread=i==0?0:scale*(.42+phase*1.7);
                var pos=center.add(Math.cos(angle)*spread,rise*spread,Math.sin(angle)*spread);
                float r=(float)(scale*.95*Math.min(1,(1-phase)*4));
                draw.draw(sprite("explosion",(int)(phase*16)),pos,r,0xffffffff);
            }
        }
        if (age<4) return;
        int count=distant?4:16;
        for (int i=0;i<count;i++) {
            int h=Integer.rotateLeft(seed*0x9e3779b9+i*0x6ac690c5,11);
            double start=4+(h&7),life=PhotoCues.AFTERGLOW-start-((h>>>3)&15);
            double u=(age-start)/life;
            if (u<=0 || u>=1) continue;
            double angle=i*2.399963+(seed&255);
            double radius=scale*(.18+((h>>>7)&31)*.03+1.05*Math.sqrt(u));
            double height=scale*(.1+((h>>>12)&15)*.051)+u*(1.7+((h>>>16)&7)*.2);
            var pos=center.add(Math.cos(angle)*radius+.48*u,height,Math.sin(angle)*radius-.12*u);
            int grey=96+((h>>>19)&63)+(int)(u*42);
            int alpha=(int)(178*Math.min(1,u*7)*(1-u*u));
            if (alpha>0) draw.draw(sprite("smoke",(int)(u*16)),pos,
                    (float)((.26+u*.43)*Math.sqrt(scale)),alpha<<24|grey*0x010101);
        }
    }
    private static void trail(CompoundTag clock,double frame,Vec3 eye,Sprite draw) {
        if (!clock.getBoolean("FuseTrail")) return;
        var props=clock.getList(PhotoProps.KEY,10);
        for (var raw:props) {
            var row=(CompoundTag)raw;
            if (row.getInt("Kind")!=PhotoProps.FUSE) continue;
            int first=Math.max(row.getInt("T"),Mth.floor(frame)-6);
            int last=Math.min(row.getInt("T")+row.getInt("Span"),Mth.floor(frame));
            for (int t=first;t<=last;t++) {
                var p=PhotoProps.pose(props,row,t);
                if (p==null || p.at().distanceToSqr(eye)>32*32) continue;
                double u=(frame-t)/7;
                var d=p.at().subtract(eye).add(.06*Math.sin(p.age()*2),.94+.55*u,.04*Math.cos(p.age()));
                draw.draw(sprite("smoke",(int)(u*16)),d,(float)(.054+.061*u),
                        (int)(190*(1-u))<<24|0x6e6964);
            }
        }
    }
    // A single looping emitter for actor auras and world clouds. Age stays relative to
    // the recorded body, so neither trimming the clip nor switching view restarts it.
    private static void plume(Vec3 center,double age,int seed,double radius,double height,int rgb,
                              int count,String type,Sprite draw) {
        var frames=strip(type);
        if (frames==null) return;
        if (center.lengthSqr()>32*32) count=Math.min(count,5);
        for (int i=0;i<count;i++) {
            double cycle=age/18+i*.618033989;
            double u=cycle-Math.floor(cycle);
            int h=Integer.rotateLeft(seed+i*0x9e3779b9+(int)Math.floor(cycle)*0x6ac690c5,13);
            double angle=(h&1023)*.006135923+u*.55;
            double reach=radius*Math.sqrt((h>>>10&255)/255.)*(.9+u*.1);
            double rise=height*((h>>>18&255)/512.+u*.6);
            var pos=center.add(Math.cos(angle)*reach,rise,Math.sin(angle)*reach);
            var image=frame(frames,(int)(u*16));
            if (image==null) continue;
            int alpha=(int)(220*Math.min(1,Math.min(u*6,(1-u)*4)));
            draw.draw(image,pos,.09f+(h>>>26)*.0009f,alpha<<24|rgb&PhotoAlchemy.RGB);
        }
    }
    static void aura(Vec3 center,float width,float height,int seed,int state,double age,Sprite draw) {
        plume(center,age,seed,width*.72,height,state,(state&PhotoAlchemy.AMBIENT)!=0?2:6,"entity_effect",draw);
    }
    private static void mist(CompoundTag clock,double frame,Vec3 eye,Sprite draw) {
        if (!clock.getBoolean("Mist")) return;
        var rows=clock.getList(PhotoProps.KEY,10);
        for (var raw:rows) {
            var row=(CompoundTag)raw;
            if (row.getInt("Kind")!=PhotoProps.MIST) continue;
            var p=PhotoProps.pose(rows,row,frame);
            if (p==null || p.at().distanceToSqr(eye)>96*96) continue;
            boolean waiting=p.state()<0;
            String type=row.getString("Emitter");
            boolean dragon="dragon_breath".equals(type);
            double radius=waiting?.2:p.state()/1024.;
            int count=waiting?3:Math.min(72,(int)Math.ceil(radius*radius*6));
            plume(p.at().subtract(eye),p.age(),row.getUUID("Object").hashCode(),radius,dragon?1.1:.55,
                    dragon?0xb03be6:row.getInt("Tint"),count,type,draw);
        }
    }
    static void sample(CompoundTag clock,double frame,Vec3 eye,Sprite draw) {
        trail(clock,frame,eye,draw);
        mist(clock,frame,eye,draw);
        if (!clock.contains(PhotoCues.KEY)) return;
        for (Tag raw:clock.getList(PhotoCues.KEY,10)) {
            var r=(CompoundTag)raw;
            String kind=r.getString("Cue");
            if ("Sound".equals(kind) || "Bolt".equals(kind)) continue;
            double age=frame-r.getInt("T")+r.getInt("Age");
            if (age<0 || age>=PhotoCues.duration(kind)) continue;
            Vec3 center=point(r).subtract(eye);
            if (!(center.lengthSqr()<96*96)) continue;
            if ("Burst".equals(kind)) {
                burst(r,center,age,draw);
                continue;
            }
            String type=switch (kind) {
                case "Love" -> "heart";
                case "Impact" -> "crit";
                case "Splash","Lingering" -> "effect";
                default -> r.getString("Type");
            };
            boolean blast=type.startsWith("explosion");
            boolean splash=PhotoCues.splash(kind),dust=kind.equals("Dust");
            boolean directed=dust && r.getInt("Count")==0;
            int tint=r.contains("Tint")?0xff000000|r.getInt("Tint"):-1;
            if (r.contains("Until")) tint=FilmTint.mix(tint,r.getInt("Until"),(float)age/20);
            var image=dust || splash?frame(strip(type),(int)(age*.8)):null;
            if (dust && image==null && !blast) continue;
            int count=switch(kind) {
                case "Love" -> 7;
                case "Impact" -> 6;
                case "Splash","Lingering" -> 28;
                case "DayunSlam" -> 24;
                case "DayunCrash" -> 11;
                case "DayunBump" -> 5;
                default -> Mth.clamp(r.getInt("Count"),1,32);
            };
            if (center.lengthSqr()>32*32) count=Math.min(count,4);
            float sx=r.getFloat("Speed");
            float sy=r.contains("SpeedY")?r.getFloat("SpeedY"):sx;
            float sz=r.contains("SpeedZ")?r.getFloat("SpeedZ"):sx;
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
                } else if (splash) {
                    double radius=(.35+1.15*Math.sqrt(phase))*(1+v*.53);
                    at=center.add(x*radius,.12+Math.sin(phase*Math.PI)*(.7+v*.38),z*radius);
                } else if (directed) {
                    at=center.add(age*sx*r.getFloat("DX"),age*sy*r.getFloat("DY"),age*sz*r.getFloat("DZ"));
                } else if (dust) {
                    at=center.add(x*(r.getFloat("DX")+age*Mth.clamp(sx,-1,1)),
                            v*(r.getFloat("DY")+age*Mth.clamp(sy,-1,1))+phase*.52,
                            z*(r.getFloat("DZ")+age*Mth.clamp(sz,-1,1)));
                } else {
                    at=center.add(x*spread,v*spread+(kind.equals("Love")?phase*.75:0),z*spread);
                }
                if (!Double.isFinite(at.lengthSqr())) continue;
                float radius=(float)((blast?.95:type.equals("heart")?.15:.095)*Math.min(1,(1-phase)*4));
                if (r.contains("Size")) radius*=r.getFloat("Size");
                draw.draw(image==null?sprite(type,(int)(phase*16)):image,at,radius,tint);
            }
        }
    }
    private static void quad(PoseStack pose,MultiBufferSource out,ResourceLocation image,float r,int color) {
        var v=out.getBuffer(RenderType.entityTranslucent(image));
        PhotoClient.weather(v,pose,-r,r,0,0,0,color,LightTexture.FULL_BRIGHT);
        PhotoClient.weather(v,pose,r,r,0,1,0,color,LightTexture.FULL_BRIGHT);
        PhotoClient.weather(v,pose,r,-r,0,1,1,color,LightTexture.FULL_BRIGHT);
        PhotoClient.weather(v,pose,-r,-r,0,0,1,color,LightTexture.FULL_BRIGHT);
    }
    static Sprite wall(CompoundTag clock,Vec3 aim,Vec3 right,PoseStack pose,MultiBufferSource out) {
        double sy=.253125/Math.max(.1,clock.getDouble("Tangent"));
        double sx=.45/Math.max(.1,clock.getDouble("Tangent")*clock.getDouble("Aspect"));
        var up=right.cross(aim);
        return (image,d,r,color)->{
            double depth=d.dot(aim);
            if (depth<.5) return;
            double x=d.dot(right)*sx/depth,y=d.dot(up)*sy/depth;
            float size=(float)(r*sy/depth);
            if (Math.abs(x)+size>.45 || Math.abs(y)+size>.253125) return;
            pose.pushPose();
            try {
                pose.translate(-x,y,-.057);
                quad(pose,out,image,size,color);
            } finally { pose.popPose(); }
        };
    }
    static Sprite world(CompoundTag clock,double frame,Vec3 eye,PoseStack pose,MultiBufferSource out) {
        for (Tag raw:clock.getList(PhotoCues.KEY,10)) {
            var row=(CompoundTag)raw;
            double age=frame-row.getInt("T")+row.getInt("Age");
            if (!"Bolt".equals(row.getString("Cue")) || age<0 || age>=3) continue;
            PropDisplay.lightning(row.getLong("Fork"),point(row).subtract(eye),pose,out);
        }
        return (image,d,r,color)->{
            pose.pushPose();
            try {
                pose.translate(d.x,d.y,d.z);
                pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                quad(pose,out,image,r,color);
            } finally { pose.popPose(); }
        };
    }
    static Sprite preview(CompoundTag clock,double frame,GuiGraphics g,int x,int y,
                        Vec3 eye,Vec3 forward,Vec3 right,Vec3 up,double sx,double sy) {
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
        return (image,d,r,color)->{
            double depth=d.dot(forward);
            if (depth<.5) return;
            int size=Mth.clamp((int)Math.round(2*r*sy/depth),1,150);
            int u=(int)Math.round(d.dot(right)*sx/depth),v=(int)Math.round(d.dot(up)*sy/depth);
            if (Math.abs(u)>=117+size || Math.abs(v)>=66+size) return;
            g.pose().pushPose();
            try {
                g.pose().translate(x+u,y-v,220);
                g.pose().scale(1,-1,1);
                quad(g.pose(),g.bufferSource(),image,size*.5f,color);
            } finally { g.pose().popPose(); }
        };
    }
}

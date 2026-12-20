package com.abovethememe.photo;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import static org.lwjgl.glfw.GLFW.*;

/** A local camera transform. The visitor stays the actual camera entity for networking,
 * interaction checks, inventory ownership, and the ordinary return from the print. */
public final class PhotoView {
    private static final Minecraft mc=Minecraft.getInstance();
    static UUID photo,subject;
    private static String label="";
    private static int number;
    static boolean eyes;
    private static boolean visible,approximate,pending;
    private static float orbit,tilt=13,distance=3.5f;
    private static Shot last;
    public record Shot(Vec3 point,float yaw,float pitch) {}

    public static boolean active() {
        return subject!=null && mc.player!=null && mc.level!=null && mc.level.dimension()==Photos.STUDIO;
    }
    public static boolean detached() { return active() && last!=null; }
    public static com.abovethememe.client.slice.PhotoDouble firstPerson() {
        if (!detached() || !eyes || !visible) return null;
        var actor=Viewer.figure(subject);
        return actor instanceof com.abovethememe.client.slice.PhotoDouble past && !past.shaped()?past:null;
    }
    public static float handTime(LivingEntity player) { return AvatarPlayer.partial(player); }
    static boolean show(LivingEntity actor) { return !active() || !eyes || actor!=Viewer.figure(subject); }
    static String name(CompoundTag data) {
        String current=currentName(Viewer.clock(),data.getUUID("Subject"),data.getInt("Number"));
        return current!=null?current:display(data.getString("SubjectName"),data.getString("Mob"),data.getInt("Number"));
    }
    private static String currentName(CompoundTag clock,UUID key,int index) {
        for (var raw:clock.getList("Poses",10)) {
            var pose=(CompoundTag)raw;
            if (pose.hasUUID("Key") && key.equals(pose.getUUID("Key")))
                return display(PhotoFace.name(pose),PhotoFace.kind(pose),index);
        }
        return null;
    }
    static String display(String name,String mob,int index) {
        if (name.isBlank() && !mob.isBlank()) {
            var id=ResourceLocation.tryParse(mob);
            name=id!=null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)?
                    BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString():mob;
        }
        return (name.isBlank()?"身影":name)+" · "+index;
    }
    static void begin(CompoundTag msg) {
        if (!msg.hasUUID("Id") || !msg.hasUUID("Subject")) return;
        if (!msg.getUUID("Subject").equals(subject) || !msg.getUUID("Id").equals(photo)) {
            last=null;
            orbit=0; tilt=13; distance=3.5f;
        }
        photo=msg.getUUID("Id");
        subject=msg.getUUID("Subject");
        number=msg.getInt("Number");
        eyes=msg.getBoolean("Eyes");
        label=name(msg);
        visible=false;
        pending=true;
    }
    static void clear() {
        subject=photo=null;
        last=null;
        visible=eyes=pending=false;
        PhotoWindow.clear();
    }
    static void clock(CompoundTag data) {
        if (subject==null) return;
        if (data.getBoolean("Lost") || !data.getBoolean("Inside") || !photo.equals(data.getUUID("Id"))
                || !data.hasUUID("Focus") || !subject.equals(data.getUUID("Focus"))) { clear(); return; }
        visible=data.getBoolean("InFrame");
        var current=currentName(data,subject,number);
        if (current!=null) label=current;
        pending=false;
    }
    static void end() {
        if (active()) {
            var msg=new CompoundTag();
            msg.putUUID("Id",photo);
            Viewer.send("unfocus",msg);
        }
        clear();
    }
    static void freeze(Input input) {
        input.forwardImpulse=input.leftImpulse=0;
        input.left=input.right=input.up=input.down=input.jumping=input.shiftKeyDown=false;
    }
    public static boolean turn(double x,double y) {
        if (!active()) return false;
        if (!eyes) {
            orbit=Mth.wrapDegrees(orbit+(float)x*.15f);
            tilt=Mth.clamp(tilt+(float)y*.15f,-80,85);
        }
        return true;
    }
    public static boolean scroll(double delta) {
        if (!active() || mc.screen!=null) return false;
        if (!eyes) distance=Mth.clamp(distance-(float)delta*.5f,.55f,9f);
        return true;
    }
    public static boolean key(int key,int action) {
        if (!active() || mc.screen!=null || action==GLFW_RELEASE) return false;
        String command=switch (key) {
            case GLFW_KEY_G, GLFW_KEY_ESCAPE -> "unfocus";
            case GLFW_KEY_V -> "eyes";
            case GLFW_KEY_LEFT_BRACKET -> "prevCue";
            case GLFW_KEY_RIGHT_BRACKET -> "nextCue";
            case GLFW_KEY_PERIOD -> "nextTick";
            case GLFW_KEY_COMMA -> "prevTick";
            case GLFW_KEY_J,GLFW_KEY_L -> "speed";
            case GLFW_KEY_K -> "play";
            default -> null;
        };
        if (command==null) return false;
        if (action==GLFW_REPEAT && key!=GLFW_KEY_PERIOD && key!=GLFW_KEY_COMMA) return true;
        if (command.equals("unfocus")) { end(); return true; }
        if (command.equals("eyes")) { eyes=!eyes; return true; }
        var data=new CompoundTag();
        data.putUUID("Id",photo);
        var clock=Viewer.clock();
        if (command.equals("play")) data.putBoolean("Playing",!clock.getBoolean("Playing"));
        if (command.equals("speed")) data.putInt("Speed",PhotoPlayhead.cycle(clock.getBoolean("Playing"),
                clock.getInt("Speed"),key==GLFW_KEY_J));
        Viewer.send(command,data);
        return true;
    }
    private static boolean recorded(CompoundTag frame,Vec3 point) {
        long key=ChunkPos.asLong(BlockPos.containing(point));
        for (long k:frame.getLongArray("Area")) if (key==k) return true;
        return false;
    }
    public static Shot camera() {
        if (!active()) return null;
        double time=Viewer.cameraTime();
        if (pending || !visible) return last;
        var actor=Viewer.figure(subject);
        if (actor==null) return last;
        Vec3 at=AvatarPlayer.position(actor,time,false);
        if (!recorded(Viewer.clock(),at) || !mc.level.hasChunkAt(BlockPos.containing(at))) return last;
        double h=AvatarPlayer.eye(actor);
        approximate=h<=0 || !Double.isFinite(h) || AvatarPlayer.approximate(actor);
        if (h<=0 || !Double.isFinite(h)) h=actor.getEyeHeight();
        Vec3 eye=at.add(0,h,0);
        if (eyes) return last=new Shot(eye,actor.yHeadRot,actor.getXRot());
        float yaw=actor.yBodyRot+orbit;
        Vec3 pivot=eye.add(0,.18,0);
        Vec3 back=Vec3.directionFromRotation(tilt,yaw).scale(-1);
        double length=distance;
        // Sweep the near plane as well as the centre ray. Don't place the camera beyond
        // a narrow wall or infer terrain through the unrecorded side of a footprint.
        for (int i=0;i<8;i++) {
            Vec3 from=pivot.add((i&1)==0?-.1:.1,(i&2)==0?-.1:.1,(i&4)==0?-.1:.1);
            var hit=mc.level.clip(new ClipContext(from,from.add(back.scale(length)),
                    ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,actor));
            if (hit.getType()!=HitResult.Type.MISS) length=Math.max(0,from.distanceTo(hit.getLocation())-.1);
        }
        for (double d=.2;d<=length+.2;d+=.2) {
            if (!recorded(Viewer.clock(),pivot.add(back.scale(Math.min(length,d))))) { length=Math.max(0,d-.22); break; }
        }
        Vec3 point=pivot.add(back.scale(length));
        if (length<1.8 && tilt>=0) {
            double raise=(1.8-length)*.85;
            var up=mc.level.clip(new ClipContext(point,point.add(0,raise+.15,0),
                    ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,actor));
            if (up.getType()!=HitResult.Type.MISS) raise=Math.max(0,up.getLocation().y-point.y-.15);
            point=point.add(0,raise,0);
            float angle=(float)Math.toDegrees(Math.atan2(point.y-eye.y,Math.max(.1,length*Math.cos(tilt*Mth.DEG_TO_RAD))));
            return last=new Shot(point,yaw,Math.min(80,Mth.lerp((float)((1.8-length)/1.8),tilt,angle)));
        }
        return last=new Shot(point,yaw,tilt);
    }
    static void hud(GuiGraphics g,int width,int height,String key,double frame) {
        String mode=!visible?"当前无记录":last==null?"正在读取地形":eyes?(approximate?"近似视角":"当时视角"):"跟随";
        String title=mc.font.plainSubstrByWidth(label,Math.max(35,width-166))+"   "+mode+"   "+PhotoScreen.precise(frame);
        g.drawCenteredString(mc.font,title,width/2,5,0xfff8edd5);
        String hint=!visible?key+" 上一段 / 下一段    G 返回现场":
                key+" 找人    V "+(eyes?"跟随":"当时视角")+(eyes?"":"    滚轮拉近")+"    G 返回";
        if(!visible || com.abovethememe.client.gui.AnomalyHud.Hint.FOLLOW.show(31*label.hashCode()+(eyes?1:0)))
            g.drawCenteredString(mc.font,hint,width/2,height-62,0xffeee5cf);
    }
}

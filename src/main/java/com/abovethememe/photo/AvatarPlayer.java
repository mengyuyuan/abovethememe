package com.abovethememe.photo;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Render-only projection. A pose is a function of film time, never of the replay entity's tickCount. */
final class AvatarPlayer {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final ExecutorService decoder=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"Photo pose reader"); t.setDaemon(true);return t;
    });
    private static final Map<UUID,Sheet> sheets=new HashMap<>();
    private static final Map<LivingEntity,Playback> actors=new WeakHashMap<>();
    private static final float RAD=(float)Math.PI/180;
    private static final class Sheet {
        final Map<String,Model> models=new HashMap<>();
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        String current="";
        int used;
        int decodedPixels,decodedKeys,decodedRigs;
        volatile boolean closed;
        void close() {
            closed=true;
            for (var model:models.values()) if (model.texture!=null) mc.getTextureManager().release(model.texture);
            models.clear();
        }
    }
    private static final class Model {
        final AvatarData.Rig rig;
        final Map<String,AvatarData.Clip> clips=new HashMap<>();
        final ResourceLocation texture;
        Model(AvatarData.Rig rig,NativeImage pixels) {
            this.rig=rig;
            texture=mc.getTextureManager().register("oob_avatar",new DynamicTexture(pixels));
        }
    }
    static void clear() {
        sheets.values().forEach(Sheet::close);
        actors.clear();sheets.clear();
    }
    static void packet(String op,CompoundTag tag) {
        if (!tag.hasUUID("Id")) return;
        var id=tag.getUUID("Id");
        if (op.equals("avatarDrop")) {
            var old=sheets.remove(id);
            if (old!=null) old.close();
            return;
        }
        if (sheets.size()>=4 && !sheets.containsKey(id)) return;
        String rig=tag.getString("Rig"),name=tag.getString("Clip");
        if (rig.length()!=64 || !name.isEmpty() && !AvatarData.name(name)) return;
        var s=sheets.computeIfAbsent(id,k->new Sheet());
        byte[] b=tag.getByteArray("Bytes");
        int offset=tag.getInt("Offset");
        if (offset==0) { s.current=rig+name; s.bytes.reset(); }
        if (offset!=s.bytes.size() || !(rig+name).equals(s.current) || b.length<1 || b.length>24000 ||
                s.used+b.length>AvatarData.TOTAL || offset+b.length>(name.isEmpty()?AvatarData.MAX:AvatarData.MAX_CLIP)) return;
        s.bytes.writeBytes(b);
        s.used+=b.length;
        if (!tag.getBoolean("End")) return;
        byte[] data=s.bytes.toByteArray();
        s.bytes.reset();
        decoder.execute(()->{
            if (s.closed) return;
            try {
                if (name.isEmpty()) {
                    if (++s.decodedRigs>24 || !rig.equals(AvatarData.hash(data))) return;
                    var shape=AvatarData.rig(data);
                    // Bound native texture allocations separately from highly compressible on-disk images.
                    if (s.closed || (s.decodedPixels+=shape.pixels().length)>16*1024*1024) return;
                    var pixels=new NativeImage(shape.sizeX(),shape.sizeY(),false);
                    for (int y=0;y<shape.sizeY();y++) for (int x=0;x<shape.sizeX();x++)
                        pixels.setPixelRGBA(x,y,shape.pixels()[y*shape.sizeX()+x]);
                    var model=new AvatarData.Rig(shape.width(),shape.height(),0,0,null,shape.bones());
                    mc.execute(()->{
                        if (s.closed || s.models.size()>=24 || s.models.containsKey(rig)) pixels.close();
                        else s.models.put(rig,new Model(model,pixels));
                    });
                } else {
                    if (s.decodedKeys>=2_000_000) return;
                    var clip=AvatarData.clip(data,AvatarData.MAX_BONES);
                    if ((s.decodedKeys+=clip.keyCount())>2_000_000) return;
                    mc.execute(()->{
                        var model=s.models.get(rig);
                        if (s.closed || model==null || model.clips.size()>=128) return;
                        for (var track:clip.tracks()) if (track.bone()>=model.rig.bones().length) return;
                        model.clips.put(name,clip);
                    });
                }
            } catch (RuntimeException | IOException invalid) {
                com.abovethememe.AboveTheMemeMod.LOGGER.debug("Skipping a damaged avatar track",invalid);
            }
        });
    }
    static void bind(UUID id,LivingEntity actor,CompoundTag row) {
        if (!row.contains(AvatarData.RIG) || row.contains("GateView") || row.contains("FluidView") ||
                row.contains("Mob") || !row.hasUUID("Skin")) { actors.remove(actor); return; }
        var playback=actors.computeIfAbsent(actor,k->new Playback());
        playback.accept(id,row);
    }
    static boolean ready(LivingEntity e) {
        var p=actors.get(e);
        return p!=null && p.model()!=null;
    }
    static Vec3 position(LivingEntity e) {
        var p=actors.get(e);
        if (p==null || p.model()==null) return e.position();
        p.advance();
        return new Vec3(p.between("X"),p.between("Y"),p.between("Z"));
    }
    static boolean draw(LivingEntity actor,PoseStack pose,MultiBufferSource out,int light) {
        var p=actors.get(actor);
        if (p==null) return false;
        var model=p.model();
        if (model==null) return false;
        p.advance();
        p.draw(actor,model,pose,out,light);
        return true;
    }
    private static final class Playback {
        UUID photo;
        String rig;
        CompoundTag anchor,low,high;
        long start;
        float origin,t,alpha;
        Matrix4f[] joint;
        float[] values,previous;
        final org.joml.Quaternionf from=new org.joml.Quaternionf(),to=new org.joml.Quaternionf();
        void accept(UUID id,CompoundTag row) {
            long now=System.nanoTime();
            int tick=row.getInt("Moment");
            float at=tick;
            if (id.equals(photo) && row.getBoolean("Moving") && anchor.getBoolean("Moving") &&
                    row.getInt("Take")==anchor.getInt("Take") && row.getString(AvatarData.RIG).equals(rig)) {
                float predicted=origin+(now-start)*2e-8f;
                if (Math.abs(predicted-tick)<1.25f && tick>anchor.getInt("Moment"))
                    at=tick+(predicted-tick)*.65f;
            }
            start=now; origin=at; photo=id; rig=row.getString(AvatarData.RIG); anchor=row;
        }
        Model model() {
            var sheet=sheets.get(photo);
            return sheet==null?null:sheet.models.get(rig);
        }
        void advance() {
            t=origin;
            if (anchor.getBoolean("Moving")) t+=Math.min(7,(System.nanoTime()-start)*2e-8f);
            low=high=anchor;
            for (var entry:anchor.getList("Ahead",10)) {
                high=(CompoundTag)entry;
                if (high.getInt("T")>t) break;
                low=high;
            }
            float a=low.getInt("T"),b=high.getInt("T");
            t=Mth.clamp(t,a,Math.max(a,b));
            alpha=b>a?(t-a)/(b-a):0;
        }
        double between(String k) {
            return Mth.lerp((double)alpha,low.getDouble(k),high.getDouble(k));
        }
        float angle(String k) {
            return Mth.rotLerp(alpha,low.getFloat(k),high.getFloat(k));
        }
        void sample(AvatarData.Clip clip,float seconds,float mix) {
            if (clip==null || mix<=0) return;
            float time=clip.loop()?seconds%clip.duration():Math.min(seconds,clip.duration());
            for (var track:clip.tracks()) {
                float[] keys=track.keys();
                int left=0,right=keys.length/4-1;
                while (left<right) {
                    int m=(left+right+1)>>>1;
                    if (keys[m*4]<=time) left=m; else right=m-1;
                }
                int a=left*4,b=Math.min(keys.length-4,a+4);
                float f=a==b?0:Mth.clamp((time-keys[a])/(keys[b]-keys[a]),0f,1f);
                int base=track.bone()*9+track.channel()*3;
                for (int i=0;i<3;i++) {
                    float x=keys[a+i+1],y=keys[b+i+1];
                    float v=track.channel()==0?Mth.rotLerp(f,x,y):Mth.lerp(f,x,y);
                    values[base+i]=track.channel()==0?Mth.rotLerp(mix,values[base+i],v):Mth.lerp(mix,values[base+i],v);
                }
            }
        }
        void solve(Model m,float body) {
            var bones=m.rig.bones();
            if (joint==null || joint.length!=bones.length) {
                joint=new Matrix4f[bones.length];
                values=new float[bones.length*9]; previous=new float[values.length];
                for (int i=0;i<joint.length;i++) joint[i]=new Matrix4f();
            }
            Arrays.fill(values,0);
            for (int j=6;j<values.length;j+=9) values[j]=values[j+1]=values[j+2]=1;
            float ticks=t-low.getInt("T");
            float step=(low.getInt("StepAge")+ticks)/20f;
            float transition=low.contains("FromMove")?smooth(step/.18f):1;
            if (transition<1) {
                System.arraycopy(values,0,previous,0,values.length);
                sample(m.clips.get(low.getString("FromMove")),(low.getInt("FromAge")+ticks)/20f,1);
                float[] swap=values;values=previous;previous=swap;
            }
            sample(m.clips.get(low.getString("Move")),step,1);
            if (transition<1) for (int j=0;j<values.length;j+=9) {
                // Rotation is blended in quaternion space after the gesture layers.
                for (int k=3;k<9;k++) values[j+k]=Mth.lerp(transition,previous[j+k],values[j+k]);
            }
            var arm=m.clips.get(low.getString("ArmAction"));
            if (arm!=null) sample(arm,(float)between("SwingProgress")*arm.duration(),1);
            var extra=m.clips.get(low.getString(AvatarData.ACTION));
            if (extra!=null) {
                float elapsed=(low.getInt(AvatarData.AGE)+ticks)/20f;
                float blend=smooth(elapsed/.08f)*(extra.loop()?1:smooth((extra.duration()-elapsed)/.10f));
                sample(extra,elapsed,blend);
            }
            for (int i=0;i<bones.length;i++) {
                var bone=bones[i];
                var p=bone.pivot();var r=bone.rotation();
                int j=i*9;
                if (bone.kind()==AvatarData.HEAD) {
                    values[j]+=angle("Pitch");
                    values[j+1]+=Mth.clamp(Mth.wrapDegrees(angle("Yaw")-body),-85f,85f);
                }
                var matrix=joint[i];
                if (bone.parent()<0) matrix.identity(); else matrix.set(joint[bone.parent()]);
                to.rotationZYX(-(r[2]+values[j+2])*RAD,(r[1]+values[j+1])*RAD,-(r[0]+values[j])*RAD);
                if (transition<1 && extra==null && arm==null && bone.kind()!=AvatarData.HEAD) {
                    from.rotationZYX(-(r[2]+previous[j+2])*RAD,(r[1]+previous[j+1])*RAD,-(r[0]+previous[j])*RAD);
                    to.set(from.slerp(to,transition));
                }
                matrix.translate(p[0]+values[j+3],p[1]+values[j+4],p[2]+values[j+5]).rotate(to)
                    .scale(values[j+6],values[j+7],values[j+8]).translate(-p[0],-p[1],-p[2]);
            }
        }
        void draw(LivingEntity actor,Model m,PoseStack pose,MultiBufferSource out,int light) {
            float body=angle("Body");
            solve(m,body);
            var bones=m.rig.bones();
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-body));
            // Bedrock's right hand is the negative X side. Minecraft looks down +Z at yaw zero.
            pose.scale(m.rig.width()/16,m.rig.height()/16,m.rig.width()/16);
            pose.last().pose().scale(-1,1,1);
            pose.last().normal().scale(-1,1,1);
            var buffer=out.getBuffer(RenderType.entityCutoutNoCull(m.texture));
            var normal=new Matrix3f();
            for (int i=0;i<bones.length;i++) {
                var vertices=bones[i].vertices();
                if (vertices.length==0 || !joint[i].isFinite()) continue;
                pose.pushPose();
                pose.last().pose().mul(joint[i]);
                normal.set(joint[i]);
                pose.last().normal().mul(normal);
                for (int j=0;j<vertices.length;) {
                    float nx=vertices[j++],ny=vertices[j++],nz=vertices[j++];
                    for (int k=0;k<4;k++,j+=5) FilmVertices.draw(buffer,pose,vertices[j],vertices[j+1],vertices[j+2],
                            -1,vertices[j+3],vertices[j+4],light,nx,ny,nz);
                }
                pose.popPose();
            }
            for (int i=0;i<bones.length;i++) {
                int kind=bones[i].kind();
                if (kind!=AvatarData.RIGHT && kind!=AvatarData.LEFT) continue;
                boolean right=kind==AvatarData.RIGHT;
                var item=right?actor.getMainHandItem():actor.getOffhandItem();
                if (item.isEmpty()) continue;
                pose.pushPose();
                pose.last().pose().mul(joint[i]);
                pose.last().normal().mul(normal.set(joint[i]));
                var p=bones[i].pivot();
                pose.translate(p[0],p[1],p[2]);
                pose.last().pose().scale(-1,1,1);
                pose.last().normal().scale(-1,1,1);
                pose.scale(16,16,16);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                mc.getItemRenderer().renderStatic(item,right?ItemDisplayContext.THIRD_PERSON_RIGHT_HAND:ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                        light,OverlayTexture.NO_OVERLAY,pose,out,mc.level,0);
                pose.popPose();
            }
            pose.popPose();
        }
    }
    private static float smooth(float v) {
        float x=Mth.clamp(v,0f,1f);return x*x*(3-2*x);
    }
}

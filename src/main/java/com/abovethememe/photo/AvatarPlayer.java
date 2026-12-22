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
    static void appearance(net.minecraft.world.entity.Mob mob,int state) {
        boolean baby=(state&32)!=0;
        if (mob.isBaby()!=baby) mob.setBaby(baby);
        if (mob instanceof net.minecraft.world.entity.animal.Sheep sheep) {
            if (sheep.getColor().getId()!=(state&15)) sheep.setColor(net.minecraft.world.item.DyeColor.byId(state&15));
            boolean bare=(state&16)!=0;
            if (sheep.isSheared()!=bare) sheep.setSheared(bare);
        }
    }
    static void bind(UUID id,LivingEntity actor,CompoundTag row,RideDisplay.Link rides,ListTag ink) {
        RideDisplay.detach(actor);
        if (!row.contains("Moment") && !row.contains("LiveTick") && !row.contains(AvatarData.RIG)
                && !row.contains(PhotoAlchemy.AURA)) {
            actors.remove(actor);
            return;
        }
        var playback=actors.computeIfAbsent(actor,k->new Playback());
        playback.rides=rides;
        playback.ink=ink;
        playback.accept(id,row);
        playback.dress(actor);
    }
    static boolean ready(LivingEntity e) {
        var p=actors.get(e);
        return p!=null && p.model()!=null;
    }
    static boolean missing(LivingEntity entity) {
        var p=actors.get(entity);
        return p!=null && p.anchor.getBoolean("MissingSkin");
    }
    static com.abovethememe.capability.flat2d.IFlat2dCapability paper(LivingEntity actor) {
        var p=actors.get(actor);
        return p==null?null:p.paper;
    }
    static int origami(LivingEntity actor) {
        var p=actors.get(actor);
        return p==null?-1:p.fold>>>12;
    }
    static float time(LivingEntity e,float fallback) {
        var p=actors.get(e);
        return p==null?fallback:p.t;
    }
    static PhotoGesture.Pose gesture(net.minecraft.world.entity.Entity e) {
        var p=actors.get(e);
        return p==null?null:p.gesture;
    }
    static double eye(LivingEntity actor) {
        var p=actors.get(actor);
        return p==null || !p.low.contains("Eye") || !p.high.contains("Eye")?0:p.between("Eye");
    }
    static boolean approximate(LivingEntity actor) {
        var p=actors.get(actor);
        return p==null || p.anchor.getBoolean("PastAnimal") || p.anchor.getBoolean("Riding")
                || p.anchor.contains("GateView") || p.anchor.contains("FluidView");
    }
    static float partial(LivingEntity actor) {
        var p=actors.get(actor);
        return p==null?1:p.partial;
    }
    // Read the already sampled body, including any seat transform. Never attach a live effect.
    static void aura(LivingEntity actor,Vec3 offset,PhotoPlayback.Sprite draw) {
        var playback=actors.get(actor);
        if (playback==null) return;
        var sample=playback.low;
        long state=sample.getLong(PhotoAlchemy.AURA);
        if (state==0 || offset.lengthSqr()>48*48) return;
        double advance=playback.anchor.contains("Moment")?playback.frame-sample.getInt("T"):0;
        PhotoPlayback.aura(offset,actor.getBbWidth(),actor.getBbHeight(),PhotoRide.key(playback.anchor).hashCode(),
                (int)state,(state>>32)+advance,draw);
    }
    // The body, attachments, first-person camera and mesh all reuse this sample.
    static Vec3 position(LivingEntity actor,double frame,boolean preview) {
        var p=actors.get(actor);
        if (p==null) return actor.position();
        p.advance(frame);
        p.frame=p.anchor.getBoolean("Moving")?frame:p.anchor.getInt("Moment");
        p.apply(actor,preview);
        if (p.rides!=null) p.rides.position(actor,p.anchor.getBoolean("Moving")?frame:p.anchor.getInt("Moment"),p.low,p.high);
        PhotoPlayback.action(actor,p.anchor,p.frame);
        return actor.position();
    }
    static boolean draw(LivingEntity actor,PoseStack pose,MultiBufferSource out,int light) {
        var p=actors.get(actor);
        if (p==null) return false;
        var model=p.model();
        if (model==null) return false;
        p.draw(actor,model,pose,out,light);
        return true;
    }
    static Viewer.Mesh dissolve(LivingEntity actor) {
        if (actors.isEmpty()) return null;
        var p=actors.get(actor);
        if (p==null || p.ink==null || !p.anchor.contains("Moment")) return null;
        for (var raw:p.ink) {
            var row=(CompoundTag)raw;
            boolean rise="Rise".equals(row.getString("Cue"));
            if (!rise && !"Ash".equals(row.getString("Cue"))) continue;
            if (PhotoRide.take(p.anchor)!=row.getInt("Take") || !row.hasUUID("Actor") ||
                    !row.getUUID("Actor").equals(PhotoRide.key(p.anchor))) continue;
            double age=p.frame-row.getInt("T")+row.getInt("Age");
            if (age<0 || age>=row.getInt("Span")) continue;
            int span=rise?row.getInt("Span"):Math.min(56,row.getInt("Span"));
            return new Viewer.Mesh(rise,row.getLong("Pattern"),span*50L,(float)Math.min(1,age/span),(float)(age*.05));
        }
        return null;
    }
    private static final class Playback {
        ListTag ink;
        double frame;
        RideDisplay.Link rides;
        UUID photo;
        String rig;
        CompoundTag anchor,low,high,prior,following,liveFrom;
        long liveStart;
        float t,alpha,partial;
        int fold;
        final PhotoGesture.Pose gesture=new PhotoGesture.Pose();
        MobDisplay outfit;
        void dress(LivingEntity actor) {
            if (!(actor instanceof net.minecraft.world.entity.Mob mob) || !anchor.getBoolean("PastAnimal")) return;
            // Discrete changes belong to the last reached sample, including during reverse playback.
            appearance(mob,low.contains("Fur")?low.getByte("Fur"):PhotoMotion.animalState(anchor));
            if (outfit==null && !anchor.contains(PhotoMob.KEY)) return;
            if (outfit==null) outfit=new MobDisplay();
            outfit.sample(mob,photo,anchor,t);
        }
        com.abovethememe.capability.flat2d.IFlat2dCapability paper;
        Matrix4f[] joint;
        float[] values,previous;
        final org.joml.Quaternionf from=new org.joml.Quaternionf(),to=new org.joml.Quaternionf();
        void accept(UUID id,CompoundTag row) {
            // Visitors seen through the paper have no future samples. Interpolate the two
            // latest live observations, independently of the playback controls for the recording.
            liveFrom=null;
            if (row.contains("LiveTick") && id.equals(photo) && anchor.contains("LiveTick")) {
                long elapsed=row.getLong("LiveTick")-anchor.getLong("LiveTick");
                if (elapsed>0 && elapsed<=8 && distance(row,anchor)<4 &&
                        Math.abs(row.getDouble("Y")-anchor.getDouble("Y"))<4 &&
                        row.getString(AvatarData.RIG).equals(rig) &&
                        row.getInt("FluidView")==anchor.getInt("FluidView") && row.getInt("GateView")==anchor.getInt("GateView"))
                    liveFrom=anchor;
            }
            liveStart=System.nanoTime();
            photo=id;
            rig=row.contains("GateView") || row.contains("FluidView") || row.contains("Mob") || row.contains(PhotoFold.KEY) || !row.hasUUID("Skin")
                    ? "":row.getString(AvatarData.RIG);
            anchor=row;
            advance(row.getInt("Moment"));
            sampleGesture();
        }
        private void sampleGesture() {
            float elapsed=anchor.contains("LiveTick")?t:t-low.getInt("T");
            gesture.sample(low,elapsed);
        }
        Model model() {
            if (rig.isEmpty()) return null;
            var sheet=sheets.get(photo);
            return sheet==null?null:sheet.models.get(rig);
        }
        void advance(double frame) {
            low=high=anchor;
            prior=following=null;
            alpha=0;
            if (!anchor.contains("Moment")) {
                t=anchor.getInt("T");
                if (liveFrom!=null) {
                    low=liveFrom;
                    float duration=anchor.getLong("LiveTick")-liveFrom.getLong("LiveTick");
                    alpha=Math.min(1,(System.nanoTime()-liveStart)*2e-8f/duration);
                    if (alpha>=1) low=high;
                    else t=alpha*duration;
                }
                return;
            }
            t=(float)(anchor.getBoolean("Moving")?frame:anchor.getInt("Moment"));
            var ahead=anchor.getList("Ahead",10);
            if (anchor.contains("Behind")) prior=anchor.getCompound("Behind");
            if (t<anchor.getInt("T") && prior!=null) {
                low=prior;prior=null;
                if (!ahead.isEmpty()) following=ahead.getCompound(0);
                for (var raw:anchor.getList("Reverse",10)) {
                    var earlier=(CompoundTag)raw;
                    if (t>=low.getInt("T")) { prior=earlier; break; }
                    following=high;
                    high=low;
                    low=earlier;
                }
            } else {
                for (int i=0;i<ahead.size();i++) {
                    high=ahead.getCompound(i);
                    if (high.getInt("T")>t) {
                        if (i+1<ahead.size()) following=ahead.getCompound(i+1);
                        break;
                    }
                    prior=low;low=high;
                }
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
        static double distance(CompoundTag a,CompoundTag b) {
            return Math.hypot(a.getDouble("X")-b.getDouble("X"),a.getDouble("Z")-b.getDouble("Z"));
        }
        static float pace(CompoundTag a,CompoundTag b) {
            if (a==null || b==null || a==b) return 0;
            long span=a.contains("LiveTick")?b.getLong("LiveTick")-a.getLong("LiveTick"):b.getInt("T")-a.getInt("T");
            return (float)Math.min(1,distance(a,b)*4/Math.max(1,span));
        }
        float swing() {
            return PhotoPlayhead.swing(low.getFloat("SwingProgress"),high.getFloat("SwingProgress"),alpha);
        }
        void apply(LivingEntity actor,boolean preview) {
            sampleGesture();
            dress(actor);
            int bits=PhotoFold.read(low);
            if (fold!=bits) {
                fold=bits;
                paper=PhotoFold.display(bits);
            }
            actor.setPos(between("X"),between("Y"),between("Z"));
            actor.yHeadRotO=actor.yHeadRot=actor.yRotO=angle("Yaw");
            actor.setYRot(actor.yHeadRot);
            actor.yBodyRotO=actor.yBodyRot=angle("Body");
            actor.setXRot(actor.xRotO=angle("Pitch"));
            actor.oAttackAnim=actor.attackAnim=swing();
            if (actor instanceof com.abovethememe.client.slice.PhotoDouble past) {
                if (past.shaped()) past.animate((float)between("ViewTick"),angle("GateYaw"));
                if (low.contains("UseLeft")) past.useProgress(high.contains("UseLeft")?
                        Math.round((float)between("UseLeft")):low.getInt("UseLeft"));
            }
            if (actor instanceof com.abovethememe.entity.ImpostorEntity imp && anchor.contains("Shape"))
                imp.animatePhoto(angle("Tilt"),angle("Locked"),(float)between("Progress"));
            if (low.contains("Death")) actor.deathTime=Mth.clamp((int)between("Death"),0,20);
            float age=anchor.contains("LiveTick")?
                    (liveFrom==null || low==high?anchor:liveFrom).getLong("LiveTick")%100000+t:t;
            int whole=Mth.floor(age);
            partial=preview?1:age-whole;
            actor.tickCount=20000+whole;
            float stride=(float)between("Stride"),speed=(float)between("Pace");
            if (anchor.contains("Moment") || liveFrom!=null) {
                float moving=pace(low,high);
                float travel=Mth.lerp(alpha,Math.max(moving,pace(prior,low)),Math.max(moving,pace(high,following)));
                if (low.getBoolean("GroundGait") && high.getBoolean("GroundGait")) {
                    // A frozen stride can retain tiny, nonzero speeds for thousands of ticks.
                    // The corrected phase comes from the film. Set amplitude from the same motion.
                    if (travel>0 && (speed<travel*.5f || speed>travel*1.5f)) speed=travel;
                } else if ((stride==0 && speed==0) || (liveFrom!=null && speed<travel*.5f && anchor.getBoolean("Ground"))) {
                    speed=travel;
                    stride=.85f*age;
                }
            }
            // Vanilla evaluates position(partial) a second time. Cancel that offset so it
            // sees the sampled phase at every frame, including when the playhead is frozen.
            if (anchor.getBoolean("Riding")) speed=0;
            actor.walkAnimation.setSpeed(speed);
            actor.walkAnimation.update(stride+speed*(1-partial)-actor.walkAnimation.position(),1);
            actor.walkAnimation.setSpeed(speed);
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
            if (arm!=null) sample(arm,low.contains("ArmAge")?(low.getInt("ArmAge")+ticks)/20f:swing()*arm.duration(),1);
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

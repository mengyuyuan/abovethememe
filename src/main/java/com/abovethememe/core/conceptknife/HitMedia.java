package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.core.resonance.ActionMedia;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;

/** A separate recording for every sound and particle type in a synchronous
 * item hit. Nothing from the rest of the tick or the viewer's private packets. */
public final class HitMedia {
    private final Entity user,target;
    private final boolean flight;
    private final Vec3 site;
    private final CompoundTag silent,hidden;
    private final String hold;
    private final boolean learn;
    private final float yaw;
    private Entity emitter;
    private LinkedHashMap<Track,ArrayList<Batch>> tracks;

    HitMedia(LivingEntity user,LivingEntity target,ItemStack item,boolean learn) {
        this(user,target,item,learn,Part.SOUND,Part.PARTICLE,"");
    }

    HitMedia(LivingEntity user,LivingEntity target,ItemStack item,boolean learn,Part sound,Part particles,String hold) {
        this(user,target,item,learn,sound,particles,hold,null);
    }

    HitMedia(LivingEntity user,LivingEntity target,ItemStack item,boolean learn,Part sound,Part particles,String hold,Vec3 site) {
        this.site=site;
        flight=false;
        this.hold=hold;
        this.user=user;
        this.target=target;
        this.learn=learn;
        yaw=bearing(user,target);
        var data=ConceptRules.data(item);
        silent=data==null ? null : data.getCompound(sound.field);
        hidden=data==null ? null : data.getCompound(particles.field);
    }

    HitMedia(Entity shot,LivingEntity owner,CompoundTag data,String suffix,boolean learn) {
        site=null;
        flight=true;
        target=shot;
        user=owner!=null ? owner : shot;
        hold=suffix;
        this.learn=learn;
        var travel=shot.getDeltaMovement();
        yaw=travel.horizontalDistanceSqr()>1e-10 ? (float)Math.atan2(travel.z,travel.x) : bearing(user,target);
        silent=data.getCompound(Part.SHOT_SOUND.field);
        hidden=data.getCompound(Part.SHOT_PARTICLE.field);
    }

    public net.minecraft.world.level.Level level() { return user.level(); }

    public Entity swapEmitter(Entity next) {
        var old=emitter;
        emitter=next;
        return old;
    }

    private static float bearing(Entity user,Entity target) {
        var delta=target.position().subtract(user.position());
        return (float)(delta.horizontalDistanceSqr()>1e-10
                ? Math.atan2(delta.z,delta.x) : Math.toRadians(user.getYRot()+90));
    }

    // Entity sounds keep their exact owner. For a raw position use the victim
    // unless the effect was emitted directly at the wielder's feet or eyes.
    private boolean atUser(Vec3 point) {
        return !flight && (user!=target || site!=null) && (point.distanceToSqr(user.position())<1e-6 ||
                point.distanceToSqr(user.getEyePosition())<1e-6);
    }

    private static boolean audible(ResourceLocation id,SoundSource category) {
        if (category==null || category==SoundSource.MUSIC || category==SoundSource.RECORDS) return false;
        String path=id.getPath();
        return !path.contains("music") && !path.contains("record.") && !path.contains("note_block.")
                && !path.contains("jukebox") && !path.endsWith(".hurt") && !path.endsWith(".death")
                && !path.endsWith(".step") && !path.endsWith(".ambient");
    }

    public boolean sound(Entity actor,Vec3 point,SoundEvent sound,SoundSource category,float volume,float pitch) {
        if (actor==null) actor=emitter;
        if (point==null || actor!=null && actor!=target && (flight || actor!=user)) return false;
        var id=BuiltInRegistries.SOUND_EVENT.getKey(sound);
        if (id==null || !audible(id,category)) return false;
        String name=id.toString();
        if (ReleaseSamples.removed(silent,name,hold)) return true;
        if (learn && volume>0 && Float.isFinite(volume) && pitch>0 && Float.isFinite(pitch)) {
            boolean self=actor==null ? atUser(point) : actor==user && (user!=target || site!=null);
            var header=new CompoundTag();
            header.putString("channel",category.name());
            var batch=batch(Part.SOUND,name,self,header);
            batch.point(offset(self,point));
            batch.value(volume);
            batch.value(pitch);
        }
        return false;
    }

    private Vec3 offset(boolean self,Vec3 point) {
        return point.subtract(self ? user.position() : site!=null ? site : target.position()).yRot(yaw);
    }

    public void relay(ParticleOptions options,double x,double y,double z,double dx,double dy,double dz) {
        // Flight effects drawn in ClientLevel are observed on that client.
        // Relaying an empty server-side Level.addParticle would double every trail.
        if (flight || options==null || !Double.isFinite(x+y+z+dx+dy+dz)) return;
        try {
            var type=options.getType();
            if (BuiltInRegistries.PARTICLE_TYPE.getKey(type)==null) return;
            if (type!=options) {
                var params=ActionMedia.encode(type,options);
                if (params==null || ActionMedia.decode(type,params)==null) return;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return; // This call was originally local-only. No portable packet.
        }
        if (level() instanceof ServerLevel server) server.sendParticles(options,x,y,z,0,dx,dy,dz,1);
    }

    public boolean particles(ParticleOptions options,double x,double y,double z,int count,
                             double dx,double dy,double dz,double speed) {
        if (options==null || (!learn && (hidden==null || hidden.isEmpty()))) return false;
        try {
            var type=options.getType();
            var id=BuiltInRegistries.PARTICLE_TYPE.getKey(type);
            if (id==null) return false;
            String name=id.toString();
            if (ReleaseSamples.removed(hidden,name,hold)) return true;
            if (!learn || count<0 || !Double.isFinite(x+y+z+dx+dy+dz+speed)) return false;
            var header=new CompoundTag();
            if (type!=options) {
                var params=ActionMedia.encode(type,options);
                if (params==null || ActionMedia.decode(type,params)==null) return false;
                header.put("options",params);
            }
            Vec3 point=new Vec3(x,y,z);
            boolean self=atUser(point);
            var batch=batch(Part.PARTICLE,name,self,header);
            batch.point(offset(self,point));
            batch.frames.add(count);
            // Count zero uses directed velocity. Positive counts specify
            // axis-aligned Gaussian spread, which must not rotate.
            var vector=new Vec3(dx,dy,dz);
            batch.point(count==0 ? vector.yRot(yaw) : vector);
            batch.value(speed);
        } catch (RuntimeException | LinkageError unavailable) {
            // A third-party codec may not support portable serialization.
        }
        return false;
    }

    private record Track(Part part,String id) {}

    // Pack consecutive emissions with identical parameters. A cloud of many
    // directed particles stores its registry ID and colour only once.
    private record Batch(CompoundTag header,IntArrayList frames) {
        void value(double n) { frames.add(Float.floatToIntBits((float)n)); }
        void point(Vec3 p) { value(p.x); value(p.y); value(p.z); }
    }

    private Batch batch(Part part,String id,boolean self,CompoundTag header) {
        if (tracks==null) tracks=new LinkedHashMap<>();
        var list=tracks.computeIfAbsent(new Track(part,id),k->new ArrayList<>());
        header.putString("id",id);
        if (self) header.putBoolean("self",true);
        if (!list.isEmpty()) {
            var previous=list.get(list.size()-1);
            if (previous.header.equals(header)) return previous;
        }
        var batch=new Batch(header,new IntArrayList());
        list.add(batch);
        return batch;
    }

    void finish(CompoundTag sample) {
        if (tracks==null) return;
        tracks.forEach((track,batches)->{
            var rows=new ListTag();
            for (var batch:batches) {
                var row=batch.header;
                if (flight && track.part==Part.PARTICLE) row.putBoolean("above$broadcast",true);
                row.putIntArray("frames",batch.frames.toIntArray());
                rows.add(row);
            }
            if (!valid(track.part,rows)) return;
            var group=sample.getCompound(track.part.name);
            group.put(track.id,rows);
            sample.put(track.part.name,group);
            var budget=sample;
            if (flight) {
                budget=new CompoundTag();
                budget.put(track.part.name,group);
            }
            if (budget.sizeInBytes()>UseHistory.MAX_BYTES) group.remove(track.id);
        });
    }

    static String slot(ListTag rows) {
        return rows.isEmpty() ? "" : rows.getCompound(0).getString("id");
    }

    private static int stride(Part part) { return part==Part.SOUND ? 5 : 8; }
    private static float value(int[] data,int i) { return Float.intBitsToFloat(data[i]); }
    private static Vec3 point(int[] data,int i) {
        return new Vec3(value(data,i),value(data,i+1),value(data,i+2));
    }

    static String describe(Part part,ListTag rows) {
        if (part==Part.SHOT_PARTICLE && FlightTrails.timed(rows)) return FlightTrails.description(rows);
        String description=part.description;
        part=part.channel();
        long count=0;
        for (int i=0;i<rows.size();i++) {
            int[] frames=rows.getCompound(i).getIntArray("frames");
            for (int j=0;j+stride(part)<=frames.length;j+=stride(part))
                count+=part==Part.SOUND ? 1 : Math.max(1,frames[j+3]);
        }
        return slot(rows)+" · "+count+(part==Part.SOUND ? " 次。" : " 粒。")+description;
    }

    static boolean valid(Part part,ListTag rows) {
        if (rows.isEmpty() || rows.sizeInBytes()>UseHistory.MAX_BYTES) return false;
        String name=slot(rows);
        var id=ResourceLocation.tryParse(name);
        if (id==null || !name.equals(id.toString())) return false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (!name.equals(row.getString("id"))) return false;
            if (row.contains(FlightTrails.RHYTHM) && (part!=Part.PARTICLE || !FlightTrails.valid(rows))) return false;
            if (part==Part.SOUND) {
                try {
                    if (!audible(id,SoundSource.valueOf(row.getString("channel")))) return false;
                } catch (IllegalArgumentException invalid) { return false; }
            } else if (row.contains("options") && !row.contains("options",Tag.TAG_COMPOUND)) return false;
            var data=row.getIntArray("frames");
            if (data.length==0 || data.length%stride(part)!=0) return false;
            for (int j=0;j<data.length;j+=stride(part)) {
                if (!Double.isFinite(point(data,j).lengthSqr())) return false;
                if (part==Part.SOUND) {
                    float volume=value(data,j+3),pitch=value(data,j+4);
                    if (!Float.isFinite(volume) || !Float.isFinite(pitch) || volume<=0 || pitch<=0) return false;
                } else if (data[j+3]<0 || !Double.isFinite(point(data,j+4).lengthSqr())
                        || !Float.isFinite(value(data,j+7))) return false;
            }
        }
        return true;
    }

    static boolean apply(Part part,ListTag rows,LivingEntity user,LivingEntity target,Vec3 site,boolean directed) {
        if (part==Part.PARTICLE && FlightTrails.timed(rows)) return FlightTrails.emit(user,target,rows);
        var level=(ServerLevel)user.level();
        var id=ResourceLocation.tryParse(slot(rows));
        float rotation=-bearing(user,target);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            var sound=part==Part.SOUND ? BuiltInRegistries.SOUND_EVENT.get(id) : null;
            var type=part==Part.PARTICLE ? BuiltInRegistries.PARTICLE_TYPE.get(id) : null;
            if (sound==null && type==null) return false;
            var options=new ParticleOptions[rows.size()];
            if (type!=null) for (int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                options[i]=ActionMedia.decode(type,row.contains("options") ? row.getCompound("options") : null);
                if (options[i]==null) return false;
            }
            for (int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                var origin=directed ? target.position() : row.getBoolean("self") ? user.position() : site!=null ? site : target.position();
                var frames=row.getIntArray("frames");
                for (int j=0;j<frames.length;j+=stride(part)) {
                    var pos=origin.add(point(frames,j).yRot(rotation));
                    if (sound!=null) {
                        level.playSound(null,pos.x,pos.y,pos.z,sound,SoundSource.valueOf(row.getString("channel")),
                                value(frames,j+3),value(frames,j+4));
                    } else {
                        int count=frames[j+3];
                        Vec3 vector=point(frames,j+4);
                        if (count==0) vector=vector.yRot(rotation);
                        level.sendParticles(options[i],pos.x,pos.y,pos.z,count,vector.x,vector.y,vector.z,value(frames,j+7));
                    }
                }
            }
            return true;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }
}

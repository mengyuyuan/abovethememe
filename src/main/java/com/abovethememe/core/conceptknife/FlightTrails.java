package com.abovethememe.core.conceptknife;

import com.abovethememe.network.FlightRhythmPacket.Trail;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/** A detached visual carries one template and the number of emissions at each
 * observed tick. It never creates a real projectile or executes donor logic. */
public final class FlightTrails {
    private FlightTrails() {}
    static final String RHYTHM="above$trail";
    static final String LOCAL="above$localTrail", HEIGHT="above$trailHeight";
    static final int MAX_TICKS=1200;
    private static final float QUARTER=(float)(Math.PI*.5);

    static boolean timed(ListTag rows) {
        return rows.size()==1 && rows.getCompound(0).contains(RHYTHM,Tag.TAG_BYTE_ARRAY);
    }

    static String description(ListTag rows) {
        var counts=rows.getCompound(0).getByteArray(RHYTHM);
        int total=0,pulses=0;
        for (byte count:counts) if (count!=0) {
            total+=Byte.toUnsignedInt(count);
            pulses++;
        }
        return HitMedia.slot(rows)+" · "+counts.length+" 刻内喷发 "+pulses+" 次，共 "+total+
                " 粒。按实测间隔重放，跟随新目标。";
    }

    // Timestamps are accepted only after the server has seen the shot live
    // for at least this long. Validate the saved form again when loading a sheet.
    static boolean valid(ListTag rows) {
        if (!timed(rows)) return false;
        var row=rows.getCompound(0);
        var frames=row.getIntArray("frames");
        var counts=row.getByteArray(RHYTHM);
        float height=row.getFloat(HEIGHT);
        if (!Float.isFinite(height) || Math.abs(height)>4) return false;
        if (!row.getBoolean(LOCAL) || row.contains("options") || counts.length<2 || counts.length>MAX_TICKS
                || counts[0]==0 || counts[counts.length-1]==0 || frames.length!=Byte.toUnsignedInt(counts[0])*8)
            return false;
        for (byte count:counts) if (Byte.toUnsignedInt(count)>128) return false;
        for (int i=0;i<frames.length;i+=8) {
            if (frames[i+3]!=0 || Float.intBitsToFloat(frames[i+7])!=1f) return false;
            for (int j=0;j<7;j++) {
                float value=Float.intBitsToFloat(frames[i+j]);
                if (!Float.isFinite(value) || Math.abs(value)>(j<3 ? 32 : 16)) return false;
            }
        }
        return true;
    }

    static Trail playback(LivingEntity user,LivingEntity target,ListTag rows) {
        return playback(user,target,rows,null);
    }

    static Trail playback(LivingEntity user,LivingEntity target,ListTag rows,Vec3 site) {
        if (!valid(rows) || user.level()!=target.level()) return null;
        var id=ResourceLocation.tryParse(HitMedia.slot(rows));
        if (id==null || !(BuiltInRegistries.PARTICLE_TYPE.get(id) instanceof SimpleParticleType)) return null;
        var row=rows.getCompound(0);
        var input=row.getIntArray("frames");
        var frames=new float[input.length/8*6];
        for (int i=0,j=0;i<input.length;i+=8,j+=6) for (int k=0;k<6;k++)
            frames[j+k]=Float.intBitsToFloat(input[i+(k<3 ? k : k+1)]);
        if (site==null) for (int i=1;i<frames.length;i+=6) frames[i]+=row.getFloat(HEIGHT);
        return new Trail(user.getId(),user.getUUID(),target.getId(),target.getUUID(),id,frames,row.getByteArray(RHYTHM),site);
    }

    static boolean emitAt(LivingEntity user,LivingEntity target,ListTag rows,Vec3 site) {
        if (site==null || !(user.level() instanceof net.minecraft.server.level.ServerLevel level)) return false;
        var packet=playback(user,target,rows,site);
        if (packet==null) return false;
        var chunk=new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.containing(site));
        for (var viewer:level.getChunkSource().chunkMap.getPlayers(chunk,false))
            ModNetwork.sendToPlayer(viewer,packet);
        return true;
    }

    static boolean emit(LivingEntity user,LivingEntity target,ListTag rows) {
        var packet=playback(user,target,rows);
        if (packet==null) return false;
        ModNetwork.sendToTracking(target,packet);
        return true;
    }

    // Client thread only. Key by world; a run never retains an entity or level.
    private static final Map<Level,ArrayList<Run>> ACTIVE=new WeakHashMap<>();

    public static void receive(Level level,Trail packet) {
        if (!(BuiltInRegistries.PARTICLE_TYPE.get(packet.particle()) instanceof SimpleParticleType type)) return;
        ACTIVE.computeIfAbsent(level,k->new ArrayList<>()).add(new Run(packet,type));
    }

    public static void tick(Level level) {
        var runs=ACTIVE.get(level);
        if (runs==null) return;
        runs.removeIf(run->!run.next(level));
        if (runs.isEmpty()) ACTIVE.remove(level);
    }

    private static final class Run {
        final Trail packet;
        final SimpleParticleType type;
        final byte[] counts;
        final Vec3[] origins,velocity;
        final boolean spray;
        int age,cursor;

        Run(Trail packet,SimpleParticleType type) {
            this.packet=packet;
            this.type=type;
            counts=packet.counts();
            var frames=packet.frames();
            origins=new Vec3[frames.length/6];
            velocity=new Vec3[origins.length];
            for (int i=0,j=0;i<origins.length;i++,j+=6) {
                origins[i]=new Vec3(frames[j],frames[j+1],frames[j+2]);
                velocity[i]=new Vec3(frames[j+3],frames[j+4],frames[j+5]).yRot(-QUARTER);
            }
            spray=independentSpread();
        }

        // Repeating exactly the same rays leaves stripes in a continuous jet.
        // Re-pair measured lateral components only in a dense, forward spray.
        // Keep distinct origins, fans, rings and correlated patterns intact.
        boolean independentSpread() {
            int n=velocity.length;
            if (n<32) return false;
            double xx=0,yy=0,xy=0,xxxx=0,yyyy=0,xxyy=0,x=0,y=0;
            for (int i=0;i<n;i++) {
                var v=velocity[i];
                if (v.z<=0 || origins[i].distanceToSqr(origins[0])>1e-6) return false;
                double a=v.x*v.x,b=v.y*v.y;
                xx+=a; yy+=b; xy+=v.x*v.y;
                xxxx+=a*a; yyyy+=b*b; xxyy+=a*b;
                x+=v.x; y+=v.y;
            }
            if (xx<1e-6 || yy<1e-6 || x*x>.20*n*xx || y*y>.20*n*yy || xy*xy>.16*xx*yy) return false;
            double coupled=xxyy-xx*yy/n;
            return coupled*coupled<.25*(xxxx-xx*xx/n)*(yyyy-yy*yy/n);
        }

        boolean next(Level level) {
            var origin=packet.anchor();
            float yaw=0,pitch=0;
            if (origin==null) {
                var target=level.getEntity(packet.targetId());
                if (!(target instanceof LivingEntity actor) || !target.isAlive()
                        || !target.getUUID().equals(packet.targetUUID())) return false;
                var user=level.getEntity(packet.userId());
                yaw=(float)Math.toRadians(actor.getYHeadRot()+90);
                pitch=(float)Math.toRadians(actor.getXRot());
                if (user!=null && user!=actor && user.getUUID().equals(packet.userUUID())) {
                    var aim=actor.getEyePosition().subtract(user.getEyePosition());
                    if (aim.horizontalDistanceSqr()>1e-10) yaw=(float)Math.atan2(aim.z,aim.x);
                    pitch=(float)Math.atan2(-aim.y,aim.horizontalDistance());
                }
                origin=actor.position();
            }
            int count=Byte.toUnsignedInt(counts[age++]);
            if (count==0) return age<counts.length;
            int shift=spray ? (int)((age-1)*.61803398875*velocity.length)%velocity.length : 0;
            for (int j=0;j<count;j++) {
                int i=cursor++%origins.length;
                var point=origin.add(origins[i].yRot(-yaw));
                var sample=velocity[i];
                if (shift!=0) sample=new Vec3(sample.x,velocity[(i+shift)%velocity.length].y,sample.z);
                var v=sample.xRot(-pitch).yRot(QUARTER-yaw);
                level.addAlwaysVisibleParticle(type,point.x,point.y,point.z,v.x,v.y,v.z);
            }
            return age<counts.length;
        }
    }

    static Vec3 normalize(Vec3 velocity,float yaw,float pitch) {
        return velocity.yRot(yaw-QUARTER).xRot(pitch).yRot(QUARTER);
    }
}

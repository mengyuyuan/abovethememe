package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.FlightVisualPacket;
import com.abovethememe.network.FlightRhythmPacket;
import java.util.Arrays;
import com.abovethememe.network.ModNetwork;
import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Local trails have no server emissions. Only the launcher's client may contribute
 * one visual template per type and its rhythm within a verified launch. */
public final class FlightVisuals {
    private FlightVisuals() {}
    private static final UUID MASK=new UUID(0,0);

    // Server thread. Neither the sheet, the tool key nor the effect channel comes from the client.
    // Entity.equals compares numeric IDs, which are reused on re-tracking and reconnect.
    private static final Map<ServerPlayer,LinkedHashMap<UUID,Ticket>> REQUESTS=new MapMaker().weakKeys().makeMap();
    private static final Map<Entity,Ticket> ACTIVE=new MapMaker().weakKeys().makeMap();
    private static final class Ticket {
        final UUID token=UUID.randomUUID();
        final WeakReference<Entity> shot;
        final WeakReference<ServerPlayer> owner;
        final Map<ResourceLocation,Pattern> samples=new HashMap<>();
        final String key;
        final net.minecraft.resources.ResourceKey<Level> dimension;
        int ticks,lastAdvance;
        boolean ended,invalid;
        float height,pitch;
        Ticket(Entity entity,ServerPlayer player,CompoundTag data) {
            dimension=entity.level().dimension();
            if (entity instanceof net.minecraft.world.entity.projectile.Projectile
                    && entity.distanceToSqr(player)<25 && Math.abs(entity.getY()-player.getY())<=4)
                height=(float)(entity.getY()-player.getY());
            shot=new WeakReference<>(entity);
            owner=new WeakReference<>(player);
            key=data.getString("profile")+"/"+Part.PARTICLE.name+data.getString("suffix");
        }
    }

    private static final class Pattern {
        final ListTag rows;
        byte[] counts;
        Pattern(ListTag rows) { this.rows=rows; }
    }

    static void advanced(Entity shot,CompoundTag data) {
        var ticket=ACTIVE.get(shot);
        if (ticket==null || ticket.invalid || ticket.ended) return;
        var owner=ticket.owner.get();
        if (owner==null || !FlightImpact.learn(shot,data,owner) || owner.level()!=shot.level()) {
            ticket.invalid=true;
            return;
        }
        if (++ticket.ticks==1 && ShotOwner.effect(shot)) {
            // Some casters create the visual at a placeholder position. Measure
            // its real attachment height only after the first update.
            double height=shot.getY()-owner.getY();
            if (Math.abs(height)<=4 && shot.distanceToSqr(owner)<25) ticket.height=(float)height;
            ticket.pitch=(float)Math.toRadians(shot.getXRot());
        }
        ticket.lastAdvance=owner.serverLevel().getServer().getTickCount();
        ticket.ended=shot.isRemoved();
    }

    private static Set<ResourceLocation> hidden(CompoundTag data) {
        var cuts=data.getCompound(Part.SHOT_PARTICLE.field);
        if (cuts.isEmpty()) return Set.of();
        var hidden=new HashSet<ResourceLocation>();
        for (var slot:cuts.getAllKeys()) {
            var id=ResourceLocation.tryParse(ReleaseSamples.id(slot));
            if (id!=null && cuts.hasUUID(slot)) hidden.add(id);
        }
        return hidden;
    }

    static FlightVisualPacket request(ServerPlayer player,Entity shot) {
        var data=FlightImpact.data(shot);
        if (data==null || shot.isRemoved() || player.level()!=shot.level()) return null;
        var hidden=hidden(data);
        var token=MASK;
        if (FlightImpact.learn(shot,data,player) && !hidden.containsAll(FlightParticleTypes.referenced(shot))) {
            var requests=REQUESTS.computeIfAbsent(player,k->new LinkedHashMap<>());
            var ticket=ACTIVE.computeIfAbsent(shot,k->new Ticket(shot,player,data));
            if (ticket.owner.get()==player && !ticket.invalid && !ticket.ended) {
                token=ticket.token;
                requests.put(token,ticket);
            }
            if (requests.size()>512) requests.remove(requests.keySet().iterator().next());
        }
        if (MASK.equals(token) && hidden.isEmpty()) return null;
        return new FlightVisualPacket(shot.getId(),shot.getUUID(),token,hidden);
    }

    static void tracking(ServerPlayer viewer,Entity shot) {
        if (shot instanceof LivingEntity || FlightImpact.data(shot)==null) return;
        var packet=request(viewer,shot);
        if (packet!=null) ModNetwork.sendToPlayer(viewer,packet);
    }

    static void attached(Entity shot) {
        var hidden=hidden(FlightImpact.data(shot));
        if (!hidden.isEmpty())
            ModNetwork.sendToTracking(shot,new FlightVisualPacket(shot.getId(),shot.getUUID(),MASK,hidden));
        if (FlightImpact.owner(shot) instanceof ServerPlayer player) {
            var packet=request(player,shot);
            if (packet!=null && !MASK.equals(packet.token())) ModNetwork.sendToPlayer(player,packet);
        }
    }

    public static void sample(ServerPlayer player,FlightVisualPacket.Sample sample) {
        var requests=REQUESTS.get(player);
        if (requests==null) return;
        var ticket=requests.get(sample.token());
        if (ticket==null || ticket.invalid || ticket.ended || ticket.samples.containsKey(sample.particle())) return;
        var shot=ticket.shot.get();
        if (shot==null || shot.isRemoved() || player.serverLevel()!=shot.level()
                || player.serverLevel().getEntity(shot.getId())!=shot) {
            requests.remove(sample.token());
            return;
        }
        var data=FlightImpact.data(shot);
        var id=sample.particle();
        if (data==null || !FlightImpact.learn(shot,data,player) || hidden(data).contains(id)
                || !FlightParticleTypes.referenced(shot).contains(id)
                || !(BuiltInRegistries.PARTICLE_TYPE.get(id) instanceof SimpleParticleType)) return;

        var input=sample.frames();
        var frames=new int[input.length/6*8];
        for (int i=0,j=0;i<input.length;i+=6,j+=8) {
            for (int k=0;k<6;k++) {
                if (Math.abs(input[i+k])>(k<3 ? 32 : 16)) return;
                frames[j+(k<3 ? k : k+1)]=Float.floatToIntBits(input[i+k]);
            }
            // Count zero means directed emission with the recorded velocity.
            frames[j+7]=Float.floatToIntBits(1f);
        }
        var row=new CompoundTag();
        row.putString("id",id.toString());
        row.putIntArray("frames",frames);
        var rows=new ListTag();
        rows.add(row);
        if (!HitMedia.valid(Part.PARTICLE,rows)) return;
        row.putBoolean(FlightTrails.LOCAL,true);
        ticket.samples.put(id,new Pattern(rows));
        ObservedItemUse.get(player.serverLevel()).hits.trail(ticket.key,id.toString(),rows);
    }

    public static void rhythm(ServerPlayer player,FlightRhythmPacket report) {
        var requests=REQUESTS.get(player);
        if (requests==null) return;
        var ticket=requests.get(report.token());
        if (ticket==null || ticket.invalid || ticket.owner.get()!=player || ticket.dimension!=player.level().dimension()) return;
        var pattern=ticket.samples.get(report.particle());
        if (pattern==null) return;
        var shot=ticket.shot.get();
        if (ticket.ended || shot==null || shot.isRemoved()) {
            // Removal may be external to the entity tick. Complete a previously
            // verified template only within the observed lifetime, never start one here.
            if (ticket.ticks==0 || player.serverLevel().getServer().getTickCount()-ticket.lastAdvance>100
                    || shot!=null && shot.level()!=player.level()) return;
        } else if (player.serverLevel().getEntity(shot.getId())!=shot
                || FlightImpact.data(shot)==null || !FlightImpact.learn(shot,FlightImpact.data(shot),player)) return;
        var counts=report.counts();
        if (counts.length>ticket.ticks || pattern.counts!=null &&
                (counts.length<=pattern.counts.length || !Arrays.equals(counts,0,pattern.counts.length,
                        pattern.counts,0,pattern.counts.length))) return;
        var rows=pattern.rows.copy();
        var row=rows.getCompound(0);
        row.putByteArray(FlightTrails.RHYTHM,counts);
        row.putFloat(FlightTrails.HEIGHT,ticket.height);
        if (ticket.pitch!=0) {
            var raw=row.getIntArray("frames");
            for (int i=0;i<raw.length;i+=8) {
                var v=FlightTrails.normalize(new Vec3(Float.intBitsToFloat(raw[i+4]),
                        Float.intBitsToFloat(raw[i+5]),Float.intBitsToFloat(raw[i+6])),0,ticket.pitch);
                raw[i+4]=Float.floatToIntBits((float)v.x);
                raw[i+5]=Float.floatToIntBits((float)v.y);
                raw[i+6]=Float.floatToIntBits((float)v.z);
            }
            row.putIntArray("frames",raw);
        }
        if (!FlightTrails.valid(rows)) return;
        pattern.counts=counts;
        ObservedItemUse.get(player.serverLevel()).hits.trail(ticket.key,report.particle().toString(),rows);
    }

    // Client thread. Spawn packets and mod packets may arrive in either order.
    private static final Map<Entity,View> VIEWS=new MapMaker().weakKeys().makeMap();
    private static final Map<Level,LinkedHashMap<UUID,FlightVisualPacket>> PENDING=new WeakHashMap<>();
    private static View active;
    private static final class Cadence {
        final int first;
        int length=1,reported=1;
        final byte[] counts=new byte[FlightTrails.MAX_TICKS];

        Cadence(int tick,int count) {
            first=tick;
            counts[0]=(byte)count;
        }
        void add(int tick) {
            int index=tick-first;
            if (index>=counts.length) return;
            if (Byte.toUnsignedInt(counts[index])<128) counts[index]++;
            length=index+1;
        }
        void send(UUID token,ResourceLocation id,boolean finish) {
            if (length<=reported || !finish && (length&(length-1))!=0 && length!=counts.length) return;
            ModNetwork.sendToServer(new FlightRhythmPacket(token,id,Arrays.copyOf(counts,length)));
            reported=length;
        }
    }

    private static final class View {
        final FlightVisualPacket packet;
        final Map<ResourceLocation,Cadence> sent=new HashMap<>();
        int age;
        final Map<ResourceLocation,FloatArrayList> batches=new HashMap<>();
        Vec3 origin;
        float yaw;
        View(FlightVisualPacket packet) { this.packet=packet; }

        void start(Entity entity) {
            age++;
            origin=entity.position();
            var v=entity.getDeltaMovement();
            yaw=(float)(v.horizontalDistanceSqr()>1e-10 ? Math.atan2(v.z,v.x) : Math.toRadians(entity.getYRot()+90));
        }

        void flush(boolean finish) {
            batches.forEach((id,frames)->{
                sent.put(id,new Cadence(age,frames.size()/6));
                ModNetwork.sendToServer(new FlightVisualPacket.Sample(packet.token(),id,frames.toFloatArray()));
            });
            batches.clear();
            // An arrow can remain embedded for minutes after its last particle.
            // Flush that trailing partial batch even if no removal packet arrives.
            sent.forEach((id,cadence)->cadence.send(packet.token(),id,
                    finish || age-cadence.first>=cadence.length+2));
        }
    }

    public static void removing(Level level,int entityId) {
        var entity=level.getEntity(entityId);
        if (entity!=null) {
            var view=VIEWS.remove(entity);
            if (view!=null) view.flush(true);
        }
    }

    public static void receive(Level level,FlightVisualPacket packet) {
        var entity=level.getEntity(packet.entityId());
        if (entity==null) {
            var pending=PENDING.computeIfAbsent(level,k->new LinkedHashMap<>());
            pending.put(packet.entityUUID(),packet);
            if (pending.size()>512) pending.remove(pending.keySet().iterator().next());
        } else if (entity.getUUID().equals(packet.entityUUID())) {
            var old=VIEWS.get(entity);
            if (old==null || !old.packet.equals(packet)) VIEWS.put(entity,new View(packet));
        }
    }

    public static void tick(Entity entity,Runnable tick) {
        var view=VIEWS.get(entity);
        if (view==null && !PENDING.isEmpty()) {
            var pending=PENDING.get(entity.level());
            if (pending!=null) {
                var packet=pending.remove(entity.getUUID());
                if (pending.isEmpty()) PENDING.remove(entity.level());
                if (packet!=null && entity.getId()==packet.entityId()) {
                    view=new View(packet);
                    VIEWS.put(entity,view);
                }
            }
        }
        var parent=active;
        if (view==null && parent==null) {
            tick.run();
            return;
        }
        active=view;
        try {
            if (view!=null) view.start(entity);
            tick.run();
            if (view!=null) view.flush(entity.isRemoved());
        } finally {
            active=parent;
        }
    }

    public static boolean particle(ParticleOptions options,double x,double y,double z,double dx,double dy,double dz) {
        var view=active;
        if (view==null || options==null) return false;
        var id=BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
        if (id==null) return false;
        if (view.packet.hidden().contains(id)) return true;
        if (MASK.equals(view.packet.token()) || !(options instanceof SimpleParticleType)) return false;
        var rhythm=view.sent.get(id);
        if (rhythm!=null) {
            rhythm.add(view.age);
            return false;
        }
        var offset=new Vec3(x,y,z).subtract(view.origin).yRot(view.yaw);
        var velocity=new Vec3(dx,dy,dz).yRot(view.yaw);
        if (!(offset.lengthSqr()<=32*32 && velocity.lengthSqr()<=16*16)) return false;
        var frames=view.batches.computeIfAbsent(id,k->new FloatArrayList());
        if (frames.size()<128*6) {
            frames.add((float)offset.x);
            frames.add((float)offset.y);
            frames.add((float)offset.z);
            frames.add((float)velocity.x);
            frames.add((float)velocity.y);
            frames.add((float)velocity.z);
        }
        return false;
    }
}

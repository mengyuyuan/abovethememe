package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.FlightVisualPacket;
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
 * one visual batch per referenced simple particle, within a live launch. */
public final class FlightVisuals {
    private FlightVisuals() {}
    private static final UUID MASK=new UUID(0,0);

    // Server thread. Neither the sheet, the tool key nor the effect channel comes from the client.
    // Entity.equals compares numeric IDs, which are reused on re-tracking and reconnect.
    private static final Map<ServerPlayer,LinkedHashMap<UUID,Ticket>> REQUESTS=new MapMaker().weakKeys().makeMap();
    private static final Map<Entity,UUID> TOKENS=new MapMaker().weakKeys().makeMap();
    private record Ticket(WeakReference<Entity> shot,Set<ResourceLocation> seen) {}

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
            token=TOKENS.computeIfAbsent(shot,k->UUID.randomUUID());
            requests.computeIfAbsent(token,k->new Ticket(new WeakReference<>(shot),new HashSet<>()));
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
        if (ticket==null || ticket.seen.contains(sample.particle())) return;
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
        ticket.seen.add(id);
        String key=data.getString("profile")+"/"+Part.PARTICLE.name+data.getString("suffix");
        ObservedItemUse.get(player.serverLevel()).hits.trail(key,id.toString(),rows);
    }

    // Client thread. Spawn packets and mod packets may arrive in either order.
    private static final Map<Entity,View> VIEWS=new MapMaker().weakKeys().makeMap();
    private static final Map<Level,LinkedHashMap<UUID,FlightVisualPacket>> PENDING=new WeakHashMap<>();
    private static View active;
    private static final class View {
        final FlightVisualPacket packet;
        final Set<ResourceLocation> sent=new HashSet<>();
        final Map<ResourceLocation,FloatArrayList> batches=new HashMap<>();
        Vec3 origin;
        float yaw;
        View(FlightVisualPacket packet) { this.packet=packet; }

        void start(Entity entity) {
            origin=entity.position();
            var v=entity.getDeltaMovement();
            yaw=(float)(v.horizontalDistanceSqr()>1e-10 ? Math.atan2(v.z,v.x) : Math.toRadians(entity.getYRot()+90));
        }

        void flush() {
            if (batches.isEmpty()) return;
            batches.forEach((id,frames)->{
                sent.add(id);
                ModNetwork.sendToServer(new FlightVisualPacket.Sample(packet.token(),id,frames.toFloatArray()));
            });
            batches.clear();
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
            if (view!=null) view.flush();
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
        if (MASK.equals(view.packet.token()) || !(options instanceof SimpleParticleType)
                || view.sent.contains(id)) return false;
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

package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Only observe loaded objects. Object motion never acquires a chunk ticket or extends a photo's footprint. */
final class PropHistory {
    private static final class Watch {
        PhotoProps.Page page;
        boolean grounded;
        Vec3 hit;
        final UUID id;
        final int kind;
        final String item;
        int tint;
        net.minecraft.world.level.block.state.BlockState block;
        List<PhotoRide.Seat> seats;
        final PhotoDayun.Track dayun;
        float yaw,pitch;
        int age;
        Watch(Entity e) {
            id=e.getUUID();
            Item icon=Items.AIR;
            if (e instanceof ItemEntity) kind=PhotoProps.DROP;
            else if (e instanceof AreaEffectCloud) kind=PhotoProps.MIST;
            else if (e instanceof FallingBlockEntity fall) {
                kind=PhotoProps.FALL;
                block=fall.getBlockState();
            }
            else if (e instanceof PrimedTnt) kind=PhotoProps.FUSE;
            else if (e instanceof ExperienceOrb) kind=PhotoProps.XP;
            else if (e instanceof ThrownTrident) { kind=PhotoProps.TRIDENT; icon=Items.TRIDENT; }
            else if (e instanceof SpectralArrow) { kind=PhotoProps.SPECTRAL; icon=Items.SPECTRAL_ARROW; }
            else if (e instanceof AbstractArrow) { kind=PhotoProps.ARROW; icon=Items.ARROW; }
            else if (e instanceof com.abovethememe.entity.DayunTruckEntity) kind=PhotoDayun.TRUCK;
            else if (e instanceof com.abovethememe.entity.DayunFlatEntity) kind=PhotoDayun.FLAT;
            else if (PhotoRide.kind(e)!=0) kind=PhotoRide.kind(e);
            else {
                kind=PhotoProps.THROWN;
                if (e instanceof ItemSupplier thrown && !thrown.getItem().isEmpty()) icon=thrown.getItem().getItem();
                else if (e instanceof AbstractHurtingProjectile) icon=Items.FIRE_CHARGE;
                else icon=Items.SNOWBALL;
            }
            dayun=kind==PhotoDayun.TRUCK || kind==PhotoDayun.FLAT?new PhotoDayun.Track():null;
            item=icon==Items.AIR?"":BuiltInRegistries.ITEM.getKey(icon).toString();
            tint=PhotoAlchemy.color(e);
            grounded=e.onGround();
        }
    }
    private final Map<Integer,Watch> watches=new HashMap<>();
    private final Map<Long,Deque<PhotoProps.Page>> columns=new HashMap<>();
    private final List<PhotoProps.Page> opened=new ArrayList<>();
    final Set<UUID> changedSeats=new HashSet<>();
    private boolean ready;
    void crash(com.abovethememe.entity.DayunTruckEntity truck,Entity victim) {
        var watch=watches.computeIfAbsent(truck.getId(),key->new Watch(truck));
        if (watch.dayun!=null && truck.getUUID().equals(watch.id)) watch.dayun.crash(truck,victim);
    }
    static boolean eligible(Entity e) {
        return e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile || PhotoAlchemy.supported(e);
    }
    static boolean movingBlock(Entity e) {
        // Custom entity types keep their existing full-model recording. A modded block
        // carried by the vanilla falling entity still uses the exact block state.
        return e.getType()==EntityType.FALLING_BLOCK || e.getType()==EntityType.TNT;
    }
    void join(Entity e,boolean fresh) {
        if (fresh && e instanceof ItemEntity drop) PhotoBlade.dropped(drop);
        if (movingBlock(e)) {
            watches.computeIfAbsent(e.getId(),k->new Watch(e));
            if (fresh && !e.isInvisible()) PhotoCues.object(e,e instanceof PrimedTnt?"Prime":"Fall",e.position());
            return;
        }
        if (PhotoRide.kind(e)!=0 || e instanceof com.abovethememe.entity.DayunTruckEntity
                || e instanceof com.abovethememe.entity.DayunFlatEntity) {
            watches.computeIfAbsent(e.getId(),k->new Watch(e));
            return;
        }
        if (!eligible(e)) return;
        watches.computeIfAbsent(e.getId(),k->new Watch(e));
        if (e instanceof AreaEffectCloud) return;
        if (fresh && !e.isInvisible()) PhotoCues.object(e,e instanceof Projectile?"Launch":
                e instanceof ExperienceOrb?"Experience":"Drop",e.position());
    }
    void impact(Projectile e,Vec3 pos) {
        var w=watches.computeIfAbsent(e.getId(),k->new Watch(e));
        w.hit=pos;
        if (e instanceof ThrownPotion) w.tint=PhotoAlchemy.color(e);
        w.yaw=e.getYRot(); w.pitch=e.getXRot(); w.age=e.tickCount;
    }
    void settle(FallingBlockEntity e,Vec3 pos) {
        var watch=watches.get(e.getId());
        if (watch==null || !watch.id.equals(e.getUUID())) return;
        watch.hit=pos;
        watch.age=e.tickCount;
    }
    private void remember(PhotoProps.Page page) {
        columns.computeIfAbsent(page.chunk,k->new ArrayDeque<>()).addLast(page);
    }
    private void bootstrap(ServerLevel level) {
        if (ready) return;
        for (var e:level.getAllEntities()) join(e,false);
        ready=true;
    }
    private static int count(Entity e) {
        if (e instanceof ItemEntity item) return item.getItem().getCount();
        if (e instanceof ExperienceOrb orb) return orb.getValue();
        return 1;
    }
    private static String icon(Watch w,Entity e) {
        if (e instanceof ItemEntity item) return BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString();
        return w.item;
    }
    private static PhotoProps.Page point(Watch w,Entity e,long tick,Vec3 pos,PhotoProps.Page last,boolean live) {
        long chunk=ChunkPos.asLong(BlockPos.containing(pos));
        int count=count(e);
        String icon=icon(w,e);
        var ride=w.kind>=PhotoRide.BOAT && w.kind<=PhotoRide.HORSE?PhotoRide.capture(e,last==null?null:last.ride):null;
        int fuse=e instanceof PrimedTnt lit?Math.max(0,lit.getFuse()):0;
        if (e!=null && (w.kind==PhotoProps.MIST || w.kind==PhotoProps.DROP || w.kind==PhotoProps.THROWN))
            w.tint=PhotoAlchemy.color(e);
        String emitter=e instanceof AreaEffectCloud cloud?PhotoAlchemy.emitter(cloud):"";
        var state=e instanceof FallingBlockEntity falling?falling.getBlockState():w.block;
        boolean changed=w.block!=state;
        w.block=state;
        if (last==null || last.start+last.span+1!=tick || last.chunk!=chunk || tick%PhotoProps.LENGTH==0
                || changed || last.tint!=w.tint || !last.emitter.equals(emitter)
                || w.kind==PhotoProps.FUSE && last.fuse-(tick-last.start)!=fuse
                || last.count!=count || !last.item.equals(icon) || !Objects.equals(ride,last.ride)) {
            last=new PhotoProps.Page(w.id,tick,chunk,e==null?w.age:e.tickCount,w.kind,icon,count);
            last.ride=ride;
            if (w.block!=null) last.block=NbtUtils.writeBlockState(w.block);
            last.fuse=fuse;
            last.tint=w.tint;
            last.emitter=emitter;
        }
        if (e==null && (w.kind==PhotoProps.FALL || w.kind==PhotoProps.THROWN && w.tint>=0)) last.settled=true;
        boolean aimed=w.kind>=PhotoProps.ARROW && w.kind<=PhotoDayun.FLAT;
        last.sample((int)(tick-last.start),pos,aimed?(e==null?w.yaw:PhotoRide.heading(e)):0,
                aimed?(e==null?w.pitch:e.getXRot()):0,
                e instanceof AreaEffectCloud cloud?PhotoAlchemy.radius(cloud):
                e instanceof com.abovethememe.entity.DayunFlatEntity flat?PhotoDayun.flat(flat):ride==null?0:PhotoRide.drive(e));
        if (w.dayun!=null) w.dayun.sample(e,last,tick,live);
        return last;
    }
    private void change(ServerLevel level,Watch w,UUID id,boolean board) {
        changedSeats.add(id);
        var e=level.getEntity(id);
        if (!(e instanceof LivingEntity) || e.isInvisible()) return;
        String type=switch (w.kind) {
            case PhotoRide.BOAT -> "Boat";
            case PhotoRide.HORSE -> "Horse";
            default -> "Cart";
        };
        PhotoCues.ride(e,w.id,(board?"Mount":"Leave")+type);
    }
    private void seats(ServerLevel level,Watch w,List<PhotoRide.Seat> now) {
        if (w.seats!=null && !now.equals(w.seats)) {
            for (var old:w.seats) if (now.stream().noneMatch(s->s.actor().equals(old.actor())))
                change(level,w,old.actor(),false);
            for (var seat:now) if (w.seats.stream().noneMatch(s->s.actor().equals(seat.actor())))
                change(level,w,seat.actor(),true);
        }
        w.seats=now;
    }
    void tick(ServerLevel level,long tick,int window) {
        bootstrap(level);
        opened.clear();
        changedSeats.clear();
        for (var it=watches.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            var w=entry.getValue();
            var e=level.getEntity(entry.getKey());
            if (e==null || e.isRemoved() || !w.id.equals(e.getUUID())) {
                it.remove();
                if (w.seats!=null) seats(level,w,List.of());
                if (w.hit==null) continue;
                e=null; // Keep the last contact point even when impact or landing removed the entity.
            } else {
                if (e.isInvisible() || !PhotoRide.record(e) || e instanceof ItemEntity drop && drop.getItem().isEmpty()
                        || w.kind==PhotoProps.MIST && !PhotoAlchemy.supported(e)) {
                    if (w.seats!=null) seats(level,w,List.of());
                    w.hit=null;
                    continue;
                }
                if (w.kind<PhotoRide.BOAT && !w.grounded && e.onGround() && w.hit==null) PhotoCues.object(e,"Land",e.position());
                w.grounded=e.onGround();
            }
            var page=point(w,e,tick,e==null?w.hit:e.position(),w.page,true);
            if (page.ride!=null) seats(level,w,page.ride.seats());
            if (page!=w.page) {
                remember(page);
                opened.add(page);
                w.page=page;
            }
            w.hit=null;
        }
        if (tick%100==0) columns.values().removeIf(q->{
            // A still-active first page can only retain other pages from its own strip.
            while (!q.isEmpty() && q.getFirst().start+q.getFirst().span<tick-window) q.removeFirst();
            return q.isEmpty();
        });
    }
    void develop(PhotoTake shot,long tick) {
        develop(shot,tick,shot.world);
    }
    void develop(PhotoTake shot,long tick,String dim) {
        long zero=tick-shot.end;
        // Include already stationary objects when the shutter has no pre-roll.
        if (shot.end==0) {
            for (long key:shot.area) if (dim.equals(shot.film.atlas.dimension(key)))
                copyColumn(shot,shot.film.atlas.source(key),zero,key);
        } else for (var page:opened) {
            long dest=shot.film.atlas.key(dim,page.chunk);
            if (shot.owns(dest)) shot.film.props.attach(shot,page,zero,dest);
        }
    }
    void copyColumn(PhotoTake shot,long key,long zero) {
        copyColumn(shot,key,zero,key);
    }
    void copyColumn(PhotoTake shot,long key,long zero,long dest) {
        var rows=columns.get(key);
        if (rows==null || !shot.owns(dest)) return;
        for (var page:rows) shot.film.props.attach(shot,page,zero,dest);
    }
    void collect(PhotoTake shot,ServerLevel level,long shutter,long previous) {
        for (long key:shot.area) if (shot.world.equals(shot.film.atlas.dimension(key)))
            copyColumn(shot,shot.film.atlas.source(key),shutter,key);
        if (shot.after!=0 || shutter<=previous) return;
        // Past-only shutters finish before the end-of-tick sampler. Do not borrow the next tick.
        bootstrap(level);
        for (var entry:watches.entrySet()) {
            var e=level.getEntity(entry.getKey());
            if (e==null || e.isRemoved() || e.isInvisible() || !PhotoRide.record(e) || !shot.owns(shot.mapped(level,e.chunkPosition().toLong()))) continue;
            shot.film.props.attach(shot,point(entry.getValue(),e,shutter,e.position(),null,false),shutter,shot.mapped(level,e.chunkPosition().toLong()));
        }
    }
    void save(CompoundTag root) {
        var rows=new ListTag();
        for (var group:columns.values()) for (var page:group) {
            var row=page.write(0,page.span,page.chunk);
            row.putLong("Start",page.start);
            rows.add(row);
        }
        if (!rows.isEmpty()) root.put(PhotoProps.KEY,rows);
    }
    void load(CompoundTag root,long tick,int window) {
        for (Tag raw:root.getList(PhotoProps.KEY,10)) {
            var row=(CompoundTag)raw;
            var page=PhotoProps.Page.read(row,row.getLong("Start"));
            if (page!=null && page.start+page.span>=tick-window && page.start+page.span<=tick) remember(page);
        }
    }
}

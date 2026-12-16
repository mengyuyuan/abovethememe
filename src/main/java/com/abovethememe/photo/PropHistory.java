package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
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
        float yaw,pitch;
        int age;
        Watch(Entity e) {
            id=e.getUUID();
            Item icon=Items.AIR;
            if (e instanceof ItemEntity) kind=PhotoProps.DROP;
            else if (e instanceof ExperienceOrb) kind=PhotoProps.XP;
            else if (e instanceof ThrownTrident) { kind=PhotoProps.TRIDENT; icon=Items.TRIDENT; }
            else if (e instanceof SpectralArrow) { kind=PhotoProps.SPECTRAL; icon=Items.SPECTRAL_ARROW; }
            else if (e instanceof AbstractArrow) { kind=PhotoProps.ARROW; icon=Items.ARROW; }
            else {
                kind=PhotoProps.THROWN;
                if (e instanceof ItemSupplier thrown && !thrown.getItem().isEmpty()) icon=thrown.getItem().getItem();
                else if (e instanceof AbstractHurtingProjectile) icon=Items.FIRE_CHARGE;
                else icon=Items.SNOWBALL;
            }
            item=icon==Items.AIR?"":BuiltInRegistries.ITEM.getKey(icon).toString();
            grounded=e.onGround();
        }
    }
    private final Map<Integer,Watch> watches=new HashMap<>();
    private final Map<Long,Deque<PhotoProps.Page>> columns=new HashMap<>();
    private final List<PhotoProps.Page> opened=new ArrayList<>();
    private boolean ready;
    static boolean eligible(Entity e) {
        return e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile;
    }
    void join(Entity e,boolean fresh) {
        if (!eligible(e)) return;
        watches.computeIfAbsent(e.getId(),k->new Watch(e));
        if (fresh && !e.isInvisible()) PhotoCues.object(e,e instanceof Projectile?"Launch":
                e instanceof ExperienceOrb?"Experience":"Drop",e.position());
    }
    void impact(Projectile e,Vec3 pos) {
        var w=watches.computeIfAbsent(e.getId(),k->new Watch(e));
        w.hit=pos;
        w.yaw=e.getYRot(); w.pitch=e.getXRot(); w.age=e.tickCount;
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
    private static PhotoProps.Page point(Watch w,Entity e,long tick,Vec3 pos,PhotoProps.Page last) {
        long chunk=ChunkPos.asLong(BlockPos.containing(pos));
        int count=count(e);
        String icon=icon(w,e);
        if (last==null || last.start+last.span+1!=tick || last.chunk!=chunk || tick%PhotoProps.LENGTH==0
                || last.count!=count || !last.item.equals(icon)) {
            last=new PhotoProps.Page(w.id,tick,chunk,e==null?w.age:e.tickCount,w.kind,icon,count);
        }
        boolean aimed=w.kind>=PhotoProps.ARROW;
        last.sample((int)(tick-last.start),pos,aimed?(e==null?w.yaw:e.getYRot()):0,aimed?(e==null?w.pitch:e.getXRot()):0);
        return last;
    }
    void tick(ServerLevel level,long tick,int window) {
        bootstrap(level);
        opened.clear();
        for (var it=watches.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            var w=entry.getValue();
            var e=level.getEntity(entry.getKey());
            if (e==null || e.isRemoved() || !w.id.equals(e.getUUID())) {
                it.remove();
                if (w.hit==null) continue;
                e=null; // The impact discarded the projectile in this very tick.
            } else {
                if (e.isInvisible() || e instanceof ItemEntity drop && drop.getItem().isEmpty()) { w.hit=null; continue; }
                if (!w.grounded && e.onGround() && w.hit==null) PhotoCues.object(e,"Land",e.position());
                w.grounded=e.onGround();
            }
            var page=point(w,e,tick,e==null?w.hit:e.position(),w.page);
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
        long zero=tick-shot.end;
        // Include already stationary objects when the shutter has no pre-roll.
        if (shot.end==0) {
            for (long key:shot.area) copyColumn(shot,key,zero);
        } else for (var page:opened) if (shot.owns(page.chunk)) shot.film.props.attach(shot,page,zero);
    }
    void copyColumn(PhotoTake shot,long key,long zero) {
        var rows=columns.get(key);
        if (rows==null || !shot.owns(key)) return;
        for (var page:rows) shot.film.props.attach(shot,page,zero);
    }
    void collect(PhotoTake shot,ServerLevel level,long shutter,long previous) {
        for (long key:shot.area) copyColumn(shot,key,shutter);
        if (shot.after!=0 || shutter<=previous) return;
        // Past-only shutters finish before the end-of-tick sampler. Do not borrow the next tick.
        bootstrap(level);
        for (var entry:watches.entrySet()) {
            var e=level.getEntity(entry.getKey());
            if (e==null || e.isRemoved() || e.isInvisible() || !shot.owns(e.chunkPosition().toLong())) continue;
            shot.film.props.attach(shot,point(entry.getValue(),e,shutter,e.position(),null),shutter);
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

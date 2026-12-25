package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.Container;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Physical exits are local to one save. Moving a print never opens its album payload. */
final class PhotoExits {
    record Point(ServerLevel level,Vec3 pos) {
        CompoundTag save() {
            var tag=new CompoundTag();
            tag.putString("World",level.dimension().location().toString());
            tag.putDouble("X",pos.x);
            tag.putDouble("Y",pos.y);
            tag.putDouble("Z",pos.z);
            return tag;
        }
    }
    private final Photos photos;
    private final CompoundTag records;
    private final Set<BlockEntity> containers=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Entity> loose=Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<UUID,Point> last=new HashMap<>();

    PhotoExits(Photos photos,CompoundTag records) {
        this.photos=photos;
        this.records=records;
    }

    private Point read(CompoundTag t) {
        var key=ResourceLocation.tryParse(t.getString("World"));
        if (key==null) return null;
        ServerLevel sl=photos.server.getLevel(ResourceKey.create(Registries.DIMENSION,key));
        var pos=new Vec3(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z"));
        return sl==null || sl.dimension()==Photos.STUDIO || !Double.isFinite(pos.x+pos.y+pos.z)
                ?null:new Point(sl,pos);
    }

    Point current(UUID id) {
        var point=last.get(id);
        if (point!=null) return point;
        if (!records.contains(id.toString())) return null;
        point=read(records.getCompound(id.toString()));
        if (point!=null) last.put(id,point);
        return point;
    }

    void mark(UUID id,ServerLevel sl,Vec3 at) {
        if (id==null || sl==null || sl.dimension()==Photos.STUDIO || at==null || !Double.isFinite(at.x+at.y+at.z)) return;
        var point=new Point(sl,at);
        var old=current(id);
        if (point.equals(old)) return;
        var pos=BlockPos.containing(at);
        if (sl.isOutsideBuildHeight(pos) || !sl.getWorldBorder().isWithinBounds(pos)) return;
        var previous=records.getCompound(id.toString());
        var data=point.save();
        // Preserve the last usable place before a throw into fire, lava or thin air.
        // Only inspect already loaded terrain while tracking the print.
        if (old!=null && usable(old)) data.put("Backup",old.save());
        else if (previous.contains("Backup")) data.put("Backup",previous.get("Backup"));
        last.put(id,point);
        records.put(id.toString(),data);
    }

    private static boolean usable(Point point) {
        var sl=point.level;
        var pos=BlockPos.containing(point.pos);
        var floor=BlockPos.containing(point.pos.add(0,-.1,0));
        if (!sl.hasChunkAt(pos) || sl.isOutsideBuildHeight(floor)) return false;
        return Photos.safeSurface(sl,pos,floor) && sl.getBlockState(pos).getCollisionShape(sl,pos).isEmpty()
                && sl.getBlockState(pos.above()).getCollisionShape(sl,pos.above()).isEmpty();
    }

    void stack(ItemStack stack,ServerLevel sl,Vec3 pos) {
        if (stack.isEmpty() || sl.dimension()==Photos.STUDIO) return;
        var id=PhotoCatalog.id(stack);
        if (id!=null && photos.album.known(id)) mark(id,sl,pos);
    }

    void carrier(ServerPlayer p) {
        if (p.level().dimension()==Photos.STUDIO) return;
        var level=p.serverLevel();
        for (var stack:p.getInventory().items) stack(stack,level,p.position());
        stack(p.getOffhandItem(),level,p.position());
        if (p.isInWater()) {
            surface(p.getMainHandItem(),true,false);
            surface(p.getOffhandItem(),true,false);
        }
    }
    private void surface(ItemStack stack,boolean wet,boolean inverted) {
        var id=PhotoCatalog.id(stack);
        var film=id==null?null:photos.album.active.get(id);
        if (film!=null && !film.flat() && film.suppressed<=photos.now())
            film.surface.expose(photos.now(),wet,inverted);
    }

    void joined(Entity entity) {
        if (entity.level().dimension()==Photos.STUDIO) return;
        if (entity instanceof ItemFrame || entity instanceof ItemEntity item && PhotoCatalog.id(item.getItem())!=null)
            loose.add(entity);
    }

    void changed(BlockEntity be) { if (photos.album.hasPrints()) containers.add(be); }

    void flush() {
        if (containers.isEmpty()) return;
        var dirty=List.copyOf(containers);
        containers.clear();
        for (var be:dirty) {
            if (be.isRemoved() || !(be.getLevel() instanceof ServerLevel sl) ||
                    !(be instanceof Container contents) || sl.dimension()==Photos.STUDIO) continue;
            // Do not unpack a village chest simply because its neighbours updated.
            if (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity loot) {
                var saved=PhotoPort.save(loot);
                if (saved==null || saved.contains("LootTable")) continue;
            }
            var at=Vec3.atBottomCenterOf(be.getBlockPos().above());
            for (int i=0;i<contents.getContainerSize();i++) stack(contents.getItem(i),sl,at);
        }
    }

    void tick(long tick) {
        flush();
        if (tick%5!=0) return;
        for (var p:photos.server.getPlayerList().getPlayers()) carrier(p);
        for (var it=loose.iterator();it.hasNext();) {
            var entity=it.next();
            if (entity.isRemoved() || !(entity.level() instanceof ServerLevel sl)) { it.remove(); continue; }
            var item=entity instanceof ItemFrame frame?frame.getItem():((ItemEntity)entity).getItem();
            if (entity instanceof ItemEntity && (entity.isOnFire() || entity.isInLava())) continue;
            stack(item,sl,entity.position());
            if (entity.isInWater() || entity instanceof ItemFrame)
                surface(item,entity.isInWater(),entity instanceof ItemFrame holder && holder.getRotation()==4);
        }
    }

    Point resolve(UUID id,CompoundTag home,Entity traveller) {
        return resolve(id,home,traveller,null,false);
    }
    Point resolve(UUID id,CompoundTag home,Entity traveller,Point selected,boolean flying) {
        var options=new ArrayList<Point>();
        // An explicit cut at one copy applies to this person alone, not the other travellers.
        if (selected!=null && selected.level()!=photos.studio()) options.add(selected);
        if (id!=null) {
            options.add(current(id));
            var data=records.getCompound(id.toString());
            if (data.contains("Backup")) options.add(read(data.getCompound("Backup")));
        }
        for (var option:options) {
            if (option==null) continue;
            var at=Photos.landing(option.level,option.pos,traveller);
            if (at!=null) return new Point(option.level,at);
        }
        // Only the visitor's own ticket may return them to open air. A thrown
        // print and a mob released by a flying player still need a safe surface.
        if (home.contains("Dim") && home.contains("X") && home.contains("Y") && home.contains("Z")) {
            var original=home.copy();
            original.putString("World",home.getString("Dim"));
            var here=read(original);
            if (here!=null && here.level.getWorldBorder().isWithinBounds(BlockPos.containing(here.pos))) {
                here.level.getChunkAt(BlockPos.containing(here.pos));
                var at=Photos.landing(here.level,here.pos,traveller,flying);
                if (at==null) at=below(here.level,here.pos,traveller);
                if (at!=null) return new Point(here.level,at);
            }
        }
        var world=photos.server.overworld();
        var spawn=world.getSharedSpawnPos();
        // An unloaded heightmap can report the build floor even in a normal world.
        world.getChunkAt(spawn);
        var safe=Photos.landing(world,Vec3.atBottomCenterOf(spawn),traveller);
        if (safe==null) {
            var top=world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,spawn);
            safe=Photos.landing(world,Vec3.atBottomCenterOf(top),traveller);
        }
        return safe==null?null:new Point(world,safe);
    }

    // Flight can be revoked while inside, or the entrance platform may be gone.
    // Stop at the first surface below the entrance instead of crossing a cave roof.
    private static Vec3 below(ServerLevel level,Vec3 home,Entity traveller) {
        var base=BlockPos.containing(home);
        int top=Math.min(base.getY(),level.getMaxBuildHeight()-1);
        for (var column:BlockPos.withinManhattan(base,1,0,1)) {
            if (!level.getWorldBorder().isWithinBounds(column)) continue;
            var floor=new BlockPos.MutableBlockPos();
            for (int y=top;y>=level.getMinBuildHeight();y--) {
                floor.set(column.getX(),y,column.getZ());
                var state=level.getBlockState(floor);
                var shape=state.getCollisionShape(level,floor);
                if (shape.isEmpty() && state.getFluidState().isEmpty()) continue;
                double height=y+(shape.isEmpty()?0:shape.max(Direction.Axis.Y));
                var at=column.equals(base)?new Vec3(home.x,height,home.z)
                        :new Vec3(column.getX()+.5,height,column.getZ()+.5);
                var safe=Photos.landing(level,at,traveller);
                if (safe!=null) return safe;
                break;
            }
        }
        return null;
    }
}

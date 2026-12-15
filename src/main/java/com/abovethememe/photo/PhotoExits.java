package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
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
            if (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity loot &&
                    PhotoPort.save(loot).contains("LootTable")) continue;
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
        }
    }

    Point resolve(UUID id,CompoundTag home,Entity traveller) {
        return resolve(id,home,traveller,null);
    }
    Point resolve(UUID id,CompoundTag home,Entity traveller,Point selected) {
        var options=new ArrayList<Point>();
        // An explicit cut at one copy applies to this person alone, not the other travellers.
        if (selected!=null && selected.level()!=photos.studio()) options.add(selected);
        if (id!=null) {
            options.add(current(id));
            var data=records.getCompound(id.toString());
            if (data.contains("Backup")) options.add(read(data.getCompound("Backup")));
        }
        if (home.contains("Dim")) {
            var original=home.copy();
            original.putString("World",home.getString("Dim"));
            options.add(read(original));
        }
        for (var option:options) {
            if (option==null) continue;
            var at=Photos.landing(option.level,option.pos,traveller);
            if (at!=null) return new Point(option.level,at);
        }
        var world=photos.server.overworld();
        var spawn=world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,world.getSharedSpawnPos());
        return new Point(world,Vec3.atBottomCenterOf(spawn));
    }
}

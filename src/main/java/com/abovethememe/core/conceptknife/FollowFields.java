package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Derived from the portable block records. Only installed sensors need a
 * tick. Recompute power after loading instead of persisting a target. */
final class FollowFields {
    private final Map<Long,List<FollowRules.Piece>> fields=new HashMap<>();
    private final Set<Long> high=new HashSet<>();
    private final Set<Long> pending=new HashSet<>();
    void clear() { fields.clear(); high.clear(); pending.clear(); }
    boolean wired(long pos) {
        var list=fields.get(pos);
        return list!=null && list.stream().anyMatch(FollowRules.Piece::senses);
    }
    boolean powered(long pos) { return high.contains(pos); }
    void index(long pos,List<CompoundTag> units) {
        var values=new ArrayList<FollowRules.Piece>();
        for (var unit:units) {
            var rows=FollowRules.attached(unit);
            if (rows!=null) for (var tag:rows) {
                var p=FollowRules.parse(tag.getAsString());
                if (p!=null) values.add(p);
            }
        }
        var previous=values.isEmpty() ? fields.remove(pos) : fields.put(pos,values);
        if (previous==null && values.isEmpty() || values.equals(previous)) return;
        high.remove(pos);
        pending.add(pos);
    }
    void tick(ServerLevel level) {
        if (fields.isEmpty() && pending.isEmpty()) return;
        int bucket=(int)(level.getGameTime()%4);
        fields.forEach((key,values)->{
            if (!pending.contains(key) && Math.floorMod(key,4)!=bucket) return;
            var pos=BlockPos.of(key);
            if (!level.isPositionEntityTicking(pos)) return;
            update(level,pos,values);
        });
        // Neighbor updates can destroy a sensor or trigger another cut.
        if (pending.isEmpty()) return;
        var work=List.copyOf(pending);
        pending.clear();
        for (long key:work) {
            var pos=BlockPos.of(key);
            if (!level.isLoaded(pos)) continue;
            GraftedRedstone.refreshShapes(level,pos,true,true);
            level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());
        }
    }
    private void update(ServerLevel level,BlockPos pos,List<FollowRules.Piece> values) {
        boolean power=false,walked=false;
        for (int i=values.size()-1;i>=0;i--) {
            var p=values.get(i);
            var settings=FollowMotion.profile(level,p);
            if (settings==null) continue;
            var target=FollowMotion.nearest(level,Vec3.atCenterOf(pos),null,settings,p);
            if (target==null) continue;
            power|=p.senses();
            if (!walked && p.walks()) {
                walked=true;
                for (var item:level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(3),ItemEntity::isAlive))
                    FollowMotion.drift(item,target,settings.speed());
            }
        }
        long key=pos.asLong();
        if (power ? high.add(key) : high.remove(key)) pending.add(key);
    }
}

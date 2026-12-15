package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.IdentityHashMap;
import java.util.List;

/** Only a recipient returned by the item's actual area query AND directly
 * struck by its wielder can supply a sweep. Candidate identities live for
 * this callback alone. A detached sample stores the relative box. */
final class MeleeSweep {
    private final LivingEntity user,target;
    private IdentityHashMap<LivingEntity,Area> candidates;

    MeleeSweep(LivingEntity user,LivingEntity target) {
        this.user=user;
        this.target=target;
    }

    void observe(AABB box,List<?> found) {
        var area=Area.around(box,target.getBoundingBox(),false);
        if (area==null) area=Area.around(box,user.getBoundingBox(),true);
        if (area==null) return;
        for (var obj:found) {
            if (!(obj instanceof LivingEntity other) || other==target || other==user) continue;
            if (candidates==null) candidates=new IdentityHashMap<>();
            candidates.put(other,area);
        }
    }

    Area candidate(LivingEntity other) {
        return candidates==null ? null : candidates.get(other);
    }

    Area match(LivingEntity other,DamageSource source) {
        return source.getDirectEntity()==user && source.getEntity()==user ? candidate(other) : null;
    }

    record Area(boolean caster,double x,double y,double z) {
        static Area around(AABB box,AABB base,boolean caster) {
            if (box.getCenter().distanceToSqr(base.getCenter())>1e-12) return null;
            var area=new Area(caster,base.minX-box.minX,base.minY-box.minY,base.minZ-box.minZ);
            return area.valid() ? area : null;
        }

        private boolean valid() {
            return x>=0 && y>=0 && z>=0 && Double.isFinite(x+y+z);
        }

        CompoundTag save() {
            var data=new CompoundTag();
            data.putBoolean("caster",caster);
            data.putDouble("x",x);
            data.putDouble("y",y);
            data.putDouble("z",z);
            return data;
        }

        static Area read(CompoundTag data) {
            if (!data.contains("x",Tag.TAG_DOUBLE) || !data.contains("y",Tag.TAG_DOUBLE)
                    || !data.contains("z",Tag.TAG_DOUBLE) || !data.contains("caster",Tag.TAG_BYTE)) return null;
            var area=new Area(data.getBoolean("caster"),data.getDouble("x"),data.getDouble("y"),data.getDouble("z"));
            return area.valid() ? area : null;
        }

        List<LivingEntity> recipients(LivingEntity user,LivingEntity target,boolean directed) {
            var box=(!directed && caster ? user : target).getBoundingBox().inflate(x,y,z);
            var origin=directed ? target : user;
            double reach=ToolWorkHooks.meleeReach(user);
            if (!Double.isFinite(reach) || reach<=0) return List.of();
            var limits=origin.getBoundingBox().inflate(reach);
            if (!limits.intersects(box)) return List.of();
            return user.level().getEntitiesOfClass(LivingEntity.class,box.intersect(limits),
                    e->e!=user && e!=target && e.isAlive() && !e.isSpectator()
                            && !user.isAlliedTo(e) && origin.distanceToSqr(e)<reach*reach);
        }
    }
}

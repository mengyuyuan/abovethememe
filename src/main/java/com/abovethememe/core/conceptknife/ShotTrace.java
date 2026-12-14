package com.abovethememe.core.conceptknife;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.UUID;

/** An in-flight reference to the cast, never a copy of the tool or the user.
 * The weak map belongs to the server's notebook, so unloading ends observation. */
record ShotTrace(String key, ObservedItemUse.Trigger trigger, CompoundTag signature, UUID owner, long start) {
    static final String HITS="ObservedHits";

    boolean record(Projectile shot, LivingEntity victim, String result, CompoundTag group) {
        if (group==null || !(shot.level() instanceof ServerLevel level) || level!=victim.level()
                || shot.getOwner()==null || !owner.equals(shot.getOwner().getUUID())) return false;
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
        if (id==null || id.toString().length()>160 || result.length()>160) return false;
        String target=victim==shot.getOwner() ? "自身" : id.toString();
        long delay=level.getGameTime()-start;
        if (delay<0) return false;
        var line=StringTag.valueOf("+"+delay+" 刻 · "+target+" · "+result);
        for (var candidate:UseHistory.examples(group)) {
            if (!signature.equals(UseHistory.signature(candidate))) continue;
            ListTag hits=candidate.getList(HITS,Tag.TAG_STRING).copy();
            hits.remove(line);
            hits.add(0,line);
            if (hits.size()>3) hits.remove(hits.size()-1);
            Tag previous=candidate.put(HITS,hits);
            if (group.sizeInBytes()<=UseHistory.MAX_BYTES) return true;
            if (previous==null) candidate.remove(HITS);
            else candidate.put(HITS,previous);
            return false;
        }
        return false;
    }

    static void describe(StringBuilder text,CompoundTag sample) {
        ListTag hits=sample.getList(HITS,Tag.TAG_STRING);
        for (int i=0;i<Math.min(hits.size(),3);i++) {
            text.append("\n  ↳ 命中 ").append(hits.getString(i));
        }
    }
}

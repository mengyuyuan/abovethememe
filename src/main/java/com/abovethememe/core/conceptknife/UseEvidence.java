package com.abovethememe.core.conceptknife;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;

import java.util.LinkedHashMap;
import java.util.Map;

/** Temporary counters during one native callback. Only net decreases, never
 * the inventory, custom names, components or slot indices enter the notebook. */
final class UseEvidence {
    private static Map<Item,Integer> totals(ServerPlayer player,Item source) {
        Map<Item,Integer> result=new LinkedHashMap<>();
        var slots=player.getInventory();
        for (int i=0; i<slots.getContainerSize(); i++) {
            var stack=slots.getItem(i);
            if (!stack.isEmpty() && !stack.is(source)) result.merge(stack.getItem(),stack.getCount(),Integer::sum);
        }
        return result;
    }

    private final Map<Item,Integer> before;

    UseEvidence(ServerPlayer player,Item source) {
        before=totals(player,source);
    }

    void record(ServerPlayer player,Item source,CompoundTag note) {
        if (before.isEmpty()) return;
        var after=totals(player,source);
        var losses=new StringBuilder();
        for (var entry:before.entrySet()) {
            int count=entry.getValue()-after.getOrDefault(entry.getKey(),0);
            if (count<=0) continue;
            var id=BuiltInRegistries.ITEM.getKey(entry.getKey());
            if (id==null) continue;
            if (losses.length()+id.toString().length()>110) {
                losses.append(" …");
                break;
            }
            if (!losses.isEmpty()) losses.append("、");
            losses.append(id).append(" ×").append(count);
        }
        if (!losses.isEmpty()) note.putString("Supply",losses.toString());
    }

    // Some mods spawn plain entities with private owner tracking. They are
    // observations only. Never manufacture a projectile or infer ownership.
    static void companion(ServerPlayer actor,Entity entity,CompoundTag note) {
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof LivingEntity
                || actor.level()!=entity.level() || actor.distanceToSqr(entity)>64 || note.contains("Accompany")) return;
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id!=null && id.toString().length()<=144) note.putString("Accompany",id.toString());
    }
}

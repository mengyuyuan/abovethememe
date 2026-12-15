package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** A detached launcher follows the donor until a single shot or a finite burst starts. */
final class FlightLinks {
    static final String LINK="above$flightLink";
    private static final String SUFFIX="above$flightSuffix";

    private static final String SNAPSHOT="above$burstImpacts";
    private record Frame(ListTag ref,CompoundTag cuts) {}
    private static final ThreadLocal<Frame> PLAYING=new ThreadLocal<>();

    private FlightLinks() {}

    static UUID id(ItemStack stack,UUID fallback) {
        var data=ConceptRules.data(stack);
        return data!=null && data.hasUUID(LINK) ? data.getUUID(LINK) : fallback;
    }

    static void bind(ItemStack stack,Part part,CompoundTag payload,UUID link) {
        var rows=HitEffects.read(payload);
        if (rows.isEmpty()) return;
        String suffix=FlightImpact.suffix(stack,part,HitSpawns.slot(rows),ReleaseSamples.selected(rows));
        tag(rows,link,suffix);
        // HeldWaves.select may detach a variant without the parent frame.
        var variants=rows.getCompound(0).getList("above$variants",Tag.TAG_LIST);
        for (int i=0;i<variants.size();i++) tag(variants.getList(i),link,suffix);
    }

    private static void tag(ListTag ref,UUID link,String suffix) {
        if (ref.isEmpty()) return;
        var first=ref.getCompound(0);
        first.putUUID(LINK,link);
        first.putString(SUFFIX,suffix);
    }

    static boolean sync(ServerLevel level,ItemStack stack,UUID link) {
        var book=ObservedItemUse.get(level);
        var links=book.hits.flightLinks;
        String key=link.toString();
        if (!Part.USE_SHOT.missing(stack) && !Part.HOLD_SHOT.missing(stack) && !Part.RELEASE_SHOT.missing(stack)) {
            if (links.contains(key)) {
                links.remove(key);
                book.setDirty();
            }
            return false;
        }
        var data=ConceptRules.data(stack);
        var cuts=new CompoundTag();
        for (var part:FlightImpact.PARTS) {
            var group=data.getCompound(part.field);
            if (group.isEmpty()) continue;
            var markers=new CompoundTag();
            for (var slot:group.getAllKeys())
                if (group.hasUUID(slot)) markers.putUUID(slot,group.getUUID(slot));
            if (!markers.isEmpty()) cuts.put(part.field,markers);
        }
        if (!cuts.equals(links.get(key))) {
            links.put(key,cuts);
            book.setDirty();
        }
        return true;
    }

    // One server-owned snapshot per finite run, independent of the number of
    // alternate frames. Always overwrite even an empty mask. Never trust a
    // prefilled mask on a paper or use a frame's own tags as a snapshot.
    static void freeze(ServerLevel level,CompoundTag sample) {
        var frozen=new CompoundTag();
        sample.put(SNAPSHOT,frozen);
        var rows=HitEffects.read(sample);
        if (rows.isEmpty()) return;
        var first=rows.getCompound(0);
        if (!first.hasUUID(LINK)) return;
        String suffix=first.getString(SUFFIX);
        if (!FlightImpact.validSuffix(suffix)) return;
        var cuts=ObservedItemUse.get(level).hits.flightLinks.getCompound(first.getUUID(LINK).toString());
        for (var part:FlightImpact.PARTS) {
            var group=cuts.getCompound(part.field);
            var selected=new CompoundTag();
            for (var slot:group.getAllKeys())
                if (slot.endsWith(suffix) && group.hasUUID(slot)) selected.putUUID(slot,group.getUUID(slot));
            if (!selected.isEmpty()) frozen.put(part.field,selected);
        }
    }

    // HeldWaves.select returns a fresh frame. Scope only that exact object,
    // so unrelated spawns, looping tools and legacy runs still use live links.
    static boolean play(CompoundTag sample,ListTag frame,BooleanSupplier action) {
        if (!(sample.get(SNAPSHOT) instanceof CompoundTag cuts)) return action.getAsBoolean();
        var previous=PLAYING.get();
        PLAYING.set(new Frame(frame,cuts));
        try { return action.getAsBoolean(); }
        finally {
            if (previous==null) PLAYING.remove();
            else PLAYING.set(previous);
        }
    }

    static void replay(ServerLevel level,Entity shot,ListTag ref) {
        if (ref.isEmpty()) return;
        var first=ref.getCompound(0);
        if (!first.hasUUID(LINK)) return;
        var frame=PLAYING.get();
        var cuts=frame!=null && frame.ref==ref ? frame.cuts
                : ObservedItemUse.get(level).hits.flightLinks.getCompound(first.getUUID(LINK).toString());
        // Later changes to the bow must not affect a projectile already in flight.
        if (!cuts.isEmpty()) FlightImpact.stamp(shot,null,first.getString(SUFFIX),null,cuts.copy());
    }
}

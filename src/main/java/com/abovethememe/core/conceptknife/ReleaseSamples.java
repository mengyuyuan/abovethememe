package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** A hold selects a result of the donor. It is not a requirement imposed
 * on the new carrier. Unsuffixed sheets remain valid for all holds. */
final class ReleaseSamples {
    private ReleaseSamples() {}

    // @ cannot occur in a resource location. Keep it out of registry lookups.
    static String suffix(String slot) {
        int split=slot.indexOf('@');
        return split<0 ? "" : slot.substring(split);
    }

    static String id(String slot) {
        int split=slot.indexOf('@');
        return split<0 ? slot : slot.substring(0,split);
    }

    // The tool profile starts with registry ID, optional #mode UUID and @version.
    // A mod update must not turn an old hole into a different mode's hole.
    static String mode(String key) {
        int end=key.indexOf('@');
        int split=key.indexOf('#');
        return split<0 || split>=end ? "" : key.substring(split,end);
    }

    static String time(String slot) {
        String hold=suffix(slot);
        int end=hold.indexOf('#');
        return end<0 ? hold : hold.substring(0,end);
    }

    static String hold(ItemStack stack,LivingEntity user,String key) {
        var source=AbilitySource.current(user);
        if (source==null) return "";
        int ticks=source.heldTicks(stack);
        if (ticks<0) return "";
        // BowItem reaches the top of its draw curve after twenty ticks.
        // Other tools may have entirely different charge curves.
        return (ticks>=20 && BowCallbacks.supported(stack.getItem()) ? "@20+" : "@"+ticks)+mode(key);
    }

    static boolean removed(CompoundTag holes,String id,String hold) {
        if (holes==null) return false;
        if (UseEmissions.click(hold)) return holes.hasUUID(id+hold);
        if (holes.hasUUID(id) || !hold.isEmpty() && holes.hasUUID(id+hold)) return true;
        int wave=hold.indexOf('!');
        return wave>0 && holes.hasUUID(id+hold.substring(0,wave));
    }

    static String title(String slot) {
        String time=time(slot);
        if (time.isEmpty()) return "所有时长";
        return time.equals("@20+") ? "弓蓄力 ≥20 刻" : "蓄力 "+time.substring(1)+" 刻";
    }

    // Only the selected suffix goes on the paper. Even after freezing a
    // volley to a world reference, the original hole can be identified.
    private static final String HOLD="above$releaseHold";
    static void tag(CompoundTag sheet,String slot) {
        String time=suffix(slot);
        if (!time.isEmpty()) HitEffects.read(sheet).getCompound(0).putString(HOLD,time);
    }

    static String selected(ListTag rows) {
        return rows.isEmpty() ? "" : rows.getCompound(0).getString(HOLD);
    }

    static Set<String> slots(Map<String,CompoundTag> values,String key,ItemStack stack,Part part) {
        var choices=new TreeSet<String>();
        var latest=values.get(key);
        if (latest!=null) choices.addAll(latest.getCompound(part.channel().name).getAllKeys());
        var holes=part.missing(stack) ? ConceptRules.data(stack).getCompound(part.field) : new CompoundTag();
        var byId=new HashMap<String,Set<String>>();
        String prefix=key+"@";
        String mode=mode(key);
        for (var entry:values.entrySet()) {
            if (!entry.getKey().startsWith(prefix)) continue;
            String time=entry.getKey().substring(key.length())+mode;
            for (var id:entry.getValue().getCompound(part.channel().name).getAllKeys())
                byId.computeIfAbsent(id,k->new TreeSet<>()).add(id+time);
        }
        for (String slot:holes.getAllKeys()) {
            if (suffix(slot).isEmpty()) choices.add(slot);
            else {
                choices.remove(id(slot));
                if (suffix(slot).equals(time(slot)+mode))
                    byId.computeIfAbsent(id(slot),k->new TreeSet<>()).add(slot);
            }
        }
        var flipped=ImpactFlip.supports(part) ? ImpactFlip.flags(ConceptRules.data(stack),part) : null;
        byId.forEach((id,times)->{
            if (holes.hasUUID(id)) return;
            // A whole cut excludes every child and vice versa, even for an
            // old screen's request. A missing child can still be restored.
            if (times.size()>1 || !choices.contains(id) || flipped!=null && times.stream().anyMatch(flipped::getBoolean))
                choices.addAll(times);
        });
        return choices;
    }
}

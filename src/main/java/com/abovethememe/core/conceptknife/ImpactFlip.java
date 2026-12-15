package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Preserve the original channel, slot and ticket. Only the final operation changes.
 * Per-tick exceptions belong to the time axis, never to a shared dose variant. */
final class ImpactFlip {
    private ImpactFlip() {}

    static final String FIELD="above$flip_";
    static final String EXCEPTIONS="above$oppositePulses";
    private static final String REVERSED="above$reverseDose";
    private static final String CHARGES="above$oppositeCharges";
    private static final String EDITOR=":direct/";

    static boolean supports(Part part) {
        return part!=null && switch (part.channel()) {
            case HEAL, USE_DAMAGE, USE_WEAR, MOTION, USE_PUSH, KNOCKBACK -> true;
            default -> false;
        };
    }

    static String field(Part part) { return FIELD+part.name; }

    static boolean altered(ItemStack stack,Part part) {
        if (!supports(part)) return false;
        var data=ConceptRules.data(stack);
        return data!=null && data.contains(field(part));
    }

    static CompoundTag flags(CompoundTag data,Part part) {
        return data!=null && part!=null && data.get(field(part)) instanceof CompoundTag flags ? flags : null;
    }

    static boolean reversed(CompoundTag flags,String id,String phase) {
        if (flags==null) return false;
        if (phase.isEmpty() || UseEmissions.click(phase) || FlightImpact.validSuffix(phase))
            return flags.getBoolean(id+phase);
        int wave=phase.indexOf('!');
        if (wave>=0) return flags.getBoolean(id+phase.substring(0,wave)) ^ flags.getBoolean(id+phase);
        if (phase.startsWith("@held")) return flags.getBoolean(id+phase);
        return flags.getBoolean(id) ^ flags.getBoolean(id+phase);
    }

    static boolean reversed(ListTag rows) {
        return !rows.isEmpty() && rows.getCompound(0).getBoolean(REVERSED);
    }

    private static void set(ListTag rows,boolean reverse) {
        var first=rows.getCompound(0);
        if (reverse) first.putBoolean(REVERSED,true);
        else first.remove(REVERSED);
    }

    static boolean at(ListTag rows,int time) {
        return reversed(rows) ^ rows.getCompound(0).getCompound(EXCEPTIONS).getBoolean(Integer.toString(time));
    }

    static void restoreWave(ListTag rows,int time,ListTag child) {
        var first=rows.getCompound(0);
        var exceptions=first.getCompound(EXCEPTIONS);
        if (reversed(child)!=reversed(rows)) exceptions.putBoolean(Integer.toString(time),true);
        else exceptions.remove(Integer.toString(time));
        if (exceptions.isEmpty()) first.remove(EXCEPTIONS);
        else first.put(EXCEPTIONS,exceptions);
    }

    // HeldWaves aliases identical frames. Change a copy only when its direction differs.
    static ListTag frame(ListTag rows,ListTag variant,int time) {
        if (variant==null || variant.isEmpty()) return variant;
        var first=rows.getCompound(0);
        if (!first.contains(REVERSED) && !first.contains(EXCEPTIONS)) return variant;
        boolean reverse=at(rows,time);
        if (reverse==reversed(variant)) return variant;
        var copy=variant.copy();
        set(copy,reverse);
        return copy;
    }

    // Called on a private paper copy, never on the world's observation.
    static void capture(Part part,String slot,CompoundTag flags,ListTag rows) {
        if (flags==null || rows.isEmpty()) return;
        // Old melee knockback is ungrouped and still uses a single UUID hole.
        if (part==Part.KNOCKBACK) slot="target/push";
        var suffix=ReleaseSamples.suffix(slot);
        set(rows,reversed(flags,ReleaseSamples.id(slot),suffix));
        if (part.continuous() && HeldWaves.tick(slot)<0) {
            var exceptions=new CompoundTag();
            for (int t:HeldWaves.times(rows))
                if (flags.getBoolean(slot+"!"+t)) exceptions.putBoolean(Integer.toString(t),true);
            if (!exceptions.isEmpty()) rows.getCompound(0).put(EXCEPTIONS,exceptions);
        }
        if (part.release() && suffix.isEmpty()) {
            var charges=new CompoundTag();
            for (String key:flags.getAllKeys())
                if (key.startsWith(slot+"@") && flags.getBoolean(key)) charges.putBoolean(ReleaseSamples.suffix(key),true);
            if (!charges.isEmpty()) rows.getCompound(0).put(CHARGES,charges);
        }
    }

    // Restore the selected slot alone, or transfer the metadata for a complete stream.
    static void transfer(Part part,String slot,CompoundTag flags,ListTag rows) {
        if (part==Part.KNOCKBACK) slot="target/push";
        String id=ReleaseSamples.id(slot);
        boolean stream=part.continuous() && HeldWaves.tick(slot)<0;
        boolean charges=part.release() && slot.equals(id);
        flags.remove(slot);
        if (stream || charges) {
            String prefix=slot+(stream ? "!" : "@");
            for (var key:List.copyOf(flags.getAllKeys())) if (key.startsWith(prefix)) flags.remove(key);
        }
        if (rows==null || rows.isEmpty()) return;
        if (reversed(rows)!=reversed(flags,id,ReleaseSamples.suffix(slot))) flags.putBoolean(slot,true);
        if (stream) {
            var first=rows.getCompound(0);
            for (int t:HeldWaves.times(rows))
                if (first.getCompound(EXCEPTIONS).getBoolean(Integer.toString(t))) flags.putBoolean(slot+"!"+t,true);
        }
        if (charges) {
            var saved=rows.getCompound(0).getCompound(CHARGES);
            for (var time:saved.getAllKeys())
                if (ToolRatings.RELEASE_SLOT.matcher(time).matches() && saved.getBoolean(time)) flags.putBoolean(slot+time,true);
        }
    }

    static String label(Part part,String label,boolean reverse) {
        if (!reverse) return label;
        return switch (part.channel()) {
            case USE_WEAR -> label.replaceFirst("磨损","修复")+" · 已翻面";
            case MOTION -> label+" · 反向";
            case USE_PUSH, KNOCKBACK -> label.replaceFirst("击退","反向推力")+" · 已翻面";
            case HEAL -> label.replaceFirst("治疗","伤害")+" · 已翻面";
            default -> label.replaceFirst("伤害","治疗")+" · 已翻面";
        };
    }

    static String summary(ListTag rows) {
        if (rows.isEmpty()) return "";
        int count=rows.getCompound(0).getCompound(EXCEPTIONS).size();
        return count==0 ? "" : "有 "+count+" 波方向相反。";
    }

    private record Option(Part part,String key,CompoundTag state,CompoundTag grants) {
        String editor() {
            String kind=switch (part.channel()) {
                case USE_WEAR -> "wear:";
                case MOTION -> "motion:";
                case USE_PUSH, KNOCKBACK -> "push:";
                case HEAL -> "heal:";
                default -> "harm:";
            };
            return DirectionRules.EDIT+kind+(reversed(HitEffects.read(state)) ? 1 : 0)+EDITOR
                    +(grants==null ? "paper/" : "host/")+key;
        }
        void list(List<TraitEntry> entries) {
            var rows=HitEffects.read(state);
            String from=state.getString(TAG_SOURCE_ITEM_ID);
            String label=label(part,part.label(part.slot(state)),reversed(rows));
            String effect=switch (part.channel()) {
                case USE_WEAR -> "把这次磨损翻成等量修复，最多恢复到满耐久。其他消耗保持原样。";
                case MOTION -> "只反转所选的水平或竖直运动。其他方向、碰撞和触发时机保持原样。";
                case USE_PUSH, KNOCKBACK -> "反转水平推力。保留力度、目标范围、击退抗性和原有起跳。";
                default -> "翻面保留目标、基础数值和出手时机。\n治疗遵守生命上限。治疗翻面时，按当前施放者的魔法伤害结算。翻回恢复原规则。";
            };
            entries.add(new TraitEntry(KIND_RULE,0,editor(),"[接法] "+label+" · "+from,
                    effect+summary(rows),false,from));
        }
        boolean edit(Focus f,String request) {
            String prefix=editor()+"/";
            if (!request.equals(prefix+"0") && !request.equals(prefix+"1")) return false;
            var next=state.copy();
            set(HitEffects.read(next),request.endsWith("/1"));
            if (grants==null) {
                ToolRatings.updatePaper(f.stack(),key,next);
                return true;
            }
            var updated=grants.copy();
            updated.put(key,next);
            return MiningGrants.store(f,updated);
        }
    }

    private static boolean hasDirection(Part kind,ListTag frame) {
        for (int i=0;i<frame.size();i++) {
            var row=frame.getCompound(i);
            if (kind==Part.MOTION) {
                if (row.getDouble("x")!=0 || row.getDouble("y")!=0 || row.getDouble("z")!=0) return true;
            } else if (!row.getBoolean("vertical")) return true;
        }
        return false;
    }

    private static void option(List<Option> options,String key,CompoundTag state,CompoundTag grants) {
        var part=Part.parse(key);
        if (!supports(part) || ItemPowerActivation.inUse(state) || PulseRuns.tail(key)) return;
        var rows=HitEffects.read(state);
        if (rows.isEmpty() || !HitEffects.valid(part.channel(),rows)) return;
        var kind=part.channel();
        if ((kind==Part.MOTION || kind==Part.USE_PUSH || kind==Part.KNOCKBACK) && !reversed(rows)
                && !HeldWaves.anyFrame(rows,frame->hasDirection(kind,frame))) return;
        options.add(new Option(part,key,state,grants));
    }

    private static List<Option> options(Focus f) {
        var result=new java.util.ArrayList<Option>();
        if (f.item() && f.stack().getCount()==1) {
            String key=ConceptRules.key(f.stack());
            if (key.startsWith(ToolRatings.PREFIX)) option(result,key.substring(ToolRatings.PREFIX.length()),
                    ConceptRules.data(f.stack()).getCompound(ToolRatings.PAYLOAD),null);
        }
        var grants=MiningGrants.read(f);
        if (grants!=null) for (var key:grants.getAllKeys()) option(result,key,grants.getCompound(key),grants);
        return result;
    }

    static void list(Focus f,List<TraitEntry> entries) {
        for (var option:options(f)) option.list(entries);
    }

    static boolean configure(Focus f,String request) {
        if (!request.contains(EDITOR)) return false;
        for (var option:options(f)) if (option.edit(f,request)) return true;
        return false;
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.WeakHashMap;

/** Measure output intervals inside a single uninterrupted use. A pulse is the
 * entire matching output of one callback, including simultaneous projectiles.
 * Never infer an interval from two different players or two presses. */
final class HeldPulse {
    private static final String FIRST="above$firstTick", PERIOD="above$period";
    private static final WeakHashMap<LivingEntity,HeldPulse> SESSIONS=new WeakHashMap<>();
    private final WeakReference<ItemStack> stack;
    private final HashMap<String,HeldWaves> beats=new HashMap<>();
    private final String profile;
    private int elapsed=-1;

    private HeldPulse(ItemStack stack,String profile) {
        this.stack=new WeakReference<>(stack);
        this.profile=profile;
    }

    // Default mode also needs its own suffix. A bare resource id would
    // suppress every mode on the original stack.
    static String suffix(String profile) {
        return "@held"+ReleaseSamples.mode(profile);
    }

    static void reset(LivingEntity actor) {
        if (actor instanceof ServerPlayer) SESSIONS.remove(actor);
    }

    static HeldPulse tick(LivingEntity actor,ItemStack stack,String profile,int elapsed) {
        var session=SESSIONS.get(actor);
        if (session==null || session.stack.get()!=stack || elapsed<=session.elapsed || !profile.equals(session.profile)) {
            session=new HeldPulse(stack,profile);
            SESSIONS.put(actor,session);
        }
        session.elapsed=elapsed;
        return session;
    }

    static String current(ItemStack stack,LivingEntity actor,String profile) {
        var source=AbilitySource.current(actor);
        int time=source==null ? -1 : source.heldTicks(stack);
        return suffix(profile)+(time<0 ? "" : "!"+time);
    }

    void stamp(Part channel,CompoundTag group,CompoundTag last) {
        var item=stack.get();
        if (item==null || group==null || group.isEmpty()) return;
        var part=switch (channel) {
            case SPAWN -> Part.HOLD_SHOT;
            case MOTION -> Part.HOLD_MOTION;
            case STATUS -> Part.HOLD_STATUS;
            case USE_DAMAGE -> Part.HOLD_DAMAGE;
            case USE_PUSH -> Part.HOLD_PUSH;
            case USE_FIRE -> Part.HOLD_FIRE;
            case HEAL -> Part.HOLD_HEAL;
            case USE_BLINK -> Part.HOLD_BLINK;
            case USE_WEAR -> Part.HOLD_WEAR;
            case USE_COOLDOWN -> Part.HOLD_COOLDOWN;
            case SOUND -> Part.HOLD_SOUND;
            case PARTICLE -> Part.HOLD_PARTICLE;
            default -> throw new IllegalArgumentException(channel.name);
        };
        var holes=part.missing(item) ? ConceptRules.data(item).getCompound(part.field) : null;
        var prior=last==null ? new CompoundTag() : last.getCompound(channel.name);
        for (var id:java.util.List.copyOf(group.getAllKeys())) {
            var rows=group.getList(id,Tag.TAG_COMPOUND);
            if (rows.isEmpty()) continue;
            // A partly cut demonstration cannot replace the original timeline.
            if (holes!=null && HeldWaves.split(holes,id+suffix(UseEmissions.key(item,part)))) {
                group.remove(id);
                continue;
            }
            var track=beats.computeIfAbsent(channel.name+"/"+id,k->new HeldWaves());
            int budget=channel==Part.SPAWN ? HitSpawns.MAX_FORMATION_BYTES : UseHistory.MAX_BYTES;
            group.put(id,track.record(elapsed,rows,prior.getList(id,Tag.TAG_COMPOUND),budget));
        }
    }

    static String describe(ListTag rows) {
        var sample=rows.getCompound(0);
        String pattern=HeldWaves.describe(sample);
        if (!pattern.isEmpty()) return pattern;
        if (HeldWaves.tick(ReleaseSamples.selected(rows))>=0) return "单独发动这一波，无需蓄力。";
        int start=sample.getInt(FIRST);
        int period=sample.getInt(PERIOD);
        return (start>0 ? "按住 "+start+" 刻后" : "按下即")+"触发"
                +(period>0 ? "，每 "+period+" 刻重复一次。" : "一次，尚未测到重复间隔。");
    }
}

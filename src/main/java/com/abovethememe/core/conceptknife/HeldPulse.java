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
    private final HashMap<String,Beat> beats=new HashMap<>();
    private final String profile;
    private int elapsed=-1;

    private record Beat(int first,int last) {}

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

    // Keep a compact interval per output, not one saved row per use tick.
    // A later tap must not erase a repeat interval already measured.
    void stamp(Part channel,CompoundTag group,CompoundTag last) {
        if (group==null || group.isEmpty()) return;
        for (var id:group.getAllKeys()) {
            var rows=group.getList(id,Tag.TAG_COMPOUND);
            if (rows.isEmpty()) continue;
            var first=rows.getCompound(0);
            var key=channel.name+"/"+id;
            var previous=beats.get(key);
            int start=previous==null ? elapsed : previous.first;
            int period=0;
            if (previous!=null) period=elapsed-previous.last;
            else if (last!=null) {
                var older=last.getCompound(channel.name).getList(id,Tag.TAG_COMPOUND);
                if (!older.isEmpty() && older.getCompound(0).getInt(FIRST)==start)
                    period=older.getCompound(0).getInt(PERIOD);
            }
            first.putInt(FIRST,start);
            first.putInt(PERIOD,period);
            beats.put(key,new Beat(start,elapsed));
        }
    }

    static void copy(ListTag rows,ListTag ref) {
        var first=rows.getCompound(0);
        var out=ref.getCompound(0);
        out.putInt(FIRST,first.getInt(FIRST));
        out.putInt(PERIOD,first.getInt(PERIOD));
    }

    static boolean due(CompoundTag state,int elapsed) {
        var rows=HitEffects.read(state);
        if (rows.isEmpty()) return false;
        var first=rows.getCompound(0);
        int start=first.getInt(FIRST);
        int period=first.getInt(PERIOD);
        return elapsed==start || start>=0 && elapsed>start && period>0 && (elapsed-start)%period==0;
    }

    static String describe(ListTag rows) {
        var sample=rows.getCompound(0);
        int start=sample.getInt(FIRST);
        int period=sample.getInt(PERIOD);
        return (start>0 ? "按住 "+start+" 刻后" : "按下即")+"触发"
                +(period>0 ? "，每 "+period+" 刻重复一次。" : "一次，尚未测到重复间隔。");
    }
}

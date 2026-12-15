package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;

/** One stream per resource, per actor, per uninterrupted hand use. The timeline
 * uses absolute use ticks, not world time. Repeated payloads share one frame. */
final class HeldWaves {
    private static final String TIMES="above$pulses", FRAMES="above$frames", EXTRA="above$variants";
    private static final String RHYTHM="above$rhythm", PHRASE="above$phrase";
    private static final String FIRST="above$firstTick", PERIOD="above$period";
    private final IntArrayList ticks=new IntArrayList(), frames=new IntArrayList();
    private final ListTag variants=new ListTag();
    private final HashMap<ListTag,Integer> ids=new HashMap<>();
    private ListTag initial;
    private boolean full;

    // Length of the shortest prefix explaining all observed values. A partial
    // final cycle counts: gaps 1,4,1,4,1 predict 4 next. Payload and gap
    // cycles can differ (e.g. alternating thrust at a constant rate).
    private static int cycle(int[] values,boolean gaps) {
        int n=gaps ? values.length-1 : values.length;
        if (n<=1) return n;
        int[] prefix=new int[n];
        for (int i=1;i<n;i++) {
            int j=prefix[i-1];
            int value=gaps ? values[i+1]-values[i] : values[i];
            while (j>0 && value!=(gaps ? values[j+1]-values[j] : values[j])) j=prefix[j-1];
            if (value==(gaps ? values[j+1]-values[j] : values[j])) j++;
            prefix[i]=j;
        }
        return n-prefix[n-1];
    }

    // Reuse the existing sample budgets. Once the recording is full keep the
    // complete playable prefix. Never replace it with a truncated volley.
    ListTag record(int time,ListTag rows,ListTag older,int budget) {
        if (full) return older;
        Integer index=ids.get(rows);
        if (index==null) {
            index=ids.size();
            ids.put(rows,index);
            if (index==0) initial=rows;
            else variants.add(rows);
        }
        ticks.add(time);
        frames.add(index.intValue());
        if (!older.isEmpty()) {
            var old=older.getCompound(0);
            if (old.getInt(FIRST)==ticks.getInt(0) && (old.getIntArray(TIMES).length>ticks.size()
                    || ticks.size()==1 && old.getInt(PERIOD)>0)) return older;
        }
        var result=initial.copy();
        var first=result.getCompound(0);
        first.putInt(FIRST,ticks.getInt(0));
        first.putInt(PERIOD,ticks.size()>1 ? ticks.getInt(1)-ticks.getInt(0) : 0);
        if (ticks.size()>1) {
            int[] at=ticks.toIntArray();
            first.putIntArray(TIMES,at);
            first.putInt(RHYTHM,cycle(at,true));
            if (!variants.isEmpty()) {
                int[] sequence=frames.toIntArray();
                first.putIntArray(FRAMES,sequence);
                first.putInt(PHRASE,cycle(sequence,false));
                first.put(EXTRA,variants.copy());
            }
        }
        if (result.sizeInBytes()<=budget) return result;
        full=true;
        return older.isEmpty() ? rows : older;
    }

    static ListTag freeze(ServerLevel level,ListTag rows) {
        var clean=plain(rows);
        var ref=HitSpawns.freeze(level,clean);
        var first=rows.getCompound(0);
        var out=ref.getCompound(0);
        for (var name:new String[]{FIRST,PERIOD,TIMES,FRAMES,RHYTHM,PHRASE})
            if (first.contains(name)) out.put(name,first.get(name).copy());
        var variants=first.getList(EXTRA,Tag.TAG_LIST);
        if (!variants.isEmpty()) {
            var extra=new ListTag();
            for (int i=0;i<variants.size();i++) extra.add(HitSpawns.freeze(level,variants.getList(i)));
            out.put(EXTRA,extra);
        }
        return ref;
    }

    private static ListTag plain(ListTag rows) {
        var result=new ListTag();
        var first=new CompoundTag();
        for (String name:rows.getCompound(0).getAllKeys()) {
            switch (name) {
                case FIRST, PERIOD, TIMES, FRAMES, EXTRA, RHYTHM, PHRASE, CUTS, ImpactFlip.EXCEPTIONS -> {}
                default -> first.put(name,rows.getCompound(0).get(name).copy());
            }
        }
        result.add(first);
        for (int i=1;i<rows.size();i++) result.add(rows.getCompound(i).copy());
        return result;
    }

    private static ListTag at(ListTag rows,long ordinal) {
        var variant=variant(rows,ordinal);
        var first=rows.getCompound(0);
        if (!ImpactFlip.reversed(rows) && !first.contains(ImpactFlip.EXCEPTIONS)) return variant;
        int[] times=first.getIntArray(TIMES);
        return ImpactFlip.frame(rows,variant,ordinal<times.length ? times[(int)ordinal] : -1);
    }

    private static ListTag variant(ListTag rows,long ordinal) {
        var first=rows.getCompound(0);
        var frames=first.getIntArray(FRAMES);
        if (frames.length==0) return rows;
        int repeat=first.getInt(PHRASE);
        if (repeat<=0 || repeat>frames.length) return null;
        int index=frames[(int)(ordinal%repeat)];
        if (index==0) return rows;
        var extra=first.getList(EXTRA,Tag.TAG_LIST);
        return index>0 && index<=extra.size() ? extra.getList(index-1) : null;
    }

    private static final String CUTS="above$missingPulses";

    static int[] times(ListTag rows) {
        return rows.isEmpty() ? new int[0] : rows.getCompound(0).getIntArray(TIMES);
    }

    static CompoundTag holes(ListTag rows) {
        return rows.isEmpty() ? new CompoundTag() : rows.getCompound(0).getCompound(CUTS);
    }

    static void change(ListTag rows,int tick,java.util.UUID origin) {
        var cuts=holes(rows);
        String at=Integer.toString(tick);
        if (origin==null) cuts.remove(at);
        else cuts.putUUID(at,origin);
        if (cuts.isEmpty()) rows.getCompound(0).remove(CUTS);
        else rows.getCompound(0).put(CUTS,cuts);
    }

    // A discrete trigger uses the first remaining pulse, including after
    // the original first pulse has been moved to a different carrier.
    static ListTag once(ListTag rows) {
        if (rows.isEmpty()) return rows;
        if (!rows.getCompound(0).contains(CUTS))
            return rows.getCompound(0).contains(ImpactFlip.EXCEPTIONS) ? at(rows,0) : rows;
        int[] times=times(rows);
        var missing=holes(rows);
        for (int i=0;i<times.length;i++)
            if (!missing.hasUUID(Integer.toString(times[i]))) return at(rows,i);
        return null;
    }

    static ListTag due(ListTag rows,int elapsed) {
        if (rows.isEmpty()) return null;
        var first=rows.getCompound(0);
        int[] times=first.getIntArray(TIMES);
        if (first.contains(CUTS) && holes(rows).hasUUID(Integer.toString(elapsed))) return null;
        if (times.length<2) {
            // 0.17.21 sheets and single observations.
            int start=first.getInt(FIRST),period=first.getInt(PERIOD);
            return elapsed==start || start>=0 && elapsed>start && period>0 && (elapsed-start)%period==0 ? rows : null;
        }
        if (elapsed<times[0]) return null;
        if (elapsed<=times[times.length-1]) {
            int ordinal=Arrays.binarySearch(times,elapsed);
            return ordinal<0 ? null : at(rows,ordinal);
        }
        int count=first.getInt(RHYTHM);
        if (count<=0 || count>=times.length || times[0]<0) return null;
        int span=times[count]-times[0];
        if (span<=0) return null;
        int local=elapsed-times[0];
        int ordinal=Arrays.binarySearch(times,0,count,times[0]+local%span);
        return ordinal<0 ? null : at(rows,(long)(local/span)*count+ordinal);
    }

    static int tick(String slot) {
        int split=slot.lastIndexOf('!');
        if (split<0) return -1;
        try { return Integer.parseInt(slot.substring(split+1)); }
        catch (NumberFormatException invalid) { return -1; }
    }

    // Inspect stored variants only once. A held action can start by stopping
    // the user and acquire an actual direction on a later pulse.
    static boolean anyFrame(ListTag rows,java.util.function.Predicate<ListTag> test) {
        if (rows.isEmpty()) return false;
        if (test.test(rows)) return true;
        var variants=rows.getCompound(0).getList(EXTRA,Tag.TAG_LIST);
        for (int i=0;i<variants.size();i++) if (test.test(variants.getList(i))) return true;
        return false;
    }

    static ListTag select(ListTag rows,int time) {
        if (rows.isEmpty()) return null;
        int index=Arrays.binarySearch(rows.getCompound(0).getIntArray(TIMES),time);
        if (index<0) return null;
        var frame=at(rows,index);
        return frame==null ? null : plain(frame);
    }

    // Preserve the original tick of an isolated, one-use frame without
    // duplicating the entire stream and all its variants on each cut.
    static ListTag isolated(ListTag rows,int time) {
        var frame=select(rows,time);
        if (frame!=null) frame.getCompound(0).putIntArray(TIMES,new int[]{time});
        return frame;
    }

    static Set<String> slots(CompoundTag sample,ItemStack stack,Part part,String suffix) {
        var choices=new LinkedHashSet<String>();
        var holes=part.missing(stack) ? ConceptRules.data(stack).getCompound(part.field) : new CompoundTag();
        for (var id:new java.util.TreeSet<>(sample.getAllKeys())) {
            String whole=id+suffix;
            if (holes.hasUUID(whole)) {
                choices.add(whole);
                continue;
            }
            if (!split(holes,whole)) choices.add(whole);
            var rows=sample.getList(id,Tag.TAG_COMPOUND);
            if (!rows.isEmpty()) for (int t:rows.getCompound(0).getIntArray(TIMES)) choices.add(whole+"!"+t);
        }
        for (var slot:holes.getAllKeys()) {
            if (slot.endsWith(suffix) || slot.contains(suffix+"!")) choices.add(slot);
        }
        return choices;
    }

    static boolean split(CompoundTag holes,String whole) {
        if (holes==null || holes.isEmpty()) return false;
        String prefix=whole+"!";
        for (var key:holes.getAllKeys()) if (key.startsWith(prefix) && holes.hasUUID(key)) return true;
        return false;
    }

    static String describe(CompoundTag first) {
        var times=first.getIntArray(TIMES);
        if (times.length<2) return "";
        var text=new StringBuilder();
        if (first.contains(CUTS)) text.append("已切走 ").append(first.getCompound(CUTS).size()).append(" 波。");
        text.append("实测第 ");
        for (int i=0;i<times.length && i<8;i++) {
            if (i>0) text.append("、");
            text.append(times[i]);
        }
        return text.append(times.length>8 ? "… 刻" : " 刻").append("，共 ").append(times.length)
                .append(" 波。默认按住循环，解构整段纸或载体可切换为整轮连发或截留。").toString();
    }
}

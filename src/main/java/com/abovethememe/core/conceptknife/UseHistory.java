package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** Last distinct uses of one gesture, newest first. Legacy readers still see the latest sample at the root. */
final class UseHistory {
    private UseHistory() {}

    private static final String EARLIER="Earlier";
    private static final int LIMIT=4;
    static final int MAX_BYTES=8192;

    static List<CompoundTag> examples(CompoundTag current) {
        if (current==null) return List.of();
        var out=new ArrayList<CompoundTag>(LIMIT);
        out.add(current);
        var more=current.getList(EARLIER,Tag.TAG_COMPOUND);
        for (int i=0;i<more.size() && out.size()<LIMIT;i++) out.add(more.getCompound(i));
        return out;
    }

    private static CompoundTag one(CompoundTag sample) {
        var copy=sample.copy();
        copy.remove(EARLIER);
        return copy;
    }

    // A nearby summon is not proof of an action, and must not change its identity.
    private static CompoundTag signature(CompoundTag sample) {
        var copy=one(sample);
        copy.remove("Samples");
        copy.remove("Accompany");
        return copy;
    }

    static void merge(CompoundTag last,CompoundTag fresh) {
        var signature=signature(fresh);
        var earlier=new ListTag();
        int repeats=1;
        for (var candidate:examples(last)) {
            if (signature.equals(signature(candidate))) {
                repeats=Math.min(999,1+Math.min(999,candidate.getInt("Samples")));
            } else if (earlier.size()<LIMIT-1) earlier.add(one(candidate));
        }
        fresh.putInt("Samples",repeats);
        if (earlier.isEmpty()) return;
        fresh.put(EARLIER,earlier);
        while (!earlier.isEmpty() && fresh.sizeInBytes()>MAX_BYTES) earlier.remove(earlier.size()-1);
        if (earlier.isEmpty()) fresh.remove(EARLIER);
    }

    /** Compare only the bounded facts measured by both callbacks. A matching cost cannot excuse a missing result. */
    static String compare(CompoundTag original,CompoundTag actual) {
        if (original==null || actual==null) return "";
        var sig=signature(actual);
        for (var candidate:examples(original)) {
            if (!signature(candidate).equals(sig)) continue;
            if (sig.contains("Output")) return "结果相符";
            if (sig.contains("Wear") && sig.contains("Cooldown")) return "扣费与冷却相符，实效待核";
        }
        return "";
    }

    static String alternate(CompoundTag note) {
        var text=new StringBuilder("另一次 · ");
        if (note.getBoolean("Offhand")) text.append("副手");
        if (note.getBoolean("Crouch")) text.append("潜行");
        if (note.contains("Hold")) text.append("按住 ").append(note.getInt("Hold")).append(" 刻 · ");
        if (note.contains("Target")) text.append(note.getString("Target")).append(" → ");
        if (note.contains("Output")) text.append(note.getString("Output"));
        if (note.getInt("Shots")>1) text.append(" ×").append(note.getInt("Shots"));
        if (note.contains("Wear")) text.append(" 耐久 -").append(note.getInt("Wear"));
        if (note.contains("Cost")) text.append(" 消耗 ").append(note.getInt("Cost")).append(" 件");
        if (note.contains("Supply")) text.append(" 减少 ").append(note.getString("Supply"));
        if (note.contains("Cooldown")) text.append(" 冷却 ").append(note.getInt("Cooldown")).append(" 刻");
        return text.append(" · 实测×").append(note.getInt("Samples")).toString();
    }
}

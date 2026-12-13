package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Half identifiers live in the skill parameter so learning, recutting and
 * placing a sheet cannot lose them. Only outstanding pairs occupy save data. */
final class SkillPairBook {
    private static final int LIMIT = 16384;
    private final Runnable dirty;
    private final Map<String, Pair> pairs = new HashMap<>();

    SkillPairBook(Runnable dirty) { this.dirty=dirty; }

    static final class Pair {
        final String original, source, parameter;
        private long cueReady, effectReady;
        private boolean casting;

        Pair(String original, String source, String id) {
            this.original=original;
            this.source=source;
            String[] parts=original.split("\\|",3);
            this.parameter=parts[0]+"/"+parts[1]+"!"+id;
        }

        String key(boolean cues) {
            return (cues ? SkillChannels.FORM : SkillChannels.EFFECT)+"|"+parameter
                    +(cues ? "|声画 · " : "|实效 · ")+original.split("\\|",3)[2];
        }

        long remaining(long now) { return Math.max(cueReady,effectReady)-now; }
    }

    static String plain(String param) {
        int mark=param.lastIndexOf('!');
        return mark<0 ? param : param.substring(0,mark);
    }

    static String serial(String param) {
        int mark=param.lastIndexOf('!');
        return mark<0 ? "" : param.substring(mark+1);
    }

    Pair create(String original,String source) {
        if (pairs.size()>=LIMIT || original.length()>480 || source.length()>512) return null;
        String id=UUID.randomUUID().toString();
        var result=new Pair(original,source,id);
        pairs.put(id,result);
        dirty.run();
        return result;
    }

    private Pair find(String param) {
        var match=pairs.get(serial(param));
        return match!=null && match.parameter.equals(param) ? match : null;
    }

    boolean valid(String key) {
        String[] parts=key.split("\\|",3);
        if (parts.length!=3 || !SkillChannels.split(parts[0]) || !parts[1].contains("!")) return true;
        var pair=find(parts[1]);
        return pair!=null && pair.key(SkillChannels.FORM.equals(parts[0])).equals(key);
    }

    Pair match(String first,String second) {
        var parts=first.split("\\|",3);
        if (parts.length!=3 || !SkillChannels.split(parts[0])) return null;
        var pair=find(parts[1]);
        boolean cues=SkillChannels.FORM.equals(parts[0]);
        return pair!=null && !pair.casting && pair.key(cues).equals(first) && pair.key(!cues).equals(second) ? pair : null;
    }

    boolean consume(Pair pair, long now) {
        if (pair.casting || pair.remaining(now)>0 || !pairs.remove(serial(pair.parameter),pair)) return false;
        dirty.run();
        return true;
    }

    static boolean cast(ServerLevel level, String param, boolean cues, int cooldown, BooleanSupplier action) {
        if (!param.contains("!")) return action.getAsBoolean(); // Legacy sheets remain independently usable.
        SkillPairBook book=SkillLedger.get(level.getServer());
        Pair pair=book.find(param);
        long now=level.getGameTime();
        if (pair==null || pair.casting || now<(cues ? pair.cueReady : pair.effectReady)) return false;
        pair.casting=true;
        try {
            if (!action.getAsBoolean()) return false;
            if (cues) pair.cueReady=now+cooldown;
            else pair.effectReady=now+cooldown;
            book.dirty.run();
            return true;
        } finally {
            pair.casting=false;
        }
    }

    CompoundTag write(CompoundTag data) {
        var rows=new ListTag();
        pairs.forEach((id,pair)->{
            var row=new CompoundTag();
            row.putString("id",id);
            row.putString("skill",pair.original);
            row.putString("source",pair.source);
            row.putLong("cueReady",pair.cueReady);
            row.putLong("effectReady",pair.effectReady);
            rows.add(row);
        });
        data.put("pairs",rows);
        return data;
    }

    void read(CompoundTag data) {
        pairs.clear();
        for (var item:data.getList("pairs",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)item;
            String id=row.getString("id"), skill=row.getString("skill"), source=row.getString("source");
            if (id.length()!=36 || skill.length()>480 || source.length()>512 || skill.split("\\|",3).length!=3) continue;
            var pair=new Pair(skill,source,id);
            pair.cueReady=row.getLong("cueReady");
            pair.effectReady=row.getLong("effectReady");
            pairs.putIfAbsent(id,pair);
            if (pairs.size()>=LIMIT) break;
        }
    }
}

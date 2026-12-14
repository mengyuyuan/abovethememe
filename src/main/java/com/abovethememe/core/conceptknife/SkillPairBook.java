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
        private String tracks="";
        private long soundReady, particlesReady;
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

        String trackParam(boolean sound) {
            // Identify the dragon dependency on both sides without copying its damage onto a track.
            String source=parameter.startsWith("dragon_breath/") ? plain(parameter)+"/" : "";
            return (sound ? "sound/" : "particles/")+source+tracks+"!"+serial(parameter);
        }

        String trackKey(boolean sound) {
            return SkillChannels.FORM+"|"+trackParam(sound)
                    +(sound ? "|声音 · " : "|粒子 · ")+original.split("\\|",3)[2];
        }

        private boolean allows(String spec,boolean cues) {
            if (!cues || tracks.isEmpty()) return key(cues).equals(spec);
            return trackKey(true).equals(spec) || trackKey(false).equals(spec);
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
        var pair=pairs.get(serial(parts[1]));
        return pair!=null && pair.allows(key,SkillChannels.FORM.equals(parts[0]));
    }

    Pair match(String first,String second) {
        var parts=first.split("\\|",3);
        if (parts.length!=3 || !SkillChannels.split(parts[0])) return null;
        var pair=find(parts[1]);
        boolean cues=SkillChannels.FORM.equals(parts[0]);
        return pair!=null && pair.tracks.isEmpty() && !pair.casting && pair.key(cues).equals(first) && pair.key(!cues).equals(second) ? pair : null;
    }

    Pair composite(String key) {
        String[] parts=key.split("\\|",3);
        if (parts.length!=3 || !SkillChannels.FORM.equals(parts[0])) return null;
        Pair pair=find(parts[1]);
        return pair!=null && !pair.casting && pair.tracks.isEmpty() && pair.key(true).equals(key) ? pair : null;
    }

    boolean separate(Pair pair) {
        if (pair==null || composite(pair.key(true))!=pair) return false;
        pair.tracks=UUID.randomUUID().toString();
        pair.soundReady=pair.particlesReady=pair.cueReady;
        dirty.run();
        return true;
    }

    Pair tracks(String first,String second) {
        String[] parts=first.split("\\|",3);
        if (parts.length!=3) return null;
        Pair pair=pairs.get(serial(parts[1]));
        if (pair==null || pair.tracks.isEmpty() || pair.casting) return null;
        boolean sound=first.equals(pair.trackKey(true));
        return first.equals(pair.trackKey(sound)) && second.equals(pair.trackKey(!sound)) ? pair : null;
    }

    boolean reunite(Pair pair) {
        if (pair.tracks.isEmpty() || pair.casting || find(pair.parameter)!=pair) return false;
        // Rejoining does not erase the outstanding cost of either component.
        pair.cueReady=Math.max(pair.soundReady,pair.particlesReady);
        pair.tracks="";
        dirty.run();
        return true;
    }

    boolean playTrack(String param,boolean sound,long now,int cooldown,java.util.function.Predicate<String> play) {
        var pair=pairs.get(serial(param));
        if (pair==null || pair.casting || pair.tracks.isEmpty() || !pair.trackParam(sound).equals(param)
                || now<(sound ? pair.soundReady : pair.particlesReady)) return false;
        pair.casting=true;
        try {
            if (!play.test(plain(pair.parameter))) return false;
            if (sound) pair.soundReady=now+cooldown;
            else pair.particlesReady=now+cooldown;
            dirty.run();
            return true;
        } finally {
            pair.casting=false;
        }
    }

    boolean consume(Pair pair, long now) {
        if (!pair.tracks.isEmpty() || pair.casting || pair.remaining(now)>0 || !pairs.remove(serial(pair.parameter),pair)) return false;
        dirty.run();
        return true;
    }

    static boolean cast(ServerLevel level, String param, boolean cues, int cooldown, BooleanSupplier action) {
        if (!param.contains("!")) return action.getAsBoolean(); // Legacy sheets remain independently usable.
        SkillPairBook book=SkillLedger.get(level.getServer());
        Pair pair=book.find(param);
        long now=level.getGameTime();
        if (pair==null || pair.casting || (cues && !pair.tracks.isEmpty()) || now<(cues ? pair.cueReady : pair.effectReady)) return false;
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
            if (!pair.tracks.isEmpty()) {
                row.putString("tracks",pair.tracks);
                row.putLong("soundReady",pair.soundReady);
                row.putLong("particlesReady",pair.particlesReady);
            }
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
            if (row.getString("tracks").length()==36) {
                pair.tracks=row.getString("tracks");
                pair.soundReady=row.getLong("soundReady");
                pair.particlesReady=row.getLong("particlesReady");
            }
            pairs.putIfAbsent(id,pair);
            if (pairs.size()>=LIMIT) break;
        }
    }
}

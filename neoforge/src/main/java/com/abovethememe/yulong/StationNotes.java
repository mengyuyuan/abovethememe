package com.abovethememe.yulong;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Shared, plain-text handovers. Personal evidence and inventory contents never enter this file. */
public final class StationNotes extends SavedData {
    private static final String DATA_NAME="abovethememe_field_notes";
    private final CompoundTag pages=new CompoundTag();
    private static final int PAGE_SIZE=6;

    static StationNotes get(ServerLevel level) {
        var overworld=level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(StationNotes::new, (tag, provider) -> StationNotes.load(tag)), DATA_NAME);
    }

    static StationNotes load(CompoundTag tag) {
        var data=new StationNotes();
        for(String id:FieldLog.TOPICS) if(tag.contains(id)) data.pages.put(id,tag.getList(id,10).copy());
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        return tag.merge(pages);
    }

    public static String clean(String input) {
        var out=new StringBuilder();
        for(int i=0;i<input.length() && out.length()<FieldLog.NOTE_LENGTH;) {
            int c=input.codePointAt(i);
            i+=Character.charCount(c);
            if(Character.isISOControl(c) || Character.getType(c)==Character.FORMAT || c==167
                    || Character.isSurrogate((char)c) && c<=0xffff || Character.isSpaceChar(c)) c=' ';
            if(c==' ' && (out.length()==0 || out.charAt(out.length()-1)==' ')) continue;
            if(out.length()+Character.charCount(c)>FieldLog.NOTE_LENGTH) break;
            out.appendCodePoint(c);
        }
        return out.toString().strip();
    }

    boolean submit(ServerPlayer author,String id,String text,String when) {
        String note=clean(text);
        if(note.isEmpty() || !FieldLog.TOPICS.contains(id)) return false;
        var entries=pages.getList(id,10);
        String uid=author.getUUID().toString();
        var next=new ListTag();
        var line=new CompoundTag();
        line.putString("Key",uid);
        line.putString("By",clean(author.getGameProfile().getName()));
        line.putString("Text",note);
        line.putString("At",when);
        next.add(line);
        for(int i=0;i<entries.size() && next.size()<PAGE_SIZE;i++) {
            var prior=entries.getCompound(i);
            if(!uid.equals(prior.getString("Key"))) next.add(prior);
        }
        pages.put(id,next);
        setDirty();
        return true;
    }

    ListTag read(String id) {
        var out=new ListTag();
        var entries=pages.getList(id,10);
        for(int i=0;i<entries.size() && i<PAGE_SIZE;i++) {
            var src=entries.getCompound(i);
            var line=new CompoundTag();
            line.putString("By",clean(src.getString("By")));
            line.putString("Text",clean(src.getString("Text")));
            line.putString("At",clean(src.getString("At")));
            out.add(line);
        }
        return out;
    }
}

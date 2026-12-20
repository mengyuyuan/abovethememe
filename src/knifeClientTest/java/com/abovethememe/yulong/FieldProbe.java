package com.abovethememe.yulong;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

public final class FieldProbe {
    public static boolean pinned(net.minecraft.server.level.ServerPlayer player,java.util.UUID id) {
        var data=Xiaoshi.record(player).getCompound(FieldLog.FILE).getCompound("Illustrations");
        if(id==null) return data.isEmpty();
        return data.size()==1 && data.getString("memory_camera").equals(id.toString());
    }

    public static String read(ServerLevel level,String expected) {
        var notes=StationNotes.load(StationNotes.get(level).save(new CompoundTag()));
        var page=notes.read("concept_knife");
        if (page.size()!=1 || !notes.read("author_brush").isEmpty()) return "wrong topic";
        var entry=page.getCompound(0);
        if (entry.size()!=3 || entry.contains("Key") || entry.contains("Personal")) return "private data in reply";
        if (!expected.equals(entry.getString("Text"))) return "bad text";
        return "ok";
    }
}

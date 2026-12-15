package com.abovethememe.photo;

import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;

/** A pen edits one live relationship at a time. Historical actors are never listed here. */
final class PhotoManuscript {
    private static final String KEEP="OobPhotoPenHold";
    static boolean kept(ServerPlayer guest,Photo f) {
        var d=guest.getPersistentData();
        return d.hasUUID(KEEP) && f.id.equals(d.getUUID(KEEP));
    }
    static void clear(ServerPlayer guest) { guest.getPersistentData().remove(KEEP); }

    static void use(Photos m,ServerPlayer writer,Photo f,String op,CompoundTag request) {
        if (f.flat() || !writer.isHolding(ModItems.AUTHOR_BRUSH.get()) || m.studio()==null ||
                !RealityLogRewriter.hasPermission(m.server,writer)) return;
        if (!op.equals("roster") && request.hasUUID("Guest")) {
            var guest=m.server.getPlayerList().getPlayer(request.getUUID("Guest"));
            if (guest==null || m.inside(guest)!=f) return;
            if (op.equals("returnGuest")) {
                if (writer.level()!=m.studio()) { f.exit=writer.position(); f.exitLevel=writer.serverLevel(); }
                m.leave(guest,f);
                if (guest.level()==m.studio()) return;
            } else if (op.equals("keepGuest")) {
                if (kept(guest,f)) clear(guest);
                else guest.getPersistentData().putUUID(KEEP,f.id);
            }
        }
        var data=new CompoundTag();
        data.putUUID("Id",f.id);
        if (request.contains("Frame")) data.putInt("Frame",request.getInt("Frame"));
        if (request.contains("Mount")) data.putLong("Mount",request.getLong("Mount"));
        ListTag rows=new ListTag();
        for (var guest:m.studio().players()) {
            if (m.inside(guest)!=f) continue;
            var row=new CompoundTag();
            row.putUUID("Guest",guest.getUUID());
            row.putString("Name",guest.getGameProfile().getName());
            row.putBoolean("Keep",kept(guest,f));
            rows.add(row);
        }
        data.put("People",rows);
        PhotoActions.send(writer,"roster",data);
    }
}

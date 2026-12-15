package com.abovethememe.photo;

import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;

/** Shared list of live relationships. Never expose or move historical actors. */
final class PhotoManuscript {
    private static final String KEEP="OobPhotoPenHold";
    static boolean kept(ServerPlayer guest,Photo f) {
        var d=guest.getPersistentData();
        return d.hasUUID(KEEP) && f.id.equals(d.getUUID(KEEP));
    }
    static void clear(ServerPlayer guest) { guest.getPersistentData().remove(KEEP); }

    static void use(Photos m,ServerPlayer writer,Photo f,String op,CompoundTag request,PhotoExits.Point door) {
        if (f.flat() || m.studio()==null) return;
        boolean blade=op.equals("bladeRoster") || op.equals("cutGuest");
        if (blade) {
            if (!PhotoCuts.armed(writer)) return;
        } else if (!writer.isHolding(ModItems.AUTHOR_BRUSH.get()) || !RealityLogRewriter.hasPermission(m.server,writer)) return;
        if (!op.equals("roster") && !op.equals("bladeRoster") && request.hasUUID("Guest")) {
            var guest=m.server.getPlayerList().getPlayer(request.getUUID("Guest"));
            if (guest==null || m.inside(guest)!=f) {
                Photos.message(writer,"这个人已经离开相片");
            } else if (op.equals("cutGuest")) {
                var paper=PhotoCuts.pull(m,f,guest,door);
                if (!paper.isEmpty()) {
                    if (!writer.getInventory().add(paper)) writer.drop(paper,false);
                    writer.containerMenu.broadcastChanges();
                    com.abovethememe.core.conceptknife.ConceptSight.sound(writer.serverLevel(),writer.blockPosition(),
                            net.minecraft.sounds.SoundEvents.AMETHYST_CLUSTER_BREAK,net.minecraft.sounds.SoundSource.PLAYERS,.75f,1.2f);
                }
            } else if (op.equals("returnGuest")) {
                m.leave(guest,f,guest.getPersistentData().getBoolean("OobTaken")?door:null);
            } else if (op.equals("keepGuest")) {
                if (kept(guest,f)) clear(guest);
                else guest.getPersistentData().putUUID(KEEP,f.id);
            }
        }
        var data=new CompoundTag();
        if (door==null && m.inside(writer)!=f) return;
        data.putUUID("Id",f.id);
        data.putBoolean("Knife",blade);
        data.putString("Title",f.data.getString("Title"));
        data.putInt("Page",request.getInt("Page"));
        if (request.contains("Frame")) data.putInt("Frame",request.getInt("Frame"));
        if (request.contains("Mount")) data.putLong("Mount",request.getLong("Mount"));
        ListTag rows=new ListTag();
        for (var guest:m.studio().players()) {
            if (m.inside(guest)!=f) continue;
            var row=new CompoundTag();
            row.putUUID("Guest",guest.getUUID());
            row.putString("Name",guest.getGameProfile().getName());
            row.putBoolean("Taken",guest.getPersistentData().getBoolean("OobTaken"));
            if (!blade) row.putBoolean("Keep",kept(guest,f));
            rows.add(row);
        }
        data.put("People",rows);
        PhotoActions.send(writer,"roster",data);
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The missing part on the original blade is the socket. Only one carrier can
 * occupy a socket. Moving or recalling invalidates the old carrier immediately. */
final class BladeBook {
    static final String SEAL="abovethememe:blade_seal", PAPER="paper", RAIN="rain", FIELD="field",
            EYES="eyes", WAITING="waiting", CLOSED="closed";

    record Part(UUID id,UUID owner,String kind,String place,UUID seal) {
        void stamp(CompoundTag carrier) { carrier.putUUID(SEAL,seal); }
        String recall() { return "recall/"+kind+"/"+seal; }
        String label() {
            return switch (place) {
                case WAITING -> "雨已停，等待领回";
                case RAIN -> "余雨纸";
                case FIELD -> "局部雨中";
                case EYES -> "双眼";
                default -> "特性纸";
            };
        }
    }

    final Map<UUID,Part> active=new HashMap<>();
    private final Runnable dirty;

    BladeBook(Runnable dirty) { this.dirty=dirty; }

    Part issue(UUID actor,String kind) {
        UUID id=UUID.nameUUIDFromBytes(UUID.randomUUID().toString().getBytes(StandardCharsets.US_ASCII));
        return rotate(new Part(id,actor,kind,PAPER,id),PAPER);
    }

    // Before 0.9.10 a part used a v4 id alone. Adopt once and keep a tombstone
    // for those old ids only. A missing v3 record is always a spent part.
    Part match(UUID id,String kind,String place,CompoundTag carrier,UUID legacyOwner) {
        Part entry=active.get(id);
        if (entry==null) {
            if (id.version()!=4 || carrier.hasUUID(SEAL)) return null;
            return new Part(id,legacyOwner,kind,place,id);
        }
        if (!entry.kind.equals(kind) || !entry.place.equals(place)
                || !carrier.hasUUID(SEAL) || !entry.seal.equals(carrier.getUUID(SEAL))) return null;
        return entry;
    }

    Part recoverable(UUID id,String kind,UUID owner) {
        Part part=active.get(id);
        if (part==null && id.version()==4) return new Part(id,owner,kind,PAPER,id);
        return part!=null && part.owner.equals(owner) && part.kind.equals(kind)
                && !CLOSED.equals(part.place) ? part : null;
    }

    Part rotate(Part old,String place) {
        Part next=new Part(old.id,old.owner,old.kind,place,UUID.randomUUID());
        active.put(next.id,next);
        dirty.run();
        return next;
    }

    void close(UUID id) {
        if (id.version()==4) {
            Part old=active.get(id);
            if (old==null) old=new Part(id,id,"legacy",CLOSED,id);
            rotate(old,CLOSED);
        } else if (active.remove(id)!=null) dirty.run();
    }

    CompoundTag write(CompoundTag out) {
        var list=new ListTag();
        for (Part p:active.values()) {
            var row=new CompoundTag();
            row.putUUID("Id",p.id);
            row.putUUID("Owner",p.owner);
            row.putString("Kind",p.kind);
            row.putString("Place",p.place);
            p.stamp(row);
            list.add(row);
        }
        out.put("Parts",list);
        return out;
    }

    void read(CompoundTag in) {
        active.clear();
        ListTag list=in.getList("Parts",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            if (!row.hasUUID("Id") || !row.hasUUID("Owner") || !row.hasUUID(SEAL)) continue;
            var id=row.getUUID("Id");
            active.putIfAbsent(id,new Part(id,row.getUUID("Owner"),row.getString("Kind"),
                    row.getString("Place"),row.getUUID(SEAL)));
        }
    }
}

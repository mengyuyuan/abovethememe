package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** One live endpoint per serving, shared by all dimensions on this server.
 * Only old, unregistered v4 servings require a permanent migration receipt. */
final class BreathBook {
    record Seat(String dimension, long pos) {
        static Seat at(ServerLevel level, BlockPos pos) {
            return new Seat(level.dimension().location().toString(),pos.asLong());
        }
    }
    record Serving(UUID id, UUID owner) {}
    private final Set<UUID> food=new HashSet<>(), paper=new HashSet<>(), migrated=new HashSet<>();
    private final Map<Seat,Serving> cakes=new HashMap<>();
    private final Map<UUID,UUID> refunds=new LinkedHashMap<>();
    private final Runnable dirty;

    BreathBook(Runnable dirty) { this.dirty=dirty; }

    private static UUID fresh() {
        // New tokens must never qualify for legacy import after being spent.
        return UUID.nameUUIDFromBytes(UUID.randomUUID().toString().getBytes(StandardCharsets.US_ASCII));
    }

    private boolean spend(Set<UUID> active, UUID id) {
        if (!(id.version()==4 ? migrated.add(id) : active.remove(id))) return false;
        dirty.run();
        return true;
    }

    boolean spendPaper(UUID id) { return spend(paper,id); }
    boolean consume(UUID id) { return spend(food,id); }

    UUID bind(UUID source, boolean fromHeldMob, Seat seat, UUID owner) {
        if (seat!=null && cakes.containsKey(seat)) return null;
        if (!fromHeldMob && !spend(paper,source)) return null;
        UUID id=fresh();
        if (seat==null) food.add(id);
        else cakes.put(seat,new Serving(id,owner));
        dirty.run();
        return id;
    }

    private UUID issue() {
        UUID id=fresh();
        paper.add(id);
        dirty.run();
        return id;
    }

    UUID detach(UUID id) { return consume(id) ? issue() : null; }

    Serving cake(Seat seat) { return cakes.get(seat); }

    boolean take(Seat seat, Serving expected) {
        if (expected==null || !cakes.remove(seat,expected)) return false;
        dirty.run();
        return true;
    }

    UUID detach(Seat seat, Serving expected) { return take(seat,expected) ? issue() : null; }

    void broken(Seat seat) {
        Serving old=cakes.remove(seat);
        if (old==null) return;
        refunds.put(old.id,old.owner);
        dirty.run();
    }

    UUID next(UUID owner) {
        for (var entry:refunds.entrySet()) if (owner.equals(entry.getValue())) return entry.getKey();
        return null;
    }

    UUID collect(UUID id,UUID owner) { return refunds.remove(id,owner) ? issue() : null; }

    CompoundTag write(CompoundTag out) {
        writeIds(out,"Food",food);
        writeIds(out,"Paper",paper);
        writeIds(out,"Migrated",migrated);
        var placed=new ListTag();
        cakes.forEach((seat,s) -> {
            CompoundTag tag=entry(s.id,s.owner);
            tag.putString("Dimension",seat.dimension);
            tag.putLong("Pos",seat.pos);
            placed.add(tag);
        });
        out.put("Cakes",placed);
        var owed=new ListTag();
        refunds.forEach((id,owner) -> owed.add(entry(id,owner)));
        out.put("Refunds",owed);
        return out;
    }

    private static CompoundTag entry(UUID id,UUID owner) {
        var row=new CompoundTag();
        row.putUUID("Id",id);
        if (owner!=null) row.putUUID("Owner",owner);
        return row;
    }

    private static void writeIds(CompoundTag out,String key,Set<UUID> ids) {
        var list=new ListTag();
        for (UUID id:ids) list.add(entry(id,null));
        out.put(key,list);
    }

    void read(CompoundTag in) {
        food.clear(); paper.clear(); migrated.clear(); cakes.clear(); refunds.clear();
        Set<UUID> seen=new HashSet<>();
        for (String key:List.of("Migrated","Refunds","Cakes","Paper","Food")) {
            ListTag list=in.getList(key,Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) {
                CompoundTag row=list.getCompound(i);
                if (!row.hasUUID("Id")) continue;
                UUID id=row.getUUID("Id");
                if (!seen.add(id)) continue;
                switch (key) {
                    case "Migrated" -> migrated.add(id);
                    case "Paper" -> paper.add(id);
                    case "Food" -> food.add(id);
                    case "Refunds" -> { if (row.hasUUID("Owner")) refunds.put(id,row.getUUID("Owner")); }
                    case "Cakes" -> {
                        if (row.hasUUID("Owner") && !row.getString("Dimension").isBlank() && row.contains("Pos",Tag.TAG_LONG))
                            cakes.putIfAbsent(new Seat(row.getString("Dimension"),row.getLong("Pos")),new Serving(id,row.getUUID("Owner")));
                    }
                }
            }
        }
    }
}

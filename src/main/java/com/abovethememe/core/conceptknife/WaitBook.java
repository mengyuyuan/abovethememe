package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A link lasts from the first hopper cut until both halves return. Each half
 * is either in its source, on a unique ticket, or (post only) in a brewer.
 * Keeping the remaining fraction in eighths makes repeated retiming lossless.
 */
final class WaitBook {
    static final int BEFORE=1, AFTER=2, WHOLE=3;
    static final int INTERVAL=8;
    private final Map<UUID,Clock> clocks=new HashMap<>();
    final Runnable dirty;

    WaitBook(Runnable dirty) { this.dirty=dirty; }

    static final class Clock {
        final UUID id, owner;
        final String source;
        UUID before, after;
        String brewer="";
        int remaining, brewPause, paperTime;
        long lastMove=Long.MIN_VALUE, lastTick=Long.MIN_VALUE;
        boolean primed;

        Clock(UUID id, UUID owner, String source) {
            this.id=id;
            this.owner=owner;
            this.source=source;
        }

        int installed() {
            return (before==null ? BEFORE : 0) | (after==null && brewer.isEmpty() ? AFTER : 0);
        }

        int match(UUID ticket) {
            return (ticket.equals(before) ? BEFORE : 0) | (ticket.equals(after) ? AFTER : 0);
        }

        boolean canSplit() { return before!=null && before.equals(after) && paperTime>=2; }

        UUID issue(int mask) {
            var ticket=UUID.randomUUID();
            if ((mask & BEFORE)!=0) before=ticket;
            if ((mask & AFTER)!=0) {
                after=ticket;
                brewer="";
            }
            return ticket;
        }

        void install(int mask, String destination) {
            if ((mask & BEFORE)!=0) before=null;
            if ((mask & AFTER)!=0) {
                after=null;
                brewer=destination.equals(source) ? "" : destination;
            }
            if ((mask & BEFORE)!=0 && remaining==0) primed=false;
        }

        int interval() {
            return switch (installed()) {
                case BEFORE, AFTER -> INTERVAL/2;
                case WHOLE -> INTERVAL;
                default -> 1;
            };
        }

        int ticksLeft() {
            // Keep the exact eighths for a later merge. Only the front half
            // gets the extra tick when the original remainder is odd.
            return switch (installed()) {
                case BEFORE -> (remaining+1)/2;
                case AFTER -> remaining/2;
                case WHOLE -> remaining;
                default -> remaining>0 ? 1 : 0;
            };
        }

        // Only the real block ticker advances a wait. Wall time and unloaded
        // chunks never bank extra transfers, and an entity collision isn't a tick.
        boolean advance(long now, boolean empty, int incoming) {
            if (lastTick==now) return false;
            lastTick=now;
            int old=remaining;
            boolean wasPrimed=primed;
            if (empty) primed=false;
            if (incoming>0 && (installed() & BEFORE)!=0) {
                remaining=Math.max(remaining,Math.min(INTERVAL,incoming));
                primed=!empty;
            }
            if (now!=lastMove) remaining=Math.max(0,remaining-INTERVAL/interval());
            return old!=remaining || wasPrimed!=primed;
        }
    }

    Clock start(String source, UUID owner, int delay) {
        var c=new Clock(UUID.randomUUID(),owner,source);
        c.remaining=Math.max(0,Math.min(INTERVAL,delay));
        c.paperTime=c.remaining>0 ? c.remaining : INTERVAL;
        c.primed=c.remaining>0;
        c.issue(WHOLE);
        clocks.put(c.id,c);
        dirty.run();
        return c;
    }

    Clock get(UUID id) { return clocks.get(id); }
    void finish(Clock clock) {
        clocks.remove(clock.id);
        dirty.run();
    }

    CompoundTag write(CompoundTag out) {
        var all=new ListTag();
        for (var c : clocks.values()) {
            var tag=new CompoundTag();
            tag.putUUID("id",c.id);
            tag.putUUID("owner",c.owner);
            tag.putString("source",c.source);
            if (c.before!=null) tag.putUUID("before",c.before);
            if (c.after!=null) tag.putUUID("after",c.after);
            if (!c.brewer.isEmpty()) tag.putString("brewer",c.brewer);
            tag.putInt("left",c.remaining);
            tag.putInt("paperTime",c.paperTime);
            tag.putInt("pause",c.brewPause);
            tag.putLong("tick",c.lastTick);
            tag.putLong("move",c.lastMove);
            tag.putBoolean("primed",c.primed);
            all.add(tag);
        }
        out.put("Clocks",all);
        return out;
    }

    void read(CompoundTag tag) {
        clocks.clear();
        for (var raw : tag.getList("Clocks",Tag.TAG_COMPOUND)) {
            var data=(CompoundTag)raw;
            if (!data.hasUUID("id") || !data.hasUUID("owner")) continue;
            var c=new Clock(data.getUUID("id"),data.getUUID("owner"),data.getString("source"));
            if (data.hasUUID("before")) c.before=data.getUUID("before");
            if (data.hasUUID("after")) c.after=data.getUUID("after");
            c.brewer=data.getString("brewer");
            c.remaining=data.getInt("left");
            c.brewPause=data.getInt("pause");
            c.paperTime=data.getInt("paperTime");
            c.lastTick=data.getLong("tick");
            c.lastMove=data.getLong("move");
            c.primed=data.getBoolean("primed");
            if (c.source.isEmpty() || c.remaining<0 || c.remaining>INTERVAL || c.brewPause<0
                    || c.brewPause>INTERVAL/2 || c.paperTime<=0 || c.paperTime>INTERVAL
                    || c.installed()==WHOLE || (c.after!=null && !c.brewer.isEmpty())) continue;
            clocks.putIfAbsent(c.id,c);
        }
    }
}

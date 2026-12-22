package com.abovethememe.core.authorbrush;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;

import java.util.List;
import java.util.UUID;

/** A receipt for the increase in one witness's opinion, not the entire reputation of the player. */
public final class InkGrudge {
    private InkGrudge() {}
    static final String MERCY="原谅这一次";

    public static int amount(Villager v,UUID player,GossipType type) {
        return v.getGossips().getReputation(player,k->k==type)/type.weight;
    }

    public static void heard(Villager v,ServerPlayer person,GossipType type,int before) {
        if (!(v.level() instanceof ServerLevel sl) || !v.isAlive()) return;
        int increase=amount(v,person.getUUID(),type)-before;
        if (increase<=0) return;
        boolean serious=type==GossipType.MAJOR_NEGATIVE;
        var meta=new CompoundTag();
        meta.putInt("grudge",increase);
        meta.putInt("floor",before);
        meta.putBoolean("serious",serious);
        BrushTraces.describe(meta,person,v,serious?"witnessed":"resented");
        String text=v.getName().getString()+"记得"+person.getName().getString()+(serious?"杀害过村里的人。":"伤过自己。");
        RealityLogLedger.appendEntry(RealityLogEntry.Category.STORY,text,false,sl.dimension().location().toString(),
                v.blockPosition(),List.of(v.getUUID(),person.getUUID()),meta);
    }

    static boolean memory(RealityLogEntry e) {
        return e.meta().contains("grudge");
    }
    static List<RealityLogEntry> later(RealityLogEntry e) {
        var witness=e.entityUuids().get(0);
        return InkArchive.of(witness,Integer.MAX_VALUE).stream().filter(other->other.id()>e.id()
                && memory(other) && other.entityUuids().equals(e.entityUuids())
                && e.meta().getBoolean("serious")==other.meta().getBoolean("serious")
                && e.meta().getString("inkPrint").equals(other.meta().getString("inkPrint"))).toList();
    }
    /** The negative bucket saturates and decays. Only remove its attributable part.
     * A subsequent grievance starts at a new observed floor. Protect that increment. */
    static int forgive(ServerLevel sl,RealityLogEntry e,boolean write) {
        var meta=e.meta();
        if (!memory(e) || meta.getBoolean("forgiven") || e.entityUuids().size()!=2
                || !(sl.getEntity(e.entityUuids().get(0)) instanceof Villager witness) || !witness.isAlive()) return 0;
        var who=e.entityUuids().get(1);
        var type=meta.getBoolean("serious")?GossipType.MAJOR_NEGATIVE:GossipType.MINOR_NEGATIVE;
        int current=amount(witness,who,type);
        int floor=meta.getInt("floor");
        var later=later(e);
        int ceiling=current;
        for (var other:later) ceiling=Math.min(ceiling,other.meta().getInt("floor"));
        int part=Math.min(meta.getInt("grudge"),ceiling-floor);
        if (part<1) return 0;
        if (write) {
            witness.getGossips().remove(who,type,part);
            int spent=current-amount(witness,who,type);
            if (spent<=0) return 0;
            for (var other:later) {
                var m=other.meta();
                m.putInt("floor",Math.max(0,m.getInt("floor")-spent));
                InkArchive.changed(other);
            }
            meta.putBoolean("forgiven",true);
            meta.putString("inkDetail","forgiven");
            e.setText(witness.getName().getString()+"原谅了"+meta.getString("inkSubject")+"，只此一次。");
            return spent;
        }
        return part;
    }
}

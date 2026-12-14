package com.abovethememe.core.egg;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** A cut returns the occupied shells themselves, never a copy on paper. */
public final class EggCord implements RuleLayer {
    @Override public String prefix() { return "egg:"; }

    static String key(EggLedger book,int i) {
        var seat = book.seats[i];
        return seat.getUUID("seal") + (book.locked() ? "/" + book.seats[1-i].getUUID("seal") : "");
    }

    private static LivingEntity endpoint(Focus f) {
        if (!(f.target() instanceof LivingEntity e) || e.level()!=f.level()
                || !ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),e)) return null;
        return e==f.actor() || f.actor().distanceToSqr(e)<=100 && f.actor().hasLineOfSight(e) ? e : null;
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        var host = endpoint(f);
        if (host==null) return;
        var book = EggLedger.get(f.actor().server);
        int i = book.index(host.getUUID());
        if (i>=0) row(rows,key(book,i),book.locked() ? "[关系] 鸡蛋 · 共感结契" : "[关系] 口中的鸡蛋",
                book.locked() ? "切断两端的共感，取回两枚原蛋。另一端离线或沉寂也能切开。" : "从口中取回这枚原蛋。");
    }

    @Override public ItemStack cut(Focus f,String key) {
        var host = endpoint(f);
        return host==null ? ItemStack.EMPTY : EggBond.sever(f.actor(),host,key);
    }
}

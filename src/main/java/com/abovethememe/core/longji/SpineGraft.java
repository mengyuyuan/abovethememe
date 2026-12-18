package com.abovethememe.core.longji;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Cutting an implanted spine returns that particular object, including grafts and its original name. */
public final class SpineGraft implements RuleLayer {
    @Override public String prefix() { return "dragon_spine:"; }

    private static ServerPlayer host(Focus f) {
        if(!(f.target() instanceof ServerPlayer p) || p.level()!=f.level()
                || !ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),p)) return null;
        return p==f.actor() || f.actor().distanceToSqr(p)<=100 && f.actor().hasLineOfSight(p) ? p : null;
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        ServerPlayer p=host(f);
        var seal=p==null ? null : SpineBody.seal(p);
        if(seal!=null) row(rows,seal.toString(),"[肉身] 龙脊 · 九龙入骨",
                "抽出这根龙脊，连同原有特性一并取回。宿主的龙力随之解除。");
    }

    @Override public ItemStack cut(Focus f,String key) {
        ServerPlayer p=host(f);
        return p==null ? ItemStack.EMPTY : SpineBody.sever(p,key);
    }
}

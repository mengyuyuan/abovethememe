package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Only the mounted effect chooses a trigger. Its donor, siblings and already
 * launched projectiles keep their own behaviour. Zero means legacy dispatch. */
final class TriggerRoutes {
    static final int DEFAULT=0, IMPACT=1, MELEE=2, USE=3, HURT=4, LAND=5;
    static final int STEP=11, RISE=12, FALL=13, OPEN=14, STANDING=15;
    private static final String EVENT="above$trigger", IMPACT_FLAG="above$onImpact";
    private static final String[] HAND={"原触发","弹体命中","近战命中","主动使用","受击","落地"};
    private static final String[] BLOCK={"原触发","踩踏","通电","断电","打开","站立攻击"};
    private TriggerRoutes() {}

    static int mode(CompoundTag state) {
        if (state.getBoolean(IMPACT_FLAG)) return IMPACT;
        int n=state.getInt(EVENT);
        return (n>=MELEE && n<=LAND || n>=STEP && n<=STANDING) ? n : DEFAULT;
    }

    static String label(CompoundTag state) {
        int n=mode(state);
        return n>=STEP ? BLOCK[n-10] : HAND[n];
    }

    static void detach(CompoundTag state) {
        state.remove(IMPACT_FLAG);
        state.remove(EVENT);
    }

    static boolean eligible(Part part,String key,CompoundTag state) {
        return part!=null && part.sampled() && !PulseRuns.tail(key)
                && !(part.continuous() && PulseRuns.finite(state)) && !HitEffects.read(state).isEmpty();
    }

    private static String editor(boolean block,String key,CompoundTag state) {
        int n=mode(state);
        return DirectionRules.EDIT+(block ? "blockedge:" : "landing:")+(n>=STEP ? n-10 : n)+":direct/host/"+key;
    }

    static void list(Focus f,List<TraitEntry> entries) {
        if (f.item() && f.stack().getCount()!=1) return;
        var grants=MiningGrants.read(f);
        if (grants==null) return;
        String detail=f.block() ? "通电、断电与打开时沿贴纸面向外发动。"
                : f.item() ? (DeathMeal.canEat(f.stack()) ? "食物选主动后可用技能键。吃掉时退回未食用的特性纸。"
                        : "主动使用时手持右键。受击和落地只需拿在手中。")
                : f.target() instanceof Player ? "主动使用时按技能键。"
                : f.target() instanceof Chicken ? "主动时随下蛋发动。落地时不再等下蛋。"
                : "主动时随生物落地发动。";
        for (String key:grants.getAllKeys()) {
            var part=Part.parse(key);
            var state=grants.getCompound(key);
            if (!eligible(part,key,state) || ItemPowerActivation.inUse(state)) continue;
            String from=state.getString(TAG_SOURCE_ITEM_ID);
            entries.add(new TraitEntry(KIND_RULE,0,editor(f.block(),key,state),
                    "[接法] "+ToolRatings.title(part,state)+" · "+label(state),
                    "切换触发时机 · "+from+"\n"+detail
                    +(part.continuous() ? "改接后取第一波仍在的效果。" : ""),false,from));
        }
    }

    static boolean configure(Focus f,String request) {
        if (!request.startsWith(DirectionRules.EDIT+(f.block() ? "blockedge:" : "landing:"))
                || f.item() && f.stack().getCount()!=1) return false;
        var grants=MiningGrants.read(f);
        if (grants==null) return false;
        int choice=request.charAt(request.length()-1)-'0';
        if (choice<0 || choice>5) return false;
        for (String key:grants.getAllKeys()) {
            var old=grants.getCompound(key);
            if (!eligible(Part.parse(key),key,old) || ItemPowerActivation.inUse(old)
                    || !request.equals(editor(f.block(),key,old)+"/"+choice)) continue;
            var next=grants.copy();
            var state=next.getCompound(key);
            detach(state);
            if (f.block()) {
                if (choice!=0) state.putInt(EVENT,10+choice);
                UseGrants.rearm(f.level(),f.pos(),state);
            } else if (choice==IMPACT) state.putBoolean(IMPACT_FLAG,true);
            else if (choice!=DEFAULT) state.putInt(EVENT,choice);
            return MiningGrants.store(f,next);
        }
        return false;
    }

    // A melee bonus is applied after the real strike, when the target's
    // health and invulnerability are committed. A cancelled hit never arrives.
    static void struck(LivingEntity victim,LivingEntity attacker,DamageSource source,int protection) {
        if (ConceptItemGrafting.isInItemPowerProxy()) return;
        if (source.getDirectEntity()==attacker && (source.is(DamageTypes.PLAYER_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
            var hand=attacker.getMainHandItem();
            if (!hand.isEmpty()) dispatch(attacker,victim,MELEE,MiningGrants.on(hand),hand.getItem(),protection);
            dispatch(attacker,victim,MELEE,MiningGrants.body(attacker),null,protection);
            if (attacker.getVehicle() instanceof LivingEntity mount)
                dispatch(attacker,victim,MELEE,MiningGrants.body(mount),null,protection);
            var sites=ActionSites.get((ServerLevel)attacker.level()).ratings;
            if (!sites.empty()) {
                var feet=attacker.blockPosition();
                var below=BlockPos.containing(attacker.getX(),attacker.getY()-.04,attacker.getZ());
                dispatch(attacker,victim,STANDING,sites.at(feet),null,protection);
                if (!feet.equals(below)) dispatch(attacker,victim,STANDING,sites.at(below),null,protection);
            }
        }
        living(victim,attacker,HURT);
    }

    static void living(LivingEntity actor,LivingEntity other,int event) {
        if (!(actor.level() instanceof ServerLevel) || !actor.isAlive() || actor.isSpectator()
                || ItemPowerActivation.inCallback() || ConceptItemGrafting.isInItemPowerProxy()) return;
        dispatch(actor,other,event,MiningGrants.body(actor),null,-1);
        for (var hand:InteractionHand.values()) {
            var held=actor.getItemInHand(hand);
            if (!held.isEmpty()) dispatch(actor,other,event,MiningGrants.on(held),held.getItem(),-1);
        }
    }

    private static void dispatch(LivingEntity actor,LivingEntity other,int event,CompoundTag grants,Item host,int protection) {
        if (grants==null) return;
        for (String key:List.copyOf(grants.getAllKeys())) {
            if (!actor.isAlive() || !other.isAlive()) return;
            var state=grants.getCompound(key);
            if (mode(state)!=event) continue;
            var part=Part.parse(key);
            if (!eligible(part,key,state)) continue;
            var rows=HeldWaves.once(HitEffects.read(state));
            if (rows==null || rows.isEmpty()) continue;
            // Ignore only the cooldown just started by the triggering hit.
            int after=other.invulnerableTime;
            boolean extra=protection>=0 && protection<=10 && after>protection
                    && part.channel()==Part.USE_DAMAGE && !ImpactFlip.reversed(rows)
                    && LandingGrants.needsTarget(part.channel(),rows) && !rows.getCompound(0).contains("sweep");
            if (extra) other.invulnerableTime=protection;
            try {
                HitEffects.apply(part.channel(),actor,other,state,rows,null,host,grants,null);
            } finally {
                if (extra) other.invulnerableTime=Math.max(after,other.invulnerableTime);
            }
        }
    }
}

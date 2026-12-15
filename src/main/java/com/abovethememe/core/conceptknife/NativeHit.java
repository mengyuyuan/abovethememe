package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** A successful melee hit lends only the donor's original hit callback. The
 * carrier still supplies attack attributes, enchantments and other actions. */
final class NativeHit {
    private static final String WEAR="above$hitWear";
    private static final Set<Item> WARNED=ConcurrentHashMap.newKeySet();

    private NativeHit() {}

    // Ordinary inherited sword/tool wear alone is not a special effect.
    static boolean supports(Item item) {
        return item!=null && ItemCallbacks.customHookNames(item).contains("HIT");
    }

    static boolean present(CompoundTag grants) {
        if (grants==null) return false;
        for (String key:grants.getAllKeys()) if (channel(key)!=null) return true;
        return false;
    }

    private static Part channel(String key) {
        var part=Part.parse(key);
        return part!=null && (part==Part.HIT || part.sampled()) ? part : null;
    }

    static String describe(CompoundTag state) {
        try {
            var proxy=ToolRatings.preview(state);
            if (proxy.isEmpty()) return "暂时缺少来源模组，仍可取回。";
            if (!proxy.isDamageableItem()) return "";
            return "剩余耐久 "+(proxy.getMaxDamage()-proxy.getDamageValue())+"/"+proxy.getMaxDamage()
                    +"，已用 "+state.getInt(WEAR)+"，归还时计入原件。";
        } catch (RuntimeException | LinkageError unavailable) {
            return "暂时无法读取原件耐久。";
        }
    }

    static void copyUsage(CompoundTag source,CompoundTag payload) {
        if (source.getInt(WEAR)>0) payload.putInt(WEAR,source.getInt(WEAR));
    }

    /** Only charge wear incurred while detached. Never rewind repairs, other
     * callbacks, or the state of a different instance of the same item. */
    static void restore(ServerPlayer player,ItemStack source,CompoundTag whole,CompoundTag payload) {
        int debt=payload.getInt(WEAR);
        if (source.isDamageableItem() && debt>0) {
            long total=(long)source.getDamageValue()+debt;
            source.setDamageValue((int)Math.min(total,source.getMaxDamage()));
            if (whole!=null) {
                var entry=InheritanceEngine.sourceEntry(whole,false);
                PlayerUniversalTraitHandler.persistEntryItemPowerNbt(entry,source,null,null);
                ItemPowerActivation.save(player,whole,entry);
            }
        }
        long until=payload.getLong(ItemPowerActivation.READY);
        if (whole!=null) {
            if (until>whole.getLong(ItemPowerActivation.READY)) whole.putLong(ItemPowerActivation.READY,until);
        } else {
            long remaining=until-player.level().getGameTime();
            if (remaining>ItemPowerActivation.cooldownTicks(player,source.getItem()))
                player.getCooldowns().addCooldown(source.getItem(),(int)Math.min(Integer.MAX_VALUE,remaining));
        }
    }

    // A missing role or uninstalled effect leaves the paper unused. A missed
    // chance or immunity consumes it, just like the original dose.
    private static boolean serveDose(LivingEntity eater,LivingEntity source,CompoundTag state,CompoundTag dose,
                                     List<FoodEffectTransfer.Dose> batch) {
        int role=RecipientRoutes.mode(state);
        var target=role==RecipientRoutes.ORIGINAL ? eater : RecipientRoutes.resolve(role,eater,source,null);
        if (target==null || !EffectRoutes.allowed(source,target,dose)) return false;
        if (batch==null) return FoodEffectTransfer.applyEaten(source,target,dose) || CarrierEffects.read(dose,"")!=null;
        var effect=CarrierEffects.read(dose,"");
        if (effect==null) return false;
        // The original meal distributes both legacy and rerouted doses in
        // one pass. Never repeat a directed dose for every bystander.
        boolean shared=role==RecipientRoutes.ORIGINAL || role==RecipientRoutes.SELF;
        batch.add(new FoodEffectTransfer.Dose(effect,dose.copy(),shared ? null : target));
        return true;
    }

    static void biteDose(LivingEntity eater,CompoundTag paper) {
        serveDose(eater,eater,paper,paper,null);
    }

    // A bite consumes a portion, not a mounted paper. Block removal owns
    // recovery, including when the last slice vanished during the native call.
    static void bite(LivingEntity eater,CompoundTag grants) {
        if (grants==null) return;
        for (var key:List.copyOf(grants.getAllKeys())) {
            if (!eater.isAlive()) return;
            if (Part.parse(key)!=Part.USE_STATUS) continue;
            var state=grants.getCompound(key);
            if (TriggerRoutes.mode(state)!=TriggerRoutes.DEFAULT) continue;
            var dose=EffectRoutes.dose(state);
            if (dose!=null) serveDose(eater,eater,state,dose,null);
        }
    }

    // The meal dispatcher captures the live compound before vanilla consumes
    // the stack. Only completed meals (including accepted animal feed) arrive.
    static void meal(LivingEntity eater,LivingEntity feeder,CompoundTag grants,boolean consumed,Item host,
                     List<FoodEffectTransfer.Dose> batch) {
        if (!present(grants) || !(eater.level() instanceof ServerLevel level)) return;
        var user=feeder==null ? eater : feeder;
        for (var key:List.copyOf(grants.getAllKeys())) {
            var part=channel(key);
            if (part==null) continue;
            var state=grants.getCompound(key);
            if (TriggerRoutes.mode(state)!=TriggerRoutes.DEFAULT) {
                if (consumed) ConceptKnifeDispatcher.returnFromMeal(level,eater,ToolRatings.sheet(key,state));
                continue;
            }
            boolean done;
            var dose=part==Part.USE_STATUS ? EffectRoutes.dose(state) : null;
            if (dose!=null) {
                done=serveDose(eater,user,state,dose,batch);
            } else if (part.continuous() && PulseRuns.finite(state)) {
                int role=RecipientRoutes.mode(state);
                // A meal consumes the carrier. With no recipient at the bite,
                // preserve the unused recording instead of starting its clock.
                done=(role==RecipientRoutes.ORIGINAL || RecipientRoutes.resolve(role,eater,user,null)!=null)
                        && UseGrants.trigger(eater,grants,key,part,null,null,false,host,BurstOrigin.meal(eater,user),user);
            } else if (part.sampled() && RecipientRoutes.mode(state)!=RecipientRoutes.ORIGINAL) {
                // A normal meal reports its own eater as source. No other
                // participant means a feeder-only effect must return unused.
                var rows=HeldWaves.once(HitEffects.read(state));
                done=rows!=null && HitEffects.apply(part.channel(),eater,user,state,rows,null,host,grants,null);
            } else {
                done=part.continuous() || part.channel()==Part.USE_COOLDOWN
                        ? UseGrants.trigger(eater,grants,key,part,null,null,false,host)
                        : invoke(part,part.grouped() ? eater : user,eater,state);
            }
            if (!done && consumed && !ItemPowerActivation.spent(state))
                ConceptKnifeDispatcher.returnFromMeal(level,eater,ToolRatings.sheet(key,state));
            if (ItemPowerActivation.spent(state)) grants.remove(key);
        }
    }

    static boolean run(LivingEntity user,LivingEntity target,CompoundTag grants,Set<String> seen) {
        if (!present(grants)) return false;
        boolean changed=false;
        for (var key:List.copyOf(grants.getAllKeys())) {
            var part=channel(key);
            if (part==null || part.activeUse()) continue;
            var state=grants.getCompound(key);
            if (TriggerRoutes.mode(state)!=TriggerRoutes.DEFAULT || !seen.add(key)) continue;
            if (invoke(part,user,target,state) && part==Part.HIT) changed=true;
            if (ItemPowerActivation.spent(state)) grants.remove(key);
        }
        return changed;
    }

    private static boolean invoke(Part part,LivingEntity user,LivingEntity target,CompoundTag state) {
        if (part.sampled()) return HitEffects.apply(part.channel(),user,target,state);
        var source=ItemPowerActivation.source(state);
        if (!(user.level() instanceof ServerLevel level) || target.level()!=level || !supports(source)
                || level.getGameTime()<state.getLong(ItemPowerActivation.READY)
                || user instanceof Player p && p.getCooldowns().isOnCooldown(source)
                || !ItemPowerActivation.enterCallback(state)) return false;
        try {
            var entry=InheritanceEngine.sourceEntry(state,false);
            var proxy=PlayerUniversalTraitHandler.createProxyFromEntry(entry);
            if (proxy.isEmpty() || !proxy.is(source)) return false;
            int initial=proxy.getDamageValue();
            try (var hand=BorrowedEquipment.open(user,BorrowedEquipment.index(user,EquipmentSlot.MAINHAND),proxy)) {
                try {
                    ToolWorkHooks.hit(proxy,target,user);
                } catch (RuntimeException | LinkageError failure) {
                    // Never retry after a partially executed callback. Commit any cost.
                    warn(source,failure);
                }
                proxy=hand.result();
            }
            if (proxy.isEmpty() || !proxy.is(source) || proxy.isDamageableItem() && proxy.getDamageValue()>=proxy.getMaxDamage()) {
                state.putBoolean(ItemPowerActivation.SPENT,true);
                return true;
            }
            int cost=proxy.getDamageValue()-initial;
            if (cost>0) state.putInt(WEAR,(int)Math.min(Integer.MAX_VALUE,(long)state.getInt(WEAR)+cost));
            PlayerUniversalTraitHandler.persistEntryItemPowerNbt(entry,proxy,entry.getCompound("itemNbt"),
                    entry.getCompound("source_item_caps"));
            if (user instanceof Player player) ItemPowerActivation.rememberCooldown(player,source,entry);
            ItemPowerActivation.save(user instanceof ServerPlayer p ? p : null,state,entry);
            return true;
        } catch (RuntimeException | LinkageError failure) {
            warn(source,failure);
            return false;
        } finally {
            ItemPowerActivation.leaveCallback();
        }
    }

    private static void warn(Item source,Throwable failure) {
        if (WARNED.add(source)) AboveTheMemeMod.LOGGER.warn("Could not run borrowed hit for {}",source,failure);
    }
}

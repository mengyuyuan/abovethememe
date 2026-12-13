package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.util.EntityUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Runtime combat behavior sniffer: observes projectiles fired, minions summoned, and harmful effects applied
 * by ANY mob (including brand-new/unknown mods) so players can dissect & steal their exact battle abilities!
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class DynamicModBehaviorSniffer {

    public static final String TAG_OBS_PROJ = "abovethememe:obs_proj";
    public static final String TAG_OBS_SUMMON = "abovethememe:obs_summon";
    public static final String TAG_OBS_EFFECT = "abovethememe:obs_effect";

    private static final int MAX_SPECIES_CACHE = 256;
    private static final int MAX_ENTRIES_PER_SPECIES = 3;
    private static final Map<String, List<String>> SPECIES_OBSERVED_PROJS = new ConcurrentHashMap<>();
    private static final Map<String, List<String>> SPECIES_OBSERVED_EFFECTS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Integer> CONCEPT_KNIFE_CAST_DEPTH = ThreadLocal.withInitial(() -> 0);

    private DynamicModBehaviorSniffer() {
    }

    public static void beginConceptKnifeCast() {
        CONCEPT_KNIFE_CAST_DEPTH.set(CONCEPT_KNIFE_CAST_DEPTH.get() + 1);
    }

    public static void endConceptKnifeCast() {
        int next = CONCEPT_KNIFE_CAST_DEPTH.get() - 1;
        if (next <= 0) {
            CONCEPT_KNIFE_CAST_DEPTH.remove();
        } else {
            CONCEPT_KNIFE_CAST_DEPTH.set(next);
        }
    }

    public static boolean isConceptKnifeCastInProgress() {
        return CONCEPT_KNIFE_CAST_DEPTH.get() > 0;
    }

    public static void clearSpeciesCaches() {
        SPECIES_OBSERVED_PROJS.clear();
        SPECIES_OBSERVED_EFFECTS.clear();
        KnifeCombatMemory.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearSpeciesCaches();
        RealModVfxSkillEngine.clearRuntimeCaches();
    }

    private static boolean isAllowedObservedProjectileId(@Nullable String projId) {
        if (projId == null || projId.isEmpty()) {
            return false;
        }
        return isAllowedObservedProjectile(ResourceLocation.tryParse(projId));
    }

    static boolean isAllowedObservedProjectile(@Nullable ResourceLocation rl) {
        if (rl == null || AboveTheMemeMod.MOD_ID.equals(rl.getNamespace())) {
            return false;
        }
        String full = rl.toString();
        if (NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(full)) {
            return false;
        }
        return !RealModVfxSkillEngine.isExcludedMiscPath(rl.getPath().toLowerCase(Locale.ROOT));
    }

    static boolean isBorrowedOrConceptCast(@Nullable LivingEntity entity) {
        if (isConceptKnifeCastInProgress() || entity == null) {
            return true;
        }
        CompoundTag pd = entity.getPersistentData();
        if (pd.hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER) || pd.getBoolean("abovethememe:no_boss_dupe")) {
            return true;
        }
        return entity.level() != null && pd.getLong("abovethememe:mob_skill_cd") >= entity.level().getGameTime() + 59L;
    }

    public static void recordObservedProjectile(@Nullable LivingEntity owner, @Nullable String projId) {
        if (isBorrowedOrConceptCast(owner) || !isAllowedObservedProjectileId(projId)) {
            return;
        }
        recordEntry(owner, TAG_OBS_PROJ, projId);
        ResourceLocation ownerId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType());
        if (ownerId != null && !(owner instanceof Player)) {
            recordSpeciesObservedProjectile(ownerId.toString(), projId);
        }
    }

    public static void recordObservedSummon(@Nullable LivingEntity owner, @Nullable String mobId) {
        if (isBorrowedOrConceptCast(owner) || mobId == null || mobId.isEmpty()
                || NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(mobId)) {
            return;
        }
        ResourceLocation rl = ResourceLocation.tryParse(mobId);
        if (rl == null || AboveTheMemeMod.MOD_ID.equals(rl.getNamespace())
                || RealModVfxSkillEngine.isExcludedMiscPath(rl.getPath().toLowerCase(Locale.ROOT))) {
            return;
        }
        recordEntry(owner, TAG_OBS_SUMMON, mobId);
    }

    public static void recordObservedEffect(@Nullable LivingEntity owner, @Nullable String effectId) {
        if (isBorrowedOrConceptCast(owner) || effectId == null || effectId.isEmpty()) {
            return;
        }
        recordEntry(owner, TAG_OBS_EFFECT, effectId);
        ResourceLocation ownerId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType());
        if (ownerId != null && !(owner instanceof Player)) {
            recordSpeciesObservedEffect(ownerId.toString(), effectId);
        }
    }

    public static void recordSpeciesObservedProjectile(@Nullable String entityTypeId, @Nullable String projId) {
        if (entityTypeId == null || entityTypeId.isEmpty() || !isAllowedObservedProjectileId(projId)) {
            return;
        }
        recordSpeciesEntry(SPECIES_OBSERVED_PROJS, entityTypeId, projId);
    }

    public static void recordSpeciesObservedEffect(@Nullable String entityTypeId, @Nullable String effectId) {
        if (entityTypeId == null || entityTypeId.isEmpty() || effectId == null || effectId.isEmpty()) {
            return;
        }
        recordSpeciesEntry(SPECIES_OBSERVED_EFFECTS, entityTypeId, effectId);
    }

    private static void recordSpeciesEntry(Map<String, List<String>> cache, String entityTypeId, String value) {
        if (!cache.containsKey(entityTypeId) && cache.size() >= MAX_SPECIES_CACHE) {
            var it = cache.keySet().iterator();
            if (it.hasNext()) {
                cache.remove(it.next());
            }
        }
        List<String> list = cache.computeIfAbsent(entityTypeId, k -> new CopyOnWriteArrayList<>());
        if (list.contains(value)) {
            return;
        }
        if (list.size() >= MAX_ENTRIES_PER_SPECIES) {
            list.remove(0);
        }
        list.add(value);
    }

    public static List<String> getObservedProjectilesFor(@Nullable LivingEntity target) {
        Set<String> out = new LinkedHashSet<>();
        if (target != null) {
            ListTag projs = target.getPersistentData().getList(TAG_OBS_PROJ, Tag.TAG_STRING);
            for (int i = 0; i < projs.size(); i++) {
                String p = projs.getString(i);
                if (isAllowedObservedProjectileId(p)) {
                    out.add(p);
                }
            }
            ResourceLocation tid = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
            if (tid != null && !(target instanceof Player)) {
                List<String> cached = SPECIES_OBSERVED_PROJS.get(tid.toString());
                if (cached != null) {
                    for (String p : cached) {
                        if (isAllowedObservedProjectileId(p)) {
                            out.add(p);
                        }
                    }
                }
            }
        }
        return new ArrayList<>(out);
    }

    public static List<String> getObservedEffectsForType(@Nullable String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isEmpty()) {
            return List.of();
        }
        List<String> cached = SPECIES_OBSERVED_EFFECTS.get(entityTypeId);
        return cached == null || cached.isEmpty() ? List.of() : List.copyOf(cached);
    }

    private static void recordEntry(@Nullable LivingEntity entity, String tagKey, @Nullable String value) {
        if (entity == null || value == null || value.isEmpty()) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        ListTag list = data.getList(tagKey, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            if (value.equals(list.getString(i))) {
                return;
            }
        }
        if (list.size() >= 3) {
            list.remove(0);
        }
        list.add(StringTag.valueOf(value));
        data.put(tagKey, list);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onEntityJoinSniff(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.isCanceled() || event.loadedFromDisk()
                || isConceptKnifeCastInProgress()) {
            return;
        }
        Entity ent = event.getEntity();
        if (ent instanceof Projectile proj && proj.getOwner() instanceof LivingEntity owner) {
            if (KnifeCombatMemory.isReplay(proj)) return;
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType());
            if (isAllowedObservedProjectile(id)) {
                if (KnifeCombatMemory.interceptVolley(owner, proj, id)) event.setCanceled(true);
            }
            return;
        }
        if (ent instanceof Mob child && !child.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)) {
            if (!child.isAlive() || child.isVehicle() || child.isPassenger() || SinScoreTracker.isBossEntity(child)) {
                return;
            }
            ResourceLocation childId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(child.getType());
            if (childId == null || AboveTheMemeMod.MOD_ID.equals(childId.getNamespace())
                    || NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(childId.toString())
                    || RealModVfxSkillEngine.isExcludedMiscPath(childId.getPath().toLowerCase(Locale.ROOT))) {
                return;
            }
            LivingEntity summoner = resolveSummonOwner(child);
            if (summoner instanceof Player && (child instanceof net.minecraft.world.entity.TamableAnimal
                    || child instanceof net.minecraft.world.entity.animal.horse.AbstractHorse)) return;
            if (summoner != null && summoner != child && summoner.isAlive() && !isBorrowedOrConceptCast(summoner)) {
                ResourceLocation summonerId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(summoner.getType());
                if (!"minecraft".equals(childId.getNamespace())
                        || (summonerId != null && !"minecraft".equals(summonerId.getNamespace()))) {
                    if (NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(summoner, "summon_ally|" + childId + "|")) {
                        event.setCanceled(true);
                        return;
                    }
                    recordObservedSummon(summoner, childId.toString());
                }
            }
            return;
        }
        if (NativeEffectInheritance.handles(ent)) return;
        // Sniff non-Projectile custom modded attack/effect entities only when an explicit owner reference exists
        if (!(ent instanceof LivingEntity) && !(ent instanceof ItemEntity) && !(ent instanceof ExperienceOrb)
                && !(ent instanceof FallingBlockEntity) && !(ent instanceof AbstractMinecart) && !(ent instanceof Boat)) {
            ResourceLocation atkId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(ent.getType());
            if (atkId == null || "minecraft".equals(atkId.getNamespace()) || !isAllowedObservedProjectile(atkId)) {
                return;
            }
            LivingEntity directOwner = resolveCustomAttackOwner(ent);
            if (directOwner != null && directOwner.isAlive() && !isBorrowedOrConceptCast(directOwner)) {
                recordObservedProjectile(directOwner, atkId.toString());
            }
        }
    }

    @Nullable
    private static LivingEntity resolveSummonOwner(Mob child) {
        if (child instanceof OwnableEntity own) {
            LivingEntity owner = own.getOwner();
            if (owner != null) return owner;
            UUID uid = own.getOwnerUUID();
            if (uid != null && child.level() instanceof ServerLevel sl && sl.getEntity(uid) instanceof LivingEntity m) {
                return m;
            }
        }
        return resolveMobOwnerReflective(child,
                List.of("getOwner", "getSummoner", "getMaster", "getCaster"),
                List.of("getOwnerUUID", "getSummonerUUID", "getCasterUUID"),
                List.of());
    }

    @Nullable
    private static LivingEntity resolveCustomAttackOwner(Entity ent) {
        return resolveMobOwnerReflective(ent,
                List.of("getOwner", "getCaster", "getShooter", "getCreatorEntity", "m_19749_"),
                List.of("getOwnerUUID", "getCasterUUID", "getCreatorEntityUUID"),
                List.of("getCasterID"));
    }

    @Nullable
    private static LivingEntity resolveMobOwnerReflective(Entity ent, List<String> entityGetters,
                                                 List<String> uuidGetters, List<String> idGetters) {
        for (String methodName : entityGetters) {
            try {
                java.lang.reflect.Method m = ent.getClass().getMethod(methodName);
                Object res = m.invoke(ent);
                if (res instanceof LivingEntity mOwner) {
                    return mOwner;
                }
            } catch (Throwable ignored) {
            }
        }
        if (ent.level() instanceof ServerLevel sl) {
            for (String methodName : uuidGetters) {
                try {
                    java.lang.reflect.Method um = ent.getClass().getMethod(methodName);
                    Object res = um.invoke(ent);
                    if (res instanceof UUID ownerUid && sl.getEntity(ownerUid) instanceof LivingEntity mOwner) {
                        return mOwner;
                    }
                } catch (Throwable ignored) {
                }
            }
            for (String methodName : idGetters) {
                try {
                    java.lang.reflect.Method im = ent.getClass().getMethod(methodName);
                    Object res = im.invoke(ent);
                    if (res instanceof Number num && sl.getEntity(num.intValue()) instanceof LivingEntity mOwner) {
                        return mOwner;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMobEffectAddedSniff(MobEffectEvent.Added event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || isConceptKnifeCastInProgress()) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null) {
            return;
        }
        MobEffectCategory cat = inst.getEffect().value().getCategory();
        if (cat != MobEffectCategory.HARMFUL && cat != MobEffectCategory.BENEFICIAL) {
            return;
        }
        Entity rawSource = event.getEffectSource();
        if (KnifeCombatMemory.replayContext() || KnifeCombatMemory.borrowedEffect(rawSource)) return;
        if (rawSource instanceof Projectile shot && KnifeCombatMemory.isReplay(shot)) return;
        LivingEntity attacker = null;
        if (cat == MobEffectCategory.BENEFICIAL) {
            ResourceLocation victimId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
            if (victimId == null || ("minecraft".equals(victimId.getNamespace()) && !(victim instanceof Player && rawSource == victim))
                    || AboveTheMemeMod.MOD_ID.equals(victimId.getNamespace())
                    || isBorrowedOrConceptCast(victim)) {
                return;
            }
            if (rawSource != null) {
                LivingEntity unwrapped = rawSource instanceof Projectile proj
                        ? (proj.getOwner() instanceof LivingEntity o ? o : null)
                        : EntityUtils.unwrapLiving(rawSource);
                if (unwrapped != victim) {
                    return;
                }
            }
            attacker = victim;
        } else if (rawSource != null) {
            if (rawSource instanceof Projectile proj) {
                if (proj.getOwner() instanceof LivingEntity owner) {
                    attacker = owner;
                }
            } else {
                attacker = EntityUtils.unwrapLiving(rawSource);
            }
            if (attacker == null || attacker == victim || isBorrowedOrConceptCast(attacker)) {
                return;
            }
        } else {
            LivingEntity lastHurt = victim.getLastHurtByMob();
            if (lastHurt == null || lastHurt instanceof Player || lastHurt == victim || isBorrowedOrConceptCast(lastHurt)
                    || (victim.tickCount - victim.getLastHurtByMobTimestamp()) > 2) {
                return;
            }
            attacker = lastHurt;
        }
        ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
        if (effId == null) {
            return;
        }
        String effStr = effId.toString();
        ISeveredCapability attackerCap = SeveredCapabilityProvider.get(attacker).orElse(null);
        if (attackerCap != null && (attackerCap.hasSeveredKey("obs_eff:" + effStr)
                || attackerCap.getBorrowedPermanentEffects().containsKey(effStr)
                || effStr.equals(attackerCap.getBorrowedInfectionEffectId()))) {
            return;
        }
        if (rawSource == attacker) StrikeInheritance.effect(attacker, victim, effStr, inst);
        recordObservedEffect(attacker, effStr);
        KnifeCombatMemory.rememberEffect(attacker, effStr, inst);
    }

    /** Immutable skill string usable by the knife, grafted equipment or the author's brush. */
    public static String observedVolley(LivingEntity target) {
        return target == null ? "" : KnifeCombatMemory.firstSample(target, KnifeCombatMemory.VOLLEY);
    }

    /** Most recent usable foreign damage type with the measured strength frozen in the skill. */
    public static String observedStrike(LivingEntity target) {
        return target == null ? "" : KnifeCombatMemory.firstSample(target, KnifeCombatMemory.STRIKE);
    }

    /** New instances per call, including level and duration from the original observation. */
    public static List<MobEffectInstance> observedEffects(LivingEntity target) {
        if (target == null) return List.of();
        var cap = SeveredCapabilityProvider.get(target).orElse(null);
        return KnifeCombatMemory.effects(target).stream().filter(instance -> cap == null
                || !cap.hasSeveredKey(KnifeCombatMemory.EFFECT_PREFIX
                + net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect().value()))).toList();
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectObservedEntries(LivingEntity target,
                                                                                     @Nullable ISeveredCapability cap) {
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        CompoundTag data = target.getPersistentData();

        KnifeCombatMemory.appendEntries(out, target, cap, KnifeCombatMemory.VOLLEY);
        KnifeCombatMemory.appendEntries(out, target, cap, KnifeCombatMemory.STRIKE);
        VanillaAndForgeCloud.appendEntries(out, target, cap);
        NativeEffectInheritance.appendEntries(out, target, cap);
        List<String> mergedProjs = getObservedProjectilesFor(target);
        for (String projId : mergedProjs) {
            String volleyKey = KnifeCombatMemory.VOLLEY + "|" + projId + "|";
            if (out.stream().anyMatch(e -> e.keyId().startsWith(volleyKey))
                    || KnifeCombatMemory.severed(target, KnifeCombatMemory.VOLLEY, projId)) continue;
            String shortName = projId.contains(":") ? projId.substring(projId.indexOf(':') + 1) : projId;
            String spec = "mod_proj|" + projId + "|实战捕获弹幕:" + shortName;
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL, 0, spec,
                    "[实战捕获·弹幕] " + shortName,
                    "直接偷走该生物战斗中亲手放过的原装弹幕（按 G 发射）",
                    cap != null && cap.hasSeveredKey("active_skill:" + spec)
            ));
        }

        ListTag summons = data.getList(TAG_OBS_SUMMON, Tag.TAG_STRING);
        for (int i = 0; i < summons.size(); i++) {
            String mobId = summons.getString(i);
            if (NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(mobId)) {
                continue;
            }
            String shortName = mobId.contains(":") ? mobId.substring(mobId.indexOf(':') + 1) : mobId;
            String spec = "summon_ally|" + mobId + "|实战捕获召唤:" + shortName;
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL, 0, spec,
                    "[实战捕获·召唤] " + shortName,
                    "直接召唤该生物战斗中召出的同款友方随从（按 G 释放）",
                    cap != null && cap.hasSeveredKey("active_skill:" + spec)
            ));
        }

        for (MobEffectInstance instance : KnifeCombatMemory.effects(target)) {
            MobEffect effect = instance.getEffect().value();
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect);
            if (id == null) continue;
            boolean positive = effect.getCategory() == MobEffectCategory.BENEFICIAL;
            String duration = instance.isInfiniteDuration() ? "永久" : String.format(Locale.ROOT, "%.1f 秒", instance.getDuration() / 20f);
            String key = KnifeCombatMemory.EFFECT_PREFIX + id;
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT, instance.getAmplifier(), key,
                    (positive ? "[实战捕获·增益] " : "[实战捕获·负面] ") + effect.getDisplayName().getString()
                            + " Lv." + (instance.getAmplifier() + 1),
                    (positive ? "捕获其自我强化" : "捕获其施加的异常状态") + " · " + duration + " · " + id,
                    cap != null && cap.hasSeveredKey(key)
            ));
        }

        return out;
    }
}

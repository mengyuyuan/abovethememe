package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Universal deep reflection inspector + zero-dependency optional mod bridges (Wither Storm, Cataclysm, etc.).
 * Discovers subclass GoalSelectors, live SynchedEntityData accessors, real DamageCap/NatureRegen hooks,
 * boss-specific projectiles/signature debuffs, and enforces Wither Storm severing in real time.
 */
public final class ModEntityDeepInspector {

    public record SynchedEntry(String key, String label, String valueStr, boolean priority) {
    }

    private record AccessorMeta(String key, String fieldName, String label, EntityDataAccessor<?> accessor, boolean priority) {
    }

    private static final class ClassMetadata {
        final List<Field> extraGoalSelectorFields = new ArrayList<>();
        final List<AccessorMeta> synchedAccessors = new ArrayList<>();
        final Map<String, AccessorMeta> accessorByKey = new HashMap<>();
        @Nullable Method damageCapMethod;
        @Nullable Method natureRegenMethod;
        @Nullable Field damageBucketField;
        boolean hasInvulnMechanic;
        boolean hasSummonOrRebirthMechanic;
        boolean hasTrueDamageMechanic;
    }

    private static final Map<Class<?>, ClassMetadata> META_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> MOD_PROJ_KEYWORDS = Set.of(
            "skull", "fireball", "missile", "howitzer", "orb", "bomb", "laser", "beam",
            "bolt", "rune", "acid", "spit", "shard", "spear", "bullet", "proj",
            "blast", "breath", "serpent", "bone", "spike", "wave", "strike", "cluster"
    );
    private static final Set<String> NOISE_PROJ_WORDS = Set.of(
            "entity", "living", "mob", "boss", "summon", "falling", "block", "minion", "pet"
    );

    private static final boolean HAS_WITHER_STORM = ModList.get().isLoaded("witherstormmod");
    private static final ResourceLocation WITHER_STORM_CLUSTER_ID = new ResourceLocation("witherstormmod", "block_cluster");
    @Nullable private static volatile EntityType<?> cachedBlockClusterType;
    private static volatile boolean blockClusterTypeResolved = false;

    private static final Map<String, List<String>> SPECIAL_PROJ_TOKENS = Map.of(
            "ignis", List.of("ignis", "fireball", "abyss", "flame"),
            "harbinger", List.of("wither", "missile", "laser", "death"),
            "leviathan", List.of("abyss", "blast", "orb", "mine"),
            "ender_guardian", List.of("ender", "guardian", "void", "bullet", "rune"),
            "netherite_monstrosity", List.of("lava", "bomb", "flare"),
            "maledictus", List.of("phantom", "halberd", "axe"),
            "scylla", List.of("storm", "serpent", "wave", "bolt"),
            "ancient_remnant", List.of("sandstorm", "ancient", "desert"),
            "symbiont", List.of("skull", "flame", "wither")
    );

    private static volatile boolean optionalBridgesRegistered = false;
    private static volatile boolean wsReflectionInit = false;
    @Nullable private static Method wsGetPhase;
    @Nullable private static Method wsMakeConsumptionLocked;
    @Nullable private static Method wsSetInvulnTicks;
    @Nullable private static Method wsSetOtherHeadsDisabled;
    @Nullable private static Field wsClusterRadius;
    @Nullable private static Field wsEntityConsumptionRadius;
    @Nullable private static Field wsDestroyBlocksTick;
    @Nullable private static Field wsShouldFollowUltimateTarget;

    private static volatile boolean wsApiReflectInit = false;
    @Nullable private static Method wsEvtGetWitherStorm;
    @Nullable private static Method wsConsumeSetAmount;
    @Nullable private static Method wsEvoSpeedSetMod;
    @Nullable private static Method wsFlySpeedSetSpeed;

    private ModEntityDeepInspector() {
    }

    public static boolean isWitherStorm(@Nullable Entity entity) {
        if (entity == null) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id != null && "witherstormmod".equals(id.getNamespace()) && "wither_storm".equals(id.getPath())) {
            return true;
        }
        return entity.getClass().getName().endsWith(".WitherStormEntity");
    }

    private static ClassMetadata getMetadata(Class<?> clazz) {
        return META_CACHE.computeIfAbsent(clazz, ModEntityDeepInspector::scanClassHierarchy);
    }

    private static ClassMetadata scanClassHierarchy(Class<?> root) {
        ClassMetadata meta = new ClassMetadata();
        for (Class<?> c = root; c != null && c != Object.class && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                String fname = f.getName();
                String lowerName = fname.toLowerCase(Locale.ROOT);
                try {
                    if (!Modifier.isStatic(f.getModifiers())) {
                        if (GoalSelector.class.isAssignableFrom(f.getType())
                                || (Collection.class.isAssignableFrom(f.getType()) && lowerName.contains("goal"))) {
                            f.setAccessible(true);
                            meta.extraGoalSelectorFields.add(f);
                        }
                        if ("damageBucket".equals(fname) && (f.getType() == float.class || f.getType() == double.class)) {
                            f.setAccessible(true);
                            meta.damageBucketField = f;
                        }
                        if (lowerName.contains("summon") || lowerName.contains("playdead") || lowerName.contains("symbiont")
                                || lowerName.contains("rebirth") || lowerName.contains("revive")) {
                            meta.hasSummonOrRebirthMechanic = true;
                        }
                        if (lowerName.contains("truedamage") || lowerName.contains("armorpierce") || lowerName.contains("pierce")) {
                            meta.hasTrueDamageMechanic = true;
                        }
                        if (lowerName.contains("invuln") || lowerName.contains("shield")) {
                            meta.hasInvulnMechanic = true;
                        }
                        continue;
                    }
                    if (EntityDataAccessor.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object raw = f.get(null);
                        if (raw instanceof EntityDataAccessor<?> accessor && !isNoisyAccessorName(fname)) {
                            String upper = fname.toUpperCase(Locale.ROOT);
                            String key = buildSynchedKey(c, fname);
                            boolean priority = isPriorityAccessor(upper);
                            String label = translateAccessorLabel(upper, fname);
                            AccessorMeta am = new AccessorMeta(key, fname, label, accessor, priority);
                            if (!meta.accessorByKey.containsKey(key)) {
                                meta.synchedAccessors.add(am);
                                meta.accessorByKey.put(key, am);
                            }
                            if (upper.contains("INVULN") || upper.contains("SHIELD")) {
                                meta.hasInvulnMechanic = true;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() != 0) {
                    continue;
                }
                String mname = m.getName();
                String lower = mname.toLowerCase(Locale.ROOT);
                try {
                    if ((mname.equals("DamageCap") || mname.equals("getDamageCap") || mname.equals("getDamageLimit")
                            || mname.equals("getMaxDamage") || mname.equals("DpsCap"))
                            && (m.getReturnType() == float.class || m.getReturnType() == double.class)) {
                        m.setAccessible(true);
                        if (meta.damageCapMethod == null) {
                            meta.damageCapMethod = m;
                        }
                    } else if ((mname.equals("NatureRegen") || mname.equals("getNatureRegen"))
                            && (m.getReturnType() == float.class || m.getReturnType() == double.class)) {
                        m.setAccessible(true);
                        if (meta.natureRegenMethod == null) {
                            meta.natureRegenMethod = m;
                        }
                    } else if (lower.contains("iscompletelyinvulnerable") || lower.contains("getinvulnerableticks")) {
                        meta.hasInvulnMechanic = true;
                    } else if (lower.contains("summon") || lower.contains("revive") || lower.contains("playdead")) {
                        meta.hasSummonOrRebirthMechanic = true;
                    } else if (lower.contains("truedamage") || lower.contains("armorpierce") || lower.contains("bypassarmor")) {
                        meta.hasTrueDamageMechanic = true;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return meta;
    }

    private static String buildSynchedKey(Class<?> owner, String fieldName) {
        String key = "synched:" + owner.getName() + "#" + fieldName;
        if (key.length() <= 240) {
            return key;
        }
        String simple = "synched:" + owner.getSimpleName() + "#" + fieldName;
        return simple.length() <= 240 ? simple : simple.substring(0, 240);
    }

    private static boolean isNoisyAccessorName(String fname) {
        String u = fname.toUpperCase(Locale.ROOT);
        if (u.contains("UUID") || u.contains("HOME_POS") || u.contains("TARGET_VEC") || u.contains("HEAD_TARGET")
                || u.contains("LOOK_STEP") || u.contains("MIRRORED") || u.contains("ANIMATION_TICK")
                || u.contains("HURT_HEAD_TIME") || u.contains("COOLDOWN") || u.endsWith("_ID")
                || u.equals("DATA_ID") || u.endsWith("_POS") || u.contains("ROT_")) {
            return true;
        }
        return !(isPriorityAccessor(u) || u.contains("FLAG") || u.contains("SPELL") || u.contains("HOLE")
                || u.contains("HEADS_DISABLED") || u.contains("AWAKEN") || u.contains("SLEEP")
                || u.contains("RAGE") || u.contains("ENRAG") || u.contains("MODE") || u.contains("FORM")
                || u.contains("STATE") || u.contains("POWER") || u.contains("CORRUPT")
                || u.contains("ACT") || u.contains("BLOCK") || u.contains("FLY") || u.contains("MELT")
                || u.contains("RUSH") || u.contains("CHARGE") || u.contains("OVERLOAD") || u.contains("STAGE")
                || u.contains("PHASE") || u.contains("CONSUMED") || u.contains("INVULN") || u.contains("SHIELD")
                || u.contains("LASER") || u.contains("BEAM") || u.contains("TONGUE"));
    }

    private static boolean isPriorityAccessor(String u) {
        return u.contains("PHASE") || u.contains("STAGE") || u.contains("SHIELD") || u.contains("INVULN")
                || u.contains("CONSUMED") || u.contains("LASER") || u.contains("OVERLOAD") || u.contains("MELT")
                || u.contains("RUSH") || u.contains("BLOCKING") || u.contains("AWAKEN") || u.contains("HEADS_DISABLED");
    }

    private static String translateAccessorLabel(String u, String rawName) {
        if (u.contains("SHIELD_DURABILITY")) return "护盾耐久 (" + rawName + ")";
        if (u.contains("SHIELD_BREAK")) return "破盾状态 (" + rawName + ")";
        if (u.contains("IS_SHIELD") || u.equals("SHIELD") || u.contains("HAS_SHIELD")) return "激活护盾 (" + rawName + ")";
        if (u.contains("BLOCKING")) return "格挡举盾 (" + rawName + ")";
        if (u.contains("STARTING_INVULN")) return "初生无敌护盾 (" + rawName + ")";
        if (u.contains("INVULN")) return "无敌庇护计时 (" + rawName + ")";
        if (u.contains("BOSS_PHASE") || u.equals("PHASE")) return "首领进化阶段 (" + rawName + ")";
        if (u.contains("STAGE")) return "首领战斗阶段 (" + rawName + ")";
        if (u.contains("CONSUMED")) return "吞噬计数积累 (" + rawName + ")";
        if (u.contains("LASER")) return "死亡激光模式 (" + rawName + ")";
        if (u.contains("OVERLOAD")) return "能量过载充能 (" + rawName + ")";
        if (u.contains("MELT_DOWN")) return "深渊熔毁狂暴 (" + rawName + ")";
        if (u.contains("RUSH_MODE")) return "狂暴冲锋模式 (" + rawName + ")";
        if (u.contains("HEADS_DISABLED")) return "副头颅瘫痪 (" + rawName + ")";
        if (u.contains("HOLE")) return "命令方块裂口暴露 (" + rawName + ")";
        if (u.contains("CHARGE")) return "蓄力冲锋状态 (" + rawName + ")";
        if (u.contains("AWAKEN") || u.contains("SLEEP") || u.contains("IS_ACT")) return "苏醒激活状态 (" + rawName + ")";
        if (u.contains("RAGE") || u.contains("ENRAG")) return "狂暴怒气状态 (" + rawName + ")";
        if (u.contains("SPELL")) return "法术咏唱类型 (" + rawName + ")";
        return rawName;
    }

    public static List<GoalSelector> collectAllGoalSelectors(Mob mob) {
        List<GoalSelector> out = new ArrayList<>();
        Set<GoalSelector> seen = new LinkedHashSet<>();
        if (mob.goalSelector != null && seen.add(mob.goalSelector)) {
            out.add(mob.goalSelector);
        }
        if (mob.targetSelector != null && seen.add(mob.targetSelector)) {
            out.add(mob.targetSelector);
        }
        ClassMetadata meta = getMetadata(mob.getClass());
        for (Field f : meta.extraGoalSelectorFields) {
            try {
                Object val = f.get(mob);
                if (val instanceof GoalSelector gs) {
                    if (seen.add(gs)) {
                        out.add(gs);
                    }
                } else if (val instanceof Collection<?> col) {
                    for (Object item : col) {
                        if (item instanceof GoalSelector gs && seen.add(gs)) {
                            out.add(gs);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    public static List<SynchedEntry> inspectSynchedData(LivingEntity target, @Nullable ISeveredCapability cap) {
        List<SynchedEntry> out = new ArrayList<>();
        ClassMetadata meta = getMetadata(target.getClass());
        for (AccessorMeta am : meta.synchedAccessors) {
            Object val;
            try {
                val = target.getEntityData().get(am.accessor());
            } catch (Throwable ignored) {
                continue;
            }
            if (!(val instanceof Boolean || val instanceof Byte || val instanceof Integer
                    || val instanceof Float || val instanceof Double || val instanceof Enum<?>)) {
                continue;
            }
            boolean nonZero;
            if (val instanceof Boolean b) {
                nonZero = b;
            } else if (val instanceof Byte b) {
                nonZero = b != 0;
            } else if (val instanceof Integer i) {
                nonZero = i != 0;
            } else if (val instanceof Float f) {
                nonZero = Math.abs(f) > 0.001f;
            } else if (val instanceof Double d) {
                nonZero = Math.abs(d) > 0.001;
            } else if (val instanceof Enum<?> e) {
                nonZero = e.ordinal() > 0;
            } else {
                nonZero = false;
            }
            boolean already = cap != null && cap.hasSeveredKey(am.key());
            if (!am.priority() && !nonZero && !already) {
                continue;
            }
            String formatted = val instanceof Float f
                    ? String.format(Locale.ROOT, "%.2f", f)
                    : (val instanceof Double d ? String.format(Locale.ROOT, "%.2f", d) : String.valueOf(val));
            out.add(new SynchedEntry(am.key(), am.label(), formatted, am.priority()));
        }
        return out;
    }

    public static double readSynchedNumericValue(LivingEntity target, String synchedKey) {
        AccessorMeta am = resolveAccessorMeta(target.getClass(), synchedKey);
        if (am == null) {
            return 4.0;
        }
        try {
            Object val = target.getEntityData().get(am.accessor());
            if (val instanceof Number n) {
                return Math.max(1.0, Math.min(20.0, n.doubleValue()));
            }
            if (val instanceof Boolean b) {
                return b ? 8.0 : 2.0;
            }
            if (val instanceof Enum<?> e) {
                return Math.max(2.0, Math.min(20.0, e.ordinal() * 3.0 + 2.0));
            }
        } catch (Throwable ignored) {
        }
        return 4.0;
    }

    @Nullable
    private static AccessorMeta resolveAccessorMeta(Class<?> clazz, String synchedKey) {
        if (synchedKey == null || !synchedKey.startsWith("synched:")) {
            return null;
        }
        ClassMetadata meta = getMetadata(clazz);
        AccessorMeta direct = meta.accessorByKey.get(synchedKey);
        if (direct != null) {
            return direct;
        }
        int hash = synchedKey.lastIndexOf('#');
        String fieldName = hash >= 0 ? synchedKey.substring(hash + 1) : "";
        if (!fieldName.isEmpty()) {
            for (AccessorMeta candidate : meta.synchedAccessors) {
                if (candidate.fieldName().equals(fieldName)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean suppressSynchedField(LivingEntity target, String synchedKey) {
        AccessorMeta am = resolveAccessorMeta(target.getClass(), synchedKey);
        if (am == null) {
            return false;
        }
        try {
            EntityDataAccessor rawAccessor = am.accessor();
            Object current = target.getEntityData().get(rawAccessor);
            if (current == null) {
                return false;
            }
            String u = am.fieldName().toUpperCase(Locale.ROOT);
            if (u.contains("LIFE") || u.endsWith("_HP") || u.equals("HEALTH")) {
                return false;
            }
            boolean invertBool = u.contains("DISABLED") || u.contains("BREAK") || u.contains("SLEEP");
            if (current instanceof Boolean) {
                target.getEntityData().set(rawAccessor, invertBool);
                return true;
            }
            if (current instanceof Byte) {
                target.getEntityData().set(rawAccessor, (byte) 0);
                return true;
            }
            if (current instanceof Integer) {
                target.getEntityData().set(rawAccessor, 0);
                return true;
            }
            if (current instanceof Float) {
                target.getEntityData().set(rawAccessor, 0.0f);
                return true;
            }
            if (current instanceof Double) {
                target.getEntityData().set(rawAccessor, 0.0d);
                return true;
            }
            if (current instanceof Enum<?> e) {
                Object[] constants = e.getDeclaringClass().getEnumConstants();
                if (constants != null && constants.length > 0) {
                    target.getEntityData().set(rawAccessor, constants[0]);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static float probeDamageCap(LivingEntity target) {
        ClassMetadata meta = getMetadata(target.getClass());
        if (meta.damageCapMethod == null) {
            return -1.0f;
        }
        try {
            Object res = meta.damageCapMethod.invoke(target);
            if (res instanceof Number n) {
                float val = n.floatValue();
                if (Float.isFinite(val) && val > 0.0f && val < 100000.0f) {
                    return val;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1.0f;
    }

    public static float probeNatureRegen(LivingEntity target) {
        ClassMetadata meta = getMetadata(target.getClass());
        if (meta.natureRegenMethod == null) {
            return 0.0f;
        }
        try {
            Object res = meta.natureRegenMethod.invoke(target);
            if (res instanceof Number n) {
                return Math.max(0.0f, n.floatValue());
            }
        } catch (Throwable ignored) {
        }
        return 0.0f;
    }

    public static boolean hasRealDamageCapOrInvuln(LivingEntity target) {
        if (isWitherStorm(target) || probeDamageCap(target) > 0.0f) {
            return true;
        }
        return getMetadata(target.getClass()).hasInvulnMechanic;
    }

    public static boolean hasRealNatureRegenOrShield(LivingEntity target) {
        if (target.getAbsorptionAmount() > 0.0f || probeNatureRegen(target) > 0.001f) {
            return true;
        }
        ClassMetadata meta = getMetadata(target.getClass());
        for (AccessorMeta am : meta.synchedAccessors) {
            String u = am.fieldName().toUpperCase(Locale.ROOT);
            if (u.contains("SHIELD") || u.contains("REGEN") || u.contains("HEAL")) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasRealSummonOrRebirth(LivingEntity target) {
        if (isWitherStorm(target)) {
            return true;
        }
        return getMetadata(target.getClass()).hasSummonOrRebirthMechanic;
    }

    public static boolean hasRealTrueDamage(LivingEntity target) {
        if (getMetadata(target.getClass()).hasTrueDamageMechanic) {
            return true;
        }
        if (target.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
            return target.getAttributeValue(Attributes.ATTACK_DAMAGE) >= 24.0;
        }
        return false;
    }

    public static void clearSubclassDamageBuckets(LivingEntity target) {
        ClassMetadata meta = getMetadata(target.getClass());
        if (meta.damageBucketField != null) {
            try {
                if (meta.damageBucketField.getType() == float.class) {
                    meta.damageBucketField.setFloat(target, 0.0f);
                } else {
                    meta.damageBucketField.setDouble(target, 0.0);
                }
            } catch (Throwable ignored) {
            }
        }
        if (isWitherStorm(target)) {
            ensureWitherStormReflection();
            if (wsSetInvulnTicks != null) {
                try {
                    wsSetInvulnTicks.invoke(target, 0);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @Nullable
    public static ResourceLocation findBestEntityProjectile(LivingEntity target) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        if (entityId == null || "minecraft".equals(entityId.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(entityId.getNamespace())) {
            return null;
        }
        String ns = entityId.getNamespace();
        String path = entityId.getPath().toLowerCase(Locale.ROOT);
        if (isWitherStorm(target)) {
            ResourceLocation flaming = new ResourceLocation("witherstormmod", "flaming_wither_skull");
            if (ForgeRegistries.ENTITY_TYPES.containsKey(flaming)) {
                return flaming;
            }
        }
        List<String> entityTokens = tokenize(path);
        // Boss-specific alias tokens so multi-boss mods like Cataclysm pick their signature attack!
        List<String> extraHints = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : SPECIAL_PROJ_TOKENS.entrySet()) {
            if (path.contains(e.getKey())) {
                extraHints.addAll(e.getValue());
            }
        }

        ResourceLocation bestRl = null;
        int bestScore = Integer.MIN_VALUE;
        for (EntityType<?> t : ForgeRegistries.ENTITY_TYPES.getValues()) {
            ResourceLocation rl = ForgeRegistries.ENTITY_TYPES.getKey(t);
            if (rl == null || !ns.equals(rl.getNamespace()) || rl.equals(entityId)) {
                continue;
            }
            String p = rl.getPath().toLowerCase(Locale.ROOT);
            boolean hasProjWord = false;
            for (String kw : MOD_PROJ_KEYWORDS) {
                if (p.contains(kw)) {
                    hasProjWord = true;
                    break;
                }
            }
            if (!hasProjWord) {
                continue;
            }
            boolean isMobLike = false;
            for (String nw : NOISE_PROJ_WORDS) {
                if (p.equals(nw) || p.endsWith("_" + nw) && !p.contains("bullet") && !p.contains("missile") && !p.contains("orb") && !p.contains("fireball")) {
                    isMobLike = true;
                    break;
                }
            }
            if (isMobLike && !p.contains("cluster")) {
                continue;
            }
            int score = 1;
            for (String tok : entityTokens) {
                if (tok.length() >= 3 && p.contains(tok)) {
                    score += 12;
                }
            }
            for (int i = 0; i < extraHints.size(); i++) {
                if (p.contains(extraHints.get(i))) {
                    score += Math.max(4, 15 - i * 2);
                }
            }
            if (score > bestScore) {
                bestScore = score;
                bestRl = rl;
            }
        }
        return bestRl;
    }

    public static String findMatchedSignatureEffect(LivingEntity target) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        if (entityId == null || "minecraft".equals(entityId.getNamespace())) {
            return "";
        }
        String ns = entityId.getNamespace();
        String path = entityId.getPath().toLowerCase(Locale.ROOT);
        if (isWitherStorm(target) || ("witherstormmod".equals(ns) && (path.contains("symbiont") || path.contains("sickened")))) {
            ResourceLocation wsEff = new ResourceLocation("witherstormmod", "wither_sickness");
            if (ForgeRegistries.MOB_EFFECTS.containsKey(wsEff)) {
                return wsEff.toString();
            }
        }
        List<String> hints = new ArrayList<>(tokenize(path));
        if (path.contains("ignis")) hints.addAll(List.of("blazing", "brand"));
        if (path.contains("leviathan")) hints.addAll(List.of("abyssal", "burn", "fear"));
        if (path.contains("maledictus")) hints.addAll(List.of("ghost", "sickness"));
        if (path.contains("monstrosity")) hints.add("monstrous");
        if (path.contains("remnant")) hints.addAll(List.of("curse", "desert"));
        if (path.contains("scylla")) hints.add("wetness");
        if (path.contains("amethyst")) hints.add("amethyst");

        for (Map.Entry<net.minecraft.resources.ResourceKey<MobEffect>, MobEffect> entry : ForgeRegistries.MOB_EFFECTS.getEntries()) {
            ResourceLocation effId = entry.getKey().location();
            MobEffect eff = entry.getValue();
            if (eff == null || eff.getCategory() != MobEffectCategory.HARMFUL || !ns.equals(effId.getNamespace())) {
                continue;
            }
            String ep = effId.getPath().toLowerCase(Locale.ROOT);
            for (String hint : hints) {
                if (hint.length() >= 4 && ep.contains(hint)) {
                    return effId.toString();
                }
            }
        }
        return "";
    }

    private static List<String> tokenize(String s) {
        List<String> list = new ArrayList<>();
        for (String part : s.split("_")) {
            if (!part.isEmpty() && !"the".equals(part) && !"entity".equals(part) && !"ender".equals(part)) {
                list.add(part);
            }
        }
        return list;
    }

    private static synchronized void ensureWitherStormReflection() {
        if (wsReflectionInit) {
            return;
        }
        if (!HAS_WITHER_STORM) {
            wsReflectionInit = true;
            return;
        }
        try {
            Class<?> wsClass = Class.forName("nonamecrackers2.witherstormmod.common.entity.WitherStormEntity");
            wsGetPhase = findPublicMethod(wsClass, "getPhase");
            wsMakeConsumptionLocked = findPublicMethod(wsClass, "makeConsumptionLocked", boolean.class);
            wsSetInvulnTicks = findPublicMethod(wsClass, "setInvulnerableTicks", int.class);
            wsSetOtherHeadsDisabled = findPublicMethod(wsClass, "setOtherHeadsDisabled", boolean.class);
            wsClusterRadius = findDeclaredField(wsClass, "clusterRadius");
            wsEntityConsumptionRadius = findDeclaredField(wsClass, "entityConsumptionRadius");
            wsDestroyBlocksTick = findDeclaredField(wsClass, "destroyBlocksTick");
            wsShouldFollowUltimateTarget = findDeclaredField(wsClass, "shouldFollowUltimateTarget");
        } catch (Throwable ignored) {
        } finally {
            wsReflectionInit = true;
        }
    }

    @Nullable
    private static Method findPublicMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getMethod(name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Field findDeclaredField(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void enforceWitherStormSeveredState(LivingEntity entity, @Nullable ISeveredCapability cap) {
        if (cap == null || !isWitherStorm(entity) || entity.level().isClientSide) {
            return;
        }
        ensureWitherStormReflection();
        boolean tractorSevered = cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR);
        boolean devourSevered = cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR);
        boolean coreSevered = cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_CORE)
                || cap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP);

        if (tractorSevered) {
            try {
                if (wsEntityConsumptionRadius != null) {
                    wsEntityConsumptionRadius.setInt(entity, 0);
                }
                if (wsSetOtherHeadsDisabled != null && (entity.tickCount + entity.getId()) % 20 == 0) {
                    wsSetOtherHeadsDisabled.invoke(entity, true);
                }
            } catch (Throwable ignored) {
            }
        }
        if (devourSevered) {
            try {
                if (wsMakeConsumptionLocked != null) {
                    wsMakeConsumptionLocked.invoke(entity, true);
                }
                if (wsClusterRadius != null) {
                    wsClusterRadius.setFloat(entity, 0.0f);
                }
                if (wsDestroyBlocksTick != null) {
                    wsDestroyBlocksTick.setInt(entity, 200);
                }
            } catch (Throwable ignored) {
            }
            if (entity.level() instanceof ServerLevel sl && (entity.tickCount + entity.getId()) % 3 == 0) {
                EntityType<?> clusterType = getCachedBlockClusterType();
                if (clusterType != null) {
                    for (Entity nearby : sl.getEntities(entity, entity.getBoundingBox().inflate(48.0),
                            e -> e.getType() == clusterType && e.tickCount <= 3)) {
                        nearby.discard();
                    }
                }
            }
        }
        if (coreSevered) {
            try {
                if (wsSetInvulnTicks != null) {
                    wsSetInvulnTicks.invoke(entity, 0);
                }
            } catch (Throwable ignored) {
            }
        }
        if ((cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_FLIGHT) || cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS))
                && wsShouldFollowUltimateTarget != null) {
            try {
                wsShouldFollowUltimateTarget.setBoolean(entity, false);
            } catch (Throwable ignored) {
            }
        }
    }

    @Nullable
    private static EntityType<?> getCachedBlockClusterType() {
        if (!HAS_WITHER_STORM) {
            return null;
        }
        if (!blockClusterTypeResolved) {
            cachedBlockClusterType = ForgeRegistries.ENTITY_TYPES.getValue(WITHER_STORM_CLUSTER_ID);
            blockClusterTypeResolved = true;
        }
        return cachedBlockClusterType;
    }

    public static int getWitherStormPhase(LivingEntity storm) {
        if (!isWitherStorm(storm)) {
            return -1;
        }
        ensureWitherStormReflection();
        if (wsGetPhase == null) {
            return -1;
        }
        try {
            Object res = wsGetPhase.invoke(storm);
            return res instanceof Number n ? n.intValue() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void registerOptionalModEventBridges() {
        if (optionalBridgesRegistered) {
            return;
        }
        if (!HAS_WITHER_STORM) {
            optionalBridgesRegistered = true;
            return;
        }
        try {
            Class<?> baseEvent = Class.forName("nonamecrackers2.witherstormmod.api.common.event.WitherStormEvent");
            wsEvtGetWitherStorm = findPublicMethod(baseEvent, "getWitherStorm");

            try {
                Class<? extends Event> consumeCls = (Class<? extends Event>) Class.forName(
                        "nonamecrackers2.witherstormmod.api.common.event.WitherStormConsumeEvent");
                wsConsumeSetAmount = findPublicMethod(consumeCls, "setConsumedAmount", int.class);
                MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (Class) consumeCls,
                        (Consumer<Event>) ModEntityDeepInspector::onWitherStormConsume);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Optional WitherStormConsumeEvent bridge skipped: {}", t.toString());
            }

            try {
                Class<? extends Event> evoSpeedCls = (Class<? extends Event>) Class.forName(
                        "nonamecrackers2.witherstormmod.api.common.event.WitherStormModifyEvolutionSpeedEvent");
                wsEvoSpeedSetMod = findPublicMethod(evoSpeedCls, "setEvolutionSpeedModifier", double.class);
                MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (Class) evoSpeedCls,
                        (Consumer<Event>) ModEntityDeepInspector::onWitherStormEvoSpeed);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Optional WitherStormModifyEvolutionSpeedEvent bridge skipped: {}", t.toString());
            }

            try {
                Class<? extends Event> flySpeedCls = (Class<? extends Event>) Class.forName(
                        "nonamecrackers2.witherstormmod.api.common.event.WitherStormModifyFlyingSpeedEvent");
                wsFlySpeedSetSpeed = findPublicMethod(flySpeedCls, "setSpeed", double.class);
                MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (Class) flySpeedCls,
                        (Consumer<Event>) ModEntityDeepInspector::onWitherStormFlySpeed);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Optional WitherStormModifyFlyingSpeedEvent bridge skipped: {}", t.toString());
            }

            wsApiReflectInit = wsEvtGetWitherStorm != null;
        } catch (Throwable t) {
            AboveTheMemeMod.LOGGER.debug("Optional WitherStorm API bridge skipped: {}", t.toString());
        } finally {
            optionalBridgesRegistered = true;
        }
    }

    @Nullable
    private static LivingEntity extractEventStorm(Event event) {
        if (!wsApiReflectInit || wsEvtGetWitherStorm == null) {
            return null;
        }
        try {
            Object res = wsEvtGetWitherStorm.invoke(event);
            return res instanceof LivingEntity le ? le : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void onWitherStormConsume(Event event) {
        LivingEntity storm = extractEventStorm(event);
        if (storm == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(storm).orElse(null);
        if (cap != null && (cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR)
                || cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR))) {
            try {
                if (wsConsumeSetAmount != null) {
                    wsConsumeSetAmount.invoke(event, 0);
                }
                if (event.isCancelable()) {
                    event.setCanceled(true);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void onWitherStormEvoSpeed(Event event) {
        LivingEntity storm = extractEventStorm(event);
        if (storm == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(storm).orElse(null);
        if (cap != null && cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR)) {
            try {
                if (wsEvoSpeedSetMod != null) {
                    wsEvoSpeedSetMod.invoke(event, 0.0d);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void onWitherStormFlySpeed(Event event) {
        LivingEntity storm = extractEventStorm(event);
        if (storm == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(storm).orElse(null);
        if (cap != null && (cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_FLIGHT)
                || cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS))) {
            try {
                if (wsFlySpeedSetSpeed != null) {
                    wsFlySpeedSetSpeed.invoke(event, 0.0d);
                }
            } catch (Throwable ignored) {
            }
        }
    }
}

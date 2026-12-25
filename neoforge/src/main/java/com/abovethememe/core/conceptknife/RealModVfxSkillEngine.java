package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.util.EntityUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Pure-reflection real mod VFX / Boss attack entity engine.
 * Spawns genuine mod attack entities (Cataclysm beams/flame strikes/void runes/abyss blasts,
 * Legendary Monsters annihilation/energy/lightning beams & pillars/ice spikes,
 * Ice & Fire dragon charges & hydra breath, etc.) with authentic parameters instead of vanilla particle stand-ins.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class RealModVfxSkillEngine {

    private static final String TAG_IAF_ELEM = "abovethememe:iaf_charge_elem";
    private static final String TAG_IAF_CASTER = "abovethememe:iaf_charge_caster";
    private static final String TAG_IAF_DMG = "abovethememe:iaf_charge_dmg";
    private static final String TAG_IAF_DONE = "abovethememe:iaf_impact_done";

    private static final ConcurrentHashMap<ResourceLocation, List<ResourceLocation>> AUTO_DISCOVERED_ATTACKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, List<CodeSpawnToken>> CLASS_CP_REFS_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Map<String, ResourceLocation>> NAMESPACE_MISC_ENTITY_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> NAMESPACE_MISC_ENTITY_ENRICHED = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<ResourceLocation, Boolean> NON_LIVING_ATTACK_TYPE_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, SoundEvent> IAF_SOUND_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, ActiveDragonBreath> ACTIVE_DRAGON_BREATHS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, ActivePlayerBeam> ACTIVE_PLAYER_BEAMS = new ConcurrentHashMap<>();
    private static final Set<String> LOGGED_FAILURES = ConcurrentHashMap.newKeySet();

    private static final List<String> ATTACK_ENTITY_TOKENS = List.of(
            "beam", "bolt", "meteor", "blast", "orb", "wave", "slash", "strike",
            "projectile", "missile", "void", "shadow", "wither", "flame", "fire",
            "ice", "lightning", "magic", "spell", "attack", "shot", "spear",
            "arrow", "curse", "laser", "breath"
    );
    private static final Set<String> TRACKED_PLAYER_BEAM_IDS = Set.of(
            "cataclysm:abyss_blast", "cataclysm:death_laser_beam", "legendary_monsters:energy_beam"
    );

    private static volatile boolean iafReflectionInit = false;
    @Nullable private static Method iafCauseFireDmg;
    @Nullable private static Method iafCauseIceDmg;
    @Nullable private static Method iafCauseLightningDmg;
    @Nullable private static Class<?> iafSoundRegistryClass;

    private static final Set<String> SPORE_SIGNATURE_MOBS = Set.of(
            "gazenbreacher", "kraken", "hindenburg", "hohlfresser", "howitzer", "leviathan",
            "sieger", "verfall", "brute", "ogre", "busser", "chemist", "spitter",
            "biobloob", "licker", "hollen", "usurper"
    );
    private static final Set<String> SCULKHORDE_SIGNATURE_MOBS = Set.of(
            "sculk_spitter", "sculk_guardian", "sculk_brood_hatcher", "sculk_brood_spitter",
            "sculk_ghast", "sculk_enderman", "angel_of_reaping"
    );
    private static final Set<String> PHAYRIOSIS_ADVANCED_MOBS = Set.of(
            "gory_beast", "monstrosity", "primal_assaulter", "primal_hatchery", "primal_hunter",
            "primal_injector", "primal_spitter", "primal_tank", "seeder"
    );
    private static final Set<String> PHAYRIOSIS_SONIC_MOBS = Set.of(
            "converted_bear", "converted_camel", "converted_dolphin", "converted_enderman",
            "converted_evoker", "converted_golem", "converted_horse", "converted_llama",
            "converted_phantom", "converted_ravager", "converted_sniffer", "converted_vindicator", "converted_witch"
    );
    private static final Set<String> PHAYRIOSIS_ELITE_MOBS = Set.of(
            "gory_titan", "immaculate_blightlord", "immaculate_bomber", "immaculate_kingdom",
            "immaculate_multiplier", "immaculate_resistor", "immaculate_stalker",
            "immaculate_strangulator", "immaculate_whisperer", "victim"
    );

    private static final List<String> GROUND_FORMATION_KEYWORDS = List.of(
            "spike", "fang", "rune", "strike", "pillar", "halberd", "tentacle", "jet", "geyser", "thorn", "blade"
    );

    private static final List<String> BEAM_AOE_KEYWORDS = List.of(
            "beam", "laser", "blast", "wave", "tornado", "vortex", "sandstorm", "earthquake", "shockwave", "nova", "ray"
    );

    private RealModVfxSkillEngine() {
    }

    public static void clearRuntimeCaches() {
        AUTO_DISCOVERED_ATTACKS.clear();
        NAMESPACE_MISC_ENTITY_CACHE.clear();
        NAMESPACE_MISC_ENTITY_ENRICHED.clear();
        NON_LIVING_ATTACK_TYPE_CACHE.clear();
        ACTIVE_DRAGON_BREATHS.clear();
        ACTIVE_PLAYER_BEAMS.clear();
    }

    private static void logFailureOnce(String key, Throwable t) {
        if (LOGGED_FAILURES.add(key)) {
            AboveTheMemeMod.LOGGER.warn("[RealModVfx] {}: {}", key, t.toString());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() == null) {
            return;
        }
        UUID uid = event.getEntity().getUUID();
        ACTIVE_DRAGON_BREATHS.remove(uid);
        ACTIVE_PLAYER_BEAMS.remove(uid);
    }

    public static boolean hasSignatureModVfx(@Nullable ResourceLocation entityId) {
        if (entityId == null) {
            return false;
        }
        String ns = entityId.getNamespace();
        String path = entityId.getPath().toLowerCase(Locale.ROOT);
        if ("minecraft".equals(ns) || AboveTheMemeMod.MOD_ID.equals(ns)) {
            return false;
        }
        if ("witherstormmod".equals(ns)) {
            return "withered_symbiont".equals(path) || path.contains("symbiont")
                    || path.contains("tentacle") || "wither_storm".equals(path);
        }
        if ("iceandfire".equals(ns)) {
            return (path.contains("dragon") && !path.contains("skull") && !path.contains("egg")
                    && !path.contains("multipart") && !path.contains("arrow"))
                    || (path.contains("hydra") && !path.contains("multipart") && !path.contains("arrow"))
                    || (path.contains("sea_serpent") && !path.contains("arrow") && !path.contains("bubbles"))
                    || (path.contains("stymphalian") && !path.contains("feather") && !path.contains("arrow"))
                    || "pixie".equals(path)
                    || "dread_lich".equals(path)
                    || "ghost".equals(path);
        }
        if ("cataclysm".equals(ns)) {
            return "ignis".equals(path) || "ignited_revenant".equals(path)
                    || "the_harbinger".equals(path) || "the_prowler".equals(path) || "the_watcher".equals(path)
                    || "the_leviathan".equals(path) || "the_baby_leviathan".equals(path)
                    || "ender_guardian".equals(path) || "ender_golem".equals(path) || "endermaptera".equals(path)
                    || "netherite_monstrosity".equals(path)
                    || "amethyst_crab".equals(path)
                    || "maledictus".equals(path) || "aptrgangr".equals(path)
                    || "ancient_remnant".equals(path)
                    || "wadjet".equals(path) || "kobolediator".equals(path)
                    || "scylla".equals(path) || "clawdian".equals(path) || "cindaria".equals(path)
                    || "deepling_brute".equals(path) || "deepling".equals(path) || "deepling_warlock".equals(path)
                    || "lionfish".equals(path) || "symbiocto".equals(path);
        }
        if ("legendary_monsters".equals(ns)) {
            return "the_obliterator".equals(path)
                    || "annihilation_pursuer".equals(path)
                    || "flameborn_guard".equals(path)
                    || "flame_drifter".equals(path)
                    || "lava_eater".equals(path)
                    || "frostbitten_golem".equals(path)
                    || "cloud_golem".equals(path)
                    || "hovering_hurricane".equals(path)
                    || "shulker_mimic".equals(path)
                    || "posessed_paladin".equals(path)
                    || "ancient_guardian".equals(path)
                    || "withered_abomination".equals(path)
                    || "overgrown_colossus".equals(path)
                    || "skeletosaurus".equals(path)
                    || "dune_sentinel".equals(path);
        }
        if ("alexsmobs".equals(ns)) {
            return "crimson_mosquito".equals(path)
                    || "warped_mosco".equals(path)
                    || "guster".equals(path)
                    || "cachalot_whale".equals(path)
                    || "froststalker".equals(path)
                    || "flutter".equals(path)
                    || "void_worm".equals(path)
                    || "mudskipper".equals(path);
        }
        if ("celestisynth".equals(ns)) {
            return "rainfall_turret".equals(path) || "traverser".equals(path);
        }
        if ("spore".equals(ns)) {
            return SPORE_SIGNATURE_MOBS.contains(path);
        }
        if ("sculkhorde".equals(ns)) {
            return SCULKHORDE_SIGNATURE_MOBS.contains(path);
        }
        if ("phayriosisreborn".equals(ns)) {
            return "converted_skeleton".equals(path)
                    || PHAYRIOSIS_ADVANCED_MOBS.contains(path)
                    || PHAYRIOSIS_SONIC_MOBS.contains(path)
                    || PHAYRIOSIS_ELITE_MOBS.contains(path);
        }
        if ("mutationcraft".equals(ns)) {
            return "parasitic_shooter".equals(path) || "flayer".equals(path);
        }
        return false;
    }

    public static boolean hasAutoModVfx(@Nullable LivingEntity target) {
        if (target == null) {
            return false;
        }
        ResourceLocation entityId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (entityId == null) {
            return false;
        }
        if (hasSignatureModVfx(entityId)) {
            return true;
        }
        String ns = entityId.getNamespace();
        String path = entityId.getPath().toLowerCase(Locale.ROOT);
        if ("minecraft".equals(ns) || AboveTheMemeMod.MOD_ID.equals(ns)
                || ModEntityDeepInspector.isWitherStorm(target)
                || NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(entityId.toString())) {
            return false;
        }
        if ("iceandfire".equals(ns) && (path.contains("gorgon") || path.contains("medusa")
                || path.contains("skull") || path.contains("egg"))) {
            return false;
        }
        return !discoverAttackEntitiesFor(target).isEmpty();
    }

    public static List<ResourceLocation> discoverAttackEntitiesFor(@Nullable LivingEntity target) {
        if (target == null) {
            return List.of();
        }
        ResourceLocation entityId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (entityId == null || "minecraft".equals(entityId.getNamespace())
                || AboveTheMemeMod.MOD_ID.equals(entityId.getNamespace())) {
            return List.of();
        }
        ServerLevel probeSl = target.level() instanceof ServerLevel sl ? sl : null;
        List<ResourceLocation> cached = AUTO_DISCOVERED_ATTACKS.get(entityId);
        String ns = entityId.getNamespace();
        LinkedHashSet<ResourceLocation> found = new LinkedHashSet<>();

        // 1. Live combat sniffer results (always check live observations before falling back to static cache)
        for (String obs : DynamicModBehaviorSniffer.getObservedProjectilesFor(target)) {
            ResourceLocation rl = ResourceLocation.tryParse(obs);
            if (rl != null && !NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(obs)
                    && !isExcludedMiscPath(rl.getPath().toLowerCase(Locale.ROOT))) {
                found.add(rl);
            }
        }
        if (cached != null) {
            if (found.isEmpty()) {
                return cached;
            }
            found.addAll(cached);
            List<ResourceLocation> merged = usableAttacks(probeSl, found);
            if (probeSl != null) {
                AUTO_DISCOVERED_ATTACKS.put(entityId, merged);
            }
            return merged;
        }

        // 2. Class-hierarchy, AI Goal & Brain behavior bytecode scan (same-namespace + package-matched cross-namespace)
        scanClassHierarchyForAttacks(probeSl, target.getClass(), ns, found);
        if (target instanceof Mob mob) {
            for (GoalSelector selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
                try {
                    for (WrappedGoal wg : new ArrayList<>(selector.getAvailableGoals())) {
                        if (wg != null && wg.getGoal() != null) {
                            scanClassHierarchyForAttacks(probeSl, wg.getGoal().getClass(), ns, found);
                        }
                    }
                } catch (Throwable t) {
                    logFailureOnce("goal_scan:" + entityId, t);
                }
            }
        }
        for (String behaviorClass : ModEntityDeepInspector.collectBrainBehaviorClassNames(target)) {
            try {
                Class<?> bCls = Class.forName(behaviorClass, false, RealModVfxSkillEngine.class.getClassLoader());
                scanClassHierarchyForAttacks(probeSl, bCls, ns, found);
            } catch (Throwable t) {
                logFailureOnce("brain_class:" + behaviorClass, t);
            }
        }

        List<ResourceLocation> result = usableAttacks(probeSl, found);
        // A client cannot verify entity classes. Never seed the integrated server's cache with guesses.
        if (probeSl == null) {
            return result;
        }
        if (AUTO_DISCOVERED_ATTACKS.size() >= 512) {
            AUTO_DISCOVERED_ATTACKS.clear();
        }
        AUTO_DISCOVERED_ATTACKS.put(entityId, result);
        return result;
    }

    private static List<ResourceLocation> usableAttacks(@Nullable ServerLevel level, Set<ResourceLocation> candidates) {
        // MISC can also contain living helpers. Validate matched candidates before the cap,
        // without constructing every registered MISC entity in the namespace.
        return candidates.stream().filter(id -> {
            if (level == null) {
                return true;
            }
            EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            return type != null && isVerifiedNonLivingAttackType(level, type, id, id.getPath());
        }).limit(3).toList();
    }

    @Nullable
    public static ResourceLocation discoverGoalAttackEntity(@Nullable String goalClassName, @Nullable String ns) {
        if (goalClassName == null || goalClassName.isEmpty() || ns == null || ns.isEmpty()
                || "minecraft".equals(ns) || AboveTheMemeMod.MOD_ID.equals(ns)) {
            return null;
        }
        try {
            Class<?> cls = Class.forName(goalClassName, false, RealModVfxSkillEngine.class.getClassLoader());
            LinkedHashSet<ResourceLocation> found = new LinkedHashSet<>();
            scanClassHierarchyForAttacks(null, cls, ns, found);
            return found.isEmpty() ? null : found.iterator().next();
        } catch (Throwable t) {
            logFailureOnce("goal_class:" + goalClassName, t);
            return null;
        }
    }

    private static void scanClassHierarchyForAttacks(@Nullable ServerLevel sl, Class<?> leaf, String ns, Set<ResourceLocation> out) {
        Map<String, ResourceLocation> sameNsMap = getNamespaceAttackEntities(sl, ns);
        for (Class<?> c = leaf; c != null && c != Object.class
                && !c.getName().startsWith("net.minecraft.")
                && !c.getName().startsWith("com.abovethememe."); c = c.getSuperclass()) {
            for (CodeSpawnToken token : readCodeSpawnTokens(c)) {
                ResourceLocation matched = sameNsMap.isEmpty()
                        ? null
                        : matchMiscEntityByNormalizedClass(sameNsMap, token.normalizedToken());
                if (matched != null) {
                    out.add(matched);
                    continue;
                }
                ResourceLocation cross = matchCrossNamespaceAttackEntity(sl, ns, token);
                if (cross != null) {
                    out.add(cross);
                }
            }
        }
    }

    @Nullable
    private static ResourceLocation matchCrossNamespaceAttackEntity(@Nullable ServerLevel sl, String casterNs, CodeSpawnToken token) {
        if (token.packageHint() == null || token.packageHint().isEmpty()) {
            return null;
        }
        String pkgNorm = token.packageHint().toLowerCase(Locale.ROOT).replace("_", "");
        Set<String> seenNs = new HashSet<>();
        for (ResourceLocation rl : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.keySet()) {
            String otherNs = rl.getNamespace();
            if (otherNs.equals(casterNs) || "minecraft".equals(otherNs) || AboveTheMemeMod.MOD_ID.equals(otherNs)) {
                continue;
            }
            if (!seenNs.add(otherNs)) {
                continue;
            }
            String nsNorm = otherNs.toLowerCase(Locale.ROOT).replace("_", "");
            if (nsNorm.length() < 3 || !(pkgNorm.startsWith(nsNorm + "/") || pkgNorm.contains("/" + nsNorm + "/"))) {
                continue;
            }
            Map<String, ResourceLocation> otherMap = getNamespaceAttackEntities(sl, otherNs);
            if (!otherMap.isEmpty()) {
                ResourceLocation matched = matchMiscEntityByNormalizedClass(otherMap, token.normalizedToken());
                if (matched != null) {
                    return matched;
                }
            }
        }
        return null;
    }

    private static Map<String, ResourceLocation> getNamespaceAttackEntities(@Nullable ServerLevel sl, String ns) {
        Map<String, ResourceLocation> map = NAMESPACE_MISC_ENTITY_CACHE.get(ns);
        if (map != null && (sl == null || NAMESPACE_MISC_ENTITY_ENRICHED.contains(ns))) {
            return map;
        }
        Map<String, ResourceLocation> built = new HashMap<>();
        for (EntityType<?> t : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream().toList()) {
            ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t);
            if (rl == null || !ns.equals(rl.getNamespace())) {
                continue;
            }
            String p = rl.getPath().toLowerCase(Locale.ROOT);
            if (isExcludedMiscPath(p) || NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(rl.toString())) {
                continue;
            }
            if (t.getCategory() != MobCategory.MISC) {
                if (!isVerifiedNonLivingAttackType(sl, t, rl, p)) {
                    continue;
                }
            }
            built.put(normalizeToken(p), rl);
        }
        NAMESPACE_MISC_ENTITY_CACHE.put(ns, built);
        if (sl != null) {
            NAMESPACE_MISC_ENTITY_ENRICHED.add(ns);
        }
        return built;
    }

    private static boolean isVerifiedNonLivingAttackType(@Nullable ServerLevel sl, EntityType<?> type,
                                                         ResourceLocation rl, String pathLower) {
        Boolean cached = NON_LIVING_ATTACK_TYPE_CACHE.get(rl);
        if (cached != null) {
            return cached;
        }
        if (sl == null) {
            return containsAny(pathLower, ATTACK_ENTITY_TOKENS);
        }
        boolean ok = false;
        Entity probe = null;
        try {
            probe = type.create(sl);
            ok = probe != null && !(probe instanceof LivingEntity);
        } catch (Throwable t) {
            logFailureOnce("nonliving_probe:" + rl, t);
        } finally {
            if (probe != null) {
                try {
                    probe.discard();
                } catch (Throwable t) {
                    logFailureOnce("nonliving_discard:" + rl, t);
                }
            }
        }
        NON_LIVING_ATTACK_TYPE_CACHE.put(rl, ok);
        return ok;
    }

    @Nullable
    private static ResourceLocation matchMiscEntityByNormalizedClass(Map<String, ResourceLocation> miscMap, String normClass) {
        if (normClass.length() < 3) {
            return null;
        }
        ResourceLocation exact = miscMap.get(normClass);
        if (exact != null) {
            return exact;
        }
        ResourceLocation best = null;
        int bestLen = 0;
        for (Map.Entry<String, ResourceLocation> e : miscMap.entrySet()) {
            String key = e.getKey();
            if (key.length() >= 4 && (normClass.equals(key) || normClass.contains(key)) && key.length() > bestLen) {
                best = e.getValue();
                bestLen = key.length();
            }
        }
        return best;
    }

    private record CodeSpawnToken(String normalizedToken, @Nullable String packageHint) {
    }

    private static List<CodeSpawnToken> readCodeSpawnTokens(Class<?> cls) {
        return CLASS_CP_REFS_CACHE.computeIfAbsent(cls.getName(), className -> {
            List<CodeSpawnToken> out = new ArrayList<>();
            ClassLoader cl = cls.getClassLoader();
            if (cl == null) {
                return out;
            }
            String resource = className.replace('.', '/') + ".class";
            try (InputStream raw = cl.getResourceAsStream(resource)) {
                if (raw == null) {
                    return out;
                }
                DataInputStream dis = new DataInputStream(new BufferedInputStream(raw));
                if (dis.readInt() != 0xCAFEBABE) {
                    return out;
                }
                dis.readUnsignedShort(); // minor
                dis.readUnsignedShort(); // major
                int cpCount = dis.readUnsignedShort();
                Map<Integer, String> utf8s = new HashMap<>();
                Map<Integer, Integer> classNameIndices = new HashMap<>();
                Map<Integer, int[]> memberRefs = new HashMap<>();
                Map<Integer, int[]> nameAndTypes = new HashMap<>();
                for (int i = 1; i < cpCount; i++) {
                    int tag = dis.readUnsignedByte();
                    switch (tag) {
                        case 1 -> utf8s.put(i, dis.readUTF());
                        case 3, 4, 17, 18 -> dis.readInt();
                        case 5, 6 -> {
                            dis.readLong();
                            i++; // Long & Double occupy two constant-pool entries per JVMS 4.4.5
                        }
                        case 7 -> classNameIndices.put(i, dis.readUnsignedShort());
                        case 8, 16, 19, 20 -> dis.readUnsignedShort();
                        case 9, 10, 11 -> memberRefs.put(i, new int[]{dis.readUnsignedShort(), dis.readUnsignedShort()});
                        case 12 -> nameAndTypes.put(i, new int[]{dis.readUnsignedShort(), dis.readUnsignedShort()});
                        case 15 -> {
                            dis.readUnsignedByte();
                            dis.readUnsignedShort();
                        }
                        default -> {
                            return out; // Unknown CP tag: abort cleanly
                        }
                    }
                }
                skipExact(dis, 6L); // access_flags, this_class, super_class
                int ifaceCount = dis.readUnsignedShort();
                skipExact(dis, ifaceCount * 2L);
                int fieldCount = dis.readUnsignedShort();
                for (int f = 0; f < fieldCount; f++) {
                    skipExact(dis, 6L);
                    int attrCount = dis.readUnsignedShort();
                    for (int a = 0; a < attrCount; a++) {
                        dis.readUnsignedShort();
                        long len = Integer.toUnsignedLong(dis.readInt());
                        skipExact(dis, len);
                    }
                }
                Set<String> seen = new HashSet<>();
                int methodCount = dis.readUnsignedShort();
                for (int m = 0; m < methodCount; m++) {
                    skipExact(dis, 6L);
                    int attrCount = dis.readUnsignedShort();
                    for (int a = 0; a < attrCount; a++) {
                        int attrNameIdx = dis.readUnsignedShort();
                        int attrLen = dis.readInt();
                        if (attrLen < 0) {
                            return out;
                        }
                        if (!"Code".equals(utf8s.get(attrNameIdx)) || attrLen < 12) {
                            skipExact(dis, attrLen);
                            continue;
                        }
                        byte[] codeAttr = new byte[attrLen];
                        dis.readFully(codeAttr);
                        scanCodeAttributeForSpawnTokens(codeAttr, utf8s, classNameIndices, memberRefs, nameAndTypes, seen, out);
                    }
                }
            } catch (Throwable t) {
                logFailureOnce("cp_scan:" + cls.getName(), t);
            }
            return out;
        });
    }

    private static void scanCodeAttributeForSpawnTokens(byte[] codeAttr, Map<Integer, String> utf8s,
                                                        Map<Integer, Integer> classNameIndices,
                                                        Map<Integer, int[]> memberRefs,
                                                        Map<Integer, int[]> nameAndTypes,
                                                        Set<String> seen, List<CodeSpawnToken> out) {
        int codeLen = ((codeAttr[4] & 0xFF) << 24) | ((codeAttr[5] & 0xFF) << 16)
                | ((codeAttr[6] & 0xFF) << 8) | (codeAttr[7] & 0xFF);
        if (codeLen <= 0 || 8 + codeLen > codeAttr.length) {
            return;
        }
        int end = 8 + codeLen;
        boolean seenNew = false;
        boolean hasSpawnOrCreateCall = false;
        Set<Integer> instantiatedClassIndices = new HashSet<>();
        List<int[]> staticFieldRefs = new ArrayList<>();

        int pc = 8;
        while (pc < end) {
            int op = codeAttr[pc] & 0xFF;
            switch (op) {
                case 0xBB -> { // NEW
                    if (pc + 2 < end) {
                        int cpIdx = readU2(codeAttr, pc + 1);
                        instantiatedClassIndices.add(cpIdx);
                        seenNew = true;
                    }
                    pc += 3;
                }
                case 0xB2 -> { // GETSTATIC
                    if (pc + 2 < end) {
                        int[] ref = memberRefs.get(readU2(codeAttr, pc + 1));
                        if (ref != null) {
                            int[] nt = nameAndTypes.get(ref[1]);
                            if (nt != null) {
                                staticFieldRefs.add(new int[]{ref[0], nt[0]});
                            }
                        }
                    }
                    pc += 3;
                }
                case 0xB6, 0xB7, 0xB8 -> { // INVOKEVIRTUAL, INVOKESPECIAL, INVOKESTATIC
                    if (pc + 2 < end) {
                        int[] ref = memberRefs.get(readU2(codeAttr, pc + 1));
                        if (ref != null) {
                            int[] nt = nameAndTypes.get(ref[1]);
                            String mName = nt != null ? utf8s.get(nt[0]) : null;
                            if (mName != null) {
                                if ("addFreshEntity".equals(mName) || "m_7967_".equals(mName)
                                        || "create".equals(mName) || "m_20615_".equals(mName)
                                        || "spawn".equals(mName)) {
                                    hasSpawnOrCreateCall = true;
                                } else if (op == 0xB7 && "<init>".equals(mName)) {
                                    instantiatedClassIndices.add(ref[0]);
                                    if (seenNew) {
                                        hasSpawnOrCreateCall = true;
                                    }
                                } else if (op == 0xB8 && ("shoot".equals(mName) || "throwFrom".equals(mName))) {
                                    instantiatedClassIndices.add(ref[0]);
                                    hasSpawnOrCreateCall = true;
                                }
                            }
                        }
                    }
                    pc += 3;
                }
                case 0xC0, 0xC1 -> pc += 3; // CHECKCAST / INSTANCEOF: explicitly ignore
                case 0xB9, 0xBA, 0xC8, 0xC9 -> pc += 5; // invokeinterface, invokedynamic, goto_w, jsr_w
                case 0xC5 -> pc += 4; // multianewarray
                case 0x11, 0x13, 0x14, 0x84, 0x99, 0x9A, 0x9B, 0x9C, 0x9D, 0x9E, 0x9F, 0xA0, 0xA1, 0xA2, 0xA3,
                        0xA4, 0xA5, 0xA6, 0xA7, 0xA8, 0xB3, 0xB4, 0xB5, 0xBD, 0xC6, 0xC7 -> pc += 3;
                case 0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3A, 0xA9, 0xBC -> pc += 2;
                case 0xAA -> { // tableswitch
                    int base = (pc - 8) + 1;
                    int pad = (4 - (base & 3)) & 3;
                    int pos = pc + 1 + pad;
                    if (pos + 12 > end) {
                        return;
                    }
                    int low = readS4(codeAttr, pos + 4);
                    int high = readS4(codeAttr, pos + 8);
                    long count = (long) high - (long) low + 1L;
                    if (count < 0 || pos + 12L + count * 4L > end) {
                        return;
                    }
                    pc = (int) (pos + 12L + count * 4L);
                }
                case 0xAB -> { // lookupswitch
                    int base = (pc - 8) + 1;
                    int pad = (4 - (base & 3)) & 3;
                    int pos = pc + 1 + pad;
                    if (pos + 8 > end) {
                        return;
                    }
                    int npairs = readS4(codeAttr, pos + 4);
                    if (npairs < 0 || pos + 8L + (long) npairs * 8L > end) {
                        return;
                    }
                    pc = (int) (pos + 8L + (long) npairs * 8L);
                }
                case 0xC4 -> { // wide
                    if (pc + 1 >= end) {
                        return;
                    }
                    int wop = codeAttr[pc + 1] & 0xFF;
                    pc += (wop == 0x84) ? 6 : 4;
                }
                default -> pc += 1;
            }
        }

        for (Integer cIdx : instantiatedClassIndices) {
            Integer nameIdx = classNameIndices.get(cIdx);
            if (nameIdx != null) {
                addNormalizedClassInternalName(utf8s.get(nameIdx), seen, out);
            }
        }
        if (hasSpawnOrCreateCall) {
            for (int[] sf : staticFieldRefs) {
                Integer ownerNameIdx = classNameIndices.get(sf[0]);
                String ownerInternal = ownerNameIdx != null ? utf8s.get(ownerNameIdx) : null;
                if (ownerInternal != null) {
                    addNormalizedClassInternalName(ownerInternal, seen, out);
                }
                String fieldName = utf8s.get(sf[1]);
                if (fieldName != null) {
                    String norm = normalizeToken(fieldName);
                    if (norm.length() >= 3 && seen.add(norm + "@" + ownerInternal)) {
                        out.add(new CodeSpawnToken(norm, ownerInternal));
                    }
                }
            }
        }
    }

    private static void addNormalizedClassInternalName(@Nullable String internal, Set<String> seen, List<CodeSpawnToken> out) {
        if (internal == null || internal.startsWith("[")
                || internal.startsWith("java/") || internal.startsWith("net/minecraft/")
                || internal.startsWith("net/neoforged/neoforge/") || internal.startsWith("com/mojang/")) {
            return;
        }
        int slash = internal.lastIndexOf('/');
        String simple = slash >= 0 ? internal.substring(slash + 1) : internal;
        int dollar = simple.lastIndexOf('$');
        if (dollar >= 0 && dollar + 1 < simple.length()) {
            simple = simple.substring(dollar + 1);
        }
        String norm = normalizeToken(simple);
        if (norm.length() >= 3 && seen.add(norm + "@" + internal)) {
            out.add(new CodeSpawnToken(norm, internal));
        }
    }

    private static int readU2(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static int readS4(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static void skipExact(DataInputStream dis, long n) throws java.io.IOException {
        long rem = n;
        while (rem > 0) {
            long skipped = dis.skip(rem);
            if (skipped > 0) {
                rem -= skipped;
            } else {
                if (dis.read() < 0) {
                    throw new java.io.EOFException();
                }
                rem--;
            }
        }
    }

    private static String normalizeToken(String raw) {
        String s = raw.toLowerCase(Locale.ROOT).replace("_", "");
        if (s.startsWith("entity") && s.length() > 9) {
            s = s.substring(6);
        }
        if (s.endsWith("entity") && s.length() > 9) {
            s = s.substring(0, s.length() - 6);
        }
        return s;
    }

    public static boolean isExcludedMiscPath(String path) {
        if (path == null) {
            return true;
        }
        boolean isPartSegment = "part".equals(path) || path.endsWith("_part")
                || path.startsWith("part_") || path.contains("multipart");
        boolean isItemUtility = "item".equals(path) || path.endsWith("_item")
                || path.startsWith("item_") || path.contains("item_frame") || path.contains("dropped");
        if (path.contains("boat") || path.contains("minecart") || path.contains("seat")
                || path.contains("dummy") || path.contains("corpse") || isPartSegment
                || path.contains("egg") || path.contains("spawner") || path.contains("hitbox")
                || path.contains("theme") || path.contains("loader") || isItemUtility
                || path.contains("ender_pearl") || path.contains("eye_of_ender")
                || path.contains("statue") || path.contains("tombstone") || path.contains("grave")
                || path.contains("ragdoll") || path.contains("marker") || path.contains("display")
                || path.contains("interaction") || path.contains("camera") || path.contains("firework")
                || path.contains("bobber") || path.contains("experience_orb") || path.contains("painting")
                || path.contains("armor_stand") || path.contains("leash_knot")
                || path.contains("area_effect_cloud") || path.contains("falling_block")
                || path.contains("end_portal") || path.contains("nether_portal")
                || path.contains("screen_shake") || path.contains("sky_color")
                || path.contains("wall_watcher") || path.contains("wither_smoke")
                || path.contains("lightning_area_effect")) {
            return true;
        }
        boolean hasAttackToken = containsAny(path, ATTACK_ENTITY_TOKENS);
        if (!hasAttackToken && (path.contains("portal") || path.contains("falling") || path.contains("dead"))) {
            return true;
        }
        return path.contains("skull") && !hasAttackToken
                && !path.contains("wither_skull") && !path.contains("flaming") && !path.contains("lich_skull");
    }

    public static Vec3 computeAimedDirection(Vec3 spawnPos, Vec3 targetPoint, Vec3 fallbackLook) {
        Vec3 delta = targetPoint.subtract(spawnPos);
        if (delta.lengthSqr() > 0.04) {
            return delta.normalize();
        }
        return fallbackLook.lengthSqr() > 1e-6 ? fallbackLook.normalize() : new Vec3(0.0, 0.0, 1.0);
    }

    public static String resolveIafChargeElement(@Nullable ResourceLocation typeId) {
        if (typeId == null || !"iceandfire".equalsIgnoreCase(typeId.getNamespace())) {
            return "";
        }
        String p = typeId.getPath().toLowerCase(Locale.ROOT);
        if (p.contains("lightning_dragon_charge") || (p.contains("dragon") && p.contains("lightning"))) {
            return "lightning";
        }
        if (p.contains("ice_dragon_charge") || (p.contains("dragon") && p.contains("ice"))) {
            return "ice";
        }
        if (p.contains("fire_dragon_charge") || (p.contains("dragon") && p.contains("fire"))) {
            return "fire";
        }
        if (p.contains("hydra_breath")) {
            return "hydra_poison";
        }
        if (p.contains("sea_serpent_bubbles")) {
            return "sea_bubbles";
        }
        return "";
    }

    public static void tagIfIafRestrictedProjectile(@Nullable Entity ent, LivingEntity caster,
                                                    @Nullable ResourceLocation typeId, float dmg) {
        if (ent == null || caster == null) {
            return;
        }
        String elem = resolveIafChargeElement(typeId);
        if (elem.isEmpty()) {
            return;
        }
        CompoundTag pd = ent.getPersistentData();
        pd.putString(TAG_IAF_ELEM, elem);
        pd.putUUID(TAG_IAF_CASTER, caster.getUUID());
        pd.putFloat(TAG_IAF_DMG, Math.max(12.0f, dmg));
    }

    public static Vec3 resolveAimTargetPoint(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity aimed,
                                             Vec3 eye, Vec3 look, double range) {
        if (aimed != null && aimed.isAlive()) {
            return aimed.getBoundingBox().getCenter();
        }
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation();
        }
        return eye.add(look.scale(range));
    }

    private static void ensureIafReflection() {
        if (iafReflectionInit) {
            return;
        }
        iafReflectionInit = true;
        try {
            Class<?> dmgCls = Class.forName("com.iafenvoy.iceandfire.registry.IafDamageTypes");
            iafCauseFireDmg = dmgCls.getMethod("causeDragonFireDamage", Entity.class);
            iafCauseIceDmg = dmgCls.getMethod("causeDragonIceDamage", Entity.class);
            iafCauseLightningDmg = dmgCls.getMethod("causeDragonLightningDamage", Entity.class);
        } catch (Throwable t) {
            logFailureOnce("iaf_damage_registry_init", t);
        }
        try {
            iafSoundRegistryClass = Class.forName("com.iafenvoy.iceandfire.registry.IafSounds");
        } catch (Throwable t) {
            logFailureOnce("iaf_sound_registry_init", t);
        }
    }

    public static DamageSource resolveIafDragonDamageSource(LivingEntity caster, String elem) {
        ensureIafReflection();
        String e = elem == null ? "" : elem.toLowerCase(Locale.ROOT);
        Method m = switch (e) {
            case "lightning" -> iafCauseLightningDmg;
            case "ice" -> iafCauseIceDmg;
            case "fire" -> iafCauseFireDmg;
            default -> null;
        };
        if (m != null) {
            try {
                Object res = m.invoke(null, caster);
                if (res instanceof DamageSource ds) {
                    return ds;
                }
            } catch (Throwable t) {
                logFailureOnce("iaf_damage_invoke:" + e, t);
            }
        }
        return switch (e) {
            case "lightning" -> caster.level().damageSources().lightningBolt();
            case "ice" -> caster.level().damageSources().freeze();
            default -> caster.level().damageSources().inFire();
        };
    }

    public static boolean playIafDragonSound(ServerLevel sl, LivingEntity caster, String fieldName, float vol, float pitch) {
        return playIafDragonSoundAt(sl, caster.blockPosition(), fieldName, vol, pitch);
    }

    private static boolean playIafDragonSoundAt(ServerLevel sl, BlockPos pos, String fieldName, float vol, float pitch) {
        ensureIafReflection();
        if (iafSoundRegistryClass == null || fieldName == null || fieldName.isEmpty()) {
            return false;
        }
        SoundEvent se = IAF_SOUND_CACHE.get(fieldName);
        if (se == null) {
            try {
                Field f = iafSoundRegistryClass.getField(fieldName);
                Object val = f.get(null);
                if (val instanceof net.minecraft.core.Holder<?> holder && holder.isBound()) val=holder.value();
                if (val instanceof SoundEvent resolved) {
                    IAF_SOUND_CACHE.put(fieldName, resolved);
                    se = resolved;
                }
            } catch (Throwable t) {
                logFailureOnce("iaf_sound_field:" + fieldName, t);
            }
        }
        if (se == null) {
            return false;
        }
        sl.playSound(null, pos, se, SoundSource.PLAYERS, vol, pitch);
        return true;
    }

    private static final class ActiveDragonBreath {
        final UUID casterUuid;
        final ResourceKey<Level> dimension;
        @Nullable final UUID targetUuid;
        final String elem;
        int remainingTicks;
        int tickCounter;

        long lastTick;
        final SkillChannels.Mode mode;
        ActiveDragonBreath(UUID casterUuid, ResourceKey<Level> dimension, @Nullable UUID targetUuid, String elem, int remainingTicks, SkillChannels.Mode mode, long now) {
            this.lastTick = now;
            this.mode = mode;
            this.casterUuid = casterUuid;
            this.dimension = dimension;
            this.targetUuid = targetUuid;
            this.elem = elem;
            this.remainingTicks = remainingTicks;
            this.tickCounter = 0;
        }
    }

    private static final class ActivePlayerBeam {
        final UUID casterUuid;
        final ResourceKey<Level> dimension;
        final UUID beamUuid;
        @Nullable final Method setYawMethod;
        @Nullable final Method setPitchMethod;
        int remainingTicks;

        ActivePlayerBeam(UUID casterUuid, ResourceKey<Level> dimension, UUID beamUuid,
                         @Nullable Method setYawMethod, @Nullable Method setPitchMethod, int remainingTicks) {
            this.casterUuid = casterUuid;
            this.dimension = dimension;
            this.beamUuid = beamUuid;
            this.setYawMethod = setYawMethod;
            this.setPitchMethod = setPitchMethod;
            this.remainingTicks = remainingTicks;
        }
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        if (!ACTIVE_DRAGON_BREATHS.isEmpty()) {
            for (Map.Entry<UUID, ActiveDragonBreath> entry : ACTIVE_DRAGON_BREATHS.entrySet()) {
                ActiveDragonBreath breath = entry.getValue();
                ServerLevel sl = server.getLevel(breath.dimension);
                Entity cEnt = sl != null ? sl.getEntity(breath.casterUuid) : null;
                if (!(cEnt instanceof LivingEntity caster) || !caster.isAlive() || caster.isSpectator()) {
                    ACTIVE_DRAGON_BREATHS.remove(entry.getKey(), breath);
                    continue;
                }
                // The first pulse already ran synchronously. Do not advance again at the end of its tick.
                if (breath.lastTick == sl.getGameTime()) continue;
                breath.lastTick = sl.getGameTime();
                if (WorldConceptHandler.isInsideActiveTimeStop(sl,caster)
                        || com.abovethememe.capability.sever.SeveredCapabilityProvider.get(caster)
                        .map(cap -> cap.getTimeFreezeTicks()>0).orElse(false)) continue;
                if (--breath.remainingTicks <= 0) {
                    ACTIVE_DRAGON_BREATHS.remove(entry.getKey(), breath);
                    continue;
                }
                if (++breath.tickCounter % 2 != 0) continue;
                LivingEntity liveTarget = null;
                if (breath.targetUuid != null && sl.getEntity(breath.targetUuid) instanceof LivingEntity lt && lt.isAlive()) {
                    liveTarget = lt;
                }
                if (breath.targetUuid != null && (liveTarget == null
                        || !LivingSkillActivation.validTarget(sl, caster, liveTarget)
                        || !SkillAssessment.inRange(caster, liveTarget, "lightning".equals(breath.elem)))) {
                    ACTIVE_DRAGON_BREATHS.remove(entry.getKey(), breath);
                    continue;
                }
                // Later pulses run outside the initiating cast. Never learn our own replay as a species skill.
                DynamicModBehaviorSniffer.beginConceptKnifeCast();
                try {
                    executeDragonBreathPulse(sl, caster, liveTarget, breath.elem,
                            caster.getEyePosition(), caster.getLookAngle(), breath.tickCounter % 4 == 0, breath.mode);
                } finally {
                    DynamicModBehaviorSniffer.endConceptKnifeCast();
                }
            }
        }
        if (!ACTIVE_PLAYER_BEAMS.isEmpty()) {
            for (Map.Entry<UUID, ActivePlayerBeam> entry : ACTIVE_PLAYER_BEAMS.entrySet()) {
                ActivePlayerBeam beam = entry.getValue();
                beam.remainingTicks--;
                if (beam.remainingTicks <= 0) {
                    ACTIVE_PLAYER_BEAMS.remove(entry.getKey(), beam);
                    continue;
                }
                ServerLevel sl = server.getLevel(beam.dimension);
                Entity cEnt = sl != null ? sl.getEntity(beam.casterUuid) : null;
                Entity bEnt = sl != null ? sl.getEntity(beam.beamUuid) : null;
                if (!(cEnt instanceof LivingEntity caster) || !caster.isAlive() || bEnt == null || !bEnt.isAlive()) {
                    ACTIVE_PLAYER_BEAMS.remove(entry.getKey(), beam);
                    continue;
                }
                Vec3 rawLook = caster.getLookAngle();
                Vec3 look = rawLook.lengthSqr() > 1e-6 ? rawLook.normalize() : new Vec3(0.0, 0.0, 1.0);
                Vec3 pos = caster.getEyePosition().add(look.scale(1.15));
                float mcYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
                float mcPitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(look.y, -1.0, 1.0)));
                float beamYawRad = (float) Math.toRadians(mcYaw + 90.0f);
                float beamPitchRad = (float) Math.toRadians(-mcPitch);
                bEnt.setPos(pos.x, pos.y, pos.z);
                bEnt.setYRot(mcYaw);
                bEnt.setXRot(mcPitch);
                try {
                    if (beam.setYawMethod != null) {
                        beam.setYawMethod.invoke(bEnt, beamYawRad);
                    }
                    if (beam.setPitchMethod != null) {
                        beam.setPitchMethod.invoke(bEnt, beamPitchRad);
                    }
                } catch (Throwable t) {
                    logFailureOnce("beam_track:" + bEnt.getClass().getSimpleName(), t);
                }
            }
        }
    }

    public static boolean castIafDragonBreath(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                              String mobTypeId, Vec3 eye, Vec3 look) {
        return castBreathChannel(sl,caster,explicitTarget,mobTypeId,eye,look,SkillChannels.Mode.BOTH);
    }

    static boolean castBreathChannel(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                       String mobTypeId, Vec3 eye, Vec3 look, SkillChannels.Mode mode) {
        if (sl == null || caster == null) {
            return false;
        }
        if (!SkillAssessment.installedDragon(mobTypeId) || caster.isSpectator() || caster.level() != sl
                || explicitTarget != null && (!LivingSkillActivation.validTarget(sl,caster,explicitTarget)
                || !SkillAssessment.inRange(caster,explicitTarget,mobTypeId.endsWith(":lightning_dragon")))) return false;
        String idLower = mobTypeId.substring(mobTypeId.indexOf(':')+1);
        String elem = idLower.contains("lightning") ? "lightning"
                : (idLower.contains("ice") || idLower.contains("frost")) ? "ice" : "fire";
        executeDragonBreathPulse(sl, caster, explicitTarget, elem, eye, look, true, mode);
        if (!caster.isAddedToLevel()) return true;
        ACTIVE_DRAGON_BREATHS.put(caster.getUUID(), new ActiveDragonBreath(
                caster.getUUID(), sl.dimension(),
                explicitTarget != null ? explicitTarget.getUUID() : null,
                elem, 16, mode, sl.getGameTime()
        ));
        return true;
    }

    // A directional block has no tracking entity. Use a local audience for its single pulse.
    private static void sendBreath(LivingEntity caster, ConceptSlashPacket packet) {
        if (caster.isAddedToLevel()) ModNetwork.sendToTracking(caster,packet);
        else if (caster.level() instanceof ServerLevel level) {
            for (var player : level.players())
                if (player.distanceToSqr(caster) <= 64 * 64) ModNetwork.sendToPlayer(player,packet);
        }
    }

    private static void executeDragonBreathPulse(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                 String elem, Vec3 eye, Vec3 look, boolean playMainSound, SkillChannels.Mode mode) {
        boolean effects = !mode.presentation();
        boolean sound = mode != SkillChannels.Mode.EFFECT && mode != SkillChannels.Mode.PARTICLES;
        boolean visuals = mode != SkillChannels.Mode.EFFECT && mode != SkillChannels.Mode.SOUND;
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);

        if ("lightning".equals(elem)) {
            Vec3 aimTarget = resolveAimTargetPoint(sl, caster, explicitTarget, eye, safeLook, 28.0);
            Vec3 beamDir = computeAimedDirection(eye, aimTarget, safeLook);
            BlockHitResult bhr = sl.clip(new ClipContext(eye, eye.add(beamDir.scale(28.0)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            Vec3 endPos = bhr.getType() == HitResult.Type.BLOCK ? bhr.getLocation() : eye.add(beamDir.scale(28.0));
            if (explicitTarget != null && canElementalHit(caster, explicitTarget)) {
                Vec3 tgtCenter = explicitTarget.getBoundingBox().getCenter();
                if (tgtCenter.distanceToSqr(eye) < endPos.distanceToSqr(eye)) {
                    endPos = tgtCenter;
                }
            }
            Vec3 right = beamDir.cross(new Vec3(0.0, 1.0, 0.0));
            right = right.lengthSqr() < 1e-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
            Vec3 beamStart = endPos.distanceToSqr(eye) <= 2.25
                    ? eye.add(0.0, -0.2, 0.0)
                    : eye.add(beamDir.scale(0.95)).add(right.scale(0.26)).add(0.0, -0.24, 0.0);
            Vec3 actualVec = endPos.subtract(beamStart);
            double beamLength = Math.max(1.0, actualVec.length());
            Vec3 actualDir = actualVec.scale(1.0 / beamLength);
            if (visuals) sendBreath(caster, new ConceptSlashPacket(
                    beamStart.x, beamStart.y, beamStart.z,
                    (float) actualDir.x, (float) actualDir.y, (float) actualDir.z,
                    0.0f, 1.0f, 0.0f,
                    (float) beamLength, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
            ));
            AABB beamBox = new AABB(eye, endPos).inflate(2.8);
            DamageSource ds = resolveIafDragonDamageSource(caster, "lightning");
            List<LivingEntity> primaryHits = new ArrayList<>();
            for (LivingEntity e : collectUniqueLivingTargets(sl, caster, beamBox)) {
                if (canElementalHit(caster, e) && caster.hasLineOfSight(e)
                        && distanceToSegment(e.getBoundingBox().getCenter(), eye, endPos) <= 2.2) {
                    if (effects) {
                        e.invulnerableTime = 0;
                        e.hurt(ds, 5.5f);
                    }
                    primaryHits.add(e);
                }
            }
            Vec3 chainOrigin = primaryHits.isEmpty() ? endPos : primaryHits.get(0).getBoundingBox().getCenter();
            int chained = 0;
            for (LivingEntity near : collectUniqueLivingTargets(sl, caster, new AABB(chainOrigin, chainOrigin).inflate(5.5))) {
                if (chained >= 3) {
                    break;
                }
                if (primaryHits.contains(near) || !canElementalHit(caster, near) || !caster.hasLineOfSight(near)) {
                    continue;
                }
                Vec3 nearCenter = near.getBoundingBox().getCenter();
                if (nearCenter.distanceTo(chainOrigin) <= 5.5) {
                    if (effects) {
                        near.invulnerableTime = 0;
                        near.hurt(ds, 4.5f);
                    }
                    Vec3 arcVec = nearCenter.subtract(chainOrigin);
                    double arcLen = Math.max(0.5, arcVec.length());
                    Vec3 arcDir = arcVec.scale(1.0 / arcLen);
                    if (visuals) sendBreath(caster, new ConceptSlashPacket(
                            chainOrigin.x, chainOrigin.y, chainOrigin.z,
                            (float) arcDir.x, (float) arcDir.y, (float) arcDir.z,
                            0.0f, 0.0f, 1.0f,
                            (float) arcLen, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
                    ));
                    chained++;
                }
            }
            if (sound && playMainSound) {
                boolean played = playIafDragonSound(sl, caster, "LIGHTNINGDRAGON_BREATH", 1.1f, 1.0f);
                if (!played) {
                    sl.playSound(null, caster.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.2f);
                }
            }
            if (sound) playIafDragonSound(sl, caster, "LIGHTNINGDRAGON_BREATH_CRACKLE", 0.75f, 1.05f);
            return;
        }

        Vec3 aimTarget = resolveAimTargetPoint(sl, caster, explicitTarget, eye, safeLook, 22.0);
        Vec3 coneDir = computeAimedDirection(eye, aimTarget, safeLook);
        BlockHitResult coneHit = sl.clip(new ClipContext(eye, eye.add(coneDir.scale(22.0)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double maxRange = coneHit.getType() == HitResult.Type.BLOCK
                ? Math.min(22.0, coneHit.getLocation().distanceTo(eye) + 1.0)
                : 22.0;
        DamageSource ds = resolveIafDragonDamageSource(caster, elem);
        AABB coneBox = new AABB(eye, eye.add(coneDir.scale(maxRange))).inflate(11.0);
        boolean isIce = "ice".equals(elem);
        Vec3 emitOrigin = eye.add(coneDir.scale(0.95)).add(0.0, -0.22, 0.0);
        if (visuals) sendBreath(caster, new ConceptSlashPacket(
                emitOrigin.x, emitOrigin.y, emitOrigin.z,
                (float) coneDir.x, (float) coneDir.y, (float) coneDir.z,
                0.0f, 1.0f, 0.0f,
                (float) maxRange, isIce ? 0xFF99EEFF : 0xFFFF6622,
                isIce ? ConceptSlashPacket.STYLE_DRAGON_ICE_BREATH : ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH
        ));
        if (effects) for (LivingEntity e : collectUniqueLivingTargets(sl, caster, coneBox)) {
            if (!canElementalHit(caster, e)) {
                continue;
            }
            Vec3 toVictim = e.getBoundingBox().getCenter().subtract(eye);
            double dist = toVictim.length();
            if (dist < 0.2 || dist > maxRange) {
                continue;
            }
            if (toVictim.scale(1.0 / dist).dot(coneDir) >= 0.80 && caster.hasLineOfSight(e)) {
                e.invulnerableTime = 0;
                if (!e.hurt(ds, 5.0f)) continue;
                if (isIce) {
                    e.setTicksFrozen(Math.max(e.getTicksFrozen(), 300));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
                } else {
                    e.igniteForSeconds(8);
                }
            }
        }
        if (sound && playMainSound) {
            boolean played = playIafDragonSound(sl, caster, isIce ? "ICEDRAGON_BREATH" : "FIREDRAGON_BREATH", 1.1f, 1.0f);
            if (!played) {
                sl.playSound(null, caster.blockPosition(),
                        isIce ? SoundEvents.SNOW_BREAK : SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0f, 0.8f);
            }
        }
    }

    private static double distanceToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1e-6) {
            return p.distanceTo(a);
        }
        double t = Mth.clamp(p.subtract(a).dot(ab) / lenSq, 0.0, 1.0);
        return p.distanceTo(a.add(ab.scale(t)));
    }

    private static List<LivingEntity> collectUniqueLivingTargets(ServerLevel sl, @Nullable Entity exclude, AABB box) {
        LinkedHashSet<LivingEntity> unique = new LinkedHashSet<>();
        for (Entity raw : sl.getEntities(exclude, box)) {
            LivingEntity le = EntityUtils.unwrapLiving(raw);
            if (le != null && le != exclude && le.isAlive()) {
                unique.add(le);
            }
        }
        return new ArrayList<>(unique);
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile proj = event.getProjectile();
        if (proj == null || !(proj.level() instanceof ServerLevel sl)) {
            return;
        }
        CompoundTag data = proj.getPersistentData();
        if (!data.contains(TAG_IAF_ELEM) || data.getBoolean(TAG_IAF_DONE)) {
            return;
        }

        LivingEntity caster = null;
        if (data.hasUUID(TAG_IAF_CASTER)) {
            Entity cEnt = sl.getEntity(data.getUUID(TAG_IAF_CASTER));
            if (cEnt instanceof LivingEntity le) {
                caster = le;
            }
        }
        LivingEntity directVictim = null;
        if (event.getRayTraceResult() instanceof EntityHitResult ehr) {
            directVictim = EntityUtils.unwrapLiving(ehr.getEntity());
            if (directVictim != null && !canElementalHit(caster, directVictim)) {
                return;
            }
        }
        data.putBoolean(TAG_IAF_DONE, true);

        String elem = data.getString(TAG_IAF_ELEM);
        float dmg = Math.max(12.0f, data.getFloat(TAG_IAF_DMG));
        Vec3 hitLoc = event.getRayTraceResult() != null ? event.getRayTraceResult().getLocation() : proj.position();

        if (directVictim != null && canElementalHit(caster, directVictim)) {
            applyIafElementImpact(sl, caster, proj, directVictim, elem, dmg);
        }

        double radius = switch (elem) {
            case "lightning" -> 5.5;
            case "hydra_poison", "sea_bubbles" -> 3.8;
            default -> 4.5;
        };
        float aoeDmg = "lightning".equals(elem) ? dmg * 0.7f : dmg * 0.65f;
        AABB box = new AABB(hitLoc, hitLoc).inflate(radius);
        Set<LivingEntity> struckAoe = new HashSet<>();
        for (Entity raw : sl.getEntities(proj, box)) {
            LivingEntity e = EntityUtils.unwrapLiving(raw);
            if (e != null && e != directVictim && struckAoe.add(e)
                    && raw.getBoundingBox().inflate(radius).contains(hitLoc) && canElementalHit(caster, e)) {
                applyIafElementImpact(sl, caster, proj, e, elem, aoeDmg);
            }
        }

        Vec3 impactDir = proj.getDeltaMovement().lengthSqr() > 1e-4
                ? proj.getDeltaMovement().normalize()
                : new Vec3(0.0, 0.35, 1.0).normalize();
        if ("lightning".equals(elem)) {
            if (!playIafDragonSoundAt(sl, BlockPos.containing(hitLoc), "LIGHTNINGDRAGON_BREATH_CRACKLE", 1.25f, 1.0f)) {
                sl.playSound(null, BlockPos.containing(hitLoc), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.2f, 1.0f);
            }
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 4.5, hitLoc.z,
                    0.0f, -1.0f, 0.0f,
                    0.0f, 0.0f, 1.0f,
                    4.5f, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
            ));
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 0.3, hitLoc.z,
                    0.90f, 0.27f, 0.35f,
                    0.0f, 0.0f, 1.0f,
                    3.5f, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
            ));
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 0.3, hitLoc.z,
                    -0.80f, 0.35f, -0.49f,
                    0.0f, 0.0f, 1.0f,
                    3.5f, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM
            ));
        } else if ("ice".equals(elem)) {
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 0.3, hitLoc.z,
                    (float) impactDir.x, (float) impactDir.y, (float) impactDir.z,
                    0.0f, 1.0f, 0.0f,
                    12.0f, 0xFF99EEFF, ConceptSlashPacket.STYLE_DRAGON_ICE_BREATH
            ));
            if (!playIafDragonSoundAt(sl, BlockPos.containing(hitLoc), "ICEDRAGON_BREATH", 1.15f, 1.0f)) {
                sl.playSound(null, BlockPos.containing(hitLoc), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 1.25f);
            }
        } else if ("hydra_poison".equals(elem)) {
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 0.3, hitLoc.z,
                    (float) impactDir.x, (float) impactDir.y, (float) impactDir.z,
                    0.0f, 1.0f, 0.0f,
                    8.0f, 0xFF44DD55, ConceptSlashPacket.STYLE_IAF_HYDRA_BREATH
            ));
            if (!playIafDragonSoundAt(sl, BlockPos.containing(hitLoc), "HYDRA_SPIT", 1.15f, 1.0f)) {
                sl.playSound(null, BlockPos.containing(hitLoc), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.1f, 0.85f);
            }
        } else if ("sea_bubbles".equals(elem)) {
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 0.3, hitLoc.z,
                    (float) impactDir.x, (float) impactDir.y, (float) impactDir.z,
                    0.0f, 1.0f, 0.0f,
                    8.0f, 0xFF33CCFF, ConceptSlashPacket.STYLE_IAF_SERPENT_BUBBLE
            ));
            if (!playIafDragonSoundAt(sl, BlockPos.containing(hitLoc), "SEA_SERPENT_SPLASH", 1.15f, 1.0f)) {
                sl.playSound(null, BlockPos.containing(hitLoc), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.1f, 1.15f);
            }
        } else {
            ModNetwork.sendToTracking(proj, new ConceptSlashPacket(
                    hitLoc.x, hitLoc.y + 0.3, hitLoc.z,
                    (float) impactDir.x, (float) impactDir.y, (float) impactDir.z,
                    0.0f, 1.0f, 0.0f,
                    12.0f, 0xFFFF6622, ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH
            ));
            if (!playIafDragonSoundAt(sl, BlockPos.containing(hitLoc), "FIREDRAGON_BREATH", 1.15f, 1.0f)) {
                sl.playSound(null, BlockPos.containing(hitLoc), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f, 1.0f);
            }
        }
        if ((event instanceof net.neoforged.bus.api.ICancellableEvent)) {
            event.setCanceled(true);
        }
        proj.discard();
    }

    private static boolean canElementalHit(@Nullable LivingEntity caster, @Nullable LivingEntity victim) {
        if (victim == null || !victim.isAlive() || victim == caster) {
            return false;
        }
        if (caster!=null && caster.isPassengerOfSameVehicle(victim)) return false;
        if (NativeMobMechanicEngine.isAlliedTo(victim, caster)) {
            return false;
        }
        if (caster instanceof ServerPlayer sp) {
            return ConceptKnifeDispatcher.canPlayerConceptAttack(sp, victim);
        }
        return true;
    }

    private static void applyIafElementImpact(ServerLevel sl, @Nullable LivingEntity caster, @Nullable Projectile proj,
                                              LivingEntity victim, String elem, float dmg) {
        if (caster != null && ("lightning".equals(elem) || "ice".equals(elem) || "fire".equals(elem))) {
            if ("ice".equals(elem)) {
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 240));
            } else if ("fire".equals(elem)) {
                victim.igniteForSeconds(8);
            }
            victim.hurt(resolveIafDragonDamageSource(caster, elem), dmg);
            return;
        }
        DamageSource attributed = caster != null
                ? sl.damageSources().indirectMagic(proj != null ? proj : caster, caster)
                : null;
        if ("lightning".equals(elem)) {
            victim.hurt(attributed != null ? attributed : sl.damageSources().lightningBolt(), dmg);
        } else if ("ice".equals(elem)) {
            victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 240));
            victim.hurt(attributed != null ? attributed : sl.damageSources().freeze(), dmg);
        } else if ("hydra_poison".equals(elem)) {
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, 140, 1));
            victim.hurt(attributed != null ? attributed : sl.damageSources().magic(), dmg);
        } else if ("sea_bubbles".equals(elem)) {
            victim.hurt(attributed != null ? attributed : sl.damageSources().drown(), dmg);
        } else {
            victim.igniteForSeconds(8);
            if (attributed != null) {
                victim.hurt(attributed, dmg);
            } else {
                victim.hurt(victim.fireImmune() ? sl.damageSources().magic() : sl.damageSources().onFire(), dmg);
            }
        }
    }

    public static boolean castSignatureModBossVfx(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                  String mobTypeId, Vec3 eye, Vec3 look) {
        if (sl == null || caster == null) {
            return false;
        }
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            return castSignatureModBossVfxInternal(sl, caster, explicitTarget, mobTypeId, eye, look);
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }

    private static boolean castSignatureModBossVfxInternal(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                           String mobTypeId, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        ResourceLocation rl = ResourceLocation.tryParse(mobTypeId);
        String ns = rl != null ? rl.getNamespace().toLowerCase(Locale.ROOT) : "";
        String path = rl != null ? rl.getPath().toLowerCase(Locale.ROOT) : mobTypeId.toLowerCase(Locale.ROOT);

        LivingEntity aimed = (explicitTarget != null && explicitTarget.isAlive())
                ? explicitTarget
                : NativeMobMechanicEngine.findAimedLivingEntity(sl, caster, 48.0, eye, safeLook);
        Vec3 impactPos = resolveAimPoint(sl, caster, aimed, eye, safeLook, 48.0);
        Vec3 aimTarget = resolveAimTargetPoint(sl, caster, aimed, eye, safeLook, 48.0);
        Vec3 aimDir = computeAimedDirection(eye.add(safeLook.scale(1.2)), aimTarget, safeLook);
        Vec3 forwardHoriz = new Vec3(aimDir.x, 0.0, aimDir.z);
        if (forwardHoriz.lengthSqr() < 1e-4) {
            forwardHoriz = new Vec3(0.0, 0.0, 1.0);
        } else {
            forwardHoriz = forwardHoriz.normalize();
        }
        Vec3 rightHoriz = new Vec3(-forwardHoriz.z, 0.0, forwardHoriz.x);

        int spawned = 0;

        if ("cataclysm".equals(ns)) {
            if ("ignis".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:flame_strike"), caster, aimed, impactPos, aimDir, 18.0f, 55, 8, false);
                Vec3 fbSpawn = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("cataclysm:ignis_abyss_fireball", "cataclysm:ignis_fireball"),
                        caster, aimed, fbSpawn, computeAimedDirection(fbSpawn, aimTarget, aimDir), 14.0f, 80, 0, false);
            } else if ("ignited_revenant".equals(path)) {
                Vec3 breathSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("cataclysm:ashen_breath"),
                        caster, aimed, breathSpawn, computeAimedDirection(breathSpawn, aimTarget, aimDir), 10.0f, 40, 0, false);
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.3)).add(rightHoriz.scale(i * 0.4));
                    Vec3 dir = i == 0 ? computeAimedDirection(sp, aimTarget, aimDir) : rotateHoriz(computeAimedDirection(sp, aimTarget, aimDir), i * 0.08);
                    spawned += spawnOne(sl, firstType("cataclysm:blazing_bone"), caster, aimed, sp, dir, 10.0f, 60, 0, false);
                }
            } else if ("the_harbinger".equals(path)) {
                Vec3 beamSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("cataclysm:death_laser_beam", "cataclysm:laser_beam"),
                        caster, aimed, beamSpawn, computeAimedDirection(beamSpawn, aimTarget, aimDir), 16.0f, 45, 0, false);
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.5)).add(rightHoriz.scale(i * 0.55)).add(0, 0.35, 0);
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 mDir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.10);
                    spawned += spawnOne(sl, firstType(i == 0 ? "cataclysm:wither_homing_missile" : "cataclysm:wither_missile"),
                            caster, aimed, sp, mDir, 12.0f, 80, 0, false);
                }
            } else if ("the_prowler".equals(path)) {
                Vec3 beamSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("cataclysm:death_laser_beam"),
                        caster, aimed, beamSpawn, computeAimedDirection(beamSpawn, aimTarget, aimDir), 14.0f, 45, 0, false);
                Vec3 sp = eye.add(aimDir.scale(1.4)).add(0, 0.3, 0);
                spawned += spawnOne(sl, firstType("cataclysm:wither_homing_missile"),
                        caster, aimed, sp, computeAimedDirection(sp, aimTarget, aimDir), 10.0f, 80, 0, false);
            } else if ("the_watcher".equals(path)) {
                Vec3 beamSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("cataclysm:laser_beam"),
                        caster, aimed, beamSpawn, computeAimedDirection(beamSpawn, aimTarget, aimDir), 12.0f, 40, 0, false);
            } else if ("the_leviathan".equals(path)) {
                Vec3 blastSpawn = eye.add(aimDir.scale(1.2));
                spawned += spawnOne(sl, firstType("cataclysm:abyss_blast"),
                        caster, aimed, blastSpawn, computeAimedDirection(blastSpawn, aimTarget, aimDir), 18.0f, 48, 0, false);
                Vec3 orbSpawn = eye.add(aimDir.scale(1.5));
                spawned += spawnOne(sl, firstType("cataclysm:abyss_orb", "cataclysm:abyss_mine"),
                        caster, aimed, orbSpawn, computeAimedDirection(orbSpawn, aimTarget, aimDir), 12.0f, 80, 0, false);
            } else if ("the_baby_leviathan".equals(path)) {
                Vec3 blastSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("cataclysm:mini_abyss_blast"),
                        caster, aimed, blastSpawn, computeAimedDirection(blastSpawn, aimTarget, aimDir), 10.0f, 35, 0, false);
            } else if ("ender_guardian".equals(path)) {
                for (int step = 1; step <= 6; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.2)));
                    spawned += spawnOne(sl, firstType("cataclysm:void_rune"), caster, aimed, p, aimDir, 14.0f, 40, step * 2, false);
                }
                spawned += spawnOne(sl, firstType("cataclysm:void_vortex"), caster, aimed, impactPos, aimDir, 12.0f, 70, 0, false);
            } else if ("ender_golem".equals(path)) {
                for (int step = 1; step <= 5; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.2)));
                    spawned += spawnOne(sl, firstType("cataclysm:void_rune"), caster, aimed, p, aimDir, 12.0f, 40, step * 2, false);
                }
            } else if ("endermaptera".equals(path)) {
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.3)).add(rightHoriz.scale(i * 0.35));
                    Vec3 dir = i == 0 ? computeAimedDirection(sp, aimTarget, aimDir) : rotateHoriz(computeAimedDirection(sp, aimTarget, aimDir), i * 0.08);
                    spawned += spawnOne(sl, firstType("cataclysm:void_shard"), caster, aimed, sp, dir, 10.0f, 60, 0, false);
                }
            } else if ("netherite_monstrosity".equals(path)) {
                for (int i = -2; i <= 2; i++) {
                    Vec3 jetPos = eye.add(forwardHoriz.scale(2.4)).add(rightHoriz.scale(i * 1.1));
                    Vec3 jetGround = snapToGround(sl, caster, jetPos);
                    spawned += spawnOne(sl, firstType("cataclysm:flame_jet"), caster, aimed, jetGround, rotateHoriz(aimDir, i * 0.14), 12.0f, 40, Math.abs(i) * 3, false);
                }
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.3)).add(rightHoriz.scale(i * 0.45));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 bDir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.10);
                    spawned += spawnOne(sl, firstType("cataclysm:lava_bomb", "cataclysm:flare_bomb"),
                            caster, aimed, sp, bDir, 12.0f, 60, 0, false);
                }
            } else if ("amethyst_crab".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:earthquake"), caster, aimed,
                        eye.add(0.0, -0.5, 0.0).add(forwardHoriz.scale(1.2)), forwardHoriz, 14.0f, 40, 0, false);
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.3)).add(rightHoriz.scale(i * 0.4));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 cDir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.09);
                    spawned += spawnOne(sl, firstType("cataclysm:amethyst_cluster_projectile"),
                            caster, aimed, sp, cDir, 12.0f, 60, 0, false);
                }
            } else if ("maledictus".equals(path)) {
                for (int step = 1; step <= 6; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.1)));
                    spawned += spawnOne(sl, firstType("cataclysm:phantom_halberd"), caster, aimed, p, aimDir, 14.0f, 45, step * 2, false);
                }
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.3)).add(rightHoriz.scale(i * 0.35));
                    Vec3 dir = i == 0 ? computeAimedDirection(sp, aimTarget, aimDir) : rotateHoriz(computeAimedDirection(sp, aimTarget, aimDir), i * 0.08);
                    spawned += spawnOne(sl, firstType("cataclysm:phantom_arrow"), caster, aimed, sp, dir, 12.0f, 60, 0, false);
                }
            } else if ("aptrgangr".equals(path)) {
                Vec3 axeSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:axe_blade"), caster, aimed, axeSpawn,
                        computeAimedDirection(axeSpawn, aimTarget, aimDir), 15.0f, 60, 0, false);
            } else if ("ancient_remnant".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:sandstorm"), caster, aimed, impactPos, aimDir, 12.0f, 80, 0, false);
                spawned += spawnOne(sl, firstType("cataclysm:earthquake"), caster, aimed,
                        eye.add(0.0, -0.5, 0.0).add(forwardHoriz.scale(1.2)), forwardHoriz, 14.0f, 40, 0, false);
                for (int i = 0; i < 4; i++) {
                    double ang = (Math.PI * 2.0 * i) / 4.0;
                    Vec3 sp = snapToGround(sl, caster, impactPos.add(Math.cos(ang) * 2.2, 0.0, Math.sin(ang) * 2.2));
                    spawned += spawnOne(sl, firstType("cataclysm:ancient_desert_stele"), caster, aimed, sp.add(0, 3.5, 0), aimDir, 12.0f, 50, i * 3, false);
                }
            } else if ("wadjet".equals(path)) {
                for (int i = 0; i < 3; i++) {
                    double ang = (Math.PI * 2.0 * i) / 3.0;
                    Vec3 sp = snapToGround(sl, caster, impactPos.add(Math.cos(ang) * 2.0, 0.0, Math.sin(ang) * 2.0));
                    spawned += spawnOne(sl, firstType("cataclysm:ancient_desert_stele"), caster, aimed, sp.add(0, 3.5, 0), aimDir, 11.0f, 50, i * 3, false);
                }
                Vec3 dartSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:sandstorm_projectile"),
                        caster, aimed, dartSpawn, computeAimedDirection(dartSpawn, aimTarget, aimDir), 10.0f, 60, 0, false);
            } else if ("kobolediator".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:earthquake"), caster, aimed,
                        eye.add(0.0, -0.5, 0.0).add(forwardHoriz.scale(1.2)), forwardHoriz, 12.0f, 40, 0, false);
            } else if ("scylla".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:wave"), caster, aimed, snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(2.0))), aimDir, 14.0f, 55, 0, false);
                spawned += spawnOne(sl, firstType("cataclysm:storm_serpent"), caster, aimed, impactPos, aimDir, 14.0f, 60, 2, false);
                Vec3 spSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:lightning_spear", "cataclysm:water_spear"),
                        caster, aimed, spSpawn, computeAimedDirection(spSpawn, aimTarget, aimDir), 14.0f, 60, 0, false);
            } else if ("clawdian".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:wave"), caster, aimed, snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(2.0))), aimDir, 14.0f, 55, 0, false);
                Vec3 accSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:accretion"),
                        caster, aimed, accSpawn, computeAimedDirection(accSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("cindaria".equals(path)) {
                Vec3 spSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:water_spear"),
                        caster, aimed, spSpawn, computeAimedDirection(spSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("deepling_brute".equals(path)) {
                Vec3 spearSpawn = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("cataclysm:coral_bardiche"),
                        caster, aimed, spearSpawn, computeAimedDirection(spearSpawn, aimTarget, aimDir), 14.0f, 60, 0, false);
            } else if ("deepling".equals(path)) {
                Vec3 spearSpawn = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("cataclysm:coral_spear"),
                        caster, aimed, spearSpawn, computeAimedDirection(spearSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("deepling_warlock".equals(path)) {
                spawned += spawnOne(sl, firstType("cataclysm:abyss_mark"),
                        caster, aimed, impactPos, aimDir, 12.0f, 60, 0, false);
            } else if ("lionfish".equals(path)) {
                Vec3 sp = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:lionfish_spike"),
                        caster, aimed, sp, computeAimedDirection(sp, aimTarget, aimDir), 8.0f, 60, 0, false);
            } else if ("symbiocto".equals(path)) {
                Vec3 sp = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("cataclysm:octo_ink"),
                        caster, aimed, sp, computeAimedDirection(sp, aimTarget, aimDir), 8.0f, 60, 0, false);
            }
        } else if ("legendary_monsters".equals(ns)) {
            if ("the_obliterator".equals(path)) {
                Vec3 beamSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("legendary_monsters:annihilation_beam"),
                        caster, aimed, beamSpawn, computeAimedDirection(beamSpawn, aimTarget, aimDir), 16.0f, 45, 0, false);
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.4));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.08);
                    spawned += spawnOne(sl, firstType("legendary_monsters:energy_laser"),
                            caster, aimed, sp, dir, 12.0f, 60, 0, false);
                }
            } else if ("annihilation_pursuer".equals(path)) {
                spawned += spawnOne(sl, firstType("legendary_monsters:green_flame_strike"),
                        caster, aimed, impactPos, aimDir, 14.0f, 55, 6, false);
                Vec3 bSpawn = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("legendary_monsters:small_dimensional_bomb"),
                        caster, aimed, bSpawn, computeAimedDirection(bSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("flameborn_guard".equals(path)) {
                spawned += spawnOne(sl, firstType("legendary_monsters:green_flame_strike"),
                        caster, aimed, impactPos, aimDir, 12.0f, 50, 6, false);
            } else if ("flame_drifter".equals(path)) {
                Vec3 bSpawn = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("legendary_monsters:small_dimensional_bomb"),
                        caster, aimed, bSpawn, computeAimedDirection(bSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("lava_eater".equals(path)) {
                for (int step = 1; step <= 4; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.1)));
                    spawned += spawnOne(sl, firstType("legendary_monsters:fire_pillar"),
                            caster, aimed, p, aimDir, 12.0f, 50, step * 2, false);
                }
                Vec3 breathPos = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("legendary_monsters:fire_breath"),
                        caster, aimed, breathPos, computeAimedDirection(breathPos, aimTarget, aimDir), 10.0f, 40, 0, false);
            } else if ("frostbitten_golem".equals(path)) {
                for (int step = 1; step <= 6; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.0)));
                    spawned += spawnOne(sl, firstType("legendary_monsters:ice_spike"), caster, aimed, p, aimDir, 12.0f, 50, step * 2, false);
                }
            } else if ("cloud_golem".equals(path)) {
                Vec3 beamSpawn = eye.add(aimDir.scale(1.1));
                spawned += spawnOne(sl, firstType("legendary_monsters:energy_beam"),
                        caster, aimed, beamSpawn, computeAimedDirection(beamSpawn, aimTarget, aimDir), 16.0f, 45, 0, false);
                spawned += spawnOne(sl, firstType("legendary_monsters:tornado", "legendary_monsters:electric_burst"),
                        caster, aimed, impactPos, aimDir, 12.0f, 60, 0, false);
            } else if ("hovering_hurricane".equals(path)) {
                spawned += spawnOne(sl, firstType("legendary_monsters:tornado"),
                        caster, aimed, impactPos, aimDir, 12.0f, 60, 0, false);
            } else if ("shulker_mimic".equals(path)) {
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.45));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.08);
                    spawned += spawnOne(sl, firstType(i == 0 ? "legendary_monsters:gravity_big_shulker_bullet" : "legendary_monsters:big_shulker_bullet"),
                            caster, aimed, sp, dir, 12.0f, 80, 0, false);
                }
            } else if ("posessed_paladin".equals(path)) {
                for (int step = 1; step <= 4; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.1)));
                    spawned += spawnOne(sl, firstType("legendary_monsters:underground_soul_blade", "legendary_monsters:soul_pillar"),
                            caster, aimed, p, aimDir, 13.0f, 50, step * 2, false);
                }
                spawned += spawnOne(sl, firstType("legendary_monsters:falling_soul_blade"),
                        caster, aimed, impactPos.add(0, 3.0, 0), aimDir, 14.0f, 50, 4, false);
                Vec3 sSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("legendary_monsters:soul_strike"),
                        caster, aimed, sSpawn, computeAimedDirection(sSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("ancient_guardian".equals(path) || "withered_abomination".equals(path) || "skeletosaurus".equals(path)) {
                for (int step = 1; step <= 4; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.2)));
                    spawned += spawnOne(sl, firstType("legendary_monsters:shockwave"),
                            caster, aimed, p, aimDir, 14.0f, 50, step * 2, false);
                }
            } else if ("overgrown_colossus".equals(path)) {
                spawned += spawnOne(sl, firstType("legendary_monsters:poison_shockwave", "legendary_monsters:shockwave"),
                        caster, aimed, impactPos, aimDir, 14.0f, 50, 0, false);
            } else if ("dune_sentinel".equals(path)) {
                Vec3 bSpawn = eye.add(aimDir.scale(1.3));
                spawned += spawnOne(sl, firstType("legendary_monsters:bomb"),
                        caster, aimed, bSpawn, computeAimedDirection(bSpawn, aimTarget, aimDir), 12.0f, 60, 0, false);
            }
        } else if ("iceandfire".equals(ns)) {
            if (path.contains("hydra")) {
                EntityType<?> breathType = firstType("iceandfire:hydra_breath");
                for (int i = -2; i <= 2; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.35));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.07);
                    spawned += spawnTaggedIafCharge(sl, breathType, caster, aimed, sp, dir, "hydra_poison", 12.0f);
                }
            } else if (path.contains("sea_serpent")) {
                EntityType<?> bubbleType = firstType("iceandfire:sea_serpent_bubbles");
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.35));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.06);
                    spawned += spawnTaggedIafCharge(sl, bubbleType, caster, aimed, sp, dir, "sea_bubbles", 14.0f);
                }
            } else if (path.contains("stymphalian")) {
                EntityType<?> featherType = firstType("iceandfire:stymphalian_feather");
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.3));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.06);
                    spawned += spawnOne(sl, featherType, caster, aimed, sp, dir, 12.0f, 60, 0, false);
                }
            } else if ("pixie".equals(path)) {
                EntityType<?> pixieType = firstType("iceandfire:pixie_charge");
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.35));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.08);
                    spawned += spawnOne(sl, pixieType, caster, aimed, sp, dir, 10.0f, 60, 0, false);
                }
            } else if ("dread_lich".equals(path)) {
                EntityType<?> lichType = firstType("iceandfire:dread_lich_skull");
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.4)).add(rightHoriz.scale(i * 0.4));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.08);
                    spawned += spawnOne(sl, lichType, caster, aimed, sp, dir, 13.0f, 65, 0, false);
                }
            } else if ("ghost".equals(path)) {
                EntityType<?> ghostType = firstType("iceandfire:ghost_sword");
                Vec3 sp = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, ghostType, caster, aimed, sp, computeAimedDirection(sp, aimTarget, aimDir), 14.0f, 60, 0, false);
            } else if (path.contains("lightning") || path.contains("ice") || path.contains("frost")
                    || path.contains("fire") || path.contains("dragon")) {
                return castIafDragonBreath(sl, caster, aimed, mobTypeId, eye, look);
            }
        } else if ("witherstormmod".equals(ns)) {
            if (path.contains("symbiont")) {
                for (int i = -1; i <= 1; i++) {
                    Vec3 sp = eye.add(aimDir.scale(1.5)).add(rightHoriz.scale(i * 0.45));
                    Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                    Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.08);
                    spawned += spawnOne(sl, firstType(i == 0 ? "witherstormmod:blue_flaming_wither_skull" : "witherstormmod:flaming_wither_skull"),
                            caster, aimed, sp, dir, 14.0f, 80, 0, false);
                }
                for (int step = 1; step <= 3; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.2)));
                    spawned += spawnOne(sl, firstType("witherstormmod:tentacle_spike"),
                            caster, aimed, p, aimDir, 12.0f, 50, step * 3, false);
                }
            } else if (path.contains("tentacle") || "wither_storm".equals(path)) {
                for (int step = 1; step <= 4; step++) {
                    Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.2)));
                    spawned += spawnOne(sl, firstType("witherstormmod:tentacle_spike"),
                            caster, aimed, p, aimDir, 14.0f, 50, step * 3, false);
                }
            }
        } else if ("alexsmobs".equals(ns)) {
            String projId = switch (path) {
                case "crimson_mosquito" -> "alexsmobs:mosquito_spit";
                case "warped_mosco" -> "alexsmobs:hemolymph";
                case "guster" -> "alexsmobs:sand_shot";
                case "cachalot_whale" -> "alexsmobs:cachalot_echo";
                case "froststalker" -> "alexsmobs:ice_shard";
                case "flutter" -> "alexsmobs:pollen_ball";
                case "void_worm" -> "alexsmobs:void_worm_shot";
                case "mudskipper" -> "alexsmobs:mud_ball";
                default -> "";
            };
            if (!projId.isEmpty()) {
                Vec3 sp = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType(projId), caster, aimed, sp,
                        computeAimedDirection(sp, aimTarget, aimDir), 10.0f, 60, 0, false);
            }
        } else if ("celestisynth".equals(ns)) {
            if ("rainfall_turret".equals(path)) {
                Vec3 sp = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("celestisynth:rainfall_arrow"), caster, aimed, sp,
                        computeAimedDirection(sp, aimTarget, aimDir), 12.0f, 60, 0, false);
            } else if ("traverser".equals(path)) {
                Vec3 sp = eye.add(aimDir.scale(1.4));
                spawned += spawnOne(sl, firstType("celestisynth:keres_slash"), caster, aimed, sp,
                        computeAimedDirection(sp, aimTarget, aimDir), 12.0f, 50, 0, false);
            }
        } else if ("spore".equals(ns)) {
            spawned += castSporeSignatureVfx(sl, caster, aimed, path, eye, aimDir, aimTarget);
        } else if ("sculkhorde".equals(ns)) {
            spawned += castSculkHordeSignatureVfx(sl, caster, aimed, path, eye, aimDir, forwardHoriz, impactPos, aimTarget);
        } else if ("phayriosisreborn".equals(ns)) {
            spawned += castPhayriosisSignatureVfx(sl, caster, aimed, path, eye, aimDir, aimTarget);
        } else if ("mutationcraft".equals(ns)) {
            spawned += castMutationCraftSignatureVfx(sl, caster, aimed, path, eye, aimDir, aimTarget);
        }

        // Bytecode + live-observation auto-discovery fallback for any remaining mod entity (no cross-mob namespace guessing)
        if (spawned == 0 && rl != null && !"minecraft".equals(ns) && !AboveTheMemeMod.MOD_ID.equals(ns)) {
            List<ResourceLocation> discovered = List.of();
            EntityType<?> probeType = firstType(rl.toString());
            if (probeType != null) {
                Entity probe = null;
                try {
                    probe = probeType.create(sl);
                    if (probe instanceof LivingEntity livingProbe) {
                        discovered = discoverAttackEntitiesFor(livingProbe);
                    }
                } catch (Throwable t) {
                    logFailureOnce("auto_probe:" + rl, t);
                } finally {
                    if (probe != null) {
                        try {
                            probe.discard();
                        } catch (Throwable t) {
                            logFailureOnce("auto_probe_discard:" + rl, t);
                        }
                    }
                }
            }
            for (int d = 0; d < Math.min(2, discovered.size()); d++) {
                spawned += dispatchAttackFormation(sl, discovered.get(d), caster, aimed,
                        eye, aimDir, forwardHoriz, impactPos, aimTarget);
            }
        }

        return spawned > 0;
    }

    public static boolean castIafDragonChargeVolley(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                    String mobTypeId, Vec3 eye, Vec3 look) {
        if (sl == null || caster == null) {
            return false;
        }
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            String idLower = mobTypeId == null ? "" : mobTypeId.toLowerCase(Locale.ROOT);
            String elem = idLower.contains("lightning") ? "lightning"
                    : (idLower.contains("ice") || idLower.contains("frost")) ? "ice" : "fire";
            String chargeId = switch (elem) {
                case "lightning" -> "iceandfire:lightning_dragon_charge";
                case "ice" -> "iceandfire:ice_dragon_charge";
                default -> "iceandfire:fire_dragon_charge";
            };
            EntityType<?> chargeType = firstType(chargeId);
            if (chargeType == null) {
                return false;
            }
            Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
            LivingEntity aimed = (explicitTarget != null && explicitTarget.isAlive())
                    ? explicitTarget
                    : NativeMobMechanicEngine.findAimedLivingEntity(sl, caster, 48.0, eye, safeLook);
            Vec3 aimTarget = resolveAimTargetPoint(sl, caster, aimed, eye, safeLook, 48.0);
            Vec3 aimDir = computeAimedDirection(eye.add(safeLook.scale(1.2)), aimTarget, safeLook);
            Vec3 forwardHoriz = new Vec3(aimDir.x, 0.0, aimDir.z);
            Vec3 rightHoriz = forwardHoriz.lengthSqr() < 1e-4
                    ? new Vec3(1.0, 0.0, 0.0)
                    : new Vec3(-forwardHoriz.z, 0.0, forwardHoriz.x).normalize();
            float dmg = "lightning".equals(elem) ? 18.0f : 16.0f;
            int spawned = 0;
            for (int i = -1; i <= 1; i++) {
                Vec3 sp = eye.add(aimDir.scale(1.5)).add(rightHoriz.scale(i * 0.45));
                Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
                Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.06);
                spawned += spawnTaggedIafCharge(sl, chargeType, caster, aimed, sp, dir, elem, dmg);
            }
            if (spawned > 0) {
                String soundField = switch (elem) {
                    case "lightning" -> "LIGHTNINGDRAGON_BREATH";
                    case "ice" -> "ICEDRAGON_BREATH";
                    default -> "FIREDRAGON_BREATH";
                };
                playIafDragonSound(sl, caster, soundField, 0.9f, 1.0f);
                return true;
            }
            return false;
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }

    private static int spawnTaggedIafCharge(ServerLevel sl, @Nullable EntityType<?> type, LivingEntity caster,
                                            @Nullable LivingEntity target, Vec3 pos, Vec3 dir, String elem, float dmg) {
        if (type == null) {
            return 0;
        }
        Entity ent = instantiateAttackEntity(sl, type, caster, target, pos, dir, dmg, 80, 0, false);
        if (ent == null) {
            return 0;
        }
        CompoundTag pd = ent.getPersistentData();
        pd.putString(TAG_IAF_ELEM, elem);
        pd.putUUID(TAG_IAF_CASTER, caster.getUUID());
        pd.putFloat(TAG_IAF_DMG, dmg);
        if (sl.addFreshEntity(ent)) {
            return 1;
        }
        ent.discard();
        return 0;
    }

    public static boolean castDirectAttackEntity(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                 String attackTypeId, Vec3 eye, Vec3 look) {
        ResourceLocation atkRl = ResourceLocation.tryParse(attackTypeId);
        if (atkRl == null || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(atkRl)
                || NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(attackTypeId)) {
            return false;
        }
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
            Vec3 aimTarget = resolveAimTargetPoint(sl, caster, explicitTarget, eye, safeLook, 48.0);
            Vec3 aimDir = computeAimedDirection(eye.add(safeLook.scale(1.2)), aimTarget, safeLook);
            Vec3 forwardHoriz = new Vec3(aimDir.x, 0.0, aimDir.z);
            forwardHoriz = forwardHoriz.lengthSqr() < 1e-4 ? new Vec3(0.0, 0.0, 1.0) : forwardHoriz.normalize();
            Vec3 impactPos = resolveAimPoint(sl, caster, explicitTarget, eye, safeLook, 48.0);
            int spawned = dispatchAttackFormation(sl, atkRl, caster, explicitTarget, eye, aimDir, forwardHoriz, impactPos, aimTarget);
            return spawned > 0;
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }

    private static int dispatchAttackFormation(ServerLevel sl, ResourceLocation atkRl, LivingEntity caster,
                                               @Nullable LivingEntity aimed, Vec3 eye, Vec3 aimDir,
                                               Vec3 forwardHoriz, Vec3 impactPos, Vec3 aimTarget) {
        EntityType<?> pt = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(atkRl).orElse(null);
        if (pt == null) {
            return 0;
        }
        if (ArsSpellCast.WATER_JET.equals(atkRl.toString())) {
            try {
                ArsSpellCast.waterJet(sl, caster, aimed, impactPos);
                return 1;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                logFailureOnce("water_jet_cast", ex);
                return 0;
            }
        }
        String ap = atkRl.getPath().toLowerCase(Locale.ROOT);
        int spawned = 0;
        if (containsAny(ap, GROUND_FORMATION_KEYWORDS)) {
            for (int step = 1; step <= 4; step++) {
                Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.1)));
                spawned += spawnOne(sl, pt, caster, aimed, p, aimDir, 12.0f, 45, step * 2, false);
            }
            return spawned;
        }
        if (containsAny(ap, BEAM_AOE_KEYWORDS)) {
            Vec3 origin = (ap.contains("beam") || ap.contains("laser") || ap.contains("ray") || ap.contains("blast"))
                    ? eye.add(aimDir.scale(1.2))
                    : impactPos;
            Vec3 beamDir = computeAimedDirection(origin, aimTarget, aimDir);
            spawned += spawnOne(sl, pt, caster, aimed, origin, beamDir, 14.0f, 50, 0, false);
            return spawned;
        }
        Vec3 rightHoriz = new Vec3(-forwardHoriz.z, 0.0, forwardHoriz.x);
        for (int i = -1; i <= 1; i++) {
            Vec3 sp = eye.add(aimDir.scale(1.5)).add(rightHoriz.scale(i * 0.4));
            Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
            Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.07);
            spawned += spawnOne(sl, pt, caster, aimed, sp, dir, 12.0f, 65, 0, false);
        }
        return spawned;
    }

    private static int spawnFanVolley(ServerLevel sl, String entityId, LivingEntity caster, @Nullable LivingEntity aimed,
                                      Vec3 eye, Vec3 aimDir, Vec3 aimTarget, int halfCount, float damage, int duration) {
        EntityType<?> type = firstType(entityId);
        if (type == null) {
            return 0;
        }
        int spawned = 0;
        Vec3 horiz = new Vec3(aimDir.x, 0.0, aimDir.z);
        Vec3 right = horiz.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-horiz.z, 0.0, horiz.x).normalize();
        for (int i = -halfCount; i <= halfCount; i++) {
            Vec3 sp = eye.add(aimDir.scale(1.4)).add(right.scale(i * 0.35));
            Vec3 baseDir = computeAimedDirection(sp, aimTarget, aimDir);
            Vec3 dir = i == 0 ? baseDir : rotateHoriz(baseDir, i * 0.07);
            spawned += spawnOne(sl, type, caster, aimed, sp, dir, damage, duration, 0, false);
        }
        return spawned;
    }

    private static int castSporeSignatureVfx(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity aimed, String path,
                                             Vec3 eye, Vec3 aimDir, Vec3 aimTarget) {
        return switch (path) {
            case "gazenbreacher", "licker", "hollen" ->
                    spawnFanVolley(sl, "spore:bile", caster, aimed, eye, aimDir, aimTarget, 1, 10.0f, 60);
            case "kraken" ->
                    spawnFanVolley(sl, "spore:harpoon", caster, aimed, eye, aimDir, aimTarget, 1, 12.0f, 70);
            case "hindenburg", "sieger" ->
                    spawnFanVolley(sl, "spore:thrown_tumor", caster, aimed, eye, aimDir, aimTarget, 1, 13.0f, 70);
            case "hohlfresser" ->
                    spawnFanVolley(sl, "spore:vomit_ball", caster, aimed, eye, aimDir, aimTarget, 1, 12.0f, 65)
                    + spawnFanVolley(sl, "spore:thrown_tumor", caster, aimed, eye, aimDir, aimTarget, 0, 12.0f, 70);
            case "howitzer" ->
                    spawnFanVolley(sl, "spore:flesh_bomb", caster, aimed, eye, aimDir, aimTarget, 1, 15.0f, 80);
            case "leviathan" ->
                    spawnFanVolley(sl, "spore:drowned_flesh_bomb", caster, aimed, eye, aimDir, aimTarget, 0, 14.0f, 80)
                    + spawnFanVolley(sl, "spore:acid_ball", caster, aimed, eye, aimDir, aimTarget, 1, 11.0f, 60);
            case "verfall" ->
                    spawnFanVolley(sl, "spore:tar_ball", caster, aimed, eye, aimDir, aimTarget, 1, 10.0f, 60);
            case "brute", "ogre" ->
                    spawnFanVolley(sl, "spore:thrown_block", caster, aimed, eye, aimDir, aimTarget, 0, 13.0f, 70);
            case "busser" ->
                    spawnFanVolley(sl, "spore:stinger", caster, aimed, eye, aimDir, aimTarget, 1, 9.0f, 60)
                    + spawnFanVolley(sl, "spore:thrown_block", caster, aimed, eye, aimDir, aimTarget, 0, 11.0f, 70);
            case "chemist" ->
                    spawnFanVolley(sl, "spore:tar_ball", caster, aimed, eye, aimDir, aimTarget, 0, 10.0f, 60)
                    + spawnFanVolley(sl, "spore:acid_ball", caster, aimed, eye, aimDir, aimTarget, 1, 10.0f, 60);
            case "spitter" ->
                    spawnFanVolley(sl, "spore:acid_ball", caster, aimed, eye, aimDir, aimTarget, 1, 10.0f, 60)
                    + spawnFanVolley(sl, "spore:bile", caster, aimed, eye, aimDir, aimTarget, 0, 9.0f, 60);
            case "biobloob" ->
                    spawnFanVolley(sl, "spore:bile", caster, aimed, eye, aimDir, aimTarget, 1, 11.0f, 60)
                    + spawnFanVolley(sl, "spore:acid_ball", caster, aimed, eye, aimDir, aimTarget, 0, 10.0f, 60);
            case "usurper" ->
                    spawnFanVolley(sl, "spore:usurper_vomit_ball", caster, aimed, eye, aimDir, aimTarget, 1, 11.0f, 65);
            default -> 0;
        };
    }

    private static int castSculkHordeSignatureVfx(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity aimed, String path,
                                                  Vec3 eye, Vec3 aimDir, Vec3 forwardHoriz, Vec3 impactPos, Vec3 aimTarget) {
        int spawned = 0;
        if ("sculk_spitter".equals(path)) {
            spawned += spawnFanVolley(sl, "sculkhorde:sculk_acidic_projectile", caster, aimed, eye, aimDir, aimTarget, 1, 9.0f, 60);
        } else if ("sculk_guardian".equals(path)) {
            spawned += spawnFanVolley(sl, "sculkhorde:acid_blob_projectile", caster, aimed, eye, aimDir, aimTarget, 1, 11.0f, 65);
        } else if ("sculk_brood_hatcher".equals(path) || "sculk_brood_spitter".equals(path)) {
            spawned += spawnFanVolley(sl, "sculkhorde:small_brood_acid_projectile", caster, aimed, eye, aimDir, aimTarget, 1, 8.0f, 60);
        } else if ("sculk_ghast".equals(path)) {
            spawned += spawnFanVolley(sl, "sculkhorde:fire_ball_projectile", caster, aimed, eye, aimDir, aimTarget, 0, 12.0f, 70);
        } else if ("sculk_enderman".equals(path)) {
            EntityType<?> spikeType = firstType("sculkhorde:sculk_spine_spike_attack");
            for (int step = 1; step <= 3; step++) {
                Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.2)));
                spawned += spawnOne(sl, spikeType, caster, aimed, p, aimDir, 12.0f, 45, step * 3, false);
            }
            spawned += spawnOne(sl, firstType("sculkhorde:ender_bubble_attack"), caster, aimed, impactPos, aimDir, 11.0f, 60, 0, false);
        } else if ("angel_of_reaping".equals(path)) {
            spawned += spawnFanVolley(sl, "sculkhorde:soul_spear_projectile", caster, aimed, eye, aimDir, aimTarget, 1, 14.0f, 65);
            spawned += spawnFanVolley(sl, "sculkhorde:soul_fire_projectile", caster, aimed, eye, aimDir, aimTarget, 0, 12.0f, 65);
            Vec3 sp = eye.add(aimDir.scale(1.6));
            spawned += spawnOne(sl, firstType("sculkhorde:soul_blast"), caster, aimed, sp,
                    computeAimedDirection(sp, aimTarget, aimDir), 16.0f, 60, 0, false);
            EntityType<?> floorSpears = firstType("sculkhorde:floor_soul_spears");
            for (int step = 1; step <= 3; step++) {
                Vec3 p = snapToGround(sl, caster, caster.position().add(forwardHoriz.scale(step * 2.4)));
                spawned += spawnOne(sl, floorSpears, caster, aimed, p, aimDir, 14.0f, 45, step * 3, false);
            }
        }
        return spawned;
    }

    private static int castPhayriosisSignatureVfx(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity aimed, String path,
                                                  Vec3 eye, Vec3 aimDir, Vec3 aimTarget) {
        int spawned = 0;
        if ("converted_skeleton".equals(path)) {
            spawned += spawnFanVolley(sl, "phayriosisreborn:putrid_glob_projectile", caster, aimed, eye, aimDir, aimTarget, 1, 9.0f, 60);
        } else if (PHAYRIOSIS_ADVANCED_MOBS.contains(path)) {
            spawned += spawnFanVolley(sl, "phayriosisreborn:strongputridglobprojectile", caster, aimed, eye, aimDir, aimTarget, 1, 11.0f, 65);
            spawned += spawnFanVolley(sl, "phayriosisreborn:drav_spike", caster, aimed, eye, aimDir, aimTarget, 0, 12.0f, 60);
        } else if (PHAYRIOSIS_SONIC_MOBS.contains(path)) {
            spawned += spawnFanVolley(sl, "phayriosisreborn:parasitic_sonic_boom", caster, aimed, eye, aimDir, aimTarget, 0, 13.0f, 60);
        } else if (PHAYRIOSIS_ELITE_MOBS.contains(path)) {
            spawned += spawnFanVolley(sl, "phayriosisreborn:parasitic_sonic_boom", caster, aimed, eye, aimDir, aimTarget, 0, 14.0f, 65);
            spawned += spawnFanVolley(sl, "phayriosisreborn:flyingorymass", caster, aimed, eye, aimDir, aimTarget, 1, 12.0f, 65);
            spawned += spawnFanVolley(sl, "phayriosisreborn:infestation_projectile", caster, aimed, eye, aimDir, aimTarget, 0, 11.0f, 65);
        }
        return spawned;
    }

    private static int castMutationCraftSignatureVfx(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity aimed, String path,
                                                     Vec3 eye, Vec3 aimDir, Vec3 aimTarget) {
        int spawned = 0;
        if ("parasitic_shooter".equals(path)) {
            spawned += spawnFanVolley(sl, "mutationcraft:poisoned_orb", caster, aimed, eye, aimDir, aimTarget, 1, 10.0f, 60);
        } else if ("flayer".equals(path)) {
            Vec3 sp = eye.add(aimDir.scale(1.4));
            Vec3 dir = computeAimedDirection(sp, aimTarget, aimDir);
            spawned += spawnOne(sl, firstType("mutationcraft:necroptor_bomb"), caster, aimed, sp, dir, 12.0f, 65, 0, false);
        }
        return spawned;
    }

    private static boolean containsAny(String s, List<String> keywords) {
        for (String k : keywords) {
            if (s.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private static int spawnOne(ServerLevel sl, @Nullable EntityType<?> type, LivingEntity caster, @Nullable LivingEntity target,
                                Vec3 pos, Vec3 look, float damage, int duration, int warmup, boolean altFlag) {
        if (type == null) {
            return 0;
        }
        Entity ent = instantiateAttackEntity(sl, type, caster, target, pos, look, damage, duration, warmup, altFlag);
        if (ent == null) {
            return 0;
        }
        if (sl.addFreshEntity(ent)) {
            if (caster instanceof ServerPlayer) {
                ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
                if (rl != null && TRACKED_PLAYER_BEAM_IDS.contains(rl.toString())) {
                    Method setYaw = null;
                    Method setPitch = null;
                    try {
                        setYaw = ent.getClass().getMethod("setYaw", float.class);
                        setPitch = ent.getClass().getMethod("setPitch", float.class);
                    } catch (Throwable t) {
                        logFailureOnce("beam_methods:" + ent.getClass().getSimpleName(), t);
                    }
                    ACTIVE_PLAYER_BEAMS.put(caster.getUUID(), new ActivePlayerBeam(
                            caster.getUUID(), sl.dimension(), ent.getUUID(),
                            setYaw, setPitch, Math.max(10, duration)
                    ));
                }
            }
            return 1;
        }
        ent.discard();
        return 0;
    }

    @Nullable
    public static Entity instantiateAttackEntity(ServerLevel sl, EntityType<?> type, LivingEntity caster,
                                                 @Nullable LivingEntity target, Vec3 spawnPos, Vec3 look,
                                                 float damage, int durationTicks, int warmupTicks, boolean altFlag) {
        // Replays and direct projectile casts must never bypass the native spell constructor.
        if (ArsSpellCast.WATER_JET.equals(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type)))) return null;
        Entity bare;
        try {
            bare = type.create(sl);
        } catch (Throwable t) {
            logFailureOnce("entity_create:" + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type), t);
            return null;
        }
        if (bare == null) {
            return null;
        }
        Class<?> cls = bare.getClass();
        if (Modifier.isAbstract(cls.getModifiers())) {
            bare.discard();
            return null;
        }
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        float mcYaw = (float) Math.toDegrees(Math.atan2(-safeLook.x, safeLook.z));
        float mcPitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(safeLook.y, -1.0, 1.0)));
        float beamYawRad = (float) Math.toRadians(mcYaw + 90.0f);
        float beamPitchRad = (float) Math.toRadians(-mcPitch);
        float rotRad = (float) Math.toRadians(mcYaw);

        Entity chosen = null;
        try {
            LinkedHashSet<Constructor<?>> ctorSet = new LinkedHashSet<>(List.of(cls.getConstructors()));
            for (Constructor<?> dc : cls.getDeclaredConstructors()) {
                if (ctorSet.add(dc)) {
                    try {
                        dc.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                }
            }
            List<Constructor<?>> ctors = new ArrayList<>(ctorSet);
            ctors.sort((a, b) -> {
                boolean aOwner = hasLivingParam(a.getParameterTypes(), caster);
                boolean bOwner = hasLivingParam(b.getParameterTypes(), caster);
                int ownerCmp = Boolean.compare(bOwner, aOwner);
                if (ownerCmp != 0) {
                    return ownerCmp;
                }
                return Integer.compare(b.getParameterCount(), a.getParameterCount());
            });
            for (Constructor<?> c : ctors) {
                Class<?>[] p = c.getParameterTypes();
                Object[] args = matchConstructorArgs(p, type, sl, caster, target, spawnPos, safeLook,
                        beamYawRad, beamPitchRad, rotRad, damage, durationTicks, warmupTicks, altFlag);
                if (args != null) {
                    try {
                        Object inst = c.newInstance(args);
                        if (inst instanceof Entity e && !(e instanceof LivingEntity)) {
                            chosen = e;
                            bare.discard();
                            break;
                        }
                    } catch (Throwable t) {
                        logFailureOnce("ctor_match:" + cls.getSimpleName() + "#" + p.length, t);
                    }
                }
            }
            // Generalized type-guided fallback constructor synthesizer for arbitrary mod attack entities
            if (chosen == null) {
                List<Constructor<?>> sorted = new ArrayList<>();
                for (Constructor<?> c : ctors) {
                    if (c.getParameterCount() >= 2 && c.getParameterCount() <= 20) {
                        sorted.add(c);
                    }
                }
                sorted.sort((a, b) -> {
                    boolean aOwner = hasLivingParam(a.getParameterTypes(), caster);
                    boolean bOwner = hasLivingParam(b.getParameterTypes(), caster);
                    int ownerCmp = Boolean.compare(bOwner, aOwner);
                    if (ownerCmp != 0) {
                        return ownerCmp;
                    }
                    return Integer.compare(b.getParameterCount(), a.getParameterCount());
                });
                for (Constructor<?> c : sorted) {
                    Object[] args = synthesizeConstructorArgs(c.getParameterTypes(), type, sl, caster, target,
                            spawnPos, safeLook, beamYawRad, beamPitchRad, rotRad, damage, durationTicks, warmupTicks, altFlag);
                    if (args != null) {
                        try {
                            Object inst = c.newInstance(args);
                            if (inst instanceof Entity e && !(e instanceof LivingEntity)) {
                                chosen = e;
                                bare.discard();
                                break;
                            }
                        } catch (Throwable t) {
                            logFailureOnce("ctor_synth:" + cls.getSimpleName() + "#" + c.getParameterCount(), t);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            logFailureOnce("ctor_scan:" + cls.getSimpleName(), t);
        }

        if (chosen instanceof LivingEntity) {
            if (chosen != bare) {
                chosen.discard();
            }
            bare.discard();
            return null;
        }
        if (chosen == null) {
            if (bare instanceof LivingEntity) {
                bare.discard();
                return null;
            }
            chosen = bare;
        }

        // Ensure position, rotation, owner & projectile velocity are properly initialized
        if (Double.isFinite(spawnPos.x) && Double.isFinite(spawnPos.y) && Double.isFinite(spawnPos.z)) {
            if (chosen instanceof Projectile
                    || chosen.position().lengthSqr() < 1e-4
                    || (spawnPos.distanceToSqr(caster.position()) > 1.0 && chosen.position().distanceToSqr(caster.position()) < 0.04)) {
                chosen.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
            }
        }
        chosen.setYRot(mcYaw);
        chosen.setXRot(mcPitch);

        if (chosen instanceof AbstractArrow arrow) {
            arrow.setBaseDamage(Math.max(2.0, damage));
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        }
        if (chosen instanceof AbstractHurtingProjectile hurting) {
            hurting.setOwner(caster);
            hurting.accelerationPower = 0.10;
            hurting.setDeltaMovement(safeLook.scale(1.85));
        } else if (chosen instanceof Projectile proj) {
            proj.setOwner(caster);
            proj.shoot(safeLook.x, safeLook.y, safeLook.z, 1.85f, 0.0f);
        } else {
            trySetReflectiveOwner(chosen, caster);
            if (target != null) {
                trySetReflectiveTarget(chosen, target);
            }
            tryShootReflective(chosen, safeLook);
        }
        trySetReflectiveDamage(chosen, damage);
        tagIfIafRestrictedProjectile(chosen, caster, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type), damage);
        return chosen;
    }

    @Nullable
    private static Object[] matchConstructorArgs(Class<?>[] p, EntityType<?> type, ServerLevel sl,
                                                 LivingEntity caster, @Nullable LivingEntity target,
                                                 Vec3 pos, Vec3 look, float beamYawRad, float beamPitchRad,
                                                 float rotRad, float damage, int duration, int warmup, boolean altFlag) {
        int n = p.length;
        // (EntityType, Level, LivingEntity, double, double, double, float, float, int, float, float, int, boolean, float, float, float, boolean, float) -> AnnihilationBeamEntity
        if (n == 18 && isType(p[0]) && isLevel(p[1]) && isLivingParam(p[2], caster)
                && isD(p[3]) && isD(p[4]) && isD(p[5]) && isF(p[6]) && isF(p[7]) && isI(p[8]) && isF(p[9]) && isF(p[10])) {
            return new Object[]{type, sl, caster, pos.x, pos.y, pos.z, beamYawRad, beamPitchRad,
                    duration, damage, 0.0f, warmup, false, 0.0f, 0.0f, 1.0f, altFlag, 30.0f};
        }
        // (Level, x, y, z, yaw, duration, warmup, wait, radius, damage, hpDamage, soul, LivingEntity) -> Flame_Strike_Entity
        if (n == 13 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4])
                && isI(p[5]) && isI(p[6]) && isI(p[7]) && isF(p[8]) && isF(p[9]) && isF(p[10])
                && p[11] == boolean.class && isLivingParam(p[12], caster)) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, duration, warmup, 10, 3.2f, damage, 0.02f, altFlag, caster};
        }
        // (EntityType, Level, LivingEntity, double, double, double, float yaw, float pitch, int dur, float beamDirection, float dmg, float hpDmg) -> Abyss_Blast_Entity
        if (n == 12 && isType(p[0]) && isLevel(p[1]) && isLivingParam(p[2], caster)
                && isD(p[3]) && isD(p[4]) && isD(p[5]) && isF(p[6]) && isF(p[7]) && isI(p[8])
                && isF(p[9]) && isF(p[10]) && isF(p[11])) {
            return new Object[]{type, sl, caster, pos.x, pos.y, pos.z, beamYawRad, beamPitchRad, duration, 90.0f, damage, 0.02f};
        }
        // (EntityType, Level, LivingEntity, double, double, double, float yaw, float pitch, int dur, float dmg, float hpDmg) -> Death_Laser_Beam / EnergyBeam / LightningBeam
        if (n == 11 && isType(p[0]) && isLevel(p[1]) && isLivingParam(p[2], caster)
                && isD(p[3]) && isD(p[4]) && isD(p[5]) && isF(p[6]) && isF(p[7]) && isI(p[8]) && isF(p[9]) && isF(p[10])) {
            return new Object[]{type, sl, caster, pos.x, pos.y, pos.z, beamYawRad, beamPitchRad, duration, damage, 0.02f};
        }
        // (EntityType, Level, LivingEntity, double, double, double, float yaw, float pitch, int dur, float beamDirection) -> Mini_Abyss_Blast_Entity
        if (n == 10 && isType(p[0]) && isLevel(p[1]) && isLivingParam(p[2], caster)
                && isD(p[3]) && isD(p[4]) && isD(p[5]) && isF(p[6]) && isF(p[7]) && isI(p[8]) && isF(p[9])) {
            return new Object[]{type, sl, caster, pos.x, pos.y, pos.z, beamYawRad, beamPitchRad, duration, 90.0f};
        }
        // (EntityType, LivingEntity, double, double, double, double, double, double, float, Level) -> Axe_Blade_Entity / Tornado / ElectricityEntity
        if (n == 10 && isType(p[0]) && isLivingParam(p[1], caster)
                && isD(p[2]) && isD(p[3]) && isD(p[4]) && isD(p[5]) && isD(p[6]) && isD(p[7])
                && isF(p[8]) && isLevel(p[9])) {
            return new Object[]{type, caster, pos.x, pos.y, pos.z, look.x, look.y, look.z, damage, sl};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, damage, LivingEntity target, boolean right) -> Storm_Serpent_Entity
        if (n == 10 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isLivingParam(p[6], caster) && isF(p[7]) && isLivingParam(p[8], caster) && p[9] == boolean.class) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, damage, target, altFlag};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, int lifeTicks, float dmg, boolean isRed) -> SoulPillarEntity
        if (n == 10 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isLivingParam(p[6], caster) && isI(p[7]) && isF(p[8]) && p[9] == boolean.class) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, duration, damage, altFlag};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, int lifeTicks, float dmg, float radius) -> PoisonousShockwave
        if (n == 10 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isLivingParam(p[6], caster) && isI(p[7]) && isF(p[8]) && isF(p[9])) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, duration, damage, 2.5f};
        }
        // (Level, x, y, z, yaw, warmup, float radius, float dmg, LivingEntity, float hpDmg) -> Lightning_Storm_Entity
        if (n == 10 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isF(p[6]) && isF(p[7]) && isLivingParam(p[8], caster) && isF(p[9])) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, 3.0f, damage, caster, 0.02f};
        }
        // (EntityType, double x, double y, double z, double vx, double vy, double vz, Level, float dmg) -> Axe_Blade_Entity
        if (n == 9 && isType(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isD(p[4]) && isD(p[5]) && isD(p[6])
                && isLevel(p[7]) && isF(p[8])) {
            return new Object[]{type, pos.x, pos.y, pos.z, look.x, look.y, look.z, sl, damage};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, boolean, float damage) -> ShockwaveEntity
        if (n == 9 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isLivingParam(p[6], caster) && p[7] == boolean.class && isF(p[8])) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, altFlag, damage};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, float damage, boolean isRed) -> SoulBladeEntity
        if (n == 9 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isLivingParam(p[6], caster) && isF(p[7]) && p[8] == boolean.class) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, damage, altFlag};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, int duration, float damage) -> AnnihilationFlameStrike
        if (n == 9 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5])
                && isLivingParam(p[6], caster) && isI(p[7]) && isF(p[8])) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, duration, damage};
        }
        // (Level, x, y, z, duration, dmg, hpDmg, UUID, LivingEntity) -> Abyss_Mark_Entity
        if (n == 9 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isI(p[4]) && isF(p[5]) && isF(p[6])
                && p[7] == UUID.class && isLivingParam(p[8], caster)) {
            return new Object[]{sl, pos.x, pos.y, pos.z, duration, damage, 0.02f, caster.getUUID(), target};
        }
        // (EntityType, Level, double x, double y, double z, double ax, double ay, double az) -> Ice&Fire charges / HydraBreath
        if (n == 8 && isType(p[0]) && isLevel(p[1]) && isD(p[2]) && isD(p[3]) && isD(p[4]) && isD(p[5]) && isD(p[6]) && isD(p[7])) {
            return new Object[]{type, sl, pos.x, pos.y, pos.z, look.x * 0.25, look.y * 0.25, look.z * 0.25};
        }
        // (EntityType, double x, double y, double z, double vx, double vy, double vz, Level) -> LaserBulletEntity
        if (n == 8 && isType(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isD(p[4]) && isD(p[5]) && isD(p[6]) && isLevel(p[7])) {
            return new Object[]{type, pos.x, pos.y, pos.z, look.x * 0.3, look.y * 0.3, look.z * 0.3, sl};
        }
        // (EntityType, LivingEntity, double x, double y, double z, Vec3, float dmg, Level) -> Laser_Beam_Entity / Elemental_Spear_Entity
        if (n == 8 && isType(p[0]) && isLivingParam(p[1], caster)
                && isD(p[2]) && isD(p[3]) && isD(p[4]) && p[5] == Vec3.class && isF(p[6]) && isLevel(p[7])) {
            return new Object[]{type, caster, pos.x, pos.y, pos.z, look, damage, sl};
        }
        // (Level, x, y, z, yaw, warmup, float dmg, LivingEntity) -> Void_Rune / Flame_Jet / Ancient_Desert_Stele
        if (n == 8 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5]) && isF(p[6]) && isLivingParam(p[7], caster)) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, damage, caster};
        }
        // (Level, x, y, z, yaw, warmup, LivingEntity, float dmg) -> Phantom_Halberd_Entity / FallingSoulBladeEntity
        if (n == 8 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isF(p[4]) && isI(p[5]) && isLivingParam(p[6], caster) && isF(p[7])) {
            return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster, damage};
        }
        // (Level, LivingEntity, x, y, z, float dmg, boolean, LivingEntity passenger) -> BigShulkerBulletEntity
        if (n == 8 && isLevel(p[0]) && isLivingParam(p[1], caster) && isD(p[2]) && isD(p[3]) && isD(p[4])
                && isF(p[5]) && p[6] == boolean.class && isLivingParam(p[7], caster)) {
            return new Object[]{sl, caster, look.x, look.y, look.z, damage, false, target};
        }
        // (LivingEntity, double vx, double vy, double vz, Level, float dmg, LivingEntity target) -> Abyss_Orb_Entity
        if (n == 7 && isLivingParam(p[0], caster) && isD(p[1]) && isD(p[2]) && isD(p[3])
                && isLevel(p[4]) && isF(p[5]) && isLivingParam(p[6], caster)) {
            return new Object[]{caster, look.x, look.y, look.z, sl, damage, target};
        }
        // (Level, x, y, z, float/int, LivingEntity/float, int/LivingEntity) -> Void_Vortex / Sandstorm / FireColumn / IceSpike
        if (n == 7 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3])) {
            if (isF(p[4]) && isLivingParam(p[5], caster) && isI(p[6])) {
                return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, caster, duration};
            }
            if (isI(p[4]) && isF(p[5]) && isLivingParam(p[6], caster)) {
                return new Object[]{sl, pos.x, pos.y, pos.z, duration, rotRad, caster};
            }
            if (isF(p[4]) && isI(p[5]) && isLivingParam(p[6], caster)) {
                return new Object[]{sl, pos.x, pos.y, pos.z, rotRad, warmup, caster};
            }
        }
        // (Level, x, y, z, vx, vy, vz) -> Alex's Mobs projectiles
        if (n == 7 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isD(p[4]) && isD(p[5]) && isD(p[6])) {
            return new Object[]{sl, pos.x, pos.y, pos.z, look.x * 1.25, look.y * 1.25, look.z * 1.25};
        }
        // (LivingEntity, double x, double y, double z, Level, float dmg, float hpDmg) -> Axe_Blade_Entity
        if (n == 7 && isLivingParam(p[0], caster) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isLevel(p[4]) && isF(p[5]) && isF(p[6])) {
            return new Object[]{caster, look.x, look.y, look.z, sl, damage, 0.02f};
        }
        // (EntityType, LivingEntity, x, y, z, Level) -> LaserBulletEntity
        if (n == 6 && isType(p[0]) && isLivingParam(p[1], caster) && isD(p[2]) && isD(p[3]) && isD(p[4]) && isLevel(p[5])) {
            return new Object[]{type, caster, look.x, look.y, look.z, sl};
        }
        // (Level, LivingEntity, float, BlockState, Predicate) -> ThrownBlockProjectile
        if (n == 5 && isLevel(p[0]) && isLivingParam(p[1], caster) && isF(p[2])
                && p[3] == BlockState.class && p[4] == Predicate.class) {
            Predicate<LivingEntity> pred = e -> canElementalHit(caster, e);
            return new Object[]{sl, caster, damage, Blocks.COBBLESTONE.defaultBlockState(), pred};
        }
        // (Level, LivingEntity, float, Enum, int) -> FleshBomb
        if (n == 5 && isLevel(p[0]) && isLivingParam(p[1], caster) && isF(p[2]) && p[3].isEnum() && isI(p[4])) {
            Object[] constants = p[3].getEnumConstants();
            if (constants != null && constants.length > 0) {
                return new Object[]{sl, caster, damage, constants[0], 3};
            }
        }
        // (LivingEntity, double x, double y, double z, int) -> SculkSpineSpikeAttackEntity / FloorSoulSpearsAttackEntity
        if (n == 5 && isLivingParam(p[0], caster) && isD(p[1]) && isD(p[2]) && isD(p[3]) && isI(p[4])) {
            return new Object[]{caster, pos.x, pos.y, pos.z, warmup};
        }
        // (LivingEntity, Vec3, Level, float, LivingEntity) -> Wither_Homing_Missile_Entity
        if (n == 5 && isLivingParam(p[0], caster) && p[1] == Vec3.class && isLevel(p[2]) && isF(p[3]) && isLivingParam(p[4], caster)) {
            return new Object[]{caster, look, sl, damage, target};
        }
        // (LivingEntity, Vec3, Level, float, double) -> Water_Spear_Entity / Lightning_Spear_Entity
        if (n == 5 && isLivingParam(p[0], caster) && p[1] == Vec3.class && isLevel(p[2]) && isF(p[3]) && isD(p[4])) {
            return new Object[]{caster, look, sl, damage, 1.5d};
        }
        // (Level, LivingEntity, double x, double y, double z) -> Ignis_Abyss_Fireball
        if (n == 5 && isLevel(p[0]) && isLivingParam(p[1], caster) && isD(p[2]) && isD(p[3]) && isD(p[4])) {
            return new Object[]{sl, caster, look.x, look.y, look.z};
        }
        // (LivingEntity, Level, Predicate, float) -> TarBall
        if (n == 4 && isLivingParam(p[0], caster) && isLevel(p[1]) && p[2] == Predicate.class && isF(p[3])) {
            Predicate<LivingEntity> pred = e -> canElementalHit(caster, e);
            return new Object[]{caster, sl, pred, damage};
        }
        // (LivingEntity, Vec3, Level, float) -> Laser_Beam_Entity / Wither_Missile_Entity
        if (n == 4 && isLivingParam(p[0], caster) && p[1] == Vec3.class && isLevel(p[2]) && isF(p[3])) {
            return new Object[]{caster, look, sl, damage};
        }
        // (Level, LivingEntity, int duration, float damage) -> Wave_Entity
        if (n == 4 && isLevel(p[0]) && isLivingParam(p[1], caster) && isI(p[2]) && isF(p[3])) {
            return new Object[]{sl, caster, duration, damage};
        }
        // (EntityType, Level, LivingEntity, float) -> SmallAnnihilationBombEntity
        if (n == 4 && isType(p[0]) && isLevel(p[1]) && isLivingParam(p[2], caster) && isF(p[3])) {
            return new Object[]{type, sl, caster, damage};
        }
        // (EntityType, Level, float, LivingEntity) -> FireBreath / Ashen_Breath_Entity
        if (n == 4 && isType(p[0]) && isLevel(p[1]) && isF(p[2]) && isLivingParam(p[3], caster)) {
            return new Object[]{type, sl, damage, caster};
        }
        // (Level, double x, double y, double z) -> EarthQuake_Entity
        if (n == 4 && isLevel(p[0]) && isD(p[1]) && isD(p[2]) && isD(p[3])) {
            return new Object[]{sl, pos.x, pos.y, pos.z};
        }
        // (EntityType, Level, LivingEntity)
        if (n == 3 && isType(p[0]) && isLevel(p[1]) && isLivingParam(p[2], caster)) {
            return new Object[]{type, sl, caster};
        }
        // (EntityType, LivingEntity, Level) -> KeresSlash
        if (n == 3 && isType(p[0]) && isLivingParam(p[1], caster) && isLevel(p[2])) {
            return new Object[]{type, caster, sl};
        }
        // (Level, LivingEntity, ItemStack) -> ThrownCoral_Spear_Entity / ThrownCoral_Bardiche_Entity
        if (n == 3 && isLevel(p[0]) && isLivingParam(p[1], caster) && p[2] == ItemStack.class) {
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
            Item item = id != null ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null) : null;
            ItemStack stack = (item != null && item != Items.AIR) ? new ItemStack(item) : ItemStack.EMPTY;
            return new Object[]{sl, caster, stack};
        }
        // (Level, float, LivingEntity) -> Blazing_Bone_Entity
        if (n == 3 && isLevel(p[0]) && isF(p[1]) && isLivingParam(p[2], caster)) {
            return new Object[]{sl, damage, caster};
        }
        // (Level, LivingEntity, float) -> Stinger / Harpoon / SculkHorde projectiles
        if (n == 3 && isLevel(p[0]) && isLivingParam(p[1], caster) && isF(p[2])) {
            return new Object[]{sl, caster, damage};
        }
        // (Level, LivingEntity, Predicate) -> BileProjectile
        if (n == 3 && isLevel(p[0]) && isLivingParam(p[1], caster) && p[2] == Predicate.class) {
            Predicate<LivingEntity> pred = e -> canElementalHit(caster, e);
            return new Object[]{sl, caster, pred};
        }
        // (Level, LivingEntity, boolean/Boolean) -> SoulStrike / Alex's Mobs
        if (n == 3 && isLevel(p[0]) && isLivingParam(p[1], caster) && (p[2] == boolean.class || p[2] == Boolean.class)) {
            return new Object[]{sl, caster, altFlag};
        }
        // (Level, LivingEntity)
        if (n == 2 && isLevel(p[0]) && isLivingParam(p[1], caster)) {
            return new Object[]{sl, caster};
        }
        // (LivingEntity, Level) -> PoisonedOrbEntity
        if (n == 2 && isLivingParam(p[0], caster) && isLevel(p[1])) {
            return new Object[]{caster, sl};
        }
        return null;
    }

    @Nullable
    private static Object[] synthesizeConstructorArgs(Class<?>[] params, EntityType<?> type, ServerLevel sl,
                                                      LivingEntity caster, @Nullable LivingEntity target,
                                                      Vec3 pos, Vec3 look, float beamYawRad, float beamPitchRad,
                                                      float rotRad, float damage, int duration, int warmup, boolean altFlag) {
        Object[] args = new Object[params.length];
        int floatCount = 0;
        boolean hasLiving = false;
        boolean hasConsecutiveFloats = false;
        for (int i = 0; i < params.length; i++) {
            Class<?> c = params[i];
            if (c == float.class || c == Float.class) {
                floatCount++;
                if (i + 1 < params.length && (params[i + 1] == float.class || params[i + 1] == Float.class)) {
                    hasConsecutiveFloats = true;
                }
            }
            if (isLivingParam(c, caster) || c == Entity.class) {
                hasLiving = true;
            }
        }
        int doubleIdx = 0;
        int floatIdx = 0;
        int intIdx = 0;
        int vecIdx = 0;
        int entityIdx = 0;
        float positiveDamage = damage > 0.0f ? damage : 8.0f;
        for (int i = 0; i < params.length; i++) {
            Class<?> c = params[i];
            if (isType(c)) {
                args[i] = type;
            } else if (isLevel(c)) {
                args[i] = sl;
            } else if (isLivingParam(c, caster) || c == Entity.class) {
                args[i] = entityIdx++ == 0 ? caster : target;
            } else if (c == Vec3.class) {
                args[i] = vecIdx++ == 0 ? look : pos;
            } else if (c == BlockPos.class) {
                args[i] = BlockPos.containing(pos);
            } else if (c == UUID.class) {
                args[i] = caster.getUUID();
            } else if (c == double.class || c == Double.class) {
                int comp = doubleIdx % 3;
                boolean velTriple = doubleIdx >= 3;
                args[i] = velTriple
                        ? (comp == 0 ? look.x * 0.35 : (comp == 1 ? look.y * 0.35 : look.z * 0.35))
                        : (comp == 0 ? pos.x : (comp == 1 ? pos.y : pos.z));
                doubleIdx++;
            } else if (c == float.class || c == Float.class) {
                if (floatCount == 1) {
                    args[i] = hasLiving ? positiveDamage : 3.0f;
                } else if (!hasConsecutiveFloats && floatCount == 2) {
                    args[i] = (floatIdx == 0) ? 3.0f : positiveDamage;
                } else {
                    args[i] = switch (floatIdx) {
                        case 0 -> rotRad;
                        case 1 -> beamPitchRad;
                        case 2 -> positiveDamage;
                        default -> 2.5f;
                    };
                }
                floatIdx++;
            } else if (c == int.class || c == Integer.class) {
                args[i] = (intIdx++ == 0) ? duration : warmup;
            } else if (c == boolean.class || c == Boolean.class) {
                args[i] = altFlag;
            } else if (c == String.class) {
                args[i] = "";
            } else if (c.isEnum()) {
                Object[] constants = c.getEnumConstants();
                if (constants == null || constants.length == 0) {
                    return null;
                }
                args[i] = constants[0];
            } else {
                return null;
            }
        }
        return args;
    }

    private static boolean isType(Class<?> c) {
        return EntityType.class.isAssignableFrom(c);
    }

    private static boolean isLevel(Class<?> c) {
        return c.isAssignableFrom(ServerLevel.class) || Level.class.isAssignableFrom(c);
    }

    private static boolean isLivingParam(Class<?> c, LivingEntity caster) {
        return c.isAssignableFrom(caster.getClass()) || c == LivingEntity.class;
    }

    private static boolean isD(Class<?> c) {
        return c == double.class || c == Double.class;
    }

    private static boolean isF(Class<?> c) {
        return c == float.class || c == Float.class;
    }

    private static boolean isI(Class<?> c) {
        return c == int.class || c == Integer.class;
    }

    @Nullable
    private static EntityType<?> firstType(String... ids) {
        for (String id : ids) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
            }
        }
        return null;
    }

    private static Vec3 resolveAimPoint(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity aimed,
                                        Vec3 eye, Vec3 look, double range) {
        if (aimed != null && aimed.isAlive()) {
            return aimed.position();
        }
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation();
        }
        Vec3 fallback = caster.position().add(look.x * 10.0, 0.0, look.z * 10.0);
        return snapToGround(sl, caster, fallback);
    }

    private static Vec3 snapToGround(ServerLevel sl, LivingEntity caster, Vec3 p) {
        BlockHitResult drop = sl.clip(new ClipContext(
                new Vec3(p.x, p.y + 4.0, p.z),
                new Vec3(p.x, p.y - 8.0, p.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        if (drop.getType() == HitResult.Type.BLOCK) {
            return drop.getLocation();
        }
        return p;
    }

    private static Vec3 rotateHoriz(Vec3 v, double angleRad) {
        double c = Math.cos(angleRad);
        double s = Math.sin(angleRad);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c).normalize();
    }

    private static void trySetReflectiveOwner(Entity entity, LivingEntity owner) {
        for (String methodName : List.of("setOwner", "setCaster", "setShooter", "setCasterUUID", "setOwnerUUID", "m_5602_")) {
            for (Method m : entity.getClass().getMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == 1) {
                    Class<?> pt = m.getParameterTypes()[0];
                    try {
                        if (pt.isAssignableFrom(owner.getClass())) {
                            m.invoke(entity, owner);
                            return;
                        }
                        if (pt == UUID.class) {
                            m.invoke(entity, owner.getUUID());
                            return;
                        }
                    } catch (Throwable t) {
                        logFailureOnce("reflective_owner:" + entity.getClass().getSimpleName() + "." + methodName, t);
                    }
                }
            }
        }
    }

    private static boolean hasLivingParam(Class<?>[] params, LivingEntity caster) {
        for (Class<?> c : params) {
            if (isLivingParam(c, caster)) {
                return true;
            }
        }
        return false;
    }

    private static void trySetReflectiveDamage(Entity entity, float damage) {
        for (String methodName : List.of("setDamage", "setAttackDamage")) {
            for (Method m : entity.getClass().getMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == 1) {
                    Class<?> pt = m.getParameterTypes()[0];
                    try {
                        if (pt == float.class || pt == Float.class) {
                            m.invoke(entity, damage);
                            return;
                        }
                        if (pt == double.class || pt == Double.class) {
                            m.invoke(entity, (double) damage);
                            return;
                        }
                    } catch (Throwable t) {
                        logFailureOnce("reflective_dmg:" + entity.getClass().getSimpleName() + "." + methodName, t);
                    }
                }
            }
        }
    }

    private static void trySetReflectiveTarget(Entity entity, LivingEntity target) {
        for (String methodName : List.of("setTarget", "setTargetEntity", "setTargetUUID")) {
            for (Method m : entity.getClass().getMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == 1) {
                    Class<?> pt = m.getParameterTypes()[0];
                    try {
                        if (pt.isAssignableFrom(target.getClass())) {
                            m.invoke(entity, target);
                            return;
                        }
                        if (pt == UUID.class) {
                            m.invoke(entity, target.getUUID());
                            return;
                        }
                    } catch (Throwable t) {
                        logFailureOnce("reflective_target:" + entity.getClass().getSimpleName() + "." + methodName, t);
                    }
                }
            }
        }
    }

    private static void tryShootReflective(Entity entity, Vec3 look) {
        for (String methodName : List.of("shoot", "m_6686_")) {
            for (Method m : entity.getClass().getMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == 5) {
                    Class<?>[] pt = m.getParameterTypes();
                    if (pt[0] == double.class && pt[1] == double.class && pt[2] == double.class
                            && pt[3] == float.class && pt[4] == float.class) {
                        try {
                            m.invoke(entity, look.x, look.y, look.z, 1.5f, 0.0f);
                            return;
                        } catch (Throwable t) {
                            logFailureOnce("reflective_shoot:" + entity.getClass().getSimpleName() + "." + methodName, t);
                        }
                    }
                }
            }
        }
    }
}

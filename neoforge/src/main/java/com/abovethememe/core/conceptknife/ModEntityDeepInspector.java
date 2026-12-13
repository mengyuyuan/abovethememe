package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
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

    private static final boolean HAS_WITHER_STORM = ModList.get().isLoaded("witherstormmod");
    private static final ResourceLocation WITHER_STORM_CLUSTER_ID = ResourceLocation.fromNamespaceAndPath("witherstormmod", "block_cluster");
    @Nullable private static volatile EntityType<?> cachedBlockClusterType;
    private static volatile boolean blockClusterTypeResolved = false;

    private static final Map<String, List<String>> VERIFIED_ENTITY_PROJECTILES = Map.ofEntries(
            Map.entry("cataclysm:ignis", List.of("cataclysm:ignis_abyss_fireball", "cataclysm:ignis_fireball", "cataclysm:flame_strike")),
            Map.entry("cataclysm:ignited_revenant", List.of("cataclysm:ashen_breath", "cataclysm:blazing_bone")),
            Map.entry("cataclysm:the_harbinger", List.of("cataclysm:wither_homing_missile", "cataclysm:wither_missile", "cataclysm:death_laser_beam")),
            Map.entry("cataclysm:the_prowler", List.of("cataclysm:death_laser_beam", "cataclysm:wither_homing_missile")),
            Map.entry("cataclysm:the_watcher", List.of("cataclysm:laser_beam")),
            Map.entry("cataclysm:the_leviathan", List.of("cataclysm:abyss_blast", "cataclysm:abyss_orb", "cataclysm:abyss_mine")),
            Map.entry("cataclysm:the_baby_leviathan", List.of("cataclysm:mini_abyss_blast")),
            Map.entry("cataclysm:ender_guardian", List.of("cataclysm:ender_guardian_bullet", "cataclysm:void_rune", "cataclysm:void_vortex")),
            Map.entry("cataclysm:ender_golem", List.of("cataclysm:void_rune")),
            Map.entry("cataclysm:endermaptera", List.of("cataclysm:void_shard")),
            Map.entry("cataclysm:netherite_monstrosity", List.of("cataclysm:lava_bomb", "cataclysm:flare_bomb", "cataclysm:flame_jet")),
            Map.entry("cataclysm:old_netherite_monstrosity", List.of("cataclysm:lava_bomb", "cataclysm:flare_bomb", "cataclysm:flame_jet")),
            Map.entry("cataclysm:amethyst_crab", List.of("cataclysm:amethyst_cluster_projectile", "cataclysm:earthquake")),
            Map.entry("cataclysm:maledictus", List.of("cataclysm:phantom_halberd", "cataclysm:phantom_arrow")),
            Map.entry("cataclysm:aptrgangr", List.of("cataclysm:axe_blade")),
            Map.entry("cataclysm:ancient_remnant", List.of("cataclysm:sandstorm", "cataclysm:ancient_desert_stele")),
            Map.entry("cataclysm:ancient_ancient_remnant", List.of("cataclysm:sandstorm", "cataclysm:ancient_desert_stele")),
            Map.entry("cataclysm:wadjet", List.of("cataclysm:ancient_desert_stele", "cataclysm:sandstorm_projectile", "cataclysm:poison_dart")),
            Map.entry("cataclysm:kobolediator", List.of("cataclysm:poison_dart")),
            Map.entry("cataclysm:koboleton", List.of("cataclysm:poison_dart")),
            Map.entry("cataclysm:scylla", List.of("cataclysm:lightning_spear", "cataclysm:water_spear", "cataclysm:storm_serpent", "cataclysm:wave")),
            Map.entry("cataclysm:clawdian", List.of("cataclysm:accretion", "cataclysm:wave")),
            Map.entry("cataclysm:cindaria", List.of("cataclysm:water_spear")),
            Map.entry("cataclysm:deepling_brute", List.of("cataclysm:coral_bardiche")),
            Map.entry("cataclysm:deepling", List.of("cataclysm:coral_spear")),
            Map.entry("cataclysm:deepling_warlock", List.of("cataclysm:abyss_mark")),
            Map.entry("cataclysm:lionfish", List.of("cataclysm:lionfish_spike")),
            Map.entry("cataclysm:symbiocto", List.of("cataclysm:octo_ink")),
            Map.entry("legendary_monsters:the_obliterator", List.of("legendary_monsters:annihilation_beam", "legendary_monsters:energy_laser", "legendary_monsters:tracking_bomb")),
            Map.entry("legendary_monsters:annihilation_pursuer", List.of("legendary_monsters:green_flame_strike", "legendary_monsters:small_dimensional_bomb")),
            Map.entry("legendary_monsters:flameborn_guard", List.of("legendary_monsters:green_flame_strike")),
            Map.entry("legendary_monsters:flame_drifter", List.of("legendary_monsters:small_dimensional_bomb")),
            Map.entry("legendary_monsters:lava_eater", List.of("legendary_monsters:fire_pillar", "legendary_monsters:fire_breath")),
            Map.entry("legendary_monsters:frostbitten_golem", List.of("legendary_monsters:ice_spike")),
            Map.entry("legendary_monsters:cloud_golem", List.of("legendary_monsters:energy_beam", "legendary_monsters:tornado", "legendary_monsters:electric_burst")),
            Map.entry("legendary_monsters:dark_cloud_golem", List.of("legendary_monsters:energy_beam", "legendary_monsters:tornado", "legendary_monsters:electric_burst")),
            Map.entry("legendary_monsters:hovering_hurricane", List.of("legendary_monsters:tornado")),
            Map.entry("legendary_monsters:shulker_mimic", List.of("legendary_monsters:gravity_big_shulker_bullet", "legendary_monsters:big_shulker_bullet")),
            Map.entry("legendary_monsters:posessed_paladin", List.of("legendary_monsters:soul_strike", "legendary_monsters:soul_pillar", "legendary_monsters:underground_soul_blade")),
            Map.entry("legendary_monsters:ancient_guardian", List.of("legendary_monsters:shockwave")),
            Map.entry("legendary_monsters:withered_abomination", List.of("legendary_monsters:shockwave")),
            Map.entry("legendary_monsters:overgrown_colossus", List.of("legendary_monsters:poison_shockwave")),
            Map.entry("legendary_monsters:skeletosaurus", List.of("legendary_monsters:shockwave")),
            Map.entry("legendary_monsters:dune_sentinel", List.of("legendary_monsters:bomb")),
            Map.entry("witherstormmod:withered_symbiont", List.of("witherstormmod:blue_flaming_wither_skull", "witherstormmod:flaming_wither_skull")),
            Map.entry("iceandfire:lightning_dragon", List.of("iceandfire:lightning_dragon_charge")),
            Map.entry("iceandfire:ice_dragon", List.of("iceandfire:ice_dragon_charge")),
            Map.entry("iceandfire:black_frost_dragon", List.of("iceandfire:ice_dragon_charge")),
            Map.entry("iceandfire:fire_dragon", List.of("iceandfire:fire_dragon_charge")),
            Map.entry("iceandfire:stymphalian_bird", List.of("iceandfire:stymphalian_feather")),
            Map.entry("iceandfire:pixie", List.of("iceandfire:pixie_charge")),
            Map.entry("iceandfire:dread_lich", List.of("iceandfire:dread_lich_skull")),
            Map.entry("iceandfire:ghost", List.of("iceandfire:ghost_sword")),
            Map.entry("iceandfire:hydra", List.of("iceandfire:hydra_breath")),
            Map.entry("iceandfire:sea_serpent", List.of("iceandfire:sea_serpent_bubbles")),
            Map.entry("alexsmobs:crimson_mosquito", List.of("alexsmobs:mosquito_spit")),
            Map.entry("alexsmobs:warped_mosco", List.of("alexsmobs:hemolymph")),
            Map.entry("alexsmobs:guster", List.of("alexsmobs:sand_shot")),
            Map.entry("alexsmobs:cachalot_whale", List.of("alexsmobs:cachalot_echo")),
            Map.entry("alexsmobs:froststalker", List.of("alexsmobs:ice_shard")),
            Map.entry("alexsmobs:flutter", List.of("alexsmobs:pollen_ball")),
            Map.entry("alexsmobs:void_worm", List.of("alexsmobs:void_worm_shot")),
            Map.entry("alexsmobs:mudskipper", List.of("alexsmobs:mud_ball")),
            Map.entry("celestisynth:rainfall_turret", List.of("celestisynth:rainfall_arrow")),
            Map.entry("celestisynth:traverser", List.of("celestisynth:keres_slash")),
            Map.entry("spore:gazenbreacher", List.of("spore:bile")),
            Map.entry("spore:licker", List.of("spore:bile")),
            Map.entry("spore:hollen", List.of("spore:bile")),
            Map.entry("spore:kraken", List.of("spore:harpoon")),
            Map.entry("spore:hindenburg", List.of("spore:thrown_tumor")),
            Map.entry("spore:sieger", List.of("spore:thrown_tumor")),
            Map.entry("spore:hohlfresser", List.of("spore:vomit_ball", "spore:thrown_tumor")),
            Map.entry("spore:howitzer", List.of("spore:flesh_bomb")),
            Map.entry("spore:leviathan", List.of("spore:drowned_flesh_bomb", "spore:acid_ball")),
            Map.entry("spore:verfall", List.of("spore:tar_ball")),
            Map.entry("spore:brute", List.of("spore:thrown_block")),
            Map.entry("spore:ogre", List.of("spore:thrown_block")),
            Map.entry("spore:busser", List.of("spore:stinger", "spore:thrown_block")),
            Map.entry("spore:chemist", List.of("spore:tar_ball", "spore:acid_ball")),
            Map.entry("spore:spitter", List.of("spore:acid_ball", "spore:bile")),
            Map.entry("spore:biobloob", List.of("spore:bile", "spore:acid_ball")),
            Map.entry("spore:usurper", List.of("spore:usurper_vomit_ball")),
            Map.entry("sculkhorde:sculk_spitter", List.of("sculkhorde:sculk_acidic_projectile")),
            Map.entry("sculkhorde:sculk_guardian", List.of("sculkhorde:acid_blob_projectile")),
            Map.entry("sculkhorde:sculk_brood_hatcher", List.of("sculkhorde:small_brood_acid_projectile")),
            Map.entry("sculkhorde:sculk_brood_spitter", List.of("sculkhorde:small_brood_acid_projectile")),
            Map.entry("sculkhorde:sculk_ghast", List.of("sculkhorde:fire_ball_projectile")),
            Map.entry("sculkhorde:sculk_enderman", List.of("sculkhorde:sculk_spine_spike_attack", "sculkhorde:ender_bubble_attack")),
            Map.entry("sculkhorde:angel_of_reaping", List.of(
                    "sculkhorde:soul_spear_projectile", "sculkhorde:soul_fire_projectile",
                    "sculkhorde:soul_ice_projectile", "sculkhorde:soul_poison_projectile",
                    "sculkhorde:soul_breeze_projectile", "sculkhorde:soul_fly_swatter_projectile",
                    "sculkhorde:soul_blast", "sculkhorde:floor_soul_spears")),
            Map.entry("phayriosisreborn:converted_skeleton", List.of("phayriosisreborn:putrid_glob_projectile")),
            Map.entry("phayriosisreborn:gory_beast", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:monstrosity", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:primal_assaulter", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:primal_hatchery", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:primal_hunter", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:primal_injector", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:primal_spitter", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:primal_tank", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:seeder", List.of("phayriosisreborn:strongputridglobprojectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:converted_bear", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_camel", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_dolphin", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_enderman", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_evoker", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_golem", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_horse", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_llama", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_phantom", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_ravager", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_sniffer", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_vindicator", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:converted_witch", List.of("phayriosisreborn:parasitic_sonic_boom")),
            Map.entry("phayriosisreborn:gory_titan", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_blightlord", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_bomber", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_kingdom", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_multiplier", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_resistor", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_stalker", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_strangulator", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:immaculate_whisperer", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("phayriosisreborn:victim", List.of("phayriosisreborn:parasitic_sonic_boom", "phayriosisreborn:flyingorymass", "phayriosisreborn:infestation_projectile", "phayriosisreborn:drav_spike")),
            Map.entry("mutationcraft:parasitic_shooter", List.of("mutationcraft:poisoned_orb")),
            Map.entry("mutationcraft:flayer", List.of("mutationcraft:necroptor_bomb"))
    );

    private static final Map<String, String> VERIFIED_SIGNATURE_EFFECTS = Map.ofEntries(
            Map.entry("cataclysm:ignis", "cataclysm:blazing_brand"),
            Map.entry("cataclysm:ignited_berserker", "cataclysm:blazing_brand"),
            Map.entry("cataclysm:the_leviathan", "cataclysm:abyssal_burn"),
            Map.entry("cataclysm:maledictus", "cataclysm:ghost_sickness"),
            Map.entry("cataclysm:netherite_monstrosity", "cataclysm:bone_fracture"),
            Map.entry("cataclysm:old_netherite_monstrosity", "cataclysm:bone_fracture"),
            Map.entry("cataclysm:ancient_remnant", "cataclysm:curse_of_desert"),
            Map.entry("cataclysm:ancient_ancient_remnant", "cataclysm:curse_of_desert"),
            Map.entry("cataclysm:wadjet", "cataclysm:curse_of_desert"),
            Map.entry("cataclysm:scylla", "cataclysm:wetness"),
            Map.entry("cataclysm:clawdian", "cataclysm:abyssal_curse"),
            Map.entry("cataclysm:cindaria", "cataclysm:abyssal_curse"),
            Map.entry("cataclysm:aptrgangr", "cataclysm:abyssal_curse"),
            Map.entry("cataclysm:coralssus", "cataclysm:abyssal_curse"),
            Map.entry("cataclysm:hippocamtus", "cataclysm:abyssal_curse"),
            Map.entry("cataclysm:kobolediator", "cataclysm:abyssal_curse"),
            Map.entry("cataclysm:the_prowler", "cataclysm:abyssal_curse"),
            Map.entry("legendary_monsters:the_obliterator", "legendary_monsters:annihilation"),
            Map.entry("legendary_monsters:annihilation_pursuer", "legendary_monsters:annihilation"),
            Map.entry("legendary_monsters:frostbitten_golem", "legendary_monsters:freeze")
    );

    private static volatile boolean optionalBridgesRegistered = false;
    private static volatile boolean wsReflectionInit = false;
    private static final Set<String> LOGGED_WARNINGS = ConcurrentHashMap.newKeySet();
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
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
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
            try {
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
                            if (lowerName.contains("truedamage") || lowerName.contains("armorpierce")
                                    || lowerName.contains("armor_pierce") || lowerName.contains("piercearmor")
                                    || lowerName.contains("ignorearmor") || lowerName.contains("ignoresarmor")
                                    || lowerName.contains("unblockable") || lowerName.contains("bypassinvuln")
                                    || lowerName.contains("percentagedamage") || lowerName.contains("hpdamage")) {
                                meta.hasTrueDamageMechanic = true;
                            }
                            if (lowerName.contains("invuln") || lowerName.contains("shield")
                                    || lowerName.contains("barrier") || lowerName.contains("damagecap")
                                    || lowerName.contains("damagelimit") || lowerName.contains("immunity")
                                    || lowerName.contains("immune")) {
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
            } catch (Throwable ignored) {
            }
            try {
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getParameterCount() != 0) {
                        continue;
                    }
                    String mname = m.getName();
                    String lower = mname.toLowerCase(Locale.ROOT);
                    try {
                        if ((mname.equals("DamageCap") || mname.equals("getDamageCap") || mname.equals("getDamageLimit")
                                || mname.equals("getMaxDamage") || mname.equals("DpsCap")
                                || lower.contains("damagecap") || lower.contains("damagelimit") || lower.contains("dpscap"))
                                && (m.getReturnType() == float.class || m.getReturnType() == double.class)) {
                            m.setAccessible(true);
                            if (meta.damageCapMethod == null) {
                                meta.damageCapMethod = m;
                            }
                        } else if ((mname.equals("NatureRegen") || mname.equals("getNatureRegen")
                                || lower.contains("natureregen") || lower.contains("regenrate") || lower.contains("getregen"))
                                && (m.getReturnType() == float.class || m.getReturnType() == double.class)) {
                            m.setAccessible(true);
                            if (meta.natureRegenMethod == null) {
                                meta.natureRegenMethod = m;
                            }
                        } else if (lower.contains("iscompletelyinvulnerable") || lower.contains("getinvulnerableticks")
                                || lower.contains("isinvulnerable") || lower.contains("hasshield") || lower.contains("hasbarrier")) {
                            meta.hasInvulnMechanic = true;
                        } else if (lower.contains("summon") || lower.contains("revive") || lower.contains("playdead")) {
                            meta.hasSummonOrRebirthMechanic = true;
                        } else if (lower.contains("truedamage") || lower.contains("armorpierce") || lower.contains("bypassarmor")
                                || lower.contains("ignorearmor") || lower.contains("unblockable") || lower.contains("bypassinvuln")) {
                            meta.hasTrueDamageMechanic = true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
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
                || u.contains("ANIMATION_STATE") || u.contains("ATTACK_ANIM") || u.contains("ANIM_STATE")
                || u.contains("ANIMATION_ID") || u.contains("CURRENT_ANIMATION")
                || u.contains("HURT_HEAD_TIME") || u.contains("COOLDOWN") || u.endsWith("_ID")
                || u.equals("DATA_ID") || u.endsWith("_POS") || u.contains("ROT_")
                || u.contains("AIR_SUPPLY") || u.contains("CUSTOM_NAME") || u.contains("SILENT")
                || u.contains("NO_GRAVITY") || u.contains("POSE") || u.contains("ARROW_COUNT")
                || u.contains("STINGER_COUNT") || u.contains("EFFECT_COLOR") || u.contains("EFFECT_AMBIENCE")
                || u.contains("LIFE") || u.endsWith("_HP") || u.equals("HEALTH")) {
            return true;
        }
        // Allow all non-noisy mod EntityDataAccessors (numeric / boolean / enum) to auto-adapt cleanly
        return false;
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

    public static List<String> collectBrainBehaviorClassNames(@Nullable LivingEntity target) {
        if (target == null) {
            return List.of();
        }
        Brain<?> brain = target.getBrain();
        if (brain == null) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        try {
            for (BehaviorControl<?> bc : brain.getRunningBehaviors()) {
                if (bc != null && visited.add(bc)) {
                    collectBehaviorControlClassNames(bc, names, 0, visited);
                }
            }
        } catch (Throwable t) {
            logWarnOnce("brain_running:" + target.getClass().getSimpleName(), t);
        }
        try {
            for (Field f : Brain.class.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                f.setAccessible(true);
                Object outer = f.get(brain);
                if (outer instanceof Map<?, ?> outerMap) {
                    for (Object val : outerMap.values()) {
                        extractBehaviorObjects(val, names, 0, visited);
                    }
                }
            }
        } catch (Throwable t) {
            logWarnOnce("brain_fields:" + target.getClass().getSimpleName(), t);
        }
        return new ArrayList<>(names);
    }

    private static void extractBehaviorObjects(@Nullable Object obj, Set<String> out, int depth, Set<Object> visited) {
        if (obj == null || depth > 5 || !visited.add(obj)) {
            return;
        }
        if (obj instanceof BehaviorControl<?> bc) {
            collectBehaviorControlClassNames(bc, out, depth, visited);
        } else if (obj instanceof Map<?, ?> map) {
            for (Object v : map.values()) {
                extractBehaviorObjects(v, out, depth + 1, visited);
            }
        } else if (obj instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                extractBehaviorObjects(item, out, depth + 1, visited);
            }
        }
    }

    private static void collectBehaviorControlClassNames(BehaviorControl<?> bc, Set<String> out, int depth, Set<Object> visited) {
        out.add(bc.getClass().getName());
        if (depth >= 4) {
            return;
        }
        for (Class<?> c = bc.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    if (Iterable.class.isAssignableFrom(f.getType()) || BehaviorControl.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        extractBehaviorObjects(f.get(bc), out, depth + 1, visited);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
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
    public static Tag readSynchedRawTag(LivingEntity target, String synchedKey) {
        AccessorMeta am = resolveAccessorMeta(target.getClass(), synchedKey);
        if (am == null) {
            return null;
        }
        try {
            Object val = target.getEntityData().get(am.accessor());
            if (val instanceof Boolean b) {
                return net.minecraft.nbt.ByteTag.valueOf((byte) (b ? 1 : 0));
            }
            if (val instanceof Byte b) {
                return net.minecraft.nbt.ByteTag.valueOf(b);
            }
            if (val instanceof Integer i) {
                return net.minecraft.nbt.IntTag.valueOf(i);
            }
            if (val instanceof Float f) {
                return net.minecraft.nbt.FloatTag.valueOf(f);
            }
            if (val instanceof Double d) {
                return net.minecraft.nbt.DoubleTag.valueOf(d);
            }
            if (val instanceof Enum<?> e) {
                return net.minecraft.nbt.IntTag.valueOf(e.ordinal());
            }
        } catch (Throwable ignored) {
        }
        return null;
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
            if (u.contains("LIFE") || u.endsWith("_HP") || u.equals("HEALTH")
                    || u.contains("COOLDOWN") || u.endsWith("_CD") || u.equals("CD")
                    || u.contains("TIMER") || u.contains("DELAY")) {
                return false;
            }
            boolean invertBool = u.contains("DISABLED") || u.contains("SHIELD_BREAK") || u.contains("SHIELD_BROKEN") || u.contains("SLEEP");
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

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean setSynchedFieldValue(@Nullable LivingEntity target, String fieldKey, Tag rawVal) {
        if (target == null || fieldKey == null || fieldKey.isEmpty() || rawVal == null) {
            return false;
        }
        String lookupKey = fieldKey.startsWith("synched:") ? fieldKey : "synched:#" + fieldKey;
        AccessorMeta am = resolveAccessorMeta(target.getClass(), lookupKey);
        if (am == null) {
            return false;
        }
        String u = am.fieldName().toUpperCase(Locale.ROOT);
        if (u.contains("LIFE") || u.endsWith("_HP") || u.equals("HEALTH")) {
            return false;
        }
        try {
            EntityDataAccessor rawAccessor = am.accessor();
            Object current = target.getEntityData().get(rawAccessor);
            if (current == null) {
                return false;
            }
            if (rawVal instanceof NumericTag num) {
                if (current instanceof Boolean) {
                    target.getEntityData().set(rawAccessor, num.getAsByte() != 0);
                    return true;
                }
                if (current instanceof Byte) {
                    target.getEntityData().set(rawAccessor, num.getAsByte());
                    return true;
                }
                if (current instanceof Integer) {
                    target.getEntityData().set(rawAccessor, num.getAsInt());
                    return true;
                }
                if (current instanceof Float) {
                    float f = num.getAsFloat();
                    if (Float.isFinite(f)) {
                        target.getEntityData().set(rawAccessor, f);
                        return true;
                    }
                    return false;
                }
                if (current instanceof Double) {
                    double d = num.getAsDouble();
                    if (Double.isFinite(d)) {
                        target.getEntityData().set(rawAccessor, d);
                        return true;
                    }
                    return false;
                }
                if (current instanceof Enum<?> e) {
                    Object[] constants = e.getDeclaringClass().getEnumConstants();
                    if (constants != null && constants.length > 0) {
                        int idx = Math.max(0, Math.min(constants.length - 1, num.getAsInt()));
                        target.getEntityData().set(rawAccessor, constants[idx]);
                        return true;
                    }
                }
            } else if (rawVal instanceof StringTag st && current instanceof String) {
                target.getEntityData().set(rawAccessor, st.getAsString());
                return true;
            }
        } catch (Throwable t) {
            logWarnOnce("set_synched:" + am.key(), t);
        }
        return false;
    }

    public static boolean tryReflectivelySuppressNbtField(LivingEntity target, String nbtKey) {
        if (target == null || nbtKey == null || nbtKey.isEmpty()) {
            return false;
        }
        String norm = normalizeFieldToken(nbtKey);
        if (isUnsafeReflectiveField(norm)) {
            return false;
        }
        for (Class<?> c = target.getClass(); c != null && c != Object.class
                && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                if (normalizeFieldToken(f.getName()).equals(norm)) {
                    try {
                        f.setAccessible(true);
                        Class<?> ft = f.getType();
                        if (ft == boolean.class) {
                            f.setBoolean(target, false);
                            return true;
                        } else if (ft == int.class) {
                            f.setInt(target, 0);
                            return true;
                        } else if (ft == float.class) {
                            f.setFloat(target, 0.0f);
                            return true;
                        } else if (ft == double.class) {
                            f.setDouble(target, 0.0d);
                            return true;
                        } else if (ft == long.class) {
                            f.setLong(target, 0L);
                            return true;
                        } else if (ft == byte.class) {
                            f.setByte(target, (byte) 0);
                            return true;
                        } else if (ft == short.class) {
                            f.setShort(target, (short) 0);
                            return true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return false;
    }

    public static boolean tryReflectivelyApplyNbtField(LivingEntity target, String nbtKey, Tag rawTag) {
        if (target == null || nbtKey == null || nbtKey.isEmpty() || rawTag == null) {
            return false;
        }
        String norm = normalizeFieldToken(nbtKey);
        if (isUnsafeReflectiveField(norm)) {
            return false;
        }
        for (Class<?> c = target.getClass(); c != null && c != Object.class
                && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                if (normalizeFieldToken(f.getName()).equals(norm)) {
                    try {
                        f.setAccessible(true);
                        Class<?> ft = f.getType();
                        if (rawTag instanceof NumericTag num) {
                            if (ft == boolean.class) {
                                f.setBoolean(target, num.getAsByte() != 0);
                                return true;
                            } else if (ft == int.class) {
                                f.setInt(target, num.getAsInt());
                                return true;
                            } else if (ft == float.class) {
                                f.setFloat(target, num.getAsFloat());
                                return true;
                            } else if (ft == double.class) {
                                f.setDouble(target, num.getAsDouble());
                                return true;
                            } else if (ft == long.class) {
                                f.setLong(target, num.getAsLong());
                                return true;
                            } else if (ft == byte.class) {
                                f.setByte(target, num.getAsByte());
                                return true;
                            } else if (ft == short.class) {
                                f.setShort(target, num.getAsShort());
                                return true;
                            }
                        } else if (rawTag instanceof StringTag st && ft == String.class) {
                            f.set(target, st.getAsString());
                            return true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return false;
    }

    private static String normalizeFieldToken(String s) {
        return s.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
    }

    private static boolean isUnsafeReflectiveField(String norm) {
        return norm.isEmpty() || norm.equals("id") || norm.equals("uuid")
                || norm.contains("health") || norm.equals("hp") || norm.contains("dead") || norm.contains("removed")
                || norm.equals("level") || norm.contains("pos") || norm.contains("tickcount")
                || norm.contains("heads") || norm.contains("segments") || norm.contains("playdead")
                || norm.contains("bowels") || norm.contains("inventory") || norm.contains("goal");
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
            if (u.contains("SHIELD") || u.contains("REGEN") || u.contains("HEAL")
                    || u.contains("BARRIER") || u.contains("ABSORB") || u.contains("REVIVE")) {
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
        if (target instanceof net.minecraft.world.entity.monster.warden.Warden) {
            return true;
        }
        return getMetadata(target.getClass()).hasTrueDamageMechanic;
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
        ResourceLocation entityId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (entityId == null || "minecraft".equals(entityId.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(entityId.getNamespace())) {
            return null;
        }
        String ns = entityId.getNamespace();
        String path = entityId.getPath().toLowerCase(Locale.ROOT);
        if (isWitherStorm(target)) {
            ResourceLocation flaming = ResourceLocation.fromNamespaceAndPath("witherstormmod", "flaming_wither_skull");
            if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(flaming)) {
                return flaming;
            }
        }
        for (String obs : DynamicModBehaviorSniffer.getObservedProjectilesFor(target)) {
            ResourceLocation obsRl = ResourceLocation.tryParse(obs);
            if (obsRl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(obsRl)
                    && !NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(obs)
                    && !RealModVfxSkillEngine.isExcludedMiscPath(obsRl.getPath().toLowerCase(Locale.ROOT))) {
                return obsRl;
            }
        }
        List<String> verifiedCandidates = VERIFIED_ENTITY_PROJECTILES.get(entityId.toString());
        if (verifiedCandidates == null && "iceandfire".equals(ns)
                && !path.contains("skull") && !path.contains("egg") && !path.contains("multipart") && !path.contains("arrow")) {
            if (path.contains("lightning") && path.contains("dragon")) {
                verifiedCandidates = List.of("iceandfire:lightning_dragon_charge");
            } else if ((path.contains("ice") || path.contains("frost")) && path.contains("dragon")) {
                verifiedCandidates = List.of("iceandfire:ice_dragon_charge");
            } else if (path.contains("fire") && path.contains("dragon")) {
                verifiedCandidates = List.of("iceandfire:fire_dragon_charge");
            } else if (path.contains("hydra")) {
                verifiedCandidates = List.of("iceandfire:hydra_breath");
            } else if (path.contains("sea_serpent")) {
                verifiedCandidates = List.of("iceandfire:sea_serpent_bubbles");
            }
        }
        if (verifiedCandidates != null) {
            for (String cand : verifiedCandidates) {
                ResourceLocation rl = ResourceLocation.tryParse(cand);
                if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                    return rl;
                }
            }
        }
        List<ResourceLocation> discovered = RealModVfxSkillEngine.discoverAttackEntitiesFor(target);
        return discovered.isEmpty() ? null : discovered.get(0);
    }

    public static String findMatchedSignatureEffect(LivingEntity target) {
        ResourceLocation entityId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (entityId == null || "minecraft".equals(entityId.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(entityId.getNamespace())) {
            return "";
        }
        String ns = entityId.getNamespace();
        String path = entityId.getPath().toLowerCase(Locale.ROOT);
        if (isWitherStorm(target) || ("witherstormmod".equals(ns) && (path.contains("symbiont") || path.contains("sickened")))) {
            ResourceLocation wsEff = ResourceLocation.fromNamespaceAndPath("witherstormmod", "wither_sickness");
            if (net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.containsKey(wsEff)) {
                return wsEff.toString();
            }
        }
        String verified = VERIFIED_SIGNATURE_EFFECTS.get(entityId.toString());
        if (verified != null) {
            ResourceLocation effRl = ResourceLocation.tryParse(verified);
            MobEffect eff = effRl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(effRl) : null;
            if (eff != null && eff.getCategory() == MobEffectCategory.HARMFUL) {
                return verified;
            }
        }
        for (String obsEff : DynamicModBehaviorSniffer.getObservedEffectsForType(entityId.toString())) {
            ResourceLocation effRl = ResourceLocation.tryParse(obsEff);
            MobEffect eff = effRl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(effRl) : null;
            if (eff != null && eff.getCategory() == MobEffectCategory.HARMFUL) {
                return obsEff;
            }
        }
        if ("cataclysm".equals(ns) || "legendary_monsters".equals(ns) || "iceandfire".equals(ns)
                || "witherstormmod".equals(ns) || "alexsmobs".equals(ns) || "celestisynth".equals(ns)) {
            return "";
        }
        if (path.length() >= 4) {
            for (Map.Entry<net.minecraft.resources.ResourceKey<MobEffect>, MobEffect> entry : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.entrySet()) {
                ResourceLocation effId = entry.getKey().location();
                MobEffect eff = entry.getValue();
                if (eff == null || eff.getCategory() != MobEffectCategory.HARMFUL || !ns.equals(effId.getNamespace())) {
                    continue;
                }
                String ep = effId.getPath().toLowerCase(Locale.ROOT);
                if (ep.contains(path)) {
                    return effId.toString();
                }
            }
        }
        return "";
    }

    private static void logWarnOnce(String key, Throwable t) {
        if (LOGGED_WARNINGS.add(key)) {
            AboveTheMemeMod.LOGGER.warn("[ModEntityDeepInspector] {}: {}", key, t.toString());
        }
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
        } catch (Throwable t) {
            logWarnOnce("ws_reflection_init", t);
        } finally {
            wsReflectionInit = true;
        }
    }

    @Nullable
    private static Method findPublicMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getMethod(name, params);
        } catch (Throwable t) {
            logWarnOnce("find_method:" + cls.getSimpleName() + "." + name, t);
            return null;
        }
    }

    @Nullable
    private static Field findDeclaredField(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            logWarnOnce("find_field:" + cls.getSimpleName() + "." + name, t);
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
                    // Minimum safe radius is 1 because BlockClusterSource calls random.nextInt(radius * 2)
                    wsEntityConsumptionRadius.setInt(entity, 1);
                }
                if (wsMakeConsumptionLocked != null) {
                    wsMakeConsumptionLocked.invoke(entity, true);
                }
                if (wsSetOtherHeadsDisabled != null && (entity.tickCount + entity.getId()) % 20 == 0) {
                    wsSetOtherHeadsDisabled.invoke(entity, true);
                }
            } catch (Throwable t) {
                logWarnOnce("ws_enforce_tractor", t);
            }
        }
        if (devourSevered) {
            try {
                if (wsMakeConsumptionLocked != null) {
                    wsMakeConsumptionLocked.invoke(entity, true);
                }
                if (wsClusterRadius != null) {
                    // Minimum safe radius is 1 because BlockClusterSource calls random.nextInt(radius * 2)
                    wsClusterRadius.setFloat(entity, 1.0f);
                }
                if (wsDestroyBlocksTick != null) {
                    wsDestroyBlocksTick.setInt(entity, 200);
                }
            } catch (Throwable t) {
                logWarnOnce("ws_enforce_devour", t);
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
            } catch (Throwable t) {
                logWarnOnce("ws_enforce_core", t);
            }
        }
        if ((cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_FLIGHT) || cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS))
                && wsShouldFollowUltimateTarget != null) {
            try {
                wsShouldFollowUltimateTarget.setBoolean(entity, false);
            } catch (Throwable t) {
                logWarnOnce("ws_enforce_flight", t);
            }
        }
    }

    @Nullable
    private static EntityType<?> getCachedBlockClusterType() {
        if (!HAS_WITHER_STORM) {
            return null;
        }
        if (!blockClusterTypeResolved) {
            cachedBlockClusterType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(WITHER_STORM_CLUSTER_ID).orElse(null);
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
        } catch (Throwable t) {
            logWarnOnce("ws_get_phase", t);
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
            // Wither Storm 4.2.1 exposes its source as getEntity(). Keep the older API optional.
            try {
                wsEvtGetWitherStorm = baseEvent.getMethod("getEntity");
            } catch (NoSuchMethodException legacyApi) {
                wsEvtGetWitherStorm = findPublicMethod(baseEvent, "getWitherStorm");
            }

            try {
                Class<? extends Event> consumeCls = (Class<? extends Event>) Class.forName(
                        "nonamecrackers2.witherstormmod.api.common.event.WitherStormConsumeEvent");
                wsConsumeSetAmount = findPublicMethod(consumeCls, "setConsumedAmount", int.class);
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (Class) consumeCls,
                        (Consumer<Event>) ModEntityDeepInspector::onWitherStormConsume);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Optional WitherStormConsumeEvent bridge skipped: {}", t.toString());
            }

            try {
                Class<? extends Event> evoSpeedCls = (Class<? extends Event>) Class.forName(
                        "nonamecrackers2.witherstormmod.api.common.event.WitherStormModifyEvolutionSpeedEvent");
                wsEvoSpeedSetMod = findPublicMethod(evoSpeedCls, "setEvolutionSpeedModifier", double.class);
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (Class) evoSpeedCls,
                        (Consumer<Event>) ModEntityDeepInspector::onWitherStormEvoSpeed);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Optional WitherStormModifyEvolutionSpeedEvent bridge skipped: {}", t.toString());
            }

            try {
                Class<? extends Event> flySpeedCls = (Class<? extends Event>) Class.forName(
                        "nonamecrackers2.witherstormmod.api.common.event.WitherStormModifyFlyingSpeedEvent");
                wsFlySpeedSetSpeed = findPublicMethod(flySpeedCls, "setSpeed", double.class);
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, (Class) flySpeedCls,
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
        } catch (Throwable t) {
            logWarnOnce("ws_event_get_storm", t);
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
                if ((event instanceof net.neoforged.bus.api.ICancellableEvent)) {
                    ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
                }
            } catch (Throwable t) {
                logWarnOnce("ws_consume_event", t);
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
            } catch (Throwable t) {
                logWarnOnce("ws_evo_speed_event", t);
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
            } catch (Throwable t) {
                logWarnOnce("ws_fly_speed_event", t);
            }
        }
    }
}

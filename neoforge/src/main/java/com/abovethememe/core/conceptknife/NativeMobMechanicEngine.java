package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Pufferfish;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.neoforged.neoforge.event.EventHooks;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Full-spectrum Native Mob Mechanics, Active Skill Casting [G]/[V], Real Biological Passives,
 * Parasite Evolution, Faction Affinity, and Unknown-Mod Sniffed Ability Execution.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class NativeMobMechanicEngine {

    public static final String BIO_FLIGHT = "bio:flight";
    public static final String BIO_WALL_CLIMB = "bio:wall_climb";
    public static final String BIO_ARROW_DODGE = "bio:arrow_dodge";
    public static final String BIO_AQUATIC = "bio:aquatic";
    public static final String BIO_IRON_LAUNCH = "bio:iron_launch";
    public static final String BIO_PARASITE_PREFIX = "bio:parasite_convert:";

    public static final String BIO_SPORE_EVOLUTION = "bio:spore_evolution";
    public static final String BIO_ARMOR_SHRED = "bio:armor_shred";
    public static final String BIO_BOOM_SPREAD = "bio:boom_spread";
    public static final String BIO_TITAN_UNSTOPPABLE = "bio:titan_unstoppable";
    public static final String BIO_THORNS = "bio:thorns";
    public static final String BIO_VENOM_SPINES = "bio:venom_spines";
    public static final String BIO_MAGIC_RESIST = "bio:magic_resist";
    public static final String BIO_SLIME_BOUNCE = "bio:slime_bounce";
    public static final String BIO_AXOLOTL_FEIGN = "bio:axolotl_feign";
    public static final String BIO_ALLAY_MAGNET = "bio:allay_magnet";
    public static final String BIO_WATER_WALK = "bio:water_walk";
    public static final String BIO_LAVA_WALK = "bio:lava_walk";
    public static final String BIO_KINDNESS_MEME = "bio:kindness_meme";
    public static final String BIO_MADUBIAO_MEME = "bio:madubiao_meme";
    public static final String BIO_BITTER_MELANCHOLY = "bio:bitter_melancholy";
    public static final String BIO_FLAT_2D = "bio:flat_2d_morphology";
    public static final String BIO_IMPOSTOR_MIMICRY = "bio:impostor_mimicry";
    public static final String BIO_COW_MILK = "bio:cow_milk";
    public static final String BIO_MOOSHROOM_STEW = "bio:mooshroom_stew";
    public static final String BIO_SHEEP_WOOL = "bio:sheep_wool";
    public static final String BIO_CHICKEN_EGG = "bio:chicken_egg";
    public static final String BIO_SHULKER_SHELL = "bio:shulker_shell";
    public static final String BIO_ENDERMAN_CARRY = "bio:enderman_carry";
    public static final String BIO_VILLAGER_TRADE = "bio:villager_trade";
    public static final String BIO_PIGLIN_BARTER = "bio:piglin_barter";
    public static final String BIO_SNOW_TRAIL = "bio:snow_trail";
    public static final String BIO_BEE_POLLINATE = "bio:bee_pollinate";
    public static final String BIO_SNIFFER_DIG = "bio:sniffer_dig";
    public static final String BIO_WITHER_STORM_TRACTOR = "bio:wither_storm_tractor";
    public static final String BIO_WITHER_STORM_DEVOUR = "bio:wither_storm_devour";
    public static final String BIO_WITHER_STORM_CORE = "bio:wither_storm_core";

    public static boolean isUnsafeWitherStormInternalEntity(@Nullable String entityId) {
        if (entityId == null || !entityId.startsWith("witherstormmod:")) {
            return false;
        }
        String p = entityId.substring("witherstormmod:".length());
        return "wither_storm".equals(p)
                || p.startsWith("wither_storm_")
                || "block_cluster".equals(p)
                || "command_block".equals(p)
                || "tentacle".equals(p)
                || "formidibomb".equals(p)
                || "super_tnt".equals(p);
    }
    public static final String BIO_UNDEAD_SUNBURN = "bio:undead_sunburn";
    public static final String BIO_WATER_SENSITIVE = "bio:water_sensitive";
    public static final String BIO_SLIME_SPLIT = "bio:slime_split";
    public static final String BIO_ZOMBIE_INFECT = "bio:zombie_infect";
    public static final String BIO_CAT_REPEL = "bio:cat_repel";
    public static final String TAG_VILLAGER_OFFERS = "villager_offers";
    public static final String TAG_VILLAGER_XP = "villager_xp";
    private static final String TAG_WS_CORE_SHIELD_CD = "abovethememe:ws_core_shield_cd";
    private static final UUID SLIME_SPLIT_HP_UUID = UUID.fromString("e4a19c22-55aa-4b10-9101-aa1122334455");

    public static final String TAG_ALLIED_OWNER = "abovethememe:allied_owner";
    public static final String TAG_ALLIED_EXPIRE = "abovethememe:allied_expire";
    private static final String TAG_FLIGHT_GRANTED = "abovethememe:flight_granted";
    public static final String TAG_SKILL_COOLDOWN = "abovethememe:native_skill_cd";
    private static final String TAG_WITCH_HEAL_CD = "abovethememe:witch_heal_cd";
    private static final String TAG_AXOLOTL_CD = "abovethememe:axolotl_cd";
    private static final String TAG_WOOL_CD = "abovethememe:wool_cd";
    private static final String TAG_MILK_CD = "abovethememe:milk_cd";
    private static final String TAG_SNIFFER_TICKS = "abovethememe:sniffer_dig_ticks";
    private static final String TAG_SNIFFER_CD = "abovethememe:sniffer_cd";
    private static final String TAG_PHASE_CD = "abovethememe:block_phase_cd";

    private static final ThreadLocal<Boolean> IN_NATIVE_PROXY = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> IN_BOOM_SPREAD = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<RangedProxyShots> CAPTURED_PROJECTILES = new ThreadLocal<>();
    private static volatile boolean ANY_SUMMON_SEVERED = false;

    private static final Map<UUID, CachedMerchantState> PORTABLE_MERCHANTS = new HashMap<>();
    private static final Map<UUID, ActiveTractorBeam> ACTIVE_TRACTOR_BEAMS = new ConcurrentHashMap<>();
    private static final Map<UUID, ThrownBlockCluster> ACTIVE_BLOCK_CLUSTERS = new ConcurrentHashMap<>();

    private static final class CachedMerchantState {
        PortableConceptMerchant merchant;
        int lastOffersHash;
    }

    private static final class ActiveTractorBeam {
        final ResourceKey<Level> dimension;
        int remainingTicks;

        ActiveTractorBeam(ResourceKey<Level> dimension, int remainingTicks) {
            this.dimension = dimension;
            this.remainingTicks = remainingTicks;
        }
    }

    private static final class ThrownBlockCluster {
        final ResourceKey<Level> dimension;
        final UUID clusterUuid;
        final UUID casterUuid;
        Vec3 lastPos;
        int remainingTicks;

        ThrownBlockCluster(ResourceKey<Level> dimension, UUID clusterUuid, UUID casterUuid, Vec3 lastPos, int remainingTicks) {
            this.dimension = dimension;
            this.clusterUuid = clusterUuid;
            this.casterUuid = casterUuid;
            this.lastPos = lastPos;
            this.remainingTicks = remainingTicks;
        }
    }

    public static void invalidatePortableMerchantCache(@Nullable UUID ownerUuid) {
        if (ownerUuid != null) {
            PORTABLE_MERCHANTS.remove(ownerUuid);
        }
    }

    private static final Map<String, String> CORROSION_EFFECT_BY_NS = Map.of(
            "srpsystem", "srpsystem:nude",
            "spore", "spore:corrosion",
            "sculkhorde", "sculkhorde:corroding",
            "legendary_monsters", "legendary_monsters:broken_armor"
    );

    private NativeMobMechanicEngine() {
    }

    public static String detectNativeActiveSkill(LivingEntity target) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String typeStr = id != null ? id.toString() : "minecraft:zombie";
        String ns = id != null ? id.getNamespace() : "minecraft";
        String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";
        String name = target.getDisplayName().getString();

        if (ModEntityDeepInspector.isWitherStorm(target)) {
            return "wither_storm_flaming_skull|witherstormmod:flaming_wither_skull|凋灵风暴·烈焰凋灵之首齐射";
        }
        if ("iceandfire".equals(ns) && path.endsWith("_dragon")) {
            return "dragon_breath|" + typeStr + "|" + name + " · 真实龙息";
        }
        if (RealModVfxSkillEngine.hasSignatureModVfx(id)) {
            return "mod_vfx|" + typeStr + "|" + name + " · 真实本源大招";
        }
        if (target instanceof Warden) {
            return "warden_sonic|" + typeStr + "|监守者穿墙音爆";
        }
        if ("iceandfire".equals(ns) && ("gorgon".equals(path) || "medusa".equals(path))) {
            return "gorgon_petrify|" + typeStr + "|" + name + " 石化凝视射线";
        }
        if (RealModVfxSkillEngine.hasAutoModVfx(target)) {
            return "mod_vfx|" + typeStr + "|" + name + " · 真实本源大招";
        }
        if (target instanceof EnderDragon) {
            return "dragon_breath|" + typeStr + "|" + name + " 真龙吐息";
        }
        if (target instanceof WitherBoss) {
            return "wither_skull|" + typeStr + "|" + name + " 凋灵之首";
        }
        if (target instanceof Guardian || target instanceof ElderGuardian) {
            return "guardian_laser|" + typeStr + "|" + name + " 棱镜聚能射线";
        }
        if (target instanceof Vex || target instanceof Phantom) {
            return "vex_phase|" + typeStr + "|" + name + " 幽灵相位穿墙";
        }
        if (target instanceof Witch) {
            return "witch_rain|" + typeStr + "|女巫投掷药水";
        }
        if (target instanceof Ravager) {
            return "ravager_roar|" + typeStr + "|劫掠兽震地咆哮";
        }
        if (target instanceof Goat) {
            return "ram_charge|" + typeStr + "|" + name + " 暴力冲撞突袭";
        }
        if (target instanceof Evoker) {
            return "evoker_fangs|" + typeStr + "|" + name + " 唤魔尖牙阵";
        }
        if (target instanceof Shulker) {
            return "shulker_bullet|" + typeStr + "|" + name + " 追踪浮空弹";
        }
        if (target instanceof Creeper) {
            return "creeper_blast|" + typeStr + "|" + name + " 自爆冲击波";
        }
        if (target instanceof EnderMan) {
            return "enderman_tp|" + typeStr + "|" + name + " 末影瞬移";
        }
        if (target instanceof Ghast) {
            return "ghast_fireball|" + typeStr + "|" + name + " 恶魂高爆火球";
        }
        if (target instanceof Blaze) {
            return "blaze_fireball|" + typeStr + "|" + name + " 烈焰火球齐射";
        }
        if (target instanceof RangedAttackMob) {
            return "ranged|" + typeStr + "|" + name + " 原生弹幕";
        }
        if (!"minecraft".equals(ns) && !AboveTheMemeMod.MOD_ID.equals(ns)) {
            List<String> observed = DynamicModBehaviorSniffer.getObservedProjectilesFor(target);
            for (String projectileId : observed) {
                if (!KnifeCombatMemory.severed(target, KnifeCombatMemory.VOLLEY, projectileId)) {
                    return "mod_proj|" + projectileId + "|" + name + " 实测弹幕";
                }
            }
            ResourceLocation modProj = ModEntityDeepInspector.findBestEntityProjectile(target);
            if (modProj != null && !KnifeCombatMemory.severed(target, KnifeCombatMemory.VOLLEY, modProj.toString())) {
                return "mod_proj|" + modProj + "|" + name + " 原生弹幕";
            }
        }
        return "";
    }

    public static String detectSecondaryActiveSkill(LivingEntity target) {
        if (ModEntityDeepInspector.isWitherStorm(target)) {
            return "wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束";
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (id != null && "iceandfire".equals(id.getNamespace())
                && id.getPath().toLowerCase(Locale.ROOT).endsWith("_dragon")) {
            return "dragon_charge|" + id + "|" + target.getDisplayName().getString() + " · 龙弹齐射";
        }
        return NativeRangedAttack.secondary(target, id);
    }

    public static boolean hasWordToken(@Nullable String raw, String token) {
        if (raw == null || raw.isEmpty() || token == null || token.isEmpty()) {
            return false;
        }
        String t = token.toLowerCase(Locale.ROOT);
        for (String part : raw.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (t.equals(part)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isEvolvingParasiteArchetype(String path) {
        return path.contains("evolv") || path.contains("hyper") || path.contains("calamity")
                || path.contains("assimilated") || path.contains("beckon") || path.contains("adapted");
    }

    private static boolean isExplosiveParasiteArchetype(String path) {
        return path.contains("explosive") || path.contains("volatile") || path.contains("bomber")
                || path.contains("bloater") || path.contains("burst");
    }

    public static List<String> detectBioPassives(LivingEntity target) {
        List<String> out = new ArrayList<>();
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String typeStr = id != null ? id.toString() : "minecraft:zombie";
        String ns = id != null ? id.getNamespace() : "minecraft";
        String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";

        boolean isFlier = target instanceof FlyingMob
                || target instanceof net.minecraft.world.entity.animal.FlyingAnimal
                || target.getAttributes().hasAttribute(Attributes.FLYING_SPEED)
                || target instanceof EnderDragon
                || target instanceof WitherBoss
                || target instanceof Blaze
                || target instanceof Phantom
                || target instanceof Vex
                || target instanceof Bee
                || target instanceof Allay
                || target instanceof net.minecraft.world.entity.ambient.Bat
                || ("iceandfire".equals(ns) && path.endsWith("_dragon"))
                || (target.isNoGravity() && !(target instanceof net.minecraft.world.entity.decoration.ArmorStand) && !(target instanceof Shulker))
                || (target instanceof Mob flierMob && flierMob.getMoveControl() instanceof net.minecraft.world.entity.ai.control.FlyingMoveControl);
        if (isFlier) {
            out.add(BIO_FLIGHT);
        }
        if (target instanceof Spider
                || (target instanceof Mob climbMob && (climbMob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.WallClimberNavigation || climbMob.onClimbable()))) {
            out.add(BIO_WALL_CLIMB);
        }
        if (target instanceof EnderMan) {
            out.add(BIO_ARROW_DODGE);
        }
        if ((!target.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD) || target instanceof Drowned)
                && (target instanceof WaterAnimal || target instanceof Axolotl || target instanceof Guardian
                || target instanceof net.minecraft.world.entity.animal.Turtle
                || target instanceof net.minecraft.world.entity.animal.Dolphin
                || target instanceof Frog || target.canBreatheUnderwater())) {
            out.add(BIO_AQUATIC);
        }
        if (ModMechanicInspector.isParasiteOrFungalOrSculk(target)) {
            out.add(BIO_PARASITE_PREFIX + typeStr);
            if (isEvolvingParasiteArchetype(path)) {
                out.add(BIO_SPORE_EVOLUTION);
            }
            out.add(BIO_ARMOR_SHRED);
            if (isExplosiveParasiteArchetype(path)) {
                out.add(BIO_BOOM_SPREAD);
            }
        }
        boolean modded = id != null && !"minecraft".equals(ns);
        if (modded && (hasWordToken(ns, "titan") || hasWordToken(path, "titan")
                || hasWordToken(path, "colossus") || hasWordToken(path, "monstrosity")
                || hasWordToken(path, "golem") || hasWordToken(path, "behemoth")
                || hasWordToken(path, "juggernaut"))) {
            out.add(BIO_TITAN_UNSTOPPABLE);
        }
        if (target instanceof IronGolem) {
            out.add(BIO_IRON_LAUNCH);
        }
        if (target instanceof Guardian || target instanceof ElderGuardian) {
            out.add(BIO_THORNS);
        }
        if (target instanceof Pufferfish) {
            out.add(BIO_VENOM_SPINES);
        }
        if (target instanceof Witch) {
            out.add(BIO_MAGIC_RESIST);
        }
        if (target instanceof Axolotl) {
            out.add(BIO_AXOLOTL_FEIGN);
        }
        if (target instanceof Allay) {
            out.add(BIO_ALLAY_MAGNET);
        }
        if (target instanceof Cow || target instanceof Goat) {
            out.add(BIO_COW_MILK);
        }
        if (target instanceof MushroomCow) {
            out.add(BIO_MOOSHROOM_STEW);
        }
        if (target instanceof Sheep
                || (target instanceof net.neoforged.neoforge.common.IShearable && !(target instanceof MushroomCow) && !(target instanceof SnowGolem))) {
            out.add(BIO_SHEEP_WOOL);
        }
        if (target instanceof Chicken) {
            out.add(BIO_CHICKEN_EGG);
        }
        if (target instanceof Shulker) {
            out.add(BIO_SHULKER_SHELL);
        }
        if (target instanceof EnderMan) {
            out.add(BIO_ENDERMAN_CARRY);
        }
        if (target instanceof AbstractVillager || target instanceof net.minecraft.world.item.trading.Merchant) {
            out.add(BIO_VILLAGER_TRADE);
        }
        if (target instanceof net.minecraft.world.entity.monster.piglin.Piglin) {
            out.add(BIO_PIGLIN_BARTER);
        }
        if (target instanceof SnowGolem) {
            out.add(BIO_SNOW_TRAIL);
        }
        if (target instanceof Bee) {
            out.add(BIO_BEE_POLLINATE);
        }
        if (target instanceof Sniffer) {
            out.add(BIO_SNIFFER_DIG);
        }
        if ((target instanceof Zombie && !(target instanceof Husk) && !(target instanceof ZombifiedPiglin))
                || (target instanceof AbstractSkeleton && !(target instanceof WitherSkeleton))
                || target instanceof Phantom) {
            out.add(BIO_UNDEAD_SUNBURN);
        }
        if (target.isSensitiveToWater()) {
            out.add(BIO_WATER_SENSITIVE);
        }
        if (target instanceof Slime || target instanceof MagmaCube) {
            out.add(BIO_SLIME_BOUNCE);
            out.add(BIO_SLIME_SPLIT);
        }
        if (target instanceof Zombie && !(target instanceof ZombifiedPiglin)) {
            out.add(BIO_ZOMBIE_INFECT);
        }
        if (target instanceof Cat || target instanceof Ocelot) {
            out.add(BIO_CAT_REPEL);
        }
        if (ModEntityDeepInspector.isWitherStorm(target)) {
            out.add(BIO_WITHER_STORM_TRACTOR);
            out.add(BIO_WITHER_STORM_DEVOUR);
            out.add(BIO_WITHER_STORM_CORE);
            if (!out.contains(BIO_FLIGHT)) {
                out.add(BIO_FLIGHT);
            }
        }
        return out;
    }

    public static String detectFactionKey(LivingEntity target) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = id != null ? id.getNamespace() : "minecraft";
        if (!"minecraft".equals(ns) && !AboveTheMemeMod.MOD_ID.equals(ns)) {
            return "faction:" + ns;
        }
        if (target instanceof AbstractIllager || target instanceof Ravager || target instanceof Witch) {
            return "faction:illager";
        }
        if (target instanceof AbstractPiglin) {
            return "faction:piglin";
        }
        if (target.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)) {
            return "faction:undead";
        }
        return "";
    }

    public static String describeFactionTitle(String factionKey) {
        String raw = factionKey.startsWith("faction:") ? factionKey.substring(8) : factionKey;
        String label = switch (raw) {
            case "illager" -> "灾厄村民军团";
            case "piglin" -> "猪灵部落阵营";
            case "undead" -> "亡灵大军阵营";
            default -> raw + " 模组阵营";
        };
        return "[阵营概念] 同化归属：" + label;
    }

    public static String describeBioPassiveTitle(String passiveSpec) {
        if (MiningException.IMMUNE.equals(passiveSpec)) return "[已嫁接] 普通采掘豁免";
        if (ArrowRules.INNATE.equals(passiveSpec)) return "[已嫁接] 空弦造箭";
        if (PlayerUniversalTraitHandler.BIO_OPAQUE.equals(passiveSpec)) return "[已嫁接] 不透明 · 持续显形";
        if (BIO_FLIGHT.equals(passiveSpec)) return "[真实生理] 生存自由飞行 (Flight)";
        if (BIO_WALL_CLIMB.equals(passiveSpec)) return "[真实生理] 蛛网岩壁攀爬 (Wall Climb)";
        if (BIO_ARROW_DODGE.equals(passiveSpec)) return "[真实生理] 末影弹幕闪烁免疫 (Arrow Dodge)";
        if (BIO_AQUATIC.equals(passiveSpec)) return "[真实生理] 水下呼吸与海豚疾游 (Aquatic)";
        if (BIO_IRON_LAUNCH.equals(passiveSpec)) return "[真实生理] 巨兽击飞重拳 (Launch)";
        if (BIO_SPORE_EVOLUTION.equals(passiveSpec)) return "[寄群成长] 击杀吞噬进化体系 (Evolution)";
        if (BIO_ARMOR_SHRED.equals(passiveSpec)) return "[寄群机制] 攻击腐蚀拆甲 (Armor Shred)";
        if (BIO_BOOM_SPREAD.equals(passiveSpec)) return "[寄群机制] 击杀孢子殉爆连锁 (Boom Spread)";
        if (BIO_TITAN_UNSTOPPABLE.equals(passiveSpec)) return "[泰坦权能] 绝对霸体 · 巨刃触及与顺劈";
        if (BIO_THORNS.equals(passiveSpec)) return "[真实生理] 守卫者棱镜反伤荆棘 (Thorns)";
        if (BIO_VENOM_SPINES.equals(passiveSpec)) return "[真实生理] 剧毒反刺护体 (Venom Spines)";
        if (BIO_MAGIC_RESIST.equals(passiveSpec)) return "[真实生理] 女巫 85% 魔法抗性与自愈";
        if (BIO_SLIME_BOUNCE.equals(passiveSpec)) return "[真实生理] 史莱姆弹跳体与免摔伤";
        if (BIO_AXOLOTL_FEIGN.equals(passiveSpec)) return "[真实生理] 美西螈濒死隐身装死再生";
        if (BIO_ALLAY_MAGNET.equals(passiveSpec)) return "[真实生理] 悦灵 12 格万物磁吸";
        if (BIO_WATER_WALK.equals(passiveSpec)) return "[流体机制] 水面凌波微步 (Water Walk)";
        if (BIO_LAVA_WALK.equals(passiveSpec)) return "[流体机制] 岩浆踏行与抗火 (Lava Walk)";
        if (BIO_KINDNESS_MEME.equals(passiveSpec)) return "[模因污染·MEME-001] 善良模因感染 (Kindness Meme)";
        if (BIO_MADUBIAO_MEME.equals(passiveSpec)) return "[模因融合·MEME-003] 马騳骉化马印记 (Madubiao)";
        if (BIO_BITTER_MELANCHOLY.equals(passiveSpec)) return "[模因侵蚀·MEME-004] 苦闷马铃薯抑郁侵蚀 (Bitter Melancholy)";
        if (BIO_FLAT_2D.equals(passiveSpec)) return "[物理降维·MEME-006] 二维纸片态 (Flat 2D)";
        if (BIO_IMPOSTOR_MIMICRY.equals(passiveSpec)) return "[认知同化·MEME-007] 伪人身份错位 (Impostor Mimicry)";
        if (BIO_COW_MILK.equals(passiveSpec)) return "[真实生态] 奶牛产奶体制 (Milkable)";
        if (BIO_MOOSHROOM_STEW.equals(passiveSpec)) return "[真实生态] 哞菇蘑菇煲体制 (Mooshroom Stew)";
        if (BIO_SHEEP_WOOL.equals(passiveSpec)) return "[真实生态] 绵羊产毛体制 (Shearable)";
        if (BIO_CHICKEN_EGG.equals(passiveSpec)) return "[真实生态] 羽翼滑翔与产蛋 (Feather Glide & Egg)";
        if (BIO_SHULKER_SHELL.equals(passiveSpec)) return "[真实生理] 潜影贝闭壳护甲 (Shulker Shell)";
        if (BIO_ENDERMAN_CARRY.equals(passiveSpec)) return "[真实生理] 末影徒手搬运方块 (Block Carry)";
        if (BIO_VILLAGER_TRADE.equals(passiveSpec)) return "[真实生态] 随身村民交易 (Villager Trade)";
        if (BIO_PIGLIN_BARTER.equals(passiveSpec)) return "[真实生态] 猪灵黄金以物易物 (Piglin Barter)";
        if (BIO_SNOW_TRAIL.equals(passiveSpec)) return "[真实生理] 雪傀儡踏雪成霜 (Snow Trail)";
        if (BIO_BEE_POLLINATE.equals(passiveSpec)) return "[真实生态] 蜜蜂花粉催熟农田 (Pollinate)";
        if (BIO_SNIFFER_DIG.equals(passiveSpec)) return "[真实生态] 嗅探兽潜行刨土寻宝 (Sniffer Dig)";
        if (BIO_WITHER_STORM_TRACTOR.equals(passiveSpec)) return "[凋灵风暴] 牵引光束与引力捕食 (Tractor Beam)";
        if (BIO_WITHER_STORM_DEVOUR.equals(passiveSpec)) return "[凋灵风暴] 地形吞噬与方块簇轰炸 (Terrain Devour)";
        if (BIO_WITHER_STORM_CORE.equals(passiveSpec)) return "[凋灵风暴] 命令方块核心威压 (Command Block Core)";
        if (BIO_UNDEAD_SUNBURN.equals(passiveSpec)) return "[真实生理] 亡灵阳光自燃 (Sunburn)";
        if (BIO_WATER_SENSITIVE.equals(passiveSpec)) return "[真实生理] 恐水遇雨灼伤 (Water Allergy)";
        if (BIO_SLIME_SPLIT.equals(passiveSpec)) return "[真实生理] 史莱姆死亡分裂 (Slime Split)";
        if (BIO_ZOMBIE_INFECT.equals(passiveSpec)) return "[真实生态] 僵尸咬伤感染转化 (Zombie Infect)";
        if (BIO_CAT_REPEL.equals(passiveSpec)) return "[真实生态] 猫科震慑驱离 (Cat Repel)";
        if ("bio:hatred_magnet".equals(passiveSpec)) return "[仇恨法则 #11] 群怪嘲讽磁铁 (Hatred Magnet)";
        if ("bio:silent_footsteps".equals(passiveSpec)) return "[声音法则 #13] 幽匿无声潜行 (Silent Steps)";
        if ("bio:transparent_body".equals(passiveSpec)) return "[光学法则 #4] 透明隐匿躯体 (Transparent Body)";
        if ("bio:explosive_body".equals(passiveSpec)) return "[爆破法则 #5] 受击爆破体质 (Explosive Body)";
        if (EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE.equals(passiveSpec)) return "[概念夺取·攻击力增幅] 攻击概念增幅 (+80%伤害)";
        if (EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS.equals(passiveSpec)) return "[概念夺取·防御护壁] 概念防御护壁 (减伤60%)";
        if (EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME.equals(passiveSpec)) return "[概念夺取·无敌帧延长] 相位无敌帧延长 (+15tick)";
        if ("bio:climate_nether".equals(passiveSpec)) return "[气候法则 #9] 移动下界炽热场 (Nether Aura)";
        if ("bio:climate_cold".equals(passiveSpec)) return "[气候法则 #9] 移动极寒冻雪场 (Cold Aura)";
        if ("rule:keep_inventory".equals(passiveSpec)) return "[死亡法则 #15] 个人死亡不掉落 (Keep Inventory)";
        if ("rule:force_drop".equals(passiveSpec)) return "[死亡法则 #15] 死亡全爆出锁定 (Force Drop)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_UNBREAKABLE.equals(passiveSpec)) return "[物品权能] 不灭肉身 (Unbreakable)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FRAGILE.equals(passiveSpec)) return "[物品权能] 脆裂诅咒 (Fragile)";
        if (PlayerUniversalTraitHandler.BIO_ALWAYS_EAT.equals(passiveSpec)) return "[物品权能] 无限食欲 (Always Eat)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FOIL.equals(passiveSpec)) return "[物品权能] 附魔辉光身躯 (Enchant Glint)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FIRE_RESISTANT.equals(passiveSpec)) return "[物品权能] 防火耐岩浆体质 (Fireproof)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_STACK_MAGNET.equals(passiveSpec)) return "[物品权能] 高堆叠吸物磁场 (Stack Magnet)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_STACK_HEAVY.equals(passiveSpec)) return "[物品权能] 独一排斥重击体 (Heavy Repel)";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FUEL.equals(passiveSpec)) return "[物品权能] 熔炉燃魂体 (Soul Fuel)";
        if (PlayerUniversalTraitHandler.BIO_PEARL_RECOIL.equals(passiveSpec)) return "[物品权能] 末影空间反伤 (Pearl Recoil)";
        if (PlayerUniversalTraitHandler.BIO_GRAVITY_SLAM.equals(passiveSpec)) return "[物品权能] 重力震击 (Gravity Slam)";
        if (PlayerUniversalTraitHandler.BIO_RULE_NO_MOB_SPAWN.equals(passiveSpec)) return "[世界法则] 驱魔静谧领域 (No Mob Spawn)";
        if (PlayerUniversalTraitHandler.BIO_RULE_NO_INSOMNIA.equals(passiveSpec)) return "[世界法则] 永醒失眠免疫 (No Insomnia)";
        if (PlayerUniversalTraitHandler.BIO_RULE_FAST_GROWTH.equals(passiveSpec)) return "[世界法则] 万物加速成长 (Fast Growth)";
        if (PlayerUniversalTraitHandler.BIO_RULE_BONUS_DROPS.equals(passiveSpec)) return "[世界法则] 战利品倍增 (Bonus Loot)";
        if (PlayerUniversalTraitHandler.BIO_RULE_ANTI_GRIEF_AURA.equals(passiveSpec)) return "[世界法则] 防破坏领域 (Anti-Grief Aura)";
        if (PlayerUniversalTraitHandler.BIO_RULE_TILE_FORTUNE.equals(passiveSpec)) return "[世界法则] 时运挖掘法则 (Tile Fortune)";
        if (PlayerUniversalTraitHandler.BIO_RULE_NATURAL_REGEN.equals(passiveSpec)) return "[世界法则] 法则自然愈合 (Natural Regen)";
        if (PlayerUniversalTraitHandler.BIO_RULE_SOLAR_RADIANCE.equals(passiveSpec)) return "[世界法则] 白昼烈阳辉光 (Solar Radiance)";
        if (PlayerUniversalTraitHandler.BIO_RULE_LUNAR_SHADOW.equals(passiveSpec)) return "[世界法则] 永夜暗影潜行 (Lunar Shadow)";
        if (PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_IMMUNE.equals(passiveSpec)) return "[传染免疫] 万疫不侵之躯 (Contagion Immune)";
        if (passiveSpec != null && passiveSpec.startsWith(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX)) {
            return "[传染免疫] " + describeContagionRuleName(
                    passiveSpec.substring(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX.length()));
        }
        if (passiveSpec != null && passiveSpec.startsWith(BIO_PARASITE_PREFIX)) {
            return "[真实生态] 寄群/真菌击杀同化召唤 (" + passiveSpec.substring(BIO_PARASITE_PREFIX.length()) + ")";
        }
        return "[真实生理] " + passiveSpec;
    }

    public static String describeBioPassiveDetail(String passiveSpec) {
        if (ArrowRules.INNATE.equals(passiveSpec)) return "弓在没有备用箭时生成普通箭，优先使用实物箭。";
        if (MiningException.IMMUNE.equals(passiveSpec)) return "免疫镐、锹的直接挖击。方块化时无法被普通挖掘。";
        if (PlayerUniversalTraitHandler.BIO_OPAQUE.equals(passiveSpec)) return "持续清除隐身效果，切下可恢复隐身。";
        if (BIO_FLIGHT.equals(passiveSpec)) return "生存模式直接解锁真正自由飞行（双击空格起飞）";
        if (BIO_WALL_CLIMB.equals(passiveSpec)) return "面向任意墙体自动向上攀爬，免疫攀爬摔落";
        if (BIO_ARROW_DODGE.equals(passiveSpec)) return "免疫弹射物伤害并自动瞬移闪避";
        if (BIO_AQUATIC.equals(passiveSpec)) return "永久水下无限氧气与高速游泳";
        if (BIO_IRON_LAUNCH.equals(passiveSpec)) return "近战命中强行将敌人高高挑飞";
        if (BIO_SPORE_EVOLUTION.equals(passiveSpec)) return "击杀攒进化点，分三阶永久暴涨血量/攻伤/护甲/移速/攻距";
        if (BIO_ARMOR_SHRED.equals(passiveSpec)) return "攻击叠层削甲并挂 Mod 腐蚀/破甲状态";
        if (BIO_BOOM_SPREAD.equals(passiveSpec)) return "击杀敌人原地爆开毒孢子云，连锁传染附近敌怪";
        if (BIO_TITAN_UNSTOPPABLE.equals(passiveSpec)) return "免击退/清控场 debuff + 攻击距离+2格 + 顺劈横扫";
        if (BIO_THORNS.equals(passiveSpec)) return "受击反伤 35% 伤害给近战攻击者";
        if (BIO_VENOM_SPINES.equals(passiveSpec)) return "受击自动给近战敌人挂剧毒 I 并造成 1.5 点反刺伤害";
        if (BIO_MAGIC_RESIST.equals(passiveSpec)) return "85% 魔法与药水伤害减免，低血量触发瞬回再生";
        if (BIO_SLIME_BOUNCE.equals(passiveSpec)) return "完全免疫摔落伤害，落地自动回弹（潜行停弹）";
        if (BIO_AXOLOTL_FEIGN.equals(passiveSpec)) return "血量低于 35% 自动获得生命恢复 I 并重置周围仇恨";
        if (BIO_ALLAY_MAGNET.equals(passiveSpec)) return "自动吸附周围 12 格内手持同款物品（空手则吸附所有掉落物）";
        if (BIO_WATER_WALK.equals(passiveSpec)) return "贴用或持握即可在水面上直接行走奔跑（潜行下潜）";
        if (BIO_LAVA_WALK.equals(passiveSpec)) return "可在岩浆表面自由行走并获得抗火保护";
        if (BIO_KINDNESS_MEME.equals(passiveSpec)) return "攻击转为 0 伤害善良感化并强制传播模因；切下即解除感染，可贴给他人或武器";
        if (BIO_MADUBIAO_MEME.equals(passiveSpec)) return "攻击概率植入皮肉马形徽章或加速 +15% 化马异化（旁观可见）";
        if (BIO_BITTER_MELANCHOLY.equals(passiveSpec)) return "攻击概率传递苦闷抑郁侵蚀或加速 +15% 抑郁异化（100% 后默认仍可用作者之笔改回）";
        if (BIO_FLAT_2D.equals(passiveSpec)) return "贴用即可将目标强行降维为二维纸片态（可贴壁爬行，再用概念刀可切回三维）";
        if (BIO_IMPOSTOR_MIMICRY.equals(passiveSpec)) return "剥离未满 100% 的伪人认知同化并固化成样本；贴用会令目标染上伪人同化阶段";
        if (BIO_COW_MILK.equals(passiveSpec)) return "拿空桶（潜行右键自己或他人右键你）真实挤出一桶牛奶！";
        if (BIO_MOOSHROOM_STEW.equals(passiveSpec)) return "拿木碗（潜行右键自己或他人右键你）真实盛出一碗蘑菇煲！";
        if (BIO_SHEEP_WOOL.equals(passiveSpec)) return "拿剪刀（潜行右键自己或他人右键你）真实剪下 1~3 块对应颜色羊毛（30秒自动长齐）";
        if (BIO_CHICKEN_EGG.equals(passiveSpec)) return "真实羽毛滑翔免摔伤 + 定时下蛋 + 按 [G] 随时产蛋/丢蛋";
        if (BIO_SHULKER_SHELL.equals(passiveSpec)) return "潜行时闭壳防御：减免 80% 伤害并 100% 反弹箭矢与弹射物！";
        if (BIO_ENDERMAN_CARRY.equals(passiveSpec)) return "按 [G] 徒手精准搬起前方整块方块，再按 [G] 原样放下！";
        if (BIO_VILLAGER_TRADE.equals(passiveSpec)) return "保留切取村民的真实交易列表，按 [G] 或他人空手右键随时开启交易";
        if (BIO_PIGLIN_BARTER.equals(passiveSpec)) return "拿金锭（潜行右键自己或他人右键）真实触发原版猪灵以物易物掉落！";
        if (BIO_SNOW_TRAIL.equals(passiveSpec)) return "行走在地面自动铺出真实雪层（潜行停止）";
        if (BIO_BEE_POLLINATE.equals(passiveSpec)) return "走过农作物与树苗自动播撒花粉并真实骨粉催熟生长！";
        if (BIO_SNIFFER_DIG.equals(passiveSpec)) return "在草方块/泥土/苔藓上潜行 1.5 秒，真实刨出火把花种子与瓶子草荚果！";
        if (BIO_WITHER_STORM_TRACTOR.equals(passiveSpec)) return "切下瘫痪风暴牵引光束与吸怪；贴用解锁按 [G] 释放真实牵引光束拉扯前方实体！";
        if (BIO_WITHER_STORM_DEVOUR.equals(passiveSpec)) return "切下锁定风暴吞噬进化并停止撕裂地形；贴用解锁按 [G] 掀起方块簇轰砸敌人！";
        if (BIO_WITHER_STORM_CORE.equals(passiveSpec)) return "切下击碎命令方块保护并解除无敌阶段；贴用免疫凋零与凋零腐败，重创时获得抗性提升 I 与 4 点伤害吸收！";
        if (BIO_UNDEAD_SUNBURN.equals(passiveSpec)) return "切下后亡灵白天不再自燃！贴给任意生物或玩家，见光即燃（戴头盔/遮阴/入水可防）！";
        if (BIO_WATER_SENSITIVE.equals(passiveSpec)) return "切下后末影人/烈焰人/雪傀儡可安全下水淋雨！贴给任意生物或玩家则遇水淋雨持续掉血！";
        if (BIO_SLIME_SPLIT.equals(passiveSpec)) return "切下后大史莱姆死亡不再分裂！贴给普通生物或玩家在死亡时分裂出 2 只友方史莱姆！";
        if (BIO_ZOMBIE_INFECT.equals(passiveSpec)) return "切下后该僵尸不再把村民咬成僵尸村民！贴给自身或生物击杀村民可转化为友方僵尸村民！";
        if (BIO_CAT_REPEL.equals(passiveSpec)) return "切下后苦力怕/幻翼不再惧怕这只猫！贴给自身、村民或任意生物，10 格内苦力怕与幻翼闻风而逃！";
        if ("bio:hatred_magnet".equals(passiveSpec)) return "贴给任意生物后，24 格内所有怪物强制锁定并集火围攻它，引发群怪/BOSS大混战！";
        if ("bio:silent_footsteps".equals(passiveSpec)) return "彻底消除脚步声与幽匿传感器/监守者震动触发，可在监守者脸前无声狂奔！";
        if ("bio:transparent_body".equals(passiveSpec)) return "永久隐身透明化躯体";
        if ("bio:explosive_body".equals(passiveSpec)) return "非玩家生物受击时触发爆炸冲锋！";
        if ("bio:climate_nether".equals(passiveSpec)) return "随身辐射下界高温，路过水源瞬间蒸发！";
        if ("bio:climate_cold".equals(passiveSpec)) return "随身辐射极寒暴雪，路过水源结冰并降雪！";
        if ("rule:keep_inventory".equals(passiveSpec)) return "个人专属死亡不掉落（哪怕世界关闭 keepInventory 也能死亡保留全包物品与经验）！";
        if ("rule:force_drop".equals(passiveSpec)) return "击杀目标时强行爆出全部穿戴护甲与手持神装（100%必爆）！";
        if (PlayerUniversalTraitHandler.BIO_ITEM_UNBREAKABLE.equals(passiveSpec)) return "穿戴护甲与手持工具缓慢自修，获得额外韧性与抗击退";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FRAGILE.equals(passiveSpec)) return "躯体脆化：受击伤害放大且手持武器损耗加快";
        if (PlayerUniversalTraitHandler.BIO_ALWAYS_EAT.equals(passiveSpec)) return "饱食度满时仍可进食普通食物，并在吃完后获得伤害吸收";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FOIL.equals(passiveSpec)) return "经验获取提升且周围散发辉光，附带幸运加成";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FIRE_RESISTANT.equals(passiveSpec)) return "免疫火焰与岩浆灼烧，着火时自动熄灭";
        if (PlayerUniversalTraitHandler.BIO_ITEM_STACK_MAGNET.equals(passiveSpec)) return "持续吸附周围掉落物并小幅提升移动速度";
        if (PlayerUniversalTraitHandler.BIO_ITEM_STACK_HEAVY.equals(passiveSpec)) return "推斥贴近实体并强化近战击退";
        if (PlayerUniversalTraitHandler.BIO_ITEM_FUEL.equals(passiveSpec)) return "近战引燃敌人并持续自动熔炼背包中的可烧炼矿物与食物";
        if (PlayerUniversalTraitHandler.BIO_PEARL_RECOIL.equals(passiveSpec)) return "受击时令攻击者瞬间承受末影空间反震位移与伤害";
        if (PlayerUniversalTraitHandler.BIO_GRAVITY_SLAM.equals(passiveSpec)) return "高处坠落落地时将摔落动能转化为周围重力冲击波";
        if (PlayerUniversalTraitHandler.BIO_RULE_NO_MOB_SPAWN.equals(passiveSpec)) return "压制自身周围 32 格内的敌对生物自然生成";
        if (PlayerUniversalTraitHandler.BIO_RULE_NO_INSOMNIA.equals(passiveSpec)) return "清除失眠计数阻止幻翼生成，并附带夜视感知";
        if (PlayerUniversalTraitHandler.BIO_RULE_FAST_GROWTH.equals(passiveSpec)) return "走过之处加速周围农作物与树苗的随机刻生长";
        if (PlayerUniversalTraitHandler.BIO_RULE_BONUS_DROPS.equals(passiveSpec)) return "击杀生物时额外爆出战利品掉落";
        if (PlayerUniversalTraitHandler.BIO_RULE_ANTI_GRIEF_AURA.equals(passiveSpec)) return "保护周围 24 格内方块免遭苦力怕、爆炸与怪物破坏";
        if (PlayerUniversalTraitHandler.BIO_RULE_TILE_FORTUNE.equals(passiveSpec)) return "生存模式破坏方块额外迸发副产物掉落并提高幸运";
        if (PlayerUniversalTraitHandler.BIO_RULE_NATURAL_REGEN.equals(passiveSpec)) return "周期性稳定恢复生命值，不受原生自然回血限制";
        if (PlayerUniversalTraitHandler.BIO_RULE_SOLAR_RADIANCE.equals(passiveSpec)) return "日光下自动加速回血并提供 15 级移动光源";
        if (PlayerUniversalTraitHandler.BIO_RULE_LUNAR_SHADOW.equals(passiveSpec)) return "夜晚获得抗性/速度强化与夜视潜行感知";
        if (PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_IMMUNE.equals(passiveSpec)) return "免疫跨模组病毒、寄生虫、真菌与腐化传染状态";
        if (passiveSpec != null && passiveSpec.startsWith(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX)) {
            String ruleName = describeContagionRuleName(
                    passiveSpec.substring(PlayerUniversalTraitHandler.BIO_RULE_CONTAGION_PREFIX.length()));
            return "抵御「" + ruleName + "」对应的传染状态与寄生转化";
        }
        if (passiveSpec != null && passiveSpec.startsWith(BIO_PARASITE_PREFIX)) {
            return "击杀生物后将其真实同化为你的友方寄生/真菌仆从帮你作战";
        }
        return "永久获得该生物真实被动机制";
    }

    private static String describeContagionRuleName(String ruleKey) {
        return switch (ruleKey) {
            case WorldContagionRuleHandler.KEY_WORLD_VIRUS -> "全局病毒传播免疫";
            case WorldContagionRuleHandler.KEY_WORLD_PARASITISM -> "寄生孵卵与同化免疫";
            case WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION -> "僵尸瘟疫转化免疫";
            case WorldContagionRuleHandler.KEY_MEME_CONTAGION -> "模因传染阻断护体";
            case WorldContagionRuleHandler.KEY_INF_SCULKHORDE -> "幽匿菌群免疫 (Sculk Horde)";
            case WorldContagionRuleHandler.KEY_INF_SPORE -> "真菌孢子免疫 (Fungal Spore)";
            case WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS -> "噬寄生重塑免疫 (Phayriosis)";
            case WorldContagionRuleHandler.KEY_INF_SRPSYSTEM -> "SRP 寄群免疫 (SRPsystem)";
            case WorldContagionRuleHandler.KEY_INF_MUTATIONCRAFT -> "突变工艺免疫 (MutationCraft)";
            case WorldContagionRuleHandler.KEY_INF_WITHERSTORM -> "凋灵腐化免疫 (Wither Storm)";
            default -> "模组传染规则免疫 (" + ruleKey + ")";
        };
    }

    public static final EquipmentSlot[] ALL_EQUIPMENT_SLOTS = EquipmentSlot.values();

    public static boolean hasBioPassiveOrGrafted(LivingEntity entity, String passive) {
        if (entity == null || passive == null) {
            return false;
        }
        return hasBioPassiveOrGrafted(entity, SeveredCapabilityProvider.get(entity).orElse(null), passive);
    }

    public static boolean hasBioPassiveOrGrafted(LivingEntity entity, @javax.annotation.Nullable ISeveredCapability cap, String passive) {
        if (entity == null || passive == null) {
            return false;
        }
        if (cap != null && cap.getBorrowedBioPassives().contains(passive)) {
            return true;
        }
        for (EquipmentSlot slot : ALL_EQUIPMENT_SLOTS) {
            if (ConceptItemGrafting.hasGraftedBioPassive(entity.getItemBySlot(slot), passive)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSeveredBio(@Nullable LivingEntity entity, String bioKey) {
        if (entity == null || bioKey == null) {
            return false;
        }
        return SeveredCapabilityProvider.get(entity)
                .map(c -> c.hasSeveredKey("bio:" + bioKey))
                .orElse(false);
    }

    public static boolean hasSeveredActiveSkillPrefix(@Nullable LivingEntity entity, String prefix) {
        if (entity == null || prefix == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) {
            return false;
        }
        String needle = "active_skill:" + prefix;
        for (String k : cap.getSeveredKeys()) {
            if (k.startsWith(needle)) {
                if ("summon_ally".equals(prefix)) {
                    ANY_SUMMON_SEVERED = true;
                }
                return true;
            }
        }
        return false;
    }

    public static boolean hasAnySeveredRangedSkill(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) {
            return false;
        }
        for (String k : cap.getSeveredKeys()) {
            if (k.startsWith("active_skill:ranged|")
                    || k.startsWith("active_skill:blaze_fireball|")
                    || k.startsWith("active_skill:ghast_fireball|")
                    || k.startsWith("active_skill:wither_skull|")
                    || k.startsWith("active_skill:shulker_bullet|")
                    || k.startsWith("active_skill:witch_rain|")
                    || k.startsWith("active_skill:mod_proj|")
                    || k.startsWith("active_skill:mod_vfx|")
                    || k.startsWith("active_skill:mod_vfx_entity|")
                    || k.startsWith("active_skill:hydra_acid|")
                    || k.startsWith("active_skill:dragon_breath|")
                    || k.startsWith("active_skill:dragon_charge|")
                    || k.startsWith("active_skill:wither_storm_flaming_skull|")
                    || k.startsWith("active_skill:wither_storm_tractor|")
                    || k.startsWith("active_skill:wither_storm_devour|")
                    || k.startsWith("active_skill:obliterator_laser|")) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasFactionAffinity(LivingEntity entity, String factionKey) {
        if (entity == null || factionKey == null || factionKey.isEmpty()) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.getBorrowedFactionNamespaces().contains(factionKey)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (ConceptItemGrafting.getGraftedFactions(entity.getItemBySlot(slot)).contains(factionKey)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static String findParasiteConvertSource(LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null) {
            for (String p : cap.getBorrowedBioPassives()) {
                if (p.startsWith(BIO_PARASITE_PREFIX)) {
                    return p.substring(BIO_PARASITE_PREFIX.length());
                }
            }
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            for (String p : ConceptItemGrafting.getGraftedBioPassives(entity.getItemBySlot(slot))) {
                if (p.startsWith(BIO_PARASITE_PREFIX)) {
                    return p.substring(BIO_PARASITE_PREFIX.length());
                }
            }
        }
        return null;
    }

    public static List<String> collectAllAvailableActiveSkills(LivingEntity entity) {
        Set<String> set = new LinkedHashSet<>();
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null) {
            for (String skill : cap.getBorrowedActiveSkills()) {
                // Pre-0.3.8 saves listed passive-only item powers in the cast selector.
                if (skill.startsWith("item_power_cast|")) {
                    String id = skill.substring("item_power_cast|".length()).split("[|;]",2)[0];
                    var item = ItemPowerActivation.resolve(id);
                    if (ItemPowerActivation.lends(item) && !ItemPowerActivation.active(item,entity instanceof Player)) continue;
                }
                set.add(skill);
            }
        }
        ItemStack main = entity.getMainHandItem();
        if (!main.isEmpty()) {
            set.addAll(ConceptItemGrafting.getGraftedActiveSkills(main));
            ItemPowerActivation.appendEquipment(main, EquipmentSlot.MAINHAND, set);
            addBioLinkedSkills(ConceptItemGrafting.getGraftedBioPassives(main), set);
            addBlockSpecialLinkedSkills(main, set);
        }
        ItemStack off = entity.getOffhandItem();
        if (!off.isEmpty()) {
            set.addAll(ConceptItemGrafting.getGraftedActiveSkills(off));
            ItemPowerActivation.appendEquipment(off, EquipmentSlot.OFFHAND, set);
            addBioLinkedSkills(ConceptItemGrafting.getGraftedBioPassives(off), set);
            addBlockSpecialLinkedSkills(off, set);
        }
        for (EquipmentSlot armorSlot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack eq = entity.getItemBySlot(armorSlot);
            if (!eq.isEmpty()) {
                set.addAll(ConceptItemGrafting.getGraftedActiveSkills(eq));
                ItemPowerActivation.appendEquipment(eq, armorSlot, set);
                addBioLinkedSkills(ConceptItemGrafting.getGraftedBioPassives(eq), set);
                addBlockSpecialLinkedSkills(eq, set);
            }
        }
        if (entity instanceof Player) {
            CarrierEffects.appendEquipped(entity, set);
            BlockEssence.appendEquipped(entity, set);
            MachineActivation.append((Player) entity,set);
            RightClickBinding.append((Player) entity,set);
            UseGrants.appendHeld((Player) entity,set);
            SignalGrants.appendHeld((Player) entity,set);
        }
        return new ArrayList<>(set);
    }

    private static void addBlockSpecialLinkedSkills(ItemStack stack, Set<String> out) {
        net.minecraft.nbt.ListTag list = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            String sp = list.getCompound(i).getString("specialKind");
            if (!sp.isEmpty()) {
                String resolved = com.abovethememe.item.JsonTraitPaperItem.resolveActiveSkillForBlockSpecial(sp);
                if (!resolved.isEmpty()) {
                    out.add(resolved);
                }
            }
        }
    }

    private static void addBioLinkedSkills(List<String> passives, Set<String> out) {
        for (String p : passives) {
            if (BIO_CHICKEN_EGG.equals(p)) {
                out.add("lay_egg|minecraft:chicken|鸡·产蛋/投蛋");
            } else if (BIO_ENDERMAN_CARRY.equals(p)) {
                out.add("enderman_carry|minecraft:enderman|末影徒手搬运方块");
            } else if (BIO_VILLAGER_TRADE.equals(p)) {
                out.add("villager_trade|minecraft:villager|随身村民交易");
            } else if (BIO_WITHER_STORM_TRACTOR.equals(p)) {
                out.add("wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束");
            } else if (BIO_WITHER_STORM_DEVOUR.equals(p)) {
                out.add("wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击");
            }
        }
    }

    public static List<String> collectAllNativeOnHitEntities(LivingEntity entity) {
        Set<String> set = new LinkedHashSet<>();
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null) {
            set.addAll(cap.getBorrowedNativeOnHitEntities());
        }
        ItemStack main = entity.getMainHandItem();
        if (!main.isEmpty()) {
            set.addAll(ConceptItemGrafting.getGraftedNativeOnHitEntities(main));
        }
        ItemStack off = entity.getOffhandItem();
        if (!off.isEmpty()) {
            set.addAll(ConceptItemGrafting.getGraftedNativeOnHitEntities(off));
        }
        return new ArrayList<>(set);
    }

    public static void refreshEvolutionAttributes(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        boolean active = hasBioPassiveOrGrafted(entity, BIO_SPORE_EVOLUTION);
        int pts = active ? SeveredCapabilityProvider.get(entity).map(ISeveredCapability::getEvolutionPoints).orElse(0) : 0;
        int stage = !active ? 0 : (pts >= 30 ? 3 : (pts >= 15 ? 2 : (pts >= 5 ? 1 : 0)));

        applyEvoAttr(entity, Attributes.MAX_HEALTH.value(), "evo:hp", stage * 10.0);
        applyEvoAttr(entity, Attributes.ATTACK_DAMAGE.value(), "evo:atk", stage * 4.0);
        applyEvoAttr(entity, Attributes.ARMOR.value(), "evo:armor", stage * 4.0);
        applyEvoAttr(entity, Attributes.MOVEMENT_SPEED.value(), "evo:spd", stage * 0.02);

        boolean titan = hasBioPassiveOrGrafted(entity, BIO_TITAN_UNSTOPPABLE);
        applyEvoAttr(entity, Attributes.KNOCKBACK_RESISTANCE.value(), "titan:kb", titan ? 1.0 : 0.0);
        Attribute reachAttr = net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE.value();
        if (reachAttr != null) {
            applyEvoAttr(entity, reachAttr, "titan:reach", titan ? 2.0 : (stage >= 2 ? 1.0 : 0.0));
        }
    }

    private static void applyEvoAttr(LivingEntity entity, Attribute attr, String key, double val) {
        AttributeInstance inst = entity.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr));
        if (inst == null) {
            return;
        }
        UUID uuid = UUID.nameUUIDFromBytes(("abovethememe:" + key).getBytes(StandardCharsets.UTF_8));
        AttributeModifier existing = Port.getModifier(inst, uuid);
        if (Math.abs(val) <= 1e-6) {
            if (existing != null) {
                Port.removeModifier(inst, uuid);
            }
            return;
        }
        if (existing != null && Math.abs(existing.amount() - val) <= 1e-6) {
            return;
        }
        if (existing != null) {
            Port.removeModifier(inst, uuid);
        }
        inst.addTransientModifier(Port.modifier(uuid, "Concept Evolution " + key, val, AttributeModifier.Operation.ADD_VALUE));
    }

    private static void safeDiscard(@Nullable Entity e) {
        if (e == null) {
            return;
        }
        try {
            e.discard();
        } catch (Throwable ignored) {
        }
    }

    public static boolean executeNativeOnHit(ServerLevel sl, LivingEntity attacker, LivingEntity victim, String entityTypeId) {
        if (sl == null || attacker == null || victim == null || !victim.isAlive() || IN_NATIVE_PROXY.get()) {
            return false;
        }
        if (isUnsafeWitherStormInternalEntity(entityTypeId)) {
            int oldInvuln = victim.invulnerableTime;
            IN_NATIVE_PROXY.set(true);
            try {
                MobEffect wsSick = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.tryBuild("witherstormmod", "wither_sickness"));
                DamageSource witherSrc = createWitherDamageSource(sl, attacker);

                victim.invulnerableTime = 0;
                if (attacker instanceof Player p) {
                    victim.setLastHurtByPlayer(p);
                }
                victim.hurt(witherSrc, 14.0f);
                if (victim.isAlive()) {
                    applyWitherSicknessOrWither(victim, wsSick, 170);
                    applyTentaclePullKnockback(attacker, victim, 0.45, 0.38);
                }

                for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(3.5),
                        e -> e != attacker && e != victim && e.isAlive() && !isAlliedTo(e, attacker))) {
                    near.invulnerableTime = 0;
                    if (attacker instanceof Player p) {
                        near.setLastHurtByPlayer(p);
                    }
                    near.hurt(witherSrc, 10.0f);
                    if (near.isAlive()) {
                        applyWitherSicknessOrWither(near, wsSick, 170);
                        applyTentaclePullKnockback(attacker, near, 0.35, 0.32);
                    }
                }

                SoundEvent stabSfx = resolveWitherStormSound("TENTACLE_SPIKE_STAB", "tentacle_spike_stab", SoundEvents.WITHER_AMBIENT);
                sl.playSound(null, victim.blockPosition(), stabSfx, SoundSource.PLAYERS, 1.2f, 0.9f);
                return true;
            } finally {
                victim.invulnerableTime = oldInvuln;
                IN_NATIVE_PROXY.set(false);
            }
        }
        ResourceLocation rl = ResourceLocation.tryParse(entityTypeId);
        EntityType<?> type = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
        if (type == null) {
            return false;
        }
        Entity created = null;
        int oldInvuln = victim.invulnerableTime;
        try {
            created = type.create(sl);
            if (!(created instanceof Mob proxy)) {
                safeDiscard(created);
                return false;
            }
            proxy.setPos(attacker.getX(), attacker.getY(), attacker.getZ());
            proxy.setYRot(attacker.getYRot());
            proxy.setXRot(attacker.getXRot());
            proxy.setTarget(victim);
            float hpBefore = victim.getHealth();
            float absBefore = victim.getAbsorptionAmount();
            victim.invulnerableTime = 0;

            IN_NATIVE_PROXY.set(true);
            boolean hit;
            if ("iceandfire".equals(rl.getNamespace()) && rl.getPath().toLowerCase(Locale.ROOT).endsWith("_dragon")) {
                hit = executeIafDragonOnHit(sl, attacker, victim, proxy, entityTypeId, rl.getPath().toLowerCase(Locale.ROOT));
            } else {
                if (attacker instanceof Player p) {
                    victim.setLastHurtByPlayer(p);
                }
                try {
                    hit = proxy.doHurtTarget(victim);
                } catch (Throwable ignored) {
                    hit = false;
                }
                if (attacker instanceof Player p) {
                    victim.setLastHurtByPlayer(p);
                }
                float effectiveDmgDealt = (hpBefore + absBefore) - (victim.getHealth() + victim.getAbsorptionAmount());

                if (!hit || effectiveDmgDealt <= 0.01f) {
                    AttributeInstance atkAttr = proxy.getAttribute(Attributes.ATTACK_DAMAGE);
                    float baseDmg = atkAttr != null ? (float) atkAttr.getValue() : 8.0f;
                    if (!Float.isFinite(baseDmg) || baseDmg <= 0.5f) {
                        baseDmg = 8.0f;
                    }
                    float dmg = Math.min(45.0f, Math.max(2.0f, baseDmg));
                    victim.invulnerableTime = 0;
                    if (attacker instanceof Player p) {
                        victim.setLastHurtByPlayer(p);
                    }
                    DamageSource atkSrc = attacker instanceof Player p
                            ? sl.damageSources().playerAttack(p)
                            : sl.damageSources().mobAttack(attacker);
                    boolean fallbackHit = victim.hurt(atkSrc, dmg);
                    if (victim.isAlive()) {
                        String sigEffId = ModEntityDeepInspector.findMatchedSignatureEffect(proxy);
                        ResourceLocation sigRl = sigEffId != null && !sigEffId.isEmpty() ? ResourceLocation.tryParse(sigEffId) : null;
                        MobEffect sigEff = sigRl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(sigRl) : null;
                        if (sigEff != null) {
                            victim.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(sigEff), 120, 0));
                        }
                        AttributeInstance kbAttr = proxy.getAttribute(Attributes.ATTACK_KNOCKBACK);
                        double kbRaw = kbAttr != null ? kbAttr.getValue() : 0.4;
                        double kbStrength = Math.max(0.35, Math.min(1.5, kbRaw * 0.5 + 0.35));
                        Vec3 away = victim.position().subtract(attacker.position());
                        if (away.lengthSqr() > 1e-4) {
                            Vec3 push = away.normalize().scale(kbStrength);
                            if (Double.isFinite(push.x) && Double.isFinite(push.z)) {
                                victim.push(push.x, 0.24, push.z);
                                victim.hurtMarked = true;
                            }
                        }
                    }
                    sl.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.9f);
                    hit = fallbackHit || hit;
                }
            }

            if (victim.isAlive() && hpBefore - victim.getHealth() > 45.0f) {
                victim.setHealth(Math.max(1.0f, hpBefore - 45.0f));
            }
            if (victim.isAlive()) {
                for (String obsEffId : DynamicModBehaviorSniffer.getObservedEffectsForType(entityTypeId)) {
                    ResourceLocation effRl = ResourceLocation.tryParse(obsEffId);
                    MobEffect eff = effRl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(effRl) : null;
                    if (eff != null && victim.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 100, 0))) {
                        hit = true;
                    }
                }
            }
            return hit;
        } catch (Throwable ignored) {
            return false;
        } finally {
            victim.invulnerableTime = oldInvuln;
            IN_NATIVE_PROXY.set(false);
            safeDiscard(created);
        }
    }

    private static boolean executeIafDragonOnHit(ServerLevel sl, LivingEntity attacker, LivingEntity victim,
                                                 Mob proxy, String entityTypeId, String path) {
        String elem = path.contains("frost") ? "ice" : classifyDragonBreathElement(entityTypeId);
        AttributeInstance atkAttr = proxy.getAttribute(Attributes.ATTACK_DAMAGE);
        float baseDmg = atkAttr != null ? (float) atkAttr.getValue() : 14.0f;
        if (!Float.isFinite(baseDmg) || baseDmg <= 0.5f) {
            baseDmg = 14.0f;
        }
        float dmg = Math.min(45.0f, Math.max(12.0f, baseDmg));
        victim.invulnerableTime = 0;
        if (attacker instanceof Player p) {
            victim.setLastHurtByPlayer(p);
        }
        victim.hurt(RealModVfxSkillEngine.resolveIafDragonDamageSource(attacker, elem), dmg);

        String soundField = switch (elem) {
            case "lightning" -> "LIGHTNINGDRAGON_ADULT_ROAR";
            case "ice" -> "ICEDRAGON_ADULT_ROAR";
            default -> "FIREDRAGON_ADULT_ROAR";
        };
        RealModVfxSkillEngine.playIafDragonSound(sl, attacker, soundField, 1.15f, 1.0f);

        Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
        Vec3 dir = vCenter.subtract(attacker.getEyePosition());
        Vec3 safeDir = dir.lengthSqr() > 1e-4 ? dir.normalize() : attacker.getLookAngle().normalize();
        if ("lightning".equals(elem)) {
            Vec3 strikeStart = attacker.getEyePosition().add(safeDir.scale(0.85)).add(0.0, -0.2, 0.0);
            Vec3 strikeDelta = vCenter.subtract(strikeStart);
            double strikeLen = Math.max(0.5, strikeDelta.length());
            Vec3 strikeDir = strikeDelta.lengthSqr() > 1e-4 ? strikeDelta.normalize() : safeDir;
            ModNetwork.sendToTracking(attacker, new ConceptSlashPacket(
                    strikeStart.x, strikeStart.y, strikeStart.z,
                    (float) strikeDir.x, (float) strikeDir.y, (float) strikeDir.z,
                    0.0f, 1.0f, 0.0f,
                    (float) strikeLen, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM));
            int chained = 0;
            for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(4.0),
                    e -> e != attacker && e != victim && e.isAlive() && !isAlliedTo(e, attacker))) {
                if (chained >= 2) {
                    break;
                }
                Vec3 nCenter = near.position().add(0.0, near.getBbHeight() * 0.5, 0.0);
                Vec3 arcDelta = nCenter.subtract(vCenter);
                double arcLen = arcDelta.length();
                if (arcLen < 0.1 || arcLen > 4.5) {
                    continue;
                }
                near.invulnerableTime = 0;
                if (attacker instanceof Player p) {
                    near.setLastHurtByPlayer(p);
                }
                near.hurt(RealModVfxSkillEngine.resolveIafDragonDamageSource(attacker, "lightning"), Math.max(6.0f, dmg * 0.55f));
                Vec3 arcDir = arcDelta.normalize();
                ModNetwork.sendToTracking(attacker, new ConceptSlashPacket(
                        vCenter.x, vCenter.y, vCenter.z,
                        (float) arcDir.x, (float) arcDir.y, (float) arcDir.z,
                        0.0f, 1.0f, 1.0f,
                        (float) arcLen, 0xFFAA55FF, ConceptSlashPacket.STYLE_DRAGON_LIGHTNING_BEAM));
                chained++;
            }
        } else if ("ice".equals(elem)) {
            if (victim.isAlive()) {
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 200));
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1));
            }
            ModNetwork.sendToTracking(attacker, new ConceptSlashPacket(
                    vCenter.x, vCenter.y, vCenter.z,
                    (float) safeDir.x, (float) safeDir.y, (float) safeDir.z,
                    0.0f, 1.0f, 0.0f,
                    4.0f, 0xFF66CCFF, ConceptSlashPacket.STYLE_DRAGON_ICE_BREATH));
        } else {
            if (victim.isAlive()) {
                victim.igniteForSeconds(8);
            }
            ModNetwork.sendToTracking(attacker, new ConceptSlashPacket(
                    vCenter.x, vCenter.y, vCenter.z,
                    (float) safeDir.x, (float) safeDir.y, (float) safeDir.z,
                    0.0f, 1.0f, 0.0f,
                    4.0f, 0xFFFF6622, ConceptSlashPacket.STYLE_DRAGON_FIRE_BREATH));
        }

        if (victim.isAlive()) {
            Vec3 away = victim.position().subtract(attacker.position());
            if (away.lengthSqr() > 1e-4) {
                Vec3 push = away.normalize().scale(0.68);
                if (Double.isFinite(push.x) && Double.isFinite(push.z)) {
                    victim.push(push.x, 0.28, push.z);
                    victim.hurtMarked = true;
                }
            }
        }
        return true;
    }

    public static void castActiveSkill(ServerPlayer player, boolean cycleOnly) {
        List<String> skills = collectAllAvailableActiveSkills(player);
        if (skills.isEmpty()) {
            if (ConceptSight.canSee(player)) {
                player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.none")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        int idx = cap != null ? cap.getActiveSkillIndex() : 0;
        if (idx < 0 || idx >= skills.size()) {
            idx = 0;
        }

        if (cycleOnly) {
            int nextIdx = (idx + 1) % skills.size();
            if (cap != null) {
                cap.setActiveSkillIndex(nextIdx);
                SeveredCapabilityProvider.syncToPersistentData(player, cap);
                ConceptKnifeDispatcher.syncSever(player);
            }
            String label = extractSkillLabel(skills.get(nextIdx));
            ConceptSight.tell(player, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.switched", label)
                    .withStyle(ChatFormatting.GOLD), true);
            return;
        }

        castSkillSpec(player.serverLevel(), player, skills.get(idx));
    }

    public static boolean castSkillSpec(ServerLevel sl, ServerPlayer player, String spec) {
        if (sl == null || player == null || spec == null || spec.isBlank()) return false;
        return castSkillSpec(sl, player, spec, SkillInk.factor(player, spec));
    }

    static boolean castSkillSpec(ServerLevel sl, ServerPlayer player, String spec, double factor) {
        try (var cast = new SkillDamage(player, factor)) {
            return castPlayerSkill(sl, player, spec);
        } catch (RuntimeException | LinkageError incompatibleMod) {
            // A third-party hit/death listener can fail after applying damage. Never replay the action.
            AboveTheMemeMod.LOGGER.debug("Player skill interrupted by a gameplay callback", incompatibleMod);
            return false;
        }
    }

    private static boolean castPlayerSkill(ServerLevel sl, ServerPlayer player, String spec) {
        if (RightClickBinding.skill(spec)) return RightClickBinding.cast(player,spec);
        if (UseGrants.skill(spec)) return UseGrants.cast(player,spec);
        if (ActionRoutes.skill(spec)) return ActionRoutes.cast(player,spec);
        if (SignalGrants.skill(spec)) return SignalGrants.cast(player,spec);
        if (PlayerProcesses.GROWTH.equals(spec)) return PlayerProcesses.grow(player);
        if (PlayerMeasures.skill(spec)) return PlayerMeasures.cast(player,spec);
        if (PlayerMaterials.skill(spec)) return PlayerMaterials.cast(player,spec);
        if (PistonDrive.skill(spec)) return PistonDrive.cast(player,spec);
        if (!SkillAssessment.ready(spec)) return false;
        if (spec.startsWith("item_power_cast|") && HeldItemPower.release(player, spec)) return true;
        long now = sl.getGameTime();
        long cdUntil = player.getPersistentData().getLong(TAG_SKILL_COOLDOWN);
        if (now < cdUntil) {
            String secLeft = String.format(Locale.ROOT, "%.1f", Math.max(0.1, (cdUntil - now) / 20.0));
            ConceptSight.tell(player, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.cooldown", secLeft)
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }

        String[] parts = spec.split("\\|", 3);
        String skillType = parts.length > 0 ? parts[0] : "";
        String paramId = parts.length > 1 ? parts[1] : "";
        String label = parts.length > 2 ? parts[2] : skillType;
        if (skillType.isEmpty()) {
            return false;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        boolean executed;
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            executed = switch (skillType) {
                case CarrierEffects.KIND -> CarrierEffects.cast(sl, player, paramId);
                case BlockEssence.CAST -> BlockEssence.cast(sl, player, paramId);
                case MachineActivation.EQUIPPED, MachineActivation.PERSONAL, MachineActivation.OPEN ->
                        MachineActivation.cast(player,skillType,paramId);
                case BlockEssence.LEARNED -> BlockEssence.useLearned(sl,player,null,paramId);
                case "crafting_table" -> {
                    EntityBlockMiningHandler.openPortableCraftingMenu(player);
                    yield true;
                }
                case "open_chest" -> {
                    EntityBlockMiningHandler.openPortableChestMenu(player, player);
                    yield true;
                }
                case "open_ender_chest" -> {
                    EntityBlockMiningHandler.openPortableEnderChestMenu(player);
                    yield true;
                }
                case "open_anvil" -> {
                    EntityBlockMiningHandler.openPortableAnvilMenu(player);
                    yield true;
                }
                case "open_stonecutter" -> {
                    EntityBlockMiningHandler.openPortableStonecutterMenu(player);
                    yield true;
                }
                case "open_enchanting" -> {
                    EntityBlockMiningHandler.openPortableEnchantingMenu(player);
                    yield true;
                }
                case "open_grindstone" -> {
                    EntityBlockMiningHandler.openPortableGrindstoneMenu(player);
                    yield true;
                }
                case "open_loom" -> {
                    EntityBlockMiningHandler.openPortableLoomMenu(player);
                    yield true;
                }
                case "use_bed" -> EntityBlockMiningHandler.usePortableBed(sl, player);
                case "fire_dispenser" -> EntityBlockMiningHandler.firePortableDispenser(sl, player);
                case "play_note" -> EntityBlockMiningHandler.playPortableNoteBlock(sl, player);
                case "ring_bell" -> EntityBlockMiningHandler.ringPortableBell(sl, player);
                case "portal_blink" -> EntityBlockMiningHandler.usePortablePortal(sl, player);
                case "eat_self_bite" -> {
                    EntityBlockMiningHandler.triggerEdibleBite(sl, player, player);
                    yield true;
                }
                case "enderman_carry" -> castEndermanCarry(sl, player, eye, look);
                case "villager_trade" -> openPortableVillagerTrade(player);
                case "item_power_cast", "pearl_teleport", "open_grafted_ui", "portal_pair_player",
                        "time_stop_dome", "loot_burst", "contagion_pulse" ->
                        PlayerUniversalTraitHandler.castUniversalSkill(sl, player, skillType, paramId, label);
                default -> castCombatSkillForEntity(sl, player, findAimedLiving(sl, player, 48.0), skillType, paramId, eye, look);
            };
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }

        if (executed) {
            String originId = ("item_power_cast".equals(skillType) || "ranged".equals(skillType) || KnifeCombatMemory.VOLLEY.equals(skillType)
                    || KnifeCombatMemory.STRIKE.equals(skillType))
                    ? paramId.split(";", 2)[0] : paramId;
            if (!SkillChannels.split(skillType)) com.abovethememe.core.resonance.RuleEcho.cast(sl, player, skillType, originId);
            if (player.getPersistentData().getLong(TAG_SKILL_COOLDOWN) <= now) {
                player.getPersistentData().putLong(TAG_SKILL_COOLDOWN, now + 20L);
            }
            if ((BlockEssence.CAST.equals(skillType) || BlockEssence.LEARNED.equals(skillType))
                    && paramId.contains("native_block:switch:")) return true;
            if ("item_power_cast".equals(skillType) && HeldItemPower.busy(sl, player)) {
                ConceptSight.tell(player, Component.literal("「" + label + "」持续使用中 · 再按 G 松手")
                        .withStyle(ChatFormatting.AQUA), true);
            } else if (NativeGoalInheritance.KIND.equals(skillType) && NativeGoalInheritance.isPending(player)) {
                ConceptSight.tell(player, Component.literal("正在蓄势，请保持目标在近处且可见")
                        .withStyle(ChatFormatting.AQUA), true);
            } else {
                ConceptSight.tell(player, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.cast", label)
                        .withStyle(ChatFormatting.AQUA), true);
            }
        }
        return executed;
    }

    public static boolean castSkillSpecByMob(ServerLevel sl, Mob caster, @Nullable LivingEntity target, String spec) {
        return castSkillFromHost(sl, caster, target, spec);
    }

    /** Checks host compatibility, not the availability of the source mod or a required target. */
    public static boolean canCastSkillFromHost(@Nullable String spec) {
        if (spec == null || spec.isBlank() || !SkillAssessment.ready(spec)) return false;
        int delimiter = spec.indexOf('|');
        if (spec.startsWith(NativeEffectInheritance.KIND + "|")) {
            int end = spec.indexOf('|', delimiter + 1);
            return end > delimiter && NativeEffectInheritance.accepts(spec.substring(delimiter + 1, end));
        }
        return isMobCastableCombatSkill(delimiter < 0 ? spec : spec.substring(0, delimiter));
    }

    /**
     * Runs a real combat skill with the given host as its origin. A null target uses the host's look.
     * Persistent living hosts share their normal cooldown. Detached proxies use the block's own clock.
     */
    public static boolean castSkillFromHost(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity target, String spec) {
        return caster != null && spec != null && castSkillFromHost(sl, caster, target, spec, SkillInk.factor(caster, spec));
    }

    static boolean castSkillFromHost(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity target, String spec, double factor) {
        if (sl == null || caster == null || caster.level() != sl || !caster.isAlive() || caster.isSpectator()
                || !canCastSkillFromHost(spec) || IN_NATIVE_PROXY.get()
                || (target != null && !LivingSkillActivation.validTarget(sl, caster, target))
                || WorldConceptHandler.isInsideActiveTimeStop(sl, caster)
                || SeveredCapabilityProvider.get(caster).map(c -> c.getTimeFreezeTicks() > 0).orElse(false)) {
            return false;
        }
        if (caster instanceof ServerPlayer player && target == null) return castSkillSpec(sl, player, spec, factor);
        boolean playerHost = caster instanceof Player;
        boolean useCooldown = playerHost || caster.isAddedToLevel();
        String cooldown = playerHost ? TAG_SKILL_COOLDOWN : LivingSkillActivation.COOLDOWN;
        long now = sl.getGameTime();
        if (useCooldown && caster.getPersistentData().getLong(cooldown) > now) return false;
        String[] parts = spec.split("\\|", 3);
        String skillType = parts[0];
        String paramId = parts.length > 1 ? parts[1] : "";
        Vec3 eye = caster.getEyePosition();
        Vec3 aim = target == null ? caster.getLookAngle() : target.getBoundingBox().getCenter().subtract(eye);
        Vec3 look = aim.lengthSqr() > 1e-6 ? aim.normalize() : new Vec3(0, 0, 1);
        boolean executed;
        IN_NATIVE_PROXY.set(true);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try (var cast = new SkillDamage(caster, factor)) {
            executed = castCombatSkillForEntity(sl, caster, target, skillType, paramId, eye, look);
        } catch (RuntimeException | LinkageError incompatibleMod) {
            AboveTheMemeMod.LOGGER.debug("Cannot cast {} from {}", skillType, caster.getType(), incompatibleMod);
            return false;
        } finally {
            DynamicModBehaviorSniffer.endConceptKnifeCast();
            IN_NATIVE_PROXY.set(false);
        }
        if (!executed) return false;
        if (useCooldown && caster.getPersistentData().getLong(cooldown) <= now) {
            caster.getPersistentData().putLong(cooldown, now + (playerHost ? 20L : 60L));
        }
        String origin = ("item_power_cast".equals(skillType) || "ranged".equals(skillType) || KnifeCombatMemory.VOLLEY.equals(skillType)
                || KnifeCombatMemory.STRIKE.equals(skillType))
                ? paramId.split(";", 2)[0] : paramId;
        if (!SkillChannels.split(skillType)) com.abovethememe.core.resonance.RuleEcho.cast(sl, caster, skillType, origin, look);
        return true;
    }

    static boolean isMobCastableCombatSkill(String skillType) {
        return switch (skillType) {
            case SkillChannels.FORM, SkillChannels.EFFECT, BlockEssence.LEARNED, KnifeCombatMemory.VOLLEY, KnifeCombatMemory.STRIKE, VanillaAndForgeCloud.KIND, NativeEffectInheritance.KIND, PlayerMeleeSkill.TYPE, GoalInstincts.KIND, NativeGoalInheritance.KIND,
                    "ranged", "mod_vfx", "mod_vfx_entity", "mod_proj", "summon_ally",
                    "obliterator_laser", "guardian_laser", "vex_phase", "phase_ghost", "witch_rain",
                    "ravager_roar", "ram_charge", "gorgon_petrify", "hydra_acid",
                    "warden_sonic", "dragon_breath", "dragon_charge", "creeper_blast", "enderman_tp",
                    "evoker_fangs", "shulker_bullet", "wither_skull",
                    "wither_storm_flaming_skull", "wither_storm_tractor", "wither_storm_devour",
                    "ghast_fireball", "blaze_fireball", "lay_egg", "snow_volley", "ai_dominate",
                    "voice_mimic", "item_power_cast" -> true;
            default -> false;
        };
    }

    private static boolean castCombatSkillForEntity(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                    String skillType, String paramId, Vec3 eye, Vec3 look) {
        return switch (skillType) {
            case BlockEssence.LEARNED -> BlockEssence.useLearned(sl,caster,explicitTarget,paramId);
            case GoalInstincts.KIND -> GoalInstincts.cast(sl, caster, explicitTarget, paramId, look);
            case NativeGoalInheritance.KIND -> NativeGoalInheritance.cast(sl, caster, explicitTarget, paramId, eye, look);
            case NativeEffectInheritance.KIND -> NativeEffectInheritance.cast(sl, caster, explicitTarget, paramId, eye, look);
            case VanillaAndForgeCloud.KIND -> VanillaAndForgeCloud.cast(sl, caster, explicitTarget, paramId, eye, look);
            case PlayerMeleeSkill.TYPE -> PlayerMeleeSkill.cast(sl, caster, explicitTarget, paramId);
            case SkillChannels.FORM, SkillChannels.EFFECT -> SkillChannels.cast(sl, caster, explicitTarget, skillType, paramId, eye, look);
            case KnifeCombatMemory.VOLLEY -> KnifeCombatMemory.castVolley(sl, caster, explicitTarget, paramId, eye, look);
            case KnifeCombatMemory.STRIKE -> KnifeCombatMemory.castStrike(sl, caster, explicitTarget, paramId);
            case "ranged" -> castRangedProxyEntity(sl, caster, paramId, explicitTarget, eye, look);
            case "mod_vfx" -> RealModVfxSkillEngine.castSignatureModBossVfx(sl, caster, explicitTarget, paramId, eye, look);
            case "mod_vfx_entity" -> RealModVfxSkillEngine.castDirectAttackEntity(sl, caster, explicitTarget, paramId, eye, look);
            case "mod_proj" -> castModProjectileEntity(sl, caster, paramId, explicitTarget, eye, look);
            case "summon_ally" -> castSummonAllyEntity(sl, caster, paramId, eye, look);
            case "obliterator_laser" -> "legendary_monsters:the_obliterator".equals(paramId)
                    && RealModVfxSkillEngine.castSignatureModBossVfx(sl, caster, explicitTarget, paramId, eye, look);
            case "guardian_laser" -> castGuardianLaserEntity(sl, caster, paramId, eye, look);
            case "vex_phase", "phase_ghost" -> castVexPhaseEntity(sl, caster);
            case "witch_rain" -> castWitchRainEntity(sl, caster, explicitTarget, eye, look);
            case "ravager_roar" -> castRavagerRoarEntity(sl, caster);
            case "ram_charge" -> castRamChargeEntity(sl, caster, explicitTarget, eye, look);
            case "gorgon_petrify" -> castGorgonPetrifyEntity(sl, caster, eye, look);
            case "hydra_acid" -> "iceandfire:hydra".equals(paramId)
                    && RealModVfxSkillEngine.castSignatureModBossVfx(sl, caster, explicitTarget, paramId, eye, look);
            case "warden_sonic" -> castWardenSonicBoomEntity(sl, caster, explicitTarget, eye, look);
            case "dragon_breath" -> (paramId != null && paramId.startsWith("iceandfire:"))
                    ? RealModVfxSkillEngine.castIafDragonBreath(sl, caster, explicitTarget, paramId, eye, look)
                    : castDragonBreathEntity(sl, caster, paramId, eye, look);
            case "dragon_charge" -> RealModVfxSkillEngine.castIafDragonChargeVolley(sl, caster, explicitTarget, paramId, eye, look);
            case "creeper_blast" -> castCreeperBlastEntity(sl, caster);
            case "enderman_tp" -> castEndermanTeleportEntity(sl, caster, eye, look);
            case "evoker_fangs" -> castEvokerFangsEntity(sl, caster, eye, look);
            case "shulker_bullet" -> castShulkerBulletsEntity(sl, caster, explicitTarget, eye);
            case "wither_skull" -> castWitherSkullEntity(sl, caster, eye, look);
            case "wither_storm_flaming_skull" -> castWitherStormFlamingSkullEntity(sl, caster, paramId, eye, look);
            case "wither_storm_tractor" -> castWitherStormTractorBeamEntity(sl, caster, eye, look);
            case "wither_storm_devour" -> castWitherStormBlockClusterEntity(sl, caster, eye, look);
            case "ghast_fireball" -> castGhastFireballEntity(sl, caster, eye, look);
            case "blaze_fireball" -> castBlazeFireballsEntity(sl, caster, eye, look);
            case "lay_egg" -> castLayEggEntity(sl, caster, eye, look);
            case "snow_volley" -> castSnowVolley(sl, caster, eye, look);
            case "ai_dominate" -> castAiDominate(sl, caster, explicitTarget, eye, look);
            case "voice_mimic" -> {
                EntityConceptRulesHandler.playGraftedSoundAt(sl, caster.getX(), caster.getY() + 1.4, caster.getZ(), paramId);
                sl.gameEvent(caster, GameEvent.NOTE_BLOCK_PLAY, caster.blockPosition());
                yield true;
            }
            case "item_power_cast" -> castMobOrPlayerItemPower(sl, caster, explicitTarget, paramId, eye, look);
            default -> false;
        };
    }

    private static boolean castMobOrPlayerItemPower(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget,
                                                    String itemId, Vec3 eye, Vec3 look) {
        return ItemPowerActivation.cast(sl, caster, itemId, itemId, look);
    }

    public static String extractSkillLabel(String skillSpec) {
        if (skillSpec == null || skillSpec.isEmpty()) {
            return "";
        }
        String[] parts = skillSpec.split("\\|", 3);
        return parts.length >= 3 ? parts[2] : skillSpec;
    }

    private static boolean castLayEggEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        if (caster.isShiftKeyDown()) {
            sl.addFreshEntity(new ItemEntity(sl, caster.getX(), caster.getY() + 0.3, caster.getZ(), new ItemStack(Items.EGG)));
        } else {
            Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
            ThrownEgg egg = new ThrownEgg(sl, caster);
            egg.setPos(eye.x + safeLook.x * 0.8, eye.y + safeLook.y * 0.8, eye.z + safeLook.z * 0.8);
            egg.shoot(safeLook.x, safeLook.y, safeLook.z, 1.6f, 0.0f);
            sl.addFreshEntity(egg);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castEndermanCarry(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null) {
            return false;
        }
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(6.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            ConceptSight.tell(player, Component.literal("👾 请先准星对准 6.5 格内的方块").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        String carried = cap.getCarriedBlockStateId();
        if (carried.isEmpty()) {
            BlockPos pos = hit.getBlockPos();
            if (!player.mayBuild() || !sl.getWorldBorder().isWithinBounds(pos) || !sl.mayInteract(player, pos)) {
                player.displayClientMessage(Component.literal("👾 当前区域受保护或无建造权限").withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            BlockState st = sl.getBlockState(pos);
            if (st.isAir() || st.getDestroySpeed(sl, pos) < 0.0f || sl.getBlockEntity(pos) != null
                    || st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    || st.hasProperty(BlockStateProperties.BED_PART)) {
                ConceptSight.tell(player, Component.literal("👾 该方块不可徒手搬运（基岩/容器/复合方块不可搬）！").withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock());
            if (id == null) {
                return false;
            }
            cap.setCarriedBlockStateId(id.toString());
            sl.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            ConceptKnifeDispatcher.syncSever(player);
            sl.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, 0.3, 0.3, 0.3, 0.08);
            sl.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.2f);
            ConceptSight.tell(player, Component.literal("👾 末影搬起：「" + st.getBlock().getName().getString() + "」（再按 G 原样放下）")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        } else {
            BlockPos placePos = hit.getBlockPos().relative(hit.getDirection());
            if (!player.mayBuild() || !sl.getWorldBorder().isWithinBounds(placePos) || !sl.mayInteract(player, placePos)) {
                player.displayClientMessage(Component.literal("👾 当前区域受保护或无建造权限").withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            if (!sl.getBlockState(placePos).canBeReplaced()) {
                player.displayClientMessage(Component.literal("👾 目标位置已有阻挡方块，无法放下").withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            ResourceLocation id = ResourceLocation.tryParse(carried);
            Block b = id != null ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id).orElse(null) : null;
            if (b == null || b == Blocks.AIR) {
                cap.setCarriedBlockStateId("");
                return false;
            }
            sl.setBlockAndUpdate(placePos, b.defaultBlockState());
            cap.setCarriedBlockStateId("");
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            ConceptKnifeDispatcher.syncSever(player);
            sl.sendParticles(ParticleTypes.PORTAL, placePos.getX() + 0.5, placePos.getY() + 0.5, placePos.getZ() + 0.5, 16, 0.3, 0.3, 0.3, 0.08);
            sl.playSound(null, placePos, b.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0f, 1.0f);
            ConceptSight.tell(player, Component.literal("👾 末影放下：「" + b.getName().getString() + "」")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        }
    }

    public static boolean openPortableVillagerTrade(ServerPlayer sp) {
        return openPortableVillagerTrade(sp, sp);
    }

    public static boolean openPortableVillagerTrade(ServerPlayer sp, LivingEntity host) {
        if (sp == null || host == null) {
            return false;
        }
        CompoundTag offersTag = resolveCapturedVillagerOffers(host);
        if (offersTag.isEmpty() && !hasBioPassiveOrGrafted(host, BIO_VILLAGER_TRADE)) {
            ConceptSight.tell(sp, Component.literal("✦ 未捕获到真实交易配方（需从拥有交易的村民或流浪商人身上切取）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        int xp = resolveCapturedVillagerXp(host);
        int hash = offersTag.hashCode();
        UUID cacheKey = host.getUUID();
        CachedMerchantState state = PORTABLE_MERCHANTS.get(cacheKey);
        if (state == null || state.lastOffersHash != hash) {
            state = new CachedMerchantState();
            state.merchant = new PortableConceptMerchant(sp, host, offersTag, xp, updatedTag -> {
                persistCapturedVillagerOffers(host, updatedTag);
                CachedMerchantState cur = PORTABLE_MERCHANTS.get(cacheKey);
                if (cur != null) {
                    cur.lastOffersHash = updatedTag.hashCode();
                }
            });
            state.lastOffersHash = hash;
            PORTABLE_MERCHANTS.put(cacheKey, state);
        }
        if (state.merchant.getOffers().isEmpty()) {
            ConceptSight.tell(sp, Component.literal("✦ 未捕获到真实交易配方（需从拥有交易的村民或流浪商人身上切取）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        state.merchant.setTradingPlayer(sp);
        state.merchant.openTradingScreen(sp, ConceptSight.canSee(sp)
                ? Component.literal("随身村民交易") : Component.translatable("entity.minecraft.villager"), 5);
        return true;
    }

    private static CompoundTag resolveCapturedVillagerOffers(LivingEntity host) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(host).orElse(null);
        if (cap != null) {
            CompoundTag capOffers = cap.getBorrowedVillagerOffers();
            if (!capOffers.isEmpty()) {
                return capOffers;
            }
        }
        CompoundTag pdOffers = host.getPersistentData().getCompound("abovethememe:" + TAG_VILLAGER_OFFERS);
        if (!pdOffers.isEmpty()) {
            return pdOffers.copy();
        }
        for (EquipmentSlot slot : ALL_EQUIPMENT_SLOTS) {
            ItemStack st = host.getItemBySlot(slot);
            if (st.isEmpty() || !StackData.hasTag(st)) {
                continue;
            }
            ListTag traits = ConceptItemGrafting.getGraftedTraitsTag(st);
            for (int i = 0; i < traits.size(); i++) {
                CompoundTag c = traits.getCompound(i);
                if (BIO_VILLAGER_TRADE.equals(c.getString("keyId")) && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                    CompoundTag pTag = c.getCompound("paperTag");
                    if (pTag.contains(TAG_VILLAGER_OFFERS, Tag.TAG_COMPOUND)) {
                        CompoundTag found = pTag.getCompound(TAG_VILLAGER_OFFERS);
                        if (!found.isEmpty()) {
                            return found.copy();
                        }
                    }
                }
            }
        }
        return new CompoundTag();
    }

    private static int resolveCapturedVillagerXp(LivingEntity host) {
        int pdXp = host.getPersistentData().getInt("abovethememe:" + TAG_VILLAGER_XP);
        if (pdXp > 0) {
            return pdXp;
        }
        for (EquipmentSlot slot : ALL_EQUIPMENT_SLOTS) {
            ItemStack st = host.getItemBySlot(slot);
            if (st.isEmpty() || !StackData.hasTag(st)) {
                continue;
            }
            ListTag traits = ConceptItemGrafting.getGraftedTraitsTag(st);
            for (int i = 0; i < traits.size(); i++) {
                CompoundTag c = traits.getCompound(i);
                if (BIO_VILLAGER_TRADE.equals(c.getString("keyId")) && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                    int xp = c.getCompound("paperTag").getInt(TAG_VILLAGER_XP);
                    if (xp > 0) {
                        return xp;
                    }
                }
            }
        }
        return 0;
    }

    private static void persistCapturedVillagerOffers(LivingEntity host, CompoundTag updatedOffers) {
        if (host == null || updatedOffers == null) {
            return;
        }
        SeveredCapabilityProvider.get(host).ifPresent(cap -> {
            if (!cap.getBorrowedVillagerOffers().isEmpty() || cap.getBorrowedBioPassives().contains(BIO_VILLAGER_TRADE)) {
                cap.setBorrowedVillagerOffers(updatedOffers);
                SeveredCapabilityProvider.syncToPersistentData(host, cap);
                ConceptKnifeDispatcher.syncSever(host);
            }
        });
        if (host.getPersistentData().contains("abovethememe:" + TAG_VILLAGER_OFFERS, Tag.TAG_COMPOUND)) {
            host.getPersistentData().put("abovethememe:" + TAG_VILLAGER_OFFERS, updatedOffers.copy());
        }
        for (EquipmentSlot slot : ALL_EQUIPMENT_SLOTS) {
            ItemStack st = host.getItemBySlot(slot);
            if (st.isEmpty() || !StackData.hasTag(st)) {
                continue;
            }
            ListTag traits = ConceptItemGrafting.getGraftedTraitsTag(st);
            for (int i = 0; i < traits.size(); i++) {
                CompoundTag c = traits.getCompound(i);
                if (BIO_VILLAGER_TRADE.equals(c.getString("keyId")) && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                    CompoundTag pTag = c.getCompound("paperTag");
                    if (pTag.contains(TAG_VILLAGER_OFFERS, Tag.TAG_COMPOUND)) {
                        pTag.put(TAG_VILLAGER_OFFERS, updatedOffers.copy());
                    }
                }
            }
        }
    }

    private static final class PortableConceptMerchant implements Merchant {
        private Player tradingPlayer;
        private final MerchantOffers offers;
        private final int villagerXp;
        @Nullable
        private final java.util.function.Consumer<CompoundTag> onTradePersist;

        PortableConceptMerchant(ServerPlayer owner, LivingEntity host, CompoundTag offersTag, int villagerXp,
                                @Nullable java.util.function.Consumer<CompoundTag> onTradePersist) {
            this.tradingPlayer = owner;
            this.villagerXp = Math.max(0, villagerXp);
            this.onTradePersist = onTradePersist;
            MerchantOffers parsed;
            if (offersTag != null && !offersTag.isEmpty()) {
                try {
                    parsed = com.abovethememe.port.Port.offers(offersTag);
                } catch (Throwable ignored) {
                    parsed = new MerchantOffers();
                }
            } else {
                parsed = new MerchantOffers();
            }
            if (parsed.isEmpty()) {
                parsed = buildDefaultConceptMerchantOffers();
            }
            this.offers = parsed;
        }

        private static MerchantOffers buildDefaultConceptMerchantOffers() {
            MerchantOffers list = new MerchantOffers();
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.WHEAT, 16), new ItemStack(Items.EMERALD, 2), 16, 2, 0.05f));
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.IRON_INGOT, 4), new ItemStack(Items.EMERALD, 2), 16, 4, 0.05f));
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 3), new ItemStack(Items.GOLDEN_CARROT, 8), 16, 6, 0.05f));
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 6), new ItemStack(Items.ENDER_PEARL, 2), 12, 8, 0.05f));
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 10), new ItemStack(Items.GOLDEN_APPLE, 1), 8, 12, 0.05f));
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 16), new ItemStack(Items.EXPERIENCE_BOTTLE, 12), 12, 14, 0.05f));
            list.add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 24), new ItemStack(Items.TOTEM_OF_UNDYING, 1), 3, 25, 0.05f));
            return list;
        }

        @Override
        public void setTradingPlayer(@Nullable Player p) {
            this.tradingPlayer = p;
        }

        @Nullable
        @Override
        public Player getTradingPlayer() {
            return tradingPlayer;
        }

        @Override
        public MerchantOffers getOffers() {
            return offers;
        }

        @Override
        public void overrideOffers(MerchantOffers o) {
        }

        @Override
        public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
            if (onTradePersist != null) {
                onTradePersist.accept(com.abovethememe.port.Port.saveOffers(offers));
            }
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {
        }

        @Override
        public int getVillagerXp() {
            return villagerXp;
        }

        @Override
        public void overrideXp(int xp) {
        }

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public net.minecraft.sounds.SoundEvent getNotifyTradeSound() {
            return SoundEvents.VILLAGER_YES;
        }

        @Override
        public boolean isClientSide() {
            return false;
        }
    }

    public static boolean triggerCowMilk(ServerLevel sl, ServerPlayer actor, LivingEntity host, ItemStack held) {
        long now = sl.getGameTime();
        long cd = host.getPersistentData().getLong(TAG_MILK_CD);
        if (!actor.isCreative() && now < cd) {
            ConceptSight.tell(actor, Component.literal("🥛 产奶冷却中（剩余 " + Math.max(1, (cd - now) / 20) + "s）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (held.is(Items.BUCKET)) {
            if (!actor.isCreative()) {
                host.getPersistentData().putLong(TAG_MILK_CD, now + 200L);
                held.shrink(1);
            }
            List<MobEffect> harmful = new ArrayList<>();
            for (MobEffectInstance eff : actor.getActiveEffects()) {
                if (eff.getEffect().value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
                    harmful.add(eff.getEffect().value());
                }
            }
            harmful.forEach(e -> actor.removeEffect(com.abovethememe.port.Port.effect(e)));
            ItemStack milk = new ItemStack(Items.MILK_BUCKET);
            if (!actor.getInventory().add(milk)) {
                sl.addFreshEntity(new ItemEntity(sl, actor.getX(), actor.getY() + 0.5, actor.getZ(), milk));
            }
            sl.playSound(null, host.blockPosition(), SoundEvents.COW_MILK, SoundSource.PLAYERS, 1.0f, 1.0f);
            ConceptSight.tell(actor, Component.literal("🥛 成功从「" + host.getDisplayName().getString() + "」挤出一桶牛奶！")
                    .withStyle(ChatFormatting.WHITE), true);
            return true;
        }
        if (held.is(Items.BOWL) && (host instanceof MushroomCow || hasBioPassiveOrGrafted(host, BIO_MOOSHROOM_STEW))) {
            if (!actor.isCreative()) {
                host.getPersistentData().putLong(TAG_MILK_CD, now + 200L);
                held.shrink(1);
            }
            ItemStack stew = new ItemStack(Items.MUSHROOM_STEW);
            if (!actor.getInventory().add(stew)) {
                sl.addFreshEntity(new ItemEntity(sl, actor.getX(), actor.getY() + 0.5, actor.getZ(), stew));
            }
            sl.playSound(null, host.blockPosition(), SoundEvents.MOOSHROOM_MILK, SoundSource.PLAYERS, 1.0f, 1.0f);
            ConceptSight.tell(actor, Component.literal("🍄 成功盛出一碗蘑菇煲！").withStyle(ChatFormatting.GOLD), true);
            return true;
        }
        return false;
    }

    private static Item woolItemForDye(DyeColor color) {
        return switch (color) {
            case ORANGE -> Items.ORANGE_WOOL;
            case MAGENTA -> Items.MAGENTA_WOOL;
            case LIGHT_BLUE -> Items.LIGHT_BLUE_WOOL;
            case YELLOW -> Items.YELLOW_WOOL;
            case LIME -> Items.LIME_WOOL;
            case PINK -> Items.PINK_WOOL;
            case GRAY -> Items.GRAY_WOOL;
            case LIGHT_GRAY -> Items.LIGHT_GRAY_WOOL;
            case CYAN -> Items.CYAN_WOOL;
            case PURPLE -> Items.PURPLE_WOOL;
            case BLUE -> Items.BLUE_WOOL;
            case BROWN -> Items.BROWN_WOOL;
            case GREEN -> Items.GREEN_WOOL;
            case RED -> Items.RED_WOOL;
            case BLACK -> Items.BLACK_WOOL;
            default -> Items.WHITE_WOOL;
        };
    }

    public static boolean triggerSheepShear(ServerLevel sl, ServerPlayer actor, LivingEntity host, ItemStack shears) {
        long now = sl.getGameTime();
        long cd = host.getPersistentData().getLong(TAG_WOOL_CD);
        if (now < cd) {
            ConceptSight.tell(actor, Component.literal("✂ 羊毛正在再生中（剩余 " + Math.max(1, (cd - now) / 20) + "s）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        host.getPersistentData().putLong(TAG_WOOL_CD, now + 600L);
        DyeColor color = host instanceof Sheep sheep
                ? sheep.getColor()
                : DyeColor.byName(host.getPersistentData().getString("abovethememe:sheep_wool_color"), DyeColor.WHITE);
        host.getPersistentData().putString("abovethememe:sheep_wool_color", color.getName());
        if (host instanceof Sheep sheep) {
            sheep.setSheared(true);
        }
        int count = 1 + sl.random.nextInt(3);
        sl.addFreshEntity(new ItemEntity(sl, host.getX(), host.getY() + 0.6, host.getZ(), new ItemStack(woolItemForDye(color), count)));
        if (!actor.isCreative() && shears.isDamageableItem()) {
            shears.hurtAndBreak(1, actor, EquipmentSlot.MAINHAND);
        }
        sl.playSound(null, host.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0f, 1.0f);
        ConceptSight.tell(actor, Component.literal("✂ 剪下了 " + count + " 块羊毛！").withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public static boolean triggerPiglinBarter(ServerLevel sl, ServerPlayer actor, LivingEntity host, ItemStack gold) {
        if (!actor.isCreative()) {
            gold.shrink(1);
        }
        try {
            LootTable table = sl.getServer().reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.PIGLIN_BARTERING);
            LootParams params = new LootParams.Builder(sl)
                    .withParameter(LootContextParams.THIS_ENTITY, host)
                    .create(LootContextParamSets.PIGLIN_BARTER);
            List<ItemStack> drops = table.getRandomItems(params);
            for (ItemStack d : drops) {
                if (!d.isEmpty()) {
                    sl.addFreshEntity(new ItemEntity(sl, host.getX(), host.getY() + 0.6, host.getZ(), d));
                }
            }
            if (drops.isEmpty()) {
                sl.addFreshEntity(new ItemEntity(sl, host.getX(), host.getY() + 0.6, host.getZ(), new ItemStack(Items.ENDER_PEARL, 2)));
            }
        } catch (Throwable ignored) {
            sl.addFreshEntity(new ItemEntity(sl, host.getX(), host.getY() + 0.6, host.getZ(), new ItemStack(Items.ENDER_PEARL, 2)));
        }
        sl.playSound(null, host.blockPosition(), SoundEvents.PIGLIN_ADMIRING_ITEM, SoundSource.PLAYERS, 1.0f, 1.1f);
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, host.getX(), host.getY() + 1.0, host.getZ(), 10, 0.35, 0.35, 0.35, 0.05);
        ConceptSight.tell(actor, Component.literal("🪙 猪灵以物易物成交！").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractBioEco(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        LivingEntity target = com.abovethememe.util.EntityUtils.unwrapLiving(event.getTarget());
        if (player == null || target == null || !target.isAlive()) {
            return;
        }
        if (ConceptBladeAttachment.isConceptBlade(player.getMainHandItem())
                || ConceptBladeAttachment.isConceptBlade(player.getOffhandItem())
                || (player.isShiftKeyDown() && ConceptKnifeDispatcher.isConceptOverrideOnlyActive(player))) {
            return;
        }
        ItemStack held = player.getItemInHand(event.getHand());
        boolean hasBowlStew = held.is(Items.BOWL) && hasBioPassiveOrGrafted(target, BIO_MOOSHROOM_STEW);
        boolean blockedCut = (held.is(Items.BUCKET) && hasSeveredBio(target, BIO_COW_MILK))
                || (held.is(Items.BOWL) && target instanceof MushroomCow
                && (hasSeveredBio(target, BIO_MOOSHROOM_STEW) || hasSeveredBio(target, BIO_COW_MILK)))
                || (target instanceof net.minecraft.world.item.trading.Merchant && hasSeveredBio(target, BIO_VILLAGER_TRADE))
                || (held.is(Items.SHEARS) && hasSeveredBio(target, BIO_SHEEP_WOOL))
                || (held.is(Items.GOLD_INGOT) && target instanceof net.minecraft.world.entity.monster.piglin.Piglin
                && hasSeveredBio(target, BIO_PIGLIN_BARTER));
        boolean ecoMatch = event.getHand() == InteractionHand.MAIN_HAND && (
                (held.is(Items.BUCKET) && hasBioPassiveOrGrafted(target, BIO_COW_MILK))
                        || hasBowlStew
                        || (held.is(Items.SHEARS) && hasBioPassiveOrGrafted(target, BIO_SHEEP_WOOL))
                        || (held.is(Items.GOLD_INGOT) && hasBioPassiveOrGrafted(target, BIO_PIGLIN_BARTER))
                        || (held.isEmpty() && hasBioPassiveOrGrafted(target, BIO_VILLAGER_TRADE)));
        if (event.getLevel().isClientSide) {
            if (blockedCut) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            } else if (ecoMatch) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        if (held.is(Items.BUCKET) && hasSeveredBio(target, BIO_COW_MILK)
                || (held.is(Items.BOWL) && target instanceof MushroomCow
                && (hasSeveredBio(target, BIO_MOOSHROOM_STEW) || hasSeveredBio(target, BIO_COW_MILK)))) {
            ConceptSight.tell(sp, Component.literal("✖ 该生物的产奶机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (target instanceof net.minecraft.world.item.trading.Merchant && hasSeveredBio(target, BIO_VILLAGER_TRADE)) {
            ConceptSight.tell(sp, Component.literal("✖ 该村民的交易机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (held.is(Items.SHEARS) && hasSeveredBio(target, BIO_SHEEP_WOOL)) {
            ConceptSight.tell(sp, Component.literal("✖ 该生物的产毛机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (held.is(Items.GOLD_INGOT) && target instanceof net.minecraft.world.entity.monster.piglin.Piglin
                && hasSeveredBio(target, BIO_PIGLIN_BARTER)) {
            ConceptSight.tell(sp, Component.literal("✖ 该猪灵的以物易物机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if ((held.is(Items.BUCKET) && hasBioPassiveOrGrafted(target, BIO_COW_MILK)) || hasBowlStew) {
            if (triggerCowMilk(sl, sp, target, held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
            return;
        }
        if (held.is(Items.SHEARS) && hasBioPassiveOrGrafted(target, BIO_SHEEP_WOOL)) {
            if (triggerSheepShear(sl, sp, target, held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
            return;
        }
        if (held.is(Items.GOLD_INGOT) && hasBioPassiveOrGrafted(target, BIO_PIGLIN_BARTER)) {
            triggerPiglinBarter(sl, sp, target, held);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (held.isEmpty() && hasBioPassiveOrGrafted(target, BIO_VILLAGER_TRADE)) {
            openPortableVillagerTrade(sp, target);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onSelfSneakInteractBioEco(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || player == null
                || !player.isShiftKeyDown() || ConceptKnifeDispatcher.isUsingConceptKnife(player)) {
            return;
        }
        ItemStack held = event.getItemStack();
        boolean matchMilk = held.is(Items.BUCKET) && hasBioPassiveOrGrafted(player, BIO_COW_MILK);
        boolean matchStew = held.is(Items.BOWL) && hasBioPassiveOrGrafted(player, BIO_MOOSHROOM_STEW);
        boolean matchShear = held.is(Items.SHEARS) && hasBioPassiveOrGrafted(player, BIO_SHEEP_WOOL);
        boolean matchBarter = held.is(Items.GOLD_INGOT) && hasBioPassiveOrGrafted(player, BIO_PIGLIN_BARTER);
        if (!matchMilk && !matchStew && !matchShear && !matchBarter) {
            return;
        }
        if (event.getLevel().isClientSide) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        if (matchMilk || matchStew) {
            if (triggerCowMilk(sl, sp, sp, held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
        } else if (matchShear) {
            if (triggerSheepShear(sl, sp, sp, held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
        } else {
            triggerPiglinBarter(sl, sp, sp, held);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean castSummonAllyEntity(ServerLevel sl, LivingEntity caster, String typeStr, Vec3 eye, Vec3 look) {
        if (caster instanceof Mob && caster.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            return false;
        }
        UUID ownerUuid = LivingSkillActivation.ownerOrSelf(caster);
        int capLimit = caster instanceof Player ? 4 : 2;
        long existingAllies = sl.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(32.0),
                m -> m.isAlive() && m.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                        && ownerUuid.equals(m.getPersistentData().getUUID(TAG_ALLIED_OWNER))).size();
        if (existingAllies >= capLimit) {
            if (caster instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("✦ 同化仆从已达上限（最多 4 只）").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        Vec3 spawnPos = eye.add(look.scale(2.5));
        Mob summoned = spawnAlliedMobForLiving(sl, caster, typeStr, spawnPos.x, caster.getY(), spawnPos.z);
        if (summoned != null) {
            sl.playSound(null, summoned.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 1.0f, 1.2f);
            return true;
        }
        return false;
    }

    @Nullable
    public static Mob spawnAlliedMob(ServerLevel sl, Player owner, String entityTypeStr, double x, double y, double z) {
        return spawnAlliedMobForLiving(sl, owner, entityTypeStr, x, y, z);
    }

    @Nullable
    public static Mob spawnAlliedMobForLiving(ServerLevel sl, LivingEntity owner, String entityTypeStr, double x, double y, double z) {
        if (isUnsafeWitherStormInternalEntity(entityTypeStr)) {
            ResourceLocation sickenedRl = ResourceLocation.tryBuild("witherstormmod", "sickened_zombie");
            entityTypeStr = (sickenedRl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(sickenedRl))
                    ? "witherstormmod:sickened_zombie" : "minecraft:wither_skeleton";
        }
        ResourceLocation rl = ResourceLocation.tryParse(entityTypeStr);
        EntityType<?> type = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
        if (type == null) {
            return null;
        }
        try {
            Entity spawned = type.create(sl);
            if (spawned instanceof Mob ally) {
                ally.moveTo(x, y, z, owner.getYRot(), 0.0f);
                var hpAttr = ally.getAttribute(Attributes.MAX_HEALTH);
                if (hpAttr != null && hpAttr.getBaseValue() > 80.0) {
                    hpAttr.setBaseValue(80.0);
                    ally.setHealth(80.0f);
                }
                ally.getPersistentData().putUUID(TAG_ALLIED_OWNER, LivingSkillActivation.ownerOrSelf(owner));
                ally.getPersistentData().putLong(TAG_ALLIED_EXPIRE, sl.getGameTime() + 1800L);
                ally.setCustomName(Component.literal("✦ [同化仆从] " + ally.getType().getDescription().getString())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                ally.setCustomNameVisible(true);
                if (!sl.addFreshEntity(ally)) {
                    ally.discard();
                    return null;
                }
                sl.sendParticles(ParticleTypes.WITCH, x, y + 0.8, z, 20, 0.4, 0.5, 0.4, 0.08);
                return ally;
            } else if (spawned != null) {
                spawned.discard();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isHitByBeamRay(LivingEntity target, Vec3 eye, Vec3 dir,
                                          double maxDist, double minDot, double inflateRadius) {
        if (target.getBoundingBox().inflate(inflateRadius).clip(eye, eye.add(dir.scale(maxDist))).isPresent()) {
            return true;
        }
        Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
        double len = to.length();
        return len > 1e-4 && len <= maxDist && to.scale(1.0 / len).dot(dir) > minDot;
    }

    private static boolean castGuardianLaserEntity(ServerLevel sl, LivingEntity caster, String typeId, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        boolean isElder = "minecraft:elder_guardian".equals(typeId) || caster instanceof ElderGuardian;
        double range = 20.0;
        LivingEntity aimed = findAimedLivingEntityThroughWalls(sl, caster, range, eye, safeLook);
        Vec3 end = eye.add(safeLook.scale(range));
        List<LivingEntity> hitTargets = new ArrayList<>();
        for (Entity raw : sl.getEntities(caster, caster.getBoundingBox().expandTowards(safeLook.scale(range)).inflate(1.5),
                e -> e != caster && e.isAlive())) {
            LivingEntity cand = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (cand == null || cand == caster || !cand.isAlive() || isAlliedTo(cand, caster)
                    || (caster instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, cand))) {
                continue;
            }
            if (raw.getBoundingBox().inflate(0.9).clip(eye, end).isPresent() && !hitTargets.contains(cand)) {
                hitTargets.add(cand);
            }
        }
        if (aimed != null && aimed.isAlive() && !isAlliedTo(aimed, caster) && !hitTargets.contains(aimed)
                && (!(caster instanceof ServerPlayer sp) || ConceptKnifeDispatcher.canPlayerConceptAttack(sp, aimed))) {
            hitTargets.add(aimed);
        }
        if (hitTargets.isEmpty()) {
            if (caster instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("🎯 20 格内未瞄准有效目标").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        LivingEntity beamFocus = aimed != null ? aimed : hitTargets.get(0);
        Vec3 aimCenter = beamFocus.position().add(0.0, beamFocus.getBbHeight() * 0.5, 0.0);
        Vec3 laserStart = eye.add(safeLook.scale(0.6)).add(0.0, -0.15, 0.0);
        Vec3 laserDelta = aimCenter.subtract(laserStart);
        double laserLen = Math.max(1.0, Math.min(20.0, laserDelta.length()));
        Vec3 laserDir = laserDelta.lengthSqr() > 1e-4 ? laserDelta.normalize() : safeLook;
        ModNetwork.sendToTracking(caster, new ConceptSlashPacket(
                laserStart.x, laserStart.y, laserStart.z,
                (float) laserDir.x, (float) laserDir.y, (float) laserDir.z,
                0.0f, 1.0f, 0.0f,
                (float) laserLen, isElder ? 0xFFFF8844 : 0xFF44FFEE, ConceptSlashPacket.STYLE_GUARDIAN_LASER));
        if (isElder) {
            sl.playSound(null, caster.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 1.0f, 1.0f);
            for (ServerPlayer nearbyPlayer : sl.getPlayers(p -> p != caster && p.isAlive()
                    && p.distanceToSqr(caster) <= 2500.0 && !isAlliedTo(p, caster)
                    && (!(caster instanceof ServerPlayer spCaster) || ConceptKnifeDispatcher.canPlayerConceptAttack(spCaster, p)))) {
                nearbyPlayer.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 6000, 2));
            }
        } else {
            sl.playSound(null, caster.blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        for (LivingEntity hit : hitTargets) {
            hit.hurt(sl.damageSources().indirectMagic(caster, caster), 14.0f);
            hit.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, isElder ? 6000 : 200, isElder ? 2 : 1));
        }
        return true;
    }

    public static boolean castVexPhase(ServerLevel sl, LivingEntity caster) {
        return castVexPhaseEntity(sl, caster);
    }

    private static boolean castVexPhaseEntity(ServerLevel sl, LivingEntity caster) {
        SeveredCapabilityProvider.get(caster).ifPresent(cap -> {
            cap.setPhaseWalkTicks(80);
            SeveredCapabilityProvider.syncToPersistentData(caster, cap);
            ConceptKnifeDispatcher.syncSever(caster);
        });
        caster.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, true, false));
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1, true, false));
        Vec3 rawLook = caster.getLookAngle();
        Vec3 h = new Vec3(rawLook.x, 0.0, rawLook.z);
        if (h.lengthSqr() > 1e-4) {
            h = h.normalize();
            for (double d : new double[]{3.0, 2.2, 1.5}) {
                Vec3 dest = caster.position().add(h.scale(d));
                BlockPos bp = BlockPos.containing(dest);
                if (sl.getWorldBorder().isWithinBounds(bp)
                        && sl.getBlockState(bp).getCollisionShape(sl, bp).isEmpty()
                        && sl.getBlockState(bp.above()).getCollisionShape(sl, bp.above()).isEmpty()) {
                    caster.teleportTo(dest.x, caster.getY(), dest.z);
                    break;
                }
            }
        }
        sl.sendParticles(ParticleTypes.SOUL, caster.getX(), caster.getY() + 1.0, caster.getZ(), 18, 0.35, 0.5, 0.35, 0.04);
        sl.playSound(null, caster.blockPosition(), SoundEvents.VEX_CHARGE, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castWitchRainEntity(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        LivingEntity aimed = explicitTarget != null && explicitTarget.isAlive()
                ? explicitTarget : findAimedLivingEntity(sl, caster, 24.0, eye, safeLook);
        Vec3 sp = eye.add(safeLook.scale(0.9));
        Vec3 aimPoint = RealModVfxSkillEngine.resolveAimTargetPoint(sl, caster, aimed, eye, safeLook, 24.0);
        Vec3 aimDir = RealModVfxSkillEngine.computeAimedDirection(sp, aimPoint, safeLook);
        Vec3 right = safeLook.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) {
            right = new Vec3(1, 0, 0);
        } else {
            right = right.normalize();
        }
        Potion primary = Potions.POISON.value();
        if (aimed != null && aimed.isInvertedHealAndHarm()) {
            primary = Potions.HEALING.value();
        }
        Potion[] volley = new Potion[]{primary, Potions.HARMING.value(), Potions.SLOWNESS.value()};
        for (int i = -1; i <= 1; i++) {
            ThrownPotion tp = new ThrownPotion(sl, caster);
            tp.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), volley[i + 1]));
            Vec3 offset = right.scale(i * 0.35);
            tp.setPos(sp.x + offset.x, sp.y, sp.z + offset.z);
            Vec3 dir = aimDir.add(right.scale(i * 0.08)).add(0, 0.08, 0).normalize();
            tp.shoot(dir.x, dir.y, dir.z, 1.15f, 3.0f);
            sl.addFreshEntity(tp);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.WITCH_THROW, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castRavagerRoarEntity(ServerLevel sl, LivingEntity caster) {
        sl.sendParticles(ParticleTypes.POOF, caster.getX(), caster.getY() + 0.5, caster.getZ(), 24, 2.0, 0.6, 2.0, 0.10);
        sl.playSound(null, caster.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.4f, 1.0f);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(8.0),
                t -> t != caster && t.isAlive() && !isAlliedTo(t, caster))) {
            if (caster instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e)) {
                continue;
            }
            e.hurt(sl.damageSources().mobAttack(caster), 12.0f);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 1));
            Vec3 delta = e.position().subtract(caster.position());
            Vec3 push = delta.lengthSqr() > 1e-4 ? delta.normalize().scale(2.4) : new Vec3(1.0, 0.0, 0.0);
            e.push(push.x, 0.55, push.z);
            e.hurtMarked = true;
        }
        return true;
    }

    public static boolean castSnowVolley(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        Vec3 right = safeLook.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) {
            right = new Vec3(1, 0, 0);
        } else {
            right = right.normalize();
        }
        for (int i = -1; i <= 1; i++) {
            Snowball sb = new Snowball(sl, caster);
            Vec3 sp = eye.add(safeLook.scale(0.8)).add(right.scale(i * 0.25));
            sb.setPos(sp.x, sp.y, sp.z);
            Vec3 dir = safeLook.add(right.scale(i * 0.09)).normalize();
            sb.shoot(dir.x, dir.y, dir.z, 1.6f, 1.5f);
            sl.addFreshEntity(sb);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    public static boolean castAiDominate(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        return castAiDominate(sl, caster, findAimedLivingEntity(sl, caster, 24.0, eye, look), eye, look);
    }

    public static boolean castAiDominate(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        LivingEntity aimed = explicitTarget != null && explicitTarget.isAlive()
                ? explicitTarget : findAimedLivingEntity(sl, caster, 24.0, eye, safeLook);
        int affected = 0;
        if (aimed != null && aimed.isAlive() && aimed != caster && !isAlliedTo(aimed, caster)
                && (!(caster instanceof ServerPlayer sp) || ConceptKnifeDispatcher.canPlayerConceptAttack(sp, aimed))) {
            for (Mob m : sl.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(24.0),
                    t -> t != caster && t != aimed && t.isAlive() && !isAlliedTo(t, caster))) {
                m.setTarget(aimed);
                m.setLastHurtByMob(aimed);
                affected++;
            }
            if (caster instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("✦ [AI 仇恨支配] 令 " + affected + " 只生物集火「" + aimed.getDisplayName().getString() + "」！")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
        } else {
            for (Mob m : sl.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(20.0),
                    t -> t != caster && t.isAlive())) {
                if (caster.equals(m.getTarget())) {
                    m.setTarget(null);
                    m.getNavigation().stop();
                    affected++;
                }
            }
            if (caster instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("✦ [AI 仇恨支配] 清除了 " + affected + " 只生物对你的仇恨锁定！")
                        .withStyle(ChatFormatting.AQUA), true);
            }
        }
        sl.sendParticles(ParticleTypes.ENCHANT, caster.getX(), caster.getY() + 1.2, caster.getZ(), 24, 0.8, 0.8, 0.8, 0.3);
        sl.playSound(null, caster.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.2f);
        return true;
    }

    private static boolean castRamChargeEntity(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        caster.setDeltaMovement(safeLook.x * 1.45, Math.max(0.20, safeLook.y * 0.6 + 0.20), safeLook.z * 1.45);
        caster.hurtMarked = true;
        sl.playSound(null, caster.blockPosition(), SoundEvents.GOAT_RAM_IMPACT, SoundSource.PLAYERS, 1.2f, 1.0f);
        LivingEntity target = explicitTarget != null && explicitTarget.isAlive() && !isAlliedTo(explicitTarget, caster)
                && explicitTarget.distanceToSqr(caster) <= 36.0
                ? explicitTarget : findAimedLivingEntity(sl, caster, 6.0, eye, safeLook);
        if (target != null && target.isAlive() && !isAlliedTo(target, caster)) {
            target.hurt(sl.damageSources().mobAttack(caster), 4.0f);
            target.push(safeLook.x * 2.0, 0.4, safeLook.z * 2.0);
            target.hurtMarked = true;
        }
        return true;
    }

    private static boolean castGorgonPetrifyEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        if (!RealModVfxSkillEngine.playIafDragonSound(sl, caster, "GORGON_PETRIFY", 1.2f, 1.0f)) {
            RealModVfxSkillEngine.playIafDragonSound(sl, caster, "GORGON_ATTACK", 1.2f, 1.0f);
        }
        java.lang.reflect.Method buildStatue = null;
        if (net.neoforged.fml.ModList.get().isLoaded("iceandfire")) {
            try {
                Class<?> statueCls = Class.forName("com.github.alexthe666.iceandfire.entity.EntityStoneStatue");
                buildStatue = statueCls.getMethod("buildStatueEntity", LivingEntity.class);
            } catch (Throwable ignored) {
            }
        }
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().expandTowards(safeLook.scale(16.0)).inflate(2.0),
                t -> t != caster && t.isAlive() && !isAlliedTo(t, caster))) {
            if ((!(caster instanceof ServerPlayer sp) || ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))
                    && isHitByBeamRay(e, eye, safeLook, 16.5, 0.80, 0.65)) {
                if (buildStatue != null
                        && !(e instanceof Player)
                        && !com.abovethememe.core.sin.SinScoreTracker.isBossEntity(e)
                        && !e.isMultipartEntity()
                        && !e.getClass().getName().contains("StoneStatue")) {
                    try {
                        Object raw = buildStatue.invoke(null, e);
                        if (raw instanceof LivingEntity statue) {
                            statue.absMoveTo(e.getX(), e.getY(), e.getZ(), e.getYRot(), e.getXRot());
                            if (sl.addFreshEntity(statue)) {
                                e.discard();
                                continue;
                            }
                            statue.discard();
                        }
                    } catch (Throwable ignored) {
                    }
                }
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                RealModVfxSkillEngine.playIafDragonSound(sl, caster, "GORGON_ATTACK", 1.1f, 1.0f);
                e.hurt(sl.damageSources().indirectMagic(caster, caster), 6.0f);
            }
        }
        return true;
    }

    private static boolean castRangedProxyEntity(ServerLevel sl, LivingEntity caster, String entityTypeId,
                                                 @Nullable LivingEntity explicitTarget, Vec3 eye, Vec3 look) {
        if (isUnsafeWitherStormInternalEntity(entityTypeId)) {
            return castWitherStormFlamingSkullEntity(sl, caster, "witherstormmod:flaming_wither_skull", eye, look);
        }
        ResourceLocation rl = ResourceLocation.tryParse(NativeRangedAttack.sourceId(entityTypeId));
        EntityType<?> type = rl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(rl)
                ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
        if (type == null) {
            return false;
        }
        Entity created = null;
        Zombie dummyTarget = new Zombie(EntityType.ZOMBIE, sl);
        try {
            created = type.create(sl);
            if (!(created instanceof Mob proxy) || !(proxy instanceof RangedAttackMob ram)
                    || proxy.getType() != type || proxy.isAddedToLevel() || !NativeRangedAttack.prepare(proxy, entityTypeId)) return false;
            LivingEntity aimed = explicitTarget != null ? explicitTarget : findAimedLivingEntity(sl, caster, 48.0, eye, look);
            UUID owner = LivingSkillActivation.ownerOrSelf(caster);
            if (aimed != null && (!LivingSkillActivation.validTarget(sl, caster, aimed)
                    || LivingSkillActivation.protectedByOwner(caster, aimed, owner)
                    || caster.isAlliedTo(aimed) || !caster.hasLineOfSight(aimed))) return false;
            proxy.getPersistentData().putUUID(TAG_ALLIED_OWNER, owner);
            Vec3 aimPoint = aimed != null
                    ? aimed.getBoundingBox().getCenter()
                    : RealModVfxSkillEngine.resolveAimTargetPoint(sl, caster, null, eye, look, 48.0);
            dummyTarget.setPos(aimPoint.x, aimPoint.y - 1.0, aimPoint.z);
            LivingEntity attackTarget = aimed != null ? aimed : dummyTarget;

            equipRangedProxyWeapon(proxy);
            Vec3 dir = RealModVfxSkillEngine.computeAimedDirection(eye, aimPoint, look);
            Vec3 muzzle = eye.add(dir.scale(.9));
            if (sl.clip(new ClipContext(eye, muzzle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    caster)).getType() == HitResult.Type.BLOCK) muzzle = eye;
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(dir.y, Math.hypot(dir.x, dir.z)));
            proxy.moveTo(muzzle.x, muzzle.y - proxy.getEyeHeight(), muzzle.z, yaw, pitch);
            proxy.setYHeadRot(yaw);
            proxy.setYBodyRot(yaw);
            proxy.setTarget(attackTarget);
            if (proxy.getTarget() != attackTarget) return false;

            // The native attack determines launch points, spread, speed and acceleration. Correct
            // only its owner during join, before a client starts tracking the projectile.
            RangedProxyShots previous = CAPTURED_PROJECTILES.get();
            RangedProxyShots capture = new RangedProxyShots(proxy, caster, new ArrayList<>());
            CAPTURED_PROJECTILES.set(capture);
            try {
                ram.performRangedAttack(attackTarget, 1.0f);
            } finally {
                if (previous == null) CAPTURED_PROJECTILES.remove();
                else CAPTURED_PROJECTILES.set(previous);
            }
            // Zero emissions, canceled events and animation-only hooks must not spawn guessed substitutes.
            return capture.shots().stream().anyMatch(e -> e.isAddedToLevel() && !e.isRemoved());
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.debug("Cannot perform ranged attack for {}", entityTypeId, ex);
        } finally {
            safeDiscard(created);
            safeDiscard(dummyTarget);
        }
        return false;
    }

    private static void equipRangedProxyWeapon(Mob proxy) {
        if (proxy instanceof CrossbowAttackMob) {
            ItemStack crossbow = new ItemStack(Items.CROSSBOW);
            crossbow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.of(new ItemStack(Items.ARROW)));
            ListTag charged = new ListTag();
            charged.add(StackData.save(new ItemStack(Items.ARROW), new CompoundTag()));
            StackData.getOrCreateTag(crossbow).put("ChargedProjectiles", charged);
            proxy.setItemSlot(EquipmentSlot.MAINHAND, crossbow);
        } else if (proxy instanceof AbstractSkeleton) {
            proxy.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        } else if (proxy instanceof Drowned) {
            proxy.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        }
    }

    private static boolean castModProjectileEntity(ServerLevel sl, LivingEntity caster, String projTypeId,
                                                   @Nullable LivingEntity explicitTarget, Vec3 eye, Vec3 look) {
        if ("witherstormmod:block_cluster".equals(projTypeId)) {
            return castWitherStormBlockClusterEntity(sl, caster, eye, look);
        }
        if ("witherstormmod:flaming_wither_skull".equals(projTypeId)
                || "witherstormmod:blue_flaming_wither_skull".equals(projTypeId)) {
            return castWitherStormFlamingSkullEntity(sl, caster, projTypeId, eye, look);
        }
        if (isUnsafeWitherStormInternalEntity(projTypeId)) {
            return castWitherStormFlamingSkullEntity(sl, caster, "witherstormmod:flaming_wither_skull", eye, look);
        }
        ResourceLocation rl = ResourceLocation.tryParse(projTypeId);
        EntityType<?> type = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
        if (type != null) {
            try {
                Vec3 spawnPos = new Vec3(eye.x + look.x * 1.3, eye.y + look.y * 1.3 - 0.1, eye.z + look.z * 1.3);
                LivingEntity aimed = explicitTarget != null && explicitTarget.isAlive()
                        ? explicitTarget : findAimedLivingEntity(sl, caster, 48.0, eye, look);
                Vec3 aimTarget = RealModVfxSkillEngine.resolveAimTargetPoint(sl, caster, aimed, eye, look, 48.0);
                Vec3 aimDir = RealModVfxSkillEngine.computeAimedDirection(spawnPos, aimTarget, look);
                boolean viaRealEngine = false;
                Entity projEnt = RealModVfxSkillEngine.instantiateAttackEntity(
                        sl, type, caster, aimed, spawnPos, aimDir, 14.0f, 60, 0, false);
                if (projEnt != null) {
                    viaRealEngine = true;
                } else {
                    projEnt = instantiateModProjectile(sl, type, caster, spawnPos, aimDir);
                }
                if (projEnt != null) {
                    if (projEnt instanceof LivingEntity) {
                        projEnt.discard();
                        projEnt = null;
                    }
                }
                if (projEnt != null) {
                    if (projEnt.position().lengthSqr() < 1e-4) {
                        projEnt.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                    }
                    if (projEnt instanceof AbstractHurtingProjectile hurting) {
                        hurting.setOwner(caster);
                        hurting.accelerationPower = 0.10;
                        hurting.setDeltaMovement(aimDir.scale(1.85));
                    } else if (projEnt instanceof Projectile proj) {
                        proj.setOwner(caster);
                        if (proj instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                        proj.shoot(aimDir.x, aimDir.y, aimDir.z, 1.85f, 0.0f);
                        proj.hurtMarked = true;
                    } else if (!viaRealEngine) {
                        Vec3 snapped = snapGroundSafe(sl, caster, aimTarget);
                        projEnt.setPos(snapped.x, snapped.y, snapped.z);
                        projEnt.setYRot(caster.getYRot());
                        projEnt.setXRot(caster.getXRot());
                        projEnt.hurtMarked = true;
                        trySetReflectiveOwner(projEnt, caster);
                        trySetReflectiveTarget(projEnt, aimed);
                    }
                    RealModVfxSkillEngine.tagIfIafRestrictedProjectile(projEnt, caster, rl, 14.0f);
                    sl.addFreshEntity(projEnt);
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    @Nullable
    private static Entity instantiateModProjectile(ServerLevel sl, EntityType<?> type, LivingEntity caster, Vec3 spawnPos, Vec3 look) {
        Entity bare = com.abovethememe.util.EntityFactory.create(type,sl);
        if (bare == null) {
            return null;
        }
        if (bare instanceof LivingEntity) {
            bare.discard();
            return null;
        }
        Class<?> cls = bare.getClass();
        if (java.lang.reflect.Modifier.isAbstract(cls.getModifiers())) {
            return bare;
        }
        try {
            java.lang.reflect.Constructor<?>[] ctors = cls.getConstructors();
            // Priority 1: (Level, LivingEntity, double, double, double) e.g. HurtingProjectile subclasses
            for (var c : ctors) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 5 && p[0].isAssignableFrom(Level.class) && p[1].isAssignableFrom(caster.getClass())
                        && p[2] == double.class && p[3] == double.class && p[4] == double.class) {
                    try {
                        Entity rich = (Entity) c.newInstance(sl, caster, look.x, look.y, look.z);
                        bare.discard();
                        return rich;
                    } catch (Throwable ignored) {
                    }
                }
            }
            // Priority 2: (EntityType, LivingEntity, double, double, double, Level)
            for (var c : ctors) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 6 && p[0].isAssignableFrom(EntityType.class) && p[1].isAssignableFrom(caster.getClass())
                        && p[2] == double.class && p[3] == double.class && p[4] == double.class
                        && p[5].isAssignableFrom(Level.class)) {
                    try {
                        Entity rich = (Entity) c.newInstance(type, caster, look.x, look.y, look.z, sl);
                        bare.discard();
                        return rich;
                    } catch (Throwable ignored) {
                    }
                }
            }
            // Priority 3: (Level, LivingEntity)
            for (var c : ctors) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 2 && p[0].isAssignableFrom(Level.class) && p[1].isAssignableFrom(caster.getClass())) {
                    try {
                        Entity rich = (Entity) c.newInstance(sl, caster);
                        bare.discard();
                        return rich;
                    } catch (Throwable ignored) {
                    }
                }
            }
            // Priority 4: (EntityType, LivingEntity, Level) or (EntityType, Level, LivingEntity)
            for (var c : ctors) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 3 && p[0].isAssignableFrom(EntityType.class)
                        && p[1].isAssignableFrom(caster.getClass()) && p[2].isAssignableFrom(Level.class)) {
                    try {
                        Entity rich = (Entity) c.newInstance(type, caster, sl);
                        bare.discard();
                        return rich;
                    } catch (Throwable ignored) {
                    }
                } else if (p.length == 3 && p[0].isAssignableFrom(EntityType.class)
                        && p[1].isAssignableFrom(Level.class) && p[2].isAssignableFrom(caster.getClass())) {
                    try {
                        Entity rich = (Entity) c.newInstance(type, sl, caster);
                        bare.discard();
                        return rich;
                    } catch (Throwable ignored) {
                    }
                }
            }
            // Priority 5: (Level, double, double, double)
            for (var c : ctors) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 4 && p[0].isAssignableFrom(Level.class)
                        && p[1] == double.class && p[2] == double.class && p[3] == double.class) {
                    try {
                        Entity rich = (Entity) c.newInstance(sl, spawnPos.x, spawnPos.y, spawnPos.z);
                        bare.discard();
                        return rich;
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return bare;
    }

    private static void trySetReflectiveOwner(Entity entity, LivingEntity owner) {
        for (String methodName : List.of("setOwner", "setCaster", "setShooter", "setOwnerUUID", "setCasterUUID", "m_5602_")) {
            for (java.lang.reflect.Method m : entity.getClass().getMethods()) {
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
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private static void trySetReflectiveTarget(Entity entity, @Nullable LivingEntity target) {
        if (target == null) {
            return;
        }
        for (String methodName : List.of("setTarget", "setTargetEntity", "setTargetUUID")) {
            for (java.lang.reflect.Method m : entity.getClass().getMethods()) {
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
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private static boolean castWitherStormFlamingSkullEntity(ServerLevel sl, LivingEntity caster, String preferredId, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        ResourceLocation flameRl = ResourceLocation.tryParse(preferredId != null && !preferredId.isEmpty()
                ? preferredId : "witherstormmod:flaming_wither_skull");
        ResourceLocation blueRl = ResourceLocation.tryBuild("witherstormmod", "blue_flaming_wither_skull");
        EntityType<?> flameType = flameRl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(flameRl).orElse(null) : null;
        EntityType<?> blueType = blueRl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(blueRl).orElse(null) : null;
        Vec3 right = safeLook.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) {
            right = new Vec3(1, 0, 0);
        }
        right = right.normalize();
        double[] offsets = {-0.24, -0.12, 0.0, 0.12, 0.24};
        int spawned = 0;
        for (int i = 0; i < offsets.length; i++) {
            Vec3 rawDir = safeLook.add(right.scale(offsets[i]));
            Vec3 dir = rawDir.lengthSqr() > 1e-6 ? rawDir.normalize() : safeLook;
            if (!Double.isFinite(dir.x) || !Double.isFinite(dir.y) || !Double.isFinite(dir.z)) {
                continue;
            }
            EntityType<?> chosen = ((i % 2 == 0) && blueType != null) ? blueType : flameType;
            double sx = eye.x + dir.x * 2.1;
            double sy = eye.y + dir.y * 2.1;
            double sz = eye.z + dir.z * 2.1;
            boolean launchedMod = false;
            Entity ent = null;
            try {
                if (chosen != null) {
                    Entity probe = chosen.create(sl);
                    if (probe != null) {
                        try {
                            var ctor = probe.getClass().getConstructor(EntityType.class, Level.class, LivingEntity.class,
                                    double.class, double.class, double.class);
                            safeDiscard(probe);
                            ent = (Entity) ctor.newInstance(chosen, sl, caster, dir.x, dir.y, dir.z);
                        } catch (Throwable ctorIgnored) {
                            ent = probe;
                        }
                    }
                }
                if (ent instanceof AbstractHurtingProjectile hurting) {
                    hurting.setOwner(caster);
                    hurting.setPos(sx, sy, sz);
                    hurting.accelerationPower = 0.15;
                    hurting.setDeltaMovement(dir.scale(1.65));
                    hurting.hurtMarked = true;
                    if (sl.addFreshEntity(hurting)) {
                        spawned++;
                        launchedMod = true;
                    }
                } else {
                    safeDiscard(ent);
                }
            } catch (Throwable ignored) {
                safeDiscard(ent);
            }
            if (!launchedMod && !net.neoforged.fml.ModList.get().isLoaded("witherstormmod")) {
                WitherSkull skull = new WitherSkull(sl, caster, dir);
                skull.setPos(sx, sy, sz);
                skull.setDangerous(i == 2);
                sl.addFreshEntity(skull);
                spawned++;
            }
        }
        SoundEvent shootSfx = resolveWitherStormSound("WITHER_STORM_SHOOT", "wither_storm_shoot", SoundEvents.WITHER_SHOOT);
        sl.playSound(null, caster.blockPosition(), shootSfx, SoundSource.PLAYERS, 1.3f, 0.85f);
        return spawned > 0;
    }

    private static Vec3 snapGroundSafe(ServerLevel sl, LivingEntity caster, Vec3 p) {
        BlockHitResult hit = sl.clip(new ClipContext(
                new Vec3(p.x, p.y + 4.0, p.z),
                new Vec3(p.x, p.y - 8.0, p.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : p;
    }

    private static DamageSource createWitherDamageSource(ServerLevel sl, @Nullable LivingEntity attacker) {
        return new DamageSource(sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamageTypes.WITHER), attacker);
    }

    private static void applyWitherSicknessOrWither(LivingEntity target, @Nullable MobEffect wsSick, int ticks) {
        if (wsSick != null) {
            target.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(wsSick), Math.max(ticks, 170), 7));
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, ticks, 1));
        }
    }

    private static void applyTentaclePullKnockback(LivingEntity attacker, LivingEntity target, double horiz, double up) {
        Vec3 pull = attacker.position().subtract(target.position());
        if (pull.lengthSqr() > 1e-4) {
            Vec3 norm = pull.normalize().scale(horiz);
            if (Double.isFinite(norm.x) && Double.isFinite(norm.z)) {
                target.push(norm.x, up, norm.z);
                target.hurtMarked = true;
            }
        }
    }

    private static SoundEvent resolveWitherStormSound(String fieldName, String soundPath, SoundEvent fallback) {
        try {
            Class<?> cls = Class.forName("nonamecrackers2.witherstormmod.common.init.WitherStormModSoundEvents");
            Object regObj = cls.getField(fieldName).get(null);
            if (regObj != null) {
                Object val = regObj.getClass().getMethod("get").invoke(regObj);
                if (val instanceof SoundEvent se) {
                    return se;
                }
            }
        } catch (Throwable ignored) {
        }
        ResourceLocation rl = ResourceLocation.tryBuild("witherstormmod", soundPath);
        SoundEvent se = rl != null ? net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(rl) : null;
        return se != null ? se : fallback;
    }

    private static void sendTractorBeamPacket(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 safeLook) {
        Vec3 beamOrigin = eye.add(safeLook.scale(1.05)).add(0.0, -0.24, 0.0);
        BlockHitResult wallHit = sl.clip(new ClipContext(
                beamOrigin, beamOrigin.add(safeLook.scale(28.0)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        float clippedLen = wallHit.getType() == HitResult.Type.BLOCK
                ? (float) Math.max(0.8, Math.min(28.0, wallHit.getLocation().distanceTo(beamOrigin)))
                : 28.0f;
        ModNetwork.sendToTracking(caster, new ConceptSlashPacket(
                beamOrigin.x, beamOrigin.y, beamOrigin.z,
                (float) safeLook.x, (float) safeLook.y, (float) safeLook.z,
                0.0f, 1.0f, 0.0f,
                clippedLen, 0xFFB040FF, ConceptSlashPacket.STYLE_WITHER_TRACTOR_BEAM));
    }

    private static boolean castWitherStormTractorBeamEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        SoundEvent activateSound = resolveWitherStormSound(
                "WITHER_STORM_TRACTOR_BEAM_ACTIVATES", "wither_storm_tractor_beam_activate", SoundEvents.BEACON_ACTIVATE);
        sl.playSound(null, caster.blockPosition(), activateSound, SoundSource.PLAYERS, 1.3f, 0.85f);
        sendTractorBeamPacket(sl, caster, eye, safeLook);
        if (caster.isShiftKeyDown()) {
            ACTIVE_TRACTOR_BEAMS.remove(caster.getUUID());
            for (Entity e : sl.getEntities(caster, caster.getBoundingBox().expandTowards(safeLook.scale(22.0)).inflate(5.0),
                    t -> t != caster && t.isAlive() && t instanceof LivingEntity)) {
                LivingEntity le = com.abovethememe.util.EntityUtils.unwrapLiving(e);
                if (le == null || le == caster || isAlliedTo(le, caster)
                        || (caster instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, le))) {
                    continue;
                }
                Vec3 center = le.position().add(0.0, le.getBbHeight() * 0.5, 0.0);
                Vec3 to = center.subtract(eye);
                double dist = to.length();
                if (dist > 22.0 || (dist > 1.2 && to.normalize().dot(safeLook) < 0.58)) {
                    continue;
                }
                Vec3 flingDir = dist > 1e-4 ? to.normalize() : safeLook;
                le.push(flingDir.x * 1.65, 1.15, flingDir.z * 1.65);
                le.hurtMarked = true;
                le.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 80, 1));
                IN_NATIVE_PROXY.set(true);
                try {
                    le.hurt(createWitherDamageSource(sl, caster), 10.0f);
                } finally {
                    IN_NATIVE_PROXY.set(false);
                }
            }
            return true;
        }
        ACTIVE_TRACTOR_BEAMS.put(caster.getUUID(), new ActiveTractorBeam(sl.dimension(), 40));
        tickTractorBeamStep(sl, caster, true);
        return true;
    }

    private static void tickTractorBeamStep(ServerLevel sl, LivingEntity caster, boolean applyCrush) {
        Vec3 eye = caster.getEyePosition();
        Vec3 rawLook = caster.getLookAngle();
        Vec3 safeLook = rawLook.lengthSqr() > 1e-6 ? rawLook.normalize() : new Vec3(0, 0, 1);
        Vec3 focal = eye.add(safeLook.scale(3.5));
        MobEffect wsSick = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.tryBuild("witherstormmod", "wither_sickness"));
        for (Entity e : sl.getEntities(caster, caster.getBoundingBox().expandTowards(safeLook.scale(28.0)).inflate(6.0),
                t -> t != caster && t.isAlive()
                        && !(t instanceof net.neoforged.neoforge.entity.PartEntity<?>)
                        && (t instanceof LivingEntity || t instanceof Projectile || t instanceof ItemEntity))) {
            ResourceLocation eid = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
            if (eid != null && isUnsafeWitherStormInternalEntity(eid.toString())) {
                continue;
            }
            if (e instanceof LivingEntity le && isAlliedTo(le, caster)) {
                continue;
            }
            Vec3 center = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
            Vec3 to = center.subtract(eye);
            double dist = to.length();
            if (dist > 28.0) {
                continue;
            }
            if (dist > 1.2 && to.normalize().dot(safeLook) < 0.62) {
                continue;
            }
            Vec3 diff = focal.subtract(center);
            Vec3 pull = diff.lengthSqr() > 0.25
                    ? diff.normalize().scale(0.68).add(0.0, 0.14, 0.0)
                    : new Vec3(0.0, 0.08, 0.0);
            if (Double.isFinite(pull.x) && Double.isFinite(pull.y) && Double.isFinite(pull.z)) {
                e.setDeltaMovement(pull);
                e.hurtMarked = true;
            }
            if (applyCrush && e instanceof LivingEntity le && (dist <= 3.5 || center.distanceTo(focal) <= 3.5)) {
                if (wsSick != null) {
                    le.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(wsSick), 170, 7));
                }
                IN_NATIVE_PROXY.set(true);
                try {
                    le.invulnerableTime = 0;
                    le.hurt(createWitherDamageSource(sl, caster), 2.5f);
                } finally {
                    IN_NATIVE_PROXY.set(false);
                }
            }
        }
    }

    private static BlockPos findSolidBlockBeneath(ServerLevel sl, BlockPos start, int maxDepth) {
        for (int dy = 1; dy <= maxDepth; dy++) {
            BlockPos p = start.below(dy);
            if (!sl.getBlockState(p).isAir()) {
                return p;
            }
        }
        return start.below(Math.min(4, maxDepth));
    }

    private static void collectClusterBlocksFromBox(ServerLevel sl, LivingEntity caster, boolean canBreak,
                                                    BlockPos origin, int rx, int minY, int maxY,
                                                    Map<BlockPos, BlockState> out) {
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-rx, minY, -rx), origin.offset(rx, maxY, rx))) {
            if (out.size() >= 9) {
                break;
            }
            if (!sl.getWorldBorder().isWithinBounds(p)) {
                continue;
            }
            if (caster instanceof ServerPlayer sp && !sl.mayInteract(sp, p)) {
                continue;
            }
            BlockPos rel = p.subtract(origin);
            if (out.containsKey(rel)) {
                continue;
            }
            BlockState st = sl.getBlockState(p);
            if (canBreak && !st.isAir() && st.getDestroySpeed(sl, p) >= 0.0f && st.getDestroySpeed(sl, p) < 40.0f
                    && sl.getBlockEntity(p) == null) {
                out.put(rel, st);
            }
        }
    }

    private static boolean castWitherStormBlockClusterEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        ResourceLocation clusterRl = ResourceLocation.tryBuild("witherstormmod", "block_cluster");
        EntityType<?> clusterType = clusterRl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(clusterRl).orElse(null) : null;
        if (clusterType == null) {
            return false;
        }
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        LivingEntity aimed = (caster instanceof Mob m && m.getTarget() != null && m.getTarget().isAlive()
                && !isAlliedTo(m.getTarget(), caster))
                ? m.getTarget()
                : findAimedLivingEntity(sl, caster, 36.0, eye, safeLook);
        BlockHitResult hit = sl.clip(new ClipContext(
                eye, eye.add(safeLook.scale(24.0)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, caster));
        BlockPos origin;
        if (hit.getType() == HitResult.Type.BLOCK) {
            origin = hit.getBlockPos();
        } else if (aimed != null) {
            origin = findSolidBlockBeneath(sl, aimed.blockPosition(), 6);
        } else {
            origin = findSolidBlockBeneath(sl, caster.blockPosition(), 6);
        }
        Map<BlockPos, BlockState> clusterBlocks = new HashMap<>();
        boolean canBreak = caster instanceof ServerPlayer sp ? sp.mayBuild() : EventHooks.canEntityGrief(sl, caster);
        collectClusterBlocksFromBox(sl, caster, canBreak, origin, 1, -1, 1, clusterBlocks);
        if (clusterBlocks.isEmpty()) {
            collectClusterBlocksFromBox(sl, caster, canBreak, origin, 2, -3, 1, clusterBlocks);
        }
        if (clusterBlocks.isEmpty()) {
            if (caster instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("✦ 附近没有可掀起的方块簇").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        Entity cluster = null;
        try {
            cluster = clusterType.create(sl);
            if (cluster == null) {
                return false;
            }
            Vec3 spawnAt = eye.add(safeLook.scale(2.5)).add(0.0, 0.4, 0.0);
            Vec3 targetPoint = aimed != null
                    ? aimed.getEyePosition()
                    : (hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : eye.add(safeLook.scale(22.0)));
            Vec3 launchDelta = targetPoint.subtract(spawnAt);
            Vec3 launchDir = launchDelta.lengthSqr() > 1e-4 ? launchDelta.normalize() : safeLook;
            cluster.setPos(spawnAt.x, spawnAt.y, spawnAt.z);
            Class<?> clusterCls = cluster.getClass();
            clusterCls.getMethod("populate", Map.class).invoke(cluster, clusterBlocks);
            clusterCls.getMethod("setStartPos", BlockPos.class).invoke(cluster, origin);
            clusterCls.getMethod("setPhysics", boolean.class).invoke(cluster, true);
            clusterCls.getMethod("setShouldntCountToConsumedEntities", boolean.class).invoke(cluster, true);
            clusterCls.getMethod("setRotationDelta", net.minecraft.world.phys.Vec2.class)
                    .invoke(cluster, new net.minecraft.world.phys.Vec2(2.5f, 4.0f));
            try {
                java.lang.reflect.Field dropF = clusterCls.getField("dropItems");
                dropF.setBoolean(cluster, false);
            } catch (Throwable ignored) {
            }
            cluster.setDeltaMovement(launchDir.scale(2.15).add(0.0, 0.16, 0.0));
            cluster.hurtMarked = true;
            if (!sl.addFreshEntity(cluster)) {
                safeDiscard(cluster);
                return false;
            }
            for (BlockPos rel : clusterBlocks.keySet()) {
                sl.setBlock(origin.offset(rel), Blocks.AIR.defaultBlockState(), 3);
            }
            ACTIVE_BLOCK_CLUSTERS.put(cluster.getUUID(),
                    new ThrownBlockCluster(sl.dimension(), cluster.getUUID(), caster.getUUID(), spawnAt, 80));
            SoundEvent shakeSfx = resolveWitherStormSound("BLOCK_CLUSTER_SHAKE", "block_cluster_shake", SoundEvents.GRAVEL_BREAK);
            sl.playSound(null, caster.blockPosition(), shakeSfx, SoundSource.PLAYERS, 1.3f, 0.85f);
            return true;
        } catch (Throwable ignored) {
            safeDiscard(cluster);
            return false;
        }
    }

    private static void triggerBlockClusterImpact(ServerLevel sl, @Nullable Entity cluster, @Nullable LivingEntity caster, Vec3 impactPos) {
        DamageSource src = caster != null
                ? sl.damageSources().fallingBlock(caster)
                : (cluster != null ? sl.damageSources().fallingBlock(cluster) : sl.damageSources().generic());
        AABB area = new AABB(impactPos, impactPos).inflate(4.0);
        MobEffect wsSick = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.tryBuild("witherstormmod", "wither_sickness"));
        IN_NATIVE_PROXY.set(true);
        try {
            for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, area,
                    t -> t != caster && t.isAlive() && !isAlliedTo(t, caster))) {
                le.invulnerableTime = 0;
                le.hurt(src, 18.0f);
                if (le.isAlive()) {
                    if (wsSick != null) {
                        le.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(wsSick), 170, 7));
                    }
                    Vec3 away = le.position().subtract(impactPos);
                    Vec3 norm = away.lengthSqr() > 1e-4 ? away.normalize().scale(0.75) : Vec3.ZERO;
                    if (Double.isFinite(norm.x) && Double.isFinite(norm.z)) {
                        le.push(norm.x, 0.42, norm.z);
                        le.hurtMarked = true;
                    }
                }
            }
        } finally {
            IN_NATIVE_PROXY.set(false);
        }
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, impactPos.x, impactPos.y + 0.5, impactPos.z, 1, 0.1, 0.1, 0.1, 0.0);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, impactPos.x, impactPos.y + 0.5, impactPos.z, 18, 1.2, 0.8, 1.2, 0.05);
        SoundEvent thump = resolveWitherStormSound("WITHER_STORM_THUMP", "wither_storm_thump", SoundEvents.GENERIC_EXPLODE.value());
        sl.playSound(null, BlockPos.containing(impactPos), thump, SoundSource.PLAYERS, 1.5f, 0.8f);
    }

    private static boolean castWardenSonicBoomEntity(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        double range = 22.0;
        LivingEntity aimed = explicitTarget != null && explicitTarget.isAlive() && !isAlliedTo(explicitTarget, caster)
                && explicitTarget.distanceToSqr(caster) <= range * range
                ? explicitTarget : findAimedLivingEntityThroughWalls(sl, caster, range, eye, safeLook);
        Vec3 targetPos = aimed != null ? aimed.getEyePosition() : eye.add(safeLook.scale(range));
        Vec3 delta = targetPos.subtract(eye);
        double dist = Math.max(1.0, Math.min(range, delta.length()));
        Vec3 dir = delta.lengthSqr() > 1e-4 ? delta.normalize() : safeLook;
        int steps = Math.max(1, net.minecraft.util.Mth.floor(dist) + 1);
        for (int i = 1; i < steps; i++) {
            Vec3 p = eye.add(dir.scale(i));
            sl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 3.0f, 1.0f);
        Vec3 end = eye.add(dir.scale(range));
        List<LivingEntity> victims = new ArrayList<>();
        for (Entity raw : sl.getEntities(caster, caster.getBoundingBox().expandTowards(dir.scale(range)).inflate(1.5),
                e -> e != caster && e.isAlive())) {
            LivingEntity cand = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (cand == null || cand == caster || !cand.isAlive() || isAlliedTo(cand, caster)
                    || (caster instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, cand))) {
                continue;
            }
            if (raw.getBoundingBox().inflate(1.25).clip(eye, end).isPresent() && !victims.contains(cand)) {
                victims.add(cand);
            }
        }
        if (aimed != null && aimed.isAlive() && !isAlliedTo(aimed, caster) && !victims.contains(aimed)
                && (!(caster instanceof ServerPlayer sp) || ConceptKnifeDispatcher.canPlayerConceptAttack(sp, aimed))) {
            victims.add(aimed);
        }
        for (LivingEntity victim : victims) {
            victim.hurt(sl.damageSources().sonicBoom(caster), 18.0f);
            double kbRes = victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            double horizScale = 2.5 * (1.0 - kbRes);
            double vertScale = 0.5 * (1.0 - kbRes);
            victim.push(dir.x * horizScale, dir.y * vertScale + vertScale, dir.z * horizScale);
            victim.hurtMarked = true;
        }
        return true;
    }

    public static String classifyDragonBreathElement(@Nullable String typeId) {
        String lower = typeId == null ? "" : typeId.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        String path = colon >= 0 ? lower.substring(colon + 1) : lower;
        if (path.contains("lightning") || path.contains("thunder") || path.contains("electric")) {
            return "lightning";
        }
        if (path.contains("ice") || path.contains("frost")) {
            return "ice";
        }
        return "fire";
    }

    private static boolean castDragonBreathEntity(ServerLevel sl, LivingEntity caster, String typeId, Vec3 eye, Vec3 look) {
        boolean isEnderDragon = "minecraft:ender_dragon".equals(typeId) || caster instanceof EnderDragon;
        if (!isEnderDragon) {
            return false;
        }
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        sl.playSound(null, caster.blockPosition(), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 1.0f, 1.0f);
        DragonFireball df = new DragonFireball(sl, caster, safeLook);
        df.setPos(eye.x + safeLook.x * 1.2, eye.y + safeLook.y * 1.2, eye.z + safeLook.z * 1.2);
        sl.addFreshEntity(df);
        return true;
    }

    private static boolean castCreeperBlastEntity(ServerLevel sl, LivingEntity caster) {
        float radius = (caster instanceof Creeper c && c.isPowered()) ? 6.0f : 3.0f;
        if (caster instanceof Player p) {
            String immunity = "abovethememe:self_blast_immune_until";
            var data = p.getPersistentData();
            boolean hadImmunity = data.contains(immunity);
            long previous = data.getLong(immunity);
            Vec3 forward = p.getLookAngle();
            Vec3 safeForward = forward.lengthSqr() > 1e-6 ? forward.normalize().scale(0.8) : Vec3.ZERO;
            data.putLong(immunity, sl.getGameTime() + 2L);
            try {
                sl.explode(caster, p.getX() + safeForward.x, p.getY() + p.getBbHeight() * 0.5 + safeForward.y,
                        p.getZ() + safeForward.z, radius, Level.ExplosionInteraction.NONE);
            } catch (RuntimeException | LinkageError interrupted) {
                if (hadImmunity) data.putLong(immunity,previous);
                else data.remove(immunity);
                throw interrupted;
            }
            return true;
        }
        boolean allowGrief = EventHooks.canEntityGrief(sl, caster);
        Level.ExplosionInteraction interaction = allowGrief
                ? Level.ExplosionInteraction.MOB
                : Level.ExplosionInteraction.NONE;
        sl.explode(caster, caster.getX(), caster.getY() + caster.getBbHeight() * 0.5, caster.getZ(), radius, interaction);
        return true;
    }

    private static boolean castEndermanTeleportEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(32.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        Vec3 dest = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                : eye.add(look.scale(24.0));
        BlockPos destPos = BlockPos.containing(dest);
        if (!sl.getWorldBorder().isWithinBounds(destPos)) {
            if (caster instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("🌀 目标落点超出世界边界，无法瞬移").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        BlockPos safePos = null;
        for (int dy = 0; dy <= 2; dy++) {
            BlockPos cand = destPos.above(dy);
            if (cand.getY() >= sl.getMinBuildHeight() && cand.getY() + 1 < sl.getMaxBuildHeight()
                    && sl.getBlockState(cand).getCollisionShape(sl, cand).isEmpty()
                    && sl.getBlockState(cand.above()).getCollisionShape(sl, cand.above()).isEmpty()) {
                safePos = cand;
                break;
            }
        }
        if (safePos == null) {
            if (caster instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("🌀 目标落点被方块阻挡，无法瞬移").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        Vec3 safeDest = Vec3.atBottomCenterOf(safePos);
        sl.sendParticles(ParticleTypes.PORTAL, caster.getX(), caster.getY() + 1.0, caster.getZ(), 24, 0.4, 0.7, 0.4, 0.15);
        caster.teleportTo(sl, safeDest.x, safeDest.y, safeDest.z, java.util.Set.of(), caster.getYRot(), caster.getXRot());
        caster.fallDistance = 0.0f;
        sl.sendParticles(ParticleTypes.PORTAL, safeDest.x, safeDest.y + 1.0, safeDest.z, 24, 0.4, 0.7, 0.4, 0.15);
        sl.playSound(null, safePos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.1f);
        return true;
    }

    private static boolean castEvokerFangsEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 horiz = new Vec3(look.x, 0, look.z);
        if (horiz.lengthSqr() < 1e-4) {
            horiz = new Vec3(0, 0, 1);
        }
        horiz = horiz.normalize();
        float yaw = (float) Math.atan2(horiz.z, horiz.x);
        for (int i = 1; i <= 8; i++) {
            Vec3 ground = snapGroundSafe(sl, caster, new Vec3(caster.getX() + horiz.x * (i * 1.45), caster.getY(), caster.getZ() + horiz.z * (i * 1.45)));
            EvokerFangs fangs = new EvokerFangs(sl, ground.x, ground.y, ground.z, yaw, i * 2, caster);
            sl.addFreshEntity(fangs);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castShulkerBulletsEntity(ServerLevel sl, LivingEntity caster, @Nullable LivingEntity explicitTarget, Vec3 eye) {
        LivingEntity primary = (explicitTarget != null && explicitTarget.isAlive() && !isAlliedTo(explicitTarget, caster))
                ? explicitTarget : null;
        if (primary == null) {
            List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(28.0),
                    t -> t != caster && t.isAlive() && t instanceof Enemy && !isAlliedTo(t, caster));
            if (targets.isEmpty()) {
                targets = sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(28.0),
                        t -> t != caster && t.isAlive() && !isAlliedTo(t, caster));
            }
            if (!targets.isEmpty()) {
                primary = targets.get(0);
            }
        }
        if (primary == null) {
            if (caster instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.literal("🎯 周围 28 格内没有可锁定的目标").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        for (int i = 0; i < 2; i++) {
            ShulkerBullet b = new ShulkerBullet(sl, caster, primary, Direction.Axis.Y);
            b.setPos(eye.x + (i == 0 ? -0.4 : 0.4), eye.y + 0.5, eye.z);
            sl.addFreshEntity(b);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.SHULKER_SHOOT, SoundSource.PLAYERS, 1.0f, 1.2f);
        return true;
    }

    private static boolean castWitherSkullEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        Vec3 sp = eye.add(safeLook.scale(1.1));
        LivingEntity aimed = findAimedLivingEntity(sl, caster, 48.0, eye, safeLook);
        Vec3 aimTarget = RealModVfxSkillEngine.resolveAimTargetPoint(sl, caster, aimed, eye, safeLook, 48.0);
        Vec3 aimDir = RealModVfxSkillEngine.computeAimedDirection(sp, aimTarget, safeLook);
        WitherSkull skull = new WitherSkull(sl, caster, aimDir);
        skull.setPos(sp.x, sp.y, sp.z);
        skull.setDangerous(caster.isShiftKeyDown());
        sl.addFreshEntity(skull);
        sl.playSound(null, caster.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castGhastFireballEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        LivingEntity aimed = findAimedLivingEntity(sl, caster, 48.0, eye, safeLook);
        Vec3 aimTarget = RealModVfxSkillEngine.resolveAimTargetPoint(sl, caster, aimed, eye, safeLook, 48.0);
        Vec3 sp = eye.add(safeLook.scale(1.2));
        Vec3 aimDir = RealModVfxSkillEngine.computeAimedDirection(sp, aimTarget, safeLook);
        LargeFireball lf = new LargeFireball(sl, caster, aimDir, 2);
        lf.setPos(sp.x, sp.y, sp.z);
        sl.addFreshEntity(lf);
        sl.playSound(null, caster.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1.2f, 1.0f);
        return true;
    }

    private static boolean castBlazeFireballsEntity(ServerLevel sl, LivingEntity caster, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        LivingEntity aimed = findAimedLivingEntity(sl, caster, 48.0, eye, safeLook);
        Vec3 aimTarget = RealModVfxSkillEngine.resolveAimTargetPoint(sl, caster, aimed, eye, safeLook, 48.0);
        if (caster.isShiftKeyDown()) {
            Vec3 sp = eye.add(safeLook.scale(1.2));
            Vec3 dir = RealModVfxSkillEngine.computeAimedDirection(sp, aimTarget, safeLook);
            LargeFireball lf = new LargeFireball(sl, caster, dir, 2);
            lf.setPos(sp.x, sp.y, sp.z);
            sl.addFreshEntity(lf);
            sl.playSound(null, caster.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1.2f, 1.0f);
            return true;
        }
        for (int i = -1; i <= 1; i++) {
            Vec3 sp = eye.add(safeLook.scale(1.0 + Math.abs(i) * 0.2));
            Vec3 baseDir = RealModVfxSkillEngine.computeAimedDirection(sp, aimTarget, safeLook);
            Vec3 dir = baseDir.add(0, i * 0.04, 0).normalize();
            SmallFireball sf = new SmallFireball(sl, caster, dir);
            sf.setPos(sp.x, sp.y, sp.z);
            sl.addFreshEntity(sf);
        }
        sl.playSound(null, caster.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    @Nullable
    private static LivingEntity findAimedLiving(ServerLevel sl, Player player, double range) {
        return findAimedLivingEntity(sl, player, range, player.getEyePosition(), player.getLookAngle());
    }

    @Nullable
    public static LivingEntity findAimedLivingEntity(ServerLevel sl, LivingEntity caster, double range, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        BlockHitResult blockHit = sl.clip(new ClipContext(eye, eye.add(safeLook.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double effectiveRange = blockHit.getType() == HitResult.Type.BLOCK
                ? Math.min(range, blockHit.getLocation().distanceTo(eye) + 0.75)
                : range;
        return findAimedLivingWithinRange(sl, caster, effectiveRange, eye, safeLook);
    }

    @Nullable
    public static LivingEntity findAimedLivingEntityThroughWalls(ServerLevel sl, LivingEntity caster, double range, Vec3 eye, Vec3 look) {
        Vec3 safeLook = look.lengthSqr() > 1e-6 ? look.normalize() : new Vec3(0, 0, 1);
        return findAimedLivingWithinRange(sl, caster, range, eye, safeLook);
    }

    @Nullable
    private static LivingEntity findAimedLivingWithinRange(ServerLevel sl, LivingEntity caster, double effectiveRange, Vec3 eye, Vec3 safeLook) {
        Vec3 end = eye.add(safeLook.scale(effectiveRange));
        LivingEntity best = null;
        double bestDistSq = effectiveRange * effectiveRange + 1.0;
        for (Entity raw : sl.getEntities(caster, caster.getBoundingBox().expandTowards(safeLook.scale(effectiveRange)).inflate(1.5),
                e -> e != caster && e.isAlive())) {
            LivingEntity cand = com.abovethememe.util.EntityUtils.unwrapLiving(raw);
            if (cand == null || cand == caster || !cand.isAlive() || isAlliedTo(cand, caster)) {
                continue;
            }
            var hit = raw.getBoundingBox().inflate(0.5).clip(eye, end);
            if (hit.isPresent()) {
                double dSq = hit.get().distanceToSqr(eye);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = cand;
                }
            }
        }
        return best;
    }

    private static void applyArmorShred(LivingEntity attacker, LivingEntity victim) {
        AttributeInstance armor = victim.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            UUID shredUuid = UUID.nameUUIDFromBytes("abovethememe:armor_shred".getBytes(StandardCharsets.UTF_8));
            double prev = Port.getModifier(armor, shredUuid) != null ? Port.getModifier(armor, shredUuid).amount() : 0.0;
            Port.removeModifier(armor, shredUuid);
            armor.addTransientModifier(Port.modifier(shredUuid, "Concept Armor Shred",
                    Math.max(-24.0, prev - 4.0), AttributeModifier.Operation.ADD_VALUE));
        }
        String sourceNs = "";
        if (!(attacker instanceof Player)) {
            ResourceLocation atkId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType());
            sourceNs = atkId != null ? atkId.getNamespace() : "";
        } else {
            String srcType = findParasiteConvertSource(attacker);
            if (srcType != null) {
                ResourceLocation srcRl = ResourceLocation.tryParse(srcType);
                if (srcRl != null) {
                    sourceNs = srcRl.getNamespace();
                }
            }
        }
        String idStr = CORROSION_EFFECT_BY_NS.get(sourceNs);
        if (idStr != null) {
            ResourceLocation rl = ResourceLocation.tryParse(idStr);
            MobEffect eff = rl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl) : null;
            if (eff != null) {
                victim.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 140, 0));
            }
        }
    }

    private record RangedProxyShots(Mob proxy, LivingEntity caster, List<Entity> shots) {
        void adopt(Entity attack) {
            if (attack instanceof Projectile projectile) {
                projectile.setOwner(caster);
                // AbstractArrow#setOwner(Player) resets pickup permissions.
                if (projectile instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            } else if (attack instanceof AreaEffectCloud cloud) cloud.setOwner(caster);
            else if (attack instanceof EvokerFangs fangs) fangs.setOwner(caster);
            else trySetReflectiveOwner(attack, caster);
            shots.add(attack);
            RealModVfxSkillEngine.tagIfIafRestrictedProjectile(attack, caster,
                    net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(attack.getType()), 14.0f);
        }
    }

    @Nullable
    private static LivingEntity attackOwner(Entity attack) {
        if (attack instanceof Projectile projectile) {
            return projectile.getOwner() instanceof LivingEntity living ? living : null;
        }
        if (attack instanceof AreaEffectCloud cloud) return cloud.getOwner();
        if (attack instanceof EvokerFangs fangs) return fangs.getOwner();
        if (attack.getType().getCategory() != MobCategory.MISC || attack instanceof LivingEntity
                || attack instanceof ItemEntity || attack instanceof ExperienceOrb) return null;
        return resolveReflectiveAttackOwner(attack);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSkillDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        float amount = SkillDamage.amount(event.getSource(), event.getAmount());
        if (amount == event.getAmount()) return;
        if (amount <= 0) event.setCanceled(true);
        else event.setAmount(amount);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoinCapture(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        Entity attack = event.getEntity();
        if (SkillDamage.current() != 1 && !event.loadedFromDisk()) SkillDamage.launched(attack, attackOwner(attack));
        RangedProxyShots capture = CAPTURED_PROJECTILES.get();
        if (capture == null && (IN_NATIVE_PROXY.get() || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress())) {
            return;
        }
        if (!event.loadedFromDisk() && !KnifeCombatMemory.isReplay(attack)) {
            LivingEntity owner = attackOwner(attack);
            if (owner != null && capture != null && owner == capture.proxy() && owner.level() == event.getLevel()) {
                capture.adopt(attack);
                return;
            }
            if (owner != null && SeveredAttackRules.blocks(owner, attack)) {
                event.setCanceled(true);
                return;
            }
        }
        if (ANY_SUMMON_SEVERED
                && event.getEntity() instanceof Mob summonedMob
                && !event.loadedFromDisk()
                && !summonedMob.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            LivingEntity owner = resolveReflectiveAttackOwner(summonedMob);
            if (owner != null && !(summonedMob instanceof net.minecraft.world.entity.TamableAnimal)
                    && !(summonedMob instanceof net.minecraft.world.entity.animal.horse.AbstractHorse)
                    && hasSeveredActiveSkillPrefix(owner, "summon_ally|" + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(summonedMob.getType()) + "|")) {
                event.setCanceled(true);
                return;
            }
        }
        if (event.getEntity() instanceof Mob mob) {
            SeveredCapabilityProvider.get(mob).ifPresent(cap -> {
                if (!ANY_SUMMON_SEVERED && !cap.getSeveredKeys().isEmpty()) {
                    for (String k : cap.getSeveredKeys()) {
                        if (k.startsWith("active_skill:summon_ally|")) {
                            ANY_SUMMON_SEVERED = true;
                            break;
                        }
                    }
                }
                ModMechanicInspector.reenforceSeveredMobGoals(mob, cap);
            });
        }
    }

    @Nullable
    static LivingEntity resolveReflectiveAttackOwner(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.OwnableEntity ownable) {
            LivingEntity owner = ownable.getOwner();
            if (owner != null) {
                return owner;
            }
        }
        for (String methodName : List.of("getOwner", "getCaster", "getShooter", "getCreatorEntity", "getSummoner", "getMaster", "m_19749_", "m_21826_")) {
            try {
                java.lang.reflect.Method m = entity.getClass().getMethod(methodName);
                if (m.getParameterCount() == 0) {
                    Object res = m.invoke(entity);
                    if (res instanceof LivingEntity le) {
                        return le;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (entity.level() instanceof ServerLevel sl) {
            for (String uuidMethod : List.of("getOwnerUUID", "getCasterUUID", "getCreatorEntityUUID", "getCasterID", "getSummonerUUID", "getMasterUUID")) {
                try {
                    java.lang.reflect.Method m = entity.getClass().getMethod(uuidMethod);
                    if (m.getParameterCount() == 0) {
                        Object res = m.invoke(entity);
                        if (res instanceof UUID uid) {
                            Entity found = sl.getEntity(uid);
                            if (found instanceof LivingEntity le) {
                                return le;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingBreatheBioAquatic(LivingBreatheEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (hasSeveredBio(entity, BIO_AQUATIC)) {
            if (entity.isEyeInFluid(FluidTags.WATER)) {
                event.setCanBreathe(false);
                event.setRefillAirAmount(0);
                event.setRefillAirAmount(0);
                event.setConsumeAirAmount(Math.max(4, event.getConsumeAirAmount()));
            }
        } else if (hasBioPassiveOrGrafted(entity, BIO_AQUATIC)) {
            event.setCanBreathe(true);
            event.setRefillAirAmount(4);
            event.setConsumeAirAmount(0);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurtSpecialDefense(LivingIncomingDamageEvent event) {
        if (IN_NATIVE_PROXY.get() || event.isCanceled()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }

        if (event.getSource().getEntity() instanceof LivingEntity meleeAttacker && meleeAttacker != victim
                && !(meleeAttacker instanceof Player)
                && event.getSource().getDirectEntity() == meleeAttacker) {
            ResourceLocation atkRl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(meleeAttacker.getType());
            if (atkRl != null) {
                String atkTypeId = atkRl.toString();
                if (SeveredCapabilityProvider.get(meleeAttacker)
                        .map(c -> c.hasSeveredKey("native_hit:" + atkTypeId)).orElse(false)) {
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // Warden Sonic Boom severing -> block SONIC_BOOM damage
        if (event.getSource().is(DamageTypes.SONIC_BOOM)
                && event.getSource().getEntity() instanceof LivingEntity sonicAttacker
                && hasSeveredActiveSkillPrefix(sonicAttacker, "warden_sonic")) {
            event.setCanceled(true);
            return;
        }

        // Witch severed BIO_MAGIC_RESIST -> pierce vanilla 85% magic resistance!
        if (victim instanceof Witch
                && event.getSource().is(DamageTypeTags.WITCH_RESISTANT_TO)
                && hasSeveredBio(victim, BIO_MAGIC_RESIST)) {
            event.setAmount(event.getAmount() / 0.15f);
        }

        // Phase walk wall suffocation immunity
        if (event.getSource().is(DamageTypes.IN_WALL)
                && SeveredCapabilityProvider.get(victim).map(c -> c.getPhaseWalkTicks() > 0).orElse(false)) {
            event.setCanceled(true);
            return;
        }

        // Shulker Shell defense while sneaking: 80% reduction + 100% projectile deflection
        if (victim.isShiftKeyDown() && hasBioPassiveOrGrafted(victim, BIO_SHULKER_SHELL)) {
            if (event.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
                event.setCanceled(true);
                sl.playSound(null, victim.blockPosition(), SoundEvents.SHULKER_HURT_CLOSED, SoundSource.PLAYERS, 1.0f, 1.2f);
                return;
            }
            event.setAmount(event.getAmount() * 0.20f);
            sl.playSound(null, victim.blockPosition(), SoundEvents.SHULKER_HURT_CLOSED, SoundSource.PLAYERS, 0.85f, 1.0f);
        }

        // Chicken Feather Glide fall immunity
        if (event.getSource().is(DamageTypeTags.IS_FALL) && hasBioPassiveOrGrafted(victim, BIO_CHICKEN_EGG)) {
            event.setCanceled(true);
            return;
        }

        // Slime bounce fall immunity
        if (event.getSource().is(DamageTypeTags.IS_FALL) && hasBioPassiveOrGrafted(victim, BIO_SLIME_BOUNCE)) {
            event.setCanceled(true);
            if (!victim.isShiftKeyDown()) {
                Vec3 v = victim.getDeltaMovement();
                victim.setDeltaMovement(v.x, 0.72, v.z);
                victim.hurtMarked = true;
                sl.playSound(null, victim.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            return;
        }

        // Titan freeze immunity
        if (event.getSource().is(DamageTypeTags.IS_FREEZING) && hasBioPassiveOrGrafted(victim, BIO_TITAN_UNSTOPPABLE)) {
            event.setCanceled(true);
            return;
        }

        // Wither Storm Command Block Core passive guard: Wither/WitherSickness immunity + 85% crit/heavy mitigation + 12 absorption shield
        if (hasBioPassiveOrGrafted(victim, BIO_WITHER_STORM_CORE)) {
            if (event.getSource().is(DamageTypes.WITHER) || event.getSource().is(DamageTypes.WITHER_SKULL)) {
                event.setCanceled(true);
                return;
            }
            if (event.getAmount() >= 10.0f) {
                event.setAmount(event.getAmount() * 0.15f);
            }
            if (victim.getHealth() - event.getAmount() < Math.max(4.0f, victim.getMaxHealth() * 0.20f)) {
                long now = sl.getGameTime();
                if (now >= victim.getPersistentData().getLong(TAG_WS_CORE_SHIELD_CD)) {
                    victim.getPersistentData().putLong(TAG_WS_CORE_SHIELD_CD, now + 900L);
                    victim.setAbsorptionAmount(Math.max(victim.getAbsorptionAmount(), 12.0f));
                    victim.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 120, 0));
                    SoundEvent coreRoar = resolveWitherStormSound("WITHER_STORM_ROAR", "wither_storm_roar", SoundEvents.WITHER_AMBIENT);
                    sl.playSound(null, victim.blockPosition(), coreRoar, SoundSource.PLAYERS, 1.1f, 0.85f);
                }
            }
        }

        // Witch 85% magic resistance + emergency heal
        if (event.getSource().is(DamageTypeTags.WITCH_RESISTANT_TO) && hasBioPassiveOrGrafted(victim, BIO_MAGIC_RESIST)) {
            event.setAmount(event.getAmount() * 0.15f);
        }
        if (hasBioPassiveOrGrafted(victim, BIO_MAGIC_RESIST)
                && victim.getHealth() - event.getAmount() < victim.getMaxHealth() * 0.35f) {
            long now = sl.getGameTime();
            if (now >= victim.getPersistentData().getLong(TAG_WITCH_HEAL_CD)) {
                victim.getPersistentData().putLong(TAG_WITCH_HEAL_CD, now + 400L);
                victim.heal(6.0f);
                victim.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
            }
        }

        // Axolotl feign invisibility + regen III + aggro wipe below 35% HP
        if (hasBioPassiveOrGrafted(victim, BIO_AXOLOTL_FEIGN)
                && victim.getHealth() - event.getAmount() < victim.getMaxHealth() * 0.35f) {
            long now = sl.getGameTime();
            if (now >= victim.getPersistentData().getLong(TAG_AXOLOTL_CD)) {
                victim.getPersistentData().putLong(TAG_AXOLOTL_CD, now + 600L);
                victim.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0));
                victim.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 2));
                for (Mob m : sl.getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(16.0))) {
                    if (victim.equals(m.getTarget())) {
                        m.setTarget(null);
                    }
                }
            }
        }

        // Thorns & Venom Spines retaliation against melee attacker
        Entity srcEnt = event.getSource().getEntity();
        if (srcEnt instanceof LivingEntity attacker && attacker != victim && event.getSource().getDirectEntity() == attacker) {
            if (hasBioPassiveOrGrafted(victim, BIO_THORNS)) {
                IN_NATIVE_PROXY.set(true);
                try {
                    attacker.hurt(sl.damageSources().thorns(victim), Math.max(4.0f, event.getAmount() * 0.35f));
                } finally {
                    IN_NATIVE_PROXY.set(false);
                }
            }
            if (hasBioPassiveOrGrafted(victim, BIO_VENOM_SPINES)) {
                attacker.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 2));
                Vec3 away = attacker.position().subtract(victim.position());
                Vec3 dir = away.lengthSqr() > 1e-4 ? away.normalize() : new Vec3(0.0, 0.0, 1.0);
                attacker.push(dir.x * 0.8, 0.25, dir.z * 0.8);
                attacker.hurtMarked = true;
                IN_NATIVE_PROXY.set(true);
                try {
                    attacker.hurt(sl.damageSources().thorns(victim), 1.5f);
                } finally {
                    IN_NATIVE_PROXY.set(false);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurtNativeOnHit(LivingIncomingDamageEvent event) {
        if (IN_NATIVE_PROXY.get() || event.isCanceled()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker && victim != attacker
                && event.getSource().getDirectEntity() == attacker) {
            if (!(attacker instanceof Player)) {
                ResourceLocation atkRl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType());
                if (atkRl != null) {
                    String atkTypeId = atkRl.toString();
                    if (SeveredCapabilityProvider.get(attacker)
                            .map(c -> c.hasSeveredKey("native_hit:" + atkTypeId)).orElse(false)) {
                        event.setCanceled(true);
                        return;
                    }
                }
            }
            List<String> onHitList = collectAllNativeOnHitEntities(attacker);
            if (!onHitList.isEmpty()) {
                int executed = 0;
                for (String typeId : onHitList) {
                    if (executed >= 2 || !victim.isAlive()) {
                        break;
                    }
                    try (var cast = new SkillDamage(attacker, SkillInk.factor(attacker, "native_hit:" + typeId))) {
                        if (executeNativeOnHit(sl, attacker, victim, typeId)) executed++;
                    }
                }
            }
            if (hasSeveredBio(attacker, BIO_IRON_LAUNCH)) {
                victim.getPersistentData().putLong("abovethememe:anti_launch_until", sl.getGameTime() + 2L);
            } else if (hasBioPassiveOrGrafted(attacker, BIO_IRON_LAUNCH)) {
                victim.addDeltaMovement(new Vec3(0.0, 0.58, 0.0));
                victim.hurtMarked = true;
                sl.playSound(null, victim.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 0.9f, 1.15f);
            }
            if (hasBioPassiveOrGrafted(attacker, BIO_ARMOR_SHRED)) {
                applyArmorShred(attacker, victim);
            }
            if (victim != attacker && hasBioPassiveOrGrafted(attacker, BIO_MADUBIAO_MEME)) {
                var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(victim).orElse(null);
                if (mCap != null && !com.abovethememe.core.madubiao.MadubiaoManager.isEquineEntity(victim)) {
                    if (!mCap.hasBadge() && !mCap.isFullyTransformed()) {
                        com.abovethememe.core.madubiao.MadubiaoManager.attachBadgeToEntity(victim, true);
                    } else if (!mCap.isFullyTransformed()) {
                        float next = mCap.getProgress() + 15.0f;
                        if (next >= 100.0f) {
                            com.abovethememe.core.madubiao.MadubiaoManager.forceFinishTransformation(sl, victim, mCap);
                        } else {
                            mCap.setProgress(next);
                            com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.syncToPersistentData(victim, mCap);
                            com.abovethememe.core.madubiao.MadubiaoManager.syncEntity(victim);
                            com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                                    sl, victim, "OOB-Madubiao", mCap.getStage(), mCap.getProgress());
                        }
                    }
                }
            }
            if (victim != attacker && hasBioPassiveOrGrafted(attacker, BIO_BITTER_MELANCHOLY)) {
                var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(victim).orElse(null);
                if (bCap != null && com.abovethememe.core.bitter.BitterPotatoManager.isEligibleTarget(victim)) {
                    if (!bCap.isAfflicted() && !bCap.isFullyTransformed()) {
                        com.abovethememe.core.bitter.BitterPotatoManager.afflictEntity(sl, victim, 12.0f);
                    } else if (!bCap.isFullyTransformed()) {
                        bCap.setProgress(bCap.getProgress() + 15.0f);
                        com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.syncToPersistentData(victim, bCap);
                        com.abovethememe.core.bitter.BitterPotatoManager.syncEntity(victim);
                        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                                sl, victim, "OOB-BitterPotato", bCap.getStage(), bCap.getProgress());
                    }
                }
            }
            if (hasBioPassiveOrGrafted(attacker, BIO_TITAN_UNSTOPPABLE)) {
                IN_NATIVE_PROXY.set(true);
                try {
                    for (LivingEntity splash : sl.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(3.5),
                            t -> t != attacker && t != victim && t.isAlive() && !isAlliedTo(t, attacker))) {
                        splash.hurt(sl.damageSources().mobAttack(attacker), Math.max(4.0f, event.getAmount() * 0.4f));
                    }
                } finally {
                    IN_NATIVE_PROXY.set(false);
                }
            }
        }
    }

    public static boolean isAlliedTo(LivingEntity target, @Nullable LivingEntity caster) {
        if (caster == target) {
            return true;
        }
        if (caster instanceof Player owner) {
            return isAlliedTo(target, owner);
        }
        if (target instanceof Player tp && tp.isSpectator()) {
            return true;
        }
        if (caster == null) {
            return false;
        }
        if (caster.isAlliedTo(target) || caster.getUUID().equals(LivingSkillActivation.ownerOf(target))) {
            return true;
        }
        UUID ownerId = LivingSkillActivation.ownerOf(caster);
        return ownerId != null && LivingSkillActivation.protectedByOwner(caster, target, ownerId);
    }

    private static boolean isAlliedTo(LivingEntity target, @Nullable Player owner) {
        if (target instanceof Player tp) {
            if (tp.isSpectator()) {
                return true;
            }
            if (owner instanceof ServerPlayer sp && sp != tp
                    && ServerConfig.RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS.get()
                    && !sp.canHarmPlayer(tp)) {
                return true;
            }
        }
        if (owner != null && target instanceof net.minecraft.world.entity.OwnableEntity own
                && own.getOwnerUUID() != null && own.getOwnerUUID().equals(owner.getUUID())) {
            return true;
        }
        if (owner == null || !target.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            return false;
        }
        return owner.getUUID().equals(target.getPersistentData().getUUID(TAG_ALLIED_OWNER));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttackArrowDodge(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        // Re-check at impact. A player can walk between a detached host and its selected target.
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim
                && !(attacker instanceof Player) && attacker.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                && isAlliedTo(victim, attacker)) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION)
                && (event.getSource().getEntity() == victim || event.getSource().getDirectEntity() == victim)
                && sl.getGameTime() <= victim.getPersistentData().getLong("abovethememe:self_blast_immune_until")) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_PROJECTILE) && hasBioPassiveOrGrafted(victim, BIO_ARROW_DODGE)) {
            event.setCanceled(true);
            for (int attempt = 0; attempt < 8; attempt++) {
                double dx = (sl.random.nextDouble() - 0.5) * 10.0;
                double dz = (sl.random.nextDouble() - 0.5) * 10.0;
                double tx = victim.getX() + dx;
                double ty = victim.getY() + 0.5;
                double tz = victim.getZ() + dz;
                BlockPos bp = BlockPos.containing(tx, ty, tz);
                if (sl.getBlockState(bp).isAir() && sl.getBlockState(bp.above()).isAir()) {
                    sl.sendParticles(ParticleTypes.PORTAL, victim.getX(), victim.getY() + 1.0, victim.getZ(), 16, 0.3, 0.6, 0.3, 0.1);
                    victim.teleportTo(tx, ty, tz);
                    sl.playSound(null, bp, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.3f);
                    break;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDeathParasiteConvertAndEvolve(LivingDeathEvent event) {
        LivingEntity dying = event.getEntity();
        if (!(dying.level() instanceof ServerLevel sl)) {
            return;
        }
        if (dying.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        LivingEntity owner = src instanceof LivingEntity le ? le : dying.getLastHurtByMob();
        if (owner == null || owner == dying) {
            return;
        }

        // 1. Evolution points & milestone growth
        if (hasBioPassiveOrGrafted(owner, BIO_SPORE_EVOLUTION)) {
            int gain = (dying instanceof Player || dying.getMaxHealth() >= 100.0f) ? 5 : 1;
            SeveredCapabilityProvider.get(owner).ifPresent(cap -> {
                int before = cap.getEvolutionPoints();
                cap.addEvolutionPoints(gain);
                int after = cap.getEvolutionPoints();
                refreshEvolutionAttributes(owner);
                SeveredCapabilityProvider.syncToPersistentData(owner, cap);
                ConceptKnifeDispatcher.syncSever(owner);
                if (owner instanceof ServerPlayer sp
                        && ((before < 5 && after >= 5) || (before < 15 && after >= 15) || (before < 30 && after >= 30))) {
                    int stage = after >= 30 ? 3 : (after >= 15 ? 2 : 1);
                    ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".evolution.stage_up",
                            stage, after).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
                }
            });
        }

        // 2. Spore Boom chain spread on kill
        if (!IN_BOOM_SPREAD.get() && hasBioPassiveOrGrafted(owner, BIO_BOOM_SPREAD)) {
            IN_BOOM_SPREAD.set(true);
            try {
                sl.sendParticles(ParticleTypes.EXPLOSION, dying.getX(), dying.getY() + 0.8, dying.getZ(), 6, 0.8, 0.6, 0.8, 0.04);
                MobEffect eff = ModMechanicSeverHandler.resolveActiveInfectionEffect(owner);
                for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, dying.getBoundingBox().inflate(6.0),
                        m -> m != dying && m != owner && m.isAlive()
                                && (m instanceof Enemy || m instanceof Player) && !isAlliedTo(m, owner))) {
                    near.hurt(sl.damageSources().indirectMagic(owner, owner), 6.0f);
                    if (eff != null && near.isAlive()) {
                        near.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 140, 0));
                    }
                }
            } finally {
                IN_BOOM_SPREAD.set(false);
            }
        }

        // 3. Convert killed enemy into allied parasite/fungal minion
        String spawnTypeStr = findParasiteConvertSource(owner);
        if (spawnTypeStr == null || spawnTypeStr.isEmpty()) {
            return;
        }
        UUID controllingOwner = LivingSkillActivation.ownerOrSelf(owner);
        long existingAllies = sl.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(32.0),
                m -> m.isAlive() && m.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                        && controllingOwner.equals(m.getPersistentData().getUUID(TAG_ALLIED_OWNER))).size();
        if (existingAllies >= 4) {
            return;
        }
        spawnAlliedMobForLiving(sl, owner, spawnTypeStr, dying.getX(), dying.getY(), dying.getZ());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAllyAndFactionChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity attacker = event.getEntity();
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        if (attacker.level().isClientSide || newTarget == null) {
            return;
        }
        if (attacker.getPersistentData().hasUUID(TAG_ALLIED_OWNER) && isAlliedTo(newTarget, attacker)) {
            event.setCanceled(true);
            return;
        }
        // Faction affinity: entire mod/vanilla faction ignores entity unless attacked first
        if (!newTarget.equals(attacker.getLastHurtByMob())) {
            String faction = detectFactionKey(attacker);
            if (!faction.isEmpty() && hasFactionAffinity(newTarget, faction)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTickBioPassivesAndAllies(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }

        if (entity instanceof Mob ally && ally.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            long expire = ally.getPersistentData().getLong(TAG_ALLIED_EXPIRE);
            if (expire > 0 && sl.getGameTime() >= expire) {
                ally.discard();
                return;
            }
            if ((ally.tickCount + ally.getId()) % 20 == 0) {
                if (!LivingSkillActivation.validTarget(sl, ally, ally.getTarget())) {
                    Mob nearestEnemy = sl.getEntitiesOfClass(Mob.class, ally.getBoundingBox().inflate(20.0),
                            m -> m instanceof Enemy && LivingSkillActivation.validTarget(sl, ally, m))
                            .stream().min(java.util.Comparator.comparingDouble(ally::distanceToSqr)).orElse(null);
                    ally.setTarget(nearestEnemy);
                }
            }
        }

        // Clamp residual Iron Golem knock-up when BIO_IRON_LAUNCH was severed from attacker
        long antiLaunchUntil = entity.getPersistentData().getLong("abovethememe:anti_launch_until");
        if (antiLaunchUntil > 0 && sl.getGameTime() <= antiLaunchUntil) {
            Vec3 dv = entity.getDeltaMovement();
            if (dv.y > 0.12) {
                entity.setDeltaMovement(dv.x, 0.08, dv.z);
                entity.hurtMarked = true;
            }
        }

        if (!(entity instanceof Player)) {
            SeveredCapabilityProvider.get(entity).ifPresent(cap -> {
                int rem = cap.getPhaseWalkTicks();
                if (rem > 0) {
                    cap.setPhaseWalkTicks(rem - 1);
                }
                if (!ANY_SUMMON_SEVERED && !cap.getSeveredKeys().isEmpty()) {
                    for (String k : cap.getSeveredKeys()) {
                        if (k.startsWith("active_skill:summon_ally|")) {
                            ANY_SUMMON_SEVERED = true;
                            break;
                        }
                    }
                }
            });
        }

        if (entity instanceof Mob mob) {
            if (!mob.onGround() && !mob.isInWater() && hasSeveredBio(mob, BIO_FLIGHT)) {
                Vec3 dv = mob.getDeltaMovement();
                mob.setDeltaMovement(dv.x, Math.min(dv.y, -0.18), dv.z);
                mob.hurtMarked = true;
            }
            if (mob instanceof Chicken ch && hasSeveredBio(ch, BIO_CHICKEN_EGG)) {
                ch.eggTime = 6000;
                if (!ch.onGround() && !ch.isInWater() && ch.getDeltaMovement().y < -0.08) {
                    Vec3 dv = ch.getDeltaMovement();
                    ch.setDeltaMovement(dv.x, dv.y - 0.08, dv.z);
                }
            }
            // 1. Source-Mob Bio & Brain-Skill Severing Enforcement (real disable on severed targets!)
            if (mob instanceof Slime && mob.getDeltaMovement().y > 0.14 && hasSeveredBio(mob, BIO_SLIME_BOUNCE)) {
                Vec3 dv = mob.getDeltaMovement();
                mob.setDeltaMovement(dv.x, 0.10, dv.z);
                mob.hurtMarked = true;
            }
            if (mob instanceof Vex vex && (hasSeveredBio(vex, BIO_FLIGHT) || hasSeveredActiveSkillPrefix(vex, "vex_phase"))) {
                vex.noPhysics = false;
            }
            if ((mob.tickCount + mob.getId()) % 10 == 0) {
                if (mob instanceof Bee bee && hasSeveredBio(bee, BIO_BEE_POLLINATE) && bee.hasNectar()) {
                    bee.dropOffNectar();
                }
                if (mob instanceof Witch witch
                        && (hasSeveredBio(witch, BIO_MAGIC_RESIST) || hasSeveredActiveSkillPrefix(witch, "witch_rain"))
                        && witch.isUsingItem()) {
                    witch.stopUsingItem();
                }
                if (mob instanceof Sniffer sniffer && hasSeveredBio(sniffer, BIO_SNIFFER_DIG)) {
                    sniffer.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.SNIFFER_DIGGING);
                    sniffer.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.SNIFFER_SNIFFING_TARGET);
                    sniffer.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.SNIFFER_HAPPY);
                }
                if (mob instanceof Axolotl axo && hasSeveredBio(axo, BIO_AXOLOTL_FEIGN)) {
                    if (axo.isPlayingDead()) {
                        axo.setPlayingDead(false);
                    }
                    axo.removeEffect(MobEffects.REGENERATION);
                }
                if ((hasSeveredBio(mob, BIO_ALLAY_MAGNET) || hasSeveredBio(mob, BIO_PIGLIN_BARTER)) && mob.canPickUpLoot()) {
                    mob.setCanPickUpLoot(false);
                }
                if (mob instanceof Shulker shulker && hasSeveredBio(shulker, BIO_SHULKER_SHELL)) {
                    AttributeInstance arm = shulker.getAttribute(Attributes.ARMOR);
                    if (arm != null) {
                        Port.removeModifier(arm, UUID.fromString("7E0292F2-9434-48D5-A29F-9583AF7DF27F"));
                    }
                }
                if (mob instanceof Warden warden && hasSeveredActiveSkillPrefix(warden, "warden_sonic")) {
                    warden.getBrain().setMemoryWithExpiry(net.minecraft.world.entity.ai.memory.MemoryModuleType.SONIC_BOOM_COOLDOWN,
                            net.minecraft.util.Unit.INSTANCE, 200L);
                    warden.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.SONIC_BOOM_SOUND_DELAY);
                }
                if (mob instanceof Goat goat && hasSeveredActiveSkillPrefix(goat, "ram_charge")) {
                    goat.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.RAM_TARGET);
                    goat.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.RAM_COOLDOWN_TICKS, 200);
                }
            }

            // 2. Non-Player Mob Movement Traits (mirror Player behaviors onto LivingEntities!)
            if (mob.horizontalCollision && !mob.isShiftKeyDown() && hasBioPassiveOrGrafted(mob, BIO_WALL_CLIMB)) {
                Vec3 dv = mob.getDeltaMovement();
                mob.setDeltaMovement(dv.x, Math.max(dv.y, 0.22), dv.z);
                mob.fallDistance = 0.0f;
            } else if (mob.horizontalCollision && EntityBlockMiningHandler.hasBlockSpecial(mob, "ladder")) {
                Vec3 dv = mob.getDeltaMovement();
                mob.setDeltaMovement(dv.x, Math.max(dv.y, 0.20), dv.z);
                mob.fallDistance = 0.0f;
            } else if (mob.horizontalCollision && EntityBlockMiningHandler.hasBlockSpecial(mob, "honey") && mob.getDeltaMovement().y < -0.08) {
                Vec3 dv = mob.getDeltaMovement();
                mob.setDeltaMovement(dv.x * 0.75, -0.08, dv.z * 0.75);
                mob.fallDistance = 0.0f;
            }
            if (mob.isInWater() && EntityBlockMiningHandler.hasBlockSpecial(mob, "soul_sand")) {
                Vec3 dv = mob.getDeltaMovement();
                mob.setDeltaMovement(dv.x, Math.min(0.65, Math.max(dv.y + 0.12, 0.35)), dv.z);
                mob.setAirSupply(mob.getMaxAirSupply());
            }
            if (!mob.isShiftKeyDown()) {
                BlockPos feet = mob.blockPosition();
                FluidState fFeet = sl.getFluidState(feet);
                FluidState fBelow = sl.getFluidState(feet.below());
                boolean onWater = (fFeet.is(FluidTags.WATER) || fBelow.is(FluidTags.WATER))
                        && hasBioPassiveOrGrafted(mob, BIO_WATER_WALK);
                boolean onLava = (fFeet.is(FluidTags.LAVA) || fBelow.is(FluidTags.LAVA))
                        && hasBioPassiveOrGrafted(mob, BIO_LAVA_WALK);
                if (onWater || onLava) {
                    Vec3 v = mob.getDeltaMovement();
                    if (v.y < 0.08) {
                        mob.setDeltaMovement(v.x, fFeet.isEmpty() ? 0.0 : 0.14, v.z);
                        mob.setOnGround(true);
                        mob.fallDistance = 0.0f;
                    }
                }
            }
            if (!(mob instanceof FlyingMob)
                    && hasBioPassiveOrGrafted(mob, BIO_FLIGHT)
                    && (mob.tickCount + mob.getId()) % 4 == 0) {
                mob.fallDistance = 0.0f;
                BlockPos below = mob.blockPosition().below(2);
                if (mob.onGround() || !sl.getBlockState(below).isAir()) {
                    Vec3 dv = mob.getDeltaMovement();
                    mob.setDeltaMovement(dv.x, Math.max(dv.y, 0.26), dv.z);
                    sl.sendParticles(ParticleTypes.CLOUD, mob.getX(), mob.getY(), mob.getZ(), 2, 0.2, 0.05, 0.2, 0.01);
                }
            }
        }

        LivingSkillActivation.tick(sl, entity);
        if (!entity.isAlive()) return;

        if ((entity.tickCount + entity.getId()) % 20 == 0 && hasBioPassiveOrGrafted(entity, BIO_UNDEAD_SUNBURN)
                && !(entity instanceof Player p && p.isSpectator())) {
            BlockPos bp = BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
            if (sl.dimensionType().hasSkyLight() && sl.isDay()
                    && !entity.isInWaterRainOrBubble()
                    && !entity.isInPowderSnow && !entity.wasInPowderSnow
                    && sl.canSeeSky(bp)
                    && entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                    && !entity.fireImmune()) {
                entity.igniteForSeconds(8);
                sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6,
                        entity.getZ(), 8, 0.25, 0.35, 0.25, 0.02);
            }
        }

        if ((entity.tickCount + entity.getId()) % 10 == 0 && hasBioPassiveOrGrafted(entity, BIO_CAT_REPEL)) {
            for (Mob scared : sl.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(10.0),
                    m -> (m instanceof Creeper || m instanceof Phantom) && m.isAlive())) {
                if (scared.getTarget() == entity) {
                    scared.setTarget(null);
                }
                Vec3 away = scared.position().subtract(entity.position());
                if (away.lengthSqr() < 1e-4) {
                    away = new Vec3(1.0, 0.0, 0.0);
                } else {
                    away = away.normalize();
                }
                Vec3 dest = scared.position().add(away.scale(8.0));
                scared.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.35);
                if (scared.distanceToSqr(entity) < 25.0) {
                    Vec3 cur = scared.getDeltaMovement();
                    scared.setDeltaMovement(away.x * 0.35, cur.y, away.z * 0.35);
                    scared.hurtMarked = true;
                }
            }
        }

        if ((entity.tickCount + entity.getId()) % 4 == 0
                && (entity.isInWater() || entity.getAirSupply() < entity.getMaxAirSupply())
                && !hasSeveredBio(entity, BIO_AQUATIC)
                && hasBioPassiveOrGrafted(entity, BIO_AQUATIC)) {
            entity.setAirSupply(entity.getMaxAirSupply());
            if ((entity.tickCount + entity.getId()) % 20 == 0 && entity.isInWater()) {
                entity.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 60, 1, true, false));
                entity.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false));
            }
        }

        if ((entity.tickCount + entity.getId()) % 10 == 0 && hasBioPassiveOrGrafted(entity, BIO_TITAN_UNSTOPPABLE)) {
            entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            entity.removeEffect(MobEffects.LEVITATION);
            entity.removeEffect(MobEffects.DIG_SLOWDOWN);
            entity.setTicksFrozen(0);
        }

        if ((entity.tickCount + entity.getId()) % 20 == 0 && hasBioPassiveOrGrafted(entity, BIO_LAVA_WALK)) {
            entity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 80, 0, true, false));
        }

        // Chicken passive egg laying every 45 seconds
        if ((entity.tickCount + entity.getId()) % 900 == 0 && hasBioPassiveOrGrafted(entity, BIO_CHICKEN_EGG)) {
            sl.addFreshEntity(new ItemEntity(sl, entity.getX(), entity.getY() + 0.3, entity.getZ(), new ItemStack(Items.EGG)));
            sl.playSound(null, entity.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 0.8f, 1.0f);
        }

        // Snow Golem trail
        if ((entity.tickCount + entity.getId()) % 4 == 0 && !entity.isShiftKeyDown() && entity.onGround()
                && hasBioPassiveOrGrafted(entity, BIO_SNOW_TRAIL)) {
            BlockPos bp = entity.blockPosition();
            boolean allowed = entity instanceof Player p
                    ? (p.mayBuild() && sl.mayInteract(p, bp))
                    : EventHooks.canEntityGrief(sl, entity);
            BlockState snow = Blocks.SNOW.defaultBlockState();
            if (allowed && sl.getBlockState(bp).isAir() && snow.canSurvive(sl, bp)) {
                sl.setBlockAndUpdate(bp, snow);
            }
        }

        // Bee pollination: genuinely bone-meal crops & saplings underfoot!
        if ((entity.tickCount + entity.getId()) % 25 == 0 && hasBioPassiveOrGrafted(entity, BIO_BEE_POLLINATE)) {
            BlockPos base = entity.blockPosition();
            outer:
            for (BlockPos p : BlockPos.betweenClosed(base.offset(-3, -1, -3), base.offset(3, 1, 3))) {
                BlockState st = sl.getBlockState(p);
                Block b = st.getBlock();
                if ((b instanceof CropBlock || b instanceof SaplingBlock || b instanceof SweetBerryBushBlock)
                        && b instanceof BonemealableBlock bm && bm.isValidBonemealTarget(sl, p, st)) {
                    bm.performBonemeal(sl, sl.random, p, st);
                    sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5,
                            8, 0.35, 0.35, 0.35, 0.04);
                    break outer;
                }
            }
        }

        // Sniffer ancient seed digging when sneaking on grass/dirt/moss
        if (entity instanceof ServerPlayer sp && hasBioPassiveOrGrafted(sp, BIO_SNIFFER_DIG)) {
            BlockState under = sl.getBlockState(sp.blockPosition().below());
            boolean diggable = under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.DIRT) || under.is(Blocks.MOSS_BLOCK)
                    || under.is(Blocks.PODZOL) || under.is(Blocks.ROOTED_DIRT);
            if (sp.isShiftKeyDown() && sp.onGround() && diggable) {
                int t = sp.getPersistentData().getInt(TAG_SNIFFER_TICKS) + 1;
                if (t % 10 == 0) {
                    sl.sendParticles(ParticleTypes.COMPOSTER, sp.getX(), sp.getY() + 0.2, sp.getZ(), 4, 0.3, 0.1, 0.3, 0.02);
                }
                if (t >= 30) {
                    sp.getPersistentData().putInt(TAG_SNIFFER_TICKS, 0);
                    long now = sl.getGameTime();
                    if (now >= sp.getPersistentData().getLong(TAG_SNIFFER_CD)) {
                        sp.getPersistentData().putLong(TAG_SNIFFER_CD, now + 600L);
                        List<ItemStack> drops = List.of();
                        try {
                            LootTable table = sl.getServer().reloadableRegistries()
                                    .getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SNIFFER_DIGGING);
                            LootParams params = new LootParams.Builder(sl)
                                    .withParameter(LootContextParams.ORIGIN, sp.position())
                                    .withParameter(LootContextParams.THIS_ENTITY, sp)
                                    .create(LootContextParamSets.GIFT);
                            drops = table.getRandomItems(params);
                        } catch (Throwable ignored) {
                        }
                        if (drops.isEmpty()) {
                            drops = List.of(new ItemStack(sl.random.nextBoolean()
                                    ? Items.TORCHFLOWER_SEEDS : Items.PITCHER_POD));
                        }
                        ItemStack firstLoot = ItemStack.EMPTY;
                        for (ItemStack drop : drops) {
                            if (!drop.isEmpty()) {
                                if (firstLoot.isEmpty()) {
                                    firstLoot = drop;
                                }
                                sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.4, sp.getZ(), drop));
                            }
                        }
                        ItemStack bonusDig = sl.random.nextBoolean()
                                ? new ItemStack(Items.BONE_MEAL, 3)
                                : new ItemStack(Items.MOSS_BLOCK, 2);
                        sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.4, sp.getZ(), bonusDig));
                        sl.playSound(null, sp.blockPosition(), SoundEvents.SNIFFER_DIGGING_STOP, SoundSource.PLAYERS, 1.0f, 1.0f);
                        if (!firstLoot.isEmpty()) {
                            ConceptSight.tell(sp, Component.literal("🐽 嗅探刨土挖出了「" + firstLoot.getHoverName().getString() + "」！")
                                    .withStyle(ChatFormatting.GREEN), true);
                        }
                    }
                } else {
                    sp.getPersistentData().putInt(TAG_SNIFFER_TICKS, t);
                }
            } else if (sp.getPersistentData().getInt(TAG_SNIFFER_TICKS) > 0) {
                sp.getPersistentData().putInt(TAG_SNIFFER_TICKS, 0);
            }
        }

        if (!(entity instanceof Allay) && (entity.tickCount % 4 == 0) && hasBioPassiveOrGrafted(entity, BIO_ALLAY_MAGNET)) {
            Vec3 center = entity.position().add(0, 0.8, 0);
            for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, entity.getBoundingBox().inflate(12.0), Entity::isAlive)) {
                Vec3 delta = center.subtract(ie.position());
                if (delta.lengthSqr() > 1e-4) {
                    ie.setDeltaMovement(delta.normalize().scale(0.45));
                }
            }
            for (ExperienceOrb orb : sl.getEntitiesOfClass(ExperienceOrb.class, entity.getBoundingBox().inflate(12.0), Entity::isAlive)) {
                Vec3 delta = center.subtract(orb.position());
                if (delta.lengthSqr() > 1e-4) {
                    orb.setDeltaMovement(delta.normalize().scale(0.45));
                }
            }
        }

        if (entity instanceof ServerPlayer sp) {
            if ((sp.tickCount % 20 == 0)) {
                refreshEvolutionAttributes(sp);
            }
            if ((sp.tickCount % 40 == 0) && hasBioPassiveOrGrafted(sp, BIO_VILLAGER_TRADE)) {
                sp.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 80, 0, true, false));
            }
            boolean severedFlight = sp.getPersistentData().getBoolean("abovethememe:severed_flight");
            if (severedFlight && !sp.isSpectator() && (sp.getAbilities().mayfly || sp.getAbilities().flying)) {
                sp.getAbilities().mayfly = false;
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
            }
            boolean shouldFly = !severedFlight && hasBioPassiveOrGrafted(sp, BIO_FLIGHT);
            boolean granted = sp.getPersistentData().getBoolean(TAG_FLIGHT_GRANTED);
            if (shouldFly) {
                if (!sp.getAbilities().mayfly) {
                    sp.getAbilities().mayfly = true;
                    sp.onUpdateAbilities();
                }
                if (!granted) {
                    sp.getPersistentData().putBoolean(TAG_FLIGHT_GRANTED, true);
                }
            } else if (granted) {
                sp.getPersistentData().remove(TAG_FLIGHT_GRANTED);
                if ((!sp.isCreative() || severedFlight) && !sp.isSpectator()) {
                    sp.getAbilities().mayfly = false;
                    sp.getAbilities().flying = false;
                    sp.onUpdateAbilities();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTickMovementAndPhase(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        Player player = event.getEntity();

        // 1. Spider / Mod Wall Climb & Ladder Block Wall Climb (sneak to hang!)
        if (player.horizontalCollision) {
            if (!player.isShiftKeyDown() && hasBioPassiveOrGrafted(player, BIO_WALL_CLIMB)) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, Math.max(v.y, 0.22), v.z);
                player.fallDistance = 0.0f;
            } else if (EntityBlockMiningHandler.hasBlockSpecial(player, "ladder")) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, player.isShiftKeyDown() ? 0.0 : Math.max(v.y, 0.20), v.z);
                player.fallDistance = 0.0f;
            } else if (EntityBlockMiningHandler.hasBlockSpecial(player, "honey") && player.getDeltaMovement().y < -0.08) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x * 0.75, -0.08, v.z * 0.75);
                player.fallDistance = 0.0f;
            }
        }

        // 1b. Chicken Feather Glide (smooth authentic slow descent, zero fake potion!)
        if (!player.onGround() && !player.isInWater() && !player.isShiftKeyDown()
                && player.getDeltaMovement().y < -0.14 && hasBioPassiveOrGrafted(player, BIO_CHICKEN_EGG)) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, -0.14, v.z);
            player.fallDistance = 0.0f;
        }

        // 1c. Soul Sand Bubble Column underwater propulsion
        if (player.isInWater() && !player.isShiftKeyDown() && EntityBlockMiningHandler.hasBlockSpecial(player, "soul_sand")) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, Math.min(0.65, Math.max(v.y + 0.12, 0.35)), v.z);
            player.setAirSupply(player.getMaxAirSupply());
        }

        // 1d. Ice low-friction sprint slide boost
        if (player.onGround() && player.isSprinting() && EntityBlockMiningHandler.hasBlockSpecial(player, "ice")) {
            Vec3 v = player.getDeltaMovement();
            double horizSq = v.x * v.x + v.z * v.z;
            if (horizSq > 0.01 && horizSq < 0.22) {
                player.setDeltaMovement(v.x * 1.12, v.y, v.z * 1.12);
            }
        }

        // 1e. Authentic TRAIT_BLOCK_PHASE sneak-wall phasing (slip cleanly through 1-2 block walls!)
        if (!player.level().isClientSide && player.horizontalCollision && player.isShiftKeyDown()
                && ModMechanicSeverHandler.hasActiveTraitOrGrafted(player, ISeveredCapability.TRAIT_BLOCK_PHASE)) {
            long now = player.level().getGameTime();
            if (now >= player.getPersistentData().getLong(TAG_PHASE_CD)) {
                Vec3 look = player.getLookAngle();
                Vec3 h = new Vec3(look.x, 0, look.z);
                if (h.lengthSqr() > 1e-4) {
                    h = h.normalize();
                    for (double dist : new double[]{1.65, 2.65}) {
                        Vec3 dest = player.position().add(h.scale(dist));
                        BlockPos bp = BlockPos.containing(dest);
                        if (player.level().getWorldBorder().isWithinBounds(bp)
                                && player.level().getBlockState(bp).getCollisionShape(player.level(), bp).isEmpty()
                                && player.level().getBlockState(bp.above()).getCollisionShape(player.level(), bp.above()).isEmpty()) {
                            player.getPersistentData().putLong(TAG_PHASE_CD, now + 8L);
                            player.teleportTo(dest.x, player.getY(), dest.z);
                            if (player.level() instanceof ServerLevel sl) {
                                sl.sendParticles(ParticleTypes.END_ROD, dest.x, dest.y + 1.0, dest.z, 12, 0.25, 0.5, 0.25, 0.04);
                                sl.playSound(null, bp, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 1.5f);
                            }
                            break;
                        }
                    }
                }
            }
        }

        // 2. Water / Lava Surface Walk (sneak to dive)
        if (!player.isShiftKeyDown()) {
            BlockPos feet = player.blockPosition();
            FluidState fFeet = player.level().getFluidState(feet);
            FluidState fBelow = player.level().getFluidState(feet.below());
            boolean onWater = (fFeet.is(FluidTags.WATER) || fBelow.is(FluidTags.WATER))
                    && hasBioPassiveOrGrafted(player, BIO_WATER_WALK);
            boolean onLava = (fFeet.is(FluidTags.LAVA) || fBelow.is(FluidTags.LAVA))
                    && hasBioPassiveOrGrafted(player, BIO_LAVA_WALK);
            if (onWater || onLava) {
                Vec3 v = player.getDeltaMovement();
                if (v.y < 0.08) {
                    player.setDeltaMovement(v.x, fFeet.isEmpty() ? 0.0 : 0.14, v.z);
                    player.setOnGround(true);
                    player.fallDistance = 0.0f;
                }
            }
        }

        // 3. Vex Phase Walk tick + slip through 1-block walls cleanly
        SeveredCapabilityProvider.get(player).ifPresent(cap -> {
            int rem = cap.getPhaseWalkTicks();
            if (rem > 0) {
                if (!player.level().isClientSide) {
                    cap.setPhaseWalkTicks(rem - 1);
                    if (player.horizontalCollision && !player.isShiftKeyDown()) {
                        Vec3 look = player.getLookAngle();
                        Vec3 h = new Vec3(look.x, 0, look.z);
                        if (h.lengthSqr() > 1e-4) {
                            h = h.normalize();
                            Vec3 stepPos = player.position().add(h.scale(1.65));
                            BlockPos bp = BlockPos.containing(stepPos);
                            if (player.level().getWorldBorder().isWithinBounds(bp)
                                    && player.level().getBlockState(bp).getCollisionShape(player.level(), bp).isEmpty()
                                    && player.level().getBlockState(bp.above()).getCollisionShape(player.level(), bp.above()).isEmpty()) {
                                player.teleportTo(stepPos.x, player.getY(), stepPos.z);
                            }
                        }
                    }
                }
            }
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeathSlimeSplitAndInfect(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity dying = event.getEntity();
        if (!(dying.level() instanceof ServerLevel sl)) {
            return;
        }
        if (dying instanceof ServerPlayer sp) {
            if (hasBioPassiveOrGrafted(sp, BIO_SLIME_SPLIT)) {
                long now = sl.getGameTime();
                long cdEnd = sp.getPersistentData().getLong("abovethememe:slime_split_cd");
                if (now >= cdEnd) {
                    event.setCanceled(true);
                    sp.getPersistentData().putLong("abovethememe:slime_split_cd", now + 1200L);
                    sp.setHealth(Math.max(4.0f, sp.getMaxHealth() * 0.5f));
                    sp.setDeltaMovement(0.0, 0.55, 0.0);
                    sp.hurtMarked = true;
                    sl.sendParticles(ParticleTypes.ITEM_SLIME, sp.getX(), sp.getY() + 0.6, sp.getZ(), 24, 0.5, 0.5, 0.5, 0.1);
                    sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.1f, 1.0f);
                    Mob decoy = spawnAlliedMobForLiving(sl, sp, "minecraft:slime", sp.getX() + 0.5, sp.getY() + 0.25, sp.getZ());
                    if (decoy instanceof Slime slimeDecoy) {
                        slimeDecoy.setSize(2, true);
                    }
                    ConceptSight.tell(sp, Component.literal("✦ [史莱姆分裂替身] 消耗分身抵消致命伤害！")
                            .withStyle(ChatFormatting.GREEN), true);
                    return;
                }
                sl.sendParticles(ParticleTypes.ITEM_SLIME, sp.getX(), sp.getY() + 0.6, sp.getZ(), 20, 0.4, 0.4, 0.4, 0.08);
                sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.9f);
                for (int c = 0; c < 2; c++) {
                    Mob spawned = spawnAlliedMobForLiving(sl, sp, "minecraft:slime",
                            sp.getX() + (c == 0 ? -0.45 : 0.45), sp.getY() + 0.25, sp.getZ());
                    if (spawned instanceof Slime slimeChild) {
                        slimeChild.setSize(2, true);
                    }
                }
            }
            return;
        }
        ResourceLocation mobTypeRl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(dying.getType());
        if (!(dying instanceof Slime) && !(dying instanceof MagmaCube)
                && !(dying instanceof EnderDragon) && !(dying instanceof WitherBoss) && !(dying instanceof Warden)
                && dying instanceof Mob mob
                && (mobTypeRl == null || !isUnsafeWitherStormInternalEntity(mobTypeRl.toString()))
                && !com.abovethememe.core.sin.SinScoreTracker.isBossEntity(mob)
                && mob.getMaxHealth() < 200.0f
                && hasBioPassiveOrGrafted(mob, BIO_SLIME_SPLIT)
                && mob.getPersistentData().getInt("abovethememe:split_gen") < 2) {
            int nextGen = mob.getPersistentData().getInt("abovethememe:split_gen") + 1;
            sl.sendParticles(ParticleTypes.ITEM_SLIME, mob.getX(), mob.getY() + 0.5, mob.getZ(), 20, 0.4, 0.4, 0.4, 0.08);
            for (int c = 0; c < 2; c++) {
                Entity child = null;
                try {
                    child = mob.getType().create(sl);
                    if (child instanceof Mob clone) {
                        clone.getPersistentData().putInt("abovethememe:split_gen", nextGen);
                        clone.getPersistentData().putBoolean("abovethememe:no_boss_dupe", true);
                        clone.moveTo(mob.getX() + (c == 0 ? -0.45 : 0.45), mob.getY() + 0.25, mob.getZ(), mob.getYRot(), mob.getXRot());
                        clone.setPersistenceRequired();
                        if (clone instanceof Zombie z) {
                            z.setBaby(true);
                        } else if (clone instanceof AgeableMob age) {
                            age.setBaby(true);
                        }
                        AttributeInstance maxHp = clone.getAttribute(Attributes.MAX_HEALTH);
                        if (maxHp != null) {
                            Port.removeModifier(maxHp, SLIME_SPLIT_HP_UUID);
                            maxHp.addPermanentModifier(Port.modifier(
                                    SLIME_SPLIT_HP_UUID, "Slime Split Clone", -0.5 * nextGen / (nextGen + 0.5), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                        }
                        clone.setHealth(Math.max(2.0f, clone.getMaxHealth()));
                        clone.setDeltaMovement(c == 0 ? -0.25 : 0.25, 0.35, 0.0);
                        sl.addFreshEntity(clone);
                    } else {
                        safeDiscard(child);
                    }
                } catch (Throwable ignored) {
                    safeDiscard(child);
                }
            }
        }
        if (dying.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        LivingEntity killer = src instanceof LivingEntity le ? le : dying.getLastHurtByMob();
        if (killer != null && dying instanceof Villager villager
                && !(killer instanceof Zombie && !hasSeveredBio(killer, BIO_ZOMBIE_INFECT))
                && hasBioPassiveOrGrafted(killer, BIO_ZOMBIE_INFECT)) {
            ZombieVillager zv = EntityType.ZOMBIE_VILLAGER.create(sl);
            if (zv != null) {
                zv.moveTo(dying.getX(), dying.getY(), dying.getZ(), dying.getYRot(), dying.getXRot());
                zv.setPersistenceRequired();
                zv.setVillagerData(villager.getVillagerData());
                zv.setVillagerXp(villager.getVillagerXp());
                zv.setTradeOffers(villager.getOffers().copy());
                zv.setGossips(villager.getGossips().store(NbtOps.INSTANCE));
                if (killer instanceof Player own) {
                    zv.getPersistentData().putUUID(TAG_ALLIED_OWNER, own.getUUID());
                    zv.getPersistentData().putLong(TAG_ALLIED_EXPIRE, sl.getGameTime() + 1200L);
                }
                sl.addFreshEntity(zv);
                sl.playSound(null, dying.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.HOSTILE, 1.0f, 1.0f);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTickWitherStormMechanics(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (!ACTIVE_TRACTOR_BEAMS.isEmpty()) {
            Iterator<Map.Entry<UUID, ActiveTractorBeam>> it = ACTIVE_TRACTOR_BEAMS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ActiveTractorBeam> entry = it.next();
                ActiveTractorBeam beam = entry.getValue();
                ServerLevel sl = event.getServer().getLevel(beam.dimension);
                Entity e = sl != null ? sl.getEntity(entry.getKey()) : null;
                if (!(e instanceof LivingEntity caster) || !caster.isAlive()) {
                    it.remove();
                    continue;
                }
                beam.remainingTicks--;
                boolean applyCrush = (beam.remainingTicks % 10) == 0;
                tickTractorBeamStep(sl, caster, applyCrush);
                if (beam.remainingTicks % 2 == 0) {
                    Vec3 eye = caster.getEyePosition();
                    Vec3 rawLook = caster.getLookAngle();
                    Vec3 look = rawLook.lengthSqr() > 1e-6 ? rawLook.normalize() : new Vec3(0, 0, 1);
                    sendTractorBeamPacket(sl, caster, eye, look);
                }
                if (beam.remainingTicks % 10 == 0) {
                    SoundEvent loopSfx = resolveWitherStormSound(
                            "WITHER_STORM_TRACTOR_BEAM", "wither_storm_tractor_beam", SoundEvents.BEACON_AMBIENT);
                    sl.playSound(null, caster.blockPosition(), loopSfx, SoundSource.PLAYERS, 1.1f, 0.8f);
                }
                if (beam.remainingTicks <= 0) {
                    it.remove();
                }
            }
        }
        if (!ACTIVE_BLOCK_CLUSTERS.isEmpty()) {
            Iterator<Map.Entry<UUID, ThrownBlockCluster>> it = ACTIVE_BLOCK_CLUSTERS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ThrownBlockCluster> entry = it.next();
                ThrownBlockCluster tc = entry.getValue();
                ServerLevel sl = event.getServer().getLevel(tc.dimension);
                if (sl == null) {
                    it.remove();
                    continue;
                }
                Entity cluster = sl.getEntity(tc.clusterUuid);
                Entity casterEnt = sl.getEntity(tc.casterUuid);
                LivingEntity caster = casterEnt instanceof LivingEntity le ? le : null;
                tc.remainingTicks--;
                if (cluster == null || !cluster.isAlive()) {
                    triggerBlockClusterImpact(sl, null, caster, tc.lastPos);
                    it.remove();
                    continue;
                }
                tc.lastPos = cluster.position();
                boolean hitEnemy = !sl.getEntitiesOfClass(LivingEntity.class, cluster.getBoundingBox().inflate(1.35),
                        t -> t != caster && t.isAlive() && !isAlliedTo(t, caster)).isEmpty();
                boolean hitSurface = cluster.onGround() || cluster.horizontalCollision || cluster.verticalCollision;
                if (hitEnemy || hitSurface) {
                    triggerBlockClusterImpact(sl, cluster, caster, tc.lastPos);
                    cluster.discard();
                    it.remove();
                } else if (tc.remainingTicks <= 0) {
                    cluster.discard();
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        PORTABLE_MERCHANTS.remove(id);
        ACTIVE_TRACTOR_BEAMS.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PORTABLE_MERCHANTS.clear();
        ACTIVE_TRACTOR_BEAMS.clear();
        ACTIVE_BLOCK_CLUSTERS.clear();
        ANY_SUMMON_SEVERED = false;
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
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
import net.minecraftforge.event.ForgeEventFactory;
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
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Creeper;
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
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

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

/**
 * Full-spectrum Native Mob Mechanics, Active Skill Casting [G]/[V], Real Biological Passives,
 * Parasite Evolution & Hive Domains, Faction Affinity, and Unknown-Mod Sniffed Ability Execution.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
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
    public static final String BIO_COW_MILK = "bio:cow_milk";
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
    public static final String BIO_UNDEAD_SUNBURN = "bio:undead_sunburn";
    public static final String BIO_WATER_SENSITIVE = "bio:water_sensitive";
    public static final String BIO_SLIME_SPLIT = "bio:slime_split";
    public static final String BIO_ZOMBIE_INFECT = "bio:zombie_infect";
    public static final String BIO_CAT_REPEL = "bio:cat_repel";
    private static final String TAG_WS_CORE_SHIELD_CD = "abovethememe:ws_core_shield_cd";
    private static final UUID SLIME_SPLIT_HP_UUID = UUID.fromString("e4a19c22-55aa-4b10-9101-aa1122334455");

    public static final String TAG_ALLIED_OWNER = "abovethememe:allied_owner";
    public static final String TAG_ALLIED_EXPIRE = "abovethememe:allied_expire";
    private static final String TAG_FLIGHT_GRANTED = "abovethememe:flight_granted";
    private static final String TAG_SKILL_COOLDOWN = "abovethememe:native_skill_cd";
    private static final String TAG_WITCH_HEAL_CD = "abovethememe:witch_heal_cd";
    private static final String TAG_AXOLOTL_CD = "abovethememe:axolotl_cd";
    private static final String TAG_WOOL_CD = "abovethememe:wool_cd";
    private static final String TAG_MILK_CD = "abovethememe:milk_cd";
    private static final String TAG_SNIFFER_TICKS = "abovethememe:sniffer_dig_ticks";
    private static final String TAG_SNIFFER_CD = "abovethememe:sniffer_cd";
    private static final String TAG_PHASE_CD = "abovethememe:block_phase_cd";

    private static final ThreadLocal<Boolean> IN_NATIVE_PROXY = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> IN_BOOM_SPREAD = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<List<Entity>> CAPTURED_PROJECTILES = new ThreadLocal<>();

    private record HiveDomain(ResourceKey<Level> dim, Vec3 center, UUID ownerUuid, String effectId, long expireTick) {}

    private static final List<HiveDomain> HIVE_DOMAINS = new ArrayList<>();
    private static final Map<UUID, CachedMerchantState> PORTABLE_MERCHANTS = new HashMap<>();

    private static final class CachedMerchantState {
        PortableConceptMerchant merchant;
        long lastRestockTick;
    }

    private static final List<String> PROJ_KEYWORDS = List.of(
            "acid", "bile", "spit", "spike", "orb", "spear", "fireball",
            "ice", "lightning", "bomb", "laser", "bolt", "bullet", "projectile",
            "missile", "shot", "breath"
    );

    private static final List<String> CORROSION_EFFECT_CANDIDATES = List.of(
            "srpsystem:nude", "spore:corrosion", "sculkhorde:corroding", "legendary_monsters:broken_armor"
    );

    private NativeMobMechanicEngine() {
    }

    public static String detectNativeActiveSkill(LivingEntity target) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String typeStr = id != null ? id.toString() : "minecraft:zombie";
        String ns = id != null ? id.getNamespace() : "minecraft";
        String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";
        String name = target.getDisplayName().getString();

        if (target instanceof Warden || path.contains("warden")) {
            return "warden_sonic|" + typeStr + "|监守者穿墙音爆";
        }
        if (path.contains("obliterator") || (ns.contains("legendary") && path.contains("laser"))) {
            return "obliterator_laser|" + typeStr + "|" + name + " 四重湮灭激光";
        }
        if (path.contains("gorgon") || path.contains("medusa") || path.contains("cockatrice")) {
            return "gorgon_petrify|" + typeStr + "|" + name + " 石化凝视射线";
        }
        if (path.contains("siren")) {
            return "siren_charm|" + typeStr + "|" + name + " 海妖魅惑拉扯";
        }
        if (path.contains("hydra")) {
            return "hydra_acid|" + typeStr + "|" + name + " 九头蛇多头毒液";
        }
        if (target instanceof EnderDragon || path.contains("dragon")) {
            return "dragon_breath|" + typeStr + "|" + name + " 真龙吐息";
        }
        if (ModEntityDeepInspector.isWitherStorm(target)) {
            return "wither_storm_flaming_skull|witherstormmod:flaming_wither_skull|凋灵风暴·烈焰凋灵之首齐射";
        }
        if (target instanceof WitherBoss || path.contains("wither")) {
            return "wither_skull|" + typeStr + "|" + name + " 凋灵之首";
        }
        if (target instanceof Guardian || target instanceof ElderGuardian) {
            return "guardian_laser|" + typeStr + "|" + name + " 棱镜聚能射线";
        }
        if (target instanceof Vex || path.contains("vex") || path.contains("ghost")
                || path.contains("wraith") || path.contains("specter")) {
            return "vex_phase|" + typeStr + "|" + name + " 幽灵相位穿墙";
        }
        if (target instanceof Witch) {
            return "witch_rain|" + typeStr + "|女巫药水暴雨";
        }
        if (target instanceof Ravager) {
            return "ravager_roar|" + typeStr + "|劫掠兽震地咆哮";
        }
        if (target instanceof Goat || path.contains("charger") || path.contains("bull") || path.contains("rhino")) {
            return "ram_charge|" + typeStr + "|" + name + " 暴力冲撞突袭";
        }
        if (target instanceof Evoker || path.contains("evoker")) {
            return "evoker_fangs|" + typeStr + "|" + name + " 唤魔尖牙阵";
        }
        if (target instanceof Shulker || path.contains("shulker")) {
            return "shulker_bullet|" + typeStr + "|" + name + " 追踪浮空弹";
        }
        if (target instanceof Creeper || path.contains("creeper") || path.contains("griefer") || path.contains("bomber")) {
            return "creeper_blast|" + typeStr + "|" + name + " 自爆冲击波";
        }
        if (target instanceof EnderMan || path.contains("enderman")) {
            return "enderman_tp|" + typeStr + "|" + name + " 末影瞬移";
        }
        if (target instanceof Blaze || target instanceof Ghast) {
            return "blaze_fireball|" + typeStr + "|" + name + " 烈焰火球齐射";
        }
        if (target instanceof RangedAttackMob) {
            return "ranged|" + typeStr + "|" + name + " 原生弹幕";
        }
        if (!"minecraft".equals(ns) && !AboveTheMemeMod.MOD_ID.equals(ns)) {
            ResourceLocation modProj = ModEntityDeepInspector.findBestEntityProjectile(target);
            if (modProj != null) {
                return "mod_proj|" + modProj + "|" + name + " 原生弹幕";
            }
        }
        if (target instanceof IronGolem || target.getMaxHealth() >= 80.0f
                || path.contains("titan") || path.contains("golem") || path.contains("giant")) {
            return "titan_smash|" + typeStr + "|" + name + " 震地落雷冲击";
        }
        return "";
    }

    public static String detectSecondaryActiveSkill(LivingEntity target) {
        if (ModEntityDeepInspector.isWitherStorm(target)) {
            return "wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束";
        }
        if (ModMechanicInspector.isParasiteOrFungalOrSculk(target)) {
            String infEff = ModMechanicInspector.findModInfectionEffect(target);
            if (infEff.isEmpty()) {
                infEff = "minecraft:wither";
            }
            return "hive_domain|" + infEff + "|" + target.getDisplayName().getString() + " 寄群腐化领域";
        }
        return "";
    }

    @Nullable
    public static ResourceLocation findModProjectileInNamespace(String ns) {
        for (EntityType<?> t : ForgeRegistries.ENTITY_TYPES.getValues()) {
            ResourceLocation rl = ForgeRegistries.ENTITY_TYPES.getKey(t);
            if (rl == null || !ns.equals(rl.getNamespace())) {
                continue;
            }
            String p = rl.getPath().toLowerCase(Locale.ROOT);
            for (String kw : PROJ_KEYWORDS) {
                if (p.contains(kw)) {
                    return rl;
                }
            }
        }
        return null;
    }

    public static List<String> detectBioPassives(LivingEntity target) {
        List<String> out = new ArrayList<>();
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String typeStr = id != null ? id.toString() : "minecraft:zombie";
        String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";

        boolean isFlier = target instanceof FlyingMob
                || target.getAttributes().hasAttribute(Attributes.FLYING_SPEED)
                || target instanceof EnderDragon
                || target instanceof Blaze
                || target instanceof Phantom
                || target instanceof Vex
                || target instanceof Bee
                || target instanceof Allay
                || path.contains("dragon") || path.contains("fly") || path.contains("wing")
                || path.contains("phantom") || path.contains("bat");
        if (isFlier) {
            out.add(BIO_FLIGHT);
        }
        if (target instanceof Spider || path.contains("spider") || path.contains("climb") || path.contains("crawler")) {
            out.add(BIO_WALL_CLIMB);
        }
        if (target instanceof EnderMan || path.contains("enderman")) {
            out.add(BIO_ARROW_DODGE);
        }
        if (target instanceof WaterAnimal || target.canBreatheUnderwater()
                || target instanceof Drowned || target instanceof Guardian) {
            out.add(BIO_AQUATIC);
        }
        if (ModMechanicInspector.isParasiteOrFungalOrSculk(target)) {
            out.add(BIO_PARASITE_PREFIX + typeStr);
            out.add(BIO_SPORE_EVOLUTION);
            out.add(BIO_ARMOR_SHRED);
            out.add(BIO_BOOM_SPREAD);
        }
        boolean modded = id != null && !"minecraft".equals(id.getNamespace());
        if (modded && (id.getNamespace().contains("titan") || path.contains("titan") || path.contains("coloss")
                || target.getMaxHealth() >= 400.0f)) {
            out.add(BIO_TITAN_UNSTOPPABLE);
        }
        if (target instanceof IronGolem || target instanceof Ravager
                || path.contains("golem") || path.contains("ravager")) {
            out.add(BIO_IRON_LAUNCH);
        }
        if (target instanceof Guardian || target instanceof ElderGuardian) {
            out.add(BIO_THORNS);
        }
        if (target instanceof Pufferfish || target instanceof Bee || target instanceof CaveSpider) {
            out.add(BIO_VENOM_SPINES);
        }
        if (target instanceof Witch) {
            out.add(BIO_MAGIC_RESIST);
        }
        if (target instanceof Slime || target instanceof MagmaCube || target instanceof Frog) {
            out.add(BIO_SLIME_BOUNCE);
        }
        if (target instanceof Axolotl) {
            out.add(BIO_AXOLOTL_FEIGN);
        }
        if (target instanceof Allay) {
            out.add(BIO_ALLAY_MAGNET);
        }
        if (target instanceof Cow || target instanceof MushroomCow || target instanceof Goat) {
            out.add(BIO_COW_MILK);
        }
        if (target instanceof Sheep) {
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
        if (target instanceof AbstractVillager) {
            out.add(BIO_VILLAGER_TRADE);
        }
        if (target instanceof AbstractPiglin) {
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
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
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
        if (target.getMobType() == MobType.UNDEAD) {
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
        if (BIO_COW_MILK.equals(passiveSpec)) return "[真实生态] 奶牛产奶体制 (Milkable)";
        if (BIO_SHEEP_WOOL.equals(passiveSpec)) return "[真实生态] 绵羊产毛体制 (Shearable)";
        if (BIO_CHICKEN_EGG.equals(passiveSpec)) return "[真实生态] 羽翼滑翔与产蛋 (Feather Glide & Egg)";
        if (BIO_SHULKER_SHELL.equals(passiveSpec)) return "[真实生理] 潜影贝闭壳护甲 (Shulker Shell)";
        if (BIO_ENDERMAN_CARRY.equals(passiveSpec)) return "[真实生理] 末影徒手搬运方块 (Block Carry)";
        if (BIO_VILLAGER_TRADE.equals(passiveSpec)) return "[真实生态] 随身村民交易与折扣 (Villager Trade)";
        if (BIO_PIGLIN_BARTER.equals(passiveSpec)) return "[真实生态] 猪灵黄金以物易物 (Piglin Barter)";
        if (BIO_SNOW_TRAIL.equals(passiveSpec)) return "[真实生理] 雪傀儡踏雪成霜与连发雪球";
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
        if ("bio:climate_nether".equals(passiveSpec)) return "[气候法则 #9] 移动下界炽热场 (Nether Aura)";
        if ("bio:climate_cold".equals(passiveSpec)) return "[气候法则 #9] 移动极寒冻雪场 (Cold Aura)";
        if ("rule:keep_inventory".equals(passiveSpec)) return "[死亡法则 #15] 个人死亡不掉落 (Keep Inventory)";
        if ("rule:force_drop".equals(passiveSpec)) return "[死亡法则 #15] 死亡全爆出锁定 (Force Drop)";
        if (passiveSpec != null && passiveSpec.startsWith(BIO_PARASITE_PREFIX)) {
            return "[真实生态] 寄群/真菌击杀同化召唤 (" + passiveSpec.substring(BIO_PARASITE_PREFIX.length()) + ")";
        }
        return "[真实生理] " + passiveSpec;
    }

    public static String describeBioPassiveDetail(String passiveSpec) {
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
        if (BIO_VENOM_SPINES.equals(passiveSpec)) return "受击自动给近战敌人挂剧毒 III 并弹开";
        if (BIO_MAGIC_RESIST.equals(passiveSpec)) return "85% 魔法与药水伤害减免，低血量触发瞬回再生";
        if (BIO_SLIME_BOUNCE.equals(passiveSpec)) return "完全免疫摔落伤害，落地自动回弹（潜行停弹）";
        if (BIO_AXOLOTL_FEIGN.equals(passiveSpec)) return "血量低于 35% 自动隐身+强力再生并清空周围仇恨";
        if (BIO_ALLAY_MAGNET.equals(passiveSpec)) return "自动吸附周围 12 格内所有掉落物与经验球";
        if (BIO_WATER_WALK.equals(passiveSpec)) return "贴用或持握即可在水面上直接行走奔跑（潜行下潜）";
        if (BIO_LAVA_WALK.equals(passiveSpec)) return "可在岩浆表面自由行走并获得抗火保护";
        if (BIO_KINDNESS_MEME.equals(passiveSpec)) return "攻击转为 0 伤害善良感化并强制传播模因；切下即解除感染，可贴给他人或武器";
        if (BIO_MADUBIAO_MEME.equals(passiveSpec)) return "攻击概率植入皮肉马形徽章或加速 +15% 化马异化（旁观可见）";
        if (BIO_BITTER_MELANCHOLY.equals(passiveSpec)) return "攻击概率传递苦闷抑郁侵蚀或加速 +15% 抑郁异化（100% 后不可逆直至抑郁而终）";
        if (BIO_COW_MILK.equals(passiveSpec)) return "拿空桶（潜行右键自己或他人右键你）真实挤出一桶牛奶并净化异常；拿碗盛蘑菇煲！";
        if (BIO_SHEEP_WOOL.equals(passiveSpec)) return "拿剪刀（潜行右键自己或他人右键你）真实剪下 1~3 块羊毛（30秒自动长齐）";
        if (BIO_CHICKEN_EGG.equals(passiveSpec)) return "真实羽毛滑翔免摔伤 + 定时下蛋 + 按 [G] 随时产蛋/丢蛋";
        if (BIO_SHULKER_SHELL.equals(passiveSpec)) return "潜行时闭壳防御：减免 80% 伤害并 100% 反弹箭矢与弹射物！";
        if (BIO_ENDERMAN_CARRY.equals(passiveSpec)) return "按 [G] 徒手精准搬起前方整块方块，再按 [G] 原样放下！";
        if (BIO_VILLAGER_TRADE.equals(passiveSpec)) return "按 [G] 或他人空手右键开启随身绿宝石交易 + 永久村庄英雄折扣";
        if (BIO_PIGLIN_BARTER.equals(passiveSpec)) return "拿金锭（潜行右键自己或他人右键）真实触发原版猪灵以物易物掉落！";
        if (BIO_SNOW_TRAIL.equals(passiveSpec)) return "行走铺出真实雪层（潜行停止） + 按 [G] 连发高击退冰霜雪球";
        if (BIO_BEE_POLLINATE.equals(passiveSpec)) return "走过农作物与树苗自动播撒花粉并真实骨粉催熟生长！";
        if (BIO_SNIFFER_DIG.equals(passiveSpec)) return "在草方块/泥土/苔藓上潜行 1.5 秒，真实刨出火把花种子与瓶子草荚果！";
        if (BIO_WITHER_STORM_TRACTOR.equals(passiveSpec)) return "切下瘫痪风暴牵引光束与吸怪；贴用解锁按 [G] 释放真实紫色牵引光束拉扯/抛飞敌人！";
        if (BIO_WITHER_STORM_DEVOUR.equals(passiveSpec)) return "切下锁定风暴吞噬进化并停止撕裂地形；贴用解锁按 [G] 掀起方块簇轰砸敌人！";
        if (BIO_WITHER_STORM_CORE.equals(passiveSpec)) return "切下击碎命令方块保护并解除无敌阶段；贴用免疫凋零腐败并在致命/重创时触发核心护盾！";
        if (BIO_UNDEAD_SUNBURN.equals(passiveSpec)) return "切下后亡灵白天不再自燃！贴给任意生物或玩家，见光即燃（戴头盔/遮阴/入水可防）！";
        if (BIO_WATER_SENSITIVE.equals(passiveSpec)) return "切下后末影人/烈焰人/雪傀儡可安全下水淋雨！贴给任意生物或玩家则遇水淋雨持续掉血！";
        if (BIO_SLIME_SPLIT.equals(passiveSpec)) return "切下后大史莱姆死亡不再分裂！贴给普通生物死亡分裂为 2 个小型分身，贴给自己濒死分裂替身保命！";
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
        if (passiveSpec != null && passiveSpec.startsWith(BIO_PARASITE_PREFIX)) {
            return "击杀生物后将其真实同化为你的友方寄生/真菌仆从帮你作战";
        }
        return "永久获得该生物真实被动机制";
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
                    || k.startsWith("active_skill:wither_skull|")
                    || k.startsWith("active_skill:shulker_bullet|")
                    || k.startsWith("active_skill:witch_rain|")
                    || k.startsWith("active_skill:mod_proj|")
                    || k.startsWith("active_skill:hydra_acid|")
                    || k.startsWith("active_skill:dragon_breath|")
                    || k.startsWith("active_skill:wither_storm_flaming_skull|")) {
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
            set.addAll(cap.getBorrowedActiveSkills());
        }
        ItemStack main = entity.getMainHandItem();
        if (!main.isEmpty()) {
            set.addAll(ConceptItemGrafting.getGraftedActiveSkills(main));
            addBioLinkedSkills(ConceptItemGrafting.getGraftedBioPassives(main), set);
            addBlockSpecialLinkedSkills(main, set);
        }
        ItemStack off = entity.getOffhandItem();
        if (!off.isEmpty()) {
            set.addAll(ConceptItemGrafting.getGraftedActiveSkills(off));
            addBioLinkedSkills(ConceptItemGrafting.getGraftedBioPassives(off), set);
            addBlockSpecialLinkedSkills(off, set);
        }
        for (EquipmentSlot armorSlot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack eq = entity.getItemBySlot(armorSlot);
            if (!eq.isEmpty()) {
                addBlockSpecialLinkedSkills(eq, set);
            }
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
            if (BIO_WITHER_STORM_TRACTOR.equals(p)) {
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

        applyEvoAttr(entity, Attributes.MAX_HEALTH, "evo:hp", stage * 10.0);
        applyEvoAttr(entity, Attributes.ATTACK_DAMAGE, "evo:atk", stage * 4.0);
        applyEvoAttr(entity, Attributes.ARMOR, "evo:armor", stage * 4.0);
        applyEvoAttr(entity, Attributes.MOVEMENT_SPEED, "evo:spd", stage * 0.02);

        boolean titan = hasBioPassiveOrGrafted(entity, BIO_TITAN_UNSTOPPABLE);
        applyEvoAttr(entity, Attributes.KNOCKBACK_RESISTANCE, "titan:kb", titan ? 1.0 : 0.0);
        Attribute reachAttr = ForgeMod.ENTITY_REACH.get();
        if (reachAttr != null) {
            applyEvoAttr(entity, reachAttr, "titan:reach", titan ? 2.0 : (stage >= 2 ? 1.0 : 0.0));
        }
    }

    private static void applyEvoAttr(LivingEntity entity, Attribute attr, String key, double val) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) {
            return;
        }
        UUID uuid = UUID.nameUUIDFromBytes(("abovethememe:" + key).getBytes(StandardCharsets.UTF_8));
        AttributeModifier existing = inst.getModifier(uuid);
        if (Math.abs(val) <= 1e-6) {
            if (existing != null) {
                inst.removeModifier(uuid);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - val) <= 1e-6) {
            return;
        }
        if (existing != null) {
            inst.removeModifier(uuid);
        }
        inst.addTransientModifier(new AttributeModifier(uuid, "Concept Evolution " + key, val, AttributeModifier.Operation.ADDITION));
    }

    public static boolean executeNativeOnHit(ServerLevel sl, LivingEntity attacker, LivingEntity victim, String entityTypeId) {
        if (sl == null || attacker == null || victim == null || !victim.isAlive() || IN_NATIVE_PROXY.get()) {
            return false;
        }
        ResourceLocation rl = ResourceLocation.tryParse(entityTypeId);
        EntityType<?> type = rl != null ? ForgeRegistries.ENTITY_TYPES.getValue(rl) : null;
        if (type == null) {
            return false;
        }
        Entity created = null;
        int oldInvuln = victim.invulnerableTime;
        try {
            created = type.create(sl);
            if (!(created instanceof Mob proxy)) {
                if (created != null) {
                    created.discard();
                }
                return false;
            }
            proxy.setPos(attacker.getX(), attacker.getY(), attacker.getZ());
            proxy.setYRot(attacker.getYRot());
            float hpBefore = victim.getHealth();
            victim.invulnerableTime = 0;

            IN_NATIVE_PROXY.set(true);
            boolean hit = proxy.doHurtTarget(victim);

            if (victim.isAlive() && hpBefore - victim.getHealth() > 8.0f) {
                victim.setHealth(Math.max(1.0f, hpBefore - 8.0f));
            }
            return hit;
        } catch (Throwable ignored) {
            return false;
        } finally {
            victim.invulnerableTime = oldInvuln;
            IN_NATIVE_PROXY.set(false);
            if (created != null) {
                created.discard();
            }
        }
    }

    public static void castActiveSkill(ServerPlayer player, boolean cycleOnly) {
        List<String> skills = collectAllAvailableActiveSkills(player);
        if (skills.isEmpty()) {
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.none")
                    .withStyle(ChatFormatting.GRAY), true);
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
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.switched", label)
                    .withStyle(ChatFormatting.GOLD), true);
            return;
        }

        castSkillSpec(player.serverLevel(), player, skills.get(idx));
    }

    public static boolean castSkillSpec(ServerLevel sl, ServerPlayer player, String spec) {
        if (spec == null || spec.isEmpty()) {
            return false;
        }
        long now = sl.getGameTime();
        long cdUntil = player.getPersistentData().getLong(TAG_SKILL_COOLDOWN);
        if (now < cdUntil) {
            return false;
        }
        player.getPersistentData().putLong(TAG_SKILL_COOLDOWN, now + 20L);

        String[] parts = spec.split("\\|", 3);
        String skillType = parts.length > 0 ? parts[0] : "titan_smash";
        String paramId = parts.length > 1 ? parts[1] : "";
        String label = parts.length > 2 ? parts[2] : skillType;

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        boolean executed = switch (skillType) {
            case "ranged" -> castRangedProxy(sl, player, paramId, eye, look);
            case "mod_proj" -> castModProjectile(sl, player, paramId, eye, look);
            case "summon_ally" -> castSummonAlly(sl, player, paramId, eye, look);
            case "hive_domain" -> castHiveDomain(sl, player, paramId);
            case "obliterator_laser" -> castObliteratorLaser(sl, player, eye, look);
            case "guardian_laser" -> castGuardianLaser(sl, player, eye, look);
            case "vex_phase" -> castVexPhase(sl, player, look);
            case "witch_rain" -> castWitchRain(sl, player, eye, look);
            case "ravager_roar" -> castRavagerRoar(sl, player);
            case "ram_charge" -> castRamCharge(sl, player, eye, look);
            case "gorgon_petrify" -> castGorgonPetrify(sl, player, eye, look);
            case "siren_charm" -> castSirenCharm(sl, player, eye, look);
            case "hydra_acid" -> castHydraAcid(sl, player, eye, look);
            case "warden_sonic" -> castWardenSonicBoom(sl, player, eye, look);
            case "dragon_breath" -> castDragonBreath(sl, player, paramId, eye, look);
            case "creeper_blast" -> castCreeperBlast(sl, player);
            case "enderman_tp" -> castEndermanTeleport(sl, player, eye, look);
            case "evoker_fangs" -> castEvokerFangs(sl, player, eye, look);
            case "shulker_bullet" -> castShulkerBullets(sl, player, eye);
            case "wither_skull" -> castWitherSkull(sl, player, eye, look);
            case "wither_storm_flaming_skull" -> castWitherStormFlamingSkull(sl, player, paramId, eye, look);
            case "wither_storm_tractor" -> castWitherStormTractorBeam(sl, player, eye, look);
            case "wither_storm_devour" -> castWitherStormBlockCluster(sl, player, eye, look);
            case "blaze_fireball" -> castBlazeFireballs(sl, player, eye, look);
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
            case "phase_ghost" -> castVexPhase(sl, player, look);
            case "energy_arc" -> castEnergyArc(sl, player, eye, look);
            case "concept_surge" -> castConceptSurge(sl, player);
            case "ai_dominate" -> castAiDominate(sl, player);
            case "telekinetic_fling" -> castTelekineticFling(sl, player, eye, look);
            case "terrain_chomp" -> castTerrainChomp(sl, player, eye, look);
            case "lay_egg" -> castLayEgg(sl, player, eye, look);
            case "enderman_carry" -> castEndermanCarry(sl, player, eye, look);
            case "villager_trade" -> {
                openPortableVillagerTrade(player);
                yield true;
            }
            case "snow_volley" -> castSnowVolley(sl, player, eye, look);
            default -> castTitanSmash(sl, player, eye, look);
        };

        if (executed) {
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".native_skill.cast", label)
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return executed;
    }

    public static String extractSkillLabel(String skillSpec) {
        if (skillSpec == null || skillSpec.isEmpty()) {
            return "";
        }
        String[] parts = skillSpec.split("\\|", 3);
        return parts.length >= 3 ? parts[2] : skillSpec;
    }

    private static boolean castConceptSurge(ServerLevel sl, ServerPlayer player) {
        sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 28, 1.4, 0.7, 1.4, 0.14);
        sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.3f, 1.25f);
        player.heal(6.0f);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 160, 1, true, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1, true, false));
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            Vec3 push = e.position().subtract(player.position());
            push = push.lengthSqr() > 1e-4 ? push.normalize().scale(1.0) : new Vec3(0.5, 0.0, 0.5);
            e.push(push.x, 0.4, push.z);
            e.hurt(sl.damageSources().magic(), 7.0f);
        }
        return true;
    }

    private static boolean castAiDominate(ServerLevel sl, ServerPlayer player) {
        if (player.isShiftKeyDown()) {
            LivingEntity aimed = findAimedLiving(sl, player, 24.0);
            if (aimed == null) {
                player.displayClientMessage(Component.literal("🧠 潜行集火需先瞄准一个目标生物！").withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            int commanded = 0;
            for (Mob m : sl.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(20.0),
                    mob -> mob != aimed && mob.isAlive())) {
                m.setTarget(aimed);
                sl.sendParticles(ParticleTypes.ENCHANT, m.getX(), m.getY() + m.getBbHeight() + 0.2, m.getZ(), 6, 0.3, 0.2, 0.3, 0.05);
                commanded++;
            }
            sl.playSound(null, player.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.PLAYERS, 1.1f, 1.2f);
            player.displayClientMessage(Component.literal("🧠 AI 支配：号令 " + commanded + " 只生物集体围攻「"
                    + aimed.getDisplayName().getString() + "」！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return commanded > 0;
        }
        List<Mob> mobs = sl.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(16.0),
                m -> m.isAlive() && m instanceof Enemy);
        int affected = 0;
        for (int i = 0; i < mobs.size(); i++) {
            Mob a = mobs.get(i);
            a.setTarget(null);
            if (mobs.size() >= 2) {
                Mob b = mobs.get((i + 1) % mobs.size());
                if (b != a) {
                    a.setTarget(b);
                }
            }
            sl.sendParticles(ParticleTypes.ENCHANT, a.getX(), a.getY() + a.getBbHeight() + 0.2, a.getZ(), 8, 0.3, 0.2, 0.3, 0.05);
            affected++;
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.1f, 1.15f);
        player.displayClientMessage(Component.literal("🧠 AI 仇恨支配：清空自身仇恨并令 " + affected + " 只敌怪陷入内讧！")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static boolean castTelekineticFling(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        int flung = 0;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().expandTowards(look.scale(10.0)).inflate(2.5),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            Vec3 to = e.getEyePosition().subtract(eye);
            if (to.length() <= 11.0 && (to.lengthSqr() < 4.0 || to.normalize().dot(look) > 0.45)) {
                e.hurt(sl.damageSources().mobAttack(player), 10.0f);
                e.setDeltaMovement(look.x * 2.1, 0.95, look.z * 2.1);
                e.hurtMarked = true;
                sl.sendParticles(ParticleTypes.SWEEP_ATTACK, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 3, 0.3, 0.3, 0.3, 0.0);
                if (++flung >= 3) {
                    break;
                }
            }
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 1.1f, 1.25f);
        return flung > 0;
    }

    private static boolean castTerrainChomp(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        BlockPos center = BlockPos.containing(eye.add(look.scale(2.5)));
        int broken = 0;
        if (player.mayBuild()) {
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                if (!sl.getWorldBorder().isWithinBounds(p) || !sl.mayInteract(player, p)) {
                    continue;
                }
                BlockState st = sl.getBlockState(p);
                if (!st.isAir() && st.getDestroySpeed(sl, p) >= 0.0f && st.getDestroySpeed(sl, p) < 40.0f
                        && sl.getBlockEntity(p) == null) {
                    sl.destroyBlock(p, true, player);
                    broken++;
                }
            }
        }
        int bitten = 0;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().expandTowards(look.scale(4.5)).inflate(1.5),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            e.hurt(sl.damageSources().mobAttack(player), 11.0f);
            player.heal(2.5f);
            bitten++;
        }
        sl.playSound(null, center, SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.2f, 0.75f);
        return broken > 0 || bitten > 0;
    }

    private static boolean castLayEgg(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        if (player.isShiftKeyDown()) {
            sl.addFreshEntity(new ItemEntity(sl, player.getX(), player.getY() + 0.3, player.getZ(), new ItemStack(Items.EGG)));
        } else {
            ThrownEgg egg = new ThrownEgg(sl, player);
            egg.setPos(eye.x + look.x * 0.8, eye.y + look.y * 0.8, eye.z + look.z * 0.8);
            egg.shoot(look.x, look.y, look.z, 1.6f, 1.0f);
            sl.addFreshEntity(egg);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castEndermanCarry(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null) {
            return false;
        }
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(6.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        String carried = cap.getCarriedBlockStateId();
        if (carried.isEmpty()) {
            BlockPos pos = hit.getBlockPos();
            if (!player.mayBuild() || !sl.getWorldBorder().isWithinBounds(pos) || !sl.mayInteract(player, pos)) {
                return false;
            }
            BlockState st = sl.getBlockState(pos);
            if (st.isAir() || st.getDestroySpeed(sl, pos) < 0.0f || sl.getBlockEntity(pos) != null
                    || st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    || st.hasProperty(BlockStateProperties.BED_PART)) {
                player.displayClientMessage(Component.literal("👾 该方块不可徒手搬运（基岩/容器/复合方块不可搬）！").withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(st.getBlock());
            if (id == null) {
                return false;
            }
            cap.setCarriedBlockStateId(id.toString());
            sl.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            ConceptKnifeDispatcher.syncSever(player);
            sl.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, 0.3, 0.3, 0.3, 0.08);
            sl.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.2f);
            player.displayClientMessage(Component.literal("👾 末影搬起：「" + st.getBlock().getName().getString() + "」（再按 G 原样放下）")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        } else {
            BlockPos placePos = hit.getBlockPos().relative(hit.getDirection());
            if (!player.mayBuild() || !sl.getWorldBorder().isWithinBounds(placePos) || !sl.mayInteract(player, placePos)) {
                return false;
            }
            if (!sl.getBlockState(placePos).canBeReplaced()) {
                return false;
            }
            ResourceLocation id = ResourceLocation.tryParse(carried);
            Block b = id != null ? ForgeRegistries.BLOCKS.getValue(id) : null;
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
            player.displayClientMessage(Component.literal("👾 末影放下：「" + b.getName().getString() + "」")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        }
    }

    public static void openPortableVillagerTrade(ServerPlayer sp) {
        long now = sp.serverLevel().getGameTime();
        CachedMerchantState state = PORTABLE_MERCHANTS.computeIfAbsent(sp.getUUID(), u -> {
            CachedMerchantState s = new CachedMerchantState();
            s.merchant = new PortableConceptMerchant(sp);
            s.lastRestockTick = now;
            return s;
        });
        if (now - state.lastRestockTick >= 6000L) {
            for (MerchantOffer offer : state.merchant.getOffers()) {
                offer.resetUses();
            }
            state.lastRestockTick = now;
        }
        state.merchant.setTradingPlayer(sp);
        state.merchant.openTradingScreen(sp, Component.literal("随身村民交易"), 5);
    }

    private static final class PortableConceptMerchant implements Merchant {
        private Player tradingPlayer;
        private final MerchantOffers offers = new MerchantOffers();

        PortableConceptMerchant(ServerPlayer owner) {
            this.tradingPlayer = owner;
            offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 3), new ItemStack(Items.ENDER_PEARL, 2), 16, 2, 0.05f));
            offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(Items.GOLDEN_APPLE, 1), 16, 4, 0.05f));
            offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 2), new ItemStack(Items.EXPERIENCE_BOTTLE, 4), 16, 2, 0.05f));
            offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 4), new ItemStack(Items.BLAZE_ROD, 2), 12, 3, 0.05f));
            offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.COOKED_BEEF, 8), 24, 1, 0.05f));
            offers.add(new MerchantOffer(new ItemStack(Items.WHEAT, 16), new ItemStack(Items.EMERALD, 2), 24, 2, 0.05f));
            offers.add(new MerchantOffer(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.EMERALD, 2), 24, 2, 0.05f));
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
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {
        }

        @Override
        public int getVillagerXp() {
            return 250;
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

    private static boolean castSnowVolley(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        for (int i = -1; i <= 1; i++) {
            Vec3 dir = look.add(i * 0.06, 0.02, -i * 0.04).normalize();
            Snowball sb = new Snowball(sl, player);
            sb.setPos(eye.x + dir.x * 0.8, eye.y + dir.y * 0.8, eye.z + dir.z * 0.8);
            sb.shoot(dir.x, dir.y, dir.z, 1.75f, 1.0f);
            sl.addFreshEntity(sb);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.SNOW_GOLEM_SHOOT, SoundSource.PLAYERS, 1.0f, 1.15f);
        return true;
    }

    public static boolean triggerCowMilk(ServerLevel sl, ServerPlayer actor, LivingEntity host, ItemStack held) {
        long now = sl.getGameTime();
        long cd = host.getPersistentData().getLong(TAG_MILK_CD);
        if (!actor.isCreative() && now < cd) {
            actor.displayClientMessage(Component.literal("🥛 产奶冷却中（剩余 " + Math.max(1, (cd - now) / 20) + "s）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (held.is(Items.BUCKET)) {
            if (!actor.isCreative()) {
                host.getPersistentData().putLong(TAG_MILK_CD, now + 200L);
                held.shrink(1);
            }
            ItemStack milk = new ItemStack(Items.MILK_BUCKET);
            if (!actor.getInventory().add(milk)) {
                sl.addFreshEntity(new ItemEntity(sl, actor.getX(), actor.getY() + 0.5, actor.getZ(), milk));
            }
            List<MobEffect> harmful = new ArrayList<>();
            for (MobEffectInstance inst : host.getActiveEffects()) {
                if (inst.getEffect().getCategory() == MobEffectCategory.HARMFUL) {
                    harmful.add(inst.getEffect());
                }
            }
            harmful.forEach(host::removeEffect);
            sl.playSound(null, host.blockPosition(), SoundEvents.COW_MILK, SoundSource.PLAYERS, 1.0f, 1.0f);
            actor.displayClientMessage(Component.literal("🥛 成功从「" + host.getDisplayName().getString() + "」挤出一桶牛奶！")
                    .withStyle(ChatFormatting.WHITE), true);
            return true;
        }
        if (held.is(Items.BOWL)) {
            if (!actor.isCreative()) {
                host.getPersistentData().putLong(TAG_MILK_CD, now + 200L);
                held.shrink(1);
            }
            ItemStack stew = new ItemStack(Items.MUSHROOM_STEW);
            if (!actor.getInventory().add(stew)) {
                sl.addFreshEntity(new ItemEntity(sl, actor.getX(), actor.getY() + 0.5, actor.getZ(), stew));
            }
            sl.playSound(null, host.blockPosition(), SoundEvents.MOOSHROOM_MILK, SoundSource.PLAYERS, 1.0f, 1.0f);
            actor.displayClientMessage(Component.literal("🍄 成功盛出一碗蘑菇煲！").withStyle(ChatFormatting.GOLD), true);
            return true;
        }
        return false;
    }

    public static boolean triggerSheepShear(ServerLevel sl, ServerPlayer actor, LivingEntity host, ItemStack shears) {
        long now = sl.getGameTime();
        long cd = host.getPersistentData().getLong(TAG_WOOL_CD);
        if (now < cd) {
            actor.displayClientMessage(Component.literal("✂ 羊毛正在再生中（剩余 " + Math.max(1, (cd - now) / 20) + "s）")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        host.getPersistentData().putLong(TAG_WOOL_CD, now + 600L);
        int count = 1 + sl.random.nextInt(3);
        sl.addFreshEntity(new ItemEntity(sl, host.getX(), host.getY() + 0.6, host.getZ(), new ItemStack(Items.WHITE_WOOL, count)));
        if (!actor.isCreative() && shears.isDamageableItem()) {
            shears.hurtAndBreak(1, actor, p -> p.broadcastBreakEvent(InteractionHand.MAIN_HAND));
        }
        sl.playSound(null, host.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0f, 1.0f);
        actor.displayClientMessage(Component.literal("✂ 剪下了 " + count + " 块羊毛！").withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public static boolean triggerPiglinBarter(ServerLevel sl, ServerPlayer actor, LivingEntity host, ItemStack gold) {
        if (!actor.isCreative()) {
            gold.shrink(1);
        }
        try {
            LootTable table = sl.getServer().getLootData().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.PIGLIN_BARTERING);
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
        actor.displayClientMessage(Component.literal("🪙 猪灵以物易物成交！").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractBioEco(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)
                || !(event.getTarget() instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        if (ConceptBladeAttachment.isConceptBlade(sp.getMainHandItem())
                || ConceptBladeAttachment.isConceptBlade(sp.getOffhandItem())
                || (sp.isShiftKeyDown() && ConceptKnifeDispatcher.isConceptOverrideOnlyActive(sp))) {
            return;
        }
        ItemStack held = sp.getItemInHand(event.getHand());
        ServerLevel sl = sp.serverLevel();
        if ((held.is(Items.BUCKET) || held.is(Items.BOWL)) && hasSeveredBio(target, BIO_COW_MILK)) {
            sp.displayClientMessage(Component.literal("✖ 该生物的产奶机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (target instanceof AbstractVillager && hasSeveredBio(target, BIO_VILLAGER_TRADE)) {
            sp.displayClientMessage(Component.literal("✖ 该村民的交易机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (held.is(Items.SHEARS) && hasSeveredBio(target, BIO_SHEEP_WOOL)) {
            sp.displayClientMessage(Component.literal("✖ 该生物的产毛机制已被切除！").withStyle(ChatFormatting.GRAY), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if ((held.is(Items.BUCKET) || held.is(Items.BOWL)) && hasBioPassiveOrGrafted(target, BIO_COW_MILK)) {
            if (triggerCowMilk(sl, sp, target, held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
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
            openPortableVillagerTrade(sp);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onSelfSneakInteractBioEco(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer sp)
                || !sp.isShiftKeyDown() || ConceptKnifeDispatcher.isUsingConceptKnife(sp)) {
            return;
        }
        ItemStack held = event.getItemStack();
        ServerLevel sl = sp.serverLevel();
        if ((held.is(Items.BUCKET) || held.is(Items.BOWL)) && hasBioPassiveOrGrafted(sp, BIO_COW_MILK)) {
            if (triggerCowMilk(sl, sp, sp, held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        } else if (held.is(Items.SHEARS) && hasBioPassiveOrGrafted(sp, BIO_SHEEP_WOOL)) {
            triggerSheepShear(sl, sp, sp, held);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        } else if (held.is(Items.GOLD_INGOT) && hasBioPassiveOrGrafted(sp, BIO_PIGLIN_BARTER)) {
            triggerPiglinBarter(sl, sp, sp, held);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean castEnergyArc(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null || cap.getBorrowedEnergyStored() < 500) {
            player.displayClientMessage(Component.literal("⚡ FE 电量不足 500，无法释放高压电弧！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        cap.setBorrowedEnergyStored(cap.getBorrowedEnergyStored() - 500);
        int hits = 0;
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(14.0),
                e -> e != player && e.isAlive() && !isAlliedTo(e, player))) {
            Vec3 to = target.getEyePosition().subtract(eye);
            if (to.lengthSqr() > 0.01 && look.dot(to.normalize()) > 0.35) {
                target.hurt(sl.damageSources().lightningBolt(), 16.0f);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                        target.getZ(), 18, 0.35, 0.45, 0.35, 0.15);
                if (++hits >= 4) {
                    break;
                }
            }
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.7f, 1.8f);
        return true;
    }

    private static boolean castSummonAlly(ServerLevel sl, ServerPlayer player, String typeStr, Vec3 eye, Vec3 look) {
        long existingAllies = sl.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32.0),
                m -> m.isAlive() && m.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                        && player.getUUID().equals(m.getPersistentData().getUUID(TAG_ALLIED_OWNER))).size();
        if (existingAllies >= 4) {
            return false;
        }
        Vec3 spawnPos = eye.add(look.scale(2.5));
        Mob summoned = spawnAlliedMob(sl, player, typeStr, spawnPos.x, player.getY(), spawnPos.z);
        if (summoned != null) {
            sl.playSound(null, summoned.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 1.0f, 1.2f);
            return true;
        }
        return false;
    }

    @Nullable
    public static Mob spawnAlliedMob(ServerLevel sl, Player owner, String entityTypeStr, double x, double y, double z) {
        ResourceLocation rl = ResourceLocation.tryParse(entityTypeStr);
        EntityType<?> type = rl != null ? ForgeRegistries.ENTITY_TYPES.getValue(rl) : null;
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
                ally.getPersistentData().putUUID(TAG_ALLIED_OWNER, owner.getUUID());
                ally.getPersistentData().putLong(TAG_ALLIED_EXPIRE, sl.getGameTime() + 1800L);
                ally.setCustomName(Component.literal("✦ [同化仆从] " + ally.getType().getDescription().getString())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                ally.setCustomNameVisible(true);
                sl.addFreshEntity(ally);
                sl.sendParticles(ParticleTypes.WITCH, x, y + 0.8, z, 20, 0.4, 0.5, 0.4, 0.08);
                return ally;
            } else if (spawned != null) {
                spawned.discard();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean castHiveDomain(ServerLevel sl, ServerPlayer player, String effId) {
        long now = sl.getGameTime();
        HIVE_DOMAINS.removeIf(d -> now >= d.expireTick());
        while (HIVE_DOMAINS.size() >= 32) {
            HIVE_DOMAINS.remove(0);
        }
        HIVE_DOMAINS.add(new HiveDomain(sl.dimension(), player.position(), player.getUUID(),
                effId.isEmpty() ? "minecraft:wither" : effId, now + 240L));
        sl.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 0.5, player.getZ(), 48, 4.0, 0.4, 4.0, 0.05);
        sl.playSound(null, player.blockPosition(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.PLAYERS, 1.0f, 0.85f);
        return true;
    }

    private static boolean castObliteratorLaser(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 1.8f);
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) {
            right = new Vec3(1, 0, 0);
        }
        right = right.normalize();
        double[] offsets = {-0.14, -0.05, 0.05, 0.14};
        Set<LivingEntity> hitTargets = new LinkedHashSet<>();
        for (double off : offsets) {
            Vec3 beamDir = look.add(right.scale(off)).normalize();
            for (int i = 1; i <= 24; i++) {
                Vec3 p = eye.add(beamDir.scale(i));
                sl.sendParticles(i % 2 == 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.01);
            }
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().expandTowards(beamDir.scale(24.0)).inflate(1.5),
                    t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
                Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
                if (to.length() <= 24.5 && to.normalize().dot(beamDir) > 0.92) {
                    hitTargets.add(e);
                }
            }
        }
        for (LivingEntity e : hitTargets) {
            e.hurt(sl.damageSources().sonicBoom(player), 16.0f);
            applyArmorShred(e);
        }
        return true;
    }

    private static boolean castGuardianLaser(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.playSound(null, player.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.8f, 1.4f);
        for (int i = 1; i <= 20; i++) {
            Vec3 p = eye.add(look.scale(i));
            sl.sendParticles(i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.BUBBLE, p.x, p.y, p.z, 3, 0.08, 0.08, 0.08, 0.01);
        }
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().expandTowards(look.scale(20.0)).inflate(1.5),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            if (to.length() <= 20.5 && to.normalize().dot(look) > 0.90) {
                e.hurt(sl.damageSources().magic(), 14.0f);
                e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 120, 2));
            }
        }
        return true;
    }

    private static boolean castVexPhase(ServerLevel sl, ServerPlayer player, Vec3 look) {
        SeveredCapabilityProvider.get(player).ifPresent(cap -> {
            cap.setPhaseWalkTicks(80);
            SeveredCapabilityProvider.syncToPersistentData(player, cap);
            ConceptKnifeDispatcher.syncSever(player);
        });
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, true, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1, true, false));
        BlockPos destPos = BlockPos.containing(player.position().add(look.x * 3.0, 0, look.z * 3.0));
        if (sl.getWorldBorder().isWithinBounds(destPos)
                && sl.getBlockState(destPos).getCollisionShape(sl, destPos).isEmpty()
                && sl.getBlockState(destPos.above()).getCollisionShape(sl, destPos.above()).isEmpty()) {
            player.teleportTo(destPos.getX() + 0.5, destPos.getY(), destPos.getZ() + 0.5);
        }
        sl.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
        sl.playSound(null, player.blockPosition(), SoundEvents.VEX_CHARGE, SoundSource.PLAYERS, 1.0f, 1.15f);
        return true;
    }

    private static boolean castWitchRain(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        Potion[] pots = {Potions.STRONG_POISON, Potions.STRONG_HARMING, Potions.SLOWNESS};
        for (int i = 0; i < pots.length; i++) {
            ThrownPotion tp = new ThrownPotion(sl, player);
            tp.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), pots[i]));
            tp.setPos(eye.x + look.x * 0.8, eye.y + look.y * 0.8, eye.z + look.z * 0.8);
            Vec3 spread = look.add((i - 1) * 0.12, 0.08, (1 - i) * 0.06).normalize();
            tp.shoot(spread.x, spread.y, spread.z, 1.15f, 2.0f);
            sl.addFreshEntity(tp);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.WITCH_THROW, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castRavagerRoar(ServerLevel sl, ServerPlayer player) {
        sl.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.5, player.getZ(), 8, 2.0, 0.4, 2.0, 0.05);
        sl.playSound(null, player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.4f, 1.0f);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            e.hurt(sl.damageSources().mobAttack(player), 12.0f);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
            Vec3 push = e.position().subtract(player.position()).normalize().scale(1.9);
            e.push(push.x, 0.65, push.z);
        }
        return true;
    }

    private static boolean castRamCharge(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        player.setDeltaMovement(look.x * 1.75, Math.max(0.25, look.y * 0.8 + 0.25), look.z * 1.75);
        player.hurtMarked = true;
        sl.playSound(null, player.blockPosition(), SoundEvents.GOAT_RAM_IMPACT, SoundSource.PLAYERS, 1.2f, 1.0f);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().expandTowards(look.scale(6.5)).inflate(2.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            e.hurt(sl.damageSources().mobAttack(player), 14.0f);
            e.push(look.x * 2.0, 0.55, look.z * 2.0);
        }
        return true;
    }

    private static boolean castGorgonPetrify(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.playSound(null, player.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
        for (int i = 1; i <= 14; i++) {
            Vec3 p = eye.add(look.scale(i));
            sl.sendParticles(ParticleTypes.ASH, p.x, p.y, p.z, 6, 0.6, 0.6, 0.6, 0.01);
        }
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().expandTowards(look.scale(16.0)).inflate(2.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            if (to.length() <= 16.5 && to.normalize().dot(look) > 0.80) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 9));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 4));
                e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 100, 4));
                e.setDeltaMovement(Vec3.ZERO);
                e.hurt(sl.damageSources().magic(), 8.0f);
            }
        }
        return true;
    }

    private static boolean castSirenCharm(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.3f, 1.4f);
        Vec3 anchor = eye.add(look.scale(3.5));
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(14.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            Vec3 pull = anchor.subtract(e.position()).scale(0.35);
            e.push(pull.x, 0.25, pull.z);
            if (e instanceof Mob mob) {
                mob.setTarget(null);
            }
            sl.sendParticles(ParticleTypes.NOTE, e.getX(), e.getY() + e.getBbHeight() + 0.2, e.getZ(), 4, 0.3, 0.2, 0.3, 0.1);
        }
        return true;
    }

    private static boolean castHydraAcid(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        player.heal(4.0f);
        sl.playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.1f, 0.8f);
        for (int i = 1; i <= 3; i++) {
            Vec3 pos = eye.add(look.scale(i * 3.2));
            AreaEffectCloud cloud = new AreaEffectCloud(sl, pos.x, player.getY() + 0.2, pos.z);
            cloud.setOwner(player);
            cloud.setRadius(2.4f);
            cloud.setDuration(100);
            cloud.setPotion(Potions.STRONG_POISON);
            cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
            sl.addFreshEntity(cloud);
        }
        return true;
    }

    private static boolean castRangedProxy(ServerLevel sl, ServerPlayer player, String entityTypeId, Vec3 eye, Vec3 look) {
        ResourceLocation rl = ResourceLocation.tryParse(entityTypeId);
        EntityType<?> type = rl != null ? ForgeRegistries.ENTITY_TYPES.getValue(rl) : null;
        if (type == null) {
            return castBlazeFireballs(sl, player, eye, look);
        }
        Entity created = null;
        Zombie dummyTarget = new Zombie(EntityType.ZOMBIE, sl);
        try {
            created = type.create(sl);
            if (!(created instanceof Mob proxy) || !(proxy instanceof RangedAttackMob ram)) {
                return castBlazeFireballs(sl, player, eye, look);
            }
            LivingEntity aimed = findAimedLiving(sl, player, 28.0);
            Vec3 aimPoint = aimed != null ? aimed.position().add(0, aimed.getBbHeight() * 0.5, 0) : eye.add(look.scale(24.0));
            dummyTarget.setPos(aimPoint.x, aimPoint.y - 1.0, aimPoint.z);

            proxy.setPos(eye.x + look.x * 0.9, eye.y + look.y * 0.9 - proxy.getEyeHeight(), eye.z + look.z * 0.9);
            proxy.setYRot(player.getYRot());
            proxy.setXRot(player.getXRot());

            List<Entity> spawned = new ArrayList<>();
            CAPTURED_PROJECTILES.set(spawned);
            ram.performRangedAttack(aimed != null ? aimed : dummyTarget, 1.0f);
            CAPTURED_PROJECTILES.remove();

            if (!spawned.isEmpty()) {
                for (Entity ent : spawned) {
                    if (ent instanceof Projectile proj) {
                        proj.setOwner(player);
                        proj.setPos(eye.x + look.x * 0.95, eye.y + look.y * 0.95 - 0.1, eye.z + look.z * 0.95);
                        proj.shoot(look.x, look.y, look.z, 1.75f, 1.0f);
                    }
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.9f, 1.15f);
                return true;
            }
        } catch (Throwable ignored) {
        } finally {
            CAPTURED_PROJECTILES.remove();
            if (created != null) {
                created.discard();
            }
            dummyTarget.discard();
        }
        return castBlazeFireballs(sl, player, eye, look);
    }

    private static boolean castModProjectile(ServerLevel sl, ServerPlayer player, String projTypeId, Vec3 eye, Vec3 look) {
        ResourceLocation rl = ResourceLocation.tryParse(projTypeId);
        EntityType<?> type = rl != null ? ForgeRegistries.ENTITY_TYPES.getValue(rl) : null;
        if (type != null) {
            try {
                Entity projEnt = type.create(sl);
                if (projEnt != null) {
                    projEnt.setPos(eye.x + look.x * 1.3, eye.y + look.y * 1.3 - 0.1, eye.z + look.z * 1.3);
                    if (projEnt instanceof AbstractHurtingProjectile hurting) {
                        hurting.setOwner(player);
                        hurting.xPower = look.x * 0.12;
                        hurting.yPower = look.y * 0.12;
                        hurting.zPower = look.z * 0.12;
                        hurting.setDeltaMovement(look.scale(1.65));
                    } else if (projEnt instanceof Projectile proj) {
                        proj.setOwner(player);
                        proj.shoot(look.x, look.y, look.z, 1.85f, 1.0f);
                    } else {
                        // Support non-Projectile mod effect/beam entities observed or matched by sniffer
                        Vec3 spawnAt = eye.add(look.scale(4.5));
                        projEnt.setPos(spawnAt.x, spawnAt.y - 0.5, spawnAt.z);
                        projEnt.setYRot(player.getYRot());
                        projEnt.setXRot(player.getXRot());
                        projEnt.setDeltaMovement(look.scale(1.2));
                        trySetReflectiveOwner(projEnt, player);
                    }
                    sl.addFreshEntity(projEnt);
                    sl.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.9f, 1.25f);
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return castBlazeFireballs(sl, player, eye, look);
    }

    private static void trySetReflectiveOwner(Entity entity, LivingEntity owner) {
        for (String methodName : List.of("setOwner", "setCaster", "m_5602_")) {
            for (java.lang.reflect.Method m : entity.getClass().getMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isAssignableFrom(owner.getClass())) {
                    try {
                        m.invoke(entity, owner);
                        return;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private static boolean castWitherStormFlamingSkull(ServerLevel sl, ServerPlayer player, String preferredId, Vec3 eye, Vec3 look) {
        ResourceLocation flameRl = ResourceLocation.tryParse(preferredId != null && !preferredId.isEmpty()
                ? preferredId : "witherstormmod:flaming_wither_skull");
        ResourceLocation blueRl = new ResourceLocation("witherstormmod", "blue_flaming_wither_skull");
        EntityType<?> flameType = flameRl != null ? ForgeRegistries.ENTITY_TYPES.getValue(flameRl) : null;
        EntityType<?> blueType = ForgeRegistries.ENTITY_TYPES.getValue(blueRl);
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) {
            right = new Vec3(1, 0, 0);
        }
        right = right.normalize();
        double[] offsets = {-0.18, 0.0, 0.18};
        int spawned = 0;
        for (int i = 0; i < offsets.length; i++) {
            Vec3 dir = look.add(right.scale(offsets[i])).normalize();
            EntityType<?> chosen = (i == 1 && blueType != null) ? blueType : flameType;
            Entity ent = chosen != null ? chosen.create(sl) : null;
            if (ent instanceof AbstractHurtingProjectile hurting) {
                hurting.setOwner(player);
                hurting.setPos(eye.x + dir.x * 1.4, eye.y + dir.y * 1.4, eye.z + dir.z * 1.4);
                hurting.xPower = dir.x * 0.15;
                hurting.yPower = dir.y * 0.15;
                hurting.zPower = dir.z * 0.15;
                hurting.setDeltaMovement(dir.scale(1.65));
                sl.addFreshEntity(hurting);
                spawned++;
            } else {
                if (ent != null) {
                    ent.discard();
                }
                WitherSkull skull = new WitherSkull(sl, player, dir.x, dir.y, dir.z);
                skull.setPos(eye.x + dir.x * 1.4, eye.y + dir.y * 1.4, eye.z + dir.z * 1.4);
                skull.setDangerous(i == 1);
                sl.addFreshEntity(skull);
                spawned++;
            }
        }
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, eye.x + look.x, eye.y + look.y, eye.z + look.z, 22, 0.4, 0.4, 0.4, 0.08);
        sl.playSound(null, player.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1.3f, 0.72f);
        return spawned > 0;
    }

    private static boolean castWitherStormTractorBeam(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.5f, 0.6f);
        sl.playSound(null, player.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.9f, 0.65f);
        for (int i = 2; i <= 24; i += 2) {
            Vec3 p = eye.add(look.scale(i));
            sl.sendParticles(ParticleTypes.DRAGON_BREATH, p.x, p.y, p.z, 6, 0.45, 0.45, 0.45, 0.01);
            sl.sendParticles(ParticleTypes.WITCH, p.x, p.y, p.z, 3, 0.35, 0.35, 0.35, 0.02);
        }
        Vec3 focal = eye.add(look.scale(player.isShiftKeyDown() ? 10.0 : 3.2));
        MobEffect wsSick = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("witherstormmod", "wither_sickness"));
        for (Entity e : sl.getEntities(player, player.getBoundingBox().expandTowards(look.scale(24.0)).inflate(4.0),
                t -> t != player && t.isAlive() && (t instanceof LivingEntity || t instanceof net.minecraft.world.entity.projectile.Projectile))) {
            Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
            Vec3 to = center.subtract(eye);
            double dist = to.length();
            if (dist < 0.5 || dist > 25.0 || to.normalize().dot(look) < 0.72) {
                continue;
            }
            if (e instanceof LivingEntity le && isAlliedTo(le, player)) {
                continue;
            }
            if (player.isShiftKeyDown()) {
                Vec3 fling = look.scale(1.85).add(0.0, 0.85, 0.0);
                e.setDeltaMovement(fling);
            } else {
                Vec3 pull = focal.subtract(center).normalize().scale(1.45).add(0.0, 0.35, 0.0);
                e.setDeltaMovement(pull);
            }
            e.hurtMarked = true;
            if (e instanceof LivingEntity le) {
                le.hurt(sl.damageSources().wither(), 10.0f);
                le.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 35, 0));
                if (wsSick != null) {
                    le.addEffect(new MobEffectInstance(wsSick, 160, 0));
                } else {
                    le.addEffect(new MobEffectInstance(MobEffects.WITHER, 120, 1));
                }
            }
        }
        return true;
    }

    private static boolean castWitherStormBlockCluster(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        BlockPos origin = BlockPos.containing(eye.add(look.scale(3.5)));
        java.util.Map<BlockPos, BlockState> picked = new java.util.LinkedHashMap<>();
        if (player.mayBuild()) {
            for (BlockPos p : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
                if (!sl.getWorldBorder().isWithinBounds(p) || !sl.mayInteract(player, p)) {
                    continue;
                }
                BlockState st = sl.getBlockState(p);
                if (!st.isAir() && st.getDestroySpeed(sl, p) >= 0.0f && st.getDestroySpeed(sl, p) < 40.0f
                        && sl.getBlockEntity(p) == null && picked.size() < 9) {
                    picked.put(p.subtract(origin), st);
                    sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        EntityType<?> clusterType = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("witherstormmod", "block_cluster"));
        boolean launchedModCluster = false;
        if (clusterType != null && !picked.isEmpty()) {
            try {
                Entity cluster = clusterType.create(sl);
                if (cluster != null) {
                    cluster.setPos(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
                    java.lang.reflect.Method pop = cluster.getClass().getMethod("populate", java.util.Map.class);
                    pop.invoke(cluster, picked);
                    cluster.setDeltaMovement(look.scale(1.45).add(0.0, 0.25, 0.0));
                    sl.addFreshEntity(cluster);
                    launchedModCluster = true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (!launchedModCluster) {
            for (int i = 1; i <= 14; i += 2) {
                Vec3 p = eye.add(look.scale(i));
                sl.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, 1, 0.4, 0.4, 0.4, 0.02);
            }
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().expandTowards(look.scale(14.0)).inflate(2.8),
                    t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
                e.hurt(sl.damageSources().explosion(player, player), 18.0f + picked.size() * 1.5f);
                e.push(look.x * 1.2, 0.55, look.z * 1.2);
            }
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 1.3f, 0.7f);
        return true;
    }

    private static boolean castWardenSonicBoom(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.6f, 1.0f);
        for (int i = 1; i <= 22; i++) {
            Vec3 p = eye.add(look.scale(i));
            sl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        AABB box = player.getBoundingBox().expandTowards(look.scale(22.0)).inflate(2.2);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box,
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            if (to.length() <= 22.5 && to.normalize().dot(look) > 0.85) {
                e.hurt(sl.damageSources().sonicBoom(player), 18.0f);
                e.push(look.x * 1.8, 0.45, look.z * 1.8);
            }
        }
        return true;
    }

    private static boolean castDragonBreath(ServerLevel sl, ServerPlayer player, String typeId, Vec3 eye, Vec3 look) {
        String lower = typeId.toLowerCase(Locale.ROOT);
        sl.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0f, 1.15f);
        if (lower.contains("ice")) {
            for (int i = 1; i <= 14; i++) {
                Vec3 p = eye.add(look.scale(i));
                sl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 14, 1.1, 0.8, 1.1, 0.04);
            }
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().expandTowards(look.scale(15.0)).inflate(2.5),
                    t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
                e.setTicksFrozen(260);
                e.hurt(sl.damageSources().freeze(), 10.0f);
            }
            return true;
        }
        if (lower.contains("lightning")) {
            BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(26.0)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            Vec3 target = hit.getLocation();
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
            if (bolt != null) {
                bolt.moveTo(target.x, target.y, target.z);
                bolt.setCause(player);
                sl.addFreshEntity(bolt);
            }
            return true;
        }
        DragonFireball df = new DragonFireball(sl, player, look.x, look.y, look.z);
        df.setPos(eye.x + look.x * 1.2, eye.y + look.y * 1.2, eye.z + look.z * 1.2);
        sl.addFreshEntity(df);
        return true;
    }

    private static boolean castCreeperBlast(ServerLevel sl, ServerPlayer player) {
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.8, player.getZ(), 2, 0.5, 0.5, 0.5, 0);
        sl.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.3f, 1.0f);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            e.hurt(sl.damageSources().explosion(player, player), 18.0f);
            Vec3 push = e.position().subtract(player.position()).normalize().scale(1.4);
            e.push(push.x, 0.6, push.z);
        }
        return true;
    }

    private static boolean castEndermanTeleport(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(32.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 dest = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                : eye.add(look.scale(24.0));
        BlockPos destPos = BlockPos.containing(dest);
        if (!sl.getWorldBorder().isWithinBounds(destPos)) {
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
            return false;
        }
        Vec3 safeDest = Vec3.atBottomCenterOf(safePos);
        sl.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.4, 0.7, 0.4, 0.15);
        player.teleportTo(sl, safeDest.x, safeDest.y, safeDest.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0.0f;
        sl.sendParticles(ParticleTypes.PORTAL, safeDest.x, safeDest.y + 1.0, safeDest.z, 24, 0.4, 0.7, 0.4, 0.15);
        sl.playSound(null, safePos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.1f);
        return true;
    }

    private static boolean castEvokerFangs(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        Vec3 horiz = new Vec3(look.x, 0, look.z);
        if (horiz.lengthSqr() < 1e-4) {
            horiz = new Vec3(0, 0, 1);
        }
        horiz = horiz.normalize();
        float yaw = (float) Math.atan2(horiz.z, horiz.x);
        for (int i = 1; i <= 8; i++) {
            double fx = player.getX() + horiz.x * (i * 1.45);
            double fz = player.getZ() + horiz.z * (i * 1.45);
            EvokerFangs fangs = new EvokerFangs(sl, fx, player.getY(), fz, yaw, i * 2, player);
            sl.addFreshEntity(fangs);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castShulkerBullets(ServerLevel sl, ServerPlayer player, Vec3 eye) {
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(28.0),
                t -> t != player && t.isAlive() && t instanceof Enemy && !isAlliedTo(t, player));
        if (targets.isEmpty()) {
            targets = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(28.0),
                    t -> t != player && t.isAlive() && !isAlliedTo(t, player));
        }
        if (targets.isEmpty()) {
            return false;
        }
        LivingEntity primary = targets.get(0);
        for (int i = 0; i < 2; i++) {
            ShulkerBullet b = new ShulkerBullet(sl, player, primary, Direction.Axis.Y);
            b.setPos(eye.x + (i == 0 ? -0.4 : 0.4), eye.y + 0.5, eye.z);
            sl.addFreshEntity(b);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.SHULKER_SHOOT, SoundSource.PLAYERS, 1.0f, 1.2f);
        return true;
    }

    private static boolean castWitherSkull(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        WitherSkull skull = new WitherSkull(sl, player, look.x, look.y, look.z);
        skull.setPos(eye.x + look.x * 1.1, eye.y + look.y * 1.1, eye.z + look.z * 1.1);
        skull.setDangerous(player.isShiftKeyDown());
        sl.addFreshEntity(skull);
        sl.playSound(null, player.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static boolean castBlazeFireballs(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        if (player.isShiftKeyDown()) {
            LargeFireball lf = new LargeFireball(sl, player, look.x, look.y, look.z, 2);
            lf.setPos(eye.x + look.x * 1.1, eye.y + look.y * 1.1, eye.z + look.z * 1.1);
            sl.addFreshEntity(lf);
        } else {
            for (int i = -1; i <= 1; i++) {
                Vec3 dir = look.add(0, i * 0.04, 0).normalize();
                SmallFireball sf = new SmallFireball(sl, player, dir.x, dir.y, dir.z);
                sf.setPos(eye.x + dir.x * (1.0 + Math.abs(i) * 0.2), eye.y + dir.y * 1.0, eye.z + dir.z * 1.0);
                sl.addFreshEntity(sf);
            }
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0f, 1.1f);
        return true;
    }

    private static boolean castTitanSmash(ServerLevel sl, ServerPlayer player, Vec3 eye, Vec3 look) {
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.2, player.getZ(), 1, 0, 0, 0, 0);
        sl.playSound(null, player.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 1.3f, 0.7f);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(7.0),
                t -> t != player && t.isAlive() && !isAlliedTo(t, player))) {
            e.hurt(sl.damageSources().mobAttack(player), 15.0f);
            e.addDeltaMovement(new Vec3(0, 0.85, 0));
        }
        LivingEntity aimed = findAimedLiving(sl, player, 24.0);
        if (aimed != null) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
            if (bolt != null) {
                bolt.moveTo(aimed.getX(), aimed.getY(), aimed.getZ());
                bolt.setCause(player);
                sl.addFreshEntity(bolt);
            }
        }
        return true;
    }

    @Nullable
    private static LivingEntity findAimedLiving(ServerLevel sl, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        LivingEntity best = null;
        double bestDist = range + 1.0;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(player.getLookAngle().scale(range)).inflate(1.5),
                e -> e != player && e.isAlive() && !isAlliedTo(e, player))) {
            if (cand.getBoundingBox().inflate(0.5).clip(eye, end).isPresent()) {
                double d = cand.distanceTo(player);
                if (d < bestDist) {
                    bestDist = d;
                    best = cand;
                }
            }
        }
        return best;
    }

    private static void applyArmorShred(LivingEntity victim) {
        AttributeInstance armor = victim.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            UUID shredUuid = UUID.nameUUIDFromBytes("abovethememe:armor_shred".getBytes(StandardCharsets.UTF_8));
            double prev = armor.getModifier(shredUuid) != null ? armor.getModifier(shredUuid).getAmount() : 0.0;
            armor.removeModifier(shredUuid);
            armor.addTransientModifier(new AttributeModifier(shredUuid, "Concept Armor Shred",
                    Math.max(-24.0, prev - 4.0), AttributeModifier.Operation.ADDITION));
        }
        for (String idStr : CORROSION_EFFECT_CANDIDATES) {
            ResourceLocation rl = ResourceLocation.tryParse(idStr);
            MobEffect eff = rl != null ? ForgeRegistries.MOB_EFFECTS.getValue(rl) : null;
            if (eff != null) {
                victim.addEffect(new MobEffectInstance(eff, 140, 0));
                break;
            }
        }
    }

    @SubscribeEvent
    public static void onServerTickHiveDomains(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || HIVE_DOMAINS.isEmpty()) {
            return;
        }
        Iterator<HiveDomain> it = HIVE_DOMAINS.iterator();
        while (it.hasNext()) {
            HiveDomain d = it.next();
            ServerLevel sl = event.getServer().getLevel(d.dim());
            if (sl == null || sl.getGameTime() >= d.expireTick()) {
                it.remove();
                continue;
            }
            if (sl.getGameTime() % 20 == 0) {
                ResourceLocation rl = ResourceLocation.tryParse(d.effectId());
                MobEffect eff = rl != null ? ForgeRegistries.MOB_EFFECTS.getValue(rl) : null;
                sl.sendParticles(ParticleTypes.WITCH, d.center().x, d.center().y + 0.3, d.center().z, 18, 4.5, 0.3, 4.5, 0.02);
                AABB area = new AABB(d.center().x - 8, d.center().y - 3, d.center().z - 8,
                        d.center().x + 8, d.center().y + 5, d.center().z + 8);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, area, Entity::isAlive)) {
                    boolean isAlly = d.ownerUuid().equals(e.getUUID())
                            || (e.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                            && d.ownerUuid().equals(e.getPersistentData().getUUID(TAG_ALLIED_OWNER)));
                    if (isAlly) {
                        e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40, 1, true, false));
                        e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 40, 1, true, false));
                    } else if (!(e instanceof Player)) {
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                        if (eff != null) {
                            e.addEffect(new MobEffectInstance(eff, 80, 0));
                        }
                        e.hurt(sl.damageSources().magic(), 2.0f);
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoinCapture(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide) {
            if (event.getEntity() instanceof Projectile proj
                    && proj.getOwner() instanceof LivingEntity owner
                    && !(owner instanceof Player)
                    && hasAnySeveredRangedSkill(owner)) {
                event.setCanceled(true);
                return;
            }
            if (event.getEntity() instanceof EvokerFangs fangs
                    && fangs.getOwner() != null
                    && !(fangs.getOwner() instanceof Player)
                    && hasSeveredActiveSkillPrefix(fangs.getOwner(), "evoker_fangs")) {
                event.setCanceled(true);
                return;
            }
            if (event.getEntity() instanceof Mob mob) {
                SeveredCapabilityProvider.get(mob).ifPresent(cap -> ModMechanicInspector.reenforceSeveredMobGoals(mob, cap));
            }
        }
        List<Entity> bucket = CAPTURED_PROJECTILES.get();
        if (bucket != null && !event.getLevel().isClientSide) {
            bucket.add(event.getEntity());
        }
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
                event.setCanRefillAir(false);
                event.setRefillAirAmount(0);
                event.setConsumeAirAmount(Math.max(4, event.getConsumeAirAmount()));
            }
        } else if (hasBioPassiveOrGrafted(entity, BIO_AQUATIC)) {
            event.setCanBreathe(true);
            event.setCanRefillAir(true);
            event.setConsumeAirAmount(0);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurtSpecialDefense(LivingHurtEvent event) {
        if (IN_NATIVE_PROXY.get() || event.isCanceled()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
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
            event.setAmount(event.getAmount() * 3.0f);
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

        // Wither Storm Command Block Core passive guard: Wither/WitherSickness immunity + 45s crisis core shield
        if (hasBioPassiveOrGrafted(victim, BIO_WITHER_STORM_CORE)) {
            if (event.getSource().is(DamageTypes.WITHER) || event.getSource().is(DamageTypes.WITHER_SKULL)) {
                event.setCanceled(true);
                return;
            }
            if (victim.getHealth() - event.getAmount() < Math.max(4.0f, victim.getMaxHealth() * 0.20f)) {
                long now = sl.getGameTime();
                if (now >= victim.getPersistentData().getLong(TAG_WS_CORE_SHIELD_CD)) {
                    victim.getPersistentData().putLong(TAG_WS_CORE_SHIELD_CD, now + 900L);
                    event.setAmount(event.getAmount() * 0.15f);
                    victim.setAbsorptionAmount(Math.max(victim.getAbsorptionAmount(), 12.0f));
                    sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, victim.getX(), victim.getY() + 1.0, victim.getZ(), 24, 0.7, 0.7, 0.7, 0.08);
                    sl.playSound(null, victim.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 0.6f);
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

        // Axolotl feign invisibility & aggro wipe below 35% HP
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
        if (srcEnt instanceof LivingEntity attacker && attacker != victim) {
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
                Vec3 push = attacker.position().subtract(victim.position()).normalize().scale(0.8);
                attacker.push(push.x, 0.3, push.z);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurtNativeOnHit(LivingHurtEvent event) {
        if (IN_NATIVE_PROXY.get() || event.isCanceled()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            List<String> onHitList = collectAllNativeOnHitEntities(attacker);
            if (!onHitList.isEmpty()) {
                int executed = 0;
                for (String typeId : onHitList) {
                    if (executed >= 2) {
                        break;
                    }
                    if (executeNativeOnHit(sl, attacker, victim, typeId)) {
                        executed++;
                    }
                }
            }
            if (hasSeveredBio(attacker, BIO_IRON_LAUNCH)) {
                victim.getPersistentData().putLong("abovethememe:anti_launch_until", sl.getGameTime() + 2L);
            } else if (hasBioPassiveOrGrafted(attacker, BIO_IRON_LAUNCH)) {
                victim.addDeltaMovement(new Vec3(0.0, 0.58, 0.0));
                sl.playSound(null, victim.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 0.9f, 1.15f);
            }
            if (hasBioPassiveOrGrafted(attacker, BIO_ARMOR_SHRED)) {
                applyArmorShred(victim);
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
                    }
                }
            }
            if (hasBioPassiveOrGrafted(attacker, BIO_TITAN_UNSTOPPABLE)) {
                IN_NATIVE_PROXY.set(true);
                try {
                    for (LivingEntity splash : sl.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(3.5),
                            t -> t != attacker && t != victim && t.isAlive() && !(t instanceof Player) && !isAlliedTo(t, attacker instanceof Player p ? p : null))) {
                        splash.hurt(sl.damageSources().mobAttack(attacker), Math.max(4.0f, event.getAmount() * 0.4f));
                    }
                } finally {
                    IN_NATIVE_PROXY.set(false);
                }
            }
        }
    }

    private static boolean isAlliedTo(LivingEntity target, @Nullable Player owner) {
        if (target instanceof Player tp) {
            if (tp.isSpectator() || tp.isCreative() || tp.getAbilities().invulnerable) {
                return true;
            }
            if (owner instanceof ServerPlayer sp && sp != tp && !sp.canHarmPlayer(tp)) {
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
    public static void onLivingAttackArrowDodge(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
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
        if (dying instanceof ServerPlayer sp && hasBioPassiveOrGrafted(sp, BIO_SLIME_SPLIT)) {
            long now = sl.getGameTime();
            if (now >= sp.getPersistentData().getLong("abovethememe:slime_decoy_cd")) {
                sp.getPersistentData().putLong("abovethememe:slime_decoy_cd", now + 1200L);
                sp.getPersistentData().remove("abovethememe:sever_killed");
                SeveredCapabilityProvider.get(sp).ifPresent(c -> c.setBypassDamageCapUntilTick(now + 5L));
                event.setCanceled(true);
                sp.setHealth(Math.max(4.0f, sp.getMaxHealth() * 0.5f));
                sp.setDeltaMovement(0.0, 0.55, 0.0);
                sp.hurtMarked = true;
                sl.sendParticles(ParticleTypes.ITEM_SLIME, sp.getX(), sp.getY() + 0.6, sp.getZ(), 24, 0.4, 0.4, 0.4, 0.1);
                sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.9f);
                spawnAlliedMob(sl, sp, "minecraft:slime", sp.getX(), sp.getY(), sp.getZ());
                return;
            }
        }
        if (dying instanceof Player || dying.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        LivingEntity killer = src instanceof LivingEntity le ? le : dying.getLastHurtByMob();
        if (!(killer instanceof Player owner)) {
            return;
        }

        // 1. Evolution points & milestone growth
        if (hasBioPassiveOrGrafted(owner, BIO_SPORE_EVOLUTION)) {
            int gain = dying.getMaxHealth() >= 100.0f ? 5 : 1;
            SeveredCapabilityProvider.get(owner).ifPresent(cap -> {
                int before = cap.getEvolutionPoints();
                cap.addEvolutionPoints(gain);
                int after = cap.getEvolutionPoints();
                refreshEvolutionAttributes(owner);
                SeveredCapabilityProvider.syncToPersistentData(owner, cap);
                ConceptKnifeDispatcher.syncSever(owner);
                if ((before < 5 && after >= 5) || (before < 15 && after >= 15) || (before < 30 && after >= 30)) {
                    int stage = after >= 30 ? 3 : (after >= 15 ? 2 : 1);
                    owner.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".evolution.stage_up",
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
                for (Mob near : sl.getEntitiesOfClass(Mob.class, dying.getBoundingBox().inflate(6.0),
                        m -> m != dying && m.isAlive() && m instanceof Enemy && !isAlliedTo(m, owner))) {
                    near.hurt(sl.damageSources().magic(), 6.0f);
                    if (eff != null && near.isAlive()) {
                        near.addEffect(new MobEffectInstance(eff, 140, 0));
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
        long existingAllies = sl.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(32.0),
                m -> m.isAlive() && m.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                        && owner.getUUID().equals(m.getPersistentData().getUUID(TAG_ALLIED_OWNER))).size();
        if (existingAllies >= 4) {
            return;
        }
        spawnAlliedMob(sl, owner, spawnTypeStr, dying.getX(), dying.getY(), dying.getZ());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAllyAndFactionChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity attacker = event.getEntity();
        LivingEntity newTarget = event.getNewTarget();
        if (attacker.level().isClientSide || newTarget == null) {
            return;
        }
        if (attacker.getPersistentData().hasUUID(TAG_ALLIED_OWNER)) {
            UUID ownerId = attacker.getPersistentData().getUUID(TAG_ALLIED_OWNER);
            if (ownerId.equals(newTarget.getUUID())
                    || (newTarget.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                    && ownerId.equals(newTarget.getPersistentData().getUUID(TAG_ALLIED_OWNER)))) {
                event.setCanceled(true);
                return;
            }
        }
        // Faction affinity: entire mod/vanilla faction ignores player unless attacked first
        if (newTarget instanceof Player p && !p.equals(attacker.getLastHurtByMob())) {
            String faction = detectFactionKey(attacker);
            if (!faction.isEmpty() && hasFactionAffinity(p, faction)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTickBioPassivesAndAllies(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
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
                UUID ownerId = ally.getPersistentData().getUUID(TAG_ALLIED_OWNER);
                if (ally.getTarget() == null || !ally.getTarget().isAlive()
                        || ally.getTarget().getUUID().equals(ownerId)) {
                    Mob nearestEnemy = sl.getEntitiesOfClass(Mob.class, ally.getBoundingBox().inflate(20.0),
                            m -> m != ally && m.isAlive() && m instanceof Enemy
                                    && (!m.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                                    || !ownerId.equals(m.getPersistentData().getUUID(TAG_ALLIED_OWNER))))
                            .stream().findFirst().orElse(null);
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
            if ((mob.tickCount + mob.getId()) % 10 == 0) {
                if (mob instanceof Bee bee && hasSeveredBio(bee, BIO_BEE_POLLINATE) && bee.hasNectar()) {
                    bee.dropOffNectar();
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
                        arm.removeModifier(UUID.fromString("7E0292F2-9434-48D5-A29F-9583AF7DF27F"));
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
            if (!(mob instanceof Creeper)) {
                ISeveredCapability mobCap = SeveredCapabilityProvider.get(mob).orElse(null);
                boolean hasCreeperBlast = false;
                if (mobCap != null && !mobCap.getBorrowedActiveSkills().isEmpty()) {
                    for (String sk : mobCap.getBorrowedActiveSkills()) {
                        if (sk.startsWith("creeper_blast|")) {
                            hasCreeperBlast = true;
                            break;
                        }
                    }
                }
                if (hasCreeperBlast) {
                    UUID ownerUuid = mob.getPersistentData().hasUUID(TAG_ALLIED_OWNER)
                            ? mob.getPersistentData().getUUID(TAG_ALLIED_OWNER) : null;
                    LivingEntity blastTarget = mob.getTarget();
                    if (blastTarget == null || !blastTarget.isAlive()) {
                        blastTarget = sl.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(3.2),
                                        e -> e != mob && e.isAlive() && !e.getUUID().equals(ownerUuid)
                                                && !(e instanceof Player pl && (pl.isCreative() || pl.isSpectator())))
                                .stream().findFirst().orElse(null);
                    }
                    int fuse = mob.getPersistentData().getInt("abovethememe:mob_creeper_fuse");
                    if (blastTarget != null && mob.distanceToSqr(blastTarget) <= 11.5) {
                        if (fuse == 0) {
                            sl.playSound(null, mob.blockPosition(), SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 1.0f, 0.5f);
                        }
                        fuse++;
                        mob.getPersistentData().putInt("abovethememe:mob_creeper_fuse", fuse);
                        sl.sendParticles(ParticleTypes.FLASH, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(),
                                1, 0.1, 0.1, 0.1, 0.0);
                        if (fuse >= 30) {
                            mob.getPersistentData().remove("abovethememe:mob_creeper_fuse");
                            sl.explode(mob, mob.getX(), mob.getY() + 0.5, mob.getZ(), 3.0f, Level.ExplosionInteraction.MOB);
                            mob.discard();
                            return;
                        }
                    } else if (fuse > 0) {
                        mob.getPersistentData().putInt("abovethememe:mob_creeper_fuse", Math.max(0, fuse - 1));
                    }
                }
            }
        }

        if ((entity.tickCount + entity.getId()) % 4 == 0 && entity.isEyeInFluid(FluidTags.WATER)
                && hasSeveredBio(entity, BIO_AQUATIC)) {
            int nextAir = entity.getAirSupply() - 25;
            entity.setAirSupply(Math.max(-20, nextAir));
            if (nextAir <= -20) {
                entity.setAirSupply(0);
                entity.hurt(sl.damageSources().drown(), 2.0f);
            }
        }

        if ((entity.tickCount + entity.getId()) % 20 == 0 && hasBioPassiveOrGrafted(entity, BIO_UNDEAD_SUNBURN)
                && !(entity instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            BlockPos bp = BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
            if (sl.dimensionType().hasSkyLight() && sl.isDay()
                    && !entity.isInWaterRainOrBubble()
                    && !entity.isInPowderSnow && !entity.wasInPowderSnow
                    && sl.canSeeSky(bp)
                    && entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                    && !entity.fireImmune()) {
                entity.setSecondsOnFire(8);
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

        // Villager Hero of the Village discount
        if (entity instanceof Player p && (p.tickCount % 40 == 0) && hasBioPassiveOrGrafted(p, BIO_VILLAGER_TRADE)) {
            p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 80, 0, true, false));
        }

        // Snow Golem trail
        if ((entity.tickCount + entity.getId()) % 4 == 0 && !entity.isShiftKeyDown() && entity.onGround()
                && hasBioPassiveOrGrafted(entity, BIO_SNOW_TRAIL)) {
            BlockPos bp = entity.blockPosition();
            boolean allowed = entity instanceof Player p
                    ? (p.mayBuild() && sl.mayInteract(p, bp))
                    : ForgeEventFactory.getMobGriefingEvent(sl, entity);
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
                        && b instanceof BonemealableBlock bm && bm.isValidBonemealTarget(sl, p, st, false)) {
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
                        ItemStack[] finds = {
                                new ItemStack(Items.TORCHFLOWER_SEEDS),
                                new ItemStack(Items.PITCHER_POD),
                                new ItemStack(Items.BONE_MEAL, 3),
                                new ItemStack(Items.MOSS_BLOCK, 2)
                        };
                        ItemStack loot = finds[sl.random.nextInt(finds.length)];
                        sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.4, sp.getZ(), loot));
                        sl.playSound(null, sp.blockPosition(), SoundEvents.SNIFFER_DIGGING_STOP, SoundSource.PLAYERS, 1.0f, 1.0f);
                        sp.displayClientMessage(Component.literal("🐽 嗅探刨土挖出了「" + loot.getHoverName().getString() + "」！")
                                .withStyle(ChatFormatting.GREEN), true);
                    }
                } else {
                    sp.getPersistentData().putInt(TAG_SNIFFER_TICKS, t);
                }
            } else if (sp.getPersistentData().getInt(TAG_SNIFFER_TICKS) > 0) {
                sp.getPersistentData().putInt(TAG_SNIFFER_TICKS, 0);
            }
        }

        if (entity instanceof Player p && (p.tickCount % 4 == 0) && hasBioPassiveOrGrafted(p, BIO_ALLAY_MAGNET)) {
            Vec3 center = p.position().add(0, 0.8, 0);
            for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(12.0), Entity::isAlive)) {
                Vec3 dir = center.subtract(ie.position()).normalize().scale(0.45);
                ie.setDeltaMovement(dir);
            }
            for (ExperienceOrb xp : sl.getEntitiesOfClass(ExperienceOrb.class, p.getBoundingBox().inflate(12.0), Entity::isAlive)) {
                Vec3 dir = center.subtract(xp.position()).normalize().scale(0.5);
                xp.setDeltaMovement(dir);
            }
        }

        if (entity instanceof ServerPlayer sp) {
            if ((sp.tickCount % 20 == 0)) {
                refreshEvolutionAttributes(sp);
            }
            boolean shouldFly = hasBioPassiveOrGrafted(sp, BIO_FLIGHT);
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
                if (!sp.isCreative() && !sp.isSpectator()) {
                    sp.getAbilities().mayfly = false;
                    sp.getAbilities().flying = false;
                    sp.onUpdateAbilities();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTickMovementAndPhase(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = event.player;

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
        if (dying instanceof Player || !(dying.level() instanceof ServerLevel sl)) {
            return;
        }
        if (!(dying instanceof Slime) && !(dying instanceof MagmaCube)
                && !(dying instanceof EnderDragon) && !(dying instanceof WitherBoss) && !(dying instanceof Warden)
                && dying instanceof Mob mob
                && !com.abovethememe.core.sin.SinScoreTracker.isBossEntity(mob)
                && mob.getMaxHealth() < 200.0f
                && hasBioPassiveOrGrafted(mob, BIO_SLIME_SPLIT)
                && mob.getPersistentData().getInt("abovethememe:split_gen") < 2) {
            int nextGen = mob.getPersistentData().getInt("abovethememe:split_gen") + 1;
            sl.sendParticles(ParticleTypes.ITEM_SLIME, mob.getX(), mob.getY() + 0.5, mob.getZ(), 20, 0.4, 0.4, 0.4, 0.08);
            for (int c = 0; c < 2; c++) {
                Entity child = mob.getType().create(sl);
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
                        maxHp.removeModifier(SLIME_SPLIT_HP_UUID);
                        maxHp.addPermanentModifier(new AttributeModifier(
                                SLIME_SPLIT_HP_UUID, "Slime Split Clone", -0.5 * nextGen / (nextGen + 0.5), AttributeModifier.Operation.MULTIPLY_TOTAL));
                    }
                    clone.setHealth(Math.max(2.0f, clone.getMaxHealth()));
                    clone.setDeltaMovement(c == 0 ? -0.25 : 0.25, 0.35, 0.0);
                    sl.addFreshEntity(clone);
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
                zv.setTradeOffers(villager.getOffers().createTag());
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
    public static void onPlayerLoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        PORTABLE_MERCHANTS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HIVE_DOMAINS.clear();
        PORTABLE_MERCHANTS.clear();
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * Handles World-level & Spatial-Temporal concept mechanics (#6-#9, #15 world toggle):
 * #6 Weather severing & personal/block storm clouds
 * #7 Local Time-Stop field (freezing mobs, projectiles, TNT, items, falling blocks + burst release)
 * #8 Cross-dimension Arbitrary Paired Portals
 * #9 Biome Climate severing & grafting (Nether Evaporation & Arctic Freeze/Snow)
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class WorldConceptHandler {

    public static final String KEY_WEATHER_THUNDER = "world:weather_thunder";
    public static final String KEY_WEATHER_RAIN = "world:weather_rain";
    public static final String KEY_WEATHER_CLEAR = "world:weather_clear";
    public static final String KEY_SUN_DAY = "world:sun_day";
    public static final String KEY_MOON_NIGHT = "world:moon_night";
    public static final String KEY_TIME_STOP = "world:time_stop";
    public static final String KEY_CLIMATE_NETHER = "world:climate_nether";
    public static final String KEY_CLIMATE_COLD = "world:climate_cold";
    public static final String KEY_CLIMATE_TEMPERATE = "world:climate_temperate";
    public static final String KEY_DAYLIGHT_CYCLE = "rule:daylight_cycle";
    public static final String KEY_WEATHER_CYCLE = "rule:weather_cycle";
    public static final String KEY_WORLD_GRAVITY = "rule:world_gravity";
    public static final String KEY_FALL_DAMAGE = "rule:fall_damage";
    public static final String KEY_FIRE_DAMAGE = "rule:fire_damage";
    public static final String KEY_DROWNING_DAMAGE = "rule:drowning_damage";
    public static final String KEY_FREEZE_DAMAGE = "rule:freeze_damage";
    public static final String KEY_FIRE_TICK = "rule:fire_tick";
    public static final String KEY_MOB_SPAWNING = "rule:mob_spawning";
    public static final String KEY_MOB_GRIEFING = "rule:mob_griefing";
    public static final String KEY_INSOMNIA = "rule:insomnia";
    public static final String KEY_WARDEN_SPAWNING = "rule:warden_spawning";
    public static final String KEY_NATURAL_REGEN = "rule:natural_regen";
    public static final String KEY_RANDOM_TICK_SPEED = "rule:random_tick_speed";
    public static final String KEY_TILE_DROPS = "rule:tile_drops";
    public static final String KEY_MOB_LOOT = "rule:mob_loot";
    public static final String KEY_WATER_INFINITE = "rule:water_infinite";
    public static final String KEY_LAVA_NON_INFINITE = "rule:lava_non_infinite";
    public static final String KEY_KEEP_INVENTORY = "rule:keep_inventory";
    public static final String KEY_FORCE_DROP = "rule:force_drop";

    public static final String TAG_PORTAL_CD = "abovethememe:portal_cd";
    static final String TAG_FROZEN_IMPOSTOR_CUT = "abovethememe:frozen_impostor_cut";
    private static final String TAG_CUT_HP = TAG_FROZEN_IMPOSTOR_CUT + "_hp";
    private static final String TAG_CUT_MAX = TAG_FROZEN_IMPOSTOR_CUT + "_max";
    private static final String TAG_PROJECTILE_THAW = "abovethememe:projectile_thaw";
    public static final String TAG_TS_SUSPENDED = "abovethememe:ts_suspended";
    private static final String TAG_TS_ORIG_NOGRAV = "abovethememe:ts_orig_nograv";
    private static final String TAG_TS_VX = "abovethememe:ts_vx";
    private static final String TAG_TS_VY = "abovethememe:ts_vy";
    private static final String TAG_TS_VZ = "abovethememe:ts_vz";
    private static final String TAG_TS_PX = "abovethememe:ts_px";
    private static final String TAG_TS_PY = "abovethememe:ts_py";
    private static final String TAG_TS_PZ = "abovethememe:ts_pz";
    private static final String TAG_TS_DIM = "abovethememe:ts_dim";
    private static final String TAG_WORLD_SEVER_CD = "abovethememe:world_sever_cd";
    private static final ThreadLocal<Boolean> DETONATING_TIME_STOP_BURST = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Long>> CLIMATE_NEXT_TICK = new ConcurrentHashMap<>();

    private record ClimateSuppressionZone(ResourceKey<Level> dim, BlockPos center, boolean netherSuppressed, long expireTick) {}

    private static final double CLIMATE_SUPPRESS_RADIUS_SQR = 32.0 * 32.0;
    private static final List<ClimateSuppressionZone> CLIMATE_SUPPRESSION_ZONES = new CopyOnWriteArrayList<>();

    private static void addClimateSuppressionZone(ServerLevel sl, BlockPos center, boolean netherSuppressed) {
        long now = sl.getGameTime();
        CLIMATE_SUPPRESSION_ZONES.removeIf(z -> now > z.expireTick());
        while (CLIMATE_SUPPRESSION_ZONES.size() >= 64) {
            CLIMATE_SUPPRESSION_ZONES.remove(0);
        }
        CLIMATE_SUPPRESSION_ZONES.add(new ClimateSuppressionZone(sl.dimension(), center.immutable(), netherSuppressed, now + 6000L));
    }

    public static boolean isClimateSuppressedAt(ServerLevel sl, BlockPos pos, boolean netherHeat) {
        if (CLIMATE_SUPPRESSION_ZONES.isEmpty()) {
            return false;
        }
        long now = sl.getGameTime();
        ResourceKey<Level> dim = sl.dimension();
        boolean expired = false;
        boolean suppressed = false;
        for (ClimateSuppressionZone z : CLIMATE_SUPPRESSION_ZONES) {
            if (now > z.expireTick()) {
                expired = true;
                continue;
            }
            if (z.netherSuppressed() == netherHeat && z.dim().equals(dim)
                    && pos.distSqr(z.center()) <= CLIMATE_SUPPRESS_RADIUS_SQR) {
                suppressed = true;
                break;
            }
        }
        if (expired) {
            CLIMATE_SUPPRESSION_ZONES.removeIf(z -> now > z.expireTick());
        }
        return suppressed;
    }

    @SubscribeEvent
    public static void onLevelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            CLIMATE_NEXT_TICK.remove(sl.dimension());
            if (!CLIMATE_SUPPRESSION_ZONES.isEmpty()) {
                ResourceKey<Level> dim = sl.dimension();
                CLIMATE_SUPPRESSION_ZONES.removeIf(z -> z.dim().equals(dim));
            }
        }
    }

    @SubscribeEvent
    public static void onServerStarted(net.minecraftforge.event.server.ServerStartedEvent event) {
        WorldConceptSavedData.get(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CLIMATE_NEXT_TICK.clear();
        CLIMATE_SUPPRESSION_ZONES.clear();
        WorldConceptSavedData.resetRuntimeState();
    }

    public static void clearClimateCooldown(ServerLevel sl, long packedPos) {
        ConcurrentHashMap<Long, Long> map = CLIMATE_NEXT_TICK.get(sl.dimension());
        if (map != null) {
            map.remove(packedPos);
        }
    }

    private WorldConceptHandler() {
    }

    public static void openWorldDissectionScreen(ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = ConceptRules.extend(ConceptRules.world(sp),collectWorldEntries(sl, sp));
        ModNetwork.sendToPlayer(sp, new OpenTraitSeverScreenPacket(
                OpenTraitSeverScreenPacket.MODE_WORLD, sp.getId(), sp.blockPosition(),
                new ItemStack(Items.CLOCK), "世界与时空规则", sl.dimension().location().toString(),
                20.0f, 20.0f, 1.0, 0x66CCFF, entries
        ));
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectWorldEntries(ServerLevel sl, ServerPlayer sp) {
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        GameRules rules = sl.getGameRules();
        ServerLevel timeWeatherLevel = sl.getServer().overworld() != null ? sl.getServer().overworld() : sl;
        WorldConceptSavedData savedData = WorldConceptSavedData.get(sl.getServer());
        String dimId = sl.dimension().location().toString();

        // 1. Weather law
        if (timeWeatherLevel.isThundering()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WEATHER_THUNDER,
                    "[天气法则] 雷暴天气 (Thunderstorm)",
                    "切下即瞬间放晴天穹；贴身或贴给方块/生物生成随身/定点雷暴乌云持续降雨劈雷！", false));
        } else if (timeWeatherLevel.isRaining()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WEATHER_RAIN,
                    "[天气法则] 降雨天气 (Rainfall)",
                    "切下即立刻雨过天晴；贴身或贴给方块/生物生成持续降雨、润湿与灭火的乌云！", false));
        } else {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WEATHER_CLEAR,
                    "[天气法则] 晴空万里 (Clear Sky)",
                    "切下晴朗天穹：立刻聚起阴云降雨；持法则纸右键随时放晴灭火！", false));
        }

        // 2. Celestial sun / moon
        if (timeWeatherLevel.isDay()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_SUN_DAY,
                    "[天体法则] 白昼烈日 (Daytime Sun)",
                    "切下烈日，世界瞬间坠入子夜；持法则纸右键召唤日照并灼烧亡灵！", false));
        } else {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_MOON_NIGHT,
                    "[天体法则] 幽暗夜月 (Midnight Moon)",
                    "切下夜月，世界瞬间迎回朝阳；持法则纸右键召唤夜幕与夜视，潜行看天恢复！", false));
        }

        // 3. Time-stop & cycle laws
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_TIME_STOP,
                "[时空法则] 局部时间定格力场 (Time-Stop)",
                "切下即在自身周围展开 7.5 格时停结界 8 秒并获「局部时间定格力场」纸，可贴给自身按右键/方块部署结界！", false));

        boolean daylight = rules.getBoolean(GameRules.RULE_DAYLIGHT);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_DAYLIGHT_CYCLE,
                daylight ? "[天体循环] 昼夜更替 (doDaylightCycle)" : "[天体循环] 昼夜更替（已冻结）",
                daylight ? "切下后太阳与月亮将悬停不动；持纸右键切换昼夜，潜行看天右键恢复流转！"
                        : "当前世界时间已定格；使用「昼夜更替法则纸」潜行仰望天空可恢复太阳运转", !daylight));

        boolean weatherCycle = rules.getBoolean(GameRules.RULE_WEATHER_CYCLE);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WEATHER_CYCLE,
                weatherCycle ? "[气象循环] 天气自然更替 (doWeatherCycle)" : "[气象循环] 天气更替（已锁定）",
                weatherCycle ? "切下后当前天气永久锁定不再自动变化；持纸右键可手动轮换晴雨雷暴！"
                        : "当前气候已锁定；使用「天气循环法则纸」潜行仰望天空可恢复自然更替", !weatherCycle));

        int randTick = rules.getInt(GameRules.RULE_RANDOMTICKING);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_RANDOM_TICK_SPEED,
                randTick > 0 ? "[世界刻速] 随机刻演化 (randomTickSpeed=" + randTick + ")" : "[世界刻速] 世界万物停止生长 (randomTickSpeed=0)",
                randTick > 0 ? "切下后农作物、树苗与草木停止随机生长；持纸右键可催化周围植物爆发生长！"
                        : "万物随机演化已暂停；使用法则纸潜行仰望天空可恢复默认刻速", randTick <= 0));

        // 4. Gravity & Damage laws
        boolean lowGrav = savedData.isLowGravityDim(dimId);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WORLD_GRAVITY,
                !lowGrav ? "[重力法则] 维度万有引力 (World Gravity)" : "[重力法则] 维度重力（已剥离·低重力飘浮）",
                !lowGrav ? "切下当前维度重力法则，全体进入低重力飘浮；持纸右键取消周围敌怪漂浮使其受重力下落，潜行看天恢复正常重力！"
                        : "当前维度处于低重力状态；使用「维度重力法则纸」潜行仰望天空可恢复正常重力", lowGrav));

        boolean fallDmg = rules.getBoolean(GameRules.RULE_FALL_DAMAGE);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_FALL_DAMAGE,
                fallDmg ? "[伤害法则] 摔落致伤法则 (fallDamage)" : "[伤害法则] 高空摔落免伤（已切断）",
                fallDmg ? "切下后全服生物高空坠落不再受伤；可贴身免疫摔落或潜行看天恢复！"
                        : "全服摔落伤害已关闭；潜行仰望天空使用法则纸可恢复", !fallDmg));

        boolean fireDmg = rules.getBoolean(GameRules.RULE_FIRE_DAMAGE);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_FIRE_DAMAGE,
                fireDmg ? "[伤害法则] 火焰灼伤法则 (fireDamage)" : "[伤害法则] 火焰灼伤（已切断）",
                fireDmg ? "切下后世界火焰不再造成燃烧伤害；持纸右键点燃周围敌怪或潜行看天恢复！"
                        : "全服火焰伤害已关闭；潜行仰望天空使用法则纸可恢复", !fireDmg));

        boolean drownDmg = rules.getBoolean(GameRules.RULE_DROWNING_DAMAGE);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_DROWNING_DAMAGE,
                drownDmg ? "[伤害法则] 水下窒息法则 (drowningDamage)" : "[伤害法则] 溺水窒息（已切断）",
                drownDmg ? "切下后水下氧气耗尽不会窒息；持纸右键清空周围敌怪氧气或潜行看天恢复！"
                        : "全服溺水伤害已关闭；潜行仰望天空使用法则纸可恢复", !drownDmg));

        boolean freezeDmg = rules.getBoolean(GameRules.RULE_FREEZE_DAMAGE);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_FREEZE_DAMAGE,
                freezeDmg ? "[伤害法则] 冻伤结冰法则 (freezeDamage)" : "[伤害法则] 细雪冻伤（已切断）",
                freezeDmg ? "切下后陷入细雪不再冻伤；持纸右键对周围敌怪施加细雪结霜或潜行看天恢复！"
                        : "全服冻伤伤害已关闭；潜行仰望天空使用法则纸可恢复", !freezeDmg));

        boolean fireTick = rules.getBoolean(GameRules.RULE_DOFIRETICK);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_FIRE_TICK,
                fireTick ? "[蔓延法则] 火焰蔓延与熄灭 (doFireTick)" : "[蔓延法则] 火焰蔓延（已冻结）",
                fireTick ? "切下后世界火焰停止蔓延与自动熄灭；持纸右键可向四周迸发一圈烈焰！"
                        : "火焰蔓延已冻结；潜行仰望天空使用法则纸可恢复", !fireTick));

        // 5. Fluid & Ecology laws
        boolean infWater = rules.getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WATER_INFINITE,
                infWater ? "[流体法则] 无限水再生 (waterSourceConversion)" : "[流体法则] 无限水（已切毁）",
                infWater ? "切下后破坏 2×2 无限水规律，水流不再合并成新水源；右键滋润附近农田炼药锅！"
                        : "无限水已关闭；潜行仰望天空使用法则纸可恢复无限水", !infWater));

        boolean lavaRenewable = rules.getBoolean(GameRules.RULE_LAVA_SOURCE_CONVERSION);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_LAVA_NON_INFINITE,
                !lavaRenewable ? "[流体法则] 岩浆不可再生封印" : "[流体法则] 岩浆不可再生封印（已打破·可无限造浆）",
                !lavaRenewable ? "切下原版岩浆不可再生封印！令岩浆像水一样支持 2×2 无限生成源头！"
                        : "当前岩浆可无限再生；潜行仰望天空使用法则纸可恢复原版封印", lavaRenewable));

        boolean mobSpawn = rules.getBoolean(GameRules.RULE_DOMOBSPAWNING);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_MOB_SPAWNING,
                mobSpawn ? "[生态法则] 自然刷怪生成 (doMobSpawning)" : "[生态法则] 自然刷怪（已清空禁止）",
                mobSpawn ? "切下后夜晚与洞穴不再自然刷怪；可对实体右键或潜行看天恢复！"
                        : "自然刷怪已关闭；潜行仰望天空使用法则纸可恢复", !mobSpawn));

        boolean mobGrief = rules.getBoolean(GameRules.RULE_MOBGRIEFING);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_MOB_GRIEFING,
                mobGrief ? "[破坏法则] 生物破坏地形 (mobGriefing)" : "[破坏法则] 生物破坏（已禁止·苦力怕不炸块）",
                mobGrief ? "切下后苦力怕、末影人与末影龙不再破坏方块，村民也不再翻地；贴给自身/生物可在周围 16 格内抑制生物破坏地形！"
                        : "生物破坏已禁止；可潜行看天恢复，或贴给自身/生物提供 16 格防破坏光环", !mobGrief));

        boolean insomnia = rules.getBoolean(GameRules.RULE_DOINSOMNIA);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INSOMNIA,
                insomnia ? "[梦魇法则] 失眠幻翼猎杀 (doInsomnia)" : "[梦魇法则] 失眠幻翼（已驱散）",
                insomnia ? "切下后连续不睡觉再也不会生成幻翼；持纸右键可放出 2 只幻翼攻击附近敌怪！"
                        : "失眠幻翼已禁止；潜行仰望天空使用法则纸可恢复", !insomnia));

        boolean wardenSpawn = rules.getBoolean(GameRules.RULE_DO_WARDEN_SPAWNING);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WARDEN_SPAWNING,
                wardenSpawn ? "[深暗法则] 监守者降临法则 (doWardenSpawning)" : "[深暗法则] 监守者召唤（已封印）",
                wardenSpawn ? "切下后幽匿尖啸体无法再唤出监守者；潜行看天恢复或对生物右键赋予无声潜行！"
                        : "监守者召唤已封印；潜行仰望天空使用法则纸可恢复", !wardenSpawn));

        boolean natRegen = rules.getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_NATURAL_REGEN,
                natRegen ? "[生命法则] 饱食自然回血 (naturalRegeneration)" : "[生命法则] 自然回血（已剥离）",
                natRegen ? "切下后全服进食饱腹不再自动回血（极限模式规则）；持纸右键以原版饱食消耗触发一次自然回血，或潜行看天恢复！"
                        : "自然回血已关闭；潜行仰望天空使用法则纸可恢复", !natRegen));

        boolean tileDrops = rules.getBoolean(GameRules.RULE_DOBLOCKDROPS);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_TILE_DROPS,
                tileDrops ? "[物质法则] 挖掘方块掉落 (doTileDrops)" : "[物质法则] 方块掉落（已禁掉）",
                tileDrops ? "切下后破坏方块不再掉落物品；可潜行看天恢复，或贴给自身/生物赋予 +2 幸运属性！"
                        : "方块掉落已关闭；潜行看天可恢复，或贴给自身/生物获得 +2 幸运属性", !tileDrops));

        boolean mobLoot = rules.getBoolean(GameRules.RULE_DOMOBLOOT);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_MOB_LOOT,
                mobLoot ? "[物质法则] 生物击杀掉落 (doMobLoot)" : "[物质法则] 生物掉落（已禁掉）",
                mobLoot ? "切下后击杀生物不再掉落战利品；可潜行看天恢复，或贴给自身/生物赋予击杀额外掉落加成！"
                        : "生物掉落已关闭；潜行看天可恢复，或贴给自身/生物获得击杀额外掉落加成", !mobLoot));

        // 6. Death & Loot law
        boolean keepInv = rules.getBoolean(GameRules.RULE_KEEPINVENTORY);
        if (keepInv) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_KEEP_INVENTORY,
                    "[死亡法则] 死亡不掉落 (keepInventory = true)",
                    "切下后关闭世界死亡不掉落，并获得「死亡不掉落法则纸」贴给个人独享保物！", false));
        } else {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_FORCE_DROP,
                    "[死亡法则] 死亡全爆出 (Forced Drop = true)",
                    "切下后世界关闭死亡掉落（keepInventory=true），并获「死亡全爆出法则」纸：贴给生物/BOSS 必爆全套穿戴装备，潜行看天恢复死亡掉落！", false));
        }

        // 7. Biome Climate law
        boolean hotClimate = sl.dimension() == Level.NETHER || sl.getBiome(sp.blockPosition()).value().getBaseTemperature() >= 1.5f;
        boolean coldClimate = !hotClimate && sl.getBiome(sp.blockPosition()).value().getBaseTemperature() <= 0.25f;
        if (hotClimate) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_CLIMATE_NETHER,
                    "[气候法则] 下界炽热蒸发 (Nether Heat)",
                    "贴给主世界方块/生物：半径内水流瞬间蒸发、冰融化，且床一躺即炸！", false));
        } else if (coldClimate) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_CLIMATE_COLD,
                    "[气候法则] 极寒暴雪气候 (Arctic Cold)",
                    "贴给沙漠或普通方块/生物：水流冻结为冰块并持续降下积雪！", false));
        } else {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_CLIMATE_TEMPERATE,
                    "[气候法则] 温和宜人气候 (Temperate Climate)",
                    "切下温柔的温和气侯；右键立即融雪灭火，还世界一片清朗舒爽！", false));
        }

        // 8. World Infection, Virus & Contagion Laws (Vanilla + Meme + Loaded Infection Mods)
        WorldContagionRuleHandler.appendContagionWorldEntries(sl, entries);
        return entries;
    }

    public static boolean canModifyWorldGameRule(ServerLevel sl, @Nullable ServerPlayer actor) {
        if (actor == null) {
            return true;
        }
        if ((sl.getServer().isDedicatedServer() || sl.getServer().getPlayerCount() > 1) && !actor.hasPermissions(2)) {
            actor.displayClientMessage(Component.literal("✦ 多人服务器中修改世界规则需要管理员（OP 2级）权限！")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        return true;
    }

    public static void handleWorldSeverRequest(ServerPlayer sp, SeverTraitRequestPacket msg) {
        if (msg.actionKind() != SeverTraitRequestPacket.ACTION_WORLD_TRAIT) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        if (isInsideActiveTimeStop(sl, sp)) {
            sp.displayClientMessage(Component.literal("✦ 你正处于时间定格之中，无法切割世界法则！").withStyle(ChatFormatting.RED), true);
            return;
        }
        String key = msg.strParam();
        List<OpenTraitSeverScreenPacket.TraitEntry> allowed = collectWorldEntries(sl, sp);
        boolean valid = allowed.stream().anyMatch(e -> key.equals(e.keyId()) && !e.severed());
        if (!valid) {
            sp.displayClientMessage(Component.literal("✦ 当前无法切割该世界法则！").withStyle(ChatFormatting.YELLOW), true);
            openWorldDissectionScreen(sp);
            return;
        }
        ItemStack paper = severWorldRule(sl, sp, key);
        if (!paper.isEmpty()) {
            if (!sp.getInventory().add(paper.copy())) {
                sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), paper));
            }
            sl.playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.45f);
        }
        openWorldDissectionScreen(sp);
    }

    public static ItemStack severWorldRule(ServerLevel sl, @Nullable ServerPlayer actor, String key) {
        if (WorldContagionRuleHandler.isContagionRuleKey(key)) {
            return WorldContagionRuleHandler.severContagionRule(sl, actor, key);
        }
        String dimName = sl.dimension().location().toString();
        ServerLevel overworld = sl.getServer().overworld() != null ? sl.getServer().overworld() : sl;
        long now = sl.getGameTime();
        switch (key) {
            case KEY_WEATHER_THUNDER -> {
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 天气法则冷却中，请稍候再试！").withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (!overworld.isThundering()) {
                    return ItemStack.EMPTY;
                }
                overworld.setWeatherParameters(12000, 0, false, false);
                overworld.setRainLevel(0.0f);
                overworld.setThunderLevel(0.0f);
                overworld.updateSkyBrightness();
                if (actor != null) {
                    if (!actor.isCreative()) {
                        actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 20L);
                    }
                    actor.displayClientMessage(Component.literal("✦ 已将天空的「雷暴法则」切下，天穹瞬间放晴！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "weather:thunder", "雷暴乌云天气", dimName);
            }
            case KEY_WEATHER_RAIN -> {
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 天气法则冷却中，请稍候再试！").withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (!overworld.isRaining()) {
                    return ItemStack.EMPTY;
                }
                overworld.setWeatherParameters(12000, 0, false, false);
                overworld.setRainLevel(0.0f);
                overworld.setThunderLevel(0.0f);
                overworld.updateSkyBrightness();
                if (actor != null) {
                    if (!actor.isCreative()) {
                        actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 20L);
                    }
                    actor.displayClientMessage(Component.literal("✦ 已将天空的「降雨法则」切下，天穹瞬间放晴！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "weather:rain", "降雨乌云天气", dimName);
            }
            case KEY_WEATHER_CLEAR -> {
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 天气法则冷却中，请稍候再试！").withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (overworld.isRaining() || overworld.isThundering()) {
                    return ItemStack.EMPTY;
                }
                overworld.setWeatherParameters(0, 6000, true, false);
                overworld.setRainLevel(1.0f);
                overworld.updateSkyBrightness();
                if (actor != null) {
                    if (!actor.isCreative()) {
                        actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 20L);
                    }
                    actor.displayClientMessage(Component.literal("✦ 已将「晴空万里」切下！乌云汇聚，天穹降下大雨！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_WEATHER_CLEAR, "晴空万里法则", dimName);
            }
            case KEY_SUN_DAY -> {
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 天体法则冷却中，请稍候再试！").withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (!overworld.isDay()) {
                    return ItemStack.EMPTY;
                }
                overworld.setDayTime(18000L);
                overworld.updateSkyBrightness();
                if (actor != null) {
                    if (!actor.isCreative()) {
                        actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 20L);
                    }
                    actor.displayClientMessage(Component.literal("✦ 已一刀劈落「白昼烈日」！世界瞬间坠入子夜星空！")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_SUN_DAY, "白昼烈日法则", dimName);
            }
            case KEY_MOON_NIGHT -> {
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 天体法则冷却中，请稍候再试！").withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (overworld.isDay()) {
                    return ItemStack.EMPTY;
                }
                overworld.setDayTime(1000L);
                overworld.updateSkyBrightness();
                if (actor != null) {
                    if (!actor.isCreative()) {
                        actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 20L);
                    }
                    actor.displayClientMessage(Component.literal("✦ 已斩去「幽暗夜月」！朝阳重临大地！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_MOON_NIGHT, "幽暗夜月法则", dimName);
            }
            case KEY_TIME_STOP -> {
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 时空法则冷却中，请稍候再试！")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative()) {
                    actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 60L);
                }
                Vec3 center = actor != null ? actor.position() : Vec3.atCenterOf(sl.getSharedSpawnPos());
                createTimeStopZone(sl, center, 7.5f, 160, actor != null ? actor.getUUID() : null, null);
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切割此处「时间流逝」！7.5 格时停结界已展开！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "world:time_stop", "局部时间定格力场", dimName);
            }
            case KEY_DAYLIGHT_CYCLE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断世界「昼夜更替」！日月停悬于天穹！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_DAYLIGHT_CYCLE, "昼夜更替法则", dimName);
            }
            case KEY_WEATHER_CYCLE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「天气自然更替」！当前天象被永久锁定！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_WEATHER_CYCLE, "天气更替法则", dimName);
            }
            case KEY_RANDOM_TICK_SPEED -> {
                if (sl.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) <= 0 || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已把世界随机刻速斩为 0！万物生长暂停！")
                            .withStyle(ChatFormatting.GREEN), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_RANDOM_TICK_SPEED, "世界演化刻速法则", dimName);
            }
            case KEY_WORLD_GRAVITY -> {
                WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());
                if (data.isLowGravityDim(dimName) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                data.setLowGravityDim(dimName, true);
                if (actor != null) {
                    sl.sendParticles(ParticleTypes.END_ROD, actor.getX(), actor.getY() + 1.0, actor.getZ(), 28, 3.0, 1.0, 3.0, 0.04);
                    for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(12.0), Entity::isAlive)) {
                        le.addDeltaMovement(new Vec3(0.0, 0.30, 0.0));
                        le.hurtMarked = true;
                    }
                    actor.displayClientMessage(Component.literal("✦ 已剥离当前维度的「万有引力」！全维度进入月球低重力飘浮态！")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_WORLD_GRAVITY, "维度重力法则", dimName);
            }
            case KEY_FALL_DAMAGE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_FALL_DAMAGE) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_FALL_DAMAGE).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「摔落伤害法则」！世间万物再高坠落也不伤分毫！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_FALL_DAMAGE, "摔落致伤法则", dimName);
            }
            case KEY_FIRE_DAMAGE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_FIRE_DAMAGE) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_FIRE_DAMAGE).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「火焰灼伤法则」！天下火焰化作不伤人之冷火！")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_FIRE_DAMAGE, "火焰灼伤法则", dimName);
            }
            case KEY_DROWNING_DAMAGE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DROWNING_DAMAGE) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DROWNING_DAMAGE).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「溺水窒息法则」！深海不再夺走任何呼吸！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_DROWNING_DAMAGE, "水下窒息法则", dimName);
            }
            case KEY_FREEZE_DAMAGE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_FREEZE_DAMAGE) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_FREEZE_DAMAGE).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「细雪冻伤法则」！凛冬不再冻裂血肉！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_FREEZE_DAMAGE, "细雪冻伤法则", dimName);
            }
            case KEY_FIRE_TICK -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「火焰蔓延法则」！全服火势定格永不扩散熄灭！")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_FIRE_TICK, "火焰蔓延法则", dimName);
            }
            case KEY_WATER_INFINITE -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_WATER_SOURCE_CONVERSION).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切毁「无限水再生法则」！从此不再有 2×2 无限水！")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_WATER_INFINITE, "无限水再生法则", dimName);
            }
            case KEY_LAVA_NON_INFINITE -> {
                if (sl.getGameRules().getBoolean(GameRules.RULE_LAVA_SOURCE_CONVERSION) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_LAVA_SOURCE_CONVERSION).set(true, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已斩破「岩浆不可再生封印」！此刻起岩浆亦可无限汇流成源！")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_LAVA_NON_INFINITE, "岩浆不可再生封印", dimName);
            }
            case KEY_MOB_SPAWNING -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「自然刷怪法则」！黑夜与洞穴归于宁静！")
                            .withStyle(ChatFormatting.GREEN), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_MOB_SPAWNING, "自然刷怪法则", dimName);
            }
            case KEY_MOB_GRIEFING -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「生物破坏法则」！苦力怕与末影人无法再摧毁一砖一瓦！")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_MOB_GRIEFING, "生物破坏地形法则", dimName);
            }
            case KEY_INSOMNIA -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DOINSOMNIA) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DOINSOMNIA).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「失眠幻翼法则」！熬夜再也不会引来天空猎手！")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_INSOMNIA, "失眠幻翼法则", dimName);
            }
            case KEY_WARDEN_SPAWNING -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DO_WARDEN_SPAWNING) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DO_WARDEN_SPAWNING).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已斩封「监守者降临法则」！深暗之域的幽匿再难唤出恐怖守卫！")
                            .withStyle(ChatFormatting.DARK_AQUA), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_WARDEN_SPAWNING, "监守者降临法则", dimName);
            }
            case KEY_NATURAL_REGEN -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已剥离「自然回血法则」！饱食不再自动愈合伤口！")
                            .withStyle(ChatFormatting.RED), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_NATURAL_REGEN, "饱食自然回血法则", dimName);
            }
            case KEY_TILE_DROPS -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「挖掘方块掉落法则」！此后挖碎方块将彻底湮灭！")
                            .withStyle(ChatFormatting.GRAY), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_TILE_DROPS, "挖掘方块掉落法则", dimName);
            }
            case KEY_MOB_LOOT -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) || !canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已切断「生物击杀掉落法则」！此后击杀生物将不再掉落物品！")
                            .withStyle(ChatFormatting.GRAY), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_MOB_LOOT, "生物击杀掉落法则", dimName);
            }
            case KEY_CLIMATE_TEMPERATE -> {
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 世界法则冷却中，请稍候再试！")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative()) {
                    actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 40L);
                }
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已剪下一片「温和气候法则」！")
                            .withStyle(ChatFormatting.GREEN), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_CLIMATE_TEMPERATE, "温和气候法则", dimName);
            }
            case KEY_CLIMATE_NETHER -> {
                boolean hotClimate = sl.dimension() == Level.NETHER
                        || (actor != null && sl.getBiome(actor.blockPosition()).value().getBaseTemperature() >= 1.5f);
                if (!hotClimate) {
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 世界法则冷却中，请稍候再试！")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (actor != null && !actor.isCreative()) {
                    actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 40L);
                }
                if (actor != null) {
                    addClimateSuppressionZone(sl, actor.blockPosition(), true);
                    sl.sendParticles(ParticleTypes.SPLASH, actor.getX(), actor.getY() + 1.0, actor.getZ(), 24, 1.5, 0.5, 1.5, 0.08);
                    actor.displayClientMessage(Component.literal("✦ 已提取「下界炽热气候」并在周围 32 格形成「热蒸发抑制绿洲」！")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_nether", "下界炽热蒸发气候 (Nether Heat)", dimName);
            }
            case KEY_CLIMATE_COLD -> {
                boolean coldClimate = actor != null && sl.dimension() != Level.NETHER
                        && sl.getBiome(actor.blockPosition()).value().getBaseTemperature() <= 0.25f;
                if (!coldClimate) {
                    return ItemStack.EMPTY;
                }
                if (!actor.isCreative() && now < actor.getPersistentData().getLong(TAG_WORLD_SEVER_CD)) {
                    actor.displayClientMessage(Component.literal("✦ 世界法则冷却中，请稍候再试！")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return ItemStack.EMPTY;
                }
                if (!actor.isCreative()) {
                    actor.getPersistentData().putLong(TAG_WORLD_SEVER_CD, now + 40L);
                }
                addClimateSuppressionZone(sl, actor.blockPosition(), false);
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, actor.getX(), actor.getY() + 1.0, actor.getZ(), 20, 1.5, 0.5, 1.5, 0.05);
                actor.displayClientMessage(Component.literal("✦ 已提取「极寒暴雪气候」并在周围 32 格形成「极寒抑制暖域」！")
                        .withStyle(ChatFormatting.AQUA), true);
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_cold", "极寒暴雪冻冰气候 (Arctic Cold)", dimName);
            }
            case KEY_KEEP_INVENTORY -> {
                if (!sl.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
                    return ItemStack.EMPTY;
                }
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已将世界规则「死亡不掉落」切下！当前世界死亡将正常掉落物品。")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_KEEP_INVENTORY, "死亡不掉落法则", dimName);
            }
            case KEY_FORCE_DROP -> {
                if (sl.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
                    return ItemStack.EMPTY;
                }
                if (!canModifyWorldGameRule(sl, actor)) {
                    return ItemStack.EMPTY;
                }
                sl.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, sl.getServer());
                if (actor != null) {
                    actor.displayClientMessage(Component.literal("✦ 已将「死亡全爆出法则」从世界切下！当前世界已转为保留背包状态。")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_LOOT_TABLE, KEY_FORCE_DROP, "死亡全爆出法则", dimName);
            }
            default -> {
                return ItemStack.EMPTY;
            }
        }
    }

    public static boolean isWorldRulePaperKey(@Nullable String keyId) {
        if (keyId == null || keyId.isEmpty()) {
            return false;
        }
        if (WorldContagionRuleHandler.isContagionRuleKey(keyId)) {
            return true;
        }
        return switch (keyId) {
            case KEY_WEATHER_CLEAR, KEY_SUN_DAY, KEY_MOON_NIGHT, KEY_CLIMATE_TEMPERATE,
                    KEY_DAYLIGHT_CYCLE, KEY_WEATHER_CYCLE, KEY_WORLD_GRAVITY,
                    KEY_FALL_DAMAGE, KEY_FIRE_DAMAGE, KEY_DROWNING_DAMAGE, KEY_FREEZE_DAMAGE,
                    KEY_FIRE_TICK, KEY_MOB_SPAWNING, KEY_MOB_GRIEFING, KEY_INSOMNIA,
                    KEY_WARDEN_SPAWNING, KEY_NATURAL_REGEN, KEY_RANDOM_TICK_SPEED,
                    KEY_TILE_DROPS, KEY_MOB_LOOT, KEY_WATER_INFINITE, KEY_LAVA_NON_INFINITE -> true;
            default -> false;
        };
    }

    public static boolean handleWorldRulePaperUse(ServerLevel sl, ServerPlayer sp, ItemStack stack, String keyId) {
        if (keyId == null || keyId.isEmpty()) {
            return false;
        }
        if (WorldContagionRuleHandler.isContagionRuleKey(keyId)) {
            return WorldContagionRuleHandler.handleContagionPaperUse(sl, sp, stack, keyId);
        }
        boolean skyRestore = sp.isShiftKeyDown() && sp.getXRot() < -20.0f;
        MinecraftServer server = sl.getServer();
        GameRules rules = sl.getGameRules();
        String dimId = sl.dimension().location().toString();

        if (KEY_KEEP_INVENTORY.equals(keyId) && skyRestore) {
            if (!canModifyWorldGameRule(sl, sp)) {
                return false;
            }
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, server);
            sl.sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.5, sp.getZ(), 24, 0.6, 0.8, 0.6, 0.12);
            sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.3f);
            sp.displayClientMessage(Component.literal("✦ 已将「死亡不掉落法则」归还天穹！全服死亡将保留物品！")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        }
        if (KEY_FORCE_DROP.equals(keyId) && skyRestore) {
            if (!canModifyWorldGameRule(sl, sp)) {
                return false;
            }
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(false, server);
            sl.sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.5, sp.getZ(), 24, 0.6, 0.8, 0.6, 0.12);
            sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.3f);
            sp.displayClientMessage(Component.literal("✦ 已将「死亡全爆出法则」归还天穹！世界恢复死亡掉落。")
                    .withStyle(ChatFormatting.GOLD), true);
            return true;
        }

        if (!isWorldRulePaperKey(keyId)) {
            return false;
        }

        ServerLevel overworld = server.overworld() != null ? server.overworld() : sl;
        if (skyRestore) {
            if (!canModifyWorldGameRule(sl, sp)) {
                return false;
            }
            switch (keyId) {
                case KEY_WEATHER_CLEAR -> {
                    overworld.setWeatherParameters(12000, 0, false, false);
                    overworld.setRainLevel(0.0f);
                    overworld.setThunderLevel(0.0f);
                    overworld.updateSkyBrightness();
                    sp.displayClientMessage(Component.literal("✦ 已将「晴空万里」归还天穹，世界瞬间放晴！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_SUN_DAY -> {
                    overworld.setDayTime(1000L);
                    overworld.updateSkyBrightness();
                    sp.displayClientMessage(Component.literal("✦ 已将「白昼烈日」升回东天，光明重回大地！").withStyle(ChatFormatting.GOLD), true);
                }
                case KEY_MOON_NIGHT -> {
                    overworld.setDayTime(18000L);
                    overworld.updateSkyBrightness();
                    sp.displayClientMessage(Component.literal("✦ 已将「幽暗夜月」高悬天际，万籁入夜！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_DAYLIGHT_CYCLE -> {
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复世界「昼夜更替」！日月重新流转！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_WEATHER_CYCLE -> {
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复世界「天气自然更替」！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_WORLD_GRAVITY -> {
                    WorldConceptSavedData.get(server).setLowGravityDim(dimId, false);
                    sp.displayClientMessage(Component.literal("✦ 已将「万有引力」归还当前维度，重力恢复正常！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                case KEY_FALL_DAMAGE -> {
                    rules.getRule(GameRules.RULE_FALL_DAMAGE).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「摔落致伤法则」！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_FIRE_DAMAGE -> {
                    rules.getRule(GameRules.RULE_FIRE_DAMAGE).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「火焰灼伤法则」！").withStyle(ChatFormatting.GOLD), true);
                }
                case KEY_DROWNING_DAMAGE -> {
                    rules.getRule(GameRules.RULE_DROWNING_DAMAGE).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「水下窒息法则」！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_FREEZE_DAMAGE -> {
                    rules.getRule(GameRules.RULE_FREEZE_DAMAGE).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「细雪冻伤法则」！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_FIRE_TICK -> {
                    rules.getRule(GameRules.RULE_DOFIRETICK).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「火焰蔓延与熄灭法则」！").withStyle(ChatFormatting.GOLD), true);
                }
                case KEY_WATER_INFINITE -> {
                    rules.getRule(GameRules.RULE_WATER_SOURCE_CONVERSION).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「2×2 无限水再生法则」！").withStyle(ChatFormatting.AQUA), true);
                }
                case KEY_LAVA_NON_INFINITE -> {
                    rules.getRule(GameRules.RULE_LAVA_SOURCE_CONVERSION).set(false, server);
                    sp.displayClientMessage(Component.literal("✦ 已重塑「岩浆不可再生原版封印」！").withStyle(ChatFormatting.GOLD), true);
                }
                case KEY_MOB_SPAWNING -> {
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「自然刷怪生态法则」！").withStyle(ChatFormatting.GREEN), true);
                }
                case KEY_MOB_GRIEFING -> {
                    rules.getRule(GameRules.RULE_MOBGRIEFING).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「生物破坏地形法则」！").withStyle(ChatFormatting.YELLOW), true);
                }
                case KEY_INSOMNIA -> {
                    rules.getRule(GameRules.RULE_DOINSOMNIA).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「失眠幻翼法则」！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                case KEY_WARDEN_SPAWNING -> {
                    rules.getRule(GameRules.RULE_DO_WARDEN_SPAWNING).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已解除封印，恢复「监守者降临法则」！").withStyle(ChatFormatting.DARK_AQUA), true);
                }
                case KEY_NATURAL_REGEN -> {
                    rules.getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「饱食自然回血法则」！").withStyle(ChatFormatting.GREEN), true);
                }
                case KEY_TILE_DROPS -> {
                    rules.getRule(GameRules.RULE_DOBLOCKDROPS).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「挖掘方块掉落法则」！").withStyle(ChatFormatting.GREEN), true);
                }
                case KEY_MOB_LOOT -> {
                    rules.getRule(GameRules.RULE_DOMOBLOOT).set(true, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复「生物击杀掉落法则」！").withStyle(ChatFormatting.GREEN), true);
                }
                case KEY_RANDOM_TICK_SPEED -> {
                    rules.getRule(GameRules.RULE_RANDOMTICKING).set(3, server);
                    sp.displayClientMessage(Component.literal("✦ 已恢复世界「默认随机刻速 (randomTickSpeed=3)」！").withStyle(ChatFormatting.GREEN), true);
                }
                case KEY_CLIMATE_TEMPERATE -> {
                    overworld.setWeatherParameters(12000, 0, false, false);
                    overworld.setRainLevel(0.0f);
                    sp.displayClientMessage(Component.literal("✦ 「温和气候」回归天穹，万物清宁！").withStyle(ChatFormatting.GREEN), true);
                }
                default -> {
                    return false;
                }
            }
            sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.8, sp.getZ(), 26, 0.7, 0.9, 0.7, 0.08);
            sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
            return true;
        }

        // Direct right-click: invoke personal/local manifestation of that world law!
        switch (keyId) {
            case KEY_WEATHER_CLEAR -> {
                if (canModifyWorldGameRule(sl, sp)) {
                    overworld.setWeatherParameters(12000, 0, false, false);
                    overworld.setRainLevel(0.0f);
                    overworld.setThunderLevel(0.0f);
                }
                if (sp.mayBuild()) {
                    BlockPos c = sp.blockPosition();
                    for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -2, -6), c.offset(6, 3, 6))) {
                        if (sl.isLoaded(p) && sl.mayInteract(sp, p) && sl.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
                            sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
                sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.3f);
                sp.displayClientMessage(Component.literal("✦ 激发「晴空法则」：驱散阴云并熄灭周围 6 格明火！").withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_SUN_DAY -> {
                if (canModifyWorldGameRule(sl, sp)) {
                    overworld.setDayTime(1000L);
                }
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
                        e -> e != sp && e.isAlive() && e.getMobType() == net.minecraft.world.entity.MobType.UNDEAD
                                && !(e instanceof Husk)
                                && !e.isInWaterRainOrBubble()
                                && !e.isInPowderSnow
                                && e.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                                && sl.canSeeSky(BlockPos.containing(e.getX(), e.getEyeY(), e.getZ()))
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.setSecondsOnFire(8);
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().onFire(), 6.0f);
                }
                sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 1.2, sp.getZ(), 24, 2.5, 0.6, 2.5, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9f, 1.1f);
                sp.displayClientMessage(Component.literal("✦ 烈日降临！灼烧 8 格内无遮挡的露天亡灵生物！").withStyle(ChatFormatting.GOLD), true);
            }
            case KEY_MOON_NIGHT -> {
                if (canModifyWorldGameRule(sl, sp)) {
                    overworld.setDayTime(13000L);
                }
                sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, true, false));
                sl.sendParticles(ParticleTypes.WITCH, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.5, 0.6, 0.5, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85f, 0.85f);
                sp.displayClientMessage(Component.literal("✦ 夜月加护：招来夜色并获得 60 秒夜视！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            case KEY_DAYLIGHT_CYCLE -> {
                if (!canModifyWorldGameRule(sl, sp)) {
                    return false;
                }
                overworld.setDayTime(overworld.getDayTime() + 12000L);
                sl.playSound(null, sp.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.9f, 1.2f);
                sp.displayClientMessage(Component.literal("✦ 拨动昼夜齿轮：世界时光跃迁半日！").withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_WEATHER_CYCLE -> {
                if (!canModifyWorldGameRule(sl, sp)) {
                    return false;
                }
                if (overworld.isThundering()) {
                    overworld.setWeatherParameters(12000, 0, false, false);
                } else if (overworld.isRaining()) {
                    overworld.setWeatherParameters(0, 6000, true, true);
                } else {
                    overworld.setWeatherParameters(0, 6000, true, false);
                }
                sl.playSound(null, sp.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.55f, 1.4f);
                sp.displayClientMessage(Component.literal("✦ 气象法则轮转：已切换下一阶段天气！").withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_WORLD_GRAVITY -> {
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(10.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.removeEffect(MobEffects.LEVITATION);
                    le.removeEffect(MobEffects.SLOW_FALLING);
                    if (!le.onGround()) {
                        le.setDeltaMovement(le.getDeltaMovement().x, Math.min(le.getDeltaMovement().y, -0.85), le.getDeltaMovement().z);
                        le.hurtMarked = true;
                    }
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().fall(), 5.0f);
                }
                sl.sendParticles(ParticleTypes.CLOUD, sp.getX(), sp.getY() + 0.3, sp.getZ(), 18, 2.5, 0.3, 2.5, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7f, 0.7f);
                sp.displayClientMessage(Component.literal("✦ 万有引力显化：驱散周围敌对漂浮并压制下落！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            case KEY_FALL_DAMAGE -> {
                int triggered = 0;
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(9.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    if (!le.onGround() && (le.fallDistance >= 2.0f || le.getDeltaMovement().y < -0.25)) {
                        float fallDist = Math.max(4.0f, le.fallDistance);
                        le.causeFallDamage(fallDist, 1.0f, sl.damageSources().fall());
                        le.fallDistance = 0.0f;
                    }
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().fall(), 8.0f);
                    triggered++;
                }
                if (triggered <= 0) {
                    return false;
                }
                sl.sendParticles(ParticleTypes.CLOUD, sp.getX(), sp.getY() + 0.4, sp.getZ(), 16, 2.5, 0.4, 2.5, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 0.85f, 0.9f);
                sp.displayClientMessage(Component.literal("✦ 兑现「摔落致伤法则」：令 " + triggered + " 名目标直接结算摔伤！")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_FIRE_DAMAGE -> {
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.setSecondsOnFire(5);
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().inFire(), 6.0f);
                }
                sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 0.8, sp.getZ(), 28, 2.5, 0.6, 2.5, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9f, 0.95f);
                sp.displayClientMessage(Component.literal("✦ 激发「火焰灼伤法则」：点燃并灼伤周围敌怪！").withStyle(ChatFormatting.GOLD), true);
            }
            case KEY_DROWNING_DAMAGE -> {
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.setAirSupply(0);
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().drown(), 6.0f);
                }
                sl.sendParticles(ParticleTypes.BUBBLE_POP, sp.getX(), sp.getY() + 1.0, sp.getZ(), 24, 2.5, 0.8, 2.5, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 0.85f, 0.85f);
                sp.displayClientMessage(Component.literal("✦ 激发「水下窒息法则」：令周围敌怪窒息受创！").withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_FREEZE_DAMAGE -> {
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.setTicksFrozen(Math.max(le.getTicksFrozen(), 240));
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().freeze(), 6.0f);
                }
                sl.sendParticles(ParticleTypes.SNOWFLAKE, sp.getX(), sp.getY() + 1.0, sp.getZ(), 28, 2.5, 0.8, 2.5, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 0.9f, 1.0f);
                sp.displayClientMessage(Component.literal("✦ 激发「细雪冻伤法则」：令周围敌怪冰冻受创！").withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_FIRE_TICK -> {
                if (sp.mayBuild()) {
                    BlockPos c = sp.blockPosition();
                    for (int a = 0; a < 8; a++) {
                        double ang = (Math.PI * 2.0 * a) / 8.0;
                        BlockPos fp = BlockPos.containing(c.getX() + 0.5 + Math.cos(ang) * 2.5, c.getY(), c.getZ() + 0.5 + Math.sin(ang) * 2.5);
                        if (sl.isLoaded(fp) && sl.mayInteract(sp, fp) && sl.getBlockState(fp).isAir()
                                && Blocks.FIRE.defaultBlockState().canSurvive(sl, fp)) {
                            sl.setBlock(fp, Blocks.FIRE.defaultBlockState(), 3);
                        }
                    }
                }
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(3.5),
                        e -> e != sp && e.isAlive() && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.setSecondsOnFire(5);
                }
                sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 0.5, sp.getZ(), 28, 1.8, 0.4, 1.8, 0.06);
                sl.playSound(null, sp.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9f, 1.0f);
                sp.displayClientMessage(Component.literal("✦ 激发「烈焰蔓延法则」：周围燃起炽热火环！").withStyle(ChatFormatting.GOLD), true);
            }
            case KEY_MOB_LOOT -> {
                return false;
            }
            case KEY_MOB_SPAWNING -> {
                net.minecraft.world.entity.animal.Wolf wolf = EntityType.WOLF.create(sl);
                if (wolf != null) {
                    wolf.setPos(sp.getX() + 1.0, sp.getY() + 0.2, sp.getZ() + 1.0);
                    wolf.tame(sp);
                    wolf.setCustomName(Component.literal("概念驯服战狼").withStyle(ChatFormatting.GOLD));
                    sl.addFreshEntity(wolf);
                }
                sl.sendParticles(ParticleTypes.HEART, sp.getX(), sp.getY() + 1.0, sp.getZ(), 12, 0.6, 0.5, 0.6, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.WOLF_HOWL, SoundSource.NEUTRAL, 0.9f, 1.15f);
                sp.displayClientMessage(Component.literal("✦ 激发「生态召唤法则」：召唤 1 只驯服战狼随行！").withStyle(ChatFormatting.GOLD), true);
            }
            case KEY_WARDEN_SPAWNING -> {
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(12.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    sl.sendParticles(ParticleTypes.SONIC_BOOM, le.getX(), le.getY() + le.getBbHeight() * 0.5, le.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                    hurtDirectConceptDamage(sl, sp, le, sl.damageSources().sonicBoom(sp), 10.0f);
                    Vec3 delta = le.position().subtract(sp.position());
                    double hLen = Math.hypot(delta.x, delta.z);
                    double kx = hLen > 1.0E-4 ? (delta.x / hLen) * 1.1 : 0.0;
                    double kz = hLen > 1.0E-4 ? (delta.z / hLen) * 1.1 : 0.0;
                    le.push(kx, 0.35, kz);
                    le.hurtMarked = true;
                }
                sl.sendParticles(ParticleTypes.SONIC_BOOM, sp.getX(), sp.getY() + 1.2, sp.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0f, 1.0f);
                sp.displayClientMessage(Component.literal("✦ 激发「深暗音波法则」：爆发 12 格监守者音波震慑！").withStyle(ChatFormatting.DARK_AQUA), true);
            }
            case KEY_MOB_GRIEFING -> {
                SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
                    cap.addBorrowedBioPassive("bio:explosive_body");
                    SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                    ConceptKnifeDispatcher.syncSever(sp);
                });
                sl.sendParticles(ParticleTypes.EXPLOSION, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.5, 0.4, 0.5, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.CREEPER_PRIMED, SoundSource.PLAYERS, 0.85f, 1.2f);
                sp.displayClientMessage(Component.literal("✦ 激发「地形爆破法则」：自身获得「高爆反震护体」！").withStyle(ChatFormatting.GREEN), true);
            }
            case KEY_TILE_DROPS -> {
                sp.addEffect(new MobEffectInstance(MobEffects.LUCK, 1200, 1, true, true));
                SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
                    cap.addBorrowedBioPassive(PlayerUniversalTraitHandler.BIO_RULE_TILE_FORTUNE);
                    SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                    ConceptKnifeDispatcher.syncSever(sp);
                });
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.6, 0.5, 0.6, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9f, 1.2f);
                sp.displayClientMessage(Component.literal("✦ 激发「物质垂青法则」：获得幸运 II 与永久掘矿双倍暴落！").withStyle(ChatFormatting.GOLD), true);
            }
            case KEY_LAVA_NON_INFINITE -> {
                sp.clearFire();
                sp.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200, 0, true, false));
                SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, ISeveredCapability.PERMANENT_DURATION);
                    cap.addBorrowedImmunityFlag("fire");
                    SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                    ConceptKnifeDispatcher.syncSever(sp);
                });
                sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 1.0, sp.getZ(), 18, 0.6, 0.5, 0.6, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.9f, 1.1f);
                sp.displayClientMessage(Component.literal("✦ 激发「熔岩驯服法则」：获得永久火免与 60 秒抗火！").withStyle(ChatFormatting.GOLD), true);
            }
            case KEY_INSOMNIA -> {
                LivingEntity target = ConceptKnifeDispatcher.findAimedLiving(sl, sp, 16.0);
                for (int i = 0; i < 2; i++) {
                    Mob ph = NativeMobMechanicEngine.spawnAlliedMob(
                            sl, sp, "minecraft:phantom",
                            sp.getX() + (i == 0 ? 1.2 : -1.2), sp.getY() + 2.2, sp.getZ() + 1.0);
                    if (ph != null) {
                        ph.setCustomName(Component.literal("概念幻翼猎手").withStyle(ChatFormatting.LIGHT_PURPLE));
                        if (target != null && target.isAlive() && !target.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, target)) {
                            ph.setTarget(target);
                        }
                    }
                }
                sl.playSound(null, sp.blockPosition(), SoundEvents.PHANTOM_AMBIENT, SoundSource.HOSTILE, 0.9f, 1.1f);
                sp.displayClientMessage(Component.literal("✦ 激发「失眠梦魇法则」：召唤 2 只友方幻翼猎手！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            case KEY_NATURAL_REGEN -> {
                sp.heal(8.0f);
                sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0, true, false));
                sl.sendParticles(ParticleTypes.HEART, sp.getX(), sp.getY() + 1.0, sp.getZ(), 12, 0.4, 0.4, 0.4, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.65f, 1.4f);
                sp.displayClientMessage(Component.literal("✦ 激发「生命回血法则」：回复 8 点生命并获得再生 I！").withStyle(ChatFormatting.GREEN), true);
            }
            case KEY_RANDOM_TICK_SPEED -> {
                int ticked = 0;
                BlockPos c = sp.blockPosition();
                if (sp.mayBuild()) {
                    for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 3, 5))) {
                        if (!sl.isLoaded(p) || !sl.mayInteract(sp, p)) {
                            continue;
                        }
                        BlockState st = sl.getBlockState(p);
                        if (st.isRandomlyTicking()) {
                            BlockPos bp = p.immutable();
                            for (int pass = 0; pass < 18; pass++) {
                                BlockState cur = sl.getBlockState(bp);
                                if (!cur.isRandomlyTicking()) {
                                    break;
                                }
                                cur.randomTick(sl, bp, sl.random);
                            }
                            if (ticked < 16) {
                                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, bp.getX() + 0.5, bp.getY() + 0.6, bp.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.02);
                            }
                            ticked++;
                        }
                    }
                }
                sl.playSound(null, c, SoundEvents.BONE_MEAL_USE, SoundSource.PLAYERS, 1.0f, 1.1f);
                sp.displayClientMessage(Component.literal("✦ 激发「高倍随机刻」：已催化 " + ticked + " 处植物/方块加速演化！").withStyle(ChatFormatting.GREEN), true);
            }
            case KEY_WATER_INFINITE -> {
                int hydrated = 0;
                if (sp.mayBuild()) {
                    BlockPos c = sp.blockPosition();
                    for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 1, 5))) {
                        if (!sl.isLoaded(p) || !sl.mayInteract(sp, p)) {
                            continue;
                        }
                        BlockState st = sl.getBlockState(p);
                        if (st.getBlock() instanceof FarmBlock && st.hasProperty(FarmBlock.MOISTURE) && st.getValue(FarmBlock.MOISTURE) < 7) {
                            sl.setBlock(p, st.setValue(FarmBlock.MOISTURE, 7), 2);
                            hydrated++;
                        } else if (st.is(Blocks.CAULDRON) || (st.is(Blocks.WATER_CAULDRON)
                                && st.hasProperty(LayeredCauldronBlock.LEVEL) && st.getValue(LayeredCauldronBlock.LEVEL) < 3)) {
                            sl.setBlock(p, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), 3);
                            hydrated++;
                        }
                    }
                }
                sl.sendParticles(ParticleTypes.SPLASH, sp.getX(), sp.getY() + 0.5, sp.getZ(), 24, 1.8, 0.3, 1.8, 0.08);
                sl.playSound(null, sp.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.9f, 1.15f);
                sp.displayClientMessage(Component.literal("✦ 涌现「再生水泉」：已注满周边炼药锅与 " + hydrated + " 格农田！").withStyle(ChatFormatting.AQUA), true);
            }
            case KEY_CLIMATE_TEMPERATE -> {
                if (sp.isOnFire()) {
                    sp.clearFire();
                }
                sp.setTicksFrozen(0);
                if (sp.mayBuild()) {
                    BlockPos c = sp.blockPosition();
                    for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, -1, -5), c.offset(5, 2, 5))) {
                        if (!sl.isLoaded(p) || !sl.mayInteract(sp, p)) {
                            continue;
                        }
                        BlockState st = sl.getBlockState(p);
                        if (st.is(Blocks.SNOW) || st.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
                            sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, sp.getX(), sp.getY() + 1.0, sp.getZ(), 18, 1.2, 0.5, 1.2, 0.04);
                sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85f, 1.25f);
                sp.displayClientMessage(Component.literal("✦ 扩散「温和气候」：已融雪熄火并驱除冻结灼烧！").withStyle(ChatFormatting.GREEN), true);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    public static void createTimeStopZone(ServerLevel sl, Vec3 center, float radius, int durationTicks,
                                          @Nullable UUID ownerUuid, @Nullable BlockPos anchorPos) {
        WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());
        data.addTimeStopZone(sl.getServer(), new WorldConceptSavedData.TimeStopZone(
                UUID.randomUUID().toString(),
                sl.dimension().location().toString(),
                center.x, center.y, center.z,
                radius, durationTicks, ownerUuid,
                anchorPos != null ? anchorPos.asLong() : null
        ));
        sl.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0, center.z, 32, radius * 0.35, 1.0, radius * 0.35, 0.04);
        sl.playSound(null, BlockPos.containing(center), SoundEvents.BEACON_DEACTIVATE, SoundSource.AMBIENT, 1.0f, 1.5f);
    }

    public static void applyPortalPairStep(ServerLevel sl, ServerPlayer player, BlockPos pos, ItemStack paper) {
        CompoundTag tag = paper.getOrCreateTag();
        String curDim = sl.dimension().location().toString();
        if (!tag.contains("abovethememe:portal_a_pos")) {
            if (!player.getAbilities().instabuild && paper.getCount() > 1) {
                ItemStack remainder = paper.copy();
                remainder.shrink(1);
                paper.setCount(1);
                if (!player.getInventory().add(remainder)) {
                    sl.addFreshEntity(new ItemEntity(sl, player.getX(), player.getY() + 0.5, player.getZ(), remainder));
                }
            }
            CompoundTag boundTag = paper.getOrCreateTag();
            boundTag.putString("abovethememe:portal_a_dim", curDim);
            boundTag.putLong("abovethememe:portal_a_pos", pos.asLong());
            sl.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 22, 0.35, 0.4, 0.35, 0.12);
            sl.playSound(null, pos, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.BLOCKS, 1.0f, 1.3f);
            player.displayClientMessage(Component.literal("✦ 已绑定任意门起点 A (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                            + ")！请再潜行右键另一块方块绑定终点 B！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return;
        }
        String dimA = tag.getString("abovethememe:portal_a_dim");
        BlockPos posA = BlockPos.of(tag.getLong("abovethememe:portal_a_pos"));
        if (dimA.equals(curDim) && posA.equals(pos)) {
            player.displayClientMessage(Component.literal("✦ 终点不能与起点是同一格方块！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        MinecraftServer server = sl.getServer();
        ResourceKey<Level> keyA = WorldConceptSavedData.resolveDimKey(dimA);
        ServerLevel levelA = keyA != null ? server.getLevel(keyA) : null;
        if (levelA == null) {
            tag.remove("abovethememe:portal_a_pos");
            tag.remove("abovethememe:portal_a_dim");
            player.displayClientMessage(Component.literal("✦ 原起点 A 维度已不存在，已重置起点，请重新绑定！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (levelA.isLoaded(posA) && levelA.getBlockState(posA).isAir()) {
            tag.remove("abovethememe:portal_a_pos");
            tag.remove("abovethememe:portal_a_dim");
            player.displayClientMessage(Component.literal("✦ 原起点 A 方块已不存在，已重置起点，请重新绑定！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        WorldConceptSavedData.get(server).addPortalPair(server, dimA, posA, curDim, pos);

        BlockMechanicManager.applyBlockGraft(levelA, posA, BlockMechanicManager.GRAFT_PORTAL_LINK, 1.5f, 8);
        BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_PORTAL_LINK, 1.5f, 8);
        sl.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 30, 0.4, 0.5, 0.4, 0.15);
        sl.playSound(null, pos, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 0.9f, 1.3f);
        player.displayClientMessage(Component.literal("✦ 双向「任意门空间折叠」已连通！踩踏或右键任意一端即可跨维穿梭！")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        tag.remove("abovethememe:portal_a_pos");
        tag.remove("abovethememe:portal_a_dim");
        if (!player.getAbilities().instabuild) {
            paper.shrink(1);
        }
    }

    private static boolean hasPortalHeadroom(ServerLevel level, BlockPos feet, float entityHeight) {
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) {
            return false;
        }
        return entityHeight <= 1.05f || level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    public static boolean tryPortalTeleport(ServerLevel sl, BlockPos portalBlockPos, Entity entity) {
        if (entity.level().isClientSide || !entity.isAlive()
                || entity instanceof net.minecraftforge.entity.PartEntity<?>
                || entity.isPassenger() || entity.isVehicle()) {
            return false;
        }
        long now = sl.getGameTime();
        if (now < entity.getPersistentData().getLong(TAG_PORTAL_CD)) {
            return false;
        }
        String curDim = sl.dimension().location().toString();
        WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());
        WorldConceptSavedData.PortalDestination dest = data.findPortalPartner(curDim, portalBlockPos);
        if (dest == null) {
            return false;
        }
        ResourceKey<Level> destKey = WorldConceptSavedData.resolveDimKey(dest.dim());
        ServerLevel destLevel = destKey != null ? sl.getServer().getLevel(destKey) : sl;
        if (destLevel == null) {
            return false;
        }
        if (destLevel != sl && !entity.canChangeDimensions()) {
            return false;
        }
        BlockPos targetBlock = dest.pos();
        if (!destLevel.isLoaded(targetBlock)) {
            destLevel.getChunkAt(targetBlock);
        }
        if (destLevel.getBlockState(targetBlock).isAir()) {
            WorldConceptSavedData.onBlockRemovedOrCleared(destLevel, targetBlock);
            return false;
        }
        float height = entity.getBbHeight();
        BlockPos landing = targetBlock.above();
        if (!hasPortalHeadroom(destLevel, landing, height)) {
            boolean found = false;
            for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos side = targetBlock.relative(dir);
                if (hasPortalHeadroom(destLevel, side, height)) {
                    landing = side;
                    found = true;
                    break;
                }
            }
            if (!found) {
                for (int up = 2; up <= 6; up++) {
                    if (hasPortalHeadroom(destLevel, targetBlock.above(up), height)) {
                        landing = targetBlock.above(up);
                        found = true;
                        break;
                    }
                }
            }
        }
        double srcX = entity.getX();
        double srcY = entity.getY();
        double srcZ = entity.getZ();
        double tx = landing.getX() + 0.5;
        double ty = landing.getY() + 0.1;
        double tz = landing.getZ() + 0.5;
        if (!moveThroughPortal(sl,entity,destLevel,tx,ty,tz)) return false;
        sl.sendParticles(ParticleTypes.PORTAL, srcX, srcY + 0.6, srcZ, 18, 0.3, 0.5, 0.3, 0.12);
        sl.playSound(null, portalBlockPos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.9f, 1.15f);
        destLevel.sendParticles(ParticleTypes.PORTAL, tx, ty + 0.6, tz, 18, 0.3, 0.5, 0.3, 0.12);
        destLevel.playSound(null, landing, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.9f, 1.25f);
        return true;
    }

    static boolean moveThroughPortal(ServerLevel sl, Entity entity, ServerLevel destLevel, double tx, double ty, double tz) {
        if (sl != destLevel && !entity.canChangeDimensions()) return false;
        if (entity instanceof ServerPlayer sp) {
            sp.getPersistentData().putLong(TAG_PORTAL_CD, destLevel.getGameTime() + 30L);
            ModNetwork.safeTeleport(sp, destLevel, tx, ty, tz, sp.getYRot(), sp.getXRot());
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0.0f;
            sp.hurtMarked = true;
        } else if (destLevel == sl) {
            entity.getPersistentData().putLong(TAG_PORTAL_CD, sl.getGameTime() + 30L);
            entity.teleportTo(tx, ty, tz);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.fallDistance = 0.0f;
        } else {
            final long destCooldownUntil = destLevel.getGameTime() + 30L;
            Entity moved = entity.changeDimension(destLevel, new ITeleporter() {
                @Override
                public PortalInfo getPortalInfo(Entity ent, ServerLevel destWorld, Function<ServerLevel, PortalInfo> defaultPortalInfo) {
                    return new PortalInfo(new Vec3(tx, ty, tz), Vec3.ZERO, ent.getYRot(), ent.getXRot());
                }

                @Override
                public Entity placeEntity(Entity oldEnt, ServerLevel currentWorld, ServerLevel newWorld, float yaw, Function<Boolean, Entity> repositionEntity) {
                    Entity placed = repositionEntity.apply(false);
                    if (placed != null) {
                        placed.teleportTo(tx, ty, tz);
                        placed.setDeltaMovement(Vec3.ZERO);
                        placed.fallDistance = 0.0f;
                        placed.getPersistentData().putLong(TAG_PORTAL_CD, destCooldownUntil);
                    }
                    return placed;
                }

                @Override
                public boolean isVanilla() {
                    return false;
                }

                @Override
                public boolean playTeleportSound(ServerPlayer player, ServerLevel sourceWorld, ServerLevel destWorld) {
                    return false;
                }
            });
            if (moved == null) {
                return false;
            }
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (isActionFrozen(sp)) {
            event.setCanceled(true);
            return;
        }
        ItemStack mainHeld = sp.getMainHandItem();
        ItemStack offHeld = sp.getOffhandItem();
        if (sp.isShiftKeyDown()
                || ConceptBladeAttachment.isConceptBlade(mainHeld)
                || ConceptBladeAttachment.isConceptBlade(offHeld)
                || mainHeld.getItem() instanceof JsonTraitPaperItem
                || offHeld.getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (BlockMechanicManager.hasGraftFlag(sl, pos, BlockMechanicManager.GRAFT_PORTAL_LINK)) {
            if (tryPortalTeleport(sl, pos, sp)) {
                event.setCanceled(true);
                return;
            }
        }
        // Nether-heat suppression allows placing Water Bucket in Nether inside the 32-block oasis zone
        if (mainHeld.is(Items.WATER_BUCKET) && sl.dimensionType().ultraWarm()
                && sp.mayBuild()
                && isClimateSuppressedAt(sl, event.getPos(), true)) {
            BlockPos placePos = sl.getBlockState(event.getPos()).canBeReplaced()
                    ? event.getPos()
                    : event.getPos().relative(event.getFace() != null ? event.getFace() : net.minecraft.core.Direction.UP);
            if (sl.isLoaded(placePos) && sl.mayInteract(sp, placePos) && sl.getBlockState(placePos).canBeReplaced()) {
                sl.setBlock(placePos, Blocks.WATER.defaultBlockState(), 3);
                if (!sp.isCreative()) {
                    sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
                }
                sl.playSound(null, placePos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0f, 1.0f);
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }
        // Nether climate bed explosion rule (block-mounted or mobile living carrier, suppressed by Nether-heat sever zone)
        if (sl.getBlockState(pos).getBlock() instanceof BedBlock
                && !BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)
                && !isClimateSuppressedAt(sl, pos, true)
                && (hasNearbyGraft(sl, pos, 6, BlockMechanicManager.GRAFT_CLIMATE_NETHER)
                || hasNearbyNetherClimateEntity(sl, pos, 6))) {
            BlockPos partnerPos = BlockMechanicManager.getBedPartnerPos(sl.getBlockState(pos), pos);
            BlockMechanicManager.clearBlockMask(sl, pos);
            sl.removeBlock(pos, false);
            if (partnerPos != null && sl.getBlockState(partnerPos).getBlock() instanceof BedBlock) {
                BlockMechanicManager.clearBlockMask(sl, partnerPos);
                sl.removeBlock(partnerPos, false);
            }
            sl.explode(null, sl.damageSources().badRespawnPointExplosion(Vec3.atCenterOf(pos)),
                    null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5.0f, true, Level.ExplosionInteraction.BLOCK);
            event.setCanceled(true);
        }
    }

    public static boolean isActionFrozen(ServerPlayer sp) {
        return isPlayerTimeFrozen(sp) || isInsideActiveTimeStop(sp.serverLevel(), sp);
    }

    private static boolean isPlayerTimeFrozen(ServerPlayer sp) {
        return SeveredCapabilityProvider.get(sp).map(c -> c.getTimeFreezeTicks() > 0).orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onTimeStopRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onTimeStopLivingAttack(LivingAttackEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTimeStopBlockBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTimeStopLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTimeStopEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTimeStopEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTimeStopRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTimeStopBlockPlace(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && isActionFrozen(sp)) {
            event.setCanceled(true);
        }
    }

    private static boolean hasNearbyNetherClimateEntity(ServerLevel sl, BlockPos center, int r) {
        AABB box = new AABB(center).inflate(r);
        for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box, Entity::isAlive)) {
            if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(le, EntityConceptRulesHandler.BIO_CLIMATE_NETHER)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNearbyGraft(ServerLevel sl, BlockPos center, int r, int flag) {
        if (!BlockMechanicManager.hasAnyGraftInLevel(sl, flag)) {
            return false;
        }
        for (var e : BlockMechanicManager.getServerGraftsView(sl).entrySet()) {
            if (e.getValue() != null && (e.getValue().graftMask() & flag) != 0) {
                BlockPos p = BlockPos.of(e.getKey());
                if (Math.abs(p.getX() - center.getX()) <= r
                        && Math.abs(p.getY() - center.getY()) <= r
                        && Math.abs(p.getZ() - center.getZ()) <= r) {
                    return true;
                }
            }
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDamageInTimeStop(LivingDamageEvent event) {
        if (DETONATING_TIME_STOP_BURST.get()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl) || victim.level().isClientSide) {
            return;
        }
        ISeveredCapability vCap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (vCap != null && sl.getGameTime() <= vCap.getBypassDamageCapUntilTick()) {
            return;
        }
        if (isInsideActiveTimeStop(sl, victim) || (vCap != null && vCap.getTimeFreezeTicks() > 0)) {
            if (vCap != null && event.getAmount() > 0.0f) {
                vCap.addDelayedBurstDamage(event.getAmount());
                SeveredCapabilityProvider.syncToPersistentData(victim, vCap);
                sl.sendParticles(ParticleTypes.ENCHANT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(),
                        8, 0.25, 0.3, 0.25, 0.05);
                sl.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.8f, 1.7f);
            }
            event.setCanceled(true);
        }
    }

    private static void hurtDirectConceptDamage(ServerLevel sl, ServerPlayer sp, LivingEntity target,
                                                net.minecraft.world.damagesource.DamageSource ds, float amount) {
        if (target == null || !target.isAlive() || target == sp || target.isAlliedTo(sp)
                || !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, target)) {
            return;
        }
        target.invulnerableTime = 0;
        ModMechanicSeverHandler.executeConceptBypassHit(
                target, ds, amount,
                () -> target.hurt(ds, amount), true);
    }

    public static void clearFrozenImpostorCut(LivingEntity entity) {
        CompoundTag data = entity.getPersistentData();
        data.remove(TAG_FROZEN_IMPOSTOR_CUT);
        data.remove(TAG_CUT_HP);
        data.remove(TAG_CUT_MAX);
    }

    static void rememberImpostorCut(LivingEntity target, ServerPlayer cutter) {
        CompoundTag data = target.getPersistentData();
        if (data.hasUUID(TAG_FROZEN_IMPOSTOR_CUT)) return;
        data.putUUID(TAG_FROZEN_IMPOSTOR_CUT, cutter.getUUID());
        data.putFloat(TAG_CUT_HP, target.getHealth());
        data.putFloat(TAG_CUT_MAX, target.getMaxHealth());
        target.setLastHurtByPlayer(cutter);
    }

    public static void detonateTimeStopBurst(ServerLevel sl, LivingEntity living, ISeveredCapability cap) {
        // A manual thaw or a shorter zone ending cannot release another clock's stored hit.
        if (cap.getTimeFreezeTicks() > 0 || isInsideActiveTimeStop(sl, living)) return;
        float burst = cap.getDelayedBurstDamage();
        cap.setDelayedBurstDamage(0.0f);
        CompoundTag data = living.getPersistentData();
        if (living instanceof com.abovethememe.entity.ImpostorEntity imp && data.hasUUID(TAG_FROZEN_IMPOSTOR_CUT)) {
            UUID cutter = data.getUUID(TAG_FROZEN_IMPOSTOR_CUT);
            // 0.8.2 only recorded the UUID. Do not treat accumulated damage as a health bar.
            float hp = data.getFloat(TAG_CUT_HP);
            float max = data.getFloat(TAG_CUT_MAX);
            clearFrozenImpostorCut(living);
            if (burst <= 0.0f || !imp.isAlive() || imp.isMelting()) return;
            ServerPlayer player = imp.getKillCredit() instanceof ServerPlayer sp && sp.getUUID().equals(cutter)
                    ? sp : sl.getServer().getPlayerList().getPlayer(cutter);
            if (player != null && (player.level() != sl || player.isRemoved())) player = null;
            ConceptKnifeDispatcher.executeImpostorCut(sl, imp, player,
                    Float.isFinite(hp) && hp > 0 ? hp : imp.getHealth(),
                    Float.isFinite(max) && max > 0 ? max : imp.getMaxHealth());
            return;
        }
        if (burst <= 0.0f || !living.isAlive()) {
            return;
        }
        if (living instanceof ServerPlayer sp && sp.isSpectator()) {
            return;
        }
        if (!(living instanceof ServerPlayer) && living.isInvulnerable()
                && !cap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP)) {
            return;
        }
        DETONATING_TIME_STOP_BURST.set(true);
        try {
            float hpBefore = living.getHealth();
            living.invulnerableTime = 0;
            var ds = sl.damageSources().magic();
            if (living instanceof ServerPlayer sp && (sp.isCreative() || sp.getAbilities().invulnerable)) {
                ModMechanicSeverHandler.executeConceptBypassHit(
                        sp, ds, burst,
                        () -> sp.hurt(ds, burst), true);
            } else {
                living.hurt(ds, burst);
                float dealt = hpBefore - living.getHealth();
                if (living.isAlive() && dealt < burst * 0.5f) {
                    living.invulnerableTime = 0;
                    var genDs = sl.damageSources().generic();
                    ModMechanicSeverHandler.executeConceptBypassHit(
                            living, genDs, burst,
                            () -> living.hurt(genDs, burst), true);
                    float totalDealt = hpBefore - living.getHealth();
                    if (living.isAlive() && totalDealt < burst * 0.5f) {
                        float remain = hpBefore - burst;
                        if (remain <= 0.0f) {
                            living.getPersistentData().putBoolean("abovethememe:sever_killed", true);
                            living.setHealth(0.0f);
                            living.die(genDs);
                        } else {
                            living.setHealth(remain);
                        }
                    }
                }
            }
            sl.sendParticles(ParticleTypes.SONIC_BOOM, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
                    1, 0.0, 0.0, 0.0, 0.0);
            sl.sendParticles(ParticleTypes.CRIT, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
                    14, 0.35, 0.45, 0.35, 0.08);
        } finally {
            DETONATING_TIME_STOP_BURST.set(false);
        }
    }

    public static boolean isInsideActiveTimeStop(ServerLevel sl, Entity target) {
        if (!WorldConceptSavedData.hasActiveTimeStopZones()) {
            return false;
        }
        WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());
        ResourceKey<Level> targetDim = sl.dimension();
        for (WorldConceptSavedData.TimeStopZone z : data.getTimeStopZones()) {
            if (z.remainingTicks <= 0 || z.cachedDimKey() != targetDim) {
                continue;
            }
            if (z.ownerUuid != null && z.ownerUuid.equals(target.getUUID())) {
                continue;
            }
            double dx = target.getX() - z.x;
            double dy = target.getY() - z.y;
            double dz = target.getZ() - z.z;
            if (dx * dx + dy * dy + dz * dz <= (double) z.radius * z.radius) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        WorldConceptSavedData data = WorldConceptSavedData.get(server);
        boolean dirtySync = false;

        // 1. Tick Time-Stop Zones (#7) - defer entity release/burst until after iteration to prevent CME
        List<Runnable> deferredZoneReleases = null;
        if (!data.getTimeStopZones().isEmpty()) {
            Iterator<WorldConceptSavedData.TimeStopZone> zIt = data.getTimeStopZones().iterator();
            while (zIt.hasNext()) {
                WorldConceptSavedData.TimeStopZone z = zIt.next();
                ResourceKey<Level> key = z.cachedDimKey();
                ServerLevel sl = key != null ? server.getLevel(key) : null;
                if (sl == null) {
                    zIt.remove();
                    dirtySync = true;
                    continue;
                }
                z.remainingTicks--;
                BlockPos centerPos = BlockPos.containing(z.x, z.y, z.z);
                if (!sl.isLoaded(centerPos)) {
                    if (z.remainingTicks <= 0) {
                        zIt.remove();
                        dirtySync = true;
                    }
                    continue;
                }
                boolean anchorBroken = false;
                if (z.anchorBlockPos != null) {
                    BlockPos aPos = BlockPos.of(z.anchorBlockPos);
                    if (sl.isLoaded(aPos) && sl.getBlockState(aPos).isAir()) {
                        anchorBroken = true;
                    }
                }
                AABB box = new AABB(z.x - z.radius, z.y - z.radius, z.z - z.radius,
                        z.x + z.radius, z.y + z.radius, z.z + z.radius);
                List<Entity> inside = sl.getEntities((Entity) null, box, e ->
                        e.isAlive() && (z.ownerUuid == null || !z.ownerUuid.equals(e.getUUID()))
                                && e.position().distanceToSqr(z.x, z.y, z.z) <= (double) z.radius * z.radius);

                if (z.remainingTicks > 0 && !anchorBroken) {
                    for (Entity ent : inside) {
                        suspendEntityInTimeStop(ent);
                    }
                    if (z.remainingTicks % 20 == 0) {
                        data.setDirty();
                    }
                    if (sl.getGameTime() % 10L == 0L) {
                        sl.sendParticles(ParticleTypes.END_ROD, z.x, z.y + 0.5, z.z, 6, z.radius * 0.4, 0.8, z.radius * 0.4, 0.01);
                    }
                } else {
                    zIt.remove();
                    if (deferredZoneReleases == null) {
                        deferredZoneReleases = new ArrayList<>();
                    }
                    final ServerLevel releaseLevel = sl;
                    deferredZoneReleases.add(() -> releaseTimeStopEntities(releaseLevel, inside));
                    dirtySync = true;
                }
            }
            if (deferredZoneReleases != null) {
                for (Runnable r : deferredZoneReleases) {
                    r.run();
                }
            }
            data.refreshActiveTimeStopCount();
        }

        // Scrub stale TAG_TS_SUSPENDED from players no longer inside any active Time-Stop zone
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            CompoundTag pd = sp.getPersistentData();
            if (pd.getBoolean(TAG_TS_SUSPENDED) && !isInsideActiveTimeStop(sp.serverLevel(), sp)) {
                clearTimeStopPlayerTags(pd);
            }
        }

        // 2. Tick Block Storm Clouds (#6) - defer tickStormCloudAt outside iterator loop so lightning/explosions clearing clouds cannot CME
        long gameTime = server.overworld() != null ? server.overworld().getGameTime() : 0L;
        if (gameTime % 5L == 0L && !data.getBlockStormClouds().isEmpty()) {
            int stepCounter = (int) (gameTime / 5L);
            List<Runnable> deferredStormTicks = null;
            Iterator<WorldConceptSavedData.BlockStormCloud> cIt = data.getBlockStormClouds().iterator();
            while (cIt.hasNext()) {
                WorldConceptSavedData.BlockStormCloud cloud = cIt.next();
                ResourceKey<Level> key = WorldConceptSavedData.resolveDimKey(cloud.dim());
                ServerLevel sl = key != null ? server.getLevel(key) : null;
                if (sl == null) {
                    cIt.remove();
                    dirtySync = true;
                    continue;
                }
                BlockPos pos = BlockPos.of(cloud.pos());
                if (!sl.isLoaded(pos)) {
                    continue;
                }
                if (sl.getBlockState(pos).isAir()) {
                    cIt.remove();
                    dirtySync = true;
                    continue;
                }
                if (deferredStormTicks == null) {
                    deferredStormTicks = new ArrayList<>();
                }
                final ServerLevel cloudLevel = sl;
                final BlockPos cloudPos = pos.immutable();
                final boolean cloudThunder = cloud.thunder();
                deferredStormTicks.add(() -> tickStormCloudAt(
                        cloudLevel, cloudPos.getX() + 0.5, cloudPos.getY() + 2.8, cloudPos.getZ() + 0.5,
                        cloudThunder, null, stepCounter));
            }
            if (deferredStormTicks != null) {
                for (Runnable r : deferredStormTicks) {
                    r.run();
                }
            }
        }

        if (dirtySync) {
            data.setDirty();
            WorldConceptSavedData.syncToAll(server);
        }

        // 3. Dimension-wide Moon Gravity when KEY_WORLD_GRAVITY has been severed
        if (WorldConceptSavedData.hasAnyLowGravityDim()) {
            for (ServerLevel sl : server.getAllLevels()) {
                String dimStr = sl.dimension().location().toString();
                if (!data.isLowGravityDim(dimStr)) {
                    continue;
                }
                for (Entity ent : sl.getAllEntities()) {
                    if (!(ent instanceof LivingEntity le) || !le.isAlive()
                            || le.isPassenger() || le.isInWater() || le.isInLava() || le.isNoGravity()) {
                        continue;
                    }
                    if (le instanceof ServerPlayer sp && (sp.isSpectator() || sp.getAbilities().flying || sp.isShiftKeyDown())) {
                        continue;
                    }
                    Vec3 v = le.getDeltaMovement();
                    if (!le.onGround()) {
                        if (v.y < -0.04) {
                            le.setDeltaMovement(v.x, Math.max(-0.22, v.y + 0.045), v.z);
                            le.fallDistance *= 0.45f;
                            le.hurtMarked = true;
                        } else if (le instanceof ServerPlayer && v.y > 0.12) {
                            le.setDeltaMovement(v.x, Math.min(0.65, v.y + 0.025), v.z);
                            le.hurtMarked = true;
                        }
                    }
                }
            }
        }

        // 4. Tick 32-block local Climate-Suppression zones (from severing Nether Heat / Arctic Cold)
        if (gameTime % 20L == 0L && !CLIMATE_SUPPRESSION_ZONES.isEmpty()) {
            boolean expired = false;
            for (ClimateSuppressionZone z : CLIMATE_SUPPRESSION_ZONES) {
                if (gameTime > z.expireTick()) {
                    expired = true;
                    continue;
                }
                ServerLevel sl = server.getLevel(z.dim());
                if (sl == null || !sl.isLoaded(z.center())) {
                    continue;
                }
                if (!z.netherSuppressed()) {
                    AABB zoneBox = new AABB(z.center()).inflate(32.0);
                    for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, zoneBox, Entity::isAlive)) {
                        if (le.getTicksFrozen() > 0 && le.distanceToSqr(z.center().getX() + 0.5, z.center().getY() + 0.5, z.center().getZ() + 0.5) <= CLIMATE_SUPPRESS_RADIUS_SQR) {
                            le.setTicksFrozen(0);
                        }
                    }
                    for (int s = 0; s < 3; s++) {
                        int ox = sl.random.nextInt(17) - 8;
                        int oz = sl.random.nextInt(17) - 8;
                        int oy = sl.random.nextInt(5) - 2;
                        BlockPos bp = z.center().offset(ox, oy, oz);
                        if (sl.isLoaded(bp)) {
                            BlockState bs = sl.getBlockState(bp);
                            if (bs.is(Blocks.SNOW) || bs.is(Blocks.FROSTED_ICE)) {
                                sl.setBlock(bp, bs.is(Blocks.FROSTED_ICE) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }
                } else {
                    for (int s = 0; s < 3; s++) {
                        int ox = sl.random.nextInt(17) - 8;
                        int oz = sl.random.nextInt(17) - 8;
                        int oy = sl.random.nextInt(5) - 2;
                        BlockPos bp = z.center().offset(ox, oy, oz);
                        if (sl.isLoaded(bp)) {
                            BlockState bs = sl.getBlockState(bp);
                            if (bs.getBlock() instanceof FarmBlock && bs.hasProperty(FarmBlock.MOISTURE) && bs.getValue(FarmBlock.MOISTURE) < 7) {
                                sl.setBlock(bp, bs.setValue(FarmBlock.MOISTURE, 7), 2);
                            }
                        }
                    }
                }
            }
            if (expired) {
                CLIMATE_SUPPRESSION_ZONES.removeIf(z -> gameTime > z.expireTick());
            }
        }
    }

    public static void clearTimeStopPlayerTags(CompoundTag pd) {
        pd.remove(TAG_TS_SUSPENDED);
        pd.remove(TAG_TS_PX);
        pd.remove(TAG_TS_PY);
        pd.remove(TAG_TS_PZ);
        pd.remove(TAG_TS_DIM);
    }

    // Direct freezes and world zones share the first snapshot, but have independent lifetimes.
    public static void freezeProjectile(net.minecraft.world.entity.projectile.Projectile projectile, int ticks) {
        if (ticks <= 0) return;
        CompoundTag data = projectile.getPersistentData();
        data.putLong(TAG_PROJECTILE_THAW,
                Math.max(data.getLong(TAG_PROJECTILE_THAW), projectile.level().getGameTime() + ticks));
        suspendEntityInTimeStop(projectile);
    }

    public static boolean isProjectileFrozen(Entity entity) {
        return entity instanceof net.minecraft.world.entity.projectile.Projectile
                && entity.getPersistentData().getLong(TAG_PROJECTILE_THAW) > entity.level().getGameTime();
    }

    public static void suspendEntityInTimeStop(Entity ent) {
        if (ent instanceof LivingEntity living) {
            if (living instanceof ServerPlayer sp) {
                CompoundTag pd = sp.getPersistentData();
                String curDim = sp.serverLevel().dimension().location().toString();
                if (!pd.getBoolean(TAG_TS_SUSPENDED)
                        || (pd.contains(TAG_TS_DIM) && !curDim.equals(pd.getString(TAG_TS_DIM)))) {
                    pd.putBoolean(TAG_TS_SUSPENDED, true);
                    pd.putDouble(TAG_TS_PX, sp.getX());
                    pd.putDouble(TAG_TS_PY, sp.getY());
                    pd.putDouble(TAG_TS_PZ, sp.getZ());
                    pd.putString(TAG_TS_DIM, curDim);
                } else if (!sp.isPassenger()) {
                    double px = pd.getDouble(TAG_TS_PX);
                    double py = pd.getDouble(TAG_TS_PY);
                    double pz = pd.getDouble(TAG_TS_PZ);
                    if (sp.distanceToSqr(px, py, pz) > 0.04) {
                        if (sp.connection != null && !(sp instanceof net.minecraftforge.common.util.FakePlayer)) {
                            sp.connection.teleport(px, py, pz, sp.getYRot(), sp.getXRot());
                        } else {
                            sp.moveTo(px, py, pz, sp.getYRot(), sp.getXRot());
                        }
                    }
                }
            }
            living.setDeltaMovement(Vec3.ZERO);
            living.fallDistance = 0.0f;
            living.hurtMarked = true;
            if (living instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            SeveredCapabilityProvider.get(living).ifPresent(cap -> cap.setZoneFreezeTicks(4));
            return;
        }
        CompoundTag pd = ent.getPersistentData();
        if (!pd.getBoolean(TAG_TS_SUSPENDED)) {
            Vec3 v = ent.getDeltaMovement();
            pd.putBoolean(TAG_TS_SUSPENDED, true);
            pd.putBoolean(TAG_TS_ORIG_NOGRAV, ent.isNoGravity());
            pd.putDouble(TAG_TS_VX, v.x);
            pd.putDouble(TAG_TS_VY, v.y);
            pd.putDouble(TAG_TS_VZ, v.z);
        }
        ent.setDeltaMovement(Vec3.ZERO);
        ent.setNoGravity(true);
        ent.hurtMarked = true;
        if (ent instanceof FallingBlockEntity fb) {
            fb.time = Math.min(fb.time, 2);
        }
    }

    public static void thawNonLivingIfSuspended(Entity ent) {
        if (ent instanceof LivingEntity) {
            return;
        }
        CompoundTag pd = ent.getPersistentData();
        if (!pd.getBoolean(TAG_TS_SUSPENDED) || isProjectileFrozen(ent)
                || (ent.level() instanceof ServerLevel sl && isInsideActiveTimeStop(sl, ent))) {
            return;
        }
        pd.remove(TAG_PROJECTILE_THAW);
        boolean origNoGrav = pd.getBoolean(TAG_TS_ORIG_NOGRAV);
        double vx = pd.getDouble(TAG_TS_VX);
        double vy = pd.getDouble(TAG_TS_VY);
        double vz = pd.getDouble(TAG_TS_VZ);
        pd.remove(TAG_TS_SUSPENDED);
        pd.remove(TAG_TS_ORIG_NOGRAV);
        pd.remove(TAG_TS_VX);
        pd.remove(TAG_TS_VY);
        pd.remove(TAG_TS_VZ);
        ent.setNoGravity(origNoGrav);
        ent.setDeltaMovement(vx, vy, vz);
        ent.hurtMarked = true;
    }

    public static void releaseTimeStopEntities(ServerLevel sl, List<Entity> inside) {
        for (Entity ent : inside) {
            if (isInsideActiveTimeStop(sl, ent)) {
                continue;
            }
            if (ent instanceof LivingEntity living) {
                CompoundTag pd = living.getPersistentData();
                if (pd.getBoolean(TAG_TS_SUSPENDED)) {
                    clearTimeStopPlayerTags(pd);
                }
                SeveredCapabilityProvider.get(living).ifPresent(cap -> {
                    cap.setZoneFreezeTicks(0);
                    detonateTimeStopBurst(sl, living, cap);
                    ConceptKnifeDispatcher.syncAndPersist(living, cap);
                });
            } else {
                thawNonLivingIfSuspended(ent);
            }
        }
    }

    public static void tickStormCloudAt(ServerLevel sl, double cx, double cy, double cz, boolean thunder, @Nullable LivingEntity hostToSpare) {
        tickStormCloudAt(sl, cx, cy, cz, thunder, hostToSpare, (int) (sl.getGameTime() / 5L));
    }

    public static void tickStormCloudAt(ServerLevel sl, double cx, double cy, double cz, boolean thunder,
                                        @Nullable LivingEntity hostToSpare, int stepCounter) {
        sl.sendParticles(ParticleTypes.FALLING_WATER, cx, cy - 0.3, cz, 4, 0.9, 0.2, 0.9, 0.02);
        if (stepCounter % 2 == 0) {
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cx, cy + 0.3, cz, 2, 0.65, 0.1, 0.65, 0.005);
        }
        AABB rainBox = new AABB(cx - 2.2, cy - 6.0, cz - 2.2, cx + 2.2, cy + 0.5, cz + 2.2);
        for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, rainBox, Entity::isAlive)) {
            if (le.isOnFire()) {
                le.clearFire();
            }
            if (le.isSensitiveToWater() && stepCounter % 3 == 0 && le != hostToSpare) {
                le.hurt(sl.damageSources().drown(), 1.0f);
            }
        }
        BlockPos base = BlockPos.containing(cx, cy - 2.8, cz);
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-1, -1, -1), base.offset(1, 0, 1))) {
            if (!sl.isLoaded(p)) {
                continue;
            }
            BlockState bs = sl.getBlockState(p);
            if (bs.getBlock() instanceof FarmBlock && bs.hasProperty(FarmBlock.MOISTURE) && bs.getValue(FarmBlock.MOISTURE) < 7) {
                sl.setBlock(p, bs.setValue(FarmBlock.MOISTURE, 7), 2);
            } else if (bs.is(Blocks.CAULDRON) && sl.random.nextInt(12) == 0) {
                sl.setBlock(p, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 1), 3);
            } else if (bs.is(Blocks.WATER_CAULDRON) && bs.hasProperty(LayeredCauldronBlock.LEVEL)
                    && bs.getValue(LayeredCauldronBlock.LEVEL) < 3 && sl.random.nextInt(12) == 0) {
                sl.setBlock(p, bs.setValue(LayeredCauldronBlock.LEVEL, bs.getValue(LayeredCauldronBlock.LEVEL) + 1), 3);
            }
        }
        if (thunder && stepCounter % 20 == 0) {
            ServerPlayer spHost = hostToSpare instanceof ServerPlayer sp ? sp : null;
            List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, rainBox.inflate(4.0),
                    e -> e.isAlive() && e != hostToSpare
                            && (hostToSpare == null || (!e.isAlliedTo(hostToSpare) && e.distanceToSqr(hostToSpare) >= 16.0))
                            && (!(e instanceof Player tp) || ConceptKnifeDispatcher.canPlayerConceptAttack(spHost, tp)));
            BlockPos strikePos = null;
            if (!victims.isEmpty()) {
                LivingEntity victim = victims.get(sl.random.nextInt(victims.size()));
                strikePos = victim.blockPosition();
            } else if (hostToSpare != null) {
                double ang = sl.random.nextDouble() * Math.PI * 2.0;
                double dist = 4.5 + sl.random.nextDouble() * 2.5;
                int sx = net.minecraft.util.Mth.floor(hostToSpare.getX() + Math.cos(ang) * dist);
                int sz = net.minecraft.util.Mth.floor(hostToSpare.getZ() + Math.sin(ang) * dist);
                int sy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, sx, sz);
                strikePos = new BlockPos(sx, sy, sz);
            }
            if (strikePos != null) {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                if (bolt != null) {
                    bolt.moveTo(strikePos.getX() + 0.5, strikePos.getY(), strikePos.getZ() + 0.5);
                    if (spHost != null) {
                        bolt.setCause(spHost);
                    }
                    sl.addFreshEntity(bolt);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel sl)) {
            return;
        }
        long gameTime = sl.getGameTime();
        if ((gameTime & 1L) != 0L) {
            return;
        }
        int relevantFlags = BlockMechanicManager.GRAFT_PORTAL_LINK
                | BlockMechanicManager.GRAFT_CLIMATE_NETHER
                | BlockMechanicManager.GRAFT_CLIMATE_COLD;
        if (!BlockMechanicManager.hasAnyGraftInLevel(sl, relevantFlags)) {
            return;
        }
        boolean checkPortals = BlockMechanicManager.hasAnyGraftInLevel(sl, BlockMechanicManager.GRAFT_PORTAL_LINK);
        boolean checkClimate = (gameTime % 10L == 0L)
                && BlockMechanicManager.hasAnyGraftInLevel(sl, BlockMechanicManager.GRAFT_CLIMATE_NETHER | BlockMechanicManager.GRAFT_CLIMATE_COLD);
        if (!checkPortals && !checkClimate) {
            return;
        }
        var grafts = BlockMechanicManager.getServerGraftsView(sl);
        if (grafts.isEmpty()) {
            return;
        }
        for (var e : grafts.entrySet()) {
            BlockMechanicManager.GraftEntry ge = e.getValue();
            if (ge == null) {
                continue;
            }
            int gm = ge.graftMask();
            if ((gm & relevantFlags) == 0) {
                continue;
            }
            long packed = e.getKey();
            BlockPos pos = BlockPos.of(packed);
            if (!sl.isLoaded(pos)) {
                continue;
            }
            if (checkPortals && (gm & BlockMechanicManager.GRAFT_PORTAL_LINK) != 0) {
                AABB trig = new AABB(pos.getX() - 0.15, pos.getY() + 0.85, pos.getZ() - 0.15,
                        pos.getX() + 1.15, pos.getY() + 1.45, pos.getZ() + 1.15);
                for (Entity ent : sl.getEntities((Entity) null, trig, Entity::isAlive)) {
                    tryPortalTeleport(sl, pos, ent);
                }
            }
            if (checkClimate && (gm & (BlockMechanicManager.GRAFT_CLIMATE_NETHER | BlockMechanicManager.GRAFT_CLIMATE_COLD)) != 0) {
                ConcurrentHashMap<Long, Long> dimNextTick = CLIMATE_NEXT_TICK.get(sl.dimension());
                Long nextTick = dimNextTick != null ? dimNextTick.get(packed) : null;
                if (nextTick != null && gameTime < nextTick) {
                    continue;
                }
                int ops = 0;
                if ((gm & BlockMechanicManager.GRAFT_CLIMATE_NETHER) != 0) {
                    ops += tickClimateEffectWithCount(sl, pos, 5, true, false);
                }
                if ((gm & BlockMechanicManager.GRAFT_CLIMATE_COLD) != 0) {
                    ops += tickClimateEffectWithCount(sl, pos, 5, false, false);
                }
                if (ops == 0) {
                    CLIMATE_NEXT_TICK.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>())
                            .put(packed, gameTime + 40L);
                } else if (dimNextTick != null) {
                    dimNextTick.remove(packed);
                }
            }
        }
    }

    public static void tickClimateEffectAt(ServerLevel sl, BlockPos center, int radius, boolean isNetherHeat) {
        tickClimateEffectWithCount(sl, center, radius, isNetherHeat, false);
    }

    public static void tickClimateEffectAt(ServerLevel sl, BlockPos center, int radius, boolean isNetherHeat, boolean isMobileEntity) {
        tickClimateEffectWithCount(sl, center, radius, isNetherHeat, isMobileEntity);
    }

    private static int tickClimateEffectWithCount(ServerLevel sl, BlockPos center, int radius, boolean isNetherHeat, boolean isMobileEntity) {
        if (isClimateSuppressedAt(sl, center, isNetherHeat)) {
            return 0;
        }
        BlockPos min = center.offset(-radius, -2, -radius);
        BlockPos max = center.offset(radius, 3, radius);
        if (isNetherHeat) {
            int ops = 0;
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                if (!sl.isLoaded(p)) {
                    continue;
                }
                if (!isMobileEntity && p.equals(center)) {
                    continue;
                }
                if (BlockMechanicManager.hasGraftFlag(sl, p, BlockMechanicManager.GRAFT_PORTAL_LINK)) {
                    continue;
                }
                BlockState st = sl.getBlockState(p);
                boolean waterlogged = st.hasProperty(BlockStateProperties.WATERLOGGED) && st.getValue(BlockStateProperties.WATERLOGGED);
                if (waterlogged) {
                    sl.setBlock(p, st.setValue(BlockStateProperties.WATERLOGGED, false), 3);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.02);
                    sl.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.45f, 1.5f);
                    if (++ops >= 6) {
                        break;
                    }
                } else if (st.getBlock() instanceof LiquidBlock && st.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
                    if (BlockMechanicManager.hasAnyMaskOrGraft(sl, p)) {
                        BlockMechanicManager.clearBlockMask(sl, p);
                    }
                    sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.02);
                    sl.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.45f, 1.5f);
                    if (++ops >= 6) {
                        break;
                    }
                } else if (st.is(Blocks.ICE) || st.is(Blocks.FROSTED_ICE)) {
                    if (BlockMechanicManager.hasAnyMaskOrGraft(sl, p)) {
                        BlockMechanicManager.clearBlockMask(sl, p);
                    }
                    sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    sl.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0.02);
                    if (++ops >= 6) {
                        break;
                    }
                }
            }
            return ops;
        } else {
            int ops = 0;
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                if (!sl.isLoaded(p)) {
                    continue;
                }
                if (!isMobileEntity && p.equals(center)) {
                    continue;
                }
                BlockState st = sl.getBlockState(p);
                if (st.is(Blocks.WATER) && st.getFluidState().isSource()) {
                    if (BlockMechanicManager.hasAnyMaskOrGraft(sl, p)) {
                        BlockMechanicManager.clearBlockMask(sl, p);
                    }
                    sl.setBlock(p, Blocks.ICE.defaultBlockState(), 3);
                    if (++ops >= 6) {
                        break;
                    }
                }
            }
            if (sl.random.nextInt(3) == 0) {
                int ox = sl.random.nextInt(radius * 2 + 1) - radius;
                int oz = sl.random.nextInt(radius * 2 + 1) - radius;
                BlockPos top = center.offset(ox, isMobileEntity ? 0 : 1, oz);
                if (sl.isLoaded(top) && sl.getBlockState(top).isAir()
                        && sl.isLoaded(top.below()) && Blocks.SNOW.defaultBlockState().canSurvive(sl, top)) {
                    sl.setBlock(top, Blocks.SNOW.defaultBlockState(), 3);
                    ops++;
                }
            }
            sl.sendParticles(ParticleTypes.SNOWFLAKE, center.getX() + 0.5, center.getY() + 2.2, center.getZ() + 0.5,
                    6, radius * 0.45, 0.6, radius * 0.45, 0.01);
            return ops;
        }
    }
}

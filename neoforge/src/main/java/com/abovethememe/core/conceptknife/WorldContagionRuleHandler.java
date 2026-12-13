package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Handles World-level Infection, Parasitism, Contagion & Virus Laws inside the World Dissection Screen:
 * - Universal Global Virus / Contagion Law (blocks viral/parasite/mycelium/corrosive effects & conversions world-wide)
 * - World Parasitism & Host-Hijack Law (blocks burrowing, egg incubation, host-death burst, assimilation, & infested stone silverfish)
 * - Vanilla Zombie Plague Conversion Law (blocks Villager/Piglin/Hoglin zombification)
 * - Mod Meme World Contagion Law (pauses Kindness / Madubiao / Bitter Potato global outbreaks)
 * - Dynamic per-mod infection engine laws for Sculk Horde, Spore, Phayriosis Reborn, SRPsystem, MutationCraft, and Wither Storm.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class WorldContagionRuleHandler {

    public static final String KEY_WORLD_VIRUS = "rule:world_virus";
    public static final String KEY_WORLD_PARASITISM = "rule:world_parasitism";
    public static final String KEY_ZOMBIE_INFECTION = "rule:zombie_infection";
    public static final String KEY_MEME_CONTAGION = "rule:meme_contagion";
    public static final String KEY_INF_SCULKHORDE = "rule:inf_sculkhorde";
    public static final String KEY_INF_SPORE = "rule:inf_spore";
    public static final String KEY_INF_PHAYRIOSIS = "rule:inf_phayriosis";
    public static final String KEY_INF_SRPSYSTEM = "rule:inf_srpsystem";
    public static final String KEY_INF_MUTATIONCRAFT = "rule:inf_mutationcraft";
    public static final String KEY_INF_WITHERSTORM = "rule:inf_witherstorm";

    public static final String TAG_CONCEPT_PARASITE_OWNER = "abovethememe_concept_parasite_owner";
    public static final String TAG_CONCEPT_PARASITE_EXPIRE = "abovethememe_concept_parasite_expire";

    private record BurstSuppressionBubble(ResourceKey<Level> dim, Vec3 pos, @Nullable String namespaceFilter,
                                          boolean parasitismOnly, long expireTick) {}

    private static final ThreadLocal<Boolean> CASTING_CAPTURED_PLAGUE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> SPAWNING_CONCEPT_PARASITE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final List<BurstSuppressionBubble> BURST_SUPPRESSIONS = new CopyOnWriteArrayList<>();
    private static final Map<UUID, WeakReference<ServerPlayer>> SEED_OWNERS = new ConcurrentHashMap<>();
    private static volatile String PRIOR_SCULK_HORDE_STATE = "ACTIVE";

    private WorldContagionRuleHandler() {
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BURST_SUPPRESSIONS.clear();
        SEED_OWNERS.clear();
        PRIOR_SCULK_HORDE_STATE = "ACTIVE";
    }

    public static boolean isContagionRuleKey(@Nullable String keyId) {
        if (keyId == null || keyId.isEmpty()) {
            return false;
        }
        return switch (keyId) {
            case KEY_WORLD_VIRUS, KEY_WORLD_PARASITISM, KEY_ZOMBIE_INFECTION, KEY_MEME_CONTAGION,
                    KEY_INF_SCULKHORDE, KEY_INF_SPORE, KEY_INF_PHAYRIOSIS,
                    KEY_INF_SRPSYSTEM, KEY_INF_MUTATIONCRAFT, KEY_INF_WITHERSTORM -> true;
            default -> false;
        };
    }

    public static void appendContagionWorldEntries(ServerLevel sl, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());

        boolean virusOff = data.isContagionLawSevered(KEY_WORLD_VIRUS);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WORLD_VIRUS,
                !virusOff ? "[病毒总则] 全局病毒与瘟疫传染 (Global Contagion)" : "[病毒总则] 全局病毒瘟疫（已切灭·免疫毒素凋零/百毒不侵）",
                !virusOff ? "切下后全服免疫中毒/凋零/菌丝/雕灵病/腐蚀与寄生感染，并清除已加载生物感染状态！"
                        : "全服病毒法则已切断；潜行仰望天空右键法则纸恢复，直接右键可精准放出受控病毒云！",
                virusOff));

        boolean parasitismOff = data.isContagionLawSevered(KEY_WORLD_PARASITISM);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_WORLD_PARASITISM,
                !parasitismOff ? "[寄生总则] 生物寄生与破体夺舍 (Parasitism & Host Hijack)" : "[寄生总则] 生物寄生与破体（已斩断·宿主永不被寄生破体）",
                !parasitismOff ? "切下后全服禁止钻体寄生/产卵潜伏/宿主死后破体爆虫/活体夺舍转化与蠹虫破石；右键向敌怪种下概念寄生种！"
                        : "全服寄生繁衍法则已封印；潜行仰望天空右键法则纸恢复，直接右键可向目标植入概念寄生种！",
                parasitismOff));

        boolean zombieOff = data.isContagionLawSevered(KEY_ZOMBIE_INFECTION);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_ZOMBIE_INFECTION,
                !zombieOff ? "[尸变法则] 原版尸化感染转化 (Zombie Plague)" : "[尸变法则] 尸化转化（已切断·村民猪灵永不尸变）",
                !zombieOff ? "切下后僵尸无法咬变村民、猪灵不会猪人化、疣猪兽不会尸变成僵尸疣猪兽！"
                        : "原版尸化转化已封印；使用法则纸直接右键净化亡灵或潜行看天恢复",
                zombieOff));

        boolean memeOff = data.isContagionLawSevered(KEY_MEME_CONTAGION);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_MEME_CONTAGION,
                !memeOff ? "[模因蔓延] 本模因世界感染传播 (MEME-001/003/004)" : "[模因蔓延] 模因全球传播（已收容暂停）",
                !memeOff ? "切下即令善良剑、马騳骉与苦涩洋芋停止在世界自然诞生与感染扩散！直接右键可净化自身初期模因！"
                        : "本模因世界传染已全域暂停；潜行仰望天空使用法则纸可放回世界",
                memeOff));

        if (ModList.get().isLoaded("sculkhorde")) {
            boolean off = data.isContagionLawSevered(KEY_INF_SCULKHORDE);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INF_SCULKHORDE,
                    !off ? "[感染模组] 幽匿虫巢全球蔓延 (Sculk Horde)" : "[感染模组] 幽匿虫巢（已宣告击败·阻止刷怪扩散）",
                    !off ? "直切幽匿虫巢全局状态为 DEFEATED，屏蔽虫巢侵蚀效果并拦截自然入侵生成！"
                            : "幽匿虫巢全局感染已封停；潜行仰望天空使用法则纸可重燃虫巢攻势",
                    off));
        }
        if (ModList.get().isLoaded("spore")) {
            boolean off = data.isContagionLawSevered(KEY_INF_SPORE);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INF_SPORE,
                    !off ? "[感染模组] 孢子真菌生态侵染 (Fungal Spore)" : "[感染模组] 孢子真菌侵染（已斩断菌丝与刷新）",
                    !off ? "全服拦截菌丝/孢子腐蚀状态、阻止真菌转化与自然侵染怪刷出，瞬间净化在场孢子毒！"
                            : "孢子真菌侵染已封锁；潜行仰望天空使用法则纸可恢复真菌生态",
                    off));
        }
        if (ModList.get().isLoaded("phayriosisreborn")) {
            boolean off = data.isContagionLawSevered(KEY_INF_PHAYRIOSIS);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INF_PHAYRIOSIS,
                    !off ? "[感染模组] 寄生噬变阶段演化 (Phayriosis Reborn)" : "[感染模组] 寄生演化与蔓块（已冻结停摆）",
                    !off ? "强制锁定 Phayriosis 全局阶段冻结、关闭方块蔓生与玩家/生物转化并拦截寄生体生成！"
                            : "寄生噬变演化已全服冻结；潜行仰望天空使用法则纸可解冻阶段演化",
                    off));
        }
        if (ModList.get().isLoaded("srpsystem")) {
            boolean off = data.isContagionLawSevered(KEY_INF_SRPSYSTEM);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INF_SRPSYSTEM,
                    !off ? "[感染模组] SRP 寄生群落爆发 (SRPsystem)" : "[感染模组] SRP 寄生感染（已斩除群落与强制感染）",
                    !off ? "拦截 SRP 强制感染、赤裸腐蚀与死灵重生效果，并清洗全图存活实体的寄生群落标记！"
                            : "SRP 感染系统已切断；潜行仰望天空使用法则纸可重新放开群落寄生",
                    off));
        }
        if (ModList.get().isLoaded("mutationcraft")) {
            boolean off = data.isContagionLawSevered(KEY_INF_MUTATIONCRAFT);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INF_MUTATIONCRAFT,
                    !off ? "[感染模组] 突变狂潮异变法则 (MutationCraft)" : "[感染模组] 突变异变法则（已遏制感染转化）",
                    !off ? "切断突变病毒药水、阻断人类/动物/灾厄变异转化，并拦截野生突变体自然刷新！"
                            : "突变异变法则已冻结；潜行仰望天空使用法则纸可重启突变进化潮",
                    off));
        }
        if (ModList.get().isLoaded("witherstormmod")) {
            boolean off = data.isContagionLawSevered(KEY_INF_WITHERSTORM);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT, 0, KEY_INF_WITHERSTORM,
                    !off ? "[灾厄瘟疫] 凋灵枯萎病传染法则 (Wither Sickness)" : "[灾厄瘟疫] 凋灵枯萎病（已根除病症与病化体）",
                    !off ? "全服拦截雕灵枯萎病效果、阻止生物病化为 Sickened 凋灵魔物并清零现有病症！"
                            : "凋灵枯萎病法则已切断；潜行仰望天空使用法则纸可恢复枯萎瘟疫",
                    off));
        }
    }

    public static ItemStack severContagionRule(ServerLevel sl, @Nullable ServerPlayer actor, String key) {
        if (!isContagionRuleKey(key) || !WorldConceptHandler.canModifyWorldGameRule(sl, actor)) {
            return ItemStack.EMPTY;
        }
        WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());
        if (data.isContagionLawSevered(key)) {
            return ItemStack.EMPTY;
        }
        data.setContagionLawSevered(key, true);
        applyImmediateSuppressionSideEffects(sl, actor, key);

        String dimName = sl.dimension().location().toString();
        String label = switch (key) {
            case KEY_WORLD_VIRUS -> "全局病毒与瘟疫法则";
            case KEY_WORLD_PARASITISM -> "生物寄生与破体夺舍法则";
            case KEY_ZOMBIE_INFECTION -> "尸化传染转化法则";
            case KEY_MEME_CONTAGION -> "模因全球感染法则";
            case KEY_INF_SCULKHORDE -> "幽匿虫巢全球蔓生法则";
            case KEY_INF_SPORE -> "孢子真菌侵染法则";
            case KEY_INF_PHAYRIOSIS -> "寄生噬变演化法则";
            case KEY_INF_SRPSYSTEM -> "SRP 寄生群落传染法则";
            case KEY_INF_MUTATIONCRAFT -> "突变异变狂潮法则";
            case KEY_INF_WITHERSTORM -> "凋灵枯萎瘟疫法则";
            default -> "世界传染法则";
        };
        if (actor != null) {
            actor.displayClientMessage(Component.literal("✦ 已一刀切断世界「" + label + "」！当前维度已净化封控！")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        return JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_LOOT_TABLE, key, label, dimName);
    }

    public static boolean handleContagionPaperUse(ServerLevel sl, ServerPlayer sp, ItemStack stack, String keyId) {
        if (!isContagionRuleKey(keyId)) {
            return false;
        }
        boolean skyRestore = sp.isShiftKeyDown() && sp.getXRot() < -20.0f;
        WorldConceptSavedData data = WorldConceptSavedData.get(sl.getServer());
        if (skyRestore) {
            if (!WorldConceptHandler.canModifyWorldGameRule(sl, sp)) {
                return false;
            }
            data.setContagionLawSevered(keyId, false);
            restoreModGlobalState(sl, keyId);
            sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.8, sp.getZ(), 26, 0.7, 0.9, 0.7, 0.08);
            sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.3f);
            ConceptSight.tell(sp, Component.literal("✦ 已将世界传染/生态法则归还天穹，恢复自然演化！")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        }

        // Direct right-click manifestation of captured virus / parasitism / purification law!
        return triggerContagionLawPulse(sl, sp, keyId);
    }

    public static boolean triggerContagionLawPulse(ServerLevel sl, ServerPlayer sp, String keyId) {
        if (!isContagionRuleKey(keyId)) {
            return false;
        }
        if (KEY_WORLD_VIRUS.equals(keyId)) {
            purgeEffectsOnEntity(sp, null, false);
            List<MobEffect> installedViral = resolveInstalledViralEffects();
            if (installedViral.isEmpty()) {
                for (LivingEntity ally : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(7.0),
                        e -> e != sp && e.isAlive() && e.isAlliedTo(sp))) {
                    purgeEffectsOnEntity(ally, null, false);
                }
                CASTING_CAPTURED_PLAGUE.set(Boolean.TRUE);
                try {
                    for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(7.0),
                            e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                    && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                        le.getPersistentData().putLong("abovethememe:captured_plague_until", sl.getGameTime() + 180L);
                        le.addEffect(new MobEffectInstance(MobEffects.WITHER, 160, 1));
                        le.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 1));
                        le.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 0));
                        sl.sendParticles(ParticleTypes.WITCH, le.getX(), le.getY() + 0.8, le.getZ(), 8, 0.3, 0.3, 0.3, 0.04);
                    }
                } finally {
                    CASTING_CAPTURED_PLAGUE.set(Boolean.FALSE);
                }
                sl.sendParticles(ParticleTypes.WITCH, sp.getX(), sp.getY() + 1.0, sp.getZ(), 28, 2.2, 0.5, 2.2, 0.05);
                sl.playSound(null, sp.blockPosition(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.9f, 0.85f);
                ConceptSight.tell(sp, Component.literal("✦ 释出受控「瘟疫毒雾云」：净化己方并感染 7 格内敌怪（凋零 II + 剧毒 II + 虚弱 I）！")
                        .withStyle(ChatFormatting.DARK_GREEN), true);
                return true;
            }
            CASTING_CAPTURED_PLAGUE.set(Boolean.TRUE);
            try {
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(7.0),
                        e -> e != sp && e.isAlive() && !e.isAlliedTo(sp)
                                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                    le.getPersistentData().putLong("abovethememe:captured_plague_until", sl.getGameTime() + 180L);
                    for (MobEffect viralEff : installedViral) {
                        le.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(viralEff), 160, 0));
                    }
                    sl.sendParticles(ParticleTypes.WITCH, le.getX(), le.getY() + 0.8, le.getZ(), 8, 0.3, 0.3, 0.3, 0.04);
                }
            } finally {
                CASTING_CAPTURED_PLAGUE.set(Boolean.FALSE);
            }
            sl.sendParticles(ParticleTypes.WITCH, sp.getX(), sp.getY() + 1.0, sp.getZ(), 28, 2.2, 0.5, 2.2, 0.05);
            sl.playSound(null, sp.blockPosition(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.9f, 0.85f);
            ConceptSight.tell(sp, Component.literal("✦ 释出受控「真实模组病原体云」：净化己身并感染 7 格内敌怪！")
                    .withStyle(ChatFormatting.DARK_GREEN), true);
            return true;
        }

        if (KEY_WORLD_PARASITISM.equals(keyId)) {
            String parasiteTypeId = pickConceptParasiteEntityId();
            if (parasiteTypeId == null) {
                ConceptSight.tell(sp, Component.literal("✦ 当前未安装寄生模组，无法植入并孵化真实寄生幼体！")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            LivingEntity target = findParasitismSeedTarget(sl, sp);
            if (target == null) {
                ConceptSight.tell(sp, Component.literal("✦ 前方 12 格内未锁定可寄生目标，请对准敌对生物右键！")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            target.getPersistentData().putUUID(TAG_CONCEPT_PARASITE_OWNER, sp.getUUID());
            target.getPersistentData().putLong(TAG_CONCEPT_PARASITE_EXPIRE, sl.getGameTime() + 240L);
            SEED_OWNERS.put(sp.getUUID(), new WeakReference<>(sp));
            sl.sendParticles(ParticleTypes.SCULK_SOUL, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                    target.getZ(), 18, 0.35, 0.45, 0.35, 0.05);
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                    target.getZ(), 18, 0.35, 0.45, 0.35, 0.04);
            sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.9f, 0.85f);
            sl.playSound(null, target.blockPosition(), SoundEvents.SCULK_CLICKING, SoundSource.PLAYERS, 0.8f, 1.15f);
            ConceptSight.tell(sp, Component.literal("✦ 已向「" + target.getDisplayName().getString()
                            + "」植入「概念寄生种」：持续汲取生命，死亡时破体爆出友方寄生体！")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return true;
        }

        if (KEY_ZOMBIE_INFECTION.equals(keyId)) {
            int smitten = 0;
            for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
                    e -> e != sp && e.isAlive() && e.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                            && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                le.hurt(sl.damageSources().magic(), 8.0f);
                sl.sendParticles(ParticleTypes.END_ROD, le.getX(), le.getY() + 0.9, le.getZ(), 8, 0.25, 0.35, 0.25, 0.04);
                smitten++;
            }
            sl.playSound(null, sp.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 0.7f, 1.35f);
            ConceptSight.tell(sp, Component.literal("✦ 激发「圣洁解疫光环」：震慑并净创 " + smitten + " 只不死生物！")
                    .withStyle(ChatFormatting.GOLD), true);
            return true;
        }

        if (KEY_MEME_CONTAGION.equals(keyId)) {
            KindnessManager.cureKindness(sl, sp);
            MadubiaoManager.cureAndReverse(sl, sp);
            BitterPotatoManager.cureMelancholy(sl, sp);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, sp.getX(), sp.getY() + 1.0, sp.getZ(), 22, 0.5, 0.6, 0.5, 0.06);
            sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.95f, 1.35f);
            ConceptSight.tell(sp, Component.literal("✦ 已发动「模因净化波」：驱散自身早期模因污染！")
                    .withStyle(ChatFormatting.AQUA), true);
            return true;
        }

        String nsFilter = resolveNamespaceForRule(keyId);
        for (LivingEntity ally : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(10.0), Entity::isAlive)) {
            if (ally == sp || ally.isAlliedTo(sp)) {
                purgeEffectsOnEntity(ally, nsFilter, false);
            }
        }
        int purgedMobs = 0;
        if (nsFilter != null) {
            boolean isSrp = "srpsystem".equals(nsFilter);
            for (LivingEntity mob : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(12.0),
                    e -> e != sp && e.isAlive() && !e.isAlliedTo(sp) && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e))) {
                ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
                boolean matchMod = id != null && nsFilter.equals(id.getNamespace());
                if (!matchMod && isSrp) {
                    matchMod = hasSrpColonyOrEffect(mob);
                }
                if (matchMod) {
                    if (isSrp) {
                        clearSrpColonyTags(mob);
                    }
                    purgeEffectsOnEntity(mob, nsFilter, false);
                    mob.hurt(sl.damageSources().magic(), 16.0f);
                    sl.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + 0.8, mob.getZ(), 10, 0.3, 0.4, 0.3, 0.05);
                    purgedMobs++;
                }
            }
        }
        sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.95f, 1.25f);
        ConceptSight.tell(sp, Component.literal("✦ 释放「概念除疫冲击」：已清洗友军感染并净化 " + purgedMobs + " 只对应感染体！")
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public static boolean isEffectBlockedByContagionLaw(String ruleKey, MobEffect eff, @Nullable ResourceLocation rl) {
        if (ruleKey == null || eff == null) {
            return false;
        }
        ResourceLocation resolved = rl != null ? rl : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(eff);
        if (resolved == null || isBeneficialCureOrImmunity(eff, resolved)) {
            return false;
        }
        if (KEY_WORLD_VIRUS.equals(ruleKey)) {
            return isViralOrInfectionEffect(eff, resolved);
        }
        if (KEY_WORLD_PARASITISM.equals(ruleKey)) {
            return isParasitismEffect(eff, resolved);
        }
        String ns = resolveNamespaceForRule(ruleKey);
        return ns != null && ns.equals(resolved.getNamespace());
    }

    public static void purgeForContagionLaw(LivingEntity le, String ruleKey) {
        if (le == null || ruleKey == null) {
            return;
        }
        if (KEY_WORLD_VIRUS.equals(ruleKey)) {
            purgeEffectsOnEntity(le, null, false);
            clearSrpColonyTags(le);
            return;
        }
        if (KEY_WORLD_PARASITISM.equals(ruleKey)) {
            purgeEffectsOnEntity(le, null, true);
            clearSrpColonyTags(le);
            return;
        }
        if (KEY_MEME_CONTAGION.equals(ruleKey) && le.level() instanceof ServerLevel sl) {
            KindnessManager.cureKindness(sl, le);
            MadubiaoManager.cureAndReverse(sl, le);
            BitterPotatoManager.cureMelancholy(sl, le);
            return;
        }
        String ns = resolveNamespaceForRule(ruleKey);
        if (ns != null) {
            purgeEffectsOnEntity(le, ns, false);
            if ("srpsystem".equals(ns)) {
                clearSrpColonyTags(le);
            }
        }
    }

    @Nullable
    private static LivingEntity findParasitismSeedTarget(ServerLevel sl, ServerPlayer sp) {
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle();
        Vec3 end = eye.add(look.scale(12.0));
        AABB sweepBox = sp.getBoundingBox().expandTowards(look.scale(12.0)).inflate(1.5);

        LivingEntity bestRay = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, sweepBox,
                e -> isValidParasitismSeedTarget(sp, e))) {
            AABB box = cand.getBoundingBox().inflate(0.6);
            Optional<Vec3> hit = box.clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceToSqr(hit.get());
                if (d < bestDistSq) {
                    bestDistSq = d;
                    bestRay = cand;
                }
            }
        }
        if (bestRay != null) {
            return bestRay;
        }

        LivingEntity nearest = null;
        double nearestDistSq = 64.0;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
                e -> isValidParasitismSeedTarget(sp, e))) {
            double d = sp.distanceToSqr(cand);
            if (d < nearestDistSq) {
                nearestDistSq = d;
                nearest = cand;
            }
        }
        return nearest;
    }

    private static boolean isValidParasitismSeedTarget(ServerPlayer sp, LivingEntity e) {
        return e != sp
                && e.isAlive()
                && !e.isAlliedTo(sp)
                && !e.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                && ConceptKnifeDispatcher.canPlayerConceptAttack(sp, e);
    }

    private static void applyImmediateSuppressionSideEffects(ServerLevel sl, @Nullable ServerPlayer actor, String key) {
        if (KEY_INF_SCULKHORDE.equals(key)) {
            setSculkHordeDefeatedState(true);
        } else if (KEY_INF_PHAYRIOSIS.equals(key)) {
            setPhayriosisFreezeState(sl, true);
        }
        boolean parasitismOnly = KEY_WORLD_PARASITISM.equals(key);
        String nsFilter = (KEY_WORLD_VIRUS.equals(key) || parasitismOnly) ? null : resolveNamespaceForRule(key);
        for (Entity ent : sl.getAllEntities()) {
            if (ent instanceof LivingEntity le && le.isAlive()) {
                if (KEY_WORLD_VIRUS.equals(key) || parasitismOnly || nsFilter != null) {
                    purgeEffectsOnEntity(le, nsFilter, parasitismOnly);
                }
                if (KEY_INF_SRPSYSTEM.equals(key) || KEY_WORLD_VIRUS.equals(key) || parasitismOnly) {
                    clearSrpColonyTags(le);
                }
            }
        }
        if (actor != null) {
            sl.sendParticles(ParticleTypes.END_ROD, actor.getX(), actor.getY() + 1.2, actor.getZ(), 26, 2.5, 0.8, 2.5, 0.06);
            sl.playSound(null, actor.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.4f);
        }
    }

    private static void restoreModGlobalState(ServerLevel sl, String key) {
        if (KEY_INF_SCULKHORDE.equals(key)) {
            setSculkHordeDefeatedState(false);
        } else if (KEY_INF_PHAYRIOSIS.equals(key)) {
            setPhayriosisFreezeState(sl, false);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setSculkHordeDefeatedState(boolean defeated) {
        if (!ModList.get().isLoaded("sculkhorde")) {
            return;
        }
        try {
            Class<?> modSavedDataCls = Class.forName("com.github.sculkhorde.core.ModSavedData");
            Method getSaveData = modSavedDataCls.getMethod("getSaveData");
            Object saveData = getSaveData.invoke(null);
            if (saveData == null) {
                return;
            }
            Class<? extends Enum> hordeStateCls = (Class<? extends Enum>) Class.forName("com.github.sculkhorde.core.ModSavedData$HordeState");
            if (defeated) {
                try {
                    Method getHordeState = modSavedDataCls.getMethod("getHordeState");
                    Object cur = getHordeState.invoke(saveData);
                    if (cur instanceof Enum<?> curEnum && !"DEFEATED".equals(curEnum.name())) {
                        PRIOR_SCULK_HORDE_STATE = curEnum.name();
                    }
                } catch (Throwable ignored) {
                }
            }
            String targetStateName = defeated ? "DEFEATED" : PRIOR_SCULK_HORDE_STATE;
            Object stateVal = Enum.valueOf(hordeStateCls, targetStateName);
            Method setHordeState = modSavedDataCls.getMethod("setHordeState", hordeStateCls);
            setHordeState.invoke(saveData, stateVal);
        } catch (Throwable ignored) {
        }
    }

    private static void setPhayriosisFreezeState(ServerLevel sl, boolean freeze) {
        if (!ModList.get().isLoaded("phayriosisreborn")) {
            return;
        }
        try {
            Class<?> mapVarsCls = Class.forName("net.mcreator.phayriosisreborn.network.PhayriosisrebornModVariables$MapVariables");
            Method getMethod = mapVarsCls.getMethod("get", LevelAccessor.class);
            Object mapVars = getMethod.invoke(null, sl);
            if (mapVars == null) {
                return;
            }
            setBooleanField(mapVarsCls, mapVars, "blockspread", !freeze);
            setBooleanField(mapVarsCls, mapVars, "conversions", !freeze);
            setBooleanField(mapVarsCls, mapVars, "playerconversion", !freeze);
            setBooleanField(mapVarsCls, mapVars, "phasefrozen", freeze);
            setBooleanField(mapVarsCls, mapVars, "doparasitesspawn", !freeze);
            Method syncMethod = mapVarsCls.getMethod("syncData", LevelAccessor.class);
            syncMethod.invoke(mapVars, sl);
        } catch (Throwable ignored) {
        }
    }

    private static void setBooleanField(Class<?> cls, Object instance, String name, boolean value) {
        try {
            Field f = cls.getField(name);
            f.setBoolean(instance, value);
        } catch (Throwable ignored) {
        }
    }

    @Nullable
    private static String resolveNamespaceForRule(String keyId) {
        return switch (keyId) {
            case KEY_INF_SCULKHORDE -> "sculkhorde";
            case KEY_INF_SPORE -> "spore";
            case KEY_INF_PHAYRIOSIS -> "phayriosisreborn";
            case KEY_INF_SRPSYSTEM -> "srpsystem";
            case KEY_INF_MUTATIONCRAFT -> "mutationcraft";
            case KEY_INF_WITHERSTORM -> "witherstormmod";
            default -> null;
        };
    }

    private static boolean isBeneficialCureOrImmunity(MobEffect eff, ResourceLocation rl) {
        if (eff.getCategory() == MobEffectCategory.BENEFICIAL) {
            return true;
        }
        String path = rl.getPath().toLowerCase(Locale.ROOT);
        return path.contains("purity") || path.contains("immunity") || path.contains("blessing")
                || path.contains("recover") || path.contains("symbiosis");
    }

    public static boolean isParasitismEffect(MobEffect eff, ResourceLocation rl) {
        if (isBeneficialCureOrImmunity(eff, rl)) {
            return false;
        }
        String ns = rl.getNamespace();
        String path = rl.getPath().toLowerCase(Locale.ROOT);
        if ("sculkhorde".equals(ns)) {
            return "sculk_infected".equals(path) || "sculk_vessel".equals(path)
                    || "diseased_cysts".equals(path) || "sculk_lure".equals(path)
                    || path.contains("burrow") || path.contains("vessel") || path.contains("infect")
                    || path.contains("cyst") || path.contains("parasit");
        }
        if ("phayriosisreborn".equals(ns)) {
            return "burrowed".equals(path) || "infested".equals(path) || "phayriosis".equals(path)
                    || "plagued".equals(path) || "marked".equals(path) || "foreign_blood".equals(path)
                    || "decomposition".equals(path);
        }
        if ("srpsystem".equals(ns)) {
            return true;
        }
        if ("spore".equals(ns)) {
            return path.contains("mycel") || "marker".equals(path) || "starvation".equals(path)
                    || "corrosion".equals(path) || "biled".equals(path);
        }
        if ("mutationcraft".equals(ns)) {
            return true;
        }
        return path.contains("parasit") || path.contains("burrow") || path.contains("infest")
                || path.contains("vessel") || path.contains("coth") || path.contains("reborn")
                || path.contains("larva") || path.contains("assimil") || path.contains("egg")
                || path.contains("hive") || path.contains("cyst") || path.contains("mutagen")
                || path.contains("mycel");
    }

    public static boolean isViralOrInfectionEffect(MobEffect eff, ResourceLocation rl) {
        if (isBeneficialCureOrImmunity(eff, rl)) {
            return false;
        }
        if (eff == MobEffects.POISON || eff == MobEffects.WITHER) {
            return true;
        }
        if (isParasitismEffect(eff, rl)) {
            return true;
        }
        String ns = rl.getNamespace();
        String path = rl.getPath().toLowerCase(Locale.ROOT);
        if ("spore".equals(ns) || "sculkhorde".equals(ns) || "srpsystem".equals(ns)
                || "phayriosisreborn".equals(ns) || "mutationcraft".equals(ns)) {
            return true;
        }
        if ("witherstormmod".equals(ns) && path.contains("sick")) {
            return true;
        }
        return path.contains("infect") || path.contains("virus") || path.contains("plague")
                || path.contains("mycel") || path.contains("spore") || path.contains("sculk")
                || path.contains("parasit") || path.contains("sick") || path.contains("mutat")
                || path.contains("blight") || path.contains("corrupt") || path.contains("contag")
                || path.contains("corrod") || path.contains("rabies") || path.contains("zombif")
                || path.contains("poison") || path.contains("wither");
    }

    private static boolean isParasiticMob(ResourceLocation id) {
        String ns = id.getNamespace();
        if ("minecraft".equals(ns)) {
            return false;
        }
        String path = id.getPath().toLowerCase(Locale.ROOT);
        if ("sculkhorde".equals(ns)) {
            return path.contains("mite") || path.contains("leech") || path.contains("infector")
                    || path.contains("prober") || path.contains("cursor") || path.contains("spore")
                    || path.contains("infected") || path.contains("creeper") || path.contains("zombie")
                    || path.contains("vindicator") || path.contains("phantom") || path.contains("ravager")
                    || path.contains("enderman") || path.contains("witch") || path.contains("villager");
        }
        if ("spore".equals(ns) || "phayriosisreborn".equals(ns)
                || "srpsystem".equals(ns) || "mutationcraft".equals(ns)) {
            return true;
        }
        return path.contains("parasit") || path.contains("mite") || path.contains("larva")
                || path.contains("leech") || path.contains("worm") || path.contains("bairn")
                || path.contains("assimil") || path.contains("infected") || path.contains("converted")
                || path.contains("burrow");
    }

    private static boolean isStrictParasiteNaturalMob(ResourceLocation id) {
        String ns = id.getNamespace();
        if ("minecraft".equals(ns)) {
            return false;
        }
        String path = id.getPath().toLowerCase(Locale.ROOT);
        if ("sculkhorde".equals(ns) && (path.startsWith("sculk_mite") || "sculk_leech".equals(path))) {
            return true;
        }
        if ("mutationcraft".equals(ns) && ("miter".equals(path) || path.startsWith("parasitic_"))) {
            return true;
        }
        if ("phayriosisreborn".equals(ns) || "srpsystem".equals(ns)) {
            return true;
        }
        if ("spore".equals(ns) && "bairn".equals(path)) {
            return true;
        }
        return path.contains("parasit") || path.contains("mite") || path.contains("larva")
                || path.contains("leech") || path.contains("worm") || path.contains("bairn");
    }

    private static void purgeEffectsOnEntity(LivingEntity entity, @Nullable String namespaceFilter, boolean parasitismOnly) {
        if (entity.getPersistentData().getLong("abovethememe:captured_plague_until") > entity.level().getGameTime()) {
            return;
        }
        List<MobEffect> toRemove = new ArrayList<>();
        for (MobEffectInstance inst : entity.getActiveEffects()) {
            MobEffect eff = inst.getEffect().value();
            ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(eff);
            if (rl == null || isBeneficialCureOrImmunity(eff, rl)) {
                continue;
            }
            if (namespaceFilter == null) {
                boolean match = parasitismOnly ? isParasitismEffect(eff, rl) : isViralOrInfectionEffect(eff, rl);
                if (match) {
                    toRemove.add(eff);
                }
            } else if (namespaceFilter.equals(rl.getNamespace())) {
                toRemove.add(eff);
            }
        }
        for (MobEffect eff : toRemove) {
            entity.removeEffect(com.abovethememe.port.Port.effect(eff));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobEffectApplicable(MobEffectEvent.Applicable event) {
        if (CASTING_CAPTURED_PLAGUE.get() || !WorldConceptSavedData.hasAnySeveredContagion()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide
                || entity.getPersistentData().getLong("abovethememe:captured_plague_until") > entity.level().getGameTime()) {
            return;
        }
        MobEffect eff = event.getEffectInstance().getEffect().value();
        ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(eff);
        if (rl == null || isBeneficialCureOrImmunity(eff, rl)) {
            return;
        }
        if (WorldConceptSavedData.isContagionSevered(KEY_WORLD_VIRUS) && isViralOrInfectionEffect(eff, rl)) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        if (WorldConceptSavedData.isContagionSevered(KEY_WORLD_PARASITISM) && isParasitismEffect(eff, rl)) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        String ns = rl.getNamespace();
        if ((WorldConceptSavedData.isContagionSevered(KEY_INF_SCULKHORDE) && "sculkhorde".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_SPORE) && "spore".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_PHAYRIOSIS) && "phayriosisreborn".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_SRPSYSTEM) && "srpsystem".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_MUTATIONCRAFT) && "mutationcraft".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_WITHERSTORM) && "witherstormmod".equals(ns))) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingConversion(LivingConversionEvent.Pre event) {
        if (!WorldConceptSavedData.hasAnySeveredContagion() || event.getEntity().level().isClientSide) {
            return;
        }
        EntityType<?> outcome = event.getOutcome();
        ResourceLocation outId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(outcome);
        if (outId == null) {
            return;
        }
        if (WorldConceptSavedData.isContagionSevered(KEY_ZOMBIE_INFECTION)
                && (outcome == EntityType.ZOMBIE_VILLAGER || outcome == EntityType.ZOMBIFIED_PIGLIN
                || outcome == EntityType.ZOGLIN || outcome == EntityType.ZOMBIE_HORSE || outcome == EntityType.ZOMBIE)) {
            event.setCanceled(true);
            return;
        }
        String ns = outId.getNamespace();
        String path = outId.getPath().toLowerCase(Locale.ROOT);
        if (WorldConceptSavedData.isContagionSevered(KEY_WORLD_VIRUS)
                && ("spore".equals(ns) || "sculkhorde".equals(ns) || "srpsystem".equals(ns)
                || "phayriosisreborn".equals(ns) || "mutationcraft".equals(ns)
                || path.contains("sickened") || path.contains("infected") || path.contains("mutat"))) {
            event.setCanceled(true);
            return;
        }
        if (WorldConceptSavedData.isContagionSevered(KEY_WORLD_PARASITISM) && isParasiticMob(outId)) {
            event.setCanceled(true);
            return;
        }
        if ((WorldConceptSavedData.isContagionSevered(KEY_INF_SCULKHORDE) && "sculkhorde".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_SPORE) && "spore".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_PHAYRIOSIS) && "phayriosisreborn".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_SRPSYSTEM) && "srpsystem".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_MUTATIONCRAFT) && "mutationcraft".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_WITHERSTORM) && "witherstormmod".equals(ns) && path.contains("sickened"))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onFinalizeSpawn(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) {
        if (!WorldConceptSavedData.hasAnySeveredContagion() || event.getLevel().isClientSide()) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type == MobSpawnType.COMMAND || type == MobSpawnType.SPAWN_EGG) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        if (id == null) {
            return;
        }
        if (WorldConceptSavedData.isContagionSevered(KEY_WORLD_PARASITISM) && isStrictParasiteNaturalMob(id)) {
            event.setSpawnCancelled(true);
            event.setCanceled(true);
            return;
        }
        String ns = id.getNamespace();
        String path = id.getPath().toLowerCase(Locale.ROOT);
        if ((WorldConceptSavedData.isContagionSevered(KEY_INF_SCULKHORDE) && "sculkhorde".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_SPORE) && "spore".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_PHAYRIOSIS) && "phayriosisreborn".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_SRPSYSTEM) && "srpsystem".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_MUTATIONCRAFT) && "mutationcraft".equals(ns))
                || (WorldConceptSavedData.isContagionSevered(KEY_INF_WITHERSTORM) && "witherstormmod".equals(ns) && path.contains("sickened"))) {
            event.setSpawnCancelled(true);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dying = event.getEntity();
        if (dying.level().isClientSide || !(dying.level() instanceof ServerLevel sl)) {
            return;
        }
        // Host-Death Parasite Burst Suppression
        if (!WorldConceptSavedData.hasAnySeveredContagion()) {
            return;
        }
        long now = sl.getGameTime();
        boolean virusOff = WorldConceptSavedData.isContagionSevered(KEY_WORLD_VIRUS);
        boolean parasitismOff = WorldConceptSavedData.isContagionSevered(KEY_WORLD_PARASITISM);
        if (parasitismOff || virusOff) {
            purgeEffectsOnEntity(dying, null, !virusOff);
            clearSrpColonyTags(dying);
            addBurstSuppressionBubble(new BurstSuppressionBubble(sl.dimension(), dying.position(), null, !virusOff, now + 20L), now);
            if (virusOff) {
                return;
            }
        }

        String[] perModRules = new String[]{
                KEY_INF_SCULKHORDE, KEY_INF_SPORE, KEY_INF_PHAYRIOSIS,
                KEY_INF_SRPSYSTEM, KEY_INF_MUTATIONCRAFT, KEY_INF_WITHERSTORM
        };
        for (String ruleKey : perModRules) {
            if (!WorldConceptSavedData.isContagionSevered(ruleKey)) {
                continue;
            }
            String ns = resolveNamespaceForRule(ruleKey);
            if (ns == null) {
                continue;
            }
            purgeEffectsOnEntity(dying, ns, false);
            if ("srpsystem".equals(ns)) {
                clearSrpColonyTags(dying);
            }
            addBurstSuppressionBubble(new BurstSuppressionBubble(sl.dimension(), dying.position(), ns, false, now + 20L), now);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeathLowest(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity dying = event.getEntity();
        if (dying.level().isClientSide || !(dying.level() instanceof ServerLevel sl)) {
            return;
        }
        // Conceptual Parasite Seed Burst -> spawn allied parasite from killed seeded host
        if (dying.getPersistentData().hasUUID(TAG_CONCEPT_PARASITE_OWNER)) {
            UUID ownerId = dying.getPersistentData().getUUID(TAG_CONCEPT_PARASITE_OWNER);
            long expire = dying.getPersistentData().getLong(TAG_CONCEPT_PARASITE_EXPIRE);
            dying.getPersistentData().remove(TAG_CONCEPT_PARASITE_OWNER);
            dying.getPersistentData().remove(TAG_CONCEPT_PARASITE_EXPIRE);
            if (expire == 0L || sl.getGameTime() <= expire) {
                ServerPlayer owner = resolveConceptSeedOwner(sl, ownerId);
                if (owner != null && owner.isAlive()) {
                    long existingAllies = sl.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(32.0),
                            m -> m.isAlive() && m.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                                    && owner.getUUID().equals(m.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)))
                            .size();
                    if (existingAllies < 4) {
                        String parasiteTypeId = pickConceptParasiteEntityId();
                        if ("minecraft:silverfish".equals(parasiteTypeId) && sl.random.nextFloat() < 0.35f) {
                            parasiteTypeId = "minecraft:endermite";
                        }
                        if (parasiteTypeId != null) {
                            SPAWNING_CONCEPT_PARASITE.set(Boolean.TRUE);
                            try {
                                Mob burst = NativeMobMechanicEngine.spawnAlliedMob(sl, owner, parasiteTypeId,
                                        dying.getX(), dying.getY() + 0.3, dying.getZ());
                                if (burst != null) {
                                    burst.setCustomName(Component.literal("概念寄生幼体").withStyle(ChatFormatting.DARK_RED));
                                    sl.sendParticles(ParticleTypes.SCULK_SOUL, dying.getX(), dying.getY() + 0.5, dying.getZ(),
                                            16, 0.35, 0.35, 0.35, 0.05);
                                    sl.sendParticles(ParticleTypes.CRIMSON_SPORE, dying.getX(), dying.getY() + 0.5, dying.getZ(),
                                            20, 0.4, 0.4, 0.4, 0.04);
                                    sl.playSound(null, dying.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.9f, 0.9f);
                                }
                            } finally {
                                SPAWNING_CONCEPT_PARASITE.set(Boolean.FALSE);
                            }
                        }
                    }
                }
            }
        }
    }

    @Nullable
    private static ServerPlayer resolveConceptSeedOwner(ServerLevel sl, UUID ownerId) {
        ServerPlayer online = sl.getServer().getPlayerList().getPlayer(ownerId);
        if (online != null) {
            return online;
        }
        if (sl.getPlayerByUUID(ownerId) instanceof ServerPlayer levelPlayer) {
            return levelPlayer;
        }
        WeakReference<ServerPlayer> ref = SEED_OWNERS.get(ownerId);
        ServerPlayer cached = ref != null ? ref.get() : null;
        if (cached instanceof net.neoforged.neoforge.common.util.FakePlayer) {
            return cached;
        }
        return null;
    }

    private static List<MobEffect> resolveInstalledViralEffects() {
        List<MobEffect> found = new ArrayList<>(2);
        for (String ns : new String[]{"spore", "sculkhorde", "phayriosisreborn", "srpsystem", "mutationcraft", "witherstormmod"}) {
            for (var entry : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.entrySet()) {
                ResourceLocation rl = entry.getKey().location();
                if (!ns.equals(rl.getNamespace())) {
                    continue;
                }
                MobEffect eff = entry.getValue();
                if (eff != null && isViralOrInfectionEffect(eff, rl) && !found.contains(eff)) {
                    found.add(eff);
                    if (found.size() >= 2) {
                        return found;
                    }
                }
            }
        }
        for (var entry : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.entrySet()) {
            ResourceLocation rl = entry.getKey().location();
            if ("minecraft".equals(rl.getNamespace()) || "abovethememe".equals(rl.getNamespace())) {
                continue;
            }
            MobEffect eff = entry.getValue();
            if (eff != null && isViralOrInfectionEffect(eff, rl) && !found.contains(eff)) {
                found.add(eff);
                if (found.size() >= 2) {
                    return found;
                }
            }
        }
        return found;
    }

    @Nullable
    private static String pickConceptParasiteEntityId() {
        for (String candidate : new String[]{
                "sculkhorde:sculk_mite",
                "mutationcraft:miter",
                "phayriosisreborn:worm_infestation",
                "spore:bairn"
        }) {
            ResourceLocation rl = ResourceLocation.tryParse(candidate);
            if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                return candidate;
            }
        }
        for (ResourceLocation rl : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.keySet()) {
            if (!"minecraft".equals(rl.getNamespace()) && isStrictParasiteNaturalMob(rl)) {
                return rl.toString();
            }
        }
        return "minecraft:silverfish";
    }

    private static void addBurstSuppressionBubble(BurstSuppressionBubble bubble, long now) {
        BURST_SUPPRESSIONS.removeIf(b -> now > b.expireTick());
        while (BURST_SUPPRESSIONS.size() >= 64) {
            BURST_SUPPRESSIONS.remove(0);
        }
        BURST_SUPPRESSIONS.add(bubble);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk()
                || SPAWNING_CONCEPT_PARASITE.get() || BURST_SUPPRESSIONS.isEmpty()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)
                || mob.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (id == null) {
            return;
        }
        long now = event.getLevel().getGameTime();
        ResourceKey<Level> dim = event.getLevel().dimension();
        String ns = id.getNamespace();
        String path = id.getPath().toLowerCase(Locale.ROOT);

        boolean matched = false;
        boolean hasExpired = false;
        for (BurstSuppressionBubble bubble : BURST_SUPPRESSIONS) {
            if (now > bubble.expireTick()) {
                hasExpired = true;
                continue;
            }
            if (matched || !bubble.dim().equals(dim) || mob.position().distanceToSqr(bubble.pos()) > 36.0) {
                continue;
            }
            boolean match;
            if (bubble.namespaceFilter() != null) {
                if ("minecraft".equals(bubble.namespaceFilter()) && bubble.parasitismOnly()) {
                    match = "minecraft:silverfish".equals(id.toString()) || "minecraft:endermite".equals(id.toString());
                } else if ("srpsystem".equals(bubble.namespaceFilter())) {
                    match = isParasiticMob(id);
                } else {
                    match = bubble.namespaceFilter().equals(ns)
                            && (!"witherstormmod".equals(ns) || path.contains("sickened"));
                }
            } else {
                match = isParasiticMob(id) || (!bubble.parasitismOnly() && path.contains("sickened"));
            }
            if (match) {
                event.setCanceled(true);
                matched = true;
            }
        }
        if (hasExpired) {
            BURST_SUPPRESSIONS.removeIf(b -> now > b.expireTick());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        if (WorldConceptSavedData.isContagionSevered(KEY_WORLD_PARASITISM)
                && event.getState().getBlock() instanceof InfestedBlock) {
            long now = sl.getGameTime();
            addBurstSuppressionBubble(new BurstSuppressionBubble(
                    sl.dimension(), Vec3.atCenterOf(event.getPos()), "minecraft", true, now + 5L), now);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }

        // (A) Conceptual Parasite Seed Tick (every 20 ticks)
        if ((entity.tickCount + entity.getId()) % 20 == 0
                && entity.getPersistentData().hasUUID(TAG_CONCEPT_PARASITE_OWNER)) {
            long expire = entity.getPersistentData().getLong(TAG_CONCEPT_PARASITE_EXPIRE);
            if (expire > 0L && sl.getGameTime() > expire) {
                entity.getPersistentData().remove(TAG_CONCEPT_PARASITE_OWNER);
                entity.getPersistentData().remove(TAG_CONCEPT_PARASITE_EXPIRE);
            } else if (entity.isAlive()) {
                UUID ownerId = entity.getPersistentData().getUUID(TAG_CONCEPT_PARASITE_OWNER);
                ServerPlayer owner = resolveConceptSeedOwner(sl, ownerId);
                sl.sendParticles(ParticleTypes.CRIMSON_SPORE, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6,
                        entity.getZ(), 8, 0.25, 0.3, 0.25, 0.02);
                sl.sendParticles(ParticleTypes.SCULK_SOUL, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6,
                        entity.getZ(), 4, 0.25, 0.3, 0.25, 0.02);
                entity.hurt(owner != null ? sl.damageSources().indirectMagic(owner, owner) : sl.damageSources().magic(), 2.0f);
                if (owner != null && owner.isAlive() && owner.level() == sl && owner.distanceToSqr(entity) <= 576.0) {
                    owner.heal(1.0f);
                }
            }
        }

        // (B) Active Parasitism / Infection Purge (stops SculkBurrowedEffect expiration burst & ForcedInfectionHandler ticks)
        if (!WorldConceptSavedData.hasAnySeveredContagion() || (entity.tickCount + entity.getId()) % 10 != 0) {
            return;
        }
        boolean virusOff = WorldConceptSavedData.isContagionSevered(KEY_WORLD_VIRUS);
        boolean parasitismOff = WorldConceptSavedData.isContagionSevered(KEY_WORLD_PARASITISM);
        if (virusOff) {
            purgeEffectsOnEntity(entity, null, false);
            clearSrpColonyTags(entity);
            return;
        }
        if (parasitismOff) {
            purgeEffectsOnEntity(entity, null, true);
            clearSrpColonyTags(entity);
        }
        for (String ruleKey : new String[]{
                KEY_INF_SCULKHORDE, KEY_INF_SPORE, KEY_INF_PHAYRIOSIS,
                KEY_INF_SRPSYSTEM, KEY_INF_MUTATIONCRAFT, KEY_INF_WITHERSTORM
        }) {
            if (!WorldConceptSavedData.isContagionSevered(ruleKey)) {
                continue;
            }
            String ns = resolveNamespaceForRule(ruleKey);
            if (ns != null) {
                purgeEffectsOnEntity(entity, ns, false);
                if ("srpsystem".equals(ns)) {
                    clearSrpColonyTags(entity);
                }
            }
        }
    }

    private static boolean hasSrpColonyOrEffect(LivingEntity le) {
        var pd = le.getPersistentData();
        if (pd.contains("srpsystem:colony") || pd.contains("srpsystem:colony_announced") || pd.contains("srp_colony")) {
            return true;
        }
        for (MobEffectInstance inst : le.getActiveEffects()) {
            ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
            if (rl != null && "srpsystem".equals(rl.getNamespace())) {
                return true;
            }
        }
        return false;
    }

    private static void clearSrpColonyTags(LivingEntity le) {
        var pd = le.getPersistentData();
        pd.remove("srpsystem:colony");
        pd.remove("srpsystem:colony_announced");
        pd.remove("srp_colony");
    }
}

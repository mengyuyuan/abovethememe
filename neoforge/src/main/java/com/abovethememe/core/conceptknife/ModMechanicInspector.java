package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.kindness.KindnessStageHandler;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.world.KindnessWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Universal read-only inspector + safe severer for arbitrary modded mobs
 * (Parasites / SRPSystem / Fungal Infection Spore / Sculk Horde / Phayriosis / MutationCraft / Titans / Bosses).
 * Uses zero hard mod dependencies and NEVER calls entity.load() on live modded entities.
 */
public final class ModMechanicInspector {

    private static final List<String> INFECTION_KEYWORDS = List.of(
            "infect", "mycel", "spore", "sculk", "corrod", "parasit", "assim",
            "plague", "phayr", "mutat", "wither"
    );

    private static final List<String> SRP_INFECTION_KEYWORDS = List.of(
            "boom", "nude", "marker", "reborn", "bleed"
    );

    private static final Set<String> PARASITE_FUNGAL_SCULK_NAMESPACES = Set.of(
            "spore", "srpsystem", "sculkhorde", "phayriosisreborn", "mutationcraft", "srparasites"
    );

    private static final List<String> INTERESTING_NBT_KEYWORDS = List.of(
            "evo", "kill", "mutat", "adapt", "phase", "stage", "shield",
            "colony", "biomass", "starv", "infect", "titan", "rage",
            "charge", "corrupt", "assim", "energy", "power", "variant",
            "mana", "magic", "arcane", "flux", "frost", "flame", "fire",
            "venom", "poison", "toxic", "acid", "armor", "absorb", "fury",
            "wrath", "soul", "tier", "rank", "level", "regen", "speed", "scale"
    );

    private static final Set<String> VANILLA_NBT_BOILERPLATE = Set.of(
            "pos", "motion", "rotation", "uuid", "health", "hurttime", "age", "brain",
            "memories", "inventory", "armoritems", "handitems", "attributes", "activeeffects",
            "deathtime", "fire", "air", "falldistance", "onground", "portalcooldown",
            "lefthanded", "persistencerequired", "canpickuploot", "absorptionamount",
            "hurtbytimestamp", "armordropchances", "handdropchances", "forgecaps", "forgedata",
            "heads", "playdeadmanager", "evolutionprofiler", "segments", "bowels",
            "invulnerable", "customname", "customnamevisible", "silent", "nogravity",
            "glowing", "ticksfrozen", "hasvisualfire", "sleepticks", "angryat", "angertime",
            "owner", "trusted", "offers", "gossips", "loottable", "loottableseed",
            "deathloottable", "deathloottableseed", "dimension", "passengers", "leash",
            "spawnedfromspawner", "inlove", "forcedage", "canbreakdoors", "drownedconversiontime",
            "inwatertime", "hasbeentraded", "lastposechangetick", "bukkit.updatelevel"
    );

    private ModMechanicInspector() {
    }

    public static String detectModArchetypeLabel(LivingEntity target) {
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = typeId != null ? typeId.getNamespace().toLowerCase(Locale.ROOT) : "minecraft";
        String path = typeId != null ? typeId.getPath().toLowerCase(Locale.ROOT) : "";

        boolean modded = !"minecraft".equals(ns);
        if ("spore".equals(ns)) {
            return "真菌菌群";
        }
        if ("srpsystem".equals(ns) || "srparasites".equals(ns) || "phayriosisreborn".equals(ns) || "mutationcraft".equals(ns)) {
            return "寄群寄生";
        }
        if ("sculkhorde".equals(ns)) {
            return "幽匿群落";
        }
        if (ModEntityDeepInspector.isWitherStorm(target)) {
            return "凋灵风暴";
        }
        if (modded && (ns.contains("titan") || NativeMobMechanicEngine.hasWordToken(path, "titan"))) {
            return "泰坦巨神";
        }
        if (SinScoreTracker.isBossEntity(target) || "legendary_monsters".equals(ns) || "iceandfire".equals(ns) || "cataclysm".equals(ns)) {
            return "传奇首领";
        }
        return !modded ? "原版强敌" : ns;
    }

    public static boolean isParasiteOrFungalOrSculk(LivingEntity target) {
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (typeId == null) {
            return false;
        }
        String ns = typeId.getNamespace().toLowerCase(Locale.ROOT);
        if (PARASITE_FUNGAL_SCULK_NAMESPACES.contains(ns)) {
            return true;
        }
        CompoundTag pData = target.getPersistentData();
        return pData.contains("srpsystem:colony") || pData.contains("srp_colony") || pData.contains("Colony");
    }

    public static String findModInfectionEffect(LivingEntity target) {
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = typeId != null ? typeId.getNamespace() : "minecraft";
        boolean modded = !"minecraft".equals(ns);

        if (modded) {
            boolean isSrp = "srpsystem".equals(ns) || "srparasites".equals(ns);
            for (Map.Entry<net.minecraft.resources.ResourceKey<MobEffect>, MobEffect> entry : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.entrySet()) {
                ResourceLocation id = entry.getKey().location();
                MobEffect eff = entry.getValue();
                if (eff == null || eff.getCategory() != MobEffectCategory.HARMFUL) {
                    continue;
                }
                if (!id.getNamespace().equals(ns)) {
                    continue;
                }
                String path = id.getPath().toLowerCase(Locale.ROOT);
                for (String kw : INFECTION_KEYWORDS) {
                    if (path.contains(kw)) {
                        return id.toString();
                    }
                }
                if (isSrp) {
                    for (String kw : SRP_INFECTION_KEYWORDS) {
                        if (path.contains(kw)) {
                            return id.toString();
                        }
                    }
                }
            }
        }
        if (target instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || target instanceof net.minecraft.world.entity.monster.WitherSkeleton) {
            return "minecraft:wither";
        }
        return "";
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectModTraitEntries(LivingEntity target,
                                                                                      @Nullable ISeveredCapability cap) {
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = typeId != null ? typeId.getNamespace() : "minecraft";
        String path = typeId != null ? typeId.getPath().toLowerCase(Locale.ROOT) : "";
        boolean modded = !"minecraft".equals(ns);
        boolean bioHorde = isParasiteOrFungalOrSculk(target);
        boolean isTitan = modded && (ns.contains("titan") || NativeMobMechanicEngine.hasWordToken(path, "titan"));
        String arch = detectModArchetypeLabel(target);

        CompoundTag nbtSnapshot = snapshotSafeNbt(target);
        boolean hasColonyTag = target.getPersistentData().contains("srpsystem:colony")
                || nbtSnapshot.contains("srpsystem:colony")
                || target.getPersistentData().contains("srp_colony")
                || target.getPersistentData().contains("Colony");

        // -1. MEME-001 Sword of Kindness Meme Infection / Sword Host Binding
        IKindnessCapability kCap = KindnessCapabilityProvider.get(target).orElse(null);
        boolean kAscInterruptible = kCap != null && KindnessStageHandler.isAscensionInterruptible(target);
        if (kCap != null && ((!kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) || kAscInterruptible)) {
            String kTitle = kAscInterruptible
                    ? "[模因污染·MEME-001] 善良过载飞升倒计时 (Stage 3)"
                    : (kCap.isSwordHost() ? "[模因绑定·MEME-001] 善良之剑宿主感染" : "[模因污染·MEME-001] 善良模因感染")
                    + " (Stage " + kCap.getStage() + ")";
            String kDetail = kAscInterruptible
                    ? "过载飞升倒计时中 · 可切下强行打断飞升并使异化进度回落"
                    : "感化进度 " + Math.round(kCap.getKindnessProgress())
                    + "% · 完全异化前可切下剥离并消除，贴给他人或武器可主动传播善良模因";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    NativeMobMechanicEngine.BIO_KINDNESS_MEME, kTitle, kDetail, false));
        } else if (kCap != null && kCap.isFullyTransformed()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    "locked:kindness_irreversible",
                    "[模因污染·MEME-001] 善良模因彻底感化 (完全异化)",
                    "已完全异化（100%），可尝试用作者之笔改写", true));
        }

        // -0.5. MEME-003 OOB-Madubiao Horse-Sigil Badge / Equine Metamorphosis
        var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(target).orElse(null);
        if (mCap != null && !mCap.isFullyTransformed() && (mCap.hasBadge() || mCap.getProgress() > 0.0f)) {
            String mTitle = "[模因融合·MEME-003] 马騳骉皮肉徽章 (Stage " + mCap.getStage() + ")";
            String mDetail = "化马异化 " + Math.round(mCap.getProgress())
                    + "% · 完全异化前可切下剥离并消除";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    NativeMobMechanicEngine.BIO_MADUBIAO_MEME, mTitle, mDetail, false));
        } else if (mCap != null && mCap.isFullyTransformed()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    "locked:madubiao_irreversible",
                    "[模因融合·MEME-003] 马騳骉彻底化马 (Stage 3)",
                    "已完全异化（100%），可尝试用作者之笔改写", true));
        }

        // -0.25. MEME-004 OOB-Bitter Potato Melancholy Affliction
        var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(target).orElse(null);
        if (bCap != null && !bCap.isFullyTransformed() && (bCap.isAfflicted() || bCap.getProgress() > 0.0f)) {
            String bTitle = "[模因侵蚀·MEME-004] 苦闷马铃薯抑郁 (Stage " + bCap.getStage() + ")";
            String bDetail = "抑郁异化 " + Math.round(bCap.getProgress())
                    + "% · 完全异化前可切下剥离并消除，贴用可传递苦闷侵蚀";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY, bTitle, bDetail, false));
        } else if (bCap != null && bCap.isFullyTransformed()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    "locked:bitter_potato_irreversible",
                    "[模因侵蚀·MEME-004] 苦闷马铃薯彻底抑郁 (完全异化)",
                    "已完全异化（100%），可尝试用作者之笔改写", true));
        }

        // -0.30. MEME-006 OOB-Dayun Flat 2D Morphology
        var flatCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(target).orElse(null);
        if (flatCap != null && flatCap.is2d()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    NativeMobMechanicEngine.BIO_FLAT_2D,
                    "[物理降维·MEME-006] 二维纸片态 (" + flatCap.getSurfaceMode().name() + ")",
                    "被大运拍入二次元纸片态 · 可随时切下恢复三维肉体，样本可令他人降维", false));
        }

        // -0.35. MEME-007 OOB-Impostor Cognitive Assimilation
        var impCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(target).orElse(null);
        if (impCap != null && !impCap.isFullyTransformed() && (impCap.isAfflicted() || impCap.getProgress() > 0.0f)) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    NativeMobMechanicEngine.BIO_IMPOSTOR_MIMICRY,
                    "[认知同化·MEME-007] 伪人身份错位 (Stage " + impCap.getStage() + ")",
                    "认知同化 " + Math.round(impCap.getProgress()) + "% · 满 100% 前可切下剥离救回", false));
        } else if (impCap != null && impCap.isFullyTransformed()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    "locked:impostor_irreversible",
                    "[认知同化·MEME-007] 伪人身份替代 (Stage 4)",
                    "已完全异化（100%），可尝试用作者之笔改写", true));
        }

        // 0. True Native On-Hit Mechanics (only for combat-capable mobs, never passive cows/pigs), Active Skills [G] & Biological Passives!
        String typeStr = typeId != null ? typeId.toString() : "minecraft:zombie";
        boolean combatCapable = modded || target instanceof net.minecraft.world.entity.monster.Enemy
                || target instanceof net.minecraft.world.entity.NeutralMob
                || target instanceof net.minecraft.world.entity.animal.IronGolem
                || target instanceof net.minecraft.world.entity.animal.goat.Goat
                || target instanceof net.minecraft.world.entity.monster.hoglin.Hoglin
                || target.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        PlayerMeleeSkill.appendEntries(out, target, cap);
        if (combatCapable && target instanceof Mob) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ON_HIT,
                    0,
                    typeStr,
                    "[原生攻击特质] 借用 " + target.getDisplayName().getString() + " 普攻",
                    "攻击敌人时直接代理触发该生物原生近战特效与模组 debuff",
                    cap != null && cap.hasSeveredKey("native_hit:" + typeStr)
            ));
        }

        if (cap != null) {
            for (String skill : cap.getBorrowedActiveSkills()) {
                if (skill.isEmpty() || skill.startsWith("open_grafted_ui|") || ConceptKnifeDispatcher.isAutoBundledActiveSkill(cap, skill)) continue;
                out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL, 0, transferKey(skill),
                        "[已赋予·可再切] " + NativeMobMechanicEngine.extractSkillLabel(skill),
                        "完整取回这份主动技能，保留原来的弹幕、特效和命中规则。", false));
            }
        }
        var observed = DynamicModBehaviorSniffer.collectObservedEntries(target, cap);
        String skillSpec = NativeMobMechanicEngine.detectNativeActiveSkill(target);
        // A registry fallback and a measured burst of the same projectile are one ability.
        boolean duplicateVolley = false;
        if (skillSpec.startsWith("mod_proj|")) {
            String prefix = KnifeCombatMemory.VOLLEY + "|" + skillSpec.split("\\|", 3)[1] + "|";
            duplicateVolley = observed.stream().anyMatch(entry -> entry.keyId().startsWith(prefix));
        }
        if (!skillSpec.isEmpty() && !duplicateVolley) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0,
                    skillSpec,
                    "[主动绝技·按G] " + NativeMobMechanicEngine.extractSkillLabel(skillSpec),
                    SkillAssessment.breath(skillSpec) ? SkillAssessment.describe(skillSpec) : "按 [G] 释放。可用行为依来源与载体而定。",
                    cap != null && (cap.hasSeveredKey("active_skill:" + skillSpec)
                            || SkillAssessment.originalBreath(skillSpec,target)
                            && NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(target,"dragon_breath|iceandfire:"))
            ));
        }

        String secondarySkill = NativeMobMechanicEngine.detectSecondaryActiveSkill(target);
        if (!secondarySkill.isEmpty()) {
            String secDetail = secondarySkill.startsWith("wither_storm_tractor|")
                    ? "贴于自身或武器按 [G] 释放真实牵引光束拉扯视野内实体！"
                    : "切下贴于自身或武器后，按 [G] 释放第二真实本源绝技！";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0,
                    secondarySkill,
                    "[专属绝技·按G] " + NativeMobMechanicEngine.extractSkillLabel(secondarySkill),
                    secDetail,
                    cap != null && cap.hasSeveredKey("active_skill:" + secondarySkill)
            ));
        }

        // Dynamic Combat-Sniffed Unknown-Mod Behaviors (projectiles, summons, debuffs actually used in battle!)
        out.addAll(observed);

        String factionKey = NativeMobMechanicEngine.detectFactionKey(target);
        if (!factionKey.isEmpty()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_FACTION_AFFINITY,
                    0,
                    factionKey,
                    NativeMobMechanicEngine.describeFactionTitle(factionKey),
                    "贴于自身或防具后，整个同阵营怪物不再主动攻击你！",
                    cap != null && cap.hasSeveredKey("faction:" + factionKey)
            ));
        }

        for (String passiveSpec : NativeMobMechanicEngine.detectBioPassives(target)) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE,
                    0,
                    passiveSpec,
                    NativeMobMechanicEngine.describeBioPassiveTitle(passiveSpec),
                    NativeMobMechanicEngine.describeBioPassiveDetail(passiveSpec),
                    cap != null && cap.hasSeveredKey("bio:" + passiveSpec)
            ));
        }

        // Physical Rules #10-#15 universal entity traits
        out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                EntityConceptRulesHandler.BIO_SCALE,
                "[体型法则 #10] 物理体型尺度 (Physical Scale)",
                "切下后夺取对方体型纸并缩放自身（如巨人→微小，猪→巨人），贴给任意生物真放大/缩小碰撞箱与步高！",
                cap != null && cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SCALE)
        ));
        if (target instanceof Mob || target instanceof Player) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    EntityConceptRulesHandler.BIO_HOSTILITY,
                    "[仇恨法则 #11] 敌意与仇恨磁铁 (Hostility)",
                    "切下令其永远温顺不再索敌（对玩家施加虚弱安抚）；获得的「敌意与仇恨磁铁」纸贴给任意生物可引爆群怪/BOSS互相残杀！",
                    cap != null && cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_HOSTILITY)
            ));
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    EntityConceptRulesHandler.BIO_VOICE,
                    "[声学法则 #13] 特色生物鸣叫 (Signature Voice)",
                    "切下令目标彻底静音；获得的「声音纸」可贴自身(按G主动发声)/贴生物替换叫声/点方块做声音陷阱/贴物品右键或攻击发声！",
                    cap != null && cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE)
            ));
            boolean hasEquip = false;
            for (EquipmentSlot s : EquipmentSlot.values()) {
                if (!target.getItemBySlot(s).isEmpty()) {
                    hasEquip = true;
                    break;
                }
            }
            if (hasEquip || (cap != null && cap.hasSeveredKey("rule:drop_lock"))) {
                out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                        EntityConceptRulesHandler.BIO_FORCE_DROP,
                        "[掉落法则 #15] 装备不掉落锁定 (Keep Gear)",
                        "切下破除该目标的装备保护锁使其死后爆出穿戴装备；得到的「死亡不掉落法则」纸可贴身保物！",
                        cap != null && cap.hasSeveredKey("rule:drop_lock")
                ));
            }
        }
        out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS,
                "[声学法则 #13] 脚步震动声源 (Footstep Vibration)",
                "切下令目标彻底失去脚步声与幽匿震动（静音潜行）；得到的「脚步震动声源」纸贴给方块/生物制造声源，贴回自身恢复脚步声！",
                cap != null && cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS)
        ));

        // 1. Evidence-gated Mod Mechanic Laws (never blindly stamp fake parasite/colony templates onto every modded boss!)
        boolean isWs = ModEntityDeepInspector.isWitherStorm(target);
        float detectedCap = ModEntityDeepInspector.probeDamageCap(target);
        boolean capAlready = cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP);
        if (bioHorde || isTitan || ModEntityDeepInspector.hasRealDamageCapOrInvuln(target) || capAlready) {
            String capTitle = isWs ? "[凋灵风暴] 命令方块核心无敌护盾" : "[" + arch + "] 锁伤上限与适应减伤";
            String capDetail;
            if (isWs) {
                capDetail = "切下击穿 4~7 阶段命令方块绝对无敌与无敌帧；贴用获得 15% 锁伤+渐进适应";
            } else if (detectedCap > 0.0f) {
                capDetail = String.format(Locale.ROOT, "检测到真实单次锁伤上限 %.1f；切下直接击穿锁血，贴用获得 15%% 锁伤+适应", detectedCap);
            } else {
                capDetail = "切下即击穿单次锁血/适应减伤；贴用获得 15% 锁伤+渐进适应";
            }
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC,
                    ISeveredCapability.TRAIT_DAMAGE_CAP,
                    "damage_cap",
                    capTitle,
                    capDetail,
                    capAlready
            ));
        }

        boolean trueDmgAlready = cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_TRUE_DAMAGE);
        if (bioHorde || isTitan || ModEntityDeepInspector.hasRealTrueDamage(target) || trueDmgAlready) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC,
                    ISeveredCapability.TRAIT_TRUE_DAMAGE,
                    "true_damage",
                    "[" + arch + "] 穿甲重击与真实伤害",
                    "切下压制超高穿甲伤害；贴用攻击附带 10% 最大生命穿透",
                    trueDmgAlready
            ));
        }

        String sigInfect = ModEntityDeepInspector.findMatchedSignatureEffect(target);
        String infectId = bioHorde ? findModInfectionEffect(target) : sigInfect;
        if (infectId.isEmpty() && (target instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || target instanceof net.minecraft.world.entity.monster.WitherSkeleton)) {
            infectId = "minecraft:wither";
        }
        boolean infectAlready = cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA);
        if (!infectId.isEmpty() || infectAlready) {
            String resolvedId = infectId;
            ResourceLocation effRl = resolvedId.isEmpty() ? null : ResourceLocation.tryParse(resolvedId);
            MobEffect eff = effRl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(effRl) : null;
            String effName = eff != null ? eff.getDisplayName().getString() : (resolvedId.isEmpty() ? "感染效果" : resolvedId);
            String infectTitle;
            String infectDetail;
            if (bioHorde) {
                infectTitle = "[" + arch + "] 寄群感染与转化法则";
                infectDetail = "禁止传播/寄生转化；贴用自带「" + effName + "」传染光环";
            } else if (isWs) {
                infectTitle = "[凋灵风暴] 凋零腐败瘟疫光环";
                infectDetail = "切下净化附近「" + effName + "」传播；贴用攻击/光环附加「" + effName + "」";
            } else {
                infectTitle = "[" + arch + "] 「" + effName + "」侵蚀法则";
                infectDetail = "切下屏蔽模组「" + effName + "」侵蚀；贴用攻击/光环附带此真实减益";
            }
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC,
                    ISeveredCapability.TRAIT_INFECTION_AURA,
                    resolvedId,
                    infectTitle,
                    infectDetail,
                    infectAlready
            ));
        }

        boolean rebirthAlready = cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_REBIRTH_SUMMON);
        if (bioHorde || isTitan || ModEntityDeepInspector.hasRealSummonOrRebirth(target) || rebirthAlready) {
            String rebirthTitle = isWs ? "[凋灵风暴] 假死复苏与共生体召唤"
                    : (bioHorde ? "[" + arch + "] 死后分裂与召唤增援" : "[" + arch + "] 增援召唤与阶段复生");
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC,
                    ISeveredCapability.TRAIT_REBIRTH_SUMMON,
                    "rebirth_summon",
                    rebirthTitle,
                    "禁止爆子体/增援召唤；贴用获得一次致命蜕壳重生保命",
                    rebirthAlready
            ));
        }

        boolean regenAlready = cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_REGEN_COLONY);
        if (bioHorde || hasColonyTag || ModEntityDeepInspector.hasRealNatureRegenOrShield(target) || regenAlready) {
            String regenTitle = bioHorde ? "[" + arch + "] 母体再生与进化护盾" : "[" + arch + "] 战斗自愈与护盾再生";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC,
                    ISeveredCapability.TRAIT_REGEN_COLONY,
                    "regen_colony",
                    regenTitle,
                    "剥除自愈/母体光环并清护盾；贴用获得持续再生与吸收护盾",
                    regenAlready
            ));
        }

        // 2. Dynamic Modded Attributes (non-minecraft, up to 6)
        int attrCount = 0;
        for (Map.Entry<net.minecraft.resources.ResourceKey<Attribute>, Attribute> entry : net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.entrySet()) {
            if (attrCount >= 6) {
                break;
            }
            ResourceLocation id = entry.getKey().location();
            if ("minecraft".equals(id.getNamespace())) {
                continue;
            }
            Attribute attr = entry.getValue();
            if (attr == null || !target.getAttributes().hasAttribute(com.abovethememe.port.Port.attribute(attr))) {
                continue;
            }
            double val = target.getAttributeValue(com.abovethememe.port.Port.attribute(attr));
            boolean already = cap != null && cap.hasSeveredKey("attr:" + id);
            if (val > 0.001 || already) {
                String attrName = net.minecraft.network.chat.Component.translatable(attr.getDescriptionId()).getString();
                out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_MOD_ATTRIBUTE,
                        0,
                        id.toString(),
                        "[模组属性] " + attrName,
                        String.format(Locale.ROOT, "当前值 %.2f（切下归零并永久窃取）", val),
                        already
                ));
                attrCount++;
            }
        }

        // 3. Dynamic Modded AI Goals across ALL GoalSelectors & Brain behaviors (up to 8)
        if (target instanceof Mob mob) {
            Set<String> seenGoalClasses = new HashSet<>();
            for (GoalSelector selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
                collectGoalsFromSelector(selector, cap, seenGoalClasses, out, 8);
            }
            collectBrainBehaviors(mob, cap, seenGoalClasses, out, 8);
        }

        // 4. Deep Live SynchedEntityData States + Universal Custom Mod NBT Fields
        if (modded) {
            int stateCount = 0;
            for (ModEntityDeepInspector.SynchedEntry se : ModEntityDeepInspector.inspectSynchedData(target, cap)) {
                if (stateCount >= 8) {
                    break;
                }
                boolean already = cap != null && cap.hasSeveredKey(se.key());
                out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT,
                        0,
                        se.key(),
                        "[真实状态] " + se.label(),
                        "当前值: " + se.valueStr() + "（切下实时剥离/归零，贴用转化为护盾/进化/充能）",
                        already
                ));
                stateCount++;
            }
        }
        int nbtCount = 0;
        for (String key : collectInterestingNbtKeys(target, modded ? nbtSnapshot : null, modded)) {
            if (nbtCount >= 8) {
                break;
            }
            String valStr = formatNbtValue(modded ? nbtSnapshot : null, target.getPersistentData(), key);
            boolean already = cap != null && cap.hasSeveredKey("nbt:" + key);
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT,
                    0,
                    key,
                    "[模组数据] " + key,
                    "当前值: " + valStr + "（切下压制并智能转化为增益/进化/法术）",
                    already
            ));
            nbtCount++;
        }

        return out;
    }

    private static void collectGoalsFromSelector(GoalSelector selector, @Nullable ISeveredCapability cap,
                                                 Set<String> seenClasses,
                                                 List<OpenTraitSeverScreenPacket.TraitEntry> out, int limit) {
        long existingCount = out.stream().filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL).count();
        if (existingCount >= limit) {
            return;
        }
        List<WrappedGoal> snapshot;
        try {
            snapshot = new ArrayList<>(selector.getAvailableGoals());
        } catch (Throwable t) {
            return;
        }
        for (WrappedGoal wg : snapshot) {
            if (existingCount >= limit) {
                break;
            }
            if (wg == null || wg.getGoal() == null) {
                continue;
            }
            String className = wg.getGoal().getClass().getName();
            if (className.startsWith("net.minecraft.") || className.startsWith("com.abovethememe.")) {
                continue;
            }
            String simple = extractReadableGoalSimpleName(wg.getGoal().getClass(), className);
            String goalProbe = (simple + " " + className).toLowerCase(Locale.ROOT);
            if (isAmbientOrBasicAiGoal(goalProbe)) {
                continue;
            }
            if (!seenClasses.add(className)) {
                continue;
            }
            String label = classifyGoalLabel(simple);
            boolean already = cap != null && cap.hasSeveredKey("goal:" + className);
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL,
                    0,
                    className,
                    "[技能AI] " + label + " (" + simple + ")",
                    "剥离此技能 AI。可识别的弹幕、招式及部分原生近战回调可制成战技纸。",
                    already
            ));
            existingCount++;
        }
    }

    private static void collectBrainBehaviors(Mob mob, @Nullable ISeveredCapability cap,
                                              Set<String> seenClasses,
                                              List<OpenTraitSeverScreenPacket.TraitEntry> out, int limit) {
        long existingCount = out.stream().filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL).count();
        if (existingCount >= limit) {
            return;
        }
        for (String className : ModEntityDeepInspector.collectBrainBehaviorClassNames(mob)) {
            if (existingCount >= limit) {
                break;
            }
            if (className == null || className.isEmpty()
                    || className.startsWith("net.minecraft.") || className.startsWith("com.abovethememe.")) {
                continue;
            }
            int lastDot = className.lastIndexOf('.');
            String tail = lastDot >= 0 ? className.substring(lastDot + 1) : className;
            int dollar = tail.indexOf('$');
            String simple = dollar >= 0 && dollar + 1 < tail.length() ? tail.substring(dollar + 1) : tail;
            String probe = (simple + " " + className).toLowerCase(Locale.ROOT);
            if (isAmbientOrBasicAiGoal(probe) || !seenClasses.add(className)) {
                continue;
            }
            String label = classifyGoalLabel(simple);
            boolean already = cap != null && cap.hasSeveredKey("goal:" + className);
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL,
                    0,
                    className,
                    "[技能AI] " + label + " (" + simple + ")",
                    "物理剥离此技能AI使目标失能；若对应真实可释放的弹幕或原生招式则同时析出战技纸。",
                    already
            ));
            existingCount++;
        }
    }

    private static boolean isAmbientOrBasicAiGoal(String lower) {
        return lower.contains("float") || lower.contains("swim") || lower.contains("stroll")
                || lower.contains("wander") || lower.contains("randomlook") || lower.contains("lookat")
                || lower.contains("panic") || lower.contains("breed") || lower.contains("tempt")
                || lower.contains("followparent") || lower.contains("followowner")
                || lower.contains("avoidentity") || lower.contains("hurtbytarget")
                || lower.contains("nearestattackabletarget") || lower.contains("restrictsun");
    }

    private static String extractReadableGoalSimpleName(Class<?> goalClass, String fullName) {
        String simple = goalClass.getSimpleName();
        if (!simple.isEmpty()) {
            return simple;
        }
        Class<?> sup = goalClass.getSuperclass();
        if (sup != null && sup != Object.class && !sup.getSimpleName().isEmpty()
                && !"Goal".equals(sup.getSimpleName())) {
            return sup.getSimpleName();
        }
        int lastDot = fullName.lastIndexOf('.');
        String tail = lastDot >= 0 ? fullName.substring(lastDot + 1) : fullName;
        int dollar = tail.indexOf('$');
        return dollar >= 0 && dollar + 1 < tail.length() ? tail.substring(dollar + 1) : tail;
    }

    public static String classifyGoalLabel(String className) {
        String lower = className.toLowerCase(Locale.ROOT);
        if (lower.contains("tractor") || lower.contains("pull") || lower.contains("absorb")) {
            return "牵引捕获";
        }
        if (lower.contains("cluster") || lower.contains("devour") || lower.contains("consume") || lower.contains("eat")) {
            return "地形吞噬";
        }
        if (lower.contains("skull") || lower.contains("fireball") || lower.contains("missile") || lower.contains("bullet")) {
            return "弹幕轰炸";
        }
        if (lower.contains("laser") || lower.contains("beam") || lower.contains("ray")) {
            return "聚能射线";
        }
        if (lower.contains("vortex") || lower.contains("spell") || lower.contains("magic") || lower.contains("breath")) {
            return "首领秘法";
        }
        if (lower.contains("smash") || lower.contains("stomp") || lower.contains("slam") || lower.contains("earthquake")) {
            return "震地重击";
        }
        if (lower.contains("teleport") || lower.contains("blink")) {
            return "瞬移奇袭";
        }
        if (lower.contains("swell") || lower.contains("explod") || lower.contains("deton")) {
            return "蓄爆自爆";
        }
        if (lower.contains("leap") || lower.contains("jump") || lower.contains("pounce") || lower.contains("charge") || lower.contains("dash")) {
            return "飞扑突袭";
        }
        if (lower.contains("buff") || lower.contains("ally") || lower.contains("call") || lower.contains("roar")) {
            return "群体强化/呼唤";
        }
        if (lower.contains("ranged") || lower.contains("acid") || lower.contains("spit") || lower.contains("shoot")
                || lower.contains("proj")) {
            return "远程喷吐/射线";
        }
        if (lower.contains("grab") || lower.contains("throw") || lower.contains("drop")) {
            return "抓取摔投";
        }
        if (lower.contains("summon") || lower.contains("spawn")) {
            return "召唤随从";
        }
        if (lower.contains("break") || lower.contains("blow") || lower.contains("grief")) {
            return "破坏/吞噬";
        }
        return "专属战技";
    }

    public static String mapGoalToActiveSkillSpec(@Nullable LivingEntity target, String goalClassName, String simpleName) {
        if (target == null || goalClassName == null || goalClassName.isEmpty()) {
            return "";
        }
        ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (typeId == null) {
            return "";
        }
        String typeStr = typeId.toString();
        String ns = typeId.getNamespace();
        String lower = goalClassName.toLowerCase(Locale.ROOT);
        String shortLabel = (simpleName == null || simpleName.isEmpty()) ? classifyGoalLabel(lower) : simpleName;

        boolean isWitherStorm = ModEntityDeepInspector.isWitherStorm(target);
        if (isWitherStorm) {
            if (lower.contains("tractor") || lower.contains("pull")) {
                return "wither_storm_tractor|" + typeStr + "|牵引光束:" + shortLabel;
            }
            if (lower.contains("cluster") || lower.contains("devour")) {
                return "wither_storm_devour|" + typeStr + "|地形吞噬:" + shortLabel;
            }
        }

        if (lower.contains("nearestattackabletarget") || lower.contains("hurtbytarget")
                || lower.contains("targetselector")) {
            return "";
        }

        boolean isNonProjSpecial = lower.contains("tractor") || lower.contains("cluster") || lower.contains("devour")
                || lower.contains("teleport") || lower.contains("blink")
                || lower.contains("swell") || lower.contains("explod") || lower.contains("deton")
                || lower.contains("summon") || lower.contains("spawn")
                || lower.contains("grab") || lower.contains("pull")
                || lower.contains("break") || lower.contains("grief") || lower.contains("consume")
                || lower.contains("buff") || lower.contains("ally") || lower.contains("call");

        if (!isNonProjSpecial && !"minecraft".equals(ns) && !com.abovethememe.AboveTheMemeMod.MOD_ID.equals(ns)
                && !goalClassName.startsWith("com.abovethememe.")) {
            ResourceLocation goalAtk = RealModVfxSkillEngine.discoverGoalAttackEntity(goalClassName, ns);
            if (goalAtk != null) {
                return "mod_vfx_entity|" + goalAtk + "|真技:" + shortLabel;
            }
        }

        boolean isCombatOrAttackGoal = "iceandfire".equals(ns)
                || lower.contains("attack") || lower.contains("combat") || lower.contains("melee")
                || lower.contains("strike") || lower.contains("slash") || lower.contains("cleave")
                || lower.contains("breath") || lower.contains("fire") || lower.contains("ice")
                || lower.contains("lightning") || lower.contains("shoot") || lower.contains("cast")
                || lower.contains("spell") || lower.contains("laser") || lower.contains("beam")
                || lower.contains("ranged") || lower.contains("magic") || lower.contains("ability")
                || lower.contains("skill") || lower.contains("charge") || lower.contains("vortex")
                || lower.contains("smash") || lower.contains("stomp") || lower.contains("slam")
                || lower.contains("roar") || lower.contains("howl") || lower.contains("throw")
                || lower.contains("drop") || lower.contains("bite") || lower.contains("blow")
                || lower.contains("leap") || lower.contains("pounce") || lower.contains("rush")
                || lower.contains("spin") || lower.contains("shock") || lower.contains("wave")
                || lower.contains("spit") || lower.contains("acid") || lower.contains("bomb");
        if (!isNonProjSpecial && isCombatOrAttackGoal
                && (RealModVfxSkillEngine.hasSignatureModVfx(typeId) || RealModVfxSkillEngine.hasAutoModVfx(target))) {
            if ("iceandfire".equals(ns) && typeId.getPath().toLowerCase(Locale.ROOT).endsWith("_dragon") && lower.contains("breath")) {
                return "dragon_breath|" + typeStr + "|真龙吐息:" + shortLabel;
            }
            return "mod_vfx|" + typeStr + "|真技:" + shortLabel;
        }

        boolean isRangedGoal = lower.contains("skull") || lower.contains("fireball") || lower.contains("missile")
                || lower.contains("bullet") || lower.contains("laser") || lower.contains("beam")
                || lower.contains("ranged") || lower.contains("acid") || lower.contains("spit")
                || lower.contains("shoot") || lower.contains("breath") || lower.contains("proj");
        if (isRangedGoal) {
            if (target instanceof net.minecraft.world.entity.monster.RangedAttackMob) {
                return "ranged|" + typeStr + "|远程弹幕:" + shortLabel;
            }
            if (!"minecraft".equals(ns) && !com.abovethememe.AboveTheMemeMod.MOD_ID.equals(ns)) {
                List<String> observedProjs = DynamicModBehaviorSniffer.getObservedProjectilesFor(target);
                if (!observedProjs.isEmpty()) {
                    return "mod_proj|" + observedProjs.get(0) + "|实测弹幕:" + shortLabel;
                }
                ResourceLocation proj = ModEntityDeepInspector.findBestEntityProjectile(target);
                if (proj != null) {
                    return "mod_proj|" + proj + "|模组弹幕:" + shortLabel;
                }
            }
            return "";
        }

        if (lower.contains("teleport") || lower.contains("blink")) {
            return "enderman_tp|" + typeStr + "|空间瞬移:" + shortLabel;
        }
        if (lower.contains("swell") || lower.contains("explod") || lower.contains("deton")) {
            return "creeper_blast|" + typeStr + "|蓄爆冲击:" + shortLabel;
        }
        if (lower.contains("ram")) {
            return "ram_charge|" + typeStr + "|飞扑猛击:" + shortLabel;
        }
        if (lower.contains("roar")) {
            return "ravager_roar|" + typeStr + "|战吼震荡:" + shortLabel;
        }
        if (lower.contains("summon") || lower.contains("spawn")) {
            net.minecraft.nbt.ListTag summons = target.getPersistentData().getList(
                    DynamicModBehaviorSniffer.TAG_OBS_SUMMON, Tag.TAG_STRING);
            for (int i = 0; i < summons.size(); i++) {
                String minionId = summons.getString(i);
                if (!minionId.isEmpty() && !minionId.equals(typeStr)
                        && !NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(minionId)) {
                    return "summon_ally|" + minionId + "|召唤仆从:" + shortLabel;
                }
            }
            return "";
        }
        return "";
    }

    public static String resolveLegacyModGoalSpec(String skillKey, String label) {
        return "";
    }

    public static boolean severModMechanic(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                           int traitBit, String keyId, @Nullable ServerPlayer receiver) {
        if (traitBit == 0 || cap.hasSeveredTrait(traitBit)) {
            return false;
        }
        cap.addSeveredTrait(traitBit);
        if (traitBit == ISeveredCapability.TRAIT_DAMAGE_CAP) {
            cap.setBypassDamageCapUntilTick(level.getGameTime() + 40);
            target.invulnerableTime = 0;
        } else if (traitBit == ISeveredCapability.TRAIT_REGEN_COLONY) {
            var saved = EntityReturn.remember(target, "core:" + traitBit);
            saved.putFloat("absorption", target.getAbsorptionAmount());
            for (String field : EntityReturn.COLONY) if (target.getPersistentData().contains(field))
                saved.put(field, target.getPersistentData().get(field).copy());
            target.setAbsorptionAmount(0.0f);
            target.getPersistentData().remove("srpsystem:colony");
            target.getPersistentData().remove("srp_colony");
            target.getPersistentData().remove("Colony");
        }
        String resolvedKey = keyId == null ? "" : keyId;
        if (traitBit == ISeveredCapability.TRAIT_INFECTION_AURA && resolvedKey.isEmpty()) {
            resolvedKey = isParasiteOrFungalOrSculk(target)
                    ? findModInfectionEffect(target)
                    : ModEntityDeepInspector.findMatchedSignatureEffect(target);
        }
        ItemStack paper = JsonTraitPaperItem.createModMechanicPaper(traitBit, resolvedKey, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, EntityReturn.core(paper, target, traitBit));
        emitSeverParticles(level, target);
        return true;
    }

    static void restoreAttribute(LivingEntity target, String attribute) {
        ResourceLocation id = ResourceLocation.tryParse(attribute);
        if (id == null) return;
        Attribute attr = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(id);
        if (attr == null) return;
        var inst = target.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr));
        UUID cut = UUID.nameUUIDFromBytes(("abovethememe:sever_mod_attr:" + id).getBytes(StandardCharsets.UTF_8));
        if (inst != null) Port.removeModifier(inst, cut);
    }

    static void restoreBody(LivingEntity target, String key, CompoundTag data) {
        if (key.equals("bio:" + NativeMobMechanicEngine.BIO_ENDERMAN_CARRY) && data.contains("carried")
                && target instanceof net.minecraft.world.entity.monster.EnderMan em && em.getCarriedBlock() == null) {
            em.setCarriedBlock(net.minecraft.nbt.NbtUtils.readBlockState(
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), data.getCompound("carried")));
        } else if (key.equals("bio:" + NativeMobMechanicEngine.BIO_VILLAGER_TRADE) && data.contains("trades")
                && target instanceof net.minecraft.world.item.trading.Merchant merchant) {
            var offers = Port.offers(data.getCompound("trades"));
            merchant.getOffers().addAll(0, offers);
        } else if (key.equals(EntityConceptRulesHandler.KEY_SEVERED_INVULN) && data.contains("invulnerable")) {
            target.setInvulnerable(data.getBoolean("invulnerable"));
        } else if (key.equals(EntityConceptRulesHandler.KEY_SEVERED_DEFENSE) && data.contains("absorption")) {
            target.setAbsorptionAmount(Math.max(target.getAbsorptionAmount(), data.getFloat("absorption")));
        } else if (key.equals("bio:" + EntityConceptRulesHandler.BIO_HOSTILITY) && data.getBoolean("weakened")) {
            var weakness = target.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
            if (weakness != null && weakness.getAmplifier() == 1 && weakness.getDuration() <= 600)
                target.removeEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
        }
    }

    public static boolean severModAttribute(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                            String attrIdStr, @Nullable ServerPlayer receiver) {
        ResourceLocation id = ResourceLocation.tryParse(attrIdStr);
        if (id == null || "minecraft".equals(id.getNamespace())) {
            return false;
        }
        Attribute attr = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(id);
        if (attr == null || !target.getAttributes().hasAttribute(com.abovethememe.port.Port.attribute(attr))) {
            return false;
        }
        String key = "attr:" + id;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        AttributeInstance inst = target.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr));
        if (inst == null) {
            return false;
        }
        double val = inst.getValue();
        UUID modUuid = UUID.nameUUIDFromBytes(("abovethememe:sever_mod_attr:" + id).getBytes(StandardCharsets.UTF_8));
        if (Port.getModifier(inst, modUuid) == null) {
            inst.addTransientModifier(Port.modifier(modUuid, "Severed Mod Attribute", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        cap.addSeveredKey(key);
        String attrName = net.minecraft.network.chat.Component.translatable(attr.getDescriptionId()).getString();
        ItemStack paper = JsonTraitPaperItem.createModAttributePaper(id.toString(), Math.max(0.1, val), attrName, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean severModAiGoal(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                         String goalClassName, @Nullable ServerPlayer receiver) {
        if (!(target instanceof Mob mob) || goalClassName == null || goalClassName.isEmpty()) {
            return false;
        }
        String key = "goal:" + goalClassName;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        int dot = goalClassName.lastIndexOf('.');
        String rawTail = dot >= 0 ? goalClassName.substring(dot + 1) : goalClassName;
        int dollar = rawTail.indexOf('$');
        String simple = dollar >= 0 && dollar + 1 < rawTail.length() ? rawTail.substring(dollar + 1) : rawTail;
        // Inspect the actual registered callback while it is still attached to the donor.
        String skillSpec = mapGoalToActiveSkillSpec(target, goalClassName, simple);
        if (skillSpec.isEmpty()) skillSpec = NativeGoalInheritance.capture(mob, goalClassName, simple);
        if (!stripGoalClassFromMob(mob, goalClassName)) return false;
        cap.addSeveredKey(key);
        if (!skillSpec.isEmpty()) {
            ItemStack paper = JsonTraitPaperItem.createNativeSkillPaper(skillSpec, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        } else if (receiver != null) {
            ConceptSight.tell(receiver, Component.literal("✦ 已物理剥离技能AI：" + simple)
                    .withStyle(ChatFormatting.AQUA), true);
        }
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean stripGoalClassFromMob(Mob mob, String goalClassName) {
        boolean removed = false;
        for (GoalSelector selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
            removed |= stripFromSelector(mob, selector, goalClassName);
        }
        removed |= stripBrainBehavior(mob, goalClassName);
        return removed;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean stripBrainBehavior(Mob mob, String behaviorClassName) {
        if (mob == null || behaviorClassName == null || behaviorClassName.isEmpty()) {
            return false;
        }
        Brain<?> brain;
        try {
            brain = mob.getBrain();
        } catch (Throwable t) {
            return false;
        }
        if (brain == null) {
            return false;
        }
        boolean removed = false;
        for (Field f : Brain.class.getDeclaredFields()) {
            if (!Map.class.isAssignableFrom(f.getType())) {
                continue;
            }
            try {
                f.setAccessible(true);
                Object val = f.get(brain);
                if (!(val instanceof Map<?, ?> outer)) {
                    continue;
                }
                for (Object outerVal : outer.values()) {
                    if (outerVal instanceof Map<?, ?> inner) {
                        for (Object innerVal : inner.values()) {
                            if (innerVal instanceof java.util.Collection<?> col) {
                                removed |= removeBehaviorFromCollection(mob, col, behaviorClassName);
                            }
                        }
                    } else if (outerVal instanceof java.util.Collection<?> col) {
                        removed |= removeBehaviorFromCollection(mob, col, behaviorClassName);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return removed;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean removeBehaviorFromCollection(Mob mob, java.util.Collection<?> col, String behaviorClassName) {
        boolean removed = false;
        var it = col.iterator();
        while (it.hasNext()) {
            Object elem = it.next();
            if (elem != null && behaviorClassName.equals(elem.getClass().getName())) {
                if (elem instanceof BehaviorControl bc && mob.level() instanceof ServerLevel sl) {
                    try {
                        bc.doStop(sl, mob, sl.getGameTime());
                    } catch (Throwable ignored) {
                    }
                }
                try {
                    it.remove();
                    rememberGoal(mob, "goal:" + behaviorClassName, () -> {
                        if (!col.contains(elem)) ((java.util.Collection) col).add(elem);
                    });
                    removed = true;
                } catch (UnsupportedOperationException ignored) {
                }
            }
        }
        return removed;
    }

    private static void rememberGoal(Mob mob, String key, Runnable undo) {
        var cap = com.abovethememe.capability.sever.SeveredCapabilityProvider.get(mob).orElse(null);
        if (cap instanceof com.abovethememe.capability.sever.SeveredCapabilityImpl actual)
            actual.rememberCutGoal(key, undo);
    }

    static void rememberGoal(Mob mob, String key, GoalSelector selector, WrappedGoal goal) {
        rememberGoal(mob, key, () -> {
            if (selector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() == goal.getGoal()))
                selector.addGoal(goal.getPriority(), goal.getGoal());
        });
    }

    private static boolean stripFromSelector(Mob mob, GoalSelector selector, String goalClassName) {
        boolean removed = false;
        List<WrappedGoal> snapshot;
        try {
            snapshot = new ArrayList<>(selector.getAvailableGoals());
        } catch (Throwable t) {
            return false;
        }
        for (WrappedGoal wg : snapshot) {
            if (wg != null && wg.getGoal() != null && goalClassName.equals(wg.getGoal().getClass().getName())) {
                try {
                    wg.stop();
                    selector.removeGoal(wg.getGoal());
                    rememberGoal(mob, "goal:" + goalClassName, selector, wg);
                    removed = true;
                } catch (Throwable ignored) {
                }
            }
        }
        return removed;
    }

    public static boolean severModNbtKey(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                         String nbtKey, @Nullable ServerPlayer receiver) {
        if (nbtKey == null || nbtKey.isEmpty()) {
            return false;
        }
        if (nbtKey.startsWith("synched:")) {
            if (cap.hasSeveredKey(nbtKey)) {
                return false;
            }
            double numericVal = ModEntityDeepInspector.readSynchedNumericValue(target, nbtKey);
            Tag rawSynchedTag = ModEntityDeepInspector.readSynchedRawTag(target, nbtKey);
            if (!ModEntityDeepInspector.suppressSynchedField(target, nbtKey)) {
                return false;
            }
            if (rawSynchedTag != null) EntityReturn.remember(target, nbtKey).put("raw", rawSynchedTag.copy());
            cap.addSeveredKey(nbtKey);
            ResourceLocation srcTypeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
            String srcNs = srcTypeId != null ? srcTypeId.getNamespace() : "minecraft";
            ItemStack paper = JsonTraitPaperItem.createModNbtPaper(
                    nbtKey, numericVal, target.getDisplayName().getString(), rawSynchedTag, srcNs);
            giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, nbtKey));
            emitSeverParticles(level, target);
            return true;
        }
        String key = "nbt:" + nbtKey;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        CompoundTag snap = snapshotSafeNbt(target);
        Tag rawTag = findTagByPath(target.getPersistentData(), nbtKey);
        if (rawTag == null) {
            rawTag = findTagByPath(snap, nbtKey);
        }
        double numericVal = extractNumericValue(snap, target.getPersistentData(), nbtKey);
        // Safely zero/clear from PersistentData ONLY (never call entity.load()) + suppress matching mod fields reflectively
        if (rawTag != null) {
            var saved = EntityReturn.remember(target, key);
            saved.put("raw", rawTag.copy());
            saved.putBoolean("direct", target.getPersistentData().contains(nbtKey));
            saved.putBoolean("persistent", findTagByPath(target.getPersistentData(), nbtKey) != null);
        }
        suppressPersistentTagByPath(target.getPersistentData(), nbtKey);
        String leafKey = nbtKey.contains(".") ? nbtKey.substring(nbtKey.lastIndexOf('.') + 1) : nbtKey;
        ModEntityDeepInspector.tryReflectivelySuppressNbtField(target, leafKey);
        cap.addSeveredKey(key);
        ResourceLocation srcTypeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String srcNs = srcTypeId != null ? srcTypeId.getNamespace() : "minecraft";
        ItemStack paper = JsonTraitPaperItem.createModNbtPaper(
                nbtKey, numericVal, target.getDisplayName().getString(), rawTag, srcNs);
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean severNativeOnHit(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                           String entityTypeId, @Nullable ServerPlayer receiver) {
        if (!(target instanceof Mob) || entityTypeId == null || entityTypeId.isEmpty()
                || !entityTypeId.equals(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType())))) {
            return false;
        }
        String key = "native_hit:" + entityTypeId;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        cap.addSeveredKey(key);
        ItemStack paper = JsonTraitPaperItem.createNativeOnHitPaper(entityTypeId, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        emitSeverParticles(level, target);
        return true;
    }

    // Do not accept a serialized skill from the client. Resolve against live server state
    // even when the screen was opened before another player moved the ability.
    static String transferKey(String spec) {
        return "transfer_skill|" + java.util.UUID.nameUUIDFromBytes(spec.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static boolean severNativeActiveSkill(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                                 String skillSpec, @Nullable ServerPlayer receiver) {
        if (skillSpec == null || skillSpec.isEmpty()) {
            return false;
        }
        if (SkillAssessment.breath(skillSpec) && (!SkillAssessment.ready(skillSpec)
                || !skillSpec.equals(NativeMobMechanicEngine.detectNativeActiveSkill(target))
                || NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(target,"dragon_breath|iceandfire:"))) return false;
        if (skillSpec.startsWith("ranged|") && !NativeRangedAttack.canCut(target, skillSpec)) return false;
        if (skillSpec.startsWith("transfer_skill|")) {
            for (String skill : List.copyOf(cap.getBorrowedActiveSkills())) {
                if (skill.startsWith("open_grafted_ui|") || !skillSpec.equals(transferKey(skill)) || ConceptKnifeDispatcher.isAutoBundledActiveSkill(cap, skill)) continue;
                ItemStack paper = JsonTraitPaperItem.createNativeSkillPaper(skill, target.getDisplayName().getString());
                if (paper.isEmpty()) return false;
                cap.removeBorrowedActiveSkill(skill);
                com.abovethememe.capability.sever.SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
                giveOrDrop(level, target, receiver, paper);
                emitSeverParticles(level, target);
                return true;
            }
            return false;
        }
        String key = "active_skill:" + skillSpec;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        String capturedSpec = skillSpec.startsWith(PlayerMeleeSkill.TYPE + "|")
                ? PlayerMeleeSkill.freeze(target, cap, skillSpec)
                : skillSpec.startsWith("ranged|") ? NativeRangedAttack.freeze(target, skillSpec)
                : KnifeCombatMemory.freezeSkill(target, skillSpec);
        if (capturedSpec.isEmpty()) return false;
        cap.addSeveredKey(key);
        if (skillSpec.startsWith("wither_storm_tractor|")) {
            EntityReturn.remember(target, key).putBoolean("linked", !cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR));
            cap.addSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR);
        }
        if (target instanceof Mob mob) {
            stripNativeSkillGoals(mob, skillSpec);
        }
        ItemStack paper = JsonTraitPaperItem.createNativeSkillPaper(capturedSpec, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        emitSeverParticles(level, target);
        return true;
    }

    public static void reenforceSeveredMobGoals(Mob mob, ISeveredCapability cap) {
        if (mob == null || cap == null || cap.getSeveredKeys().isEmpty()) {
            return;
        }
        for (String key : cap.getSeveredKeys()) {
            if (key.startsWith("active_skill:")) {
                stripNativeSkillGoals(mob, key.substring(13));
            } else if ("bio:bio:enderman_carry".equals(key)) {
                stripMatchingGoalClasses(mob, key, "TakeBlock", "LeaveBlock");
            }
        }
    }

    private static void stripNativeSkillGoals(Mob mob, String skillSpec) {
        String key = "active_skill:" + skillSpec;
        if (skillSpec.startsWith("creeper_blast|")) {
            if (mob instanceof net.minecraft.world.entity.monster.Creeper c) {
                c.setSwellDir(-1);
            }
            stripMatchingGoalClasses(mob, key, "Swell");
        } else if (skillSpec.startsWith("enderman_tp|")) {
            stripMatchingGoalClasses(mob, key, "LookForPlayer", "Teleport");
        } else if (skillSpec.startsWith("wither_storm_flaming_skull|")) {
            stripMatchingGoalClasses(mob, key, false, "WitherSkull", "FlamingWitherSkull", "Shoot");
        } else if (skillSpec.startsWith("wither_storm_tractor|")) {
            stripMatchingGoalClasses(mob, key, false, "Tractor");
        } else if (skillSpec.startsWith("wither_storm_devour|")) {
            stripMatchingGoalClasses(mob, key, false, "Cluster", "Devour", "Consume");
        } else if (skillSpec.startsWith("ghast_fireball|")) {
            stripMatchingGoalClasses(mob, key, "GhastShoot", "Fireball");
        } else if (skillSpec.startsWith("gorgon_petrify|")) {
            stripMatchingGoalClasses(mob, key, "Gorgon", "Petrify", "Gaze");
        } else if (skillSpec.startsWith("dragon_breath|") || skillSpec.startsWith("dragon_charge|")) {
            if (skillSpec.startsWith("dragon_breath|iceandfire:")) return; // DragonBreathMixin gates just the breath.
            stripMatchingGoalClasses(mob, key, "Dragon", "Breath", "Charge", "Fireball");
        } else if (skillSpec.startsWith("ravager_roar|") || skillSpec.startsWith("ram_charge|")) {
            stripMatchingGoalClasses(mob, key, "Ram", "Charge", "Roar");
        } else if (skillSpec.startsWith("summon_ally|")) {
            stripMatchingGoalClasses(mob, key, "Summon", "Spawn", "Call", "Reinforce");
        } else if (skillSpec.startsWith("ranged|")) {
            NativeRangedAttack.removeDedicatedGoals(mob, key);
        } else if (skillSpec.startsWith("blaze_fireball|")
                || skillSpec.startsWith("wither_skull|") || skillSpec.startsWith("shulker_bullet|")
                || skillSpec.startsWith("witch_rain|") || skillSpec.startsWith("guardian_laser|")
                || skillSpec.startsWith("evoker_fangs|") || skillSpec.startsWith("warden_sonic|")) {
            stripMatchingGoalClasses(mob, key, "Ranged", "Bow", "Crossbow", "Shoot", "AttackSpell",
                    "CastingSpell", "SummonSpell", "Fangs", "Fireball", "ShulkerAttack",
                    "GuardianAttack", "BlazeAttack", "Sonic");
        } else if (skillSpec.startsWith("mod_vfx|")) {
            // Single mod_proj / mod_vfx_entity cuts are enforced by registry ID at join.
            // A shared AI goal may still be needed to fire another, uncut projectile.
            stripMatchingGoalClasses(mob, key, true, "Attack", "Ranged", "Shoot", "Spell", "Breath",
                    "Beam", "Laser", "Charge", "Projectile", "Fireball", "Strike", "Burst", "Roar");
        }
    }

    private static void stripMatchingGoalClasses(Mob mob, String key, String... tokens) {
        stripMatchingGoalClasses(mob, key, false, tokens);
    }

    private static void stripMatchingGoalClasses(Mob mob, String key, boolean excludeMelee, String... tokens) {
        String[] lowerTokens = new String[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            lowerTokens[i] = tokens[i].toLowerCase(Locale.ROOT);
        }
        for (GoalSelector selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
            List<WrappedGoal> snapshot;
            try {
                snapshot = new ArrayList<>(selector.getAvailableGoals());
            } catch (Throwable ignored) {
                continue;
            }
            for (WrappedGoal wg : snapshot) {
                if (wg == null || wg.getGoal() == null) {
                    continue;
                }
                Class<?> goalCls = wg.getGoal().getClass();
                String simple = goalCls.getSimpleName();
                if (excludeMelee && (simple.contains("Melee") || "MeleeAttackGoal".equals(simple)
                        || goalCls.getName().toLowerCase(Locale.ROOT).contains("melee"))) {
                    continue;
                }
                boolean matched = false;
                for (Class<?> c = goalCls;
                     c != null && c != Object.class && !"net.minecraft.world.entity.ai.goal.Goal".equals(c.getName());
                     c = c.getSuperclass()) {
                    String lowerCls = c.getName().toLowerCase(Locale.ROOT);
                    for (String tok : lowerTokens) {
                        if (lowerCls.contains(tok)) {
                            matched = true;
                            break;
                        }
                    }
                    if (matched) {
                        break;
                    }
                }
                if (matched) {
                    try {
                        wg.stop();
                        selector.removeGoal(wg.getGoal());
                        rememberGoal(mob, key, selector, wg);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    public static boolean severBioPassive(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                          String passiveSpec, @Nullable ServerPlayer receiver) {
        if (passiveSpec == null || passiveSpec.isEmpty()) {
            return false;
        }
        if (NativeMobMechanicEngine.BIO_KINDNESS_MEME.equals(passiveSpec)) {
            IKindnessCapability kCap = KindnessCapabilityProvider.get(target).orElse(null);
            if (kCap != null && KindnessStageHandler.isAscensionInterruptible(target)) {
                if (!KindnessStageHandler.interruptAscension(level, target, kCap)) {
                    return false;
                }
                emitSeverParticles(level, target);
                return true;
            }
            if (kCap == null || kCap.isFullyTransformed() || (!kCap.isInfected() && !kCap.isSwordHost())) {
                if (kCap != null && kCap.isFullyTransformed() && receiver != null) {
                    receiver.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".kindness.irreversible")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                }
                return false;
            }
            if (!KindnessManager.cureKindness(level, target)) {
                return false;
            }
            ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(
                    NativeMobMechanicEngine.BIO_KINDNESS_MEME, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, paper);
            emitSeverParticles(level, target);
            return true;
        }
        if (NativeMobMechanicEngine.BIO_MADUBIAO_MEME.equals(passiveSpec)) {
            var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(target).orElse(null);
            if (mCap == null || mCap.isFullyTransformed() || (!mCap.hasBadge() && mCap.getProgress() <= 0.0f)) {
                if (mCap != null && mCap.isFullyTransformed() && receiver != null) {
                    receiver.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".madubiao.irreversible")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                }
                return false;
            }
            if (!com.abovethememe.core.madubiao.MadubiaoManager.cureAndReverse(level, target)) {
                return false;
            }
            ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(
                    NativeMobMechanicEngine.BIO_MADUBIAO_MEME, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, paper);
            emitSeverParticles(level, target);
            return true;
        }
        if (NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY.equals(passiveSpec)) {
            var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(target).orElse(null);
            if (bCap == null || bCap.isFullyTransformed() || (!bCap.isAfflicted() && bCap.getProgress() <= 0.0f)) {
                if (bCap != null && bCap.isFullyTransformed() && receiver != null) {
                    receiver.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.irreversible")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                }
                return false;
            }
            if (!com.abovethememe.core.bitter.BitterPotatoManager.cureMelancholy(level, target)) {
                return false;
            }
            ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(
                    NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, paper);
            emitSeverParticles(level, target);
            return true;
        }
        if (NativeMobMechanicEngine.BIO_FLAT_2D.equals(passiveSpec)) {
            if (!com.abovethememe.core.dayun.DayunManager.restoreEntityTo3d(level, target)) {
                return false;
            }
            ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(
                    NativeMobMechanicEngine.BIO_FLAT_2D, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, paper);
            emitSeverParticles(level, target);
            return true;
        }
        if (NativeMobMechanicEngine.BIO_IMPOSTOR_MIMICRY.equals(passiveSpec)) {
            var impCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(target).orElse(null);
            if (impCap == null || impCap.isFullyTransformed() || (!impCap.isAfflicted() && impCap.getProgress() <= 0.0f)) {
                if (impCap != null && impCap.isFullyTransformed() && receiver != null) {
                    receiver.displayClientMessage(Component.literal("⚠ 目标已完成伪人 100% 身份替代，可尝试用作者之笔改写！")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                }
                return false;
            }
            impCap.resetCurableProgress();
            com.abovethememe.capability.mimicry.MimicryCapabilityEvents.syncToClient(target);
            ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(
                    NativeMobMechanicEngine.BIO_IMPOSTOR_MIMICRY, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, paper);
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_SCALE.equals(passiveSpec)) {
            String sk = "bio:" + EntityConceptRulesHandler.BIO_SCALE;
            if (cap.hasSeveredKey(sk)) {
                return false;
            }
            EntityReturn.remember(target, sk).putFloat("scale", cap.getCustomScaleFactor());
            cap.addSeveredKey(sk);
            float realH = EntityConceptRulesHandler.computeRealEntityHeight(target);
            float payload = EntityConceptRulesHandler.computeSeveredScalePayload(target);
            float remain = EntityConceptRulesHandler.computeSourceRemainingScale(target);
            EntityConceptRulesHandler.applyCustomScale(target, remain);
            giveOrDrop(level, target, receiver, EntityReturn.mark(JsonTraitPaperItem.createScaleConceptPaper(payload, realH, target.getDisplayName().getString()), target, sk));
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_HOSTILITY.equals(passiveSpec)) {
            String hk = "bio:" + EntityConceptRulesHandler.BIO_HOSTILITY;
            if (cap.hasSeveredKey(hk)) {
                return false;
            }
            if (target instanceof Mob mob) {
                EntityConceptRulesHandler.pacifyEntityPermanently(mob);
            } else if (target instanceof Player pl) {
                EntityReturn.remember(target, hk).putBoolean("weakened", !pl.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS));
                pl.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.WEAKNESS, 600, 1));
            } else {
                return false;
            }
            cap.addSeveredKey(hk);
            giveOrDrop(level, target, receiver, EntityReturn.mark(JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_AI_GOALS, EntityConceptRulesHandler.BIO_HATRED_MAGNET,
                    "敌意与仇恨磁铁 (Hostility)", target.getDisplayName().getString()), target, hk));
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(passiveSpec)) {
            String fk = "bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS;
            if (cap.hasSeveredKey(fk)) {
                return false;
            }
            cap.addSeveredKey(fk);
            ItemStack footPaper = JsonTraitPaperItem.createSoundConceptPaper(
                    "minecraft:block.stone.step", target.getDisplayName().getString());
            StackData.getOrCreateTag(footPaper).putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, "脚步震动声源 (Footstep Vibration)");
            giveOrDrop(level, target, receiver, EntityReturn.mark(footPaper, target, fk));
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_VOICE.equals(passiveSpec)) {
            String vk = "bio:" + EntityConceptRulesHandler.BIO_VOICE;
            if (cap.hasSeveredKey(vk)) {
                return false;
            }
            cap.addSeveredKey(vk);
            EntityReturn.remember(target, vk).putBoolean("silent", target.isSilent());
            target.setSilent(true);
            String snd = EntityConceptRulesHandler.resolveEntitySignatureSound(target);
            giveOrDrop(level, target, receiver, EntityReturn.mark(JsonTraitPaperItem.createSoundConceptPaper(snd, target.getDisplayName().getString()), target, vk));
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_FORCE_DROP.equals(passiveSpec)) {
            if (cap.hasSeveredKey("rule:drop_lock")) {
                return false;
            }
            cap.addSeveredKey("rule:drop_lock");
            if (target instanceof Mob mob && !(mob instanceof com.abovethememe.entity.ImpostorEntity)) {
                for (EquipmentSlot s : EquipmentSlot.values()) {
                    mob.setDropChance(s, 2.0f);
                }
            }
            giveOrDrop(level, target, receiver, EntityReturn.mark(JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, EntityConceptRulesHandler.BIO_KEEP_INVENTORY,
                    "死亡不掉落法则", target.getDisplayName().getString()), target, "rule:drop_lock"));
            emitSeverParticles(level, target);
            return true;
        }
        String key = "bio:" + passiveSpec;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        EntityReturn.rememberBody(target, key);
        cap.addSeveredKey(key);
        if (NativeMobMechanicEngine.BIO_FLIGHT.equals(passiveSpec)) {
            if (target instanceof Mob mob) {
                mob.setNoGravity(false);
                var dm = mob.getDeltaMovement();
                mob.setDeltaMovement(dm.x, Math.min(dm.y, -0.2), dm.z);
            } else if (target instanceof ServerPlayer tp) {
                tp.getAbilities().flying = false;
                tp.getAbilities().mayfly = false;
                tp.onUpdateAbilities();
                tp.getPersistentData().putBoolean("abovethememe:severed_flight", true);
                var dm = tp.getDeltaMovement();
                tp.setDeltaMovement(dm.x, Math.min(dm.y, -0.35), dm.z);
                tp.hurtMarked = true;
            }
        } else if (NativeMobMechanicEngine.BIO_SHEEP_WOOL.equals(passiveSpec)
                && target instanceof net.minecraft.world.entity.animal.Sheep sheep) {
            sheep.setSheared(true);
        } else if (NativeMobMechanicEngine.BIO_ENDERMAN_CARRY.equals(passiveSpec)
                && target instanceof net.minecraft.world.entity.monster.EnderMan em) {
            if (em.getCarriedBlock() != null) EntityReturn.remember(target, key)
                    .put("carried", net.minecraft.nbt.NbtUtils.writeBlockState(em.getCarriedBlock()));
            em.setCarriedBlock(null);
            stripMatchingGoalClasses(em, key, "TakeBlock", "LeaveBlock");
        } else if (NativeMobMechanicEngine.BIO_CHICKEN_EGG.equals(passiveSpec)
                && target instanceof net.minecraft.world.entity.animal.Chicken ch) {
            ch.eggTime = 6000;
        }
        ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(passiveSpec, target.getDisplayName().getString());
        if (NativeMobMechanicEngine.BIO_VILLAGER_TRADE.equals(passiveSpec)
                && target instanceof net.minecraft.world.item.trading.Merchant merchant) {
            net.minecraft.world.item.trading.MerchantOffers realOffers = merchant.getOffers();
            if (realOffers != null && !realOffers.isEmpty()) {
                StackData.getOrCreateTag(paper).put(NativeMobMechanicEngine.TAG_VILLAGER_OFFERS, com.abovethememe.port.Port.saveOffers(realOffers));
                StackData.getOrCreateTag(paper).putInt(NativeMobMechanicEngine.TAG_VILLAGER_XP, merchant.getVillagerXp());
                EntityReturn.remember(target, key).put("trades", ConceptRules.data(paper)
                        .getCompound(NativeMobMechanicEngine.TAG_VILLAGER_OFFERS).copy());
                realOffers.clear();
            }
        }
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean severFactionAffinity(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                               String factionKey, @Nullable ServerPlayer receiver) {
        if (factionKey == null || factionKey.isEmpty()) {
            return false;
        }
        String key = "faction:" + factionKey;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        cap.addSeveredKey(key);
        if (target instanceof Mob mob) {
            mob.setTarget(null);
        }
        ItemStack paper = JsonTraitPaperItem.createFactionPaper(factionKey, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, EntityReturn.mark(paper, target, key));
        emitSeverParticles(level, target);
        return true;
    }

    private static CompoundTag snapshotSafeNbt(LivingEntity target) {
        CompoundTag nbt = new CompoundTag();
        try {
            target.saveWithoutId(nbt);
        } catch (Throwable ignored) {
        }
        return nbt;
    }

    private static List<String> collectInterestingNbtKeys(LivingEntity target, @Nullable CompoundTag snap, boolean includeEntityRoot) {
        List<String> keywordPriority = new ArrayList<>();
        List<String> autoNonZero = new ArrayList<>();
        List<String> autoOther = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        scanCompoundAdaptive(target.getPersistentData(), "", 0, seen, keywordPriority, autoNonZero, autoOther);
        if (includeEntityRoot && snap != null) {
            scanCompoundAdaptive(snap, "", 0, seen, keywordPriority, autoNonZero, autoOther);
        }
        List<String> merged = new ArrayList<>(keywordPriority.size() + autoNonZero.size() + autoOther.size());
        merged.addAll(keywordPriority);
        merged.addAll(autoNonZero);
        merged.addAll(autoOther);
        return merged;
    }

    private static void scanCompoundAdaptive(@Nullable CompoundTag tag, String prefix, int depth, Set<String> seen,
                                             List<String> keywordPriority, List<String> autoNonZero, List<String> autoOther) {
        if (tag == null || depth > 2) {
            return;
        }
        for (String key : tag.getAllKeys()) {
            if (key.startsWith("abovethememe:") || "abovethememe".equals(key)) {
                continue;
            }
            String lower = key.toLowerCase(Locale.ROOT);
            if (VANILLA_NBT_BOILERPLATE.contains(lower)
                    || lower.endsWith("posx") || lower.endsWith("posy") || lower.endsWith("posz")
                    || lower.endsWith("areax") || lower.endsWith("areay") || lower.endsWith("areaz")
                    || lower.endsWith("sleepingx") || lower.endsWith("sleepingy") || lower.endsWith("sleepingz")
                    || lower.endsWith("_x") || lower.endsWith("_y") || lower.endsWith("_z")
                    || lower.contains("uuid") || (lower.contains("time") && !lower.contains("cooldown"))
                    || lower.contains("seed")) {
                continue;
            }
            Tag val = tag.get(key);
            if (val == null) {
                continue;
            }
            String fullPath = prefix.isEmpty() ? key : (prefix + "." + key);
            if (val instanceof CompoundTag nested) {
                scanCompoundAdaptive(nested, fullPath, depth + 1, seen, keywordPriority, autoNonZero, autoOther);
                continue;
            }
            boolean validScalar = (val instanceof NumericTag)
                    || (val instanceof net.minecraft.nbt.StringTag st && !st.getAsString().isEmpty() && st.getAsString().length() <= 32);
            if (!validScalar || !seen.add(fullPath)) {
                continue;
            }
            boolean isKeyword = false;
            for (String kw : INTERESTING_NBT_KEYWORDS) {
                if (lower.contains(kw)) {
                    isKeyword = true;
                    break;
                }
            }
            boolean nonZero = val instanceof NumericTag num
                    ? Math.abs(num.getAsDouble()) > 1e-4
                    : true;
            if (isKeyword) {
                keywordPriority.add(fullPath);
            } else if (nonZero) {
                autoNonZero.add(fullPath);
            } else {
                autoOther.add(fullPath);
            }
        }
    }

    @Nullable
    private static Tag findTagByPath(@Nullable CompoundTag root, @Nullable String path) {
        if (root == null || path == null || path.isEmpty()) {
            return null;
        }
        if (root.contains(path)) {
            return root.get(path);
        }
        int dot = path.indexOf('.');
        if (dot <= 0) {
            return null;
        }
        CompoundTag cur = root;
        String[] parts = path.split("\\.");
        for (int i = 0; i < parts.length - 1; i++) {
            if (!cur.contains(parts[i], Tag.TAG_COMPOUND)) {
                return null;
            }
            cur = cur.getCompound(parts[i]);
        }
        return cur.get(parts[parts.length - 1]);
    }

    public static void suppressPersistentTagByPath(CompoundTag root, String path) {
        if (root == null || path == null || path.isEmpty()) {
            return;
        }
        if (root.contains(path)) {
            Tag existing = root.get(path);
            if (existing instanceof NumericTag) {
                root.putDouble(path, 0.0);
            } else {
                root.remove(path);
            }
            return;
        }
        String[] parts = path.split("\\.");
        CompoundTag cur = root;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!cur.contains(parts[i], Tag.TAG_COMPOUND)) {
                return;
            }
            cur = cur.getCompound(parts[i]);
        }
        String leaf = parts[parts.length - 1];
        if (cur.contains(leaf)) {
            Tag existing = cur.get(leaf);
            if (existing instanceof NumericTag) {
                cur.putDouble(leaf, 0.0);
            } else {
                cur.remove(leaf);
            }
        }
    }

    private static double extractNumericValue(@Nullable CompoundTag snap, CompoundTag pData, String key) {
        Tag t = findTagByPath(pData, key);
        if (t == null) {
            t = findTagByPath(snap, key);
        }
        if (t instanceof NumericTag num) {
            return Math.max(1.0, Math.min(20.0, Math.abs(num.getAsDouble())));
        }
        return 4.0;
    }

    private static String formatNbtValue(@Nullable CompoundTag snap, CompoundTag pData, String key) {
        Tag t = findTagByPath(pData, key);
        if (t == null) {
            t = findTagByPath(snap, key);
        }
        if (t == null) {
            return "true";
        }
        String s = t.getAsString();
        return s.length() > 24 ? s.substring(0, 21) + "..." : s;
    }

    private static void emitSeverParticles(ServerLevel level, LivingEntity target) {
        ConceptSight.particles(level, ParticleTypes.ENCHANT, target.getX(), target.getY() + target.getBbHeight() * 0.6,
                target.getZ(), 16, 0.4, 0.4, 0.4, 0.12);
    }

    private static void giveOrDrop(ServerLevel level, LivingEntity source, @Nullable ServerPlayer receiver, ItemStack item) {
        if (item.isEmpty()) {
            return;
        }
        if (receiver != null && receiver.getInventory().add(item.copy())) {
            return;
        }
        ItemEntity drop = new ItemEntity(level, source.getX(), source.getY() + source.getBbHeight() * 0.6, source.getZ(), item);
        drop.setPickUpDelay(4);
        drop.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.25, 0.34, (level.random.nextDouble() - 0.5) * 0.25);
        level.addFreshEntity(drop);
    }
}

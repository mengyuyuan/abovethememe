package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.kindness.KindnessManager;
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
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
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
            "bleed", "madness", "marker", "rot", "plague", "boom", "nude",
            "chorus", "phayr", "mutat", "reborn", "wither"
    );

    private static final List<String> INTERESTING_NBT_KEYWORDS = List.of(
            "evo", "kill", "mutat", "adapt", "phase", "stage", "shield",
            "colony", "biomass", "starv", "infect", "titan", "rage",
            "charge", "corrupt", "assim", "energy", "power", "variant"
    );

    private ModMechanicInspector() {
    }

    public static String detectModArchetypeLabel(LivingEntity target) {
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String ns = typeId != null ? typeId.getNamespace().toLowerCase(Locale.ROOT) : "minecraft";
        String path = typeId != null ? typeId.getPath().toLowerCase(Locale.ROOT) : "";

        boolean modded = !"minecraft".equals(ns);
        if (ns.contains("spore") || path.contains("fung") || path.contains("mycel")) {
            return "真菌菌群";
        }
        if (ns.contains("srp") || ns.contains("parasit") || ns.contains("mutation") || ns.contains("phayriosis")
                || path.contains("parasit") || path.contains("assimilat") || path.contains("infected")) {
            return "寄群寄生";
        }
        if (ns.contains("sculk") || path.contains("sculk")) {
            return "幽匿群落";
        }
        if (modded && (ns.contains("titan") || path.contains("titan") || path.contains("coloss")
                || target.getMaxHealth() >= 500.0f || target.getBbHeight() >= 4.0f)) {
            return "泰坦巨神";
        }
        if (ModEntityDeepInspector.isWitherStorm(target)) {
            return "凋灵风暴";
        }
        if (SinScoreTracker.isBossEntity(target) || ns.contains("legendary") || ns.contains("iceandfire")) {
            return "传奇首领";
        }
        return !modded ? "原版强敌" : ns;
    }

    public static boolean isParasiteOrFungalOrSculk(LivingEntity target) {
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        if (typeId == null) {
            return false;
        }
        String full = typeId.toString().toLowerCase(Locale.ROOT);
        if (full.contains("spore") || full.contains("srp") || full.contains("parasit")
                || full.contains("phayriosis") || full.contains("mutationcraft")
                || full.contains("sculk") || full.contains("assimilat") || full.contains("infected")) {
            return true;
        }
        CompoundTag pData = target.getPersistentData();
        return pData.contains("srpsystem:colony") || pData.contains("Colony") || pData.contains("srp_colony");
    }

    public static String findModInfectionEffect(LivingEntity target) {
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String ns = typeId != null ? typeId.getNamespace() : "minecraft";
        boolean modded = !"minecraft".equals(ns);

        if (modded) {
            String fallbackInNamespace = "";
            for (Map.Entry<net.minecraft.resources.ResourceKey<MobEffect>, MobEffect> entry : ForgeRegistries.MOB_EFFECTS.getEntries()) {
                ResourceLocation id = entry.getKey().location();
                MobEffect eff = entry.getValue();
                if (eff == null || eff.getCategory() != MobEffectCategory.HARMFUL) {
                    continue;
                }
                boolean matchNs = id.getNamespace().equals(ns)
                        || ("srpsystem".equals(id.getNamespace()) && isParasiteOrFungalOrSculk(target));
                if (!matchNs) {
                    continue;
                }
                if (fallbackInNamespace.isEmpty()) {
                    fallbackInNamespace = id.toString();
                }
                String path = id.getPath().toLowerCase(Locale.ROOT);
                for (String kw : INFECTION_KEYWORDS) {
                    if (path.contains(kw)) {
                        return id.toString();
                    }
                }
            }
            if (!fallbackInNamespace.isEmpty()) {
                return fallbackInNamespace;
            }
        }
        if (isParasiteOrFungalOrSculk(target)
                || target instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || target instanceof net.minecraft.world.entity.monster.WitherSkeleton) {
            return "minecraft:wither";
        }
        return "";
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectModTraitEntries(LivingEntity target,
                                                                                      @Nullable ISeveredCapability cap) {
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        String ns = typeId != null ? typeId.getNamespace() : "minecraft";
        String path = typeId != null ? typeId.getPath().toLowerCase(Locale.ROOT) : "";
        boolean modded = !"minecraft".equals(ns);
        boolean isBoss = SinScoreTracker.isBossEntity(target);
        boolean bioHorde = isParasiteOrFungalOrSculk(target);
        boolean isTitan = modded && (ns.contains("titan") || path.contains("titan") || path.contains("coloss")
                || target.getMaxHealth() >= 500.0f || target.getBbHeight() >= 4.0f);
        boolean moddedHighTier = modded && (isBoss || bioHorde || isTitan || target.getMaxHealth() >= 80.0f);
        String arch = detectModArchetypeLabel(target);

        CompoundTag nbtSnapshot = snapshotSafeNbt(target);
        boolean hasColonyTag = target.getPersistentData().contains("srpsystem:colony")
                || nbtSnapshot.contains("srpsystem:colony")
                || target.getAbsorptionAmount() > 0.0f;

        // -1. MEME-001 Sword of Kindness Meme Infection / Sword Host Binding
        IKindnessCapability kCap = KindnessCapabilityProvider.get(target).orElse(null);
        if (kCap != null && !kCap.isFullyTransformed() && (kCap.isInfected() || kCap.isSwordHost())) {
            String kTitle = (kCap.isSwordHost() ? "[模因绑定·MEME-001] 善良之剑宿主感染" : "[模因污染·MEME-001] 善良模因感染")
                    + " (Stage " + kCap.getStage() + ")";
            String kDetail = "感化进度 " + Math.round(kCap.getKindnessProgress())
                    + "% · 完全异化前可切下剥离并消除，贴给他人或武器可主动传播善良模因";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    NativeMobMechanicEngine.BIO_KINDNESS_MEME, kTitle, kDetail, false));
        } else if (kCap != null && kCap.isFullyTransformed()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    "locked:kindness_irreversible",
                    "[模因污染·MEME-001] 善良模因彻底感化 (完全异化)",
                    "已完全异化（100%），不可逆，无法消除", true));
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
                    "已完全异化（100%），不可逆，无法消除", true));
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
                    "已完全异化（100%），不可逆，无法消除", true));
        }

        // 0. True Native On-Hit Mechanics (only for combat-capable mobs, never passive cows/pigs), Active Skills [G] & Biological Passives!
        String typeStr = typeId != null ? typeId.toString() : "minecraft:zombie";
        boolean combatCapable = modded || target instanceof net.minecraft.world.entity.monster.Enemy
                || target instanceof net.minecraft.world.entity.NeutralMob
                || target instanceof net.minecraft.world.entity.animal.IronGolem
                || target instanceof net.minecraft.world.entity.animal.goat.Goat
                || target instanceof net.minecraft.world.entity.monster.hoglin.Hoglin
                || target.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (combatCapable) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ON_HIT,
                    0,
                    typeStr,
                    "[原生攻击特质] 借用 " + target.getDisplayName().getString() + " 普攻",
                    "攻击敌人时直接代理触发该生物原生近战特效与模组 debuff",
                    cap != null && cap.hasSeveredKey("native_hit:" + typeStr)
            ));
        }

        String skillSpec = NativeMobMechanicEngine.detectNativeActiveSkill(target);
        if (!skillSpec.isEmpty()) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0,
                    skillSpec,
                    "[主动绝技·按G] " + NativeMobMechanicEngine.extractSkillLabel(skillSpec),
                    "切下贴于自身或武器后，按 [G] 释放真实招式/模组弹幕！",
                    cap != null && cap.hasSeveredKey("active_skill:" + skillSpec)
            ));
        }

        String secondarySkill = NativeMobMechanicEngine.detectSecondaryActiveSkill(target);
        if (!secondarySkill.isEmpty()) {
            String secTitlePrefix = secondarySkill.startsWith("wither_storm_tractor|") ? "[专属绝技·按G] " : "[领域绝技·按G] ";
            String secDetail = secondarySkill.startsWith("wither_storm_tractor|")
                    ? "贴于自身或武器按 [G] 释放真实紫色牵引光束，拉扯并碾压视野内敌人（潜行抛飞）！"
                    : "贴于自身或武器按 [G] 展开持续 12 秒的寄群腐化领域！";
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0,
                    secondarySkill,
                    secTitlePrefix + NativeMobMechanicEngine.extractSkillLabel(secondarySkill),
                    secDetail,
                    cap != null && cap.hasSeveredKey("active_skill:" + secondarySkill)
            ));
        }

        // Dynamic Combat-Sniffed Unknown-Mod Behaviors (projectiles, summons, debuffs actually used in battle!)
        out.addAll(DynamicModBehaviorSniffer.collectObservedEntries(target, cap));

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
        if (target instanceof Mob) {
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    EntityConceptRulesHandler.BIO_HOSTILITY,
                    "[仇恨法则 #11] 敌意与仇恨磁铁 (Hostility)",
                    "切下令其永远温顺不再索敌；获得的「敌意与仇恨磁铁」纸贴给任意生物可引爆群怪/BOSS互相残杀！",
                    cap != null && cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_HOSTILITY)
            ));
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE, 0,
                    EntityConceptRulesHandler.BIO_VOICE,
                    "[声学法则 #13] 特色生物鸣叫 (Signature Voice)",
                    "切下令生物彻底哑巴；获得的「声音纸」可贴给方块/箱子做发声吓人陷阱！",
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
                        "切下破除该生物的装备保护锁使其死后 100% 爆出穿戴装备；得到的「死亡不掉落法则」纸可贴身保物！",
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
        boolean infectAlready = cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA);
        if (bioHorde || !infectId.isEmpty() || infectAlready) {
            String resolvedId = infectId.isEmpty() ? "minecraft:wither" : infectId;
            ResourceLocation effRl = ResourceLocation.tryParse(resolvedId);
            MobEffect eff = effRl != null ? ForgeRegistries.MOB_EFFECTS.getValue(effRl) : null;
            String effName = eff != null ? eff.getDisplayName().getString() : resolvedId;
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
        for (Map.Entry<net.minecraft.resources.ResourceKey<Attribute>, Attribute> entry : ForgeRegistries.ATTRIBUTES.getEntries()) {
            if (attrCount >= 6) {
                break;
            }
            ResourceLocation id = entry.getKey().location();
            if ("minecraft".equals(id.getNamespace())) {
                continue;
            }
            Attribute attr = entry.getValue();
            if (attr == null || !target.getAttributes().hasAttribute(attr)) {
                continue;
            }
            double val = target.getAttributeValue(attr);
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

        // 3. Dynamic Modded AI Goals across ALL GoalSelectors (including WitherStorm headGoalSelectors & subclass selectors, up to 8)
        if (target instanceof Mob mob) {
            Set<String> seenGoalClasses = new HashSet<>();
            for (GoalSelector selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
                collectGoalsFromSelector(selector, cap, seenGoalClasses, out, 8);
            }
        }

        // 4. Deep Live SynchedEntityData States + Interesting NBT Fields (only for modded entities!)
        if (modded) {
            int stateCount = 0;
            for (ModEntityDeepInspector.SynchedEntry se : ModEntityDeepInspector.inspectSynchedData(target, cap)) {
                if (stateCount >= 6) {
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
            int nbtCount = 0;
            for (String key : collectInterestingNbtKeys(target, nbtSnapshot)) {
                if (nbtCount >= 3) {
                    break;
                }
                String valStr = formatNbtValue(nbtSnapshot, target.getPersistentData(), key);
                boolean already = cap != null && cap.hasSeveredKey("nbt:" + key);
                out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT,
                        0,
                        key,
                        "[模组数据] " + key,
                        "当前值: " + valStr + "（切下压制并转化为护盾/进化/充能机制）",
                        already
                ));
                nbtCount++;
            }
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
            if (!seenClasses.add(className)) {
                continue;
            }
            String simple = extractReadableGoalSimpleName(wg.getGoal().getClass(), className);
            String label = classifyGoalLabel(simple);
            boolean already = cap != null && cap.hasSeveredKey("goal:" + className);
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL,
                    0,
                    className,
                    "[技能AI] " + label + " (" + simple + ")",
                    "物理剥离此技能AI使目标失能，并转化为可按 [G] 释放的真实主动战技！",
                    already
            ));
            existingCount++;
        }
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

    public static String mapGoalToActiveSkillSpec(LivingEntity target, String goalClassName, String simpleName) {
        ResourceLocation typeId = target != null ? ForgeRegistries.ENTITY_TYPES.getKey(target.getType()) : null;
        String typeStr = typeId != null ? typeId.toString() : "minecraft:zombie";
        String ns = typeId != null ? typeId.getNamespace() : "minecraft";
        String lower = goalClassName.toLowerCase(Locale.ROOT);
        String shortLabel = (simpleName == null || simpleName.isEmpty()) ? classifyGoalLabel(lower) : simpleName;

        if (lower.contains("tractor") || (ModEntityDeepInspector.isWitherStorm(target) && lower.contains("pull"))) {
            return "wither_storm_tractor|" + typeStr + "|牵引光束:" + shortLabel;
        }
        if (lower.contains("cluster") || lower.contains("devour")) {
            return "wither_storm_devour|" + typeStr + "|地形吞噬:" + shortLabel;
        }
        if (lower.contains("skull") || lower.contains("fireball") || lower.contains("missile") || lower.contains("bullet")
                || lower.contains("laser") || lower.contains("beam") || lower.contains("ranged") || lower.contains("acid")
                || lower.contains("spit") || lower.contains("shoot") || lower.contains("breath") || lower.contains("proj")) {
            if (target instanceof net.minecraft.world.entity.monster.RangedAttackMob) {
                return "ranged|" + typeStr + "|远程弹幕:" + shortLabel;
            }
            if (!"minecraft".equals(ns) && !com.abovethememe.AboveTheMemeMod.MOD_ID.equals(ns)) {
                ResourceLocation proj = ModEntityDeepInspector.findBestEntityProjectile(target);
                if (proj != null) {
                    return "mod_proj|" + proj + "|模组弹幕:" + shortLabel;
                }
            }
            if (lower.contains("laser") || lower.contains("beam")) {
                return "obliterator_laser|" + typeStr + "|聚能射线:" + shortLabel;
            }
            return "hydra_acid|" + typeStr + "|毒液喷吐:" + shortLabel;
        }
        if (lower.contains("vortex") || lower.contains("smash") || lower.contains("stomp") || lower.contains("slam")) {
            return "titan_smash|" + typeStr + "|震地打击:" + shortLabel;
        }
        if (lower.contains("teleport") || lower.contains("blink")) {
            return "enderman_tp|" + typeStr + "|空间瞬移:" + shortLabel;
        }
        if (lower.contains("swell") || lower.contains("explod") || lower.contains("deton") || lower.contains("bomb")) {
            return "creeper_blast|" + typeStr + "|蓄爆冲击:" + shortLabel;
        }
        if (lower.contains("leap") || lower.contains("jump") || lower.contains("pounce") || lower.contains("charge")
                || lower.contains("dash") || lower.contains("ram")) {
            return "ram_charge|" + typeStr + "|飞扑猛击:" + shortLabel;
        }
        if (lower.contains("summon") || lower.contains("spawn")) {
            return "summon_ally|" + typeStr + "|召唤仆从:" + shortLabel;
        }
        if (lower.contains("grab") || lower.contains("pull") || lower.contains("throw") || lower.contains("drop")) {
            return "telekinetic_fling|" + typeStr + "|抓取摔投:" + shortLabel;
        }
        if (lower.contains("break") || lower.contains("blow") || lower.contains("grief") || lower.contains("consume") || lower.contains("bite")) {
            return "terrain_chomp|" + typeStr + "|碎岩吞噬:" + shortLabel;
        }
        if (lower.contains("buff") || lower.contains("ally") || lower.contains("call") || lower.contains("roar") || lower.contains("howl")) {
            return "ravager_roar|" + typeStr + "|战吼震荡:" + shortLabel;
        }
        return "ram_charge|" + typeStr + "|战技突袭:" + shortLabel;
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
            target.setAbsorptionAmount(0.0f);
            target.getPersistentData().remove("srpsystem:colony");
            target.getPersistentData().remove("srp_colony");
            target.getPersistentData().remove("Colony");
        }
        String resolvedKey = keyId;
        if (traitBit == ISeveredCapability.TRAIT_INFECTION_AURA && (resolvedKey == null || resolvedKey.isEmpty())) {
            resolvedKey = findModInfectionEffect(target);
        }
        ItemStack paper = JsonTraitPaperItem.createModMechanicPaper(traitBit, resolvedKey, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean severModAttribute(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                            String attrIdStr, @Nullable ServerPlayer receiver) {
        ResourceLocation id = ResourceLocation.tryParse(attrIdStr);
        if (id == null || "minecraft".equals(id.getNamespace())) {
            return false;
        }
        Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(id);
        if (attr == null || !target.getAttributes().hasAttribute(attr)) {
            return false;
        }
        String key = "attr:" + id;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        AttributeInstance inst = target.getAttribute(attr);
        if (inst == null) {
            return false;
        }
        double val = inst.getValue();
        UUID modUuid = UUID.nameUUIDFromBytes(("abovethememe:sever_mod_attr:" + id).getBytes(StandardCharsets.UTF_8));
        if (inst.getModifier(modUuid) == null) {
            inst.addTransientModifier(new AttributeModifier(modUuid, "Severed Mod Attribute", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        cap.addSeveredKey(key);
        String attrName = net.minecraft.network.chat.Component.translatable(attr.getDescriptionId()).getString();
        ItemStack paper = JsonTraitPaperItem.createModAttributePaper(id.toString(), Math.max(0.1, val), attrName, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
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
        boolean removed = stripGoalClassFromMob(mob, goalClassName);
        if (!removed) {
            return false;
        }
        cap.addSeveredKey(key);
        int dot = goalClassName.lastIndexOf('.');
        String rawTail = dot >= 0 ? goalClassName.substring(dot + 1) : goalClassName;
        int dollar = rawTail.indexOf('$');
        String simple = dollar >= 0 && dollar + 1 < rawTail.length() ? rawTail.substring(dollar + 1) : rawTail;
        String skillSpec = mapGoalToActiveSkillSpec(target, goalClassName, simple);
        ItemStack paper = JsonTraitPaperItem.createNativeSkillPaper(skillSpec, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean stripGoalClassFromMob(Mob mob, String goalClassName) {
        boolean removed = false;
        for (GoalSelector selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
            removed |= stripFromSelector(selector, goalClassName);
        }
        return removed;
    }

    private static boolean stripFromSelector(GoalSelector selector, String goalClassName) {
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
            ModEntityDeepInspector.suppressSynchedField(target, nbtKey);
            cap.addSeveredKey(nbtKey);
            ItemStack paper = JsonTraitPaperItem.createModNbtPaper(nbtKey, numericVal, target.getDisplayName().getString());
            giveOrDrop(level, target, receiver, paper);
            emitSeverParticles(level, target);
            return true;
        }
        String key = "nbt:" + nbtKey;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        CompoundTag snap = snapshotSafeNbt(target);
        double numericVal = extractNumericValue(snap, target.getPersistentData(), nbtKey);
        // Safely zero/clear from PersistentData ONLY (never call entity.load())
        CompoundTag pData = target.getPersistentData();
        if (pData.contains(nbtKey)) {
            Tag existing = pData.get(nbtKey);
            if (existing instanceof NumericTag) {
                pData.putDouble(nbtKey, 0.0);
            } else {
                pData.remove(nbtKey);
            }
        }
        cap.addSeveredKey(key);
        ItemStack paper = JsonTraitPaperItem.createModNbtPaper(nbtKey, numericVal, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean severNativeOnHit(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                           String entityTypeId, @Nullable ServerPlayer receiver) {
        if (entityTypeId == null || entityTypeId.isEmpty()) {
            return false;
        }
        String key = "native_hit:" + entityTypeId;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        cap.addSeveredKey(key);
        ItemStack paper = JsonTraitPaperItem.createNativeOnHitPaper(entityTypeId, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
        emitSeverParticles(level, target);
        return true;
    }

    public static boolean severNativeActiveSkill(ServerLevel level, LivingEntity target, ISeveredCapability cap,
                                                 String skillSpec, @Nullable ServerPlayer receiver) {
        if (skillSpec == null || skillSpec.isEmpty()) {
            return false;
        }
        String key = "active_skill:" + skillSpec;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        cap.addSeveredKey(key);
        if (skillSpec.startsWith("wither_storm_tractor|")) {
            cap.addSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR);
        }
        if (target instanceof Mob mob) {
            stripNativeSkillGoals(mob, skillSpec);
        }
        ItemStack paper = JsonTraitPaperItem.createNativeSkillPaper(skillSpec, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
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
                stripMatchingGoalClasses(mob, "TakeBlock", "LeaveBlock");
            }
        }
    }

    private static void stripNativeSkillGoals(Mob mob, String skillSpec) {
        if (skillSpec.startsWith("creeper_blast|")) {
            if (mob instanceof net.minecraft.world.entity.monster.Creeper c) {
                c.setSwellDir(-1);
            }
            stripMatchingGoalClasses(mob, "Swell");
        } else if (skillSpec.startsWith("enderman_tp|")) {
            stripMatchingGoalClasses(mob, "LookForPlayer", "Teleport");
        } else if (skillSpec.startsWith("ranged|") || skillSpec.startsWith("blaze_fireball|")
                || skillSpec.startsWith("wither_skull|") || skillSpec.startsWith("shulker_bullet|")
                || skillSpec.startsWith("witch_rain|") || skillSpec.startsWith("guardian_laser|")
                || skillSpec.startsWith("evoker_fangs|") || skillSpec.startsWith("warden_sonic|")
                || skillSpec.startsWith("mod_proj|")) {
            stripMatchingGoalClasses(mob, "Ranged", "Bow", "Crossbow", "Shoot", "AttackSpell",
                    "CastingSpell", "SummonSpell", "Fangs", "Fireball", "ShulkerAttack",
                    "GuardianAttack", "BlazeAttack", "Sonic");
        }
    }

    private static void stripMatchingGoalClasses(Mob mob, String... tokens) {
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
                String clsName = wg.getGoal().getClass().getName();
                for (String tok : tokens) {
                    if (clsName.contains(tok)) {
                        try {
                            wg.stop();
                            selector.removeGoal(wg.getGoal());
                        } catch (Throwable ignored) {
                        }
                        break;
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
        if (EntityConceptRulesHandler.BIO_SCALE.equals(passiveSpec)) {
            String sk = "bio:" + EntityConceptRulesHandler.BIO_SCALE;
            if (cap.hasSeveredKey(sk)) {
                return false;
            }
            cap.addSeveredKey(sk);
            float payload = EntityConceptRulesHandler.computeSeveredScalePayload(target);
            float remain = EntityConceptRulesHandler.computeSourceRemainingScale(target);
            EntityConceptRulesHandler.applyCustomScale(target, remain);
            giveOrDrop(level, target, receiver, JsonTraitPaperItem.createScaleConceptPaper(payload, target.getDisplayName().getString()));
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_HOSTILITY.equals(passiveSpec)) {
            String hk = "bio:" + EntityConceptRulesHandler.BIO_HOSTILITY;
            if (!(target instanceof Mob mob) || cap.hasSeveredKey(hk)) {
                return false;
            }
            cap.addSeveredKey(hk);
            EntityConceptRulesHandler.pacifyEntityPermanently(mob);
            giveOrDrop(level, target, receiver, JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_AI_GOALS, EntityConceptRulesHandler.BIO_HATRED_MAGNET,
                    "敌意与仇恨磁铁 (Hostility)", target.getDisplayName().getString()));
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
            footPaper.getOrCreateTag().putString(JsonTraitPaperItem.TAG_DISPLAY_LABEL, "脚步震动声源 (Footstep Vibration)");
            giveOrDrop(level, target, receiver, footPaper);
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_VOICE.equals(passiveSpec)) {
            String vk = "bio:" + EntityConceptRulesHandler.BIO_VOICE;
            if (!(target instanceof Mob mob) || cap.hasSeveredKey(vk)) {
                return false;
            }
            cap.addSeveredKey(vk);
            mob.setSilent(true);
            String snd = EntityConceptRulesHandler.resolveEntitySignatureSound(target);
            giveOrDrop(level, target, receiver, JsonTraitPaperItem.createSoundConceptPaper(snd, target.getDisplayName().getString()));
            emitSeverParticles(level, target);
            return true;
        }
        if (EntityConceptRulesHandler.BIO_FORCE_DROP.equals(passiveSpec)) {
            if (!(target instanceof Mob mob) || cap.hasSeveredKey("rule:drop_lock")) {
                return false;
            }
            cap.addSeveredKey("rule:drop_lock");
            for (EquipmentSlot s : EquipmentSlot.values()) {
                mob.setDropChance(s, 2.0f);
            }
            giveOrDrop(level, target, receiver, JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_LOOT_TABLE, EntityConceptRulesHandler.BIO_KEEP_INVENTORY,
                    "死亡不掉落法则", target.getDisplayName().getString()));
            emitSeverParticles(level, target);
            return true;
        }
        String key = "bio:" + passiveSpec;
        if (cap.hasSeveredKey(key)) {
            return false;
        }
        cap.addSeveredKey(key);
        if (NativeMobMechanicEngine.BIO_FLIGHT.equals(passiveSpec) && target instanceof Mob mob) {
            mob.setNoGravity(false);
            var dm = mob.getDeltaMovement();
            mob.setDeltaMovement(dm.x, Math.min(dm.y, -0.2), dm.z);
        } else if (NativeMobMechanicEngine.BIO_SHEEP_WOOL.equals(passiveSpec)
                && target instanceof net.minecraft.world.entity.animal.Sheep sheep) {
            sheep.setSheared(true);
        } else if (NativeMobMechanicEngine.BIO_ENDERMAN_CARRY.equals(passiveSpec)
                && target instanceof net.minecraft.world.entity.monster.EnderMan em) {
            em.setCarriedBlock(null);
            stripMatchingGoalClasses(em, "TakeBlock", "LeaveBlock");
        } else if (NativeMobMechanicEngine.BIO_CHICKEN_EGG.equals(passiveSpec)
                && target instanceof net.minecraft.world.entity.animal.Chicken ch) {
            ch.eggTime = 6000;
        }
        ItemStack paper = JsonTraitPaperItem.createBioPassivePaper(passiveSpec, target.getDisplayName().getString());
        giveOrDrop(level, target, receiver, paper);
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
        giveOrDrop(level, target, receiver, paper);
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

    private static List<String> collectInterestingNbtKeys(LivingEntity target, CompoundTag snap) {
        List<String> keys = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        scanCompoundForInteresting(snap, seen, keys);
        scanCompoundForInteresting(target.getPersistentData(), seen, keys);
        return keys;
    }

    private static void scanCompoundForInteresting(CompoundTag tag, Set<String> seen, List<String> out) {
        if (tag == null) {
            return;
        }
        for (String key : tag.getAllKeys()) {
            if (key.startsWith("abovethememe:") || "Health".equals(key) || "HurtTime".equals(key) || "Age".equals(key)) {
                continue;
            }
            String lower = key.toLowerCase(Locale.ROOT);
            for (String kw : INTERESTING_NBT_KEYWORDS) {
                if (lower.contains(kw)) {
                    if (seen.add(key)) {
                        out.add(key);
                    }
                    break;
                }
            }
        }
    }

    private static double extractNumericValue(CompoundTag snap, CompoundTag pData, String key) {
        Tag t = pData.contains(key) ? pData.get(key) : snap.get(key);
        if (t instanceof NumericTag num) {
            return Math.max(1.0, Math.min(20.0, num.getAsDouble()));
        }
        return 2.0;
    }

    private static String formatNbtValue(CompoundTag snap, CompoundTag pData, String key) {
        Tag t = pData.contains(key) ? pData.get(key) : snap.get(key);
        if (t == null) {
            return "true";
        }
        String s = t.getAsString();
        return s.length() > 24 ? s.substring(0, 21) + "..." : s;
    }

    private static void emitSeverParticles(ServerLevel level, LivingEntity target) {
        level.sendParticles(ParticleTypes.ENCHANT, target.getX(), target.getY() + target.getBbHeight() * 0.6,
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

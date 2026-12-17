package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.item.ManuscriptPageItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.item.OobArchiveBookItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.item.SeveredHudBarItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared server-safe Frame & Dynamic Background Concept registry + real passive effects.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class OobFrameConcept {

    public static final String TAG_SEVERED_FRAME = "abovethememe:severed_frame";

    public static final int FX_FIRE = 1 << 0;
    public static final int FX_HIVE = 1 << 1;
    public static final int FX_SKILL = 1 << 2;
    public static final int FX_TITAN = 1 << 3;

    private static final java.util.Map<LivingEntity, Float> PENDING_RIFT_TRUE_BONUS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public enum FrameStyle {
        RIFT_META("frame:rift_meta", "元理裂隙框", "攻击附带 +15% 无视护甲概念穿透伤害", 0x9B8ABF),
        SERAPHIM_SACRED("frame:seraphim", "圣光雕花框", "持有/贴用每 2 秒温和回血并散发樱粉圣光", 0xE58BB2),
        CONTAINMENT_SEAL("frame:containment", "警戒密封框", "持有/贴用每 2 秒自动净化 1 项负面状态", 0xC9A853),
        ARCHIVE_TERMINAL("frame:archive", "古籍终端框", "持有/贴用获得永久夜视与击杀额外经验", 0xC9A853),
        SAMPLE_SLICE("frame:sample", "样本裁切框", "持有/贴用获得急迫采集与高敏解剖手感", 0x9B8ABF),
        SHATTERED_CONCEPT("frame:shattered", "残缺破损框", "攻击使敌人陷入 2 秒概念残缺虚弱", 0xC06056),
        MADUBIAO_SIGIL("frame:madubiao", "马騳骉铜印框", "攻击概率植入皮肉马形徽章或加速化马异化", 0xB87A3D),
        BITTER_ROOT("frame:bitter_root", "苦闷枯根框", "攻击附带苦闷抑郁侵蚀与迟缓哀伤气息", 0x7A6F5D),
        AUTHOR_MANUSCRIPT("frame:author_manuscript", "宣纸朱批框", "攻击附带朱批墨痕：额外 +12% 无视护甲伤害并标记目标", 0xC83E37);

        private final String key;
        private final String displayName;
        private final String passiveSummary;
        private final int accentRgb;

        FrameStyle(String key, String displayName, String passiveSummary, int accentRgb) {
            this.key = key;
            this.displayName = displayName;
            this.passiveSummary = passiveSummary;
            this.accentRgb = accentRgb;
        }

        public String key() {
            return key;
        }

        public String displayName() {
            return displayName;
        }

        public String passiveSummary() {
            return passiveSummary;
        }

        public int accentRgb() {
            return accentRgb;
        }
    }

    private OobFrameConcept() {
    }

    @Nullable
    public static FrameStyle fromKey(@Nullable String key) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        for (FrameStyle style : FrameStyle.values()) {
            if (style.key.equals(key)) {
                return style;
            }
        }
        return null;
    }

    @Nullable
    public static FrameStyle resolveGraftedFrameStyle(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
            return null;
        }
        ListTag grafted = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i = grafted.size() - 1; i >= 0; i--) {
            String keyId = grafted.getCompound(i).getString("keyId");
            if (keyId.startsWith("frame:")) {
                FrameStyle found = fromKey(keyId);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public static String resolveGraftedModFrameSource(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
            return "";
        }
        ListTag grafted = ConceptItemGrafting.getGraftedTraitsTag(stack);
        boolean hasFrame = false;
        for (int i = grafted.size() - 1; i >= 0; i--) {
            CompoundTag desc = grafted.getCompound(i);
            String keyId = desc.getString("keyId");
            if (keyId.startsWith("frame:")) {
                hasFrame = true;
                String src = desc.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID);
                if (isExternalModItemId(src)) {
                    return src;
                }
            }
        }
        // Backward-compatible fallback: if user already grafted a mod artifact power + frame paper before sourceItemId was recorded
        if (hasFrame) {
            for (int i = grafted.size() - 1; i >= 0; i--) {
                CompoundTag desc = grafted.getCompound(i);
                String keyId = desc.getString("keyId");
                if (keyId.startsWith("item_power:")) {
                    String src = desc.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID);
                    if (!isExternalModItemId(src)) {
                        src = keyId.substring("item_power:".length());
                    }
                    if (isExternalModItemId(src)) {
                        return src;
                    }
                }
            }
        }
        return "";
    }

    private static boolean isExternalModItemId(@Nullable String idStr) {
        if (idStr == null || idStr.isEmpty()) {
            return false;
        }
        ResourceLocation rl = ResourceLocation.tryParse(idStr);
        return rl != null && !"minecraft".equals(rl.getNamespace()) && !AboveTheMemeMod.MOD_ID.equals(rl.getNamespace());
    }

    public static boolean isNativeOobItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY)) {
            return true;
        }
        Item item = stack.getItem();
        return item instanceof com.abovethememe.photo.CameraItem
                || item instanceof com.abovethememe.photo.PhotoPaper
                || item instanceof com.abovethememe.photo.Finger
                || item instanceof com.abovethememe.item.DragonSpineItem
                || item instanceof ConceptKnifeItem
                || item instanceof KindnessSwordItem
                || item instanceof ContainmentBoxItem
                || item instanceof OobArchiveBookItem
                || item instanceof com.abovethememe.item.AimuTattooItem
                || item instanceof MadubiaoBadgeItem
                || item instanceof BitterPotatoItem
                || item instanceof AuthorBrushItem
                || item instanceof ManuscriptPageItem
                || item instanceof JsonTraitPaperItem
                || item instanceof SeveredHealthBarItem
                || item instanceof SeveredHudBarItem
                || item instanceof MinedEntityBlockItem;
    }

    @Nullable
    public static FrameStyle resolveFrameStyle(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        FrameStyle grafted = resolveGraftedFrameStyle(stack);
        if (grafted != null) {
            return grafted;
        }
        if (StackData.hasTag(stack)) {
            CompoundTag tag = StackData.getTag(stack);
            if (tag.getBoolean(TAG_SEVERED_FRAME)
                    || tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_DURABILITY)
                    || tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FOOD)
                    || tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_SPECIAL)) {
                return FrameStyle.SHATTERED_CONCEPT;
            }
        }
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY)) {
            return FrameStyle.AUTHOR_MANUSCRIPT;
        }
        Item item = stack.getItem();
        if (item instanceof ManuscriptPageItem) {
            return FrameStyle.AUTHOR_MANUSCRIPT;
        }
        if (item instanceof ConceptKnifeItem || ConceptBladeAttachment.isAttached(stack)) {
            return FrameStyle.RIFT_META;
        }
        if (item instanceof KindnessSwordItem) {
            return FrameStyle.SERAPHIM_SACRED;
        }
        if (item instanceof ContainmentBoxItem) {
            return FrameStyle.CONTAINMENT_SEAL;
        }
        if (item instanceof OobArchiveBookItem) {
            return FrameStyle.ARCHIVE_TERMINAL;
        }
        if (item instanceof MadubiaoBadgeItem) {
            return FrameStyle.MADUBIAO_SIGIL;
        }
        if (item instanceof BitterPotatoItem) {
            return FrameStyle.BITTER_ROOT;
        }
        if (item instanceof AuthorBrushItem) {
            return FrameStyle.AUTHOR_MANUSCRIPT;
        }
        if (item instanceof JsonTraitPaperItem || item instanceof SeveredHealthBarItem
                || item instanceof SeveredHudBarItem
                || item instanceof MinedEntityBlockItem || ConceptItemGrafting.hasAnyGraft(stack)) {
            return FrameStyle.SAMPLE_SLICE;
        }
        return null;
    }

    public static String detectExtractableFrameKey(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        if (StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_FRAME)) {
            return "";
        }
        // Only detect native frames — ignore grafted frames so they cannot be double-extracted via frame:* + ungraft:*!
        Item item = stack.getItem();
        if (item instanceof ConceptKnifeItem || ConceptBladeAttachment.isAttached(stack)) {
            return FrameStyle.RIFT_META.key();
        }
        if (item instanceof KindnessSwordItem) {
            return FrameStyle.SERAPHIM_SACRED.key();
        }
        if (item instanceof ContainmentBoxItem) {
            return FrameStyle.CONTAINMENT_SEAL.key();
        }
        if (item instanceof OobArchiveBookItem) {
            return FrameStyle.ARCHIVE_TERMINAL.key();
        }
        if (item instanceof MadubiaoBadgeItem) {
            return FrameStyle.MADUBIAO_SIGIL.key();
        }
        if (item instanceof BitterPotatoItem) {
            return FrameStyle.BITTER_ROOT.key();
        }
        if (item instanceof AuthorBrushItem) {
            return FrameStyle.AUTHOR_MANUSCRIPT.key();
        }
        if (item instanceof JsonTraitPaperItem) {
            return "";
        }
        if (item instanceof SeveredHealthBarItem || item instanceof MinedEntityBlockItem) {
            return FrameStyle.SAMPLE_SLICE.key();
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        boolean modded = id != null && !"minecraft".equals(id.getNamespace())
                && !AboveTheMemeMod.MOD_ID.equals(id.getNamespace());
        if (!modded) {
            return "";
        }
        if (stack.getRarity() == Rarity.EPIC) {
            return FrameStyle.RIFT_META.key();
        }
        if (stack.getRarity() == Rarity.RARE) {
            return FrameStyle.ARCHIVE_TERMINAL.key();
        }
        return FrameStyle.SAMPLE_SLICE.key();
    }

    public static int detectTraitOverlayFlags(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        int flags = 0;
        if (EnchantmentHelper.getItemEnchantmentLevel(com.abovethememe.port.Port.enchantments().getHolderOrThrow(Enchantments.FIRE_ASPECT), stack) > 0
                || EnchantmentHelper.getItemEnchantmentLevel(com.abovethememe.port.Port.enchantments().getHolderOrThrow(Enchantments.FLAME), stack) > 0) {
            flags |= FX_FIRE;
        }
        if (StackData.hasTag(stack)) {
            CompoundTag tag = StackData.getTag(stack);
            if (tag.getBoolean("Unbreakable")) {
                flags |= FX_TITAN;
            }
            if (stack.getItem() instanceof JsonTraitPaperItem) {
                flags |= classifyKeyFlags(
                        tag.getInt(JsonTraitPaperItem.TAG_TRAIT_BIT),
                        tag.getString(JsonTraitPaperItem.TAG_KEY_ID),
                        tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND)
                );
            }
            ListTag grafted = ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i = 0; i < grafted.size(); i++) {
                CompoundTag g = grafted.getCompound(i);
                flags |= classifyKeyFlags(
                        g.getInt("traitBit"),
                        g.getString("keyId"),
                        g.getString("graftKind")
                );
            }
        }
        return flags;
    }

    public static int classifyKeyFlags(int traitBit, String keyId, String kind) {
        int fx = 0;
        String low = keyId == null ? "" : keyId.toLowerCase(Locale.ROOT);
        String sanitized = low.replace("iceandfire:", "");
        if (sanitized.contains("fire") || sanitized.contains("flame") || sanitized.contains("lava")
                || sanitized.contains("magma") || sanitized.contains("dragon_breath")) {
            fx |= FX_FIRE;
        }
        if ((traitBit & ISeveredCapability.TRAIT_INFECTION_AURA) != 0
                || low.contains("spore") || low.contains("parasite") || low.contains("sculk")
                || low.contains("venom") || low.contains("boom_spread") || low.contains("hive_domain")
                || "bio:kindness_meme".equals(low) || "bio:madubiao_meme".equals(low)
                || "bio:bitter_melancholy".equals(low)) {
            fx |= FX_HIVE;
        }
        if (JsonTraitPaperItem.KIND_NATIVE_SKILL.equals(kind)
                || low.contains("warden_sonic") || low.contains("laser") || low.contains("evoker") || low.contains("ranged|")) {
            fx |= FX_SKILL;
        }
        if ((traitBit & (ISeveredCapability.TRAIT_DAMAGE_CAP | ISeveredCapability.TRAIT_TRUE_DAMAGE | ISeveredCapability.TRAIT_BLOCK_HARDNESS)) != 0
                || low.contains("titan") || low.contains("unbreakable")) {
            fx |= FX_TITAN;
        }
        return fx;
    }

    public static boolean hasActiveFrame(LivingEntity entity, FrameStyle style) {
        if (entity == null || style == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.getBorrowedSkillKeys().contains(style.key())) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            FrameStyle grafted = resolveGraftedFrameStyle(entity.getItemBySlot(slot));
            if (grafted == style) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl) || !entity.isAlive()) {
            return;
        }
        if ((entity.tickCount + entity.getId()) % 40 != 0) {
            return;
        }
        if (hasActiveFrame(entity, FrameStyle.SERAPHIM_SACRED)) {
            if (entity.getHealth() < entity.getMaxHealth()) {
                entity.heal(0.5f);
            }
            sl.sendParticles(ParticleTypes.CHERRY_LEAVES, entity.getX(), entity.getY() + entity.getBbHeight() * 0.7, entity.getZ(),
                    2, 0.35, 0.3, 0.35, 0.02);
        }
        if (hasActiveFrame(entity, FrameStyle.CONTAINMENT_SEAL)) {
            List<MobEffect> harmful = new ArrayList<>();
            for (MobEffectInstance inst : entity.getActiveEffects()) {
                if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    harmful.add(inst.getEffect().value());
                }
            }
            if (!harmful.isEmpty()) {
                entity.removeEffect(com.abovethememe.port.Port.effect(harmful.get(0)));
            }
        }
        if (hasActiveFrame(entity, FrameStyle.ARCHIVE_TERMINAL)) {
            entity.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, false));
        }
        if (hasActiveFrame(entity, FrameStyle.SAMPLE_SLICE)) {
            entity.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false, false));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        if (!(src instanceof LivingEntity attacker)) {
            return;
        }
        if (hasActiveFrame(attacker, FrameStyle.RIFT_META)) {
            PENDING_RIFT_TRUE_BONUS.put(victim, Math.max(1.0f, event.getAmount() * 0.15f));
            sl.sendParticles(ParticleTypes.ENCHANT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                    4, 0.25, 0.3, 0.25, 0.05);
        }
        if (hasActiveFrame(attacker, FrameStyle.AUTHOR_MANUSCRIPT)) {
            float prev = PENDING_RIFT_TRUE_BONUS.getOrDefault(victim, 0.0f);
            PENDING_RIFT_TRUE_BONUS.put(victim, prev + Math.max(1.0f, event.getAmount() * 0.12f));
            victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0));
            sl.sendParticles(ParticleTypes.SQUID_INK, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(),
                    6, 0.25, 0.3, 0.25, 0.04);
        }
        if (hasActiveFrame(attacker, FrameStyle.SHATTERED_CONCEPT)) {
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0));
        }
        if (hasActiveFrame(attacker, FrameStyle.BITTER_ROOT)) {
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
            if (victim != attacker && com.abovethememe.core.bitter.BitterPotatoManager.isEligibleTarget(victim)
                    && sl.random.nextFloat() < 0.25f) {
                com.abovethememe.core.bitter.BitterPotatoManager.afflictEntity(sl, victim, 10.0f);
            }
        }
        if (hasActiveFrame(attacker, FrameStyle.MADUBIAO_SIGIL) && victim != attacker && sl.random.nextFloat() < 0.25f) {
            var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(victim).orElse(null);
            if (mCap != null && !mCap.isFullyTransformed()) {
                if (!mCap.hasBadge() && com.abovethememe.core.madubiao.MadubiaoManager.isEligibleTarget(victim)) {
                    com.abovethememe.core.madubiao.MadubiaoManager.attachBadgeToEntity(victim, true);
                } else if (mCap.hasBadge()) {
                    float next = mCap.getProgress() + 10.0f;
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
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void onLivingDamageRiftMeta(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        Float bonus = PENDING_RIFT_TRUE_BONUS.remove(victim);
        if (bonus != null && bonus > 0.0f && !Port.canceledDamage(event)) {
            event.setNewDamage(event.getNewDamage() + bonus);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        PENDING_RIFT_TRUE_BONUS.remove(victim);
        if (event.getSource().getEntity() instanceof LivingEntity killer && hasActiveFrame(killer, FrameStyle.ARCHIVE_TERMINAL)) {
            ExperienceOrb.award(sl, victim.position(), 6);
        }
    }
}

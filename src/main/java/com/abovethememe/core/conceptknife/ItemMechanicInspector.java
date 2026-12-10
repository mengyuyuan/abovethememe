package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.SuspiciousStewItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractGlassBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal inspector & severer for ANY ItemStack (attributes, enchantments, durability/unbreakable,
 * food properties, potions, totems, elytra, modded item abilities, and previously grafted concepts).
 */
public final class ItemMechanicInspector {

    public static final String TAG_SEVERED_FOOD = "abovethememe:severed_food";
    public static final String TAG_SEVERED_FOOD_EFFECTS = "abovethememe:severed_food_effects";
    public static final String TAG_SEVERED_ALWAYS_EAT = "abovethememe:severed_always_eat";
    public static final String TAG_SEVERED_FOIL = "abovethememe:severed_foil";
    public static final String TAG_SEVERED_FIRE_RESIST = "abovethememe:severed_fire_resist";
    public static final String TAG_SEVERED_MAX_STACK = "abovethememe:severed_max_stack";
    public static final String TAG_SEVERED_FUEL = "abovethememe:severed_fuel";
    public static final String TAG_SEVERED_PEARL_TP = "abovethememe:severed_pearl_tp";
    public static final String TAG_SEVERED_PEARL_RECOIL = "abovethememe:severed_pearl_recoil";
    public static final String TAG_SEVERED_BLOCK_SPECIAL = "abovethememe:severed_block_special";
    public static final String TAG_SEVERED_BLOCK_LIGHT = "abovethememe:severed_block_light";
    public static final String TAG_SEVERED_BLOCK_BLAST = "abovethememe:severed_block_blast";
    public static final String TAG_SEVERED_BLOCK_GRAVITY = "abovethememe:severed_block_gravity";
    public static final String TAG_SEVERED_BLOCK_BOUNCE = "abovethememe:severed_block_bounce";
    public static final String TAG_SEVERED_BLOCK_SLIPPERY = "abovethememe:severed_block_slippery";
    public static final String TAG_SEVERED_BLOCK_STICKY = "abovethememe:severed_block_sticky";
    public static final String TAG_SEVERED_BLOCK_OPACITY = "abovethememe:severed_block_opacity";
    public static final String TAG_SEVERED_BLOCK_TRANSPARENCY = "abovethememe:severed_block_transparency";
    public static final String TAG_SEVERED_BLOCK_EXPLOSIVE = "abovethememe:severed_block_explosive";
    public static final String TAG_SEVERED_BLOCK_UI = "abovethememe:severed_block_ui";
    public static final String TAG_SEVERED_SPECIAL = "abovethememe:severed_special";
    public static final String TAG_SEVERED_DURABILITY = "abovethememe:severed_durability";
    public static final String TAG_SEVERED_FLOW = "abovethememe:severed_flow";
    public static final String TAG_SEVERED_ATTRS = "abovethememe:severed_attrs";
    public static final String TAG_ORIG_ENCHS_SAVED = "abovethememe:orig_enchs_saved";
    public static final String TAG_ORIG_ENCHS = "abovethememe:orig_enchs";
    public static final String TAG_ORIG_STORED_ENCHS = "abovethememe:orig_stored_enchs";
    public static final String TAG_ORIG_ATTRS_SAVED = "abovethememe:orig_attrs_saved";
    public static final String TAG_ORIG_HAD_ATTRS = "abovethememe:orig_had_attrs";
    public static final String TAG_ORIG_ATTRS = "abovethememe:orig_attrs";
    public static final String TAG_ORIG_UNBREAKABLE_SAVED = "abovethememe:orig_unbreakable_saved";
    public static final String TAG_ORIG_UNBREAKABLE = "abovethememe:orig_unbreakable";

    private static final ConcurrentHashMap<Class<?>, Boolean> CUSTOM_INTERACT_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, String> MOD_CALLBACK_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Boolean> MOD_INV_TICK_CACHE = new ConcurrentHashMap<>();

    public static boolean isFoodSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_FOOD);
    }

    public static boolean hasSeveredFoodEffects(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && stack.getTag().contains(TAG_SEVERED_FOOD_EFFECTS, Tag.TAG_INT_ARRAY)
                && stack.getTag().getIntArray(TAG_SEVERED_FOOD_EFFECTS).length > 0;
    }

    public static Set<Integer> getSeveredFoodEffectIndices(@javax.annotation.Nullable ItemStack stack) {
        if (!hasSeveredFoodEffects(stack)) {
            return Collections.emptySet();
        }
        int[] arr = stack.getTag().getIntArray(TAG_SEVERED_FOOD_EFFECTS);
        Set<Integer> out = new HashSet<>(arr.length);
        for (int v : arr) {
            out.add(v);
        }
        return out;
    }

    public static boolean isAlwaysEatSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_ALWAYS_EAT);
    }

    public static boolean isFoilSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_FOIL);
    }

    public static boolean isFireResistantSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_FIRE_RESIST);
    }

    public static boolean isMaxStackSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_MAX_STACK);
    }

    public static boolean isFuelSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_FUEL);
    }

    public static boolean isPearlTeleportSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_PEARL_TP);
    }

    public static boolean isPearlRecoilSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getTag().getBoolean(TAG_SEVERED_PEARL_RECOIL);
    }

    public static boolean isSpecialSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && !ConceptBladeAttachment.isConceptBlade(stack)
                && stack.hasTag()
                && stack.getTag().getBoolean(TAG_SEVERED_SPECIAL);
    }

    public static boolean isFlowSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.hasTag()
                && stack.getTag().getBoolean(TAG_SEVERED_FLOW);
    }

    public static void snapshotOriginalEnchsIfAbsent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = stack.getOrCreateTag();
        if (tag.getBoolean(TAG_ORIG_ENCHS_SAVED)) {
            return;
        }
        tag.putBoolean(TAG_ORIG_ENCHS_SAVED, true);
        if (tag.contains("Enchantments", Tag.TAG_LIST)) {
            tag.put(TAG_ORIG_ENCHS, tag.getList("Enchantments", Tag.TAG_COMPOUND).copy());
        }
        if (tag.contains("StoredEnchantments", Tag.TAG_LIST)) {
            tag.put(TAG_ORIG_STORED_ENCHS, tag.getList("StoredEnchantments", Tag.TAG_COMPOUND).copy());
        }
    }

    public static void snapshotOriginalAttrsIfAbsent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = stack.getOrCreateTag();
        if (tag.getBoolean(TAG_ORIG_ATTRS_SAVED)) {
            return;
        }
        tag.putBoolean(TAG_ORIG_ATTRS_SAVED, true);
        if (tag.contains("AttributeModifiers", Tag.TAG_LIST)) {
            tag.putBoolean(TAG_ORIG_HAD_ATTRS, true);
            tag.put(TAG_ORIG_ATTRS, tag.getList("AttributeModifiers", Tag.TAG_COMPOUND).copy());
        } else {
            tag.putBoolean(TAG_ORIG_HAD_ATTRS, false);
        }
    }

    public static void snapshotOriginalUnbreakableIfAbsent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = stack.getOrCreateTag();
        if (tag.getBoolean(TAG_ORIG_UNBREAKABLE_SAVED)) {
            return;
        }
        tag.putBoolean(TAG_ORIG_UNBREAKABLE_SAVED, true);
        tag.putBoolean(TAG_ORIG_UNBREAKABLE, tag.getBoolean("Unbreakable"));
    }

    public static boolean hasAnySeveredModification(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag.getBoolean(TAG_SEVERED_FOOD)
                || hasSeveredFoodEffects(stack)
                || tag.getBoolean(TAG_SEVERED_ALWAYS_EAT)
                || tag.getBoolean(TAG_SEVERED_FOIL)
                || tag.getBoolean(TAG_SEVERED_FIRE_RESIST)
                || tag.getBoolean(TAG_SEVERED_MAX_STACK)
                || tag.getBoolean(TAG_SEVERED_FUEL)
                || tag.getBoolean(TAG_SEVERED_PEARL_TP)
                || tag.getBoolean(TAG_SEVERED_PEARL_RECOIL)
                || tag.getBoolean(TAG_SEVERED_BLOCK_SPECIAL)
                || tag.getBoolean(TAG_SEVERED_BLOCK_LIGHT)
                || tag.getBoolean(TAG_SEVERED_BLOCK_BLAST)
                || tag.getBoolean(TAG_SEVERED_BLOCK_GRAVITY)
                || tag.getBoolean(TAG_SEVERED_BLOCK_BOUNCE)
                || tag.getBoolean(TAG_SEVERED_BLOCK_SLIPPERY)
                || tag.getBoolean(TAG_SEVERED_BLOCK_STICKY)
                || tag.getBoolean(TAG_SEVERED_BLOCK_OPACITY)
                || tag.getBoolean(TAG_SEVERED_BLOCK_TRANSPARENCY)
                || tag.getBoolean(TAG_SEVERED_BLOCK_EXPLOSIVE)
                || tag.getBoolean(TAG_SEVERED_BLOCK_UI)
                || tag.getBoolean(TAG_SEVERED_SPECIAL)
                || tag.getBoolean(TAG_SEVERED_DURABILITY)
                || tag.getBoolean(TAG_SEVERED_FLOW)
                || (tag.contains(TAG_SEVERED_ATTRS, Tag.TAG_LIST) && !tag.getList(TAG_SEVERED_ATTRS, Tag.TAG_STRING).isEmpty())
                || tag.getBoolean(OobFrameConcept.TAG_SEVERED_FRAME);
    }

    private static final List<EquipmentSlot> RELEVANT_SLOTS = List.of(
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    );

    private ItemMechanicInspector() {
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectItemEntries(ItemStack stack) {
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        if (stack == null || stack.isEmpty()) {
            return entries;
        }
        String srcName = stack.getHoverName().getString();

        if (stack.getItem() instanceof com.abovethememe.item.AuthorBrushItem) {
            // MEME-002 and MEME-005 are both 10+ Meta layers: Concept Knife only peels AUTHOR_MANUSCRIPT frame & user grafts
            String frameKey = OobFrameConcept.detectExtractableFrameKey(stack);
            OobFrameConcept.FrameStyle frameStyle = OobFrameConcept.fromKey(frameKey);
            if (frameStyle != null) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0,
                        frameKey,
                        "[框体与背景概念] " + frameStyle.displayName(),
                        frameStyle.passiveSummary() + "（切下可嫁接至任意物品，原物品框体将残缺）",
                        false
                ));
            }
            ListTag graftedList = ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i = 0; i < graftedList.size(); i++) {
                CompoundTag gTag = graftedList.getCompound(i);
                String label = gTag.getString("label");
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        i,
                        "ungraft:" + i,
                        "[已赋予概念] " + (label.isEmpty() ? "移植特性" : label),
                        "切下即可无损拆回为特性纸",
                        false
                ));
            }
            return entries;
        }

        // 1. Enchantments (vanilla + modded, including Enchanted Books)
        Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(stack);
        for (Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
            ResourceLocation id = ForgeRegistries.ENCHANTMENTS.getKey(entry.getKey());
            if (id != null) {
                int lvl = entry.getValue();
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT,
                        lvl,
                        id.toString(),
                        "[附魔剥离] " + entry.getKey().getFullname(lvl).getString(),
                        "切下装入特性纸，可无条件贴到任意物品上",
                        false
                ));
            }
        }

        // 2. Attribute Modifiers (MAINHAND, OFFHAND, Armor slots) - list EVERY distinct Operation separately
        Set<String> seenSlotAttrOp = new HashSet<>();
        Set<String> severedAttrKeys = getSeveredAttrKeySet(stack);
        for (EquipmentSlot slot : RELEVANT_SLOTS) {
            Multimap<Attribute, AttributeModifier> mods = stack.getAttributeModifiers(slot);
            if (mods.isEmpty()) {
                continue;
            }
            for (Attribute attr : mods.keySet()) {
                ResourceLocation attrId = ForgeRegistries.ATTRIBUTES.getKey(attr);
                if (attrId == null) {
                    continue;
                }
                var slotModCol = mods.get(attr);
                String legacyKey = slot.getName() + "|" + attrId;
                for (AttributeModifier.Operation op : AttributeModifier.Operation.values()) {
                    boolean hasOp = false;
                    double total = 0.0;
                    for (AttributeModifier m : slotModCol) {
                        if (m.getOperation() == op) {
                            hasOp = true;
                            total += m.getAmount();
                        }
                    }
                    if (!hasOp || Math.abs(total) <= 1e-4) {
                        continue;
                    }
                    String opKey = legacyKey + "|" + op.toValue();
                    if (!seenSlotAttrOp.add(opKey)) {
                        continue;
                    }
                    boolean severed = severedAttrKeys.contains(opKey) || severedAttrKeys.contains(legacyKey);
                    if (severed && !hasGraftedAttrForSlotOp(stack, slot, attrId.toString(), op.toValue())) {
                        continue;
                    }
                    String attrName = Component.translatable(attr.getDescriptionId()).getString();
                    String valStr = switch (op) {
                        case ADDITION -> String.format(Locale.ROOT, "当前加成 %+.2f（切下提取并可跨物品赋予）", total);
                        case MULTIPLY_BASE -> String.format(Locale.ROOT, "当前基础倍率 %+.1f%%（切下提取并可跨物品赋予）", total * 100.0);
                        case MULTIPLY_TOTAL -> String.format(Locale.ROOT, "当前总倍率 %+.1f%%（切下提取并可跨物品赋予）", total * 100.0);
                    };
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_ITEM_ATTR,
                            op.toValue(),
                            opKey,
                            "[物品属性·" + slot.getName() + "] " + attrName,
                            valStr,
                            false
                    ));
                }
            }
        }

        // 3. Durability / Unbreakable
        CompoundTag tag = stack.getTag();
        boolean isUnbreakable = tag != null && tag.getBoolean("Unbreakable");
        boolean hasDurability = stack.isDamageableItem() || isUnbreakable;
        boolean durSevered = tag != null && tag.getBoolean(TAG_SEVERED_DURABILITY);
        if (hasDurability && !durSevered) {
            String desc = isUnbreakable
                    ? "切下剥离【无法破坏】词条（原物品将恢复耐久损耗），纸张可贴给任意工具/防具！"
                    : String.format(Locale.ROOT,
                    "当前耐久 %d / %d · 切下后原物品失去损耗变【无法破坏】！切出的「耐久损耗性」纸贴给不毁物品可令其恢复损耗",
                    stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage());
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_DURABILITY,
                    isUnbreakable ? 1 : 0,
                    isUnbreakable ? "unbreakable" : "item_prop:fragile",
                    isUnbreakable ? "[物品机制] 无法破坏 (Unbreakable)" : "[物品机制] 耐久损耗性 (Durability Wear)",
                    desc,
                    false
            ));
        }

        // 4. Food Properties (saturation, nutrition, individual potion effects, always-eat)
        FoodProperties food = stack.getFoodProperties(null);
        boolean foodSevered = tag != null && tag.getBoolean(TAG_SEVERED_FOOD);
        if (food != null) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_FOOD,
                    food.getNutrition(),
                    "food",
                    String.format(Locale.ROOT, "[食物机制] 饱食度 %d · 饱和倍率 %.1f", food.getNutrition(), food.getSaturationModifier()),
                    foodSevered ? "已失去可食用营养" : "切下即令目标失去食用价值，可赋予木棍/武器变得能吃",
                    foodSevered
            ));
            if (!foodSevered) {
                Set<Integer> severedEffIndices = getSeveredFoodEffectIndices(stack);
                var foodEffs = food.getEffects();
                for (int idx = 0; idx < foodEffs.size(); idx++) {
                    MobEffectInstance effInst = foodEffs.get(idx).getFirst();
                    float prob = foodEffs.get(idx).getSecond();
                    if (effInst == null) {
                        continue;
                    }
                    String effTitle = effInst.getEffect().getDisplayName().getString()
                            + (effInst.getAmplifier() > 0 ? " Lv." + (effInst.getAmplifier() + 1) : "");
                    int secs = Math.max(1, effInst.getDuration() / 20);
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                            idx,
                            "food_effect:" + idx,
                            "[食物药水] " + effTitle + " (" + secs + "s)",
                            String.format(Locale.ROOT, "触发概率 %.0f%% · 切下后可贴给任意食物/饮品/药水/武器/自身或生物！", prob * 100.0f),
                            severedEffIndices.contains(idx)
                    ));
                }
                if (food.canAlwaysEat()) {
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                            0,
                            "food_always_eat",
                            "[食物机制] 随时可食用 (Always Eat)",
                            "切下后满饥饿时不能再强吃；贴给任意食物可满饱食随时进食！",
                            isAlwaysEatSevered(stack)
                    ));
                }
            }
        }

        // 5. Potion Effects on stack (list EVERY effect individually for multi-effect potions & tipped arrows)
        List<MobEffectInstance> potionEffects = PotionUtils.getMobEffects(stack);
        for (int idx = 0; idx < potionEffects.size(); idx++) {
            MobEffectInstance effInst = potionEffects.get(idx);
            if (effInst == null) {
                continue;
            }
            ResourceLocation effId = ForgeRegistries.MOB_EFFECTS.getKey(effInst.getEffect());
            if (effId != null) {
                String effTitle = effInst.getEffect().getDisplayName().getString()
                        + (effInst.getAmplifier() > 0 ? " Lv." + (effInst.getAmplifier() + 1) : "")
                        + (effInst.getEffect().isInstantenous() ? "" : " (" + Math.max(1, effInst.getDuration() / 20) + "s)");
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        effInst.getAmplifier(),
                        "potion:" + idx + ":" + effId,
                        "[药水机制] " + effTitle,
                        "抽取此药水效果装入特性纸，可自由贴给任意食物、饮品、武器、弓箭或生物",
                        false
                ));
            }
        }
        // 5b. Suspicious Stew native hidden potion effects
        if ((stack.is(Items.SUSPICIOUS_STEW) || stack.getItem() instanceof SuspiciousStewItem)
                && tag != null && tag.contains(SuspiciousStewItem.EFFECTS_TAG, Tag.TAG_LIST)) {
            ListTag stewEffects = tag.getList(SuspiciousStewItem.EFFECTS_TAG, Tag.TAG_COMPOUND);
            for (int idx = 0; idx < stewEffects.size(); idx++) {
                CompoundTag eTag = stewEffects.getCompound(idx);
                MobEffect stewEff = resolveStewEffect(eTag);
                ResourceLocation effId = stewEff != null ? ForgeRegistries.MOB_EFFECTS.getKey(stewEff) : null;
                if (stewEff != null && effId != null) {
                    int dur = eTag.contains(SuspiciousStewItem.EFFECT_DURATION_TAG)
                            ? Math.max(1, eTag.getInt(SuspiciousStewItem.EFFECT_DURATION_TAG))
                            : SuspiciousStewItem.DEFAULT_DURATION;
                    String effTitle = stewEff.getDisplayName().getString()
                            + (stewEff.isInstantenous() ? "" : " (" + Math.max(1, dur / 20) + "s)");
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                            idx,
                            "stew_effect:" + idx + ":" + effId,
                            "[迷之炖菜药水] " + effTitle,
                            "抽离迷之炖菜附带的药水效果，可自由嫁接给任意其他食物/武器/生物",
                            false
                    ));
                }
            }
        }

        // 6. Special Vanilla / Fluidity / BlockItem / Mod Item Abilities
        boolean specialSevered = tag != null && tag.getBoolean(TAG_SEVERED_SPECIAL);
        boolean flowSevered = tag != null && tag.getBoolean(TAG_SEVERED_FLOW);
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        boolean moddedItem = itemId != null && !"minecraft".equals(itemId.getNamespace())
                && !com.abovethememe.AboveTheMemeMod.MOD_ID.equals(itemId.getNamespace());

        if (stack.is(Items.WATER_BUCKET)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "block_flow:fluid_flow_water",
                    "[流体法则] 水的可流动性 (Water Fluidity)",
                    "切下后倒出的水将凝固不流；贴给生物使其物理液化并可水桶舀起，潜行右键方块可令方块像水一样流淌！",
                    flowSevered
            ));
        } else if (stack.is(Items.LAVA_BUCKET)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "block_flow:fluid_flow_lava",
                    "[流体法则] 岩浆的可流动性 (Lava Fluidity)",
                    "切下后倒出的岩浆将凝固不流；贴给生物使其物理化作熔岩并可岩浆桶舀起，潜行右键方块可令方块如熔岩般流淌！",
                    flowSevered
            ));
        } else if (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "block_flow:fluid_flow_fire",
                    "[火焰法则] 火的可流动性与蔓延 (Fire Fluidity)",
                    "切下后点出的火将静止不蔓延；贴给生物化作贴地火舌，潜行右键方块可令方块持续向四周蔓延烈焰！",
                    flowSevered
            ));
        }

        if (stack.is(Items.ENDER_PEARL)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "pearl:teleport",
                    "[珍珠机制] 落点空间瞬移 (Pearl Teleport)",
                    "切下后扔出不再瞬移；贴给弓/弩/三叉戟/雪球可让射出弹幕瞬移，贴给木棍可丢珍珠！",
                    isPearlTeleportSevered(stack)
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "pearl:recoil",
                    "[珍珠代价] 5点瞬移摔落反伤 (Pearl Recoil)",
                    "切下后扔此末影珍珠不再掉血！贴给武器每次攻击额外附加 5 点反伤",
                    isPearlRecoilSevered(stack)
            ));
        } else if (stack.is(Items.TOTEM_OF_UNDYING)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "skill:totem",
                    "[物品权能] 不死图腾替死机制",
                    "切下即废除图腾生效；贴给自己或护甲获得60秒一次免死",
                    specialSevered
            ));
        } else if (stack.is(Items.ELYTRA) || stack.getItem() instanceof ElytraItem) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "skill:elytra",
                    "[物品权能] 鞘翅浮空滑翔翼",
                    "切下即废除原鞘翅；贴给自己或护甲获得真实无鞘翅空中按空格滑翔与烟花加速",
                    specialSevered
            ));
        } else if (moddedItem) {
            String cbSummary = describeModdedCallbacks(stack.getItem());
            if (!cbSummary.isEmpty()) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "item_power:" + itemId,
                        "[模组机制] " + srcName + " (" + cbSummary + ")",
                        "切下即废除原模组器物全部主动/被动回调；贴给任意物品或废壳即可代理施放并运行背包被动！",
                        specialSevered
                ));
            }
        } else if (itemId != null && !AboveTheMemeMod.MOD_ID.equals(itemId.getNamespace())) {
            String[] vanillaDesc = describeVanillaItemPower(stack);
            if (vanillaDesc != null) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "item_power:" + itemId,
                        vanillaDesc[0],
                        vanillaDesc[1],
                        specialSevered
                ));
            }
        }

        // 6-atomic. Universal physical/visual atomic properties (Foil / FireResistant / MaxStack / Fuel)
        if ((stack.hasFoil() || isFoilSevered(stack))
                && !ConceptBladeAttachment.isConceptBlade(stack)
                && !ConceptItemGrafting.hasGraftedFoil(stack)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "item_prop:foil",
                    "[物品视觉] 附魔紫光光泽 (Foil Glint)",
                    "切下即熄灭紫光；贴给木棍或任意方块物品即可使其自带附魔紫光！",
                    isFoilSevered(stack)
            ));
        }
        if (stack.getItem().isFireResistant()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "item_prop:fire_resistant",
                    "[物品物理] 防火耐岩浆 (Fire Resistant)",
                    "切下后该下界合金物品掉进火/岩浆会烧毁！贴给任意物品可掉岩浆不坏",
                    isFireResistantSevered(stack)
            ));
        }
        int baseMaxStack = stack.getItem().getMaxStackSize(stack);
        if (baseMaxStack > 1) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    baseMaxStack, "item_prop:max_stack:" + baseMaxStack,
                    "[物品物理] 堆叠上限 (" + baseMaxStack + ")",
                    "切下后该堆叠压缩为 1；贴给末影珍珠/药水/图腾即可突破上限堆叠至 " + baseMaxStack + "！",
                    isMaxStackSevered(stack)
            ));
        }
        int baseBurnTime = isFuelSevered(stack)
                ? ForgeHooks.getBurnTime(new ItemStack(stack.getItem()), RecipeType.SMELTING)
                : ForgeHooks.getBurnTime(stack, RecipeType.SMELTING);
        if (baseBurnTime > 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    baseBurnTime, "item_prop:burn_time:" + baseBurnTime,
                    String.format(Locale.ROOT, "[物品物理] 熔炉燃料值 (%dt / 约 %.1f 项)", baseBurnTime, baseBurnTime / 200.0),
                    "切下后无法放入熔炉燃烧！贴给木棍/石头丢进熔炉可真实提供 " + baseBurnTime + " tick 火力",
                    isFuelSevered(stack)
            ));
        }

        // 6a. BlockItem conceptual traits (each trait tracked independently, matches world block severing!)
        if (stack.getItem() instanceof BlockItem blockItem) {
            Block blk = blockItem.getBlock();
            ResourceLocation blkRl = ForgeRegistries.BLOCKS.getKey(blk);
            String blkPath = blkRl != null ? blkRl.getPath().toLowerCase(Locale.ROOT) : "";
            var defState = blk.defaultBlockState();
            String spKind = BlockMechanicManager.detectBlockSpecialKindFromBlock(blk);
            boolean blkSpecialSevered = tag != null && (tag.getBoolean(TAG_SEVERED_BLOCK_SPECIAL) || tag.getBoolean(TAG_SEVERED_SPECIAL));
            boolean blkLightSevered = tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_LIGHT);
            boolean blkBlastSevered = tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_BLAST);
            if (!spKind.isEmpty()) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_special:" + spKind,
                        "[方块物品法则] " + JsonTraitPaperItem.shortBlockSpecialTitle(spKind),
                        BlockMechanicManager.describeBlockSpecialDetail(spKind),
                        blkSpecialSevered
                ));
            }
            if (BlockUiGraftManager.hasBlockItemFunctionalUi(blk)) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_ui",
                        "[方块机制] 功能交互与界面核心 (UI)",
                        "切下后该方块物品失去交互UI；得到的UI纸可合成贴给任意物品便携打开，或合成给其他方块摆放生效！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_UI)
                ));
            }
            if (blk instanceof FallingBlock) {
                boolean isAnvil = blk instanceof AnvilBlock;
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, isAnvil ? "block_gravity:anvil" : "block_gravity:sand",
                        isAnvil ? "[物理特性 #1] 重压重力下落（铁砧）" : "[物理特性 #1] 物理重力下落（沙砾）",
                        isAnvil
                                ? "切下后铁砧摆出悬空不坠落；合成给其他方块摆出即变坠落重砧，或给武器打出重压砸击！"
                                : "切下后沙子/砂砾摆出悬空不坠落；合成给木头/石头等方块摆出即像沙子般受重力垮塌下坠！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_GRAVITY)
                ));
            }
            if (blk instanceof SlimeBlock) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_bounce",
                        "[物理特性 #2] 史莱姆弹性回弹 (Bounce)",
                        "切下后史莱姆块不再弹人；合成给任意方块摆放变弹跳垫，或给武器将敌人打成弹力球！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_BOUNCE)
                ));
            }
            if (blk instanceof IceBlock || defState.is(BlockTags.ICE) || blkPath.equals("ice")
                    || blkPath.endsWith("_ice") || blkPath.startsWith("ice_")) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_slippery",
                        "[物理特性 #3] 极低摩擦超滑冰面 (Slippery)",
                        "切下后冰面不再打滑；合成给其他方块或工具/防具获得永久冰面漂移！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_SLIPPERY)
                ));
            }
            if (blk instanceof HoneyBlock || blk instanceof WebBlock) {
                boolean isHoney = blk instanceof HoneyBlock;
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, isHoney ? "block_sticky:honey" : "block_sticky:cobweb",
                        isHoney ? "[物理特性 #3] 蜂蜜贴壁粘滞 (Sticky Honey)" : "[物理特性 #3] 蛛网粘滞缠绕 (Sticky Web)",
                        "切下后失去粘滞减速；合成给其他方块变粘滞陷阱，或给武器攻击定身目标！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_STICKY)
                ));
            }
            boolean isGlassLike = blk instanceof AbstractGlassBlock || blk instanceof StainedGlassPaneBlock
                    || blk instanceof IronBarsBlock || defState.is(Tags.Blocks.GLASS);
            if (isGlassLike) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_transparency",
                        "[光学特性 #4] 透明透光性 (Transparency)",
                        "切下后玻璃变不透明；合成给石头变透视窗，或给防具/武器令穿戴者透明潜行！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_TRANSPARENCY)
                ));
            } else if (blk != Blocks.AIR && defState.canOcclude()) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_opacity",
                        "[光学特性 #4] 不透明遮光性 (Opacity)",
                        "切下后方块变透明透视窗；合成给玻璃变纯实心遮光，或给武器打击隐身怪强制显形！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_OPACITY)
                ));
            }
            if (blk instanceof TntBlock || blk instanceof BedBlock || blk instanceof RespawnAnchorBlock) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_explosive",
                        "[爆破特性 #5] 引爆爆炸法则 (Explosive)",
                        "切下使 TNT 变哑弹；合成给任意方块踩踏/互动瞬间引爆，或给防具受击爆震！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_EXPLOSIVE)
                ));
            }
            int blkLight = defState.getLightEmission();
            if (blkLight > 0) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_light:" + blkLight,
                        "[方块物品机制] 光照亮度 (" + blkLight + ")",
                        "切下贴身变人形光源，或合成给方块摆放/防具持握永久发光！",
                        blkLightSevered
                ));
            }
            if (blk.defaultDestroyTime() < 0 || blk.getExplosionResistance() >= 100.0f) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_blast",
                        "[方块物品机制] 高阶防爆抗性",
                        "切下可贴身免爆，或合成给任意方块摆放/防具永久防爆！",
                        blkBlastSevered
                ));
            }
        }

        // 6b. Sliceable & Graftable Tooltip Frame + Dynamic Background Concept!
        String frameKey = OobFrameConcept.detectExtractableFrameKey(stack);
        OobFrameConcept.FrameStyle frameStyle = OobFrameConcept.fromKey(frameKey);
        if (frameStyle != null) {
            String frameTitle = (moddedItem && itemId != null)
                    ? "[框体与背景概念] " + srcName + " 动态框体 (" + frameStyle.displayName() + ")"
                    : "[框体与背景概念] " + frameStyle.displayName();
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0,
                    frameKey,
                    frameTitle,
                    frameStyle.passiveSummary() + "（切下可嫁接至任意物品，原物品框体将残缺）",
                    false
            ));
        }

        // 7. Existing Grafted Concepts on this ItemStack (allow peeling them back off cleanly!)
        ListTag graftedList = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i = 0; i < graftedList.size(); i++) {
            CompoundTag gTag = graftedList.getCompound(i);
            String label = gTag.getString("label");
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    i,
                    "ungraft:" + i,
                    "[已赋予概念] " + (label.isEmpty() ? "移植特性" : label),
                    "切下即可无损拆回为特性纸",
                    false
            ));
        }

        return entries;
    }

    public static ItemStack severItemTrait(ItemStack target, int actionKind, int intParam, String strParam) {
        if (target == null || target.isEmpty()) {
            return ItemStack.EMPTY;
        }
        String srcName = target.getHoverName().getString();

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT) {
            ResourceLocation id = ResourceLocation.tryParse(strParam);
            Enchantment ench = id != null ? ForgeRegistries.ENCHANTMENTS.getValue(id) : null;
            if (ench == null) {
                return ItemStack.EMPTY;
            }
            Map<Enchantment, Integer> map = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(target));
            Integer lvl = map.remove(ench);
            if (lvl == null || lvl <= 0) {
                return ItemStack.EMPTY;
            }
            snapshotOriginalEnchsIfAbsent(target);
            EnchantmentHelper.setEnchantments(map, target);
            return JsonTraitPaperItem.createItemEnchantPaper(id.toString(), lvl, srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_ATTR) {
            String[] parts = strParam.split("\\|");
            if (parts.length < 2 || parts.length > 3) {
                return ItemStack.EMPTY;
            }
            EquipmentSlot slot = findSlotByName(parts[0]);
            ResourceLocation attrId = ResourceLocation.tryParse(parts[1]);
            Attribute attr = (slot != null && attrId != null) ? ForgeRegistries.ATTRIBUTES.getValue(attrId) : null;
            if (attr == null) {
                return ItemStack.EMPTY;
            }
            Multimap<Attribute, AttributeModifier> currentSlotMods = target.getAttributeModifiers(slot);
            if (!currentSlotMods.containsKey(attr)) {
                return ItemStack.EMPTY;
            }
            var slotModCol = currentSlotMods.get(attr);
            int opVal;
            if (parts.length == 3) {
                try {
                    opVal = Integer.parseInt(parts[2]);
                } catch (NumberFormatException e) {
                    return ItemStack.EMPTY;
                }
                if (opVal < 0 || opVal > 2) {
                    return ItemStack.EMPTY;
                }
            } else if (intParam >= 0 && intParam <= 2) {
                opVal = intParam;
            } else {
                opVal = selectPrimaryOperation(slotModCol).toValue();
            }
            String legacyKey = slot.getName() + "|" + attrId;
            String opKey = legacyKey + "|" + opVal;
            Set<String> severedKeys = getSeveredAttrKeySet(target);
            boolean hasGraftedSlotAttr = hasGraftedAttrForSlotOp(target, slot, attrId.toString(), opVal);
            if ((severedKeys.contains(opKey) || severedKeys.contains(legacyKey)) && !hasGraftedSlotAttr) {
                return ItemStack.EMPTY;
            }
            boolean hasModForOp = false;
            double extractedVal = 0.0;
            for (AttributeModifier m : slotModCol) {
                if (m.getOperation().toValue() == opVal) {
                    hasModForOp = true;
                    extractedVal += m.getAmount();
                }
            }
            if (!hasModForOp) {
                return ItemStack.EMPTY;
            }

            // Preserve ALL OTHER slot/operation default modifiers before overwriting AttributeModifiers NBT
            snapshotOriginalAttrsIfAbsent(target);
            ensureExplicitAttributeModifiersTag(target);
            CompoundTag tag = target.getOrCreateTag();
            ListTag list = tag.getList("AttributeModifiers", Tag.TAG_COMPOUND);
            ListTag filtered = new ListTag();
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                String eAttr = entry.getString("AttributeName");
                String eSlot = entry.getString("Slot");
                int eOp = entry.getInt("Operation");
                if (attrId.toString().equals(eAttr)
                        && (eSlot.isEmpty() || slot.getName().equals(eSlot))
                        && eOp == opVal) {
                    continue;
                }
                filtered.add(entry);
            }
            tag.put("AttributeModifiers", filtered);

            // Record severed native/event slot+attr+op so ItemAttributeModifierEvent items cannot be infinitely duplicated
            ListTag severedList = tag.getList(TAG_SEVERED_ATTRS, Tag.TAG_STRING);
            boolean alreadyRecorded = false;
            for (int i = 0; i < severedList.size(); i++) {
                String existing = severedList.getString(i);
                if (opKey.equals(existing) || legacyKey.equals(existing)) {
                    alreadyRecorded = true;
                    break;
                }
            }
            if (!alreadyRecorded) {
                severedList.add(net.minecraft.nbt.StringTag.valueOf(opKey));
                tag.put(TAG_SEVERED_ATTRS, severedList);
            }

            // Also remove matching entries from ConceptItemGrafting's TAG_GRAFTED_ATTRS + TAG_GRAFTED_TRAITS (prevents ungraft dupe)
            if (tag.contains(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
                ListTag gAttrs = tag.getList(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
                for (int i = gAttrs.size() - 1; i >= 0; i--) {
                    CompoundTag ge = gAttrs.getCompound(i);
                    String gAttr = ge.getString("attr");
                    String gSlot = ge.getString("slot");
                    int gOp = ge.getInt("op");
                    if (attrId.toString().equals(gAttr) && matchesGraftedAttrSlot(gSlot, slot) && gOp == opVal) {
                        gAttrs.remove(i);
                    }
                }
                if (gAttrs.isEmpty()) {
                    tag.remove(ConceptItemGrafting.TAG_GRAFTED_ATTRS);
                }
            }
            if (tag.contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS, Tag.TAG_LIST)) {
                ListTag gTraits = tag.getList(ConceptItemGrafting.TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
                String matchKey = "attr:" + attrId;
                for (int i = gTraits.size() - 1; i >= 0; i--) {
                    CompoundTag gt = gTraits.getCompound(i);
                    String k = gt.getString("keyId");
                    if (matchKey.equals(k)) {
                        CompoundTag gp = gt.getCompound("paperTag");
                        String gSlot = gp.getString(JsonTraitPaperItem.TAG_ITEM_SLOT);
                        int gOp = gp.contains(JsonTraitPaperItem.TAG_ITEM_OP) ? gp.getInt(JsonTraitPaperItem.TAG_ITEM_OP) : 0;
                        if (gOp == opVal && (gSlot.isEmpty() || matchesGraftedAttrSlot(gSlot, slot)
                                || (!"head".equals(gSlot) && !"chest".equals(gSlot) && !"legs".equals(gSlot) && !"feet".equals(gSlot)
                                && (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)))) {
                            gTraits.remove(i);
                        }
                    } else if ("core_attrs".equals(k)) {
                        gTraits.remove(i);
                    }
                }
                if (gTraits.isEmpty()) {
                    tag.remove(ConceptItemGrafting.TAG_GRAFTED_TRAITS);
                }
            }

            String attrName = Component.translatable(attr.getDescriptionId()).getString();
            return JsonTraitPaperItem.createItemAttrPaper(attrId.toString(), extractedVal, opVal, slot.getName(), attrName, srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_DURABILITY) {
            CompoundTag tag = target.getOrCreateTag();
            if (tag.getBoolean(TAG_SEVERED_DURABILITY) || (!target.isDamageableItem() && !tag.getBoolean("Unbreakable"))) {
                return ItemStack.EMPTY;
            }
            snapshotOriginalUnbreakableIfAbsent(target);
            tag.putBoolean(TAG_SEVERED_DURABILITY, true);
            if (tag.getBoolean("Unbreakable")) {
                tag.remove("Unbreakable");
                tag.remove(ConceptItemGrafting.TAG_GRAFTED_UNBREAKABLE);
                if (tag.contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS, Tag.TAG_LIST)) {
                    ListTag gTraits = tag.getList(ConceptItemGrafting.TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
                    for (int i = gTraits.size() - 1; i >= 0; i--) {
                        if ("unbreakable".equals(gTraits.getCompound(i).getString("keyId"))) {
                            gTraits.remove(i);
                        }
                    }
                    if (gTraits.isEmpty()) {
                        tag.remove(ConceptItemGrafting.TAG_GRAFTED_TRAITS);
                    }
                }
                return JsonTraitPaperItem.createItemUnbreakablePaper(srcName);
            }
            tag.putBoolean("Unbreakable", true);
            if (target.isDamageableItem()) {
                target.setDamageValue(0);
            }
            return JsonTraitPaperItem.createItemSpecialPaper("item_prop:fragile", "耐久损耗性 (Durability Wear)", srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_FOOD) {
            FoodProperties food = target.getFoodProperties(null);
            CompoundTag tag = target.getOrCreateTag();
            if (food == null || tag.getBoolean(TAG_SEVERED_FOOD)) {
                return ItemStack.EMPTY;
            }
            tag.putBoolean(TAG_SEVERED_FOOD, true);
            Set<Integer> alreadySevered = getSeveredFoodEffectIndices(target);
            ListTag effList = new ListTag();
            var pairs = food.getEffects();
            for (int idx = 0; idx < pairs.size(); idx++) {
                if (alreadySevered.contains(idx)) {
                    continue;
                }
                var pair = pairs.get(idx);
                MobEffectInstance inst = pair.getFirst();
                if (inst != null) {
                    CompoundTag eTag = inst.save(new CompoundTag());
                    eTag.putFloat("prob", pair.getSecond());
                    effList.add(eTag);
                }
            }
            return JsonTraitPaperItem.createItemFoodPaper(food.getNutrition(), food.getSaturationModifier(), effList, srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL) {
            if (strParam.startsWith("ungraft:")) {
                int idx;
                try {
                    idx = Integer.parseInt(strParam.substring("ungraft:".length()));
                } catch (NumberFormatException e) {
                    return ItemStack.EMPTY;
                }
                return ConceptItemGrafting.ungraftAt(target, idx, srcName);
            }
            if (strParam.startsWith("frame:")) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(OobFrameConcept.TAG_SEVERED_FRAME)) {
                    return ItemStack.EMPTY;
                }
                String detectedFrame = OobFrameConcept.detectExtractableFrameKey(target);
                OobFrameConcept.FrameStyle style = strParam.equals(detectedFrame) ? OobFrameConcept.fromKey(strParam) : null;
                if (style == null) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(OobFrameConcept.TAG_SEVERED_FRAME, true);
                ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(target.getItem());
                boolean isExternalMod = itemId != null
                        && !"minecraft".equals(itemId.getNamespace())
                        && !AboveTheMemeMod.MOD_ID.equals(itemId.getNamespace());
                String frameLabel = isExternalMod
                        ? srcName + " 动态框体 · " + style.displayName() + "（含动态背景与特性）"
                        : style.displayName() + "（含动态背景与特性）";
                ItemStack paper = JsonTraitPaperItem.createItemSpecialPaper(strParam, frameLabel, srcName);
                if (itemId != null) {
                    paper.getOrCreateTag().putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID, itemId.toString());
                }
                return paper;
            }
            if (strParam.startsWith("potion:")) {
                List<MobEffectInstance> effs = new ArrayList<>(PotionUtils.getMobEffects(target));
                if (effs.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                String rest = strParam.substring("potion:".length());
                int removeIdx = 0;
                String expectedId = rest;
                int colonIdx = rest.indexOf(':');
                int secondColon = colonIdx > 0 ? rest.indexOf(':', colonIdx + 1) : -1;
                if (colonIdx > 0 && secondColon > colonIdx && Character.isDigit(rest.charAt(0))) {
                    try {
                        removeIdx = Integer.parseInt(rest.substring(0, colonIdx));
                        expectedId = rest.substring(colonIdx + 1);
                    } catch (NumberFormatException ignored) {
                        removeIdx = 0;
                    }
                }
                if (removeIdx < 0 || removeIdx >= effs.size()) {
                    return ItemStack.EMPTY;
                }
                MobEffectInstance picked = effs.get(removeIdx);
                ResourceLocation effId = ForgeRegistries.MOB_EFFECTS.getKey(picked.getEffect());
                if (effId == null || !expectedId.equals(effId.toString())) {
                    return ItemStack.EMPTY;
                }
                effs.remove(removeIdx);
                if (effs.isEmpty()) {
                    target.getOrCreateTag().remove("Potion");
                    target.getOrCreateTag().remove("CustomPotionEffects");
                } else {
                    PotionUtils.setPotion(target, Potions.EMPTY);
                    PotionUtils.setCustomEffects(target, effs);
                }
                return JsonTraitPaperItem.createEffectTraitPaper(effId, picked.getAmplifier(), picked.getDuration(), srcName);
            }
            if (strParam.startsWith("stew_effect:")
                    && (target.is(Items.SUSPICIOUS_STEW) || target.getItem() instanceof SuspiciousStewItem)
                    && target.hasTag() && target.getTag().contains(SuspiciousStewItem.EFFECTS_TAG, Tag.TAG_LIST)) {
                String rest = strParam.substring("stew_effect:".length());
                int colonIdx = rest.indexOf(':');
                if (colonIdx <= 0) {
                    return ItemStack.EMPTY;
                }
                int idx;
                try {
                    idx = Integer.parseInt(rest.substring(0, colonIdx));
                } catch (NumberFormatException e) {
                    return ItemStack.EMPTY;
                }
                String expectedId = rest.substring(colonIdx + 1);
                ListTag stewEffects = target.getTag().getList(SuspiciousStewItem.EFFECTS_TAG, Tag.TAG_COMPOUND);
                if (idx < 0 || idx >= stewEffects.size()) {
                    return ItemStack.EMPTY;
                }
                CompoundTag eTag = stewEffects.getCompound(idx);
                MobEffect stewEff = resolveStewEffect(eTag);
                ResourceLocation effId = stewEff != null ? ForgeRegistries.MOB_EFFECTS.getKey(stewEff) : null;
                if (stewEff == null || effId == null || !expectedId.equals(effId.toString())) {
                    return ItemStack.EMPTY;
                }
                int dur = eTag.contains(SuspiciousStewItem.EFFECT_DURATION_TAG)
                        ? Math.max(1, eTag.getInt(SuspiciousStewItem.EFFECT_DURATION_TAG))
                        : SuspiciousStewItem.DEFAULT_DURATION;
                stewEffects.remove(idx);
                if (stewEffects.isEmpty()) {
                    target.getTag().remove(SuspiciousStewItem.EFFECTS_TAG);
                } else {
                    target.getTag().put(SuspiciousStewItem.EFFECTS_TAG, stewEffects);
                }
                return JsonTraitPaperItem.createEffectTraitPaper(effId, 0, dur, srcName);
            }
            if (strParam.startsWith("food_effect:")) {
                if (isFoodSevered(target)) {
                    return ItemStack.EMPTY;
                }
                int idx;
                try {
                    idx = Integer.parseInt(strParam.substring("food_effect:".length()));
                } catch (NumberFormatException e) {
                    return ItemStack.EMPTY;
                }
                FoodProperties food = target.getFoodProperties(null);
                if (food == null || idx < 0 || idx >= food.getEffects().size()) {
                    return ItemStack.EMPTY;
                }
                Set<Integer> severedSet = new HashSet<>(getSeveredFoodEffectIndices(target));
                if (!severedSet.add(idx)) {
                    return ItemStack.EMPTY;
                }
                int[] nextArr = severedSet.stream().mapToInt(Integer::intValue).toArray();
                target.getOrCreateTag().putIntArray(TAG_SEVERED_FOOD_EFFECTS, nextArr);
                MobEffectInstance effInst = food.getEffects().get(idx).getFirst();
                ResourceLocation effId = effInst != null ? ForgeRegistries.MOB_EFFECTS.getKey(effInst.getEffect()) : null;
                return effId != null
                        ? JsonTraitPaperItem.createEffectTraitPaper(effId, effInst.getAmplifier(), effInst.getDuration(), srcName)
                        : ItemStack.EMPTY;
            }
            if ("food_always_eat".equals(strParam)) {
                FoodProperties food = target.getFoodProperties(null);
                if (isFoodSevered(target) || food == null || !food.canAlwaysEat()) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_ALWAYS_EAT)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_ALWAYS_EAT, true);
                return JsonTraitPaperItem.createItemSpecialPaper("food_always_eat", "随时可食用 (Always Eat)", srcName);
            }
            if ("item_prop:foil".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_FOIL)
                        || (!target.hasFoil() && !isFoilSevered(target))
                        || ConceptBladeAttachment.isConceptBlade(target)
                        || ConceptItemGrafting.hasGraftedFoil(target)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FOIL, true);
                return JsonTraitPaperItem.createItemSpecialPaper("item_prop:foil", "附魔紫光光泽 (Foil)", srcName);
            }
            if ("item_prop:fire_resistant".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (!target.getItem().isFireResistant() || tag.getBoolean(TAG_SEVERED_FIRE_RESIST)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FIRE_RESIST, true);
                return JsonTraitPaperItem.createItemSpecialPaper("item_prop:fire_resistant", "防火耐岩浆 (Fire Resistant)", srcName);
            }
            if (strParam.startsWith("item_prop:max_stack:")) {
                int baseMaxStack = target.getItem().getMaxStackSize(target);
                CompoundTag tag = target.getOrCreateTag();
                if (baseMaxStack <= 1 || !strParam.equals("item_prop:max_stack:" + baseMaxStack)
                        || tag.getBoolean(TAG_SEVERED_MAX_STACK)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_MAX_STACK, true);
                return JsonTraitPaperItem.createItemSpecialPaper(strParam, "堆叠上限 (" + baseMaxStack + ")", srcName);
            }
            if (strParam.startsWith("item_prop:burn_time:")) {
                int baseBurnTime = ForgeHooks.getBurnTime(target, RecipeType.SMELTING);
                CompoundTag tag = target.getOrCreateTag();
                if (baseBurnTime <= 0 || !strParam.equals("item_prop:burn_time:" + baseBurnTime)
                        || tag.getBoolean(TAG_SEVERED_FUEL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FUEL, true);
                return JsonTraitPaperItem.createItemSpecialPaper(strParam, "熔炉燃料值 (" + baseBurnTime + "t)", srcName);
            }
            if ("pearl:teleport".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (!target.is(Items.ENDER_PEARL) || tag.getBoolean(TAG_SEVERED_PEARL_TP)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_PEARL_TP, true);
                return JsonTraitPaperItem.createItemSpecialPaper("pearl:teleport", "末影落点瞬移 (Pearl Teleport)", srcName);
            }
            if ("pearl:recoil".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (!target.is(Items.ENDER_PEARL) || tag.getBoolean(TAG_SEVERED_PEARL_RECOIL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_PEARL_RECOIL, true);
                return JsonTraitPaperItem.createItemSpecialPaper("pearl:recoil", "末影摔落反伤 (+5)", srcName);
            }
            if (strParam.startsWith("block_flow:")) {
                String flowKey = strParam.substring("block_flow:".length());
                boolean validFlow = ("fluid_flow_water".equals(flowKey) && target.is(Items.WATER_BUCKET))
                        || ("fluid_flow_lava".equals(flowKey) && target.is(Items.LAVA_BUCKET))
                        || ("fluid_flow_fire".equals(flowKey) && (target.is(Items.FLINT_AND_STEEL) || target.is(Items.FIRE_CHARGE)));
                CompoundTag tag = target.getOrCreateTag();
                if (!validFlow || tag.getBoolean(TAG_SEVERED_FLOW)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FLOW, true);
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, flowKey, srcName);
            }
            if (strParam.startsWith("block_special:")) {
                if (!(target.getItem() instanceof BlockItem bi)) {
                    return ItemStack.EMPTY;
                }
                String spKind = strParam.substring("block_special:".length());
                String detectedSp = BlockMechanicManager.detectBlockSpecialKindFromBlock(bi.getBlock());
                CompoundTag tag = target.getOrCreateTag();
                if (detectedSp.isEmpty() || !detectedSp.equals(spKind) || tag.getBoolean(TAG_SEVERED_BLOCK_SPECIAL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_SPECIAL, true);
                ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "";
                float hardness = bi.getBlock().defaultDestroyTime();
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, spKind, srcName, blockIdStr, hardness, 0);
            }
            if (strParam.startsWith("block_light:")) {
                if (!(target.getItem() instanceof BlockItem bi)) {
                    return ItemStack.EMPTY;
                }
                int blkLight = bi.getBlock().defaultBlockState().getLightEmission();
                CompoundTag tag = target.getOrCreateTag();
                if (blkLight <= 0 || tag.getBoolean(TAG_SEVERED_BLOCK_LIGHT)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_LIGHT, true);
                ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "";
                float hardness = bi.getBlock().defaultDestroyTime();
                ItemStack lightPaper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_LIGHT, "", srcName, blockIdStr, hardness, 0);
                lightPaper.getOrCreateTag().putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, net.minecraft.util.Mth.clamp(blkLight, 1, 15));
                return lightPaper;
            }
            if ("block_ui".equals(strParam) && target.getItem() instanceof BlockItem bi) {
                CompoundTag tag = target.getOrCreateTag();
                if (!BlockUiGraftManager.hasBlockItemFunctionalUi(bi.getBlock()) || tag.getBoolean(TAG_SEVERED_BLOCK_UI)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_UI, true);
                ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "minecraft:crafting_table";
                CompoundTag stateNbt = NbtUtils.writeBlockState(bi.getBlock().defaultBlockState());
                CompoundTag beNbt = tag.contains("BlockEntityTag", Tag.TAG_COMPOUND)
                        ? tag.getCompound("BlockEntityTag").copy() : new CompoundTag();
                boolean hasBe = bi.getBlock() instanceof EntityBlock || !beNbt.isEmpty();
                return JsonTraitPaperItem.createBlockUiPaper(blockIdStr, srcName, stateNbt, hasBe, beNbt, "", 0L);
            }
            if (strParam.startsWith("block_gravity:")) {
                if (!(target.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof FallingBlock)) {
                    return ItemStack.EMPTY;
                }
                boolean isAnvil = bi.getBlock() instanceof AnvilBlock;
                String expected = isAnvil ? "block_gravity:anvil" : "block_gravity:sand";
                CompoundTag tag = target.getOrCreateTag();
                if (!expected.equals(strParam) || tag.getBoolean(TAG_SEVERED_BLOCK_GRAVITY)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_GRAVITY, true);
                String gKind = isAnvil ? "gravity:anvil" : "gravity:sand";
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_PHYSICS, gKind,
                        "gravity:anvil".equals(gKind) ? "重压重力下落（铁砧）" : "物理重力下落（沙砾）", srcName);
            }
            if ("block_bounce".equals(strParam)) {
                if (!(target.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof SlimeBlock)) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_BOUNCE)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_BOUNCE, true);
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "bounce_slime", "史莱姆弹性回弹 (Bounce)", srcName);
            }
            if ("block_slippery".equals(strParam)) {
                if (!(target.getItem() instanceof BlockItem)) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_SLIPPERY)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_SLIPPERY, true);
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "slippery_ice", "极低摩擦超滑冰面 (Slippery)", srcName);
            }
            if (strParam.startsWith("block_sticky:")) {
                if (!(target.getItem() instanceof BlockItem bi)
                        || !(bi.getBlock() instanceof HoneyBlock || bi.getBlock() instanceof WebBlock)) {
                    return ItemStack.EMPTY;
                }
                String expected = (bi.getBlock() instanceof HoneyBlock) ? "block_sticky:honey" : "block_sticky:cobweb";
                CompoundTag tag = target.getOrCreateTag();
                if (!expected.equals(strParam) || tag.getBoolean(TAG_SEVERED_BLOCK_STICKY)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_STICKY, true);
                String sk = "block_sticky:honey".equals(strParam) ? "sticky_honey" : "sticky_cobweb";
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, sk,
                        "sticky_honey".equals(sk) ? "蜂蜜贴壁粘滞 (Sticky Honey)" : "蛛网粘滞缠绕 (Sticky Web)", srcName);
            }
            if ("block_transparency".equals(strParam)) {
                if (!(target.getItem() instanceof BlockItem)) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_TRANSPARENCY)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_TRANSPARENCY, true);
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_transparent", "透明透光性 (Transparency)", srcName);
            }
            if ("block_opacity".equals(strParam)) {
                if (!(target.getItem() instanceof BlockItem)) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_OPACITY)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_OPACITY, true);
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_opaque", "不透明遮光性 (Opacity)", srcName);
            }
            if ("block_explosive".equals(strParam)) {
                if (!(target.getItem() instanceof BlockItem bi)
                        || !(bi.getBlock() instanceof TntBlock || bi.getBlock() instanceof BedBlock || bi.getBlock() instanceof RespawnAnchorBlock)) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_EXPLOSIVE)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_EXPLOSIVE, true);
                return JsonTraitPaperItem.createGenericConceptPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive", "引爆爆炸法则 (Explosive)", srcName);
            }
            if ("block_blast".equals(strParam)) {
                if (!(target.getItem() instanceof BlockItem bi)
                        || (bi.getBlock().defaultDestroyTime() >= 0 && bi.getBlock().getExplosionResistance() < 100.0f)) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_BLAST)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_BLAST, true);
                ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "";
                float hardness = bi.getBlock().defaultDestroyTime();
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_BLAST, "", srcName, blockIdStr, hardness, 0);
            }
            ResourceLocation srcItemId = ForgeRegistries.ITEMS.getKey(target.getItem());
            boolean isModdedItem = srcItemId != null
                    && !"minecraft".equals(srcItemId.getNamespace())
                    && !AboveTheMemeMod.MOD_ID.equals(srcItemId.getNamespace());
            boolean validSpecial;
            if ("skill:totem".equals(strParam)) {
                validSpecial = target.is(Items.TOTEM_OF_UNDYING);
            } else if ("skill:elytra".equals(strParam)) {
                validSpecial = target.is(Items.ELYTRA) || target.getItem() instanceof ElytraItem;
            } else if (srcItemId != null && strParam.equals("item_power:" + srcItemId)
                    && !AboveTheMemeMod.MOD_ID.equals(srcItemId.getNamespace())) {
                validSpecial = (isModdedItem && !describeModdedCallbacks(target.getItem()).isEmpty())
                        || describeVanillaItemPower(target) != null;
            } else {
                validSpecial = false;
            }
            if (!validSpecial) {
                return ItemStack.EMPTY;
            }
            CompoundTag tag = target.getOrCreateTag();
            if (tag.getBoolean(TAG_SEVERED_SPECIAL)) {
                return ItemStack.EMPTY;
            }
            tag.putBoolean(TAG_SEVERED_SPECIAL, true);
            boolean copySourceItem = !"skill:totem".equals(strParam) && !"skill:elytra".equals(strParam);
            String paperLabel;
            if ("skill:totem".equals(strParam)) {
                paperLabel = "不死图腾替死机制";
            } else if ("skill:elytra".equals(strParam)) {
                paperLabel = "鞘翅浮空滑翔翼";
            } else {
                String[] vanillaDesc = describeVanillaItemPower(target);
                if (vanillaDesc != null && vanillaDesc.length > 0 && vanillaDesc[0] != null) {
                    paperLabel = vanillaDesc[0].replaceFirst("^\\[[^\\]]+\\]\\s*", "");
                } else {
                    paperLabel = srcName + " 器物权能";
                }
            }
            ItemStack paper = JsonTraitPaperItem.createItemSpecialPaper(
                    strParam,
                    paperLabel,
                    srcName,
                    copySourceItem ? srcItemId : null,
                    copySourceItem ? target.getTag() : null
            );
            if (copySourceItem) {
                try {
                    CompoundTag serialized = target.serializeNBT();
                    if (serialized.contains("ForgeCaps", Tag.TAG_COMPOUND)) {
                        CompoundTag caps = serialized.getCompound("ForgeCaps").copy();
                        if (!caps.isEmpty() && isTagWithinBytes(caps, 16 * 1024)) {
                            paper.getOrCreateTag().put("source_item_caps", caps);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return paper;
        }

        return ItemStack.EMPTY;
    }

    @javax.annotation.Nullable
    private static MobEffect resolveStewEffect(CompoundTag eTag) {
        if (eTag == null) {
            return null;
        }
        if (eTag.contains("forge:effect_id", Tag.TAG_STRING)) {
            ResourceLocation rl = ResourceLocation.tryParse(eTag.getString("forge:effect_id"));
            MobEffect custom = rl != null ? ForgeRegistries.MOB_EFFECTS.getValue(rl) : null;
            if (custom != null) {
                return custom;
            }
        }
        if (eTag.contains(SuspiciousStewItem.EFFECT_ID_TAG, Tag.TAG_ANY_NUMERIC)) {
            return MobEffect.byId(eTag.getInt(SuspiciousStewItem.EFFECT_ID_TAG));
        }
        return null;
    }

    private static EquipmentSlot findSlotByName(String name) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getName().equals(name)) {
                return slot;
            }
        }
        return null;
    }

    private static String[] describeVanillaItemPower(ItemStack stack) {
        Item item = stack.getItem();
        if (stack.is(Items.ENDER_PEARL)) {
            return new String[]{"[物品权能] 空间折跃 (末影珍珠)", "切下即废除原珍珠投掷瞬移；贴给任意物品后右键即可凭空发射末影珍珠！"};
        }
        if (stack.is(Items.ENDER_EYE)) {
            return new String[]{"[物品权能] 终末寻踪 (末影之眼)", "切下后可移植给任意物品，右键释放末影之眼探路！"};
        }
        if (stack.is(Items.SNOWBALL) || stack.is(Items.EGG)) {
            return new String[]{"[物品权能] 概念投掷物 (" + stack.getHoverName().getString() + ")", "切下移植给任意物品，右键即可无限发射该投掷物！"};
        }
        if (stack.is(Items.EXPERIENCE_BOTTLE)) {
            return new String[]{"[物品权能] 附魔精华喷涌 (附魔之瓶)", "切下移植后右键任意物品可抛出附魔之瓶！"};
        }
        if (stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET) || stack.is(Items.POWDER_SNOW_BUCKET)
                || stack.is(Items.MILK_BUCKET) || stack.is(Items.BUCKET)) {
            return new String[]{"[物品权能] 流体容器操控 (" + stack.getHoverName().getString() + ")", "切下废除原桶；贴给任意工具或木棍即可直接汲取/倾倒对应流体或清状态！"};
        }
        if (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE)) {
            return new String[]{"[物品权能] 烈焰引燃权能 (" + stack.getHoverName().getString() + ")", "切下废除原物品点火能力；贴给任意物品右键即可点火或发射火球！"};
        }
        if (stack.is(Items.FIREWORK_ROCKET)) {
            return new String[]{"[物品权能] 烟花推力推进 (烟花火箭)", "切下移植给任意物品，滑翔或平地右键即可释放烟花推进！"};
        }
        if (stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.TRIDENT)) {
            return new String[]{"[物品权能] 远程投射权能 (" + stack.getHoverName().getString() + ")", "切下废除原武器射击；贴给木棍或任意工具即可蓄力射箭/掷三叉戟！"};
        }
        if (stack.is(Items.SHIELD)) {
            return new String[]{"[物品权能] 格挡反震壁障 (盾牌)", "切下废除原盾格挡；贴给任意武器或木棍按住右键即可举盾防身！"};
        }
        if (stack.is(Items.FISHING_ROD)) {
            return new String[]{"[物品权能] 虚空抛竿钩爪 (钓鱼竿)", "切下废除原钓竿；贴给任意物品右键即可抛竿拉拽实体！"};
        }
        if (stack.is(Items.BONE_MEAL)) {
            return new String[]{"[物品权能] 催熟生长精华 (骨粉)", "切下移植后贴给任意物品右键方块即可催熟作物/树苗！"};
        }
        if (stack.is(Items.CHORUS_FRUIT)) {
            return new String[]{"[物品权能] 随机相位瞬移 (紫颂果)", "切下后可移植到任意物品触发紫颂瞬移！"};
        }
        if (stack.is(Items.SPYGLASS) || stack.is(Items.GOAT_HORN) || stack.is(Items.SHEARS)
                || stack.is(Items.LEAD) || stack.is(Items.NAME_TAG) || stack.is(Items.BRUSH)) {
            return new String[]{"[物品权能] 交互机制 (" + stack.getHoverName().getString() + ")", "切下废除原交互效果；贴给任意物品可代理触发该物品权能！"};
        }
        if (stack.is(Items.COMPASS) || stack.is(Items.RECOVERY_COMPASS)) {
            return new String[]{"[物品权能] 概念定向罗盘 (" + stack.getHoverName().getString() + ")", "切下后可移植给任意物品；作为代理器物随身运作！"};
        }
        if (stack.is(Items.CLOCK)) {
            return new String[]{"[物品权能] 时光钟摆器物 (" + stack.getHoverName().getString() + ")", "切下后可移植给任意物品；作为代理器物随身运作！"};
        }
        if (item instanceof BoatItem || item instanceof MinecartItem || item instanceof SpawnEggItem
                || item instanceof DyeItem || item instanceof PotionItem
                || item instanceof SplashPotionItem || item instanceof LingeringPotionItem) {
            return new String[]{"[物品权能] " + stack.getHoverName().getString() + " 施放机制", "切下后原物品失效；贴给任意物品即可施放其右键效果！"};
        }
        if (hasCustomInteractiveBehavior(item)) {
            return new String[]{"[物品权能] " + stack.getHoverName().getString() + " 交互权能", "切下即废除原物品交互；贴给任意物品可代理触发其机制！"};
        }
        return null;
    }

    public static boolean overridesInventoryTick(Item item) {
        if (item == null || item.getClass() == BlockItem.class) {
            return false;
        }
        return MOD_INV_TICK_CACHE.computeIfAbsent(item.getClass(), cls -> {
            Class<?> c = cls;
            while (c != null && c != Item.class && c != BlockItem.class && c != Object.class) {
                try {
                    for (Method m : c.getDeclaredMethods()) {
                        String n = m.getName();
                        if (("inventoryTick".equals(n) || "m_6883_".equals(n))
                                && m.getParameterCount() == 4) {
                            Class<?>[] p = m.getParameterTypes();
                            if (p[0] == Level.class && p[1] == Entity.class
                                    && p[2] == int.class && p[3] == boolean.class) {
                                return true;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                c = c.getSuperclass();
            }
            return false;
        });
    }

    public static boolean overridesArmorTick(Item item) {
        if (item == null || item.getClass() == BlockItem.class) {
            return false;
        }
        Class<?> c = item.getClass();
        while (c != null && c != Item.class && c != BlockItem.class && c != Object.class) {
            try {
                for (Method m : c.getDeclaredMethods()) {
                    if ("onArmorTick".equals(m.getName()) && m.getParameterCount() == 3) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p[0] == ItemStack.class && p[1] == Level.class && net.minecraft.world.entity.player.Player.class.isAssignableFrom(p[2])) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return false;
    }

    private static boolean hasCustomInteractiveBehavior(Item item) {
        if (item == null || item.getClass() == BlockItem.class) {
            return false;
        }
        return CUSTOM_INTERACT_CACHE.computeIfAbsent(item.getClass(), cls -> !describeModdedCallbacks(item).isEmpty());
    }

    private static String describeModdedCallbacks(Item item) {
        if (item == null || item.getClass() == BlockItem.class) {
            return "";
        }
        return MOD_CALLBACK_CACHE.computeIfAbsent(item.getClass(), cls -> {
            Set<String> tags = new java.util.LinkedHashSet<>();
            Class<?> c = cls;
            while (c != null && c != Item.class && c != BlockItem.class && c != Object.class) {
                try {
                    for (Method m : c.getDeclaredMethods()) {
                        String n = m.getName();
                        if ("use".equals(n) || "m_7203_".equals(n)) {
                            tags.add("右键技");
                        } else if ("useOn".equals(n) || "m_6225_".equals(n) || "onItemUseFirst".equals(n)) {
                            tags.add("方块交互");
                        } else if ("interactLivingEntity".equals(n) || "m_6880_".equals(n)) {
                            tags.add("生物交互");
                        } else if ("releaseUsing".equals(n) || "m_5551_".equals(n) || "onUseTick".equals(n)
                                || "m_5929_".equals(n) || "finishUsingItem".equals(n) || "m_5922_".equals(n)) {
                            tags.add("蓄力技");
                        } else if ("hurtEnemy".equals(n) || "m_7579_".equals(n) || "onLeftClickEntity".equals(n)) {
                            tags.add("左键特效");
                        } else if ("onEntitySwing".equals(n)) {
                            tags.add("挥空剑气");
                        } else if ("inventoryTick".equals(n) || "m_6883_".equals(n) || "onArmorTick".equals(n)) {
                            tags.add("背包被动");
                        } else if ("mineBlock".equals(n) || "m_6813_".equals(n) || "onBlockStartBreak".equals(n)
                                || "getDestroySpeed".equals(n) || "m_8102_".equals(n)
                                || "isCorrectToolForDrops".equals(n) || "m_8096_".equals(n)
                                || "canPerformAction".equals(n)) {
                            tags.add("工具挖掘");
                        } else if ("canElytraFly".equals(n) || "elytraFlightTick".equals(n)) {
                            tags.add("飞行鞘翅");
                        }
                    }
                } catch (Throwable ignored) {
                }
                c = c.getSuperclass();
            }
            return String.join("·", tags);
        });
    }

    private static boolean isTagWithinBytes(CompoundTag tag, int maxBytes) {
        if (tag == null) {
            return true;
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(256);
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                NbtIo.write(tag, dos);
            }
            return baos.size() <= maxBytes;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static AttributeModifier.Operation selectPrimaryOperation(java.util.Collection<AttributeModifier> mods) {
        AttributeModifier.Operation best = AttributeModifier.Operation.MULTIPLY_TOTAL;
        for (AttributeModifier m : mods) {
            if (m.getOperation().toValue() < best.toValue()) {
                best = m.getOperation();
            }
        }
        return best;
    }

    private static Set<String> getSeveredAttrKeySet(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_SEVERED_ATTRS, Tag.TAG_LIST)) {
            return Collections.emptySet();
        }
        ListTag list = stack.getTag().getList(TAG_SEVERED_ATTRS, Tag.TAG_STRING);
        Set<String> set = new HashSet<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            set.add(list.getString(i));
        }
        return set;
    }

    private static boolean matchesGraftedAttrSlot(String gSlot, EquipmentSlot slot) {
        if (gSlot == null || gSlot.isEmpty()) {
            return true;
        }
        if ("any_hand".equals(gSlot)) {
            return slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
        }
        return slot.getName().equals(gSlot);
    }

    private static boolean hasGraftedAttrForSlotOp(ItemStack stack, EquipmentSlot slot, String attrId, int opVal) {
        if (!stack.hasTag() || !stack.getTag().contains(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            return false;
        }
        ListTag gAttrs = stack.getTag().getList(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        for (int i = 0; i < gAttrs.size(); i++) {
            CompoundTag ge = gAttrs.getCompound(i);
            if (attrId.equals(ge.getString("attr"))
                    && ge.getInt("op") == opVal
                    && matchesGraftedAttrSlot(ge.getString("slot"), slot)) {
                return true;
            }
        }
        return false;
    }

    private static void ensureExplicitAttributeModifiersTag(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("AttributeModifiers", Tag.TAG_LIST)) {
            return;
        }
        ListTag list = new ListTag();
        for (EquipmentSlot slot : RELEVANT_SLOTS) {
            Multimap<Attribute, AttributeModifier> defaults = stack.getItem().getAttributeModifiers(slot, stack);
            for (Map.Entry<Attribute, AttributeModifier> entry : defaults.entries()) {
                ResourceLocation attrId = ForgeRegistries.ATTRIBUTES.getKey(entry.getKey());
                if (attrId == null) {
                    continue;
                }
                CompoundTag mTag = entry.getValue().save();
                mTag.putString("AttributeName", attrId.toString());
                mTag.putString("Slot", slot.getName());
                list.add(mTag);
            }
        }
        stack.getOrCreateTag().put("AttributeModifiers", list);
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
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
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.TransparentBlock;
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
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Universal inspector & severer for ANY ItemStack (attributes, enchantments, durability/unbreakable,
 * food properties, potions, totems, elytra, modded item abilities, and previously grafted concepts).
 */
public final class ItemMechanicInspector {

    private static String observationDetail(String observed, String instructions) {
        if (observed.length()>7600) {
            int end=observed.lastIndexOf('\n',7600);
            observed=observed.substring(0,Math.max(0,end))+"\n较早记录已省略";
        }
        return observed+"\n"+instructions;
    }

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


    public static boolean isFoodSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_FOOD);
    }

    public static boolean hasSeveredFoodEffects(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack)
                && StackData.getTag(stack).contains(TAG_SEVERED_FOOD_EFFECTS, Tag.TAG_INT_ARRAY)
                && StackData.getTag(stack).getIntArray(TAG_SEVERED_FOOD_EFFECTS).length > 0;
    }

    public static Set<Integer> getSeveredFoodEffectIndices(@javax.annotation.Nullable ItemStack stack) {
        if (!hasSeveredFoodEffects(stack)) {
            return Collections.emptySet();
        }
        int[] arr = StackData.getTag(stack).getIntArray(TAG_SEVERED_FOOD_EFFECTS);
        Set<Integer> out = new HashSet<>(arr.length);
        for (int v : arr) {
            out.add(v);
        }
        return out;
    }

    public static boolean isAlwaysEatSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_ALWAYS_EAT);
    }

    public static boolean isFoilSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_FOIL);
    }

    public static boolean isFireResistantSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_FIRE_RESIST);
    }

    public static boolean isMaxStackSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_MAX_STACK);
    }

    public static boolean isFuelSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_FUEL);
    }

    public static boolean isPearlTeleportSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_PEARL_TP);
    }

    public static boolean isPearlRecoilSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(TAG_SEVERED_PEARL_RECOIL);
    }

    public static boolean isSpecialSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && !ConceptBladeAttachment.isConceptBlade(stack)
                && StackData.hasTag(stack)
                && StackData.getTag(stack).getBoolean(TAG_SEVERED_SPECIAL);
    }

    public static boolean isFlowSevered(@javax.annotation.Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && StackData.hasTag(stack)
                && StackData.getTag(stack).getBoolean(TAG_SEVERED_FLOW);
    }

    public static void snapshotOriginalEnchsIfAbsent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = StackData.getOrCreateTag(stack);
        if (tag.getBoolean(TAG_ORIG_ENCHS_SAVED)) {
            return;
        }
        tag.putBoolean(TAG_ORIG_ENCHS_SAVED, true);
        var rows = ItemEnchantments.rows(stack);
        if (!rows.isEmpty()) tag.put(ItemEnchantments.isBook(stack) ? TAG_ORIG_STORED_ENCHS : TAG_ORIG_ENCHS, rows);
    }

    public static void snapshotOriginalAttrsIfAbsent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = StackData.getOrCreateTag(stack);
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
        CompoundTag tag = StackData.getOrCreateTag(stack);
        if (tag.getBoolean(TAG_ORIG_UNBREAKABLE_SAVED)) {
            return;
        }
        tag.putBoolean(TAG_ORIG_UNBREAKABLE_SAVED, true);
        tag.putBoolean(TAG_ORIG_UNBREAKABLE, tag.getBoolean("Unbreakable"));
    }

    public static boolean hasAnySeveredModification(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
            return false;
        }
        CompoundTag tag = StackData.getTag(stack);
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
                || ToolRatings.altered(stack)
                || tag.getBoolean(PlacementPower.CUT)
                || tag.getBoolean(IngredientPower.CUT)
                || tag.getBoolean(LoomPattern.CUT)
                || tag.getBoolean(UpgradePart.CUT)
                || tag.getBoolean(MountArmor.CUT)
                || tag.getBoolean(ArmorShell.CUT)
                || tag.getInt(BlockMechanicManager.SEVERED_MASK) != 0 || tag.getInt(BlockEssence.LOST) != 0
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

    private static void appendGrafts(ItemStack stack, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        ListTag grafts = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i = 0; i < grafts.size(); i++) {
            CompoundTag graft = grafts.getCompound(i);
            CompoundTag paper = graft.getCompound("paperTag");
            String key = graft.getString("keyId");
            if (key.isEmpty()) key = paper.getString(JsonTraitPaperItem.TAG_KEY_ID);
            String prefix = ConceptBranch.paperPrefix(key, "");
            // Rule papers include a wrapper in the item name. Keep computed stats for food and effects.
            String label = graft.getString("label");
            String original = paper.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);
            if ((!prefix.isEmpty() || label.isBlank()) && !original.isBlank()) label = original;
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, i, "ungraft:" + i,
                    (prefix.isEmpty() ? "[已赋予概念] " : prefix) + (label.isBlank() ? "移植特性" : label),
                    CarrierEffects.itemInstructions(stack, graft), false, paper.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)));
        }
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectItemEntries(ItemStack stack) {
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        if (stack == null || stack.isEmpty() || FluidBody.occupied(stack)) {
            return entries;
        }
        String srcName = stack.getHoverName().getString();

        if (stack.getItem() instanceof com.abovethememe.item.AuthorBrushItem
                || stack.getItem() instanceof com.abovethememe.item.ConceptKnifeItem) {
            ItemEnchantments.describe(stack,entries);
            // MEME-002 and MEME-005 are both 10+ Meta layers: Concept Knife only peels AUTHOR_MANUSCRIPT frame & user grafts
            String frameKey = stack.getItem() instanceof com.abovethememe.item.ConceptKnifeItem ? "" : OobFrameConcept.detectExtractableFrameKey(stack);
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
            appendGrafts(stack, entries);
            return entries;
        }

        BlockEssence.appendItem(entries, stack);
        ItemEnchantments.describe(stack,entries);

        // 2. Attribute Modifiers (MAINHAND, OFFHAND, Armor slots) - list EVERY distinct Operation separately
        Set<String> seenSlotAttrOp = new HashSet<>();
        Set<String> severedAttrKeys = getSeveredAttrKeySet(stack);
        for (EquipmentSlot slot : RELEVANT_SLOTS) {
            Multimap<Attribute, AttributeModifier> mods = StackData.getAttributeModifiers(stack, slot);
            if (mods.isEmpty()) {
                continue;
            }
            for (Attribute attr : mods.keySet()) {
                ResourceLocation attrId = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(attr);
                if (attrId == null) {
                    continue;
                }
                var slotModCol = mods.get(attr);
                String legacyKey = slot.getName() + "|" + attrId;
                for (AttributeModifier.Operation op : AttributeModifier.Operation.values()) {
                    boolean hasOp = false;
                    double total = 0.0;
                    for (AttributeModifier m : slotModCol) {
                        if (m.operation() == op) {
                            hasOp = true;
                            total += m.amount();
                        }
                    }
                    if (!hasOp || Math.abs(total) <= 1e-4) {
                        continue;
                    }
                    String opKey = legacyKey + "|" + op.id();
                    if (!seenSlotAttrOp.add(opKey)) {
                        continue;
                    }
                    boolean severed = severedAttrKeys.contains(opKey) || severedAttrKeys.contains(legacyKey);
                    if (severed && !hasGraftedAttrForSlotOp(stack, slot, attrId.toString(), op.id())) {
                        continue;
                    }
                    String attrName = Component.translatable(attr.getDescriptionId()).getString();
                    boolean saturated = Double.isInfinite(total);
                    total = AttributeAmounts.transferable(attr, op.id(), total);
                    if (!Double.isFinite(total)) {
                        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                                OpenTraitSeverScreenPacket.KIND_ITEM_ATTR, op.id(), opKey,
                                "[仅查看] " + attrName + " · 数值超出范围",
                                "该装备的属性值不是有限数值，保留在原装备上", true));
                        continue;
                    }
                    String valStr = saturated ? String.format(Locale.ROOT,
                            "原装备为无穷加成，按该属性的有效范围提取 %+.2f", total) : switch (op) {
                        case ADD_VALUE -> String.format(Locale.ROOT, "当前加成 %+.2f（切下提取并可跨物品赋予）", total);
                        case ADD_MULTIPLIED_BASE -> String.format(Locale.ROOT, "当前基础倍率 %+.1f%%（切下提取并可跨物品赋予）", total * 100.0);
                        case ADD_MULTIPLIED_TOTAL -> String.format(Locale.ROOT, "当前总倍率 %+.1f%%（切下提取并可跨物品赋予）", total * 100.0);
                    };
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_ITEM_ATTR,
                            op.id(),
                            opKey,
                            "[物品属性·" + slot.getName() + "] " + attrName,
                            valStr,
                            false
                    ));
                }
            }
        }

        // 3. Durability / Unbreakable
        CompoundTag tag = StackData.getTag(stack);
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
        FoodProperties food = NativeMeal.has(stack) ? null : stack.getFoodProperties(null);
        boolean foodSevered = tag != null && tag.getBoolean(TAG_SEVERED_FOOD);
        if (food != null) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_FOOD,
                    food.nutrition(),
                    "food",
                    String.format(Locale.ROOT, "[食物机制] 饱食度 %d · 饱和倍率 %.1f", food.nutrition(), com.abovethememe.port.Port.saturationModifier(food)),
                    foodSevered ? "已失去可食用营养" : "切下即令目标失去食用价值，可赋予木棍/武器变得能吃",
                    foodSevered
            ));
            if (!foodSevered) {
                Set<Integer> severedEffIndices = getSeveredFoodEffectIndices(stack);
                var foodEffs = food.effects();
                for (int idx = 0; idx < foodEffs.size(); idx++) {
                    MobEffectInstance effInst = foodEffs.get(idx).effect();
                    float prob = foodEffs.get(idx).probability();
                    if (effInst == null) {
                        continue;
                    }
                    String effTitle = effInst.getEffect().value().getDisplayName().getString()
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
        List<MobEffectInstance> potionEffects = NativeMeal.cut(stack) ? List.of() : PotionUtils.getMobEffects(stack);
        for (int idx = 0; idx < potionEffects.size(); idx++) {
            MobEffectInstance effInst = potionEffects.get(idx);
            if (effInst == null) {
                continue;
            }
            ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effInst.getEffect().value());
            if (effId != null) {
                String effTitle = effInst.getEffect().value().getDisplayName().getString()
                        + (effInst.getAmplifier() > 0 ? " Lv." + (effInst.getAmplifier() + 1) : "")
                        + (effInst.getEffect().value().isInstantenous() ? "" : " (" + Math.max(1, effInst.getDuration() / 20) + "s)");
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
        if (!NativeMeal.cut(stack) && (stack.is(Items.SUSPICIOUS_STEW) || stack.getItem() instanceof SuspiciousStewItem)
                && stack.has(net.minecraft.core.component.DataComponents.SUSPICIOUS_STEW_EFFECTS)) {
            ListTag stewEffects = StackData.stew(stack);
            for (int idx = 0; idx < stewEffects.size(); idx++) {
                CompoundTag eTag = stewEffects.getCompound(idx);
                MobEffect stewEff = resolveStewEffect(eTag);
                ResourceLocation effId = stewEff != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(stewEff) : null;
                if (stewEff != null && effId != null) {
                    int dur = eTag.contains("EffectDuration")
                            ? Math.max(1, eTag.getInt("EffectDuration"))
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
        boolean specialSevered = NativeMeal.cut(stack) || tag != null && tag.getBoolean(TAG_SEVERED_SPECIAL);
        var plan = InheritanceEngine.inspect(stack);
        String accessory = plan.accessory();
        boolean flowSevered = tag != null && tag.getBoolean(TAG_SEVERED_FLOW);
        ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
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
        } else if (itemId != null && plan.flight()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "item_power:" + itemId,
                    "[飞行特性] " + srcName,
                    "空中再按跳跃键滑翔 · 保留来源飞行规则与损耗\n" + ItemCallbacks.describe(stack.getItem())
                            + (accessory.isEmpty() ? "" : "\n" + accessory)
                            + "\n可给玩家、生物、手持或穿戴物品，也可从赋予特性的方块起跳",
                    specialSevered
            ));
        } else if (!accessory.isEmpty() && itemId != null && !AboveTheMemeMod.MOD_ID.equals(itemId.getNamespace())) {
            String other = ItemCallbacks.describe(stack.getItem());
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_power:" + itemId,
                    "[饰品特性] " + srcName + " · " + accessory,
                    "借用原饰品的佩戴回调、属性和触发条件\n手持、穿戴、学到本体，或站上赋能方块"
                            + (other.isEmpty() ? "" : "\n同时保留 " + other), specialSevered));
        } else if (itemId != null && !plan.wearable().isEmpty()) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_power:" + itemId,
                    "[穿戴规则] " + srcName + " · " + plan.wearable(),
                    "保留来源判断条件 · " + plan.conditions() + "\n拿在手里、穿戴、赋给本体或站上方块时生效",
                    specialSevered));
        } else if (moddedItem) {
            String cbSummary = plan.callbacks();
            if (cbSummary.isEmpty() && ObservedItemUse.executable(stack)) cbSummary="实测触发";
            String checked = ObservedItemUse.checkedHost(stack);
            if (!cbSummary.isEmpty()) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "item_power:" + itemId,
                        (checked.isEmpty() ? "[模组机制] " : "[原生可用] ") + srcName + " (" + cbSummary + ")",
                        (checked.isEmpty() ? "原件回调可借用，载体尚待验证。" : "已核对 " + checked + "。")
                                + " 其他载体和私有按键需另验。",
                        specialSevered
                ));
            } else if (!specialSevered && !plan.detected()) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "observe_use:" + itemId,
                        "[继续观察] " + srcName, "尚未识别使用行为。先用原物品触发，未确认的私有按键不能切取。", true));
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

        if (itemId!=null) {
            String observed=ObservedItemUse.describe(stack);
            String declared=ObservedItemUse.declared(itemId,stack);
            if (!declared.isEmpty()) observed=observed.isEmpty() ? declared : observed+"\n"+declared;
            if (!observed.isEmpty()) {
                for (int i=0;i<entries.size();i++) {
                    var row=entries.get(i);
                    if (!row.keyId().equals("item_power:"+itemId) && !row.keyId().equals("observe_use:"+itemId)) continue;
                    entries.set(i,new OpenTraitSeverScreenPacket.TraitEntry(row.kind(),row.traitBit(),row.keyId(),
                            row.title(),observationDetail(observed,row.detail()),row.severed(),row.sourceItem()));
                    break;
                }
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
        if (stack.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT)) {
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
                ? new ItemStack(stack.getItem()).getBurnTime(RecipeType.SMELTING)
                : stack.getBurnTime(RecipeType.SMELTING);
        if (baseBurnTime > 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    baseBurnTime, "item_prop:burn_time:" + baseBurnTime,
                    String.format(Locale.ROOT, "[物品物理] 熔炉燃料值 (%dt / 约 %.1f 项)", baseBurnTime, baseBurnTime / 200.0),
                    "切下后无法放入熔炉燃烧！贴给木棍/石头丢进熔炉可真实提供 " + baseBurnTime + " tick 火力",
                    isFuelSevered(stack)
            ));
        }

        IngredientPower.describe(stack,entries);
        LoomPattern.describe(stack,entries);
        FluidBody.describe(stack,entries);
        UpgradePart.describe(stack,entries);
        MountArmor.describe(stack,entries);
        NativeMeal.describe(stack,entries);
        ArmorShell.describe(stack,entries);

        // 6a. BlockItem conceptual traits (each trait tracked independently, matches world block severing!)
        if (stack.getItem() instanceof BlockItem blockItem) {
            if (itemId!=null) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,PlacementPower.KEY+itemId,
                        "[原生放置] "+srcName,
                        "借用原方块物品的放置规则、朝向与变体，成功放置一次后耗尽\n"
                        + "物品右键放置 · 本体或地面借用时潜行右键 · 容器请先清空",
                        PlacementPower.cut(stack),itemId.toString()));
            }
            Block blk = blockItem.getBlock();
            ResourceLocation blkRl = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blk);
            String blkPath = blkRl != null ? blkRl.getPath().toLowerCase(Locale.ROOT) : "";
            var defState = blk.defaultBlockState();
            String spKind = BlockMechanicManager.detectBlockSpecialKindFromBlock(blk);
            boolean blkSpecialSevered = tag != null && (tag.getBoolean(TAG_SEVERED_BLOCK_SPECIAL) || tag.getBoolean(TAG_SEVERED_SPECIAL));
            boolean blkLightSevered = tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_LIGHT);
            boolean blkBlastSevered = tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_BLAST);
            if (!spKind.isEmpty() && !BlockEssence.replacesAlias(defState,spKind)) {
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
            if ((blk instanceof HoneyBlock || blk instanceof WebBlock) && !BlockEssence.replacesAlias(defState,"sticky_cobweb")) {
                boolean isHoney = blk instanceof HoneyBlock;
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, isHoney ? "block_sticky:honey" : "block_sticky:cobweb",
                        isHoney ? "[物理特性 #3] 蜂蜜贴壁粘滞 (Sticky Honey)" : "[物理特性 #3] 蛛网粘滞缠绕 (Sticky Web)",
                        "切下后失去粘滞减速；合成给其他方块变粘滞陷阱，或给武器攻击定身目标！",
                        tag != null && tag.getBoolean(TAG_SEVERED_BLOCK_STICKY)
                ));
            }
            boolean isGlassLike = blk instanceof TransparentBlock || blk instanceof StainedGlassPaneBlock
                    || blk instanceof IronBarsBlock || defState.is(Tags.Blocks.GLASS_BLOCKS);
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
        appendGrafts(stack, entries);

        return entries;
    }

    /** Carry only this cutter's actual outstanding cooldown, never a historical
     * sample or another player's personal timer. */
    public static ItemStack severItemTrait(ServerPlayer actor,ItemStack target,int actionKind,int intParam,String strParam) {
        ItemStack paper=severItemTrait(target,actionKind,intParam,strParam);
        if (!paper.isEmpty() && StackData.hasTag(paper)) {
            Item source=ItemPowerActivation.source(StackData.getTag(paper));
            if (source!=null) ItemPowerActivation.rememberCooldown(actor,source,StackData.getTag(paper));
        }
        return paper;
    }

    public static ItemStack severItemTrait(ItemStack target, int actionKind, int intParam, String strParam) {
        if (target == null || target.isEmpty()) return ItemStack.EMPTY;
        var previous = ItemReturn.before(target);
        var paper = cutItem(target, actionKind, intParam, strParam);
        return ItemReturn.finish(target, paper, previous, strParam);
    }

    private static ItemStack cutItem(ItemStack target, int actionKind, int intParam, String strParam) {
        if (target == null || target.isEmpty() || FluidBody.occupied(target)) {
            return ItemStack.EMPTY;
        }
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && FluidBody.matches(strParam))
            return FluidBody.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(IngredientPower.KEY)) return IngredientPower.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(ArmorShell.KEY)) return ArmorShell.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(NativeMeal.KEY)) return NativeMeal.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(LoomPattern.KEY)) return LoomPattern.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(UpgradePart.KEY)) return UpgradePart.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(MountArmor.KEY)) return MountArmor.sever(target,strParam);
        if (NativeMeal.has(target) && (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_FOOD
                || actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && (strParam.startsWith("food_effect:") || strParam.equals("food_always_eat")))) return ItemStack.EMPTY;
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && NativeMeal.cut(target) && strParam!=null
                && (strParam.startsWith("item_power:") || strParam.startsWith("stew_effect:")
                    || strParam.startsWith("potion:"))) return ItemStack.EMPTY;
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && strParam.startsWith(PlacementPower.KEY)) return PlacementPower.sever(target,strParam);
        if (actionKind==OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL && strParam!=null
                && (strParam.startsWith("item_power:") || "skill:elytra".equals(strParam))
                && !InheritanceEngine.canTransfer(target)) return ItemStack.EMPTY;
        String srcName = target.getHoverName().getString();

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT) {
            return ItemEnchantments.cut(target,strParam,intParam,srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_ATTR) {
            String[] parts = strParam.split("\\|");
            if (parts.length < 2 || parts.length > 3) {
                return ItemStack.EMPTY;
            }
            EquipmentSlot slot = findSlotByName(parts[0]);
            ResourceLocation attrId = ResourceLocation.tryParse(parts[1]);
            Attribute attr = (slot != null && attrId != null) ? net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(attrId) : null;
            if (attr == null) {
                return ItemStack.EMPTY;
            }
            Multimap<Attribute, AttributeModifier> currentSlotMods = StackData.getAttributeModifiers(target, slot);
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
                opVal = selectPrimaryOperation(slotModCol).id();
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
                if (m.operation().id() == opVal) {
                    hasModForOp = true;
                    extractedVal += m.amount();
                }
            }
            extractedVal = AttributeAmounts.transferable(attr, opVal, extractedVal);
            if (!hasModForOp || !Double.isFinite(extractedVal) || extractedVal == 0.0) {
                return ItemStack.EMPTY;
            }

            // Preserve ALL OTHER slot/operation default modifiers before overwriting AttributeModifiers NBT
            snapshotOriginalAttrsIfAbsent(target);
            ensureExplicitAttributeModifiersTag(target);
            CompoundTag tag = StackData.getOrCreateTag(target);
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
            if (tag.contains("AttributeModifiers", Tag.TAG_LIST)) tag.put("AttributeModifiers", filtered);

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
            CompoundTag tag = StackData.getOrCreateTag(target);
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
            CompoundTag tag = StackData.getOrCreateTag(target);
            if (food == null || tag.getBoolean(TAG_SEVERED_FOOD)) {
                return ItemStack.EMPTY;
            }
            tag.putBoolean(TAG_SEVERED_FOOD, true);
            Set<Integer> alreadySevered = getSeveredFoodEffectIndices(target);
            ListTag effList = new ListTag();
            var pairs = food.effects();
            for (int idx = 0; idx < pairs.size(); idx++) {
                if (alreadySevered.contains(idx)) {
                    continue;
                }
                var pair = pairs.get(idx);
                MobEffectInstance inst = pair.effect();
                if (inst != null) {
                    CompoundTag eTag = Port.saveEffect(inst, new CompoundTag());
                    eTag.putFloat("prob", pair.probability());
                    effList.add(eTag);
                }
            }
            return JsonTraitPaperItem.createItemFoodPaper(food.nutrition(), com.abovethememe.port.Port.saturationModifier(food), effList, srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL) {
            if (strParam.startsWith("native_block:")) return BlockEssence.cutItem(target, strParam);
            if (target.getItem() instanceof BlockItem b && (strParam.startsWith("block_special:")
                    && BlockEssence.replacesAlias(b.getBlock().defaultBlockState(),strParam.substring("block_special:".length()))
                    || ("block_sticky:cobweb".equals(strParam) || "block_sticky:honey".equals(strParam))
                    && BlockEssence.replacesAlias(b.getBlock().defaultBlockState(),"cobweb")))
                return ItemStack.EMPTY;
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
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (tag.getBoolean(OobFrameConcept.TAG_SEVERED_FRAME)) {
                    return ItemStack.EMPTY;
                }
                String detectedFrame = OobFrameConcept.detectExtractableFrameKey(target);
                OobFrameConcept.FrameStyle style = strParam.equals(detectedFrame) ? OobFrameConcept.fromKey(strParam) : null;
                if (style == null) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(OobFrameConcept.TAG_SEVERED_FRAME, true);
                ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target.getItem());
                boolean isExternalMod = itemId != null
                        && !"minecraft".equals(itemId.getNamespace())
                        && !AboveTheMemeMod.MOD_ID.equals(itemId.getNamespace());
                String frameLabel = isExternalMod
                        ? srcName + " 动态框体 · " + style.displayName() + "（含动态背景与特性）"
                        : style.displayName() + "（含动态背景与特性）";
                ItemStack paper = JsonTraitPaperItem.createItemSpecialPaper(strParam, frameLabel, srcName);
                if (itemId != null) {
                    StackData.getOrCreateTag(paper).putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID, itemId.toString());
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
                ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(picked.getEffect().value());
                if (effId == null || !expectedId.equals(effId.toString())) {
                    return ItemStack.EMPTY;
                }
                effs.remove(removeIdx);
                // Write the remaining doses even after the last cut. Both setters preserve custom tint.
                PotionUtils.setPotion(target, PotionUtils.EMPTY);
                PotionUtils.setCustomEffects(target, effs);
                return JsonTraitPaperItem.createEffectTraitPaper(effId, picked, srcName);
            }
            if (strParam.startsWith("stew_effect:")
                    && (target.is(Items.SUSPICIOUS_STEW) || target.getItem() instanceof SuspiciousStewItem)
                && target.has(net.minecraft.core.component.DataComponents.SUSPICIOUS_STEW_EFFECTS)) {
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
            ListTag stewEffects = StackData.stew(target);
                if (idx < 0 || idx >= stewEffects.size()) {
                    return ItemStack.EMPTY;
                }
                CompoundTag eTag = stewEffects.getCompound(idx);
                MobEffect stewEff = resolveStewEffect(eTag);
                ResourceLocation effId = stewEff != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(stewEff) : null;
                if (stewEff == null || effId == null || !expectedId.equals(effId.toString())) {
                    return ItemStack.EMPTY;
                }
                int dur = eTag.contains("EffectDuration")
                        ? Math.max(1, eTag.getInt("EffectDuration"))
                        : SuspiciousStewItem.DEFAULT_DURATION;
                stewEffects.remove(idx);
            StackData.stew(target,stewEffects);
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
                if (food == null || idx < 0) return ItemStack.EMPTY;
                var possible = food.effects();
                if (idx >= possible.size()) return ItemStack.EMPTY;
                var picked = possible.get(idx);
                var effect = picked.effect();
                var id = effect == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
                if (id == null) return ItemStack.EMPTY;
                Set<Integer> severedSet = new HashSet<>(getSeveredFoodEffectIndices(target));
                if (!severedSet.add(idx)) return ItemStack.EMPTY;
                var result = JsonTraitPaperItem.createEffectTraitPaper(id,effect,srcName);
                StackData.getOrCreateTag(result).putFloat(FoodEffectTransfer.CHANCE,FoodEffectTransfer.clamp(picked.probability()));
                StackData.getOrCreateTag(target).putIntArray(TAG_SEVERED_FOOD_EFFECTS,
                        severedSet.stream().mapToInt(Integer::intValue).toArray());
                return result;
            }
            if ("food_always_eat".equals(strParam)) {
                FoodProperties food = target.getFoodProperties(null);
                if (isFoodSevered(target) || food == null || !food.canAlwaysEat()) {
                    return ItemStack.EMPTY;
                }
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (tag.getBoolean(TAG_SEVERED_ALWAYS_EAT)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_ALWAYS_EAT, true);
                return JsonTraitPaperItem.createItemSpecialPaper("food_always_eat", "随时可食用 (Always Eat)", srcName);
            }
            if ("item_prop:foil".equals(strParam)) {
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (!target.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT) || tag.getBoolean(TAG_SEVERED_FIRE_RESIST)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FIRE_RESIST, true);
                return JsonTraitPaperItem.createItemSpecialPaper("item_prop:fire_resistant", "防火耐岩浆 (Fire Resistant)", srcName);
            }
            if (strParam.startsWith("item_prop:max_stack:")) {
                int baseMaxStack = target.getItem().getMaxStackSize(target);
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (baseMaxStack <= 1 || !strParam.equals("item_prop:max_stack:" + baseMaxStack)
                        || tag.getBoolean(TAG_SEVERED_MAX_STACK)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_MAX_STACK, true);
                return JsonTraitPaperItem.createItemSpecialPaper(strParam, "堆叠上限 (" + baseMaxStack + ")", srcName);
            }
            if (strParam.startsWith("item_prop:burn_time:")) {
                int baseBurnTime = target.getBurnTime(RecipeType.SMELTING);
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (baseBurnTime <= 0 || !strParam.equals("item_prop:burn_time:" + baseBurnTime)
                        || tag.getBoolean(TAG_SEVERED_FUEL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FUEL, true);
                return JsonTraitPaperItem.createItemSpecialPaper(strParam, "熔炉燃料值 (" + baseBurnTime + "t)", srcName);
            }
            if ("pearl:teleport".equals(strParam)) {
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (!target.is(Items.ENDER_PEARL) || tag.getBoolean(TAG_SEVERED_PEARL_TP)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_PEARL_TP, true);
                return JsonTraitPaperItem.createItemSpecialPaper("pearl:teleport", "末影落点瞬移 (Pearl Teleport)", srcName);
            }
            if ("pearl:recoil".equals(strParam)) {
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (detectedSp.isEmpty() || !detectedSp.equals(spKind) || tag.getBoolean(TAG_SEVERED_BLOCK_SPECIAL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_SPECIAL, true);
                ResourceLocation blkId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "";
                float hardness = bi.getBlock().defaultDestroyTime();
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, spKind, srcName, blockIdStr, hardness, 0);
            }
            if (strParam.startsWith("block_light:")) {
                if (!(target.getItem() instanceof BlockItem bi)) {
                    return ItemStack.EMPTY;
                }
                int blkLight = bi.getBlock().defaultBlockState().getLightEmission();
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (blkLight <= 0 || tag.getBoolean(TAG_SEVERED_BLOCK_LIGHT)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_LIGHT, true);
                ResourceLocation blkId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "";
                float hardness = bi.getBlock().defaultDestroyTime();
                ItemStack lightPaper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_LIGHT, "", srcName, blockIdStr, hardness, 0);
                StackData.getOrCreateTag(lightPaper).putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, net.minecraft.util.Mth.clamp(blkLight, 1, 15));
                return lightPaper;
            }
            if ("block_ui".equals(strParam) && target.getItem() instanceof BlockItem bi) {
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (target.getCount() != 1 || !BlockUiGraftManager.hasBlockItemFunctionalUi(bi.getBlock()) || tag.getBoolean(TAG_SEVERED_BLOCK_UI)) {
                    return ItemStack.EMPTY;
                }
                ResourceLocation blkId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "minecraft:crafting_table";
                CompoundTag stateNbt = NbtUtils.writeBlockState(BlockEssence.itemState(target));
                CompoundTag beNbt = tag.contains("BlockEntityTag", Tag.TAG_COMPOUND)
                        ? tag.getCompound("BlockEntityTag").copy() : new CompoundTag();
                boolean hasBe = bi.getBlock() instanceof EntityBlock || !beNbt.isEmpty();
                ItemStack machine = JsonTraitPaperItem.createBlockUiPaper(blockIdStr, srcName, stateNbt, hasBe, beNbt, "", 0L);
                if (machine.isEmpty()) return ItemStack.EMPTY;
                if ((BlockEssence.lost(target) & BlockEssence.AMBIENT) != 0)
                    StackData.getOrCreateTag(machine).putBoolean(BlockUiGraftManager.MUTED,true);
                tag.remove("BlockEntityTag");
                tag.putBoolean(TAG_SEVERED_BLOCK_UI, true);
                return machine;
            }
            if (strParam.startsWith("block_gravity:")) {
                if (!(target.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof FallingBlock)) {
                    return ItemStack.EMPTY;
                }
                boolean isAnvil = bi.getBlock() instanceof AnvilBlock;
                String expected = isAnvil ? "block_gravity:anvil" : "block_gravity:sand";
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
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
                CompoundTag tag = StackData.getOrCreateTag(target);
                if (tag.getBoolean(TAG_SEVERED_BLOCK_BLAST)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_BLAST, true);
                ResourceLocation blkId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bi.getBlock());
                String blockIdStr = blkId != null ? blkId.toString() : "";
                float hardness = bi.getBlock().defaultDestroyTime();
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_BLAST, "", srcName, blockIdStr, hardness, 0);
            }
            ResourceLocation srcItemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target.getItem());
            var plan = InheritanceEngine.inspect(target);
            boolean validSpecial;
            if ("skill:totem".equals(strParam)) {
                validSpecial = target.is(Items.TOTEM_OF_UNDYING);
            } else if ("skill:elytra".equals(strParam)) {
                validSpecial = srcItemId != null && (target.is(Items.ELYTRA) || target.getItem() instanceof ElytraItem);
                // A legacy client request may not turn a damaged or modded wing into unlimited flight.
                if (validSpecial) strParam = "item_power:" + srcItemId;
            } else if (srcItemId != null && strParam.equals("item_power:" + srcItemId)
                    && !AboveTheMemeMod.MOD_ID.equals(srcItemId.getNamespace())) {
                validSpecial = !"minecraft".equals(srcItemId.getNamespace()) ? plan.detected() || ObservedItemUse.executable(target)
                        : plan.flight() || !plan.accessory().isEmpty() || !plan.wearable().isEmpty()
                        || describeVanillaItemPower(target) != null;
            } else {
                validSpecial = false;
            }
            if (!validSpecial) {
                return ItemStack.EMPTY;
            }
            if (StackData.hasTag(target) && StackData.getTag(target).getBoolean(TAG_SEVERED_SPECIAL)) {
                return ItemStack.EMPTY;
            }
            boolean copySourceItem = !"skill:totem".equals(strParam);
            String paperLabel;
            if ("skill:totem".equals(strParam)) {
                paperLabel = "不死图腾替死机制";
            } else if (ItemCallbacks.flight(target.getItem())) {
                paperLabel = srcName + " · 飞行特性";
            } else if (!plan.accessory().isEmpty()) {
                paperLabel = srcName + " · 饰品特性";
            } else if (!plan.wearable().isEmpty()) {
                paperLabel = srcName + " · " + plan.wearable();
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
                    copySourceItem ? PowerComponents.snapshot(target) : null
            );
            if (copySourceItem) {
                try {
                    CompoundTag serialized = StackData.serializeNBT(target);
                    if (serialized.contains("ForgeCaps", Tag.TAG_COMPOUND)) {
                        CompoundTag caps = serialized.getCompound("ForgeCaps").copy();
                        if (!ItemPowerActivation.portable(caps)) return ItemStack.EMPTY;
                        if (!caps.isEmpty()) StackData.getOrCreateTag(paper).put("source_item_caps", caps);
                    }
                } catch (RuntimeException | LinkageError failedToSerialize) {
                    return ItemStack.EMPTY;
                }
                if (ItemPowerActivation.sanitize(StackData.getOrCreateTag(paper)).isEmpty()) return ItemStack.EMPTY;
                if (strParam.startsWith("item_power:") && ItemPowerActivation.blockAction(target.getItem()))
                    ActionCustody.identify(target,paper);
            }
            if (copySourceItem) ToolRatings.transferred(target);
            StackData.getOrCreateTag(target).putBoolean(TAG_SEVERED_SPECIAL, true);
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
            MobEffect custom = rl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl) : null;
            if (custom != null) {
                return custom;
            }
        }
        if (eTag.contains("EffectId", Tag.TAG_ANY_NUMERIC)) {
            return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.byId(eTag.getInt("EffectId"));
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
        if (item.getClass() != BlockItem.class && !ItemCallbacks.describe(item).isEmpty()) {
            return new String[]{"[物品权能] " + stack.getHoverName().getString() + " 交互权能", "可切取 " + ItemCallbacks.describe(item) + "，触发条件由原物品决定。"};
        }
        return null;
    }

    public static boolean overridesInventoryTick(Item item) {
        return ItemCallbacks.inventory(item);
    }

    public static boolean overridesArmorTick(Item item) {
        return ItemCallbacks.armor(item);
    }

    private static AttributeModifier.Operation selectPrimaryOperation(java.util.Collection<AttributeModifier> mods) {
        AttributeModifier.Operation best = AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
        for (AttributeModifier m : mods) {
            if (m.operation().id() < best.id()) {
                best = m.operation();
            }
        }
        return best;
    }

    private static Set<String> getSeveredAttrKeySet(ItemStack stack) {
        if (!StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_SEVERED_ATTRS, Tag.TAG_LIST)) {
            return Collections.emptySet();
        }
        ListTag list = StackData.getTag(stack).getList(TAG_SEVERED_ATTRS, Tag.TAG_STRING);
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
        if (!StackData.hasTag(stack) || !StackData.getTag(stack).contains(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            return false;
        }
        ListTag gAttrs = StackData.getTag(stack).getList(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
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
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains("AttributeModifiers", Tag.TAG_LIST)) {
            return;
        }
        ListTag list = new ListTag();
        for (EquipmentSlot slot : RELEVANT_SLOTS) {
            Multimap<Attribute, AttributeModifier> defaults = StackData.getAttributeModifiers(stack.getItem().getDefaultInstance(),slot);
            for (Map.Entry<Attribute, AttributeModifier> entry : defaults.entries()) {
                ResourceLocation attrId = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(entry.getKey());
                if (attrId == null) {
                    continue;
                }
                // Keep the default stack implicit when any sibling uses an infinite value.
                // The slot/operation filter below still removes the selected entry at query time.
                if (!Double.isFinite(entry.getValue().amount())) return;
                CompoundTag mTag = entry.getValue().save();
                mTag.putString("AttributeName", attrId.toString());
                mTag.putString("Slot", slot.getName());
                list.add(mTag);
            }
        }
        StackData.getOrCreateTag(stack).put("AttributeModifiers", list);
    }
}

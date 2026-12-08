package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.registries.ForgeRegistries;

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
    public static final String TAG_SEVERED_SPECIAL = "abovethememe:severed_special";
    public static final String TAG_SEVERED_DURABILITY = "abovethememe:severed_durability";
    public static final String TAG_SEVERED_FLOW = "abovethememe:severed_flow";
    public static final String TAG_SEVERED_ATTRS = "abovethememe:severed_attrs";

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

        // 2. Attribute Modifiers (MAINHAND, OFFHAND, Armor slots) - never mix different Operations!
        Set<String> seenSlotAttr = new HashSet<>();
        Set<String> severedAttrKeys = getSeveredAttrKeySet(stack);
        for (EquipmentSlot slot : RELEVANT_SLOTS) {
            Multimap<Attribute, AttributeModifier> mods = stack.getAttributeModifiers(slot);
            if (mods.isEmpty()) {
                continue;
            }
            for (Map.Entry<Attribute, AttributeModifier> entry : mods.entries()) {
                Attribute attr = entry.getKey();
                ResourceLocation attrId = ForgeRegistries.ATTRIBUTES.getKey(attr);
                if (attrId == null) {
                    continue;
                }
                String key = slot.getName() + "|" + attrId;
                if (!seenSlotAttr.add(key)) {
                    continue;
                }
                if (severedAttrKeys.contains(key) && !hasGraftedAttrForSlot(stack, slot, attrId.toString())) {
                    continue;
                }
                var slotModCol = mods.get(attr);
                AttributeModifier.Operation primaryOp = selectPrimaryOperation(slotModCol);
                double total = 0.0;
                for (AttributeModifier m : slotModCol) {
                    if (m.getOperation() == primaryOp) {
                        total += m.getAmount();
                    }
                }
                if (Math.abs(total) > 1e-4) {
                    String attrName = Component.translatable(attr.getDescriptionId()).getString();
                    entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                            OpenTraitSeverScreenPacket.KIND_ITEM_ATTR,
                            primaryOp.toValue(),
                            key,
                            "[物品属性·" + slot.getName() + "] " + attrName,
                            String.format(Locale.ROOT, "当前加成 %+.2f（切下提取并可跨物品赋予）", total),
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
                            String.format(Locale.ROOT, "触发概率 %.0f%% · 切下后该食物不再触发此药水，可贴给自己/生物获取", prob * 100.0f),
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

        // 5. Potion Effects on stack
        List<MobEffectInstance> potionEffects = PotionUtils.getMobEffects(stack);
        if (!potionEffects.isEmpty()) {
            MobEffectInstance first = potionEffects.get(0);
            ResourceLocation effId = ForgeRegistries.MOB_EFFECTS.getKey(first.getEffect());
            if (effId != null) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        first.getAmplifier(),
                        "potion:" + effId,
                        "[药水机制] " + first.getEffect().getDisplayName().getString(),
                        "抽干药水属性（共有 " + potionEffects.size() + " 项效果）",
                        false
                ));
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
        } else if (stack.is(Items.ELYTRA)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "skill:elytra",
                    "[物品权能] 鞘翅浮空滑翔翼",
                    "切下即废除原鞘翅；贴给自己或护甲获得真实无鞘翅空中按空格滑翔与烟花加速",
                    specialSevered
            ));
        } else if (moddedItem) {
            String cbSummary = describeModdedCallbacks(stack.getItem());
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    0, "item_power:" + itemId,
                    "[模组机制] " + srcName + (cbSummary.isEmpty() ? " 器物权能" : " (" + cbSummary + ")"),
                    "切下即废除原模组器物全部主动/被动回调；贴给任意物品或废壳即可代理施放并运行背包被动！",
                    specialSevered
            ));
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
            } else if (tag != null && !tag.isEmpty() && enchants.isEmpty() && food == null) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "skill:buff",
                        "[物品权能] " + srcName + " 异界权能",
                        "切下即废除原物品功能，贴给任意物品可赋予强化或施放权能",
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
        ItemStack baseCopy = new ItemStack(stack.getItem());
        int baseMaxStack = stack.getItem().getMaxStackSize(baseCopy);
        if (baseMaxStack > 1) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    baseMaxStack, "item_prop:max_stack:" + baseMaxStack,
                    "[物品物理] 堆叠上限 (" + baseMaxStack + ")",
                    "切下后该堆叠压缩为 1；贴给末影珍珠/药水/图腾即可突破上限堆叠至 " + baseMaxStack + "！",
                    isMaxStackSevered(stack)
            ));
        }
        int baseBurnTime = ForgeHooks.getBurnTime(baseCopy, RecipeType.SMELTING);
        if (baseBurnTime > 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                    baseBurnTime, "item_prop:burn_time:" + baseBurnTime,
                    String.format(Locale.ROOT, "[物品物理] 熔炉燃料值 (%dt / 约 %.1f 项)", baseBurnTime, baseBurnTime / 200.0),
                    "切下后无法放入熔炉燃烧！贴给木棍/石头丢进熔炉可真实提供 " + baseBurnTime + " tick 火力",
                    isFuelSevered(stack)
            ));
        }

        // 6a. BlockItem conceptual traits (each trait tracked independently!)
        if (stack.getItem() instanceof BlockItem blockItem) {
            Block blk = blockItem.getBlock();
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
            int blkLight = blk.defaultBlockState().getLightEmission();
            if (blkLight > 0) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_light:" + blkLight,
                        "[方块物品机制] 光照亮度 (" + blkLight + ")",
                        "切下贴身变人形光源，或潜行右键贴给任意方块永久发光！",
                        blkLightSevered
                ));
            }
            if (blk.defaultDestroyTime() < 0 || blk.getExplosionResistance() >= 100.0f) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                        0, "block_blast",
                        "[方块物品机制] 高阶防爆抗性",
                        "切下可贴身免爆，或潜行右键贴给任意方块永久防爆！",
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
            EnchantmentHelper.setEnchantments(map, target);
            return JsonTraitPaperItem.createItemEnchantPaper(id.toString(), lvl, srcName);
        }

        if (actionKind == OpenTraitSeverScreenPacket.KIND_ITEM_ATTR) {
            String[] parts = strParam.split("\\|", 2);
            if (parts.length != 2) {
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
            String attrKey = slot.getName() + "|" + attrId;
            boolean hasGraftedSlotAttr = hasGraftedAttrForSlot(target, slot, attrId.toString());
            if (getSeveredAttrKeySet(target).contains(attrKey) && !hasGraftedSlotAttr) {
                return ItemStack.EMPTY;
            }
            var slotModCol = currentSlotMods.get(attr);
            AttributeModifier.Operation primaryOp = selectPrimaryOperation(slotModCol);
            double extractedVal = 0.0;
            for (AttributeModifier m : slotModCol) {
                if (m.getOperation() == primaryOp) {
                    extractedVal += m.getAmount();
                }
            }
            int opVal = primaryOp.toValue();

            // Preserve ALL OTHER slot default modifiers before overwriting AttributeModifiers NBT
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

            // Record severed native/event slot+attr so ItemAttributeModifierEvent items cannot be infinitely duplicated
            ListTag severedList = tag.getList(TAG_SEVERED_ATTRS, Tag.TAG_STRING);
            boolean alreadyRecorded = false;
            for (int i = 0; i < severedList.size(); i++) {
                if (attrKey.equals(severedList.getString(i))) {
                    alreadyRecorded = true;
                    break;
                }
            }
            if (!alreadyRecorded) {
                severedList.add(net.minecraft.nbt.StringTag.valueOf(attrKey));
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
                    if (attrId.toString().equals(gAttr) && (gSlot.isEmpty() || slot.getName().equals(gSlot)) && gOp == opVal) {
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
                        String gSlot = gt.getCompound("paperTag").getString("slot");
                        if (gSlot.isEmpty() || slot.getName().equals(gSlot)) {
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
                OobFrameConcept.FrameStyle style = OobFrameConcept.fromKey(strParam);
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
                MobEffectInstance first = effs.remove(0);
                ResourceLocation effId = ForgeRegistries.MOB_EFFECTS.getKey(first.getEffect());
                if (effs.isEmpty()) {
                    target.getOrCreateTag().remove("Potion");
                    target.getOrCreateTag().remove("CustomPotionEffects");
                } else {
                    PotionUtils.setPotion(target, Potions.EMPTY);
                    PotionUtils.setCustomEffects(target, effs);
                }
                return effId != null
                        ? JsonTraitPaperItem.createEffectTraitPaper(effId, first.getAmplifier(), first.getDuration(), srcName)
                        : ItemStack.EMPTY;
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
                if (isFoodSevered(target)) {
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
                if (tag.getBoolean(TAG_SEVERED_FOIL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FOIL, true);
                return JsonTraitPaperItem.createItemSpecialPaper("item_prop:foil", "附魔紫光光泽 (Foil)", srcName);
            }
            if ("item_prop:fire_resistant".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_FIRE_RESIST)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FIRE_RESIST, true);
                return JsonTraitPaperItem.createItemSpecialPaper("item_prop:fire_resistant", "防火耐岩浆 (Fire Resistant)", srcName);
            }
            if (strParam.startsWith("item_prop:max_stack:")) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_MAX_STACK)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_MAX_STACK, true);
                String numStr = strParam.substring("item_prop:max_stack:".length());
                return JsonTraitPaperItem.createItemSpecialPaper(strParam, "堆叠上限 (" + numStr + ")", srcName);
            }
            if (strParam.startsWith("item_prop:burn_time:")) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_FUEL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FUEL, true);
                String burnStr = strParam.substring("item_prop:burn_time:".length());
                return JsonTraitPaperItem.createItemSpecialPaper(strParam, "熔炉燃料值 (" + burnStr + "t)", srcName);
            }
            if ("pearl:teleport".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_PEARL_TP)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_PEARL_TP, true);
                return JsonTraitPaperItem.createItemSpecialPaper("pearl:teleport", "末影落点瞬移 (Pearl Teleport)", srcName);
            }
            if ("pearl:recoil".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_PEARL_RECOIL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_PEARL_RECOIL, true);
                return JsonTraitPaperItem.createItemSpecialPaper("pearl:recoil", "末影摔落反伤 (+5)", srcName);
            }
            if (strParam.startsWith("block_flow:")) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_FLOW)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_FLOW, true);
                String flowKey = strParam.substring("block_flow:".length());
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, flowKey, srcName);
            }
            if (strParam.startsWith("block_special:")) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_SPECIAL)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_SPECIAL, true);
                String spKind = strParam.substring("block_special:".length());
                String blockIdStr = "";
                float hardness = 1.5f;
                if (target.getItem() instanceof BlockItem bi) {
                    ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                    blockIdStr = blkId != null ? blkId.toString() : "";
                    hardness = bi.getBlock().defaultDestroyTime();
                }
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, spKind, srcName, blockIdStr, hardness, 0);
            }
            if (strParam.startsWith("block_light:")) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_LIGHT)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_LIGHT, true);
                int parsedLight = 15;
                try {
                    parsedLight = Integer.parseInt(strParam.substring("block_light:".length()));
                } catch (NumberFormatException ignored) {
                }
                String blockIdStr = "";
                float hardness = 1.5f;
                if (target.getItem() instanceof BlockItem bi) {
                    ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                    blockIdStr = blkId != null ? blkId.toString() : "";
                    hardness = bi.getBlock().defaultDestroyTime();
                }
                ItemStack lightPaper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_LIGHT, "", srcName, blockIdStr, hardness, 0);
                lightPaper.getOrCreateTag().putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, net.minecraft.util.Mth.clamp(parsedLight, 1, 15));
                return lightPaper;
            }
            if ("block_blast".equals(strParam)) {
                CompoundTag tag = target.getOrCreateTag();
                if (tag.getBoolean(TAG_SEVERED_BLOCK_BLAST)) {
                    return ItemStack.EMPTY;
                }
                tag.putBoolean(TAG_SEVERED_BLOCK_BLAST, true);
                String blockIdStr = "";
                float hardness = 1.5f;
                if (target.getItem() instanceof BlockItem bi) {
                    ResourceLocation blkId = ForgeRegistries.BLOCKS.getKey(bi.getBlock());
                    blockIdStr = blkId != null ? blkId.toString() : "";
                    hardness = bi.getBlock().defaultDestroyTime();
                }
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_BLAST, "", srcName, blockIdStr, hardness, 0);
            }
            CompoundTag tag = target.getOrCreateTag();
            if (tag.getBoolean(TAG_SEVERED_SPECIAL)) {
                return ItemStack.EMPTY;
            }
            tag.putBoolean(TAG_SEVERED_SPECIAL, true);
            ResourceLocation srcItemId = ForgeRegistries.ITEMS.getKey(target.getItem());
            boolean copySourceItem = srcItemId != null
                    && !com.abovethememe.AboveTheMemeMod.MOD_ID.equals(srcItemId.getNamespace())
                    && !"skill:totem".equals(strParam)
                    && !"skill:elytra".equals(strParam)
                    && !"skill:buff".equals(strParam);
            String paperLabel;
            if ("skill:totem".equals(strParam)) {
                paperLabel = "不死图腾替死机制";
            } else if ("skill:elytra".equals(strParam)) {
                paperLabel = "鞘翅浮空滑翔翼";
            } else if ("skill:buff".equals(strParam)) {
                paperLabel = srcName + " 异界权能";
            } else {
                String[] vanillaDesc = describeVanillaItemPower(target);
                if (vanillaDesc != null && vanillaDesc.length > 0 && vanillaDesc[0] != null) {
                    paperLabel = vanillaDesc[0].replaceFirst("^\\[[^\\]]+\\]\\s*", "");
                } else {
                    paperLabel = srcName + " 器物权能";
                }
            }
            return JsonTraitPaperItem.createItemSpecialPaper(
                    strParam,
                    paperLabel,
                    srcName,
                    copySourceItem ? srcItemId : null,
                    copySourceItem ? target.getTag() : null
            );
        }

        return ItemStack.EMPTY;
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
                || stack.is(Items.LEAD) || stack.is(Items.NAME_TAG) || stack.is(Items.COMPASS)
                || stack.is(Items.RECOVERY_COMPASS) || stack.is(Items.CLOCK) || stack.is(Items.BRUSH)) {
            return new String[]{"[物品权能] 交互机制 (" + stack.getHoverName().getString() + ")", "切下废除原交互效果；贴给任意物品可代理触发该物品权能！"};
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
        if (item == null || item instanceof BlockItem) {
            return false;
        }
        return MOD_INV_TICK_CACHE.computeIfAbsent(item.getClass(), cls -> {
            Class<?> c = cls;
            while (c != null && c != Item.class && c != Object.class) {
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
                c = c.getSuperclass();
            }
            return false;
        });
    }

    private static boolean hasCustomInteractiveBehavior(Item item) {
        if (item instanceof BlockItem) {
            return false;
        }
        return CUSTOM_INTERACT_CACHE.computeIfAbsent(item.getClass(), cls -> !describeModdedCallbacks(item).isEmpty());
    }

    private static String describeModdedCallbacks(Item item) {
        if (item == null || item instanceof BlockItem) {
            return "";
        }
        return MOD_CALLBACK_CACHE.computeIfAbsent(item.getClass(), cls -> {
            Set<String> tags = new java.util.LinkedHashSet<>();
            Class<?> c = cls;
            while (c != null && c != Item.class && c != Object.class) {
                for (Method m : c.getDeclaredMethods()) {
                    String n = m.getName();
                    if ("use".equals(n) || "m_7203_".equals(n)) {
                        tags.add("右键技");
                    } else if ("useOn".equals(n) || "m_6225_".equals(n)) {
                        tags.add("方块交互");
                    } else if ("interactLivingEntity".equals(n) || "m_6880_".equals(n)) {
                        tags.add("生物交互");
                    } else if ("releaseUsing".equals(n) || "m_5551_".equals(n) || "onUseTick".equals(n) || "m_5929_".equals(n)) {
                        tags.add("蓄力技");
                    } else if ("hurtEnemy".equals(n) || "m_7579_".equals(n) || "onLeftClickEntity".equals(n)) {
                        tags.add("左键特效");
                    } else if ("onEntitySwing".equals(n)) {
                        tags.add("挥空剑气");
                    } else if ("inventoryTick".equals(n) || "m_6883_".equals(n) || "onArmorTick".equals(n)) {
                        tags.add("背包被动");
                    }
                }
                c = c.getSuperclass();
            }
            return String.join("·", tags);
        });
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

    private static boolean hasGraftedAttrForSlot(ItemStack stack, EquipmentSlot slot, String attrId) {
        if (!stack.hasTag() || !stack.getTag().contains(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            return false;
        }
        ListTag gAttrs = stack.getTag().getList(ConceptItemGrafting.TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        for (int i = 0; i < gAttrs.size(); i++) {
            CompoundTag ge = gAttrs.getCompound(i);
            String gSlot = ge.getString("slot");
            if (attrId.equals(ge.getString("attr")) && (gSlot.isEmpty() || slot.getName().equals(gSlot))) {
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

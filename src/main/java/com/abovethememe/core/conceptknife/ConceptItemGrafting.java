package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Universal Item Concept Grafting system:
 * Lets ANY JsonTraitPaperItem (enchantments, attributes, unbreakable, food, block traits, mod laws, AI skills, potion effects)
 * be grafted onto ANY target ItemStack (e.g. a stick, armor, sword, block) via crafting OR inventory right-click.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ConceptItemGrafting {

    public static final String TAG_GRAFTED_TRAITS = "abovethememe:grafted_traits";
    public static final String TAG_GRAFTED_ATTRS = "abovethememe:grafted_attrs";
    public static final String TAG_GRAFTED_FOOD = "abovethememe:grafted_food";
    public static final String TAG_GRAFTED_UNBREAKABLE = "abovethememe:grafted_unbreakable";
    public static final String TAG_GRAFTED_FRAGILE = "abovethememe:grafted_fragile";

    private ConceptItemGrafting() {
    }

    public static boolean hasGraftedAlwaysEat(ItemStack stack) {
        return hasGraftedSkill(stack, "food_always_eat");
    }

    public static boolean hasGraftedFoil(ItemStack stack) {
        return hasGraftedSkill(stack, "item_prop:foil");
    }

    public static boolean hasGraftedFireResistant(ItemStack stack) {
        return hasGraftedSkill(stack, "item_prop:fire_resistant")
                || hasGraftedSkill(stack, "lava_destroy_items");
    }

    public static int getGraftedMaxStackSize(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return -1;
        }
        ListTag list = getGraftedTraitsTag(stack);
        int best = -1;
        for (int i = 0; i < list.size(); i++) {
            String keyId = list.getCompound(i).getString("keyId");
            if (keyId.startsWith("item_prop:max_stack:")) {
                try {
                    int val = Integer.parseInt(keyId.substring("item_prop:max_stack:".length()));
                    if (val > best) {
                        best = Math.max(1, Math.min(64, val));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return best;
    }

    public static int getGraftedBurnTime(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return -1;
        }
        ListTag list = getGraftedTraitsTag(stack);
        int best = -1;
        for (int i = 0; i < list.size(); i++) {
            String keyId = list.getCompound(i).getString("keyId");
            if (keyId.startsWith("item_prop:burn_time:")) {
                try {
                    int val = Integer.parseInt(keyId.substring("item_prop:burn_time:".length()));
                    if (val > best) {
                        best = Math.max(0, Math.min(200000, val));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return best;
    }

    public static boolean hasGraftedFood(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && stack.getTag().contains(TAG_GRAFTED_FOOD, Tag.TAG_COMPOUND);
    }

    public static boolean hasAnyGraft(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && (stack.getTag().contains(TAG_GRAFTED_TRAITS)
                || stack.getTag().contains(TAG_GRAFTED_ATTRS)
                || stack.getTag().contains(TAG_GRAFTED_FOOD));
    }

    public static boolean canGraft(ItemStack target, ItemStack paper) {
        if (target == null || target.isEmpty()
                || target.getItem() instanceof JsonTraitPaperItem
                || target.getItem() instanceof ConceptKnifeItem
                || paper == null || !(paper.getItem() instanceof JsonTraitPaperItem)) {
            return false;
        }
        CompoundTag pTag = paper.getTag();
        if (pTag == null) {
            return false;
        }
        String kind = pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND);
        if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(kind)
                || JsonTraitPaperItem.KIND_CONCEPT_RULE.equals(kind)
                || JsonTraitPaperItem.KIND_MOD_GOAL.equals(kind)) {
            return false;
        }
        int traitBit = pTag.getInt(JsonTraitPaperItem.TAG_TRAIT_BIT);
        return traitBit != ISeveredCapability.TRAIT_MODEL_TEXTURE
                && traitBit != ISeveredCapability.TRAIT_LOOT_TABLE
                && traitBit != ISeveredCapability.TRAIT_PHYSICS;
    }

    public static boolean graftTraitOntoItem(ItemStack target, ItemStack paper) {
        if (!canGraft(target, paper)) {
            return false;
        }
        CompoundTag pTag = paper.getTag();
        if (pTag == null) {
            return false;
        }
        String kind = pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND);

        // 1. Enchantment grafting (works on ANY item, even stick/armor/book!)
        if (JsonTraitPaperItem.KIND_ITEM_ENCH.equals(kind) || pTag.contains(JsonTraitPaperItem.TAG_ITEM_ENCH_ID)) {
            ResourceLocation id = ResourceLocation.tryParse(pTag.getString(JsonTraitPaperItem.TAG_ITEM_ENCH_ID));
            Enchantment ench = id != null ? ForgeRegistries.ENCHANTMENTS.getValue(id) : null;
            if (ench == null) {
                return false;
            }
            int addLvl = Math.max(1, pTag.getInt(JsonTraitPaperItem.TAG_ITEM_ENCH_LVL));
            Map<Enchantment, Integer> cur = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(target));
            cur.merge(ench, addLvl, (a, b) -> Math.min(20, Math.max(a, b) + (a.equals(b) ? 1 : 0)));
            EnchantmentHelper.setEnchantments(cur, target);
            return true;
        }

        // 2. Unbreakable grafting (and cap non-enchantment grafted traits at 16)
        if (getGraftedTraitsTag(target).size() >= 16) {
            return false;
        }
        if (JsonTraitPaperItem.KIND_ITEM_UNBREAKABLE.equals(kind) || pTag.getBoolean(JsonTraitPaperItem.TAG_ITEM_UNBREAKABLE)) {
            CompoundTag t = target.getOrCreateTag();
            t.remove(TAG_GRAFTED_FRAGILE);
            if (!t.getBoolean("Unbreakable")) {
                t.putBoolean(TAG_GRAFTED_UNBREAKABLE, true);
            }
            t.putBoolean("Unbreakable", true);
            if (target.isDamageableItem()) {
                target.setDamageValue(0);
            }
            recordGraftedDescriptor(target, 0, "unbreakable", "无法破坏 (Unbreakable)", "", "", pTag);
            return true;
        }
        String checkKeyId = pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        if ("item_prop:fragile".equals(checkKeyId)) {
            CompoundTag t = target.getOrCreateTag();
            t.remove("Unbreakable");
            t.remove(TAG_GRAFTED_UNBREAKABLE);
            if (t.contains(TAG_GRAFTED_TRAITS, Tag.TAG_LIST)) {
                ListTag gTraits = t.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
                for (int i = gTraits.size() - 1; i >= 0; i--) {
                    if ("unbreakable".equals(gTraits.getCompound(i).getString("keyId"))) {
                        gTraits.remove(i);
                    }
                }
            }
            t.putBoolean(TAG_GRAFTED_FRAGILE, true);
            if (target.isDamageableItem() && target.getMaxDamage() > 1) {
                int wear = Math.max(1, target.getMaxDamage() / 4);
                target.setDamageValue(Math.min(target.getMaxDamage() - 1, target.getDamageValue() + wear));
            }
            recordGraftedDescriptor(target, 0, "item_prop:fragile", "耐久损耗性 (Durability Wear)", "", "", pTag);
            return true;
        }

        // 3. Attribute grafting (item attr, mod attr, or core TRAIT_ATTRIBUTES!)
        if (JsonTraitPaperItem.KIND_ITEM_ATTR.equals(kind) || JsonTraitPaperItem.KIND_MOD_ATTR.equals(kind)) {
            String attrId = pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
            double val = pTag.getDouble(JsonTraitPaperItem.TAG_MOD_VALUE);
            int op = pTag.contains(JsonTraitPaperItem.TAG_ITEM_OP) ? pTag.getInt(JsonTraitPaperItem.TAG_ITEM_OP) : 0;
            String slotName = pTag.getString(JsonTraitPaperItem.TAG_ITEM_SLOT);
            if (slotName.isEmpty()) {
                slotName = inferDefaultSlot(target, attrId).getName();
            }
            String graftAttrId = UUID.randomUUID().toString();
            appendGraftedAttr(target, attrId, val, op, slotName, graftAttrId);
            String label = pTag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);
            if (label.isEmpty()) {
                label = attrId;
            }
            recordGraftedDescriptor(target, "", 0, "attr:" + attrId,
                    String.format(Locale.ROOT, "%s (%+.2f)", label, val), "", "", pTag, graftAttrId);
            return true;
        }

        int traitBit = pTag.getInt(JsonTraitPaperItem.TAG_TRAIT_BIT);
        if (traitBit == ISeveredCapability.TRAIT_ATTRIBUTES && JsonTraitPaperItem.KIND_CORE.equals(kind.isEmpty() ? JsonTraitPaperItem.KIND_CORE : kind)) {
            double atk = pTag.contains(JsonTraitPaperItem.TAG_STEAL_ATK) ? pTag.getDouble(JsonTraitPaperItem.TAG_STEAL_ATK) : 6.0;
            double armor = pTag.contains(JsonTraitPaperItem.TAG_STEAL_ARMOR) ? pTag.getDouble(JsonTraitPaperItem.TAG_STEAL_ARMOR) : 10.0;
            double spd = pTag.contains(JsonTraitPaperItem.TAG_STEAL_SPEED) ? pTag.getDouble(JsonTraitPaperItem.TAG_STEAL_SPEED) : 0.04;
            String slotName = target.getItem() instanceof ArmorItem ai ? ai.getEquipmentSlot().getName() : EquipmentSlot.MAINHAND.getName();
            String graftAttrId = UUID.randomUUID().toString();
            appendGraftedAttr(target, "minecraft:generic.attack_damage", atk, 0, slotName, graftAttrId);
            appendGraftedAttr(target, "minecraft:generic.armor", armor, 0, slotName, graftAttrId);
            appendGraftedAttr(target, "minecraft:generic.movement_speed", spd, 0, slotName, graftAttrId);
            recordGraftedDescriptor(target, "", traitBit, "core_attrs",
                    String.format(Locale.ROOT, "属性赋予 ATK+%.1f ARM+%.1f", atk, armor), "", "", pTag, graftAttrId);
            return true;
        }

        // 4. Food grafting -> ANY item becomes genuinely edible! (Do NOT clear TAG_SEVERED_FOOD to prevent infinite re-severing!)
        if (JsonTraitPaperItem.KIND_ITEM_FOOD.equals(kind) || pTag.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION)) {
            CompoundTag foodTag = new CompoundTag();
            foodTag.putInt("nutrition", pTag.getInt(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION));
            foodTag.putFloat("saturation", pTag.getFloat(JsonTraitPaperItem.TAG_ITEM_FOOD_SAT));
            if (pTag.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_LIST)) {
                foodTag.put("effects", pTag.getList(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND).copy());
            }
            target.getOrCreateTag().put(TAG_GRAFTED_FOOD, foodTag);
            recordGraftedDescriptor(target, 0, "food", "可食用化 (" + pTag.getInt(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION) + "饱食)", "", "", pTag);
            return true;
        }

        // 5. Universal Mechanic / Block Trait / AI Skill / Potion Effect / Native Skills & Passives grafting (Do NOT clear TAG_SEVERED_SPECIAL!)
        String keyId = pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        String effectId = pTag.getString(JsonTraitPaperItem.TAG_EFFECT_ID);
        String label = paper.getHoverName().getString();
        int recordedBit = JsonTraitPaperItem.KIND_EFFECT.equals(kind) ? 0 : traitBit;
        String specialKind = (recordedBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL) ? keyId : "";
        recordGraftedDescriptor(target, kind, recordedBit, keyId, label, effectId, specialKind, pTag);
        return true;
    }

    private static EquipmentSlot inferDefaultSlot(ItemStack target, String attrId) {
        if (target.getItem() instanceof ArmorItem armor) {
            return armor.getEquipmentSlot();
        }
        if (attrId != null && (attrId.contains("armor") || attrId.contains("knockback") || attrId.contains("health"))) {
            return EquipmentSlot.OFFHAND;
        }
        return EquipmentSlot.MAINHAND;
    }

    private static void appendGraftedAttr(ItemStack target, String attrId, double amount, int op, String slotName, String graftAttrId) {
        CompoundTag root = target.getOrCreateTag();
        ListTag list = root.getList(TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        CompoundTag entry = new CompoundTag();
        entry.putString("attr", attrId);
        entry.putDouble("amount", amount);
        entry.putInt("op", op);
        entry.putString("slot", slotName);
        if (graftAttrId != null && !graftAttrId.isEmpty()) {
            entry.putString("graftAttrId", graftAttrId);
        }
        list.add(entry);
        root.put(TAG_GRAFTED_ATTRS, list);
    }

    private static void recordGraftedDescriptor(ItemStack target, int traitBit, String keyId, String label,
                                                String effectId, String specialKind, CompoundTag sourcePaperTag) {
        recordGraftedDescriptor(target, "", traitBit, keyId, label, effectId, specialKind, sourcePaperTag, "");
    }

    private static void recordGraftedDescriptor(ItemStack target, String graftKind, int traitBit, String keyId, String label,
                                                String effectId, String specialKind, CompoundTag sourcePaperTag) {
        recordGraftedDescriptor(target, graftKind, traitBit, keyId, label, effectId, specialKind, sourcePaperTag, "");
    }

    private static void recordGraftedDescriptor(ItemStack target, String graftKind, int traitBit, String keyId, String label,
                                                String effectId, String specialKind, CompoundTag sourcePaperTag, String graftAttrId) {
        CompoundTag root = target.getOrCreateTag();
        ListTag list = root.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        if (list.size() >= 16) {
            return;
        }
        CompoundTag desc = new CompoundTag();
        desc.putString("graftKind", graftKind == null ? "" : graftKind);
        desc.putInt("traitBit", traitBit);
        desc.putString("keyId", keyId == null ? "" : keyId);
        desc.putString("label", label == null ? "" : label);
        desc.putString("effectId", effectId == null ? "" : effectId);
        desc.putString("specialKind", specialKind == null ? "" : specialKind);
        if (graftAttrId != null && !graftAttrId.isEmpty()) {
            desc.putString("graftAttrId", graftAttrId);
        }
        desc.put("paperTag", sourcePaperTag.copy());
        list.add(desc);
        root.put(TAG_GRAFTED_TRAITS, list);
    }

    public static java.util.List<String> getGraftedNativeOnHitEntities(ItemStack stack) {
        return collectGraftedKeysByKind(stack, JsonTraitPaperItem.KIND_NATIVE_ON_HIT);
    }

    public static java.util.List<String> getGraftedActiveSkills(ItemStack stack) {
        return collectGraftedKeysByKind(stack, JsonTraitPaperItem.KIND_NATIVE_SKILL);
    }

    public static boolean hasGraftedBioPassive(ItemStack stack, String passiveKey) {
        if (passiveKey == null || passiveKey.isEmpty() || stack == null || stack.isEmpty()
                || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (JsonTraitPaperItem.KIND_BIO_PASSIVE.equals(c.getString("graftKind"))
                    && passiveKey.equals(c.getString("keyId"))) {
                return true;
            }
        }
        return false;
    }

    public static java.util.List<String> getGraftedBioPassives(ItemStack stack) {
        return collectGraftedKeysByKind(stack, JsonTraitPaperItem.KIND_BIO_PASSIVE);
    }

    public static java.util.List<String> getGraftedFactions(ItemStack stack) {
        return collectGraftedKeysByKind(stack, JsonTraitPaperItem.KIND_FACTION);
    }

    private static java.util.List<String> collectGraftedKeysByKind(ItemStack stack, String kind) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return java.util.List.of();
        }
        ListTag list = getGraftedTraitsTag(stack);
        if (list.isEmpty()) {
            return java.util.List.of();
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (kind.equals(c.getString("graftKind"))) {
                String k = c.getString("keyId");
                if (!k.isEmpty()) {
                    out.add(k);
                }
            }
        }
        return out;
    }

    public static ListTag getGraftedTraitsTag(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return new ListTag();
        }
        return stack.getTag().getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
    }

    public static boolean hasGraftedTrait(ItemStack stack, int traitBit) {
        if (traitBit == 0 || stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            if (list.getCompound(i).getInt("traitBit") == traitBit) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasGraftedSkill(ItemStack stack, String skillKey) {
        if (skillKey == null || stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            if (skillKey.equals(list.getCompound(i).getString("keyId"))) {
                return true;
            }
        }
        return false;
    }

    public static String getGraftedInfectionEffectId(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return "";
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.getInt("traitBit") == ISeveredCapability.TRAIT_INFECTION_AURA) {
                String key = c.getString("keyId");
                if (!key.isEmpty()) {
                    return key;
                }
                String eff = c.getString("effectId");
                if (!eff.isEmpty()) {
                    return eff;
                }
            }
        }
        return "";
    }

    public static java.util.List<MobEffectInstance> getGraftedEffectSpecs(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return java.util.List.of();
        }
        ListTag list = getGraftedTraitsTag(stack);
        if (list.isEmpty()) {
            return java.util.List.of();
        }
        java.util.List<MobEffectInstance> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            String gk = c.getString("graftKind");
            if (!JsonTraitPaperItem.KIND_EFFECT.equals(gk) && c.getString("effectId").isEmpty()) {
                continue;
            }
            String effId = c.getString("effectId");
            CompoundTag pTag = c.getCompound("paperTag");
            if (effId.isEmpty()) {
                effId = pTag.getString(JsonTraitPaperItem.TAG_EFFECT_ID);
            }
            ResourceLocation rl = ResourceLocation.tryParse(effId);
            MobEffect eff = rl != null ? ForgeRegistries.MOB_EFFECTS.getValue(rl) : null;
            if (eff != null) {
                int amp = Math.max(0, pTag.getInt(JsonTraitPaperItem.TAG_EFFECT_AMP));
                int dur = pTag.contains(JsonTraitPaperItem.TAG_EFFECT_DUR)
                        ? Math.max(60, pTag.getInt(JsonTraitPaperItem.TAG_EFFECT_DUR))
                        : 200;
                out.add(new MobEffectInstance(eff, dur, amp));
            }
        }
        return out;
    }

    public static String getGraftedBlockSpecialKind(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return "";
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            String sp = list.getCompound(i).getString("specialKind");
            if (!sp.isEmpty()) {
                return sp;
            }
        }
        return "";
    }

    public static boolean hasGraftedBlockSpecial(ItemStack stack, String kind) {
        if (kind == null || kind.isEmpty() || stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (kind.equals(c.getString("specialKind")) || kind.equals(c.getString("keyId"))) {
                return true;
            }
        }
        return false;
    }

    public static ItemStack ungraftAt(ItemStack target, int index, String sourceName) {
        if (target == null || target.isEmpty() || !target.hasTag()) {
            return ItemStack.EMPTY;
        }
        CompoundTag root = target.getTag();
        ListTag list = root.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        if (index < 0 || index >= list.size()) {
            return ItemStack.EMPTY;
        }
        CompoundTag removed = list.getCompound(index);
        list.remove(index);
        if (list.isEmpty()) {
            root.remove(TAG_GRAFTED_TRAITS);
        } else {
            root.put(TAG_GRAFTED_TRAITS, list);
        }

        String keyId = removed.getString("keyId");
        String graftAttrId = removed.getString("graftAttrId");
        if ("food".equals(keyId)) {
            root.remove(TAG_GRAFTED_FOOD);
            // Re-derive TAG_GRAFTED_FOOD if another grafted food descriptor still remains
            for (int i = list.size() - 1; i >= 0; i--) {
                CompoundTag rem = list.getCompound(i);
                if ("food".equals(rem.getString("keyId")) && rem.contains("paperTag", Tag.TAG_COMPOUND)) {
                    CompoundTag pt = rem.getCompound("paperTag");
                    CompoundTag foodTag = new CompoundTag();
                    foodTag.putInt("nutrition", pt.getInt(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION));
                    foodTag.putFloat("saturation", pt.getFloat(JsonTraitPaperItem.TAG_ITEM_FOOD_SAT));
                    if (pt.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_LIST)) {
                        foodTag.put("effects", pt.getList(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND).copy());
                    }
                    root.put(TAG_GRAFTED_FOOD, foodTag);
                    break;
                }
            }
        } else if ("unbreakable".equals(keyId)) {
            boolean stillHasUnbreakable = false;
            for (int i = 0; i < list.size(); i++) {
                if ("unbreakable".equals(list.getCompound(i).getString("keyId"))) {
                    stillHasUnbreakable = true;
                    break;
                }
            }
            if (!stillHasUnbreakable) {
                if (root.getBoolean(TAG_GRAFTED_UNBREAKABLE)) {
                    root.remove("Unbreakable");
                    root.remove(TAG_GRAFTED_UNBREAKABLE);
                }
            }
        } else if ((keyId.startsWith("attr:") || "core_attrs".equals(keyId) || !graftAttrId.isEmpty())
                && root.contains(TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            String attrToRemove = keyId.startsWith("attr:") ? keyId.substring(5) : "";
            ListTag attrs = root.getList(TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
            boolean removedOneLegacy = false;
            for (int i = attrs.size() - 1; i >= 0; i--) {
                CompoundTag entry = attrs.getCompound(i);
                String entryGraftId = entry.getString("graftAttrId");
                if (!graftAttrId.isEmpty()) {
                    if (graftAttrId.equals(entryGraftId)) {
                        attrs.remove(i);
                    }
                } else if ("core_attrs".equals(keyId)) {
                    String aName = entry.getString("attr");
                    if (entryGraftId.isEmpty() && ("minecraft:generic.attack_damage".equals(aName)
                            || "minecraft:generic.armor".equals(aName)
                            || "minecraft:generic.movement_speed".equals(aName))) {
                        attrs.remove(i);
                    }
                } else if (!removedOneLegacy && !attrToRemove.isEmpty() && attrToRemove.equals(entry.getString("attr"))) {
                    attrs.remove(i);
                    removedOneLegacy = true;
                }
            }
            if (attrs.isEmpty()) {
                root.remove(TAG_GRAFTED_ATTRS);
            }
        }

        if (removed.contains("paperTag", Tag.TAG_COMPOUND)) {
            ItemStack paper = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
            paper.setTag(removed.getCompound("paperTag").copy());
            return paper;
        }
        return JsonTraitPaperItem.createTraitPaper(removed.getInt("traitBit"), sourceName, null);
    }

    private static final ThreadLocal<Boolean> IN_ITEM_POWER_PROXY = ThreadLocal.withInitial(() -> false);

    public static boolean isInItemPowerProxy() {
        return IN_ITEM_POWER_PROXY.get();
    }

    @javax.annotation.Nullable
    private static Item resolveActiveItemPowerItem(CompoundTag c) {
        if (!JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(c.getString("graftKind"))) {
            return null;
        }
        String keyId = c.getString("keyId");
        if (keyId.startsWith("frame:") || "skill:totem".equals(keyId) || "skill:elytra".equals(keyId)
                || "food_always_eat".equals(keyId) || keyId.startsWith("item_prop:")) {
            return null;
        }
        String rawId = c.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID);
        if (rawId.isEmpty() && keyId.startsWith("item_power:")) {
            rawId = keyId.substring("item_power:".length());
        }
        if (rawId.isEmpty()) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(rawId);
        if (rl == null || AboveTheMemeMod.MOD_ID.equals(rl.getNamespace())) {
            return null;
        }
        Item it = ForgeRegistries.ITEMS.getValue(rl);
        return (it != null && it != Items.AIR) ? it : null;
    }

    public static boolean hasGraftedItemPower(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            if (resolveActiveItemPowerItem(list.getCompound(i)) != null) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasLegacyBuffSpecial(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(c.getString("graftKind"))
                    && "skill:buff".equals(c.getString("keyId"))) {
                CompoundTag pTag = c.getCompound("paperTag");
                if (pTag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void removeFirstItemPowerTrait(ItemStack host) {
        if (host == null || host.isEmpty() || !host.hasTag()) {
            return;
        }
        CompoundTag root = host.getTag();
        ListTag list = root.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            if (resolveActiveItemPowerItem(list.getCompound(i)) != null) {
                list.remove(i);
                if (list.isEmpty()) {
                    root.remove(TAG_GRAFTED_TRAITS);
                } else {
                    root.put(TAG_GRAFTED_TRAITS, list);
                }
                return;
            }
        }
    }

    private static void persistProxyNbtBack(ItemStack host, ItemStack proxy, @javax.annotation.Nullable CompoundTag beforeTag) {
        if (host == null || host.isEmpty() || proxy == null || proxy.isEmpty() || !host.hasTag()) {
            return;
        }
        CompoundTag afterTag = proxy.getTag();
        if (java.util.Objects.equals(beforeTag, afterTag)) {
            return;
        }
        ListTag list = getGraftedTraitsTag(host);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (resolveActiveItemPowerItem(c) == null) {
                continue;
            }
            CompoundTag pTag = c.getCompound("paperTag");
            if (afterTag == null || afterTag.isEmpty()) {
                pTag.remove(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
            } else {
                pTag.put(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, afterTag.copy());
            }
            return;
        }
    }

    public static ItemStack createGraftedProxyStack(ItemStack hostStack) {
        if (hostStack == null || hostStack.isEmpty() || !hostStack.hasTag()) {
            return ItemStack.EMPTY;
        }
        ListTag list = getGraftedTraitsTag(hostStack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            Item proxyItem = resolveActiveItemPowerItem(c);
            if (proxyItem == null) {
                continue;
            }
            CompoundTag pTag = c.getCompound("paperTag");
            ItemStack proxy = new ItemStack(proxyItem);
            if (pTag.contains(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, Tag.TAG_COMPOUND)) {
                CompoundTag clean = new CompoundTag();
                CompoundTag srcNbt = pTag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
                for (String k : srcNbt.getAllKeys()) {
                    if (!k.startsWith("abovethememe:") && !"AttributeModifiers".equals(k)) {
                        var v = srcNbt.get(k);
                        if (v != null) {
                            clean.put(k, v.copy());
                        }
                    }
                }
                if (!clean.isEmpty()) {
                    proxy.setTag(clean);
                }
            }
            return proxy;
        }
        return ItemStack.EMPTY;
    }

    public static UseAnim getGraftedProxyUseAnim(ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get()) {
            return UseAnim.NONE;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return UseAnim.NONE;
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            return proxy.getUseAnimation();
        } catch (Throwable ignored) {
            return UseAnim.NONE;
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static int getGraftedProxyUseDuration(ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get()) {
            return 0;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return 0;
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            return Math.max(0, proxy.getUseDuration());
        } catch (Throwable ignored) {
            return 0;
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static InteractionResultHolder<ItemStack> executeGraftedUse(Level level, Player player,
                                                                       InteractionHand hand, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || player == null) {
            return InteractionResultHolder.pass(host);
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            if (hasLegacyBuffSpecial(host) && !player.getCooldowns().isOnCooldown(host.getItem())) {
                if (!level.isClientSide && level instanceof ServerLevel sl) {
                    player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 160, 1));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1));
                    player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 0));
                    player.heal(4.0f);
                    java.util.List<net.minecraft.world.effect.MobEffect> harmful = new java.util.ArrayList<>();
                    for (MobEffectInstance inst : player.getActiveEffects()) {
                        if (inst.getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
                            harmful.add(inst.getEffect());
                        }
                    }
                    if (!harmful.isEmpty()) {
                        player.removeEffect(harmful.get(0));
                    }
                    for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5),
                            t -> t != player && t.isAlive() && !player.isAlliedTo(t))) {
                        Vec3 push = e.position().subtract(player.position()).normalize().scale(0.95);
                        e.push(push.x, 0.38, push.z);
                        e.hurt(sl.damageSources().magic(), 6.0f);
                    }
                    sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 26, 1.2, 0.6, 1.2, 0.12);
                    sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f, 1.3f);
                    player.getCooldowns().addCooldown(host.getItem(), 80);
                }
                return InteractionResultHolder.sidedSuccess(host, level.isClientSide);
            }
            return InteractionResultHolder.pass(host);
        }
        boolean swapped = player.getItemInHand(hand) == host;
        if (player.getCooldowns().isOnCooldown(proxy.getItem())) {
            return InteractionResultHolder.pass(host);
        }
        InteractionResult result = InteractionResult.PASS;
        boolean startedUsing = false;
        boolean consumedProxy = false;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        Item origProxyItem = proxy.getItem();
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                player.setItemInHand(hand, proxy);
            }
            InteractionResultHolder<ItemStack> res = proxy.use(level, player, hand);
            if (res != null) {
                result = res.getResult();
                ItemStack resStack = res.getObject();
                if (!level.isClientSide && !player.getAbilities().instabuild && result.consumesAction()
                        && (resStack.isEmpty() || resStack.getItem() != origProxyItem || resStack.getCount() < 1)) {
                    consumedProxy = true;
                }
            }
            startedUsing = player.isUsingItem();
        } catch (Throwable ignored) {
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (consumedProxy && !startedUsing) {
                removeFirstItemPowerTrait(host);
            }
            if (swapped) {
                player.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
        if (startedUsing) {
            player.stopUsingItem();
            player.startUsingItem(hand);
        } else if (!level.isClientSide && result.consumesAction() && !player.getCooldowns().isOnCooldown(proxy.getItem())) {
            player.getCooldowns().addCooldown(proxy.getItem(), 12);
        }
        return new InteractionResultHolder<>(result, host);
    }

    public static ItemStack executeGraftedFinishUsing(Level level, LivingEntity entity, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return host;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return host;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        Item origProxyItem = proxy.getItem();
        boolean consumedProxy = false;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, proxy);
            }
            ItemStack finished = proxy.finishUsingItem(level, entity);
            if (!level.isClientSide && !(entity instanceof Player p && p.getAbilities().instabuild)) {
                if (finished == null || finished.isEmpty() || finished.getItem() != origProxyItem
                        || finished.getCount() < 1 || proxy.isEmpty() || proxy.getItem() != origProxyItem
                        || proxy.getCount() < 1) {
                    consumedProxy = true;
                }
            }
            if (!level.isClientSide && entity instanceof Player p && !p.getCooldowns().isOnCooldown(origProxyItem)) {
                p.getCooldowns().addCooldown(origProxyItem, 12);
            }
        } catch (Throwable ignored) {
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (consumedProxy) {
                removeFirstItemPowerTrait(host);
            }
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
        return host;
    }

    public static com.google.common.collect.Multimap<Attribute, AttributeModifier> buildGraftedOnlyAttributeMap(
            ItemStack stack, EquipmentSlot slot) {
        com.google.common.collect.ImmutableMultimap.Builder<Attribute, AttributeModifier> builder =
                com.google.common.collect.ImmutableMultimap.builder();
        if (stack == null || stack.isEmpty() || !stack.hasTag()
                || !stack.getTag().contains(TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            return builder.build();
        }
        ListTag list = stack.getTag().getList(TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        String eventSlot = slot.getName();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String s = entry.getString("slot");
            if (!s.isEmpty() && !s.equals(eventSlot)) {
                continue;
            }
            ResourceLocation attrRl = ResourceLocation.tryParse(entry.getString("attr"));
            Attribute attr = attrRl != null ? ForgeRegistries.ATTRIBUTES.getValue(attrRl) : null;
            if (attr == null) {
                continue;
            }
            double amt = entry.getDouble("amount");
            int opVal = entry.getInt("op");
            AttributeModifier.Operation op = AttributeModifier.Operation.fromValue(Math.max(0, Math.min(2, opVal)));
            UUID uuid = UUID.nameUUIDFromBytes(("abovethememe:item_graft_" + i + "_" + attrRl + "_" + eventSlot).getBytes(StandardCharsets.UTF_8));
            builder.put(attr, new AttributeModifier(uuid, "Grafted Concept Attribute", amt, op));
        }
        return builder.build();
    }

    public static InteractionResult executeGraftedUseOn(UseOnContext ctx, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || ctx == null || ctx.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return InteractionResult.PASS;
        }
        Player player = ctx.getPlayer();
        InteractionHand hand = ctx.getHand();
        boolean swapped = player.getItemInHand(hand) == host;
        boolean consumedProxy = false;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        Item origProxyItem = proxy.getItem();
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                player.setItemInHand(hand, proxy);
            }
            BlockHitResult bhr = new BlockHitResult(ctx.getClickLocation(), ctx.getClickedFace(), ctx.getClickedPos(), ctx.isInside());
            InteractionResult res = proxy.useOn(new UseOnContext(player, hand, bhr));
            ItemStack heldAfter = player.getItemInHand(hand);
            if (!ctx.getLevel().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                    && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)) {
                consumedProxy = true;
            }
            if (!ctx.getLevel().isClientSide && res.consumesAction() && !consumedProxy && !player.getCooldowns().isOnCooldown(origProxyItem)) {
                player.getCooldowns().addCooldown(origProxyItem, 12);
            }
            return res;
        } catch (Throwable ignored) {
            return InteractionResult.PASS;
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (consumedProxy) {
                removeFirstItemPowerTrait(host);
            }
            if (swapped) {
                player.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static InteractionResult executeGraftedUseFirst(UseOnContext ctx, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || ctx == null || ctx.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return InteractionResult.PASS;
        }
        Player player = ctx.getPlayer();
        InteractionHand hand = ctx.getHand();
        boolean swapped = player.getItemInHand(hand) == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        Item origProxyItem = proxy.getItem();
        boolean consumedProxy = false;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                player.setItemInHand(hand, proxy);
            }
            BlockHitResult bhr = new BlockHitResult(ctx.getClickLocation(), ctx.getClickedFace(), ctx.getClickedPos(), ctx.isInside());
            InteractionResult res = proxy.onItemUseFirst(new UseOnContext(player, hand, bhr));
            ItemStack heldAfter = player.getItemInHand(hand);
            if (!ctx.getLevel().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                    && (proxy.isEmpty() || proxy.getItem() != origProxyItem || proxy.getCount() < 1
                    || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                consumedProxy = true;
            }
            return res;
        } catch (Throwable ignored) {
            return InteractionResult.PASS;
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (consumedProxy) {
                removeFirstItemPowerTrait(host);
            }
            if (swapped) {
                player.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static InteractionResult executeGraftedInteractLiving(Player player, LivingEntity target,
                                                                 InteractionHand hand, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || player == null || target == null) {
            return InteractionResult.PASS;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return InteractionResult.PASS;
        }
        boolean swapped = player.getItemInHand(hand) == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        Item origProxyItem = proxy.getItem();
        boolean consumedProxy = false;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                player.setItemInHand(hand, proxy);
            }
            InteractionResult res = proxy.interactLivingEntity(player, target, hand);
            ItemStack heldAfter = player.getItemInHand(hand);
            if (!player.level().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                    && (proxy.isEmpty() || proxy.getItem() != origProxyItem || proxy.getCount() < 1
                    || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                consumedProxy = true;
            }
            return res;
        } catch (Throwable ignored) {
            return InteractionResult.PASS;
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (consumedProxy) {
                removeFirstItemPowerTrait(host);
            }
            if (swapped) {
                player.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static void executeGraftedReleaseUsing(Level level, LivingEntity entity, ItemStack host, int timeLeft) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, proxy);
            }
            proxy.releaseUsing(level, entity, timeLeft);
        } catch (Throwable ignored) {
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static void executeGraftedUseTick(Level level, LivingEntity entity, ItemStack host, int remainingTicks) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, proxy);
            }
            proxy.onUseTick(level, entity, remainingTicks);
        } catch (Throwable ignored) {
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static boolean executeGraftedLeftClickEntity(Player player, Entity target, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || player == null || target == null) {
            return false;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return false;
        }
        boolean swapped = player.getMainHandItem() == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                player.setItemInHand(InteractionHand.MAIN_HAND, proxy);
            }
            return proxy.getItem().onLeftClickEntity(proxy, player, target);
        } catch (Throwable ignored) {
            return false;
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (swapped) {
                player.setItemInHand(InteractionHand.MAIN_HAND, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static void executeGraftedHurtEnemy(LivingEntity target, Player attacker, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || attacker == null || target == null) {
            return;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return;
        }
        boolean swapped = attacker.getMainHandItem() == host;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                attacker.setItemInHand(InteractionHand.MAIN_HAND, proxy);
            }
            proxy.hurtEnemy(target, attacker);
        } catch (Throwable ignored) {
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (swapped) {
                attacker.setItemInHand(InteractionHand.MAIN_HAND, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static boolean executeGraftedEntitySwing(LivingEntity entity, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return false;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return false;
        }
        InteractionHand hand = entity.getMainHandItem() == host ? InteractionHand.MAIN_HAND
                : (entity.getOffhandItem() == host ? InteractionHand.OFF_HAND : null);
        boolean swapped = hand != null;
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, proxy);
            }
            return proxy.onEntitySwing(entity);
        } catch (Throwable ignored) {
            return false;
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static void executeGraftedInventoryTick(Level level, Entity entity, ItemStack host, int slotId, boolean isSelected) {
        if (level == null || level.isClientSide || IN_ITEM_POWER_PROXY.get() || entity == null
                || host == null || host.isEmpty() || !host.hasTag()) {
            return;
        }
        ListTag list = getGraftedTraitsTag(host);
        boolean hasTickableProxy = false;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (!JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(c.getString("graftKind"))) {
                continue;
            }
            String keyId = c.getString("keyId");
            if (keyId.startsWith("frame:")) {
                continue;
            }
            String rawId = c.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID);
            if (rawId.isEmpty() && keyId.startsWith("item_power:")) {
                rawId = keyId.substring("item_power:".length());
            }
            if (rawId.isEmpty()) {
                continue;
            }
            ResourceLocation rl = ResourceLocation.tryParse(rawId);
            if (rl == null || "minecraft".equals(rl.getNamespace()) || AboveTheMemeMod.MOD_ID.equals(rl.getNamespace())) {
                continue;
            }
            Item it = ForgeRegistries.ITEMS.getValue(rl);
            if (it != null && it != Items.AIR && ItemMechanicInspector.overridesInventoryTick(it)) {
                hasTickableProxy = true;
            }
            break;
        }
        if (!hasTickableProxy) {
            return;
        }
        ItemStack proxy = createGraftedProxyStack(host);
        if (proxy.isEmpty()) {
            return;
        }
        CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
        Player invOwner = entity instanceof Player p && slotId >= 0 && slotId < p.getInventory().getContainerSize() ? p : null;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            proxy.inventoryTick(level, entity, slotId, isSelected);
        } catch (Throwable ignored) {
        } finally {
            persistProxyNbtBack(host, proxy, beforeTag);
            if (invOwner != null && invOwner.getInventory().getItem(slotId) != host) {
                invOwner.getInventory().setItem(slotId, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemAttributeModifiers(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !stack.hasTag()) {
            return;
        }
        CompoundTag tag = stack.getTag();
        String eventSlot = event.getSlotType().getName();
        if (tag.contains(ItemMechanicInspector.TAG_SEVERED_ATTRS, Tag.TAG_LIST)) {
            ListTag severedList = tag.getList(ItemMechanicInspector.TAG_SEVERED_ATTRS, Tag.TAG_STRING);
            for (int i = 0; i < severedList.size(); i++) {
                String entry = severedList.getString(i);
                int sep = entry.indexOf('|');
                if (sep <= 0) {
                    continue;
                }
                String s = entry.substring(0, sep);
                if (!s.equals(eventSlot)) {
                    continue;
                }
                ResourceLocation rl = ResourceLocation.tryParse(entry.substring(sep + 1));
                Attribute attr = rl != null ? ForgeRegistries.ATTRIBUTES.getValue(rl) : null;
                if (attr != null) {
                    event.removeAttribute(attr);
                }
            }
        }
        if (!tag.contains(TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = tag.getList(TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String slot = entry.getString("slot");
            if (!slot.isEmpty() && !slot.equals(eventSlot)) {
                continue;
            }
            ResourceLocation attrRl = ResourceLocation.tryParse(entry.getString("attr"));
            Attribute attr = attrRl != null ? ForgeRegistries.ATTRIBUTES.getValue(attrRl) : null;
            if (attr == null) {
                continue;
            }
            double amt = entry.getDouble("amount");
            int opVal = entry.getInt("op");
            AttributeModifier.Operation op = AttributeModifier.Operation.fromValue(Math.max(0, Math.min(2, opVal)));
            UUID uuid = UUID.nameUUIDFromBytes(("abovethememe:item_graft_" + i + "_" + attrRl + "_" + eventSlot).getBytes(StandardCharsets.UTF_8));
            event.addModifier(attr, new AttributeModifier(uuid, "Grafted Concept Attribute", amt, op));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !stack.hasTag()) {
            return;
        }
        CompoundTag tag = stack.getTag();
        Player player = event.getEntity();

        // Grafted food lets ANY item (stick / sword / block) start authentic chewing -> finishEatingGraftedFood!
        if (hasGraftedFood(stack) && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            boolean alwaysEat = !ItemMechanicInspector.isAlwaysEatSevered(stack);
            if (player.canEat(alwaysEat)) {
                player.startUsingItem(event.getHand());
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
                return;
            }
        }

        // Right-clicking any non-projectile item grafted with pearl:teleport launches a real Ender Pearl!
        if (!ConceptBladeAttachment.isConceptBlade(stack)
                && hasGraftedSkill(stack, "pearl:teleport")
                && !(stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem
                || stack.getItem() instanceof TridentItem || stack.is(Items.SNOWBALL)
                || stack.is(Items.EGG) || stack.is(Items.ENDER_PEARL))
                && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            if (!player.level().isClientSide) {
                ThrownEnderpearl pearl = new ThrownEnderpearl(player.level(), player);
                ItemStack pearlStack = new ItemStack(Items.ENDER_PEARL);
                pearlStack.getOrCreateTag().putBoolean(ItemMechanicInspector.TAG_SEVERED_PEARL_RECOIL, true);
                pearl.setItem(pearlStack);
                pearl.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.5f, 1.0f);
                player.level().addFreshEntity(pearl);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL, 0.5f, 0.4f / (player.getRandom().nextFloat() * 0.4f + 0.8f));
                player.getCooldowns().addCooldown(stack.getItem(), 15);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            return;
        }

        // Right-clicking any non-blade item grafted with an Active Skill casts it directly like a wand!
        if (!ConceptBladeAttachment.isConceptBlade(stack)) {
            var activeSkills = getGraftedActiveSkills(stack);
            if (!activeSkills.isEmpty()) {
                if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                    NativeMobMechanicEngine.castSkillSpec(sp.serverLevel(), sp, activeSkills.get(0));
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
        }

        // Block torn-off food / special item usage when no replacement active power/food was grafted onto it
        boolean allowReGraftUse = hasGraftedFood(stack)
                || hasGraftedItemPower(stack)
                || hasGraftedSkill(stack, "pearl:teleport")
                || !getGraftedActiveSkills(stack).isEmpty()
                || hasLegacyBuffSpecial(stack);
        if ((tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FOOD) && !allowReGraftUse)
                || (ItemMechanicInspector.isSpecialSevered(stack) && !allowReGraftUse)) {
            if (!player.level().isClientSide) {
                player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".item_severed_disabled")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockSevered(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (ItemMechanicInspector.isSpecialSevered(stack)
                && !hasGraftedFood(stack)
                && !hasGraftedItemPower(stack)
                && !hasGraftedSkill(stack, "pearl:teleport")
                && getGraftedActiveSkills(stack).isEmpty()) {
            event.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSevered(PlayerInteractEvent.EntityInteract event) {
        if (ItemMechanicInspector.isSpecialSevered(event.getItemStack()) && !hasGraftedItemPower(event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    @SubscribeEvent
    public static void onFurnaceFuelBurnTime(FurnaceFuelBurnTimeEvent event) {
        ItemStack stack = event.getItemStack();
        int graftedBurn = getGraftedBurnTime(stack);
        if (graftedBurn > 0) {
            int nativeBurn = event.getBurnTime();
            event.setBurnTime(nativeBurn > 0 ? Math.max(nativeBurn, graftedBurn) : graftedBurn);
            return;
        }
        if (ItemMechanicInspector.isFuelSevered(stack)) {
            event.setBurnTime(0);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEnderPearlTeleport(EntityTeleportEvent.EnderPearl event) {
        ItemStack pearlStack = event.getPearlEntity().getItem();
        if (ItemMechanicInspector.isPearlTeleportSevered(pearlStack)
                && !hasGraftedSkill(pearlStack, "pearl:teleport")) {
            event.setCanceled(true);
            return;
        }
        if (ItemMechanicInspector.isPearlRecoilSevered(pearlStack)) {
            event.setAttackDamage(0.0f);
        }
    }

    private static boolean isProjectileShooterItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item it = stack.getItem();
        return it instanceof BowItem || it instanceof CrossbowItem || it instanceof TridentItem
                || it instanceof SnowballItem || it instanceof EggItem;
    }

    @SubscribeEvent
    public static void onProjectileJoinForPearlGraft(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide
                || !(event.getEntity() instanceof Projectile proj)
                || proj instanceof ThrownEnderpearl
                || proj instanceof FishingHook) {
            return;
        }
        if (proj.getOwner() instanceof Player p) {
            ItemStack firing = p.isUsingItem() ? p.getItemInHand(p.getUsedItemHand()) : ItemStack.EMPTY;
            if (firing.isEmpty()) {
                ItemStack main = p.getMainHandItem();
                ItemStack off = p.getOffhandItem();
                if (isProjectileShooterItem(main)) {
                    firing = main;
                } else if (isProjectileShooterItem(off)) {
                    firing = off;
                }
            }
            if (!firing.isEmpty() && hasGraftedSkill(firing, "pearl:teleport")) {
                proj.getPersistentData().putBoolean("abovethememe:pearl_tp", true);
            }
        }
    }

    @SubscribeEvent
    public static void onProjectileImpactPearlGraft(ProjectileImpactEvent event) {
        Projectile proj = event.getProjectile();
        if (proj.level().isClientSide || !proj.getPersistentData().getBoolean("abovethememe:pearl_tp")) {
            return;
        }
        proj.getPersistentData().remove("abovethememe:pearl_tp");
        if (proj.getOwner() instanceof net.minecraft.server.level.ServerPlayer sp
                && sp.isAlive()
                && proj.level() == sp.serverLevel()
                && !sp.isSleeping()) {
            if (sp.isPassenger()) {
                sp.stopRiding();
            }
            Vec3 hitPos = event.getRayTraceResult().getLocation();
            double destY = hitPos.y + 0.1;
            if (event.getRayTraceResult() instanceof BlockHitResult bhr
                    && bhr.getDirection() == net.minecraft.core.Direction.DOWN) {
                destY = hitPos.y - sp.getBbHeight() - 0.05;
            }
            sp.teleportTo(sp.serverLevel(), hitPos.x, destY, hitPos.z, sp.getYRot(), sp.getXRot());
            sp.fallDistance = 0.0f;
            sp.serverLevel().sendParticles(ParticleTypes.PORTAL, hitPos.x, destY + 0.5, hitPos.z, 24, 0.3, 0.5, 0.3, 0.2);
            sp.serverLevel().playSound(null, hitPos.x, destY, hitPos.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClickBlockSevered(PlayerInteractEvent.LeftClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (ItemMechanicInspector.isSpecialSevered(stack)) {
            Level level = event.getLevel();
            if (level.getBlockState(event.getPos()).getDestroySpeed(level, event.getPos()) < 0.0f) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onUseItemTick(LivingEntityUseItemEvent.Tick event) {
        ItemStack stack = event.getItem();
        if (!hasGraftedFood(stack) || event.getDuration() % 4 != 0) {
            return;
        }
        LivingEntity living = event.getEntity();
        if (!living.level().isClientSide && living.level() instanceof ServerLevel sl) {
            sl.playSound(null, living.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS,
                    0.55f + living.getRandom().nextFloat() * 0.25f, 0.9f + living.getRandom().nextFloat() * 0.2f);
            Vec3 look = living.getLookAngle();
            sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, stack),
                    living.getX() + look.x * 0.45,
                    living.getEyeY() - 0.12 + look.y * 0.25,
                    living.getZ() + look.z * 0.45,
                    4, 0.08, 0.08, 0.08, 0.05);
        }
    }

    public static ItemStack finishEatingGraftedFood(Level level, Player player, ItemStack stack) {
        if (!hasGraftedFood(stack)) {
            return stack;
        }
        CompoundTag foodTag = stack.getTag().getCompound(TAG_GRAFTED_FOOD);
        int nutrition = Math.max(1, foodTag.getInt("nutrition"));
        float sat = Math.max(0.2f, foodTag.getFloat("saturation"));
        if (!level.isClientSide) {
            player.getFoodData().eat(nutrition, sat);
            ListTag effs = foodTag.getList("effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < effs.size(); i++) {
                CompoundTag eTag = effs.getCompound(i);
                float prob = eTag.contains("prob") ? eTag.getFloat("prob") : 1.0f;
                if (player.getRandom().nextFloat() <= prob) {
                    MobEffectInstance inst = MobEffectInstance.load(eTag);
                    if (inst != null) {
                        player.addEffect(inst);
                    }
                }
            }
            for (MobEffectInstance graftedEff : getGraftedEffectSpecs(stack)) {
                player.addEffect(new MobEffectInstance(graftedEff));
            }
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.9f, 1.05f);
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.6f, 0.9f + player.getRandom().nextFloat() * 0.2f);
            if (level instanceof ServerLevel sl) {
                Vec3 look = player.getLookAngle();
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, stack),
                        player.getX() + look.x * 0.45,
                        player.getEyeY() - 0.1 + look.y * 0.25,
                        player.getZ() + look.z * 0.45,
                        10, 0.12, 0.12, 0.12, 0.08);
            }
            if (stack.isDamageableItem() || stack.getMaxStackSize() == 1) {
                player.getCooldowns().addCooldown(stack.getItem(), 80);
            } else if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return stack;
    }

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || left.getCount() != 1 || !canGraft(left, right)) {
            return;
        }
        ItemStack out = left.copyWithCount(1);
        if (!graftTraitOntoItem(out, right)) {
            return;
        }
        String customName = event.getName();
        if (customName != null && !customName.isBlank()) {
            out.setHoverName(Component.literal(customName));
        }
        event.setOutput(out);
        event.setCost(1);
        event.setMaterialCost(1);
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !stack.hasTag()) {
            return;
        }
        CompoundTag tag = stack.getTag();
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FOOD)) {
            event.getToolTip().add(Component.literal("✖ 营养与食用机制已被切除").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_SPECIAL)) {
            event.getToolTip().add(Component.literal("✖ 异界权能已彻底切断（左键秒杀/右键技能/被动护盾已失效，沦为凡铁）").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_DURABILITY)) {
            event.getToolTip().add(Component.literal("✖ 耐久稳定性已被切裂").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FLOW)) {
            event.getToolTip().add(Component.literal("✖ 流体/火焰可流动性已被切除（倒出或点燃后将静止凝固）").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (ItemMechanicInspector.hasSeveredFoodEffects(stack)) {
            int cnt = ItemMechanicInspector.getSeveredFoodEffectIndices(stack).size();
            event.getToolTip().add(Component.literal("✖ 已切除 " + cnt + " 项食物附带药水").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_ALWAYS_EAT)) {
            event.getToolTip().add(Component.literal("✖ 随时可食用机制已被切除").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FOIL)) {
            event.getToolTip().add(Component.literal("✖ 附魔光泽已被剥离").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FIRE_RESIST)) {
            event.getToolTip().add(Component.literal("✖ 防火耐岩浆已被切除（掉落岩浆会烧毁）").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_MAX_STACK)) {
            event.getToolTip().add(Component.literal("✖ 堆叠上限已被压缩为 1").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_FUEL)) {
            event.getToolTip().add(Component.literal("✖ 熔炉燃烧值已被剥离（已熄火）").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_PEARL_TP)) {
            event.getToolTip().add(Component.literal("✖ 空间落点瞬移已被切除").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_PEARL_RECOIL)) {
            event.getToolTip().add(Component.literal("✔ 5点瞬移摔落反伤已切除（无伤瞬移）").withStyle(ChatFormatting.GREEN));
        }
        ListTag grafted = getGraftedTraitsTag(stack);
        for (int i = 0; i < grafted.size(); i++) {
            String lbl = grafted.getCompound(i).getString("label");
            if (!lbl.isEmpty()) {
                event.getToolTip().add(Component.literal("✦ 概念赋予：" + lbl).withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
    }
}

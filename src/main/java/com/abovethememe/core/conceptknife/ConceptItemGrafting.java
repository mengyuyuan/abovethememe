package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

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

    private static volatile @Nullable BooleanSupplier clientCanSeeModsCheck;

    private ConceptItemGrafting() {
    }

    public static void setClientViewerCheck(@Nullable BooleanSupplier check) {
        clientCanSeeModsCheck = check;
    }

    public static boolean canActiveClientSeeItemModifications() {
        BooleanSupplier check = clientCanSeeModsCheck;
        return check != null && check.getAsBoolean();
    }

    public static boolean canViewerSeeItemModifications(@Nullable Player viewer) {
        return true;
    }

    public static boolean isStealthModifiedItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || OobFrameConcept.isNativeOobItem(stack)) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return hasAnyGraft(stack)
                || ItemMechanicInspector.hasAnySeveredModification(stack)
                || ConceptBladeAttachment.isAttached(stack)
                || tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED)
                || tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ATTRS_SAVED)
                || tag.getBoolean(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE_SAVED);
    }

    public static ItemStack createStealthTooltipCopy(ItemStack stack) {
        ItemStack copy = stack.copy();
        if (!copy.hasTag()) {
            return copy;
        }
        CompoundTag tag = copy.getTag();
        if (tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED)) {
            if (tag.contains(ItemMechanicInspector.TAG_ORIG_ENCHS, Tag.TAG_LIST)) {
                tag.put("Enchantments", tag.getList(ItemMechanicInspector.TAG_ORIG_ENCHS, Tag.TAG_COMPOUND).copy());
            } else {
                tag.remove("Enchantments");
            }
            if (tag.contains(ItemMechanicInspector.TAG_ORIG_STORED_ENCHS, Tag.TAG_LIST)) {
                tag.put("StoredEnchantments", tag.getList(ItemMechanicInspector.TAG_ORIG_STORED_ENCHS, Tag.TAG_COMPOUND).copy());
            } else {
                tag.remove("StoredEnchantments");
            }
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ATTRS_SAVED)) {
            if (tag.getBoolean(ItemMechanicInspector.TAG_ORIG_HAD_ATTRS)) {
                tag.put("AttributeModifiers", tag.getList(ItemMechanicInspector.TAG_ORIG_ATTRS, Tag.TAG_COMPOUND).copy());
            } else {
                tag.remove("AttributeModifiers");
            }
        }
        if (tag.getBoolean(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE_SAVED)) {
            if (tag.getBoolean(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE)) {
                tag.putBoolean("Unbreakable", true);
            } else {
                tag.remove("Unbreakable");
            }
        }
        List<String> toRemove = new ArrayList<>();
        for (String key : tag.getAllKeys()) {
            if (key.startsWith("abovethememe:")) {
                toRemove.add(key);
            }
        }
        for (String key : toRemove) {
            tag.remove(key);
        }
        if (tag.isEmpty()) {
            copy.setTag(null);
        }
        return copy;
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
                || stack.getTag().contains(TAG_GRAFTED_FOOD)
                || stack.getTag().getBoolean(TAG_GRAFTED_UNBREAKABLE)
                || stack.getTag().getBoolean(TAG_GRAFTED_FRAGILE));
    }

    public static boolean canGraft(ItemStack target, ItemStack paper) {
        if (target == null || target.isEmpty()
                || target.getItem() instanceof JsonTraitPaperItem
                || target.getItem() instanceof ConceptKnifeItem
                || paper == null || !(paper.getItem() instanceof JsonTraitPaperItem)) {
            return false;
        }
        CompoundTag pTag = paper.getTag();
        if (pTag == null || pTag.isEmpty()) {
            return false;
        }
        if ("skill:buff".equals(pTag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                && pTag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID).isEmpty()) {
            return false;
        }
        return pTag.contains(JsonTraitPaperItem.TAG_PAPER_KIND)
                || pTag.contains(JsonTraitPaperItem.TAG_TRAIT_BIT)
                || pTag.contains(JsonTraitPaperItem.TAG_EFFECT_ID)
                || pTag.contains(JsonTraitPaperItem.TAG_ITEM_ENCH_ID)
                || pTag.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION)
                || pTag.contains(JsonTraitPaperItem.TAG_KEY_ID);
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
            ItemMechanicInspector.snapshotOriginalEnchsIfAbsent(target);
            Map<Enchantment, Integer> cur = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(target));
            cur.merge(ench, addLvl, (a, b) -> Math.min(20, Math.max(a, b) + (a.equals(b) ? 1 : 0)));
            EnchantmentHelper.setEnchantments(cur, target);
            return true;
        }

        // 2. Unbreakable grafting (and cap non-enchantment grafted traits at 64)
        if (getGraftedTraitsTag(target).size() >= 64) {
            return false;
        }
        if (JsonTraitPaperItem.KIND_ITEM_UNBREAKABLE.equals(kind) || pTag.getBoolean(JsonTraitPaperItem.TAG_ITEM_UNBREAKABLE)) {
            ItemMechanicInspector.snapshotOriginalUnbreakableIfAbsent(target);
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
            ItemMechanicInspector.snapshotOriginalUnbreakableIfAbsent(target);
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
        if (checkKeyId != null && checkKeyId.startsWith("sound:")) {
            String soundLabel = paper.getHoverName().getString();
            recordGraftedDescriptor(target, kind, 0, checkKeyId, soundLabel, "", "", pTag);
            return true;
        }

        // 3. Attribute grafting (item attr, mod attr, or core TRAIT_ATTRIBUTES!)
        if (JsonTraitPaperItem.KIND_ITEM_ATTR.equals(kind) || JsonTraitPaperItem.KIND_MOD_ATTR.equals(kind)) {
            String attrId = pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
            double val = pTag.getDouble(JsonTraitPaperItem.TAG_MOD_VALUE);
            int op = pTag.contains(JsonTraitPaperItem.TAG_ITEM_OP) ? pTag.getInt(JsonTraitPaperItem.TAG_ITEM_OP) : 0;
            String slotName = target.getItem() instanceof ArmorItem ai
                    ? ai.getEquipmentSlot().getName()
                    : "any_hand";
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

        // 4. Food grafting -> ANY item becomes genuinely edible! (Merge multiple food grafts cleanly instead of overwriting!)
        if (JsonTraitPaperItem.KIND_ITEM_FOOD.equals(kind) || pTag.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION)) {
            int newNut = Math.max(1, pTag.getInt(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION));
            float newSat = Math.max(0.2f, pTag.getFloat(JsonTraitPaperItem.TAG_ITEM_FOOD_SAT));
            CompoundTag root = target.getOrCreateTag();
            CompoundTag foodTag = root.contains(TAG_GRAFTED_FOOD, Tag.TAG_COMPOUND)
                    ? root.getCompound(TAG_GRAFTED_FOOD).copy() : new CompoundTag();
            if (root.contains(TAG_GRAFTED_FOOD, Tag.TAG_COMPOUND)) {
                int oldNut = Math.max(0, foodTag.getInt("nutrition"));
                float oldSat = Math.max(0.0f, foodTag.getFloat("saturation"));
                foodTag.putInt("nutrition", Math.min(20, Math.max(oldNut, newNut) + Math.min(oldNut, newNut) / 2));
                foodTag.putFloat("saturation", Math.min(2.0f, Math.max(oldSat, newSat)));
            } else {
                foodTag.putInt("nutrition", Math.min(20, newNut));
                foodTag.putFloat("saturation", Math.min(2.0f, newSat));
            }
            ListTag mergedEffects = foodTag.contains("effects", Tag.TAG_LIST)
                    ? foodTag.getList("effects", Tag.TAG_COMPOUND).copy() : new ListTag();
            if (pTag.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_LIST)) {
                ListTag addEffects = pTag.getList(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND);
                for (int i = 0; i < addEffects.size(); i++) {
                    mergedEffects.add(addEffects.getCompound(i).copy());
                }
            }
            foodTag.put("effects", mergedEffects);
            root.put(TAG_GRAFTED_FOOD, foodTag);
            recordGraftedDescriptor(target, 0, "food", "可食用化 (" + newNut + "饱食)", "", "", pTag);
            return true;
        }

        // 5a. Mod NBT direct tag grafting onto ANY ItemStack (filtering dangerous internal keys)
        if (JsonTraitPaperItem.KIND_MOD_NBT.equals(kind)) {
            String rawKey = pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
            String targetKey = rawKey;
            int hashIdx = targetKey.lastIndexOf('#');
            if (hashIdx >= 0 && hashIdx + 1 < targetKey.length()) {
                targetKey = targetKey.substring(hashIdx + 1);
            }
            if (isForbiddenItemGraftNbtKey(targetKey)) {
                return false;
            }
            Tag rawVal = pTag.get(JsonTraitPaperItem.TAG_RAW_NBT_VALUE);
            if (rawVal == null && pTag.contains(JsonTraitPaperItem.TAG_MOD_VALUE, Tag.TAG_ANY_NUMERIC)) {
                rawVal = net.minecraft.nbt.DoubleTag.valueOf(pTag.getDouble(JsonTraitPaperItem.TAG_MOD_VALUE));
            }
            if (rawVal == null) {
                return false;
            }
            if (targetKey.contains(".")) {
                String[] parts = targetKey.split("\\.");
                if (parts.length == 0) {
                    return false;
                }
                for (String seg : parts) {
                    if (isForbiddenItemGraftNbtKey(seg)) {
                        return false;
                    }
                }
                CompoundTag cursor = target.getOrCreateTag();
                for (int i = 0; i < parts.length - 1; i++) {
                    String seg = parts[i];
                    if (!cursor.contains(seg, Tag.TAG_COMPOUND)) {
                        cursor.put(seg, new CompoundTag());
                    }
                    cursor = cursor.getCompound(seg);
                }
                cursor.put(parts[parts.length - 1], sanitizeItemGraftNbtTag(rawVal));
            } else {
                target.getOrCreateTag().put(targetKey, sanitizeItemGraftNbtTag(rawVal));
            }
            String label = paper.getHoverName().getString();
            recordGraftedDescriptor(target, kind, 0, rawKey, label, "", "", pTag);
            return true;
        }

        // 5. Universal Mechanic / Block Trait / AI Skill / Potion Effect / Rules / Models / Loot / UI grafting
        String keyId = pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        String effectId = pTag.getString(JsonTraitPaperItem.TAG_EFFECT_ID);
        String label = paper.getHoverName().getString();
        if (JsonTraitPaperItem.KIND_EFFECT.equals(kind) || !effectId.isEmpty()) {
            ResourceLocation effRl = ResourceLocation.tryParse(effectId);
            MobEffect effObj = effRl != null ? ForgeRegistries.MOB_EFFECTS.getValue(effRl) : null;
            if (effObj != null) {
                int amp = Math.max(0, pTag.getInt(JsonTraitPaperItem.TAG_EFFECT_AMP));
                int dur = pTag.contains(JsonTraitPaperItem.TAG_EFFECT_DUR)
                        ? pTag.getInt(JsonTraitPaperItem.TAG_EFFECT_DUR) : 200;
                label = "药水效果 · " + effObj.getDisplayName().getString()
                        + (amp > 0 ? " Lv." + (amp + 1) : "")
                        + (effObj.isInstantenous() ? "" : " (" + Math.max(1, dur / 20) + "s)");
            }
        }
        if (JsonTraitPaperItem.KIND_MOD_GOAL.equals(kind)) {
            if ("skill:buff".equals(keyId)) {
                return false;
            }
            if (keyId.contains("|")) {
                kind = JsonTraitPaperItem.KIND_NATIVE_SKILL;
            }
        }
        if ("block_solid_collision".equals(keyId)) {
            String graftAttrId = UUID.randomUUID().toString();
            String slotName = inferDefaultSlot(target, "armor").getName();
            appendGraftedAttr(target, "minecraft:generic.armor", 4.0, 0, slotName, graftAttrId);
            appendGraftedAttr(target, "minecraft:generic.knockback_resistance", 1.0, 0, slotName, graftAttrId);
            recordGraftedDescriptor(target, kind, traitBit, keyId, label, effectId, "", pTag, graftAttrId);
            return true;
        }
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
        if (list.size() >= 64) {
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
            String k = c.getString("keyId");
            if (JsonTraitPaperItem.KIND_BIO_PASSIVE.equals(c.getString("graftKind")) && passiveKey.equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_TRANSPARENT_BODY.equals(passiveKey) && "block_transparent".equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_EXPLOSIVE_BODY.equals(passiveKey) && "block_explosive".equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_CLIMATE_NETHER.equals(passiveKey) && "climate_nether".equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_CLIMATE_COLD.equals(passiveKey) && "climate_cold".equals(k)) {
                return true;
            }
            if (NativeMobMechanicEngine.BIO_SLIME_BOUNCE.equals(passiveKey) && "bounce_slime".equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(passiveKey) && EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_HATRED_MAGNET.equals(passiveKey) && EntityConceptRulesHandler.BIO_HATRED_MAGNET.equals(k)) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_KEEP_INVENTORY.equals(passiveKey)
                    && (WorldConceptHandler.KEY_KEEP_INVENTORY.equals(k) || EntityConceptRulesHandler.BIO_KEEP_INVENTORY.equals(k))) {
                return true;
            }
            if (EntityConceptRulesHandler.BIO_FORCE_DROP.equals(passiveKey)
                    && (WorldConceptHandler.KEY_FORCE_DROP.equals(k) || EntityConceptRulesHandler.BIO_FORCE_DROP.equals(k))) {
                return true;
            }
        }
        return false;
    }

    public static java.util.List<String> getGraftedBioPassives(ItemStack stack) {
        return collectGraftedKeysByKind(stack, JsonTraitPaperItem.KIND_BIO_PASSIVE);
    }

    public static String getGraftedSoundId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(TAG_GRAFTED_TRAITS)) {
            return "";
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = list.size() - 1; i >= 0; i--) {
            String keyId = list.getCompound(i).getString("keyId");
            if (keyId.startsWith("sound:")) {
                return keyId.substring("sound:".length());
            }
        }
        return "";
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
                int dur;
                if (eff.isInstantenous()) {
                    dur = 1;
                } else {
                    dur = pTag.contains(JsonTraitPaperItem.TAG_EFFECT_DUR)
                            ? Math.max(20, pTag.getInt(JsonTraitPaperItem.TAG_EFFECT_DUR))
                            : 200;
                }
                out.add(new MobEffectInstance(eff, dur, amp));
            }
        }
        return out;
    }

    public static void applyGraftedEffectInstance(@Nullable LivingEntity source, LivingEntity target, MobEffectInstance spec) {
        if (target == null || spec == null || spec.getEffect() == null) {
            return;
        }
        MobEffect eff = spec.getEffect();
        if (eff.isInstantenous()) {
            eff.applyInstantenousEffect(source, source, target, spec.getAmplifier(), 1.0);
        } else {
            target.addEffect(new MobEffectInstance(eff, Math.max(1, spec.getDuration()), spec.getAmplifier(),
                    spec.isAmbient(), spec.isVisible(), spec.showIcon()));
        }
    }

    public static void applyAllGraftedEffectsOnConsume(Level level, LivingEntity consumer, ItemStack stack) {
        if (level == null || level.isClientSide || consumer == null || stack == null || stack.isEmpty()) {
            return;
        }
        for (MobEffectInstance graftedEff : getGraftedEffectSpecs(stack)) {
            applyGraftedEffectInstance(consumer, consumer, graftedEff);
        }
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
            String sp = c.getString("specialKind");
            String k = c.getString("keyId");
            if (kind.equals(sp) || kind.equals(k)) {
                return true;
            }
            if (("slime".equals(kind) && ("bounce_slime".equals(k) || NativeMobMechanicEngine.BIO_SLIME_BOUNCE.equals(k)))
                    || ("ice".equals(kind) && "slippery_ice".equals(k))
                    || ("honey".equals(kind) && "sticky_honey".equals(k))
                    || ("cobweb".equals(kind) && "sticky_cobweb".equals(k))
                    || ("tnt".equals(kind) && "block_explosive".equals(k))
                    || ("anvil".equals(kind) && "gravity:anvil".equals(k))) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasGraftedConceptRule(@javax.annotation.Nullable ItemStack stack, String keyId) {
        if (keyId == null || keyId.isEmpty() || stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            if (keyId.equals(list.getCompound(i).getString("keyId"))) {
                return true;
            }
        }
        return false;
    }

    @javax.annotation.Nullable
    public static CompoundTag getGraftedBlockUiPaperTag(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(c.getString("graftKind"))
                    && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                return c.getCompound("paperTag");
            }
        }
        return null;
    }

    public static void updateGraftedBlockUiBeNbt(@javax.annotation.Nullable ItemStack hostStack, CompoundTag updatedBeNbt) {
        if (hostStack == null || hostStack.isEmpty() || !hostStack.hasTag() || updatedBeNbt == null) {
            return;
        }
        ListTag list = getGraftedTraitsTag(hostStack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(c.getString("graftKind"))
                    && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                c.getCompound("paperTag").put(JsonTraitPaperItem.TAG_UI_BE_NBT, updatedBeNbt.copy());
                return;
            }
        }
    }

    public static String getGraftedGravityKind(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return "";
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = list.size() - 1; i >= 0; i--) {
            String k = list.getCompound(i).getString("keyId");
            if ("gravity:anvil".equals(k)) {
                return "anvil";
            }
            if ("gravity:sand".equals(k) || "physics_gravity".equals(k)) {
                return "sand";
            }
        }
        return "";
    }

    public static boolean hasGraftedZeroGravityPhysics(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            String k = c.getString("keyId");
            String gk = c.getString("graftKind");
            if ("physics_zero_g".equals(k)) {
                return true;
            }
            if (c.getInt("traitBit") == ISeveredCapability.TRAIT_PHYSICS
                    && (gk.isEmpty() || JsonTraitPaperItem.KIND_CORE.equals(gk))
                    && !k.startsWith("gravity:")
                    && !"physics_gravity".equals(k)
                    && !EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(k)) {
                return true;
            }
        }
        return false;
    }

    public static float getGraftedScaleFactor(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return Float.NaN;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = list.size() - 1; i >= 0; i--) {
            CompoundTag c = list.getCompound(i);
            if (EntityConceptRulesHandler.BIO_SCALE.equals(c.getString("keyId"))) {
                CompoundTag pTag = c.getCompound("paperTag");
                return pTag.contains(JsonTraitPaperItem.TAG_SCALE_FACTOR)
                        ? pTag.getFloat(JsonTraitPaperItem.TAG_SCALE_FACTOR) : 1.55f;
            }
        }
        return Float.NaN;
    }

    public static float getGraftedScaleTargetHeight(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return Float.NaN;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = list.size() - 1; i >= 0; i--) {
            CompoundTag c = list.getCompound(i);
            if (EntityConceptRulesHandler.BIO_SCALE.equals(c.getString("keyId"))) {
                CompoundTag pTag = c.getCompound("paperTag");
                if (pTag.contains(JsonTraitPaperItem.TAG_TARGET_HEIGHT)) {
                    float h = pTag.getFloat(JsonTraitPaperItem.TAG_TARGET_HEIGHT);
                    if (Float.isFinite(h) && h > 0.05f) {
                        return h;
                    }
                }
                return Float.NaN;
            }
        }
        return Float.NaN;
    }

    private static boolean hasGraftedModelDisguise(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.getInt("traitBit") == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onLivingEquipmentChangeDisguise(LivingEquipmentChangeEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (hasGraftedModelDisguise(event.getFrom()) || hasGraftedModelDisguise(event.getTo())) {
            event.getEntity().refreshDimensions();
        }
    }

    public static String getGraftedWeatherMode(@javax.annotation.Nullable LivingEntity entity) {
        if (entity == null || (entity instanceof Player p && p.getInventory() == null)) {
            return "";
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (st.isEmpty() || !st.hasTag()) {
                continue;
            }
            if (hasGraftedConceptRule(st, "weather:thunder")) {
                return "thunder";
            }
            if (hasGraftedConceptRule(st, "weather:rain")) {
                return "rain";
            }
        }
        return "";
    }

    @javax.annotation.Nullable
    public static CompoundTag getGraftedDisguiseInfo(@javax.annotation.Nullable LivingEntity entity) {
        if (entity == null || (entity instanceof Player p && p.getInventory() == null)) {
            return null;
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
                EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            ItemStack st = entity.getItemBySlot(slot);
            if (st.isEmpty() || !st.hasTag()) {
                continue;
            }
            ListTag list = getGraftedTraitsTag(st);
            for (int i = list.size() - 1; i >= 0; i--) {
                CompoundTag c = list.getCompound(i);
                if (c.getInt("traitBit") == ISeveredCapability.TRAIT_MODEL_TEXTURE
                        && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                    CompoundTag pTag = c.getCompound("paperTag");
                    if (!pTag.getString(JsonTraitPaperItem.TAG_ENTITY_TYPE).isEmpty()) {
                        return pTag;
                    }
                }
            }
        }
        return null;
    }

    public static java.util.List<String> getGraftedLootTables(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return java.util.List.of();
        }
        ListTag list = getGraftedTraitsTag(stack);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.getInt("traitBit") == ISeveredCapability.TRAIT_LOOT_TABLE && c.contains("paperTag", Tag.TAG_COMPOUND)) {
                String lt = c.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_LOOT_TABLE);
                if (!lt.isEmpty()) {
                    out.add(lt);
                }
            }
        }
        return out;
    }

    @javax.annotation.Nullable
    public static CompoundTag getGraftedWorldRuleEntry(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = list.size() - 1; i >= 0; i--) {
            CompoundTag c = list.getCompound(i);
            String k = c.getString("keyId");
            if (WorldConceptHandler.isWorldRulePaperKey(k)) {
                return c.contains("paperTag", Tag.TAG_COMPOUND) ? c.getCompound("paperTag") : c;
            }
        }
        return null;
    }

    public static boolean hasGraftedImmunityFlag(@javax.annotation.Nullable ItemStack stack, String flag) {
        if (flag == null || flag.isEmpty() || stack == null || stack.isEmpty() || !stack.hasTag()) {
            return false;
        }
        String norm = flag.toLowerCase(Locale.ROOT);
        ListTag list = getGraftedTraitsTag(stack);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.getInt("traitBit") == ISeveredCapability.TRAIT_IMMUNITIES) {
                String flags = c.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_IMMUNITY_FLAGS);
                if (!flags.isEmpty() && !"none".equals(flags)
                        && (hasExactFlagToken(flags, "all") || hasExactFlagToken(flags, norm))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static int getGraftedBlockLightLevel(@javax.annotation.Nullable LivingEntity entity) {
        if (entity == null || (entity instanceof Player p && p.getInventory() == null)) {
            return 0;
        }
        int best = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (st.isEmpty() || !st.hasTag()) {
                continue;
            }
            ListTag list = getGraftedTraitsTag(st);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag c = list.getCompound(i);
                String k = c.getString("keyId");
                if (c.getInt("traitBit") == ISeveredCapability.TRAIT_BLOCK_LIGHT
                        || k.startsWith("block_light:") || "block_light".equals(k)) {
                    CompoundTag pTag = c.getCompound("paperTag");
                    int lvl = 0;
                    if (pTag.contains(JsonTraitPaperItem.TAG_BLOCK_LIGHT)) {
                        lvl = Mth.clamp(pTag.getInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT), 1, 15);
                    } else if (k.startsWith("block_light:")) {
                        try {
                            lvl = Mth.clamp(Integer.parseInt(k.substring("block_light:".length())), 1, 15);
                        } catch (NumberFormatException ignored) {
                            lvl = 15;
                        }
                    } else if (c.getInt("traitBit") == ISeveredCapability.TRAIT_BLOCK_LIGHT) {
                        lvl = 15;
                    }
                    if (lvl > best) {
                        best = lvl;
                    }
                }
            }
        }
        return best;
    }

    public static String getGraftedBlockSourceId(@javax.annotation.Nullable LivingEntity entity, String specialKind) {
        if (entity == null || (entity instanceof Player p && p.getInventory() == null)) {
            return "";
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (st.isEmpty() || !st.hasTag()) {
                continue;
            }
            ListTag list = getGraftedTraitsTag(st);
            for (int i = list.size() - 1; i >= 0; i--) {
                CompoundTag c = list.getCompound(i);
                String sp = c.getString("specialKind");
                String k = c.getString("keyId");
                boolean match = (specialKind == null || specialKind.isEmpty())
                        || specialKind.equals(sp)
                        || specialKind.equals(k)
                        || ("block_special:" + specialKind).equals(k);
                if (!match) {
                    continue;
                }
                String srcId = c.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
                if (!srcId.isEmpty()) {
                    return srcId;
                }
            }
        }
        return "";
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
            rebuildGraftedFoodTag(root, list);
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
        } else if ("item_prop:fragile".equals(keyId)) {
            boolean stillHasFragile = false;
            for (int i = 0; i < list.size(); i++) {
                if ("item_prop:fragile".equals(list.getCompound(i).getString("keyId"))) {
                    stillHasFragile = true;
                    break;
                }
            }
            if (!stillHasFragile) {
                root.remove(TAG_GRAFTED_FRAGILE);
                if (root.getBoolean(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE)
                        && !root.getBoolean(ItemMechanicInspector.TAG_SEVERED_DURABILITY)) {
                    root.putBoolean("Unbreakable", true);
                }
                if (!root.getBoolean(TAG_GRAFTED_UNBREAKABLE)
                        && !root.getBoolean(ItemMechanicInspector.TAG_SEVERED_DURABILITY)) {
                    root.remove(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE);
                    root.remove(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE_SAVED);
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
        } else if (JsonTraitPaperItem.KIND_MOD_NBT.equals(removed.getString("graftKind"))) {
            removeGraftedModNbtPath(root, keyId, list);
        }

        if (removed.contains("paperTag", Tag.TAG_COMPOUND)) {
            ItemStack paper = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
            paper.setTag(removed.getCompound("paperTag").copy());
            return paper;
        }
        return JsonTraitPaperItem.createTraitPaper(removed.getInt("traitBit"), sourceName, null);
    }

    private static void rebuildGraftedFoodTag(CompoundTag root, ListTag list) {
        root.remove(TAG_GRAFTED_FOOD);
        CompoundTag merged = null;
        ListTag mergedEffects = new ListTag();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag rem = list.getCompound(i);
            if ("food".equals(rem.getString("keyId")) && rem.contains("paperTag", Tag.TAG_COMPOUND)) {
                CompoundTag pt = rem.getCompound("paperTag");
                int newNut = Math.max(1, pt.getInt(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION));
                float newSat = Math.max(0.2f, pt.getFloat(JsonTraitPaperItem.TAG_ITEM_FOOD_SAT));
                if (merged == null) {
                    merged = new CompoundTag();
                    merged.putInt("nutrition", Math.min(20, newNut));
                    merged.putFloat("saturation", Math.min(2.0f, newSat));
                } else {
                    int oldNut = merged.getInt("nutrition");
                    float oldSat = merged.getFloat("saturation");
                    merged.putInt("nutrition", Math.min(20, Math.max(oldNut, newNut) + Math.min(oldNut, newNut) / 2));
                    merged.putFloat("saturation", Math.min(2.0f, Math.max(oldSat, newSat)));
                }
                if (pt.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_LIST)) {
                    ListTag addEffs = pt.getList(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND);
                    for (int j = 0; j < addEffs.size(); j++) {
                        mergedEffects.add(addEffs.getCompound(j).copy());
                    }
                }
            }
        }
        if (merged != null) {
            merged.put("effects", mergedEffects);
            root.put(TAG_GRAFTED_FOOD, merged);
        }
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

    private static boolean isForbiddenItemGraftNbtKey(@Nullable String key) {
        return key == null || key.isEmpty()
                || "Enchantments".equals(key)
                || "StoredEnchantments".equals(key)
                || "AttributeModifiers".equals(key)
                || key.startsWith("abovethememe:")
                || key.startsWith("abovethememe_");
    }

    private static Tag sanitizeItemGraftNbtTag(Tag rawVal) {
        if (rawVal instanceof CompoundTag ct) {
            CompoundTag filtered = new CompoundTag();
            for (String k : ct.getAllKeys()) {
                if (isForbiddenItemGraftNbtKey(k)) {
                    continue;
                }
                Tag child = ct.get(k);
                if (child != null) {
                    filtered.put(k, sanitizeItemGraftNbtTag(child));
                }
            }
            return filtered;
        }
        return rawVal.copy();
    }

    private static final java.util.Set<String> WARNED_PROXY_ERRORS =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    private static void warnProxyErrorOnce(String site, @Nullable ItemStack proxy, Throwable t) {
        String itemId = (proxy != null && !proxy.isEmpty())
                ? String.valueOf(ForgeRegistries.ITEMS.getKey(proxy.getItem()))
                : "<empty>";
        String key = site + "|" + itemId + "|" + t.getClass().getName();
        if (WARNED_PROXY_ERRORS.add(key)) {
            AboveTheMemeMod.LOGGER.warn("[ConceptItemGrafting] Proxy error in {} for item {}: {}",
                    site, itemId, t.toString(), t);
        }
    }

    private static boolean hasExactFlagToken(@Nullable String flags, @Nullable String token) {
        if (flags == null || flags.isEmpty() || token == null || token.isEmpty()) {
            return false;
        }
        return java.util.Arrays.asList(flags.toLowerCase(Locale.ROOT).split("[,;|\\s]+")).contains(token);
    }

    public static boolean hasLegacyBuffSpecial(ItemStack stack) {
        return false;
    }

    private static void removeGraftedModNbtPath(CompoundTag root, String rawKey, ListTag remainingTraits) {
        if (root == null || rawKey == null || rawKey.isEmpty()) {
            return;
        }
        for (int i = 0; i < remainingTraits.size(); i++) {
            CompoundTag rem = remainingTraits.getCompound(i);
            if (JsonTraitPaperItem.KIND_MOD_NBT.equals(rem.getString("graftKind"))
                    && rawKey.equals(rem.getString("keyId"))) {
                return;
            }
        }
        String targetKey = rawKey;
        int hashIdx = targetKey.lastIndexOf('#');
        if (hashIdx >= 0 && hashIdx + 1 < targetKey.length()) {
            targetKey = targetKey.substring(hashIdx + 1);
        }
        if (isForbiddenItemGraftNbtKey(targetKey)) {
            return;
        }
        if (!targetKey.contains(".")) {
            root.remove(targetKey);
            return;
        }
        String[] parts = targetKey.split("\\.");
        if (parts.length == 0) {
            return;
        }
        for (String seg : parts) {
            if (isForbiddenItemGraftNbtKey(seg)) {
                return;
            }
        }
        java.util.List<CompoundTag> parents = new java.util.ArrayList<>(parts.length - 1);
        CompoundTag cursor = root;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!cursor.contains(parts[i], Tag.TAG_COMPOUND)) {
                return;
            }
            parents.add(cursor);
            cursor = cursor.getCompound(parts[i]);
        }
        cursor.remove(parts[parts.length - 1]);
        for (int i = parts.length - 2; i >= 0; i--) {
            if (cursor.isEmpty()) {
                parents.get(i).remove(parts[i]);
                cursor = parents.get(i);
            } else {
                break;
            }
        }
    }

    private static final String TAG_ACTIVE_PROXY_IDX = "abovethememe:active_proxy_idx";
    private static final String TAG_PROXY_CYCLE_IDX = "abovethememe:proxy_cycle_idx";

    private record ProxyEntry(int traitIndex, int cyclePos, CompoundTag entryTag, ItemStack proxy,
                              @javax.annotation.Nullable CompoundTag beforeTag,
                              @javax.annotation.Nullable CompoundTag beforeCaps) {}

    static boolean isTagWithinCapsLimit(CompoundTag tag) {
        if (tag == null) {
            return false;
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(256);
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                NbtIo.write(tag, dos);
            }
            return baos.size() <= 16 * 1024;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @javax.annotation.Nullable
    static CompoundTag extractProxyCaps(ItemStack proxy) {
        if (proxy == null || proxy.isEmpty()) {
            return null;
        }
        try {
            CompoundTag serialized = proxy.serializeNBT();
            if (serialized.contains("ForgeCaps", Tag.TAG_COMPOUND)) {
                CompoundTag caps = serialized.getCompound("ForgeCaps");
                if (!caps.isEmpty()) {
                    return caps.copy();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean hasActiveProxyUse(@javax.annotation.Nullable ItemStack host) {
        return host != null && !host.isEmpty() && host.hasTag()
                && host.getTag().contains(TAG_ACTIVE_PROXY_IDX, Tag.TAG_INT);
    }

    private static final java.util.Map<LivingEntity, Item> ACTIVE_GRAFTED_FOOD_USE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static void markActiveGraftedFoodUse(@javax.annotation.Nullable LivingEntity entity,
                                                @javax.annotation.Nullable ItemStack stack) {
        if (entity != null && stack != null && !stack.isEmpty() && hasGraftedFood(stack)) {
            ACTIVE_GRAFTED_FOOD_USE.put(entity, stack.getItem());
        }
    }

    public static void clearActiveGraftedFoodUse(@javax.annotation.Nullable LivingEntity entity) {
        if (entity != null) {
            ACTIVE_GRAFTED_FOOD_USE.remove(entity);
        }
    }

    public static boolean shouldGraftedFoodTakePriority(@javax.annotation.Nullable ItemStack stack,
                                                        @javax.annotation.Nullable LivingEntity entity) {
        if (entity != null) {
            Item activeItem = ACTIVE_GRAFTED_FOOD_USE.get(entity);
            if (activeItem != null) {
                if (stack != null && !stack.isEmpty()
                        && hasGraftedFood(stack)
                        && activeItem == stack.getItem()
                        && entity.isUsingItem()
                        && entity.getUseItem().getItem() == activeItem) {
                    return true;
                }
                ACTIVE_GRAFTED_FOOD_USE.remove(entity);
            }
        }
        if (!hasGraftedFood(stack)) {
            return false;
        }
        if (!hasGraftedItemPower(stack)) {
            return true;
        }
        return entity != null && entity.isShiftKeyDown();
    }

    private static java.util.List<ProxyEntry> collectGraftedProxyEntries(ItemStack host) {
        return collectGraftedProxyEntries(host, true);
    }

    private static java.util.List<ProxyEntry> collectGraftedProxyEntries(ItemStack host, boolean trackCaps) {
        java.util.List<ProxyEntry> raw = new java.util.ArrayList<>();
        if (host == null || host.isEmpty() || !host.hasTag()) {
            return raw;
        }
        ListTag list = getGraftedTraitsTag(host);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            ItemStack proxy = buildProxyFromTraitEntry(c);
            if (!proxy.isEmpty()) {
                CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
                CompoundTag beforeCaps = trackCaps ? extractProxyCaps(proxy) : null;
                raw.add(new ProxyEntry(i, raw.size(), c, proxy, beforeTag, beforeCaps));
            }
        }
        if (raw.size() <= 1) {
            return raw;
        }
        int start = Math.floorMod(host.getTag().getInt(TAG_PROXY_CYCLE_IDX), raw.size());
        if (start == 0) {
            return raw;
        }
        java.util.List<ProxyEntry> rotated = new java.util.ArrayList<>(raw.size());
        for (int k = 0; k < raw.size(); k++) {
            rotated.add(raw.get((start + k) % raw.size()));
        }
        return rotated;
    }

    private static void advanceProxyCycle(ItemStack host, int usedPos, int totalCount) {
        if (host != null && !host.isEmpty() && totalCount > 1) {
            host.getOrCreateTag().putInt(TAG_PROXY_CYCLE_IDX, (usedPos + 1) % totalCount);
        }
    }

    @javax.annotation.Nullable
    private static ProxyEntry selectActiveUseProxy(ItemStack host) {
        return selectActiveUseProxy(host, false);
    }

    @javax.annotation.Nullable
    private static ProxyEntry selectActiveUseProxy(ItemStack host, boolean trackCaps) {
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host, trackCaps);
        if (entries.isEmpty()) {
            return null;
        }
        if (host.hasTag() && host.getTag().contains(TAG_ACTIVE_PROXY_IDX, Tag.TAG_INT)) {
            int activeIdx = host.getTag().getInt(TAG_ACTIVE_PROXY_IDX);
            for (ProxyEntry pe : entries) {
                if (pe.traitIndex == activeIdx) {
                    return pe;
                }
            }
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            for (ProxyEntry pe : entries) {
                try {
                    if (pe.proxy.getUseDuration() > 0) {
                        return pe;
                    }
                } catch (Throwable t) {
                    warnProxyErrorOnce("selectActiveUseProxy", pe.proxy, t);
                }
            }
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
        return entries.get(0);
    }

    private static ItemStack buildProxyFromTraitEntry(CompoundTag c) {
        Item proxyItem = resolveActiveItemPowerItem(c);
        if (proxyItem == null) {
            return ItemStack.EMPTY;
        }
        CompoundTag pTag = c.getCompound("paperTag");
        CompoundTag clean = new CompoundTag();
        if (pTag.contains(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, Tag.TAG_COMPOUND)) {
            CompoundTag srcNbt = pTag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
            for (String k : srcNbt.getAllKeys()) {
                if (!k.startsWith("abovethememe:") && !"AttributeModifiers".equals(k)) {
                    var v = srcNbt.get(k);
                    if (v != null) {
                        clean.put(k, v.copy());
                    }
                }
            }
        }
        if (pTag.contains("source_item_caps", Tag.TAG_COMPOUND)) {
            CompoundTag srcCaps = pTag.getCompound("source_item_caps");
            if (!srcCaps.isEmpty()) {
                ResourceLocation rl = ForgeRegistries.ITEMS.getKey(proxyItem);
                CompoundTag full = new CompoundTag();
                full.putString("id", rl != null ? rl.toString() : "minecraft:air");
                full.putByte("Count", (byte) 1);
                if (!clean.isEmpty()) {
                    full.put("tag", clean);
                }
                full.put("ForgeCaps", srcCaps.copy());
                return ItemStack.of(full);
            }
            pTag.remove("source_item_caps");
        }
        ItemStack proxy = new ItemStack(proxyItem);
        if (!clean.isEmpty()) {
            proxy.setTag(clean);
        }
        return proxy;
    }

    private static void persistEntryProxyNbtBack(CompoundTag entryTag, ItemStack proxy,
                                                 @javax.annotation.Nullable CompoundTag beforeTag,
                                                 @javax.annotation.Nullable CompoundTag beforeCaps) {
        CompoundTag pTag = entryTag.getCompound("paperTag");
        CompoundTag afterTag = proxy.getTag();
        if (!java.util.Objects.equals(beforeTag, afterTag)) {
            if (afterTag == null || afterTag.isEmpty()) {
                pTag.remove(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
            } else {
                pTag.put(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, afterTag.copy());
            }
        }
        CompoundTag afterCaps = extractProxyCaps(proxy);
        if (!java.util.Objects.equals(beforeCaps, afterCaps)) {
            if (afterCaps == null || afterCaps.isEmpty()) {
                pTag.remove("source_item_caps");
            } else if (isTagWithinCapsLimit(afterCaps)) {
                pTag.put("source_item_caps", afterCaps.copy());
            }
        }
    }

    private static void removeFirstWorldRuleTrait(ItemStack host, String worldKey) {
        if (host == null || host.isEmpty() || !host.hasTag()) {
            return;
        }
        CompoundTag root = host.getTag();
        ListTag list = root.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag pTag = list.getCompound(i).getCompound("paperTag");
            if (worldKey.equals(pTag.getString(JsonTraitPaperItem.TAG_KEY_ID))) {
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

    public static ItemStack createGraftedProxyStack(ItemStack hostStack) {
        if (hostStack == null || hostStack.isEmpty() || !hostStack.hasTag()) {
            return ItemStack.EMPTY;
        }
        ListTag list = getGraftedTraitsTag(hostStack);
        for (int i = 0; i < list.size(); i++) {
            ItemStack built = buildProxyFromTraitEntry(list.getCompound(i));
            if (!built.isEmpty()) {
                return built;
            }
        }
        return ItemStack.EMPTY;
    }

    public static UseAnim getGraftedProxyUseAnim(ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get()) {
            return UseAnim.NONE;
        }
        ProxyEntry pe = selectActiveUseProxy(host);
        if (pe == null) {
            return UseAnim.NONE;
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            return pe.proxy.getUseAnimation();
        } catch (Throwable t) {
            warnProxyErrorOnce("getGraftedProxyUseAnim", pe.proxy, t);
            return UseAnim.NONE;
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
    }

    public static int getGraftedProxyUseDuration(ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get()) {
            return 0;
        }
        ProxyEntry pe = selectActiveUseProxy(host);
        if (pe == null) {
            return 0;
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            return Math.max(0, pe.proxy.getUseDuration());
        } catch (Throwable t) {
            warnProxyErrorOnce("getGraftedProxyUseDuration", pe.proxy, t);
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
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return InteractionResultHolder.pass(host);
        }
        boolean swapped = player.getItemInHand(hand) == host;
        for (ProxyEntry pe : entries) {
            Item origProxyItem = pe.proxy.getItem();
            if (player.getCooldowns().isOnCooldown(origProxyItem)) {
                continue;
            }
            InteractionResult result = InteractionResult.PASS;
            boolean startedUsing = false;
            boolean consumedProxy = false;
            ItemStack nbtSource = pe.proxy;
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    player.setItemInHand(hand, pe.proxy);
                }
                InteractionResultHolder<ItemStack> res = pe.proxy.use(level, player, hand);
                if (res != null) {
                    result = res.getResult();
                    ItemStack resStack = res.getObject();
                    if (resStack != null && !resStack.isEmpty() && resStack != pe.proxy && resStack.getItem() == origProxyItem) {
                        nbtSource = resStack;
                    }
                    if (!level.isClientSide && !player.getAbilities().instabuild && result.consumesAction()
                            && (resStack.isEmpty() || resStack.getItem() != origProxyItem || resStack.getCount() < 1)) {
                        consumedProxy = true;
                    }
                }
                startedUsing = player.isUsingItem();
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedUse", pe.proxy, t);
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, nbtSource, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    player.setItemInHand(hand, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
            if (startedUsing) {
                clearActiveGraftedFoodUse(player);
                host.getOrCreateTag().putInt(TAG_ACTIVE_PROXY_IDX, pe.traitIndex);
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                player.stopUsingItem();
                player.startUsingItem(hand);
                return new InteractionResultHolder<>(result, host);
            }
            if (result.consumesAction()) {
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                if (!level.isClientSide && !player.getCooldowns().isOnCooldown(origProxyItem)) {
                    player.getCooldowns().addCooldown(origProxyItem, consumedProxy ? 15 : 12);
                }
                return new InteractionResultHolder<>(result, host);
            }
        }
        return InteractionResultHolder.pass(host);
    }

    public static ItemStack executeGraftedFinishUsing(Level level, LivingEntity entity, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return host;
        }
        ProxyEntry pe = selectActiveUseProxy(host, true);
        if (host.hasTag()) {
            host.getTag().remove(TAG_ACTIVE_PROXY_IDX);
        }
        if (pe == null) {
            return host;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        Item origProxyItem = pe.proxy.getItem();
        boolean consumedProxy = false;
        ItemStack nbtSource = pe.proxy;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, pe.proxy);
            }
            ItemStack finished = pe.proxy.finishUsingItem(level, entity);
            if (finished != null && !finished.isEmpty() && finished != pe.proxy && finished.getItem() == origProxyItem) {
                nbtSource = finished;
            }
            if (!level.isClientSide && !(entity instanceof Player p && p.getAbilities().instabuild)) {
                if (finished == null || finished.isEmpty() || finished.getItem() != origProxyItem
                        || finished.getCount() < 1 || pe.proxy.isEmpty() || pe.proxy.getItem() != origProxyItem
                        || pe.proxy.getCount() < 1) {
                    consumedProxy = true;
                }
            }
            if (!level.isClientSide && entity instanceof Player p && !p.getCooldowns().isOnCooldown(origProxyItem)) {
                p.getCooldowns().addCooldown(origProxyItem, consumedProxy ? 15 : 12);
            }
        } catch (Throwable t) {
            warnProxyErrorOnce("executeGraftedFinishUsing", pe.proxy, t);
        } finally {
            persistEntryProxyNbtBack(pe.entryTag, nbtSource, pe.beforeTag, pe.beforeCaps);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            IN_ITEM_POWER_PROXY.set(false);
        }
        return host;
    }

    private static boolean matchesGraftedAttrSlot(@javax.annotation.Nullable String slot, EquipmentSlot eventSlot) {
        if (slot == null || slot.isEmpty()) {
            return true;
        }
        if ("any_hand".equals(slot)) {
            return eventSlot == EquipmentSlot.MAINHAND || eventSlot == EquipmentSlot.OFFHAND;
        }
        return slot.equals(eventSlot.getName());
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
            if (!matchesGraftedAttrSlot(s, slot)) {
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
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return InteractionResult.PASS;
        }
        Player player = ctx.getPlayer();
        InteractionHand hand = ctx.getHand();
        boolean swapped = player.getItemInHand(hand) == host;
        for (ProxyEntry pe : entries) {
            Item origProxyItem = pe.proxy.getItem();
            if (player.getCooldowns().isOnCooldown(origProxyItem)) {
                continue;
            }
            boolean consumedProxy = false;
            InteractionResult res = InteractionResult.PASS;
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    player.setItemInHand(hand, pe.proxy);
                }
                BlockHitResult bhr = new BlockHitResult(ctx.getClickLocation(), ctx.getClickedFace(), ctx.getClickedPos(), ctx.isInside());
                res = pe.proxy.useOn(new UseOnContext(player, hand, bhr));
                ItemStack heldAfter = player.getItemInHand(hand);
                if (!ctx.getLevel().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                        && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)) {
                    consumedProxy = true;
                }
                if (!ctx.getLevel().isClientSide && res.consumesAction()
                        && !player.getCooldowns().isOnCooldown(origProxyItem)) {
                    player.getCooldowns().addCooldown(origProxyItem, consumedProxy ? 15 : 12);
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedUseOn", pe.proxy, t);
                res = InteractionResult.PASS;
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    player.setItemInHand(hand, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
            if (res.consumesAction()) {
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                return res;
            }
        }
        return InteractionResult.PASS;
    }

    public static InteractionResult executeGraftedUseFirst(UseOnContext ctx, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || ctx == null || ctx.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return InteractionResult.PASS;
        }
        Player player = ctx.getPlayer();
        InteractionHand hand = ctx.getHand();
        boolean swapped = player.getItemInHand(hand) == host;
        for (ProxyEntry pe : entries) {
            Item origProxyItem = pe.proxy.getItem();
            if (player.getCooldowns().isOnCooldown(origProxyItem)) {
                continue;
            }
            boolean consumedProxy = false;
            InteractionResult res = InteractionResult.PASS;
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    player.setItemInHand(hand, pe.proxy);
                }
                BlockHitResult bhr = new BlockHitResult(ctx.getClickLocation(), ctx.getClickedFace(), ctx.getClickedPos(), ctx.isInside());
                res = pe.proxy.onItemUseFirst(new UseOnContext(player, hand, bhr));
                ItemStack heldAfter = player.getItemInHand(hand);
                if (!ctx.getLevel().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                        && (pe.proxy.isEmpty() || pe.proxy.getItem() != origProxyItem || pe.proxy.getCount() < 1
                        || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                    consumedProxy = true;
                }
                if (!ctx.getLevel().isClientSide && consumedProxy
                        && !player.getCooldowns().isOnCooldown(origProxyItem)) {
                    player.getCooldowns().addCooldown(origProxyItem, 15);
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedUseFirst", pe.proxy, t);
                res = InteractionResult.PASS;
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    player.setItemInHand(hand, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
            if (res.consumesAction()) {
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                return res;
            }
        }
        return InteractionResult.PASS;
    }

    public static InteractionResult executeGraftedInteractLiving(Player player, LivingEntity target,
                                                                 InteractionHand hand, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || player == null || target == null) {
            return InteractionResult.PASS;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return InteractionResult.PASS;
        }
        boolean swapped = player.getItemInHand(hand) == host;
        for (ProxyEntry pe : entries) {
            Item origProxyItem = pe.proxy.getItem();
            if (player.getCooldowns().isOnCooldown(origProxyItem)) {
                continue;
            }
            boolean consumedProxy = false;
            InteractionResult res = InteractionResult.PASS;
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    player.setItemInHand(hand, pe.proxy);
                }
                res = pe.proxy.interactLivingEntity(player, target, hand);
                ItemStack heldAfter = player.getItemInHand(hand);
                if (!player.level().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                        && (pe.proxy.isEmpty() || pe.proxy.getItem() != origProxyItem || pe.proxy.getCount() < 1
                        || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                    consumedProxy = true;
                }
                if (!player.level().isClientSide && consumedProxy
                        && !player.getCooldowns().isOnCooldown(origProxyItem)) {
                    player.getCooldowns().addCooldown(origProxyItem, 15);
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedInteractLiving", pe.proxy, t);
                res = InteractionResult.PASS;
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    player.setItemInHand(hand, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
            if (res.consumesAction()) {
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                return res;
            }
        }
        return InteractionResult.PASS;
    }

    public static void executeGraftedReleaseUsing(Level level, LivingEntity entity, ItemStack host, int timeLeft) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return;
        }
        ProxyEntry pe = selectActiveUseProxy(host);
        if (host != null && host.hasTag()) {
            host.getTag().remove(TAG_ACTIVE_PROXY_IDX);
        }
        if (pe == null) {
            return;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        Item origProxyItem = pe.proxy.getItem();
        boolean consumedProxy = false;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, pe.proxy);
            }
            pe.proxy.releaseUsing(level, entity, timeLeft);
            ItemStack heldAfter = entity.getItemInHand(hand);
            if (!level.isClientSide && !(entity instanceof Player p && p.getAbilities().instabuild)
                    && (pe.proxy.isEmpty() || pe.proxy.getItem() != origProxyItem || pe.proxy.getCount() < 1
                    || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                consumedProxy = true;
            }
            if (!level.isClientSide && consumedProxy && entity instanceof Player p
                    && !p.getCooldowns().isOnCooldown(origProxyItem)) {
                p.getCooldowns().addCooldown(origProxyItem, 15);
            }
        } catch (Throwable t) {
            warnProxyErrorOnce("executeGraftedReleaseUsing", pe.proxy, t);
        } finally {
            persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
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
        ProxyEntry pe = selectActiveUseProxy(host);
        if (pe == null) {
            return;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (swapped) {
                entity.setItemInHand(hand, pe.proxy);
            }
            pe.proxy.onUseTick(level, entity, remainingTicks);
        } catch (Throwable t) {
            warnProxyErrorOnce("executeGraftedUseTick", pe.proxy, t);
        } finally {
            persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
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
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return false;
        }
        boolean swapped = player.getMainHandItem() == host;
        boolean canceled = false;
        for (ProxyEntry pe : entries) {
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, pe.proxy);
                }
                if (pe.proxy.getItem().onLeftClickEntity(pe.proxy, player, target)) {
                    canceled = true;
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedLeftClickEntity", pe.proxy, t);
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
        }
        return canceled;
    }

    public static void executeGraftedHurtEnemy(LivingEntity target, Player attacker, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || attacker == null || target == null) {
            return;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return;
        }
        boolean swapped = attacker.getMainHandItem() == host;
        for (ProxyEntry pe : entries) {
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    attacker.setItemInHand(InteractionHand.MAIN_HAND, pe.proxy);
                }
                pe.proxy.hurtEnemy(target, attacker);
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedHurtEnemy", pe.proxy, t);
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    attacker.setItemInHand(InteractionHand.MAIN_HAND, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
        }
    }

    public static boolean executeGraftedEntitySwing(LivingEntity entity, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || entity == null) {
            return false;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return false;
        }
        InteractionHand hand = entity.getMainHandItem() == host ? InteractionHand.MAIN_HAND
                : (entity.getOffhandItem() == host ? InteractionHand.OFF_HAND : null);
        boolean swapped = hand != null;
        boolean swung = false;
        for (ProxyEntry pe : entries) {
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    entity.setItemInHand(hand, pe.proxy);
                }
                if (pe.proxy.onEntitySwing(entity)) {
                    swung = true;
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedEntitySwing", pe.proxy, t);
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    entity.setItemInHand(hand, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
        }
        return swung;
    }

    public static boolean executeGraftedCanPerformAction(ItemStack host, ToolAction toolAction) {
        if (IN_ITEM_POWER_PROXY.get() || toolAction == null) {
            return false;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host, false);
        if (entries.isEmpty()) {
            return false;
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            for (ProxyEntry pe : entries) {
                try {
                    if (pe.proxy.canPerformAction(toolAction)) {
                        return true;
                    }
                } catch (Throwable t) {
                    warnProxyErrorOnce("executeGraftedCanPerformAction", pe.proxy, t);
                }
            }
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
        return false;
    }

    public static float executeGraftedGetDestroySpeed(ItemStack host, BlockState state) {
        if (IN_ITEM_POWER_PROXY.get() || state == null) {
            return 1.0f;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host, false);
        if (entries.isEmpty()) {
            return 1.0f;
        }
        float best = 1.0f;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            for (ProxyEntry pe : entries) {
                try {
                    best = Math.max(best, pe.proxy.getDestroySpeed(state));
                } catch (Throwable t) {
                    warnProxyErrorOnce("executeGraftedGetDestroySpeed", pe.proxy, t);
                }
            }
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
        return best;
    }

    public static boolean executeGraftedIsCorrectToolForDrops(ItemStack host, BlockState state) {
        if (IN_ITEM_POWER_PROXY.get() || state == null) {
            return false;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host, false);
        if (entries.isEmpty()) {
            return false;
        }
        IN_ITEM_POWER_PROXY.set(true);
        try {
            for (ProxyEntry pe : entries) {
                try {
                    if (pe.proxy.isCorrectToolForDrops(state)) {
                        return true;
                    }
                } catch (Throwable t) {
                    warnProxyErrorOnce("executeGraftedIsCorrectToolForDrops", pe.proxy, t);
                }
            }
        } finally {
            IN_ITEM_POWER_PROXY.set(false);
        }
        return false;
    }

    public static void executeGraftedMineBlock(Level level, BlockState state, BlockPos pos, Player player, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || level == null || state == null || pos == null || player == null) {
            return;
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return;
        }
        boolean swapped = player.getMainHandItem() == host;
        for (ProxyEntry pe : entries) {
            IN_ITEM_POWER_PROXY.set(true);
            try {
                if (swapped) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, pe.proxy);
                }
                pe.proxy.mineBlock(level, state, pos, player);
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedMineBlock", pe.proxy, t);
            } finally {
                persistEntryProxyNbtBack(pe.entryTag, pe.proxy, pe.beforeTag, pe.beforeCaps);
                if (swapped) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
        }
    }

    public static void executeGraftedInventoryTick(Level level, Entity entity, ItemStack host, int slotId, boolean isSelected) {
        if (level == null || level.isClientSide || IN_ITEM_POWER_PROXY.get() || entity == null
                || host == null || host.isEmpty() || !host.hasTag()) {
            return;
        }
        boolean wornInArmor = entity instanceof Player pl && (pl.getItemBySlot(EquipmentSlot.HEAD) == host
                || pl.getItemBySlot(EquipmentSlot.CHEST) == host
                || pl.getItemBySlot(EquipmentSlot.LEGS) == host
                || pl.getItemBySlot(EquipmentSlot.FEET) == host);
        ListTag list = getGraftedTraitsTag(host);
        Player invOwner = entity instanceof Player p && slotId >= 0 && slotId < p.getInventory().getContainerSize() ? p : null;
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
            if ("witherstormmod".equals(rl.getNamespace())
                    && ("formidibomb".equals(rl.getPath()) || "amulet".equals(rl.getPath()) || "phasometer".equals(rl.getPath()))) {
                continue;
            }
            Item it = ForgeRegistries.ITEMS.getValue(rl);
            if (it == null || it == Items.AIR) {
                continue;
            }
            boolean runInv = ItemMechanicInspector.overridesInventoryTick(it);
            if (!runInv) {
                continue;
            }
            ItemStack proxy = buildProxyFromTraitEntry(c);
            if (proxy.isEmpty()) {
                continue;
            }
            CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
            CompoundTag beforeCaps = extractProxyCaps(proxy);
            boolean hostWasInSlot = invOwner != null && invOwner.getInventory().getItem(slotId) == host;
            IN_ITEM_POWER_PROXY.set(true);
            try {
                proxy.inventoryTick(level, entity, slotId, isSelected);
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedInventoryTick", proxy, t);
            } finally {
                persistEntryProxyNbtBack(c, proxy, beforeTag, beforeCaps);
                if (hostWasInSlot && invOwner.getInventory().getItem(slotId) != host) {
                    invOwner.getInventory().setItem(slotId, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
        }
    }

    private static void executeGraftedArmorTick(Level level, Player player, ItemStack host, int armorIndex) {
        if (level == null || level.isClientSide || IN_ITEM_POWER_PROXY.get() || player == null
                || host == null || host.isEmpty() || !host.hasTag()) {
            return;
        }
        ListTag list = getGraftedTraitsTag(host);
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
            if ("witherstormmod".equals(rl.getNamespace())
                    && ("formidibomb".equals(rl.getPath()) || "amulet".equals(rl.getPath()) || "phasometer".equals(rl.getPath()))) {
                continue;
            }
            Item it = ForgeRegistries.ITEMS.getValue(rl);
            if (it == null || it == Items.AIR || !ItemMechanicInspector.overridesArmorTick(it)) {
                continue;
            }
            ItemStack proxy = buildProxyFromTraitEntry(c);
            if (proxy.isEmpty()) {
                continue;
            }
            CompoundTag beforeTag = proxy.hasTag() ? proxy.getTag().copy() : null;
            CompoundTag beforeCaps = extractProxyCaps(proxy);
            boolean hostWasInArmorSlot = armorIndex >= 0 && armorIndex < player.getInventory().armor.size()
                    && player.getInventory().armor.get(armorIndex) == host;
            IN_ITEM_POWER_PROXY.set(true);
            try {
                proxy.onArmorTick(level, player);
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedArmorTick", proxy, t);
            } finally {
                persistEntryProxyNbtBack(c, proxy, beforeTag, beforeCaps);
                if (hostWasInArmorSlot && player.getInventory().armor.get(armorIndex) != host) {
                    player.getInventory().armor.set(armorIndex, host);
                }
                IN_ITEM_POWER_PROXY.set(false);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTickGraftedArmor(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player == null || event.player.level().isClientSide) {
            return;
        }
        Player player = event.player;
        for (int i = 0; i < player.getInventory().armor.size(); i++) {
            ItemStack armorStack = player.getInventory().armor.get(i);
            if (!armorStack.isEmpty() && hasGraftedItemPower(armorStack)) {
                executeGraftedArmorTick(player.level(), player, armorStack, i);
            }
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
                String[] parts = entry.split("\\|");
                if (parts.length < 2 || !parts[0].equals(eventSlot)) {
                    continue;
                }
                ResourceLocation rl = ResourceLocation.tryParse(parts[1]);
                Attribute attr = rl != null ? ForgeRegistries.ATTRIBUTES.getValue(rl) : null;
                if (attr == null) {
                    continue;
                }
                if (parts.length >= 3) {
                    int opVal;
                    try {
                        opVal = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    var existing = new ArrayList<>(event.getModifiers().get(attr));
                    for (AttributeModifier mod : existing) {
                        if (mod.getOperation().toValue() == opVal) {
                            event.removeModifier(attr, mod);
                        }
                    }
                } else {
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
            if (!matchesGraftedAttrSlot(slot, event.getSlotType())) {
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

        // Play grafted sound without clobbering other right-click behavior on the same item
        String graftedSound = getGraftedSoundId(stack);
        boolean hasOtherRightClick = ConceptBladeAttachment.isConceptBlade(stack)
                || stack.isEdible()
                || stack.getUseDuration() > 0
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem
                || hasGraftedFood(stack)
                || hasGraftedItemPower(stack)
                || !getGraftedActiveSkills(stack).isEmpty()
                || getGraftedBlockUiPaperTag(stack) != null
                || hasGraftedConceptRule(stack, "world:time_stop")
                || getGraftedWorldRuleEntry(stack) != null
                || hasGraftedSkill(stack, "pearl:teleport");
        if (!graftedSound.isEmpty() && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                EntityConceptRulesHandler.playGraftedSoundAt(sp.serverLevel(), sp.getX(), sp.getY() + 1.2, sp.getZ(), graftedSound);
                if (!hasOtherRightClick) {
                    player.getCooldowns().addCooldown(stack.getItem(), 10);
                }
            }
            if (!hasOtherRightClick) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
                return;
            }
        }

        // Grafted food lets ANY item (stick / sword / block) start authentic chewing -> finishEatingGraftedFood!
        // When item_power is also present, Sneak + Right-Click eats food while normal Right-Click runs item_power.
        if (shouldGraftedFoodTakePriority(stack, player) && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            boolean alwaysEat = !ItemMechanicInspector.isAlwaysEatSevered(stack);
            if (player.canEat(alwaysEat)) {
                tag.remove(TAG_ACTIVE_PROXY_IDX);
                markActiveGraftedFoodUse(player, stack);
                player.startUsingItem(event.getHand());
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
                return;
            }
        }

        // Right-clicking any non-projectile item grafted with pearl:teleport launches a real Ender Pearl!
        if (hasGraftedSkill(stack, "pearl:teleport")
                && !(stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem
                || stack.getItem() instanceof TridentItem || stack.is(Items.SNOWBALL)
                || stack.is(Items.EGG) || stack.is(Items.ENDER_PEARL)
                || stack.getItem() instanceof ProjectileWeaponItem)
                && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            if (!player.level().isClientSide) {
                ThrownEnderpearl pearl = new ThrownEnderpearl(player.level(), player);
                pearl.setItem(new ItemStack(Items.ENDER_PEARL));
                pearl.getPersistentData().putBoolean(PlayerUniversalTraitHandler.TAG_NO_PEARL_RECOIL, true);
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

        // Right-clicking any non-blade item grafted with an Active Skill or portable UI/world-rule casts it!
        if (!ConceptBladeAttachment.isConceptBlade(stack)) {
            var activeSkills = getGraftedActiveSkills(stack);
            if (!activeSkills.isEmpty()) {
                if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                    String toCast = activeSkills.get(0);
                    if (activeSkills.size() > 1) {
                        var allSkills = NativeMobMechanicEngine.collectAllAvailableActiveSkills(sp);
                        int idx = com.abovethememe.capability.sever.SeveredCapabilityProvider.get(sp)
                                .map(ISeveredCapability::getActiveSkillIndex).orElse(0);
                        if (idx >= 0 && idx < allSkills.size() && activeSkills.contains(allSkills.get(idx))) {
                            toCast = allSkills.get(idx);
                        }
                    }
                    boolean casted = NativeMobMechanicEngine.castSkillSpec(sp.serverLevel(), sp, toCast);
                    event.setCanceled(true);
                    event.setCancellationResult(casted ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
                    return;
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
            CompoundTag uiPaperTag = getGraftedBlockUiPaperTag(stack);
            if (uiPaperTag != null && !player.isShiftKeyDown()) {
                if (player instanceof ServerPlayer sp) {
                    BlockUiGraftManager.openPortableItemUi(sp.serverLevel(), sp, stack, uiPaperTag);
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
                return;
            }
            CompoundTag worldRuleTag = getGraftedWorldRuleEntry(stack);
            if (worldRuleTag != null && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                if (player instanceof ServerPlayer sp) {
                    String wk = worldRuleTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
                    ItemStack proxyPaper = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
                    proxyPaper.setTag(worldRuleTag.copy());
                    boolean skyRestore = sp.isShiftKeyDown() && sp.getXRot() < -20.0f;
                    if (WorldConceptHandler.handleWorldRulePaperUse(sp.serverLevel(), sp, proxyPaper, wk)) {
                        sp.getCooldowns().addCooldown(stack.getItem(), 40);
                        if (skyRestore) {
                            removeFirstWorldRuleTrait(stack, wk);
                        }
                    }
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
                return;
            }
        }

        if (hasGraftedConceptRule(stack, "world:time_stop") && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            if (player instanceof ServerPlayer sp) {
                WorldConceptHandler.createTimeStopZone(sp.serverLevel(), sp.position(), 7.5f, 240, sp.getUUID(), null);
                sp.displayClientMessage(Component.literal("✦ 已展开 7.5 格「局部时停力场」！").withStyle(ChatFormatting.AQUA), true);
                sp.getCooldowns().addCooldown(stack.getItem(), 120);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            return;
        }
        float selfScale = getGraftedScaleFactor(stack);
        if (!Float.isNaN(selfScale) && player.isShiftKeyDown() && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            if (player instanceof ServerPlayer sp) {
                float curScale = com.abovethememe.capability.sever.SeveredCapabilityProvider.get(sp)
                        .map(ISeveredCapability::getCustomScaleFactor).orElse(1.0f);
                float nextScale = Math.abs(curScale - selfScale) < 0.05f ? 1.0f : selfScale;
                EntityConceptRulesHandler.applyCustomScale(sp, nextScale);
                sp.getCooldowns().addCooldown(stack.getItem(), 15);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            return;
        }

        // Block torn-off food / special item usage when no replacement active power/food was grafted onto it
        boolean allowReGraftUse = hasReGraftedActiveBehavior(stack);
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

    private static boolean hasReGraftedActiveBehavior(ItemStack stack) {
        return hasGraftedFood(stack)
                || hasGraftedItemPower(stack)
                || hasGraftedSkill(stack, "pearl:teleport")
                || !getGraftedActiveSkills(stack).isEmpty()
                || !getGraftedSoundId(stack).isEmpty()
                || getGraftedBlockUiPaperTag(stack) != null
                || hasGraftedConceptRule(stack, "world:time_stop")
                || getGraftedWorldRuleEntry(stack) != null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockSevered(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem)
                && (hasGraftedConceptRule(stack, "portal_pair") || hasGraftedBlockSpecial(stack, "portal"))) {
            if (event.getEntity() instanceof ServerPlayer sp) {
                ItemStack proxyPortal = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
                CompoundTag stTag = stack.getOrCreateTag();
                if (stTag.contains("abovethememe:portal_a_pos")) {
                    proxyPortal.getOrCreateTag().putString("abovethememe:portal_a_dim", stTag.getString("abovethememe:portal_a_dim"));
                    proxyPortal.getOrCreateTag().putLong("abovethememe:portal_a_pos", stTag.getLong("abovethememe:portal_a_pos"));
                }
                WorldConceptHandler.applyPortalPairStep(sp.serverLevel(), sp, event.getPos(), proxyPortal);
                if (proxyPortal.getOrCreateTag().contains("abovethememe:portal_a_pos")) {
                    stTag.putString("abovethememe:portal_a_dim", proxyPortal.getOrCreateTag().getString("abovethememe:portal_a_dim"));
                    stTag.putLong("abovethememe:portal_a_pos", proxyPortal.getOrCreateTag().getLong("abovethememe:portal_a_pos"));
                } else {
                    stTag.remove("abovethememe:portal_a_pos");
                    stTag.remove("abovethememe:portal_a_dim");
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(stack) && !hasReGraftedActiveBehavior(stack)) {
            event.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSevered(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (hasGraftedConceptRule(stack, "respawn_bind")
                && event.getTarget() instanceof LivingEntity target
                && !(target instanceof Player && target != event.getEntity())) {
            if (event.getEntity() instanceof ServerPlayer sp && event.getLevel() instanceof ServerLevel sl) {
                com.abovethememe.capability.sever.SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
                    cap.setRespawnAnchorEntityUuid(target.getUUID());
                    cap.setRespawnAnchorDim(sl.dimension().location().toString());
                    cap.setRespawnAnchorLastPos(target.getX(), target.getY() + 0.15, target.getZ());
                    com.abovethememe.capability.sever.SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                    ConceptKnifeDispatcher.syncSever(sp);
                });
                sl.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 0.6, target.getZ(), 24, 0.35, 0.4, 0.35, 0.12);
                sl.playSound(null, target.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1.0f, 1.3f);
                sp.displayClientMessage(Component.literal("✦ 已将你的重生点绑定到移动生物「" + target.getDisplayName().getString() + "」！")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(stack) && !hasGraftedItemPower(stack)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    @SubscribeEvent
    public static void onLivingHurtGraftedRules(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        // Defend wearer/holder with grafted TRAIT_IMMUNITIES
        if (!event.isCanceled()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack eq = victim.getItemBySlot(slot);
                if (eq.isEmpty() || !eq.hasTag()) {
                    continue;
                }
                if (slot.getType() == EquipmentSlot.Type.ARMOR
                        && eq.isDamageableItem()
                        && eq.getTag().getBoolean(TAG_GRAFTED_FRAGILE)) {
                    eq.hurtAndBreak(2, victim, e -> e.broadcastBreakEvent(slot));
                }
                ListTag list = getGraftedTraitsTag(eq);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag c = list.getCompound(i);
                    if (c.getInt("traitBit") == ISeveredCapability.TRAIT_IMMUNITIES) {
                        String flags = c.getCompound("paperTag").getString(JsonTraitPaperItem.TAG_IMMUNITY_FLAGS);
                        if (flags.isEmpty() || "none".equals(flags)) {
                            continue;
                        }
                        var src = event.getSource();
                        boolean block = hasExactFlagToken(flags, "all")
                                || (hasExactFlagToken(flags, "fire") && src.is(DamageTypeTags.IS_FIRE))
                                || (hasExactFlagToken(flags, "fall") && src.is(DamageTypeTags.IS_FALL))
                                || (hasExactFlagToken(flags, "explosion") && src.is(DamageTypeTags.IS_EXPLOSION))
                                || (hasExactFlagToken(flags, "projectile") && src.is(DamageTypeTags.IS_PROJECTILE))
                                || (hasExactFlagToken(flags, "freeze") && src.is(DamageTypeTags.IS_FREEZING))
                                || (hasExactFlagToken(flags, "drown") && src.is(DamageTypeTags.IS_DROWNING));
                        if (block) {
                            event.setCanceled(true);
                            return;
                        }
                        if (hasExactFlagToken(flags, "magic") && src.is(DamageTypeTags.WITCH_RESISTANT_TO)) {
                            event.setAmount(event.getAmount() * 0.15f);
                        }
                    }
                }
            }
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)
                || event.getSource().getDirectEntity() != attacker
                || attacker == victim) {
            return;
        }
        ItemStack main = attacker.getMainHandItem();
        if (main.isEmpty() || !main.hasTag()) {
            return;
        }
        if (main.isDamageableItem() && main.getTag().getBoolean(TAG_GRAFTED_FRAGILE)) {
            main.hurtAndBreak(2, attacker, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        }
        String gKind = getGraftedGravityKind(main);
        if (!gKind.isEmpty()) {
            victim.removeEffect(MobEffects.LEVITATION);
            victim.setNoGravity(false);
            Vec3 dm = victim.getDeltaMovement();
            victim.setDeltaMovement(dm.x, -1.65, dm.z);
            victim.hurtMarked = true;
            sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                    14, 0.35, 0.3, 0.35, 0.12);
            if ("anvil".equals(gKind)) {
                event.setAmount(event.getAmount() + 4.0f);
                sl.playSound(null, victim.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7f, 1.0f);
            }
        } else if (hasGraftedZeroGravityPhysics(main)) {
            victim.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 1));
            Vec3 dm = victim.getDeltaMovement();
            victim.setDeltaMovement(dm.x, Math.max(dm.y, 0.55), dm.z);
            victim.hurtMarked = true;
            sl.sendParticles(ParticleTypes.CLOUD, victim.getX(), victim.getY() + 0.4, victim.getZ(), 10, 0.3, 0.2, 0.3, 0.04);
        }
        if (hasGraftedConceptRule(main, "bounce_slime")
                || hasGraftedConceptRule(main, NativeMobMechanicEngine.BIO_SLIME_BOUNCE)) {
            victim.getPersistentData().putInt(BlockPhysicsTraitHandler.TAG_PINBALL_BOUNCES, 3);
            Vec3 dm = victim.getDeltaMovement();
            victim.setDeltaMovement(dm.x * 1.1, 0.72, dm.z * 1.1);
            victim.hurtMarked = true;
        }
        if (hasGraftedConceptRule(main, "slippery_ice")) {
            Vec3 look = attacker.getLookAngle();
            victim.push(look.x * 1.45, 0.12, look.z * 1.45);
            victim.hurtMarked = true;
        }
        if (hasGraftedConceptRule(main, "sticky_honey") || hasGraftedConceptRule(main, "sticky_cobweb")) {
            victim.setDeltaMovement(Vec3.ZERO);
            victim.hurtMarked = true;
        }
        if (hasGraftedConceptRule(main, "block_opaque")) {
            victim.removeEffect(MobEffects.INVISIBILITY);
            victim.setInvisible(false);
            victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
        }
        if (hasGraftedConceptRule(main, "block_explosive")) {
            long now = sl.getGameTime();
            if (now >= attacker.getPersistentData().getLong("abovethememe:item_explosive_cd")) {
                attacker.getPersistentData().putLong("abovethememe:item_explosive_cd", now + 60L);
                sl.explode(attacker, victim.getX(), victim.getY() + 0.5, victim.getZ(), 1.8f, Level.ExplosionInteraction.NONE);
            }
        }
        float targetHeight = getGraftedScaleTargetHeight(main);
        float hitScale = !Float.isNaN(targetHeight)
                ? EntityConceptRulesHandler.computeScaleFactorForHeight(targetHeight, EntityConceptRulesHandler.getUnscaledHeight(victim))
                : getGraftedScaleFactor(main);
        if (!Float.isNaN(hitScale)) {
            EntityConceptRulesHandler.applyCustomScale(victim, hitScale);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTargetGraftedAiGoals(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewTarget();
        if (target == null || target.level().isClientSide || event.getEntity() == target) {
            return;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (hasGraftedTrait(target.getItemBySlot(slot), ISeveredCapability.TRAIT_AI_GOALS)) {
                event.setNewTarget(null);
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onBlockBreakGraftedFragile(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || event.getLevel().isClientSide() || event.getPlayer() == null) {
            return;
        }
        ItemStack main = event.getPlayer().getMainHandItem();
        if (!main.isEmpty() && main.isDamageableItem() && main.hasTag()
                && main.getTag().getBoolean(TAG_GRAFTED_FRAGILE)) {
            main.hurtAndBreak(2, event.getPlayer(), e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        }
    }

    @SubscribeEvent
    public static void onItemEntityJoinGraftedPhysics(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ItemEntity ie)) {
            return;
        }
        ItemStack st = ie.getItem();
        if (st.isEmpty() || !st.hasTag()) {
            return;
        }
        if (hasGraftedZeroGravityPhysics(st)) {
            ie.setNoGravity(true);
            Vec3 dm = ie.getDeltaMovement();
            ie.setDeltaMovement(dm.x * 0.5, 0.08, dm.z * 0.5);
        } else if (!getGraftedGravityKind(st).isEmpty()) {
            ie.setNoGravity(false);
            Vec3 dm = ie.getDeltaMovement();
            ie.setDeltaMovement(dm.x, Math.min(dm.y, -0.35), dm.z);
        }
    }

    @SubscribeEvent
    public static void onLivingFallGraftedZeroG(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (hasGraftedZeroGravityPhysics(entity.getItemBySlot(slot))) {
                event.setDistance(0.0f);
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDropsGraftedLootTable(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)
                || !(event.getSource().getEntity() instanceof LivingEntity killer)) {
            return;
        }
        java.util.List<String> lootTables = getGraftedLootTables(killer.getMainHandItem());
        if (lootTables.isEmpty()) {
            return;
        }
        LootParams params = new LootParams.Builder(sl)
                .withParameter(LootContextParams.ORIGIN, victim.position())
                .withParameter(LootContextParams.THIS_ENTITY, victim)
                .withParameter(LootContextParams.DAMAGE_SOURCE, event.getSource())
                .create(LootContextParamSets.ENTITY);
        boolean droppedAny = false;
        int cap = Math.min(2, lootTables.size());
        for (int i = 0; i < cap; i++) {
            ResourceLocation rl = ResourceLocation.tryParse(lootTables.get(i));
            if (rl == null) {
                continue;
            }
            try {
                LootTable table = sl.getServer().getLootData().getLootTable(rl);
                for (ItemStack stack : table.getRandomItems(params)) {
                    if (!stack.isEmpty()) {
                        event.getDrops().add(new ItemEntity(sl, victim.getX(), victim.getY() + 0.3, victim.getZ(), stack));
                        droppedAny = true;
                    }
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("onLivingDropsGraftedLootTable", killer.getMainHandItem(), t);
            }
        }
        if (!droppedAny) {
            event.getDrops().add(new ItemEntity(sl, victim.getX(), victim.getY() + 0.3, victim.getZ(),
                    new ItemStack(Items.GOLD_INGOT, 2)));
            event.getDrops().add(new ItemEntity(sl, victim.getX(), victim.getY() + 0.3, victim.getZ(),
                    new ItemStack(Items.EXPERIENCE_BOTTLE, 3)));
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
                || it instanceof SnowballItem || it instanceof EggItem
                || it instanceof ProjectileWeaponItem;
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
        if (!hasGraftedFood(stack) || hasActiveProxyUse(stack) || event.getDuration() % 4 != 0) {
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
        FoodProperties nativeFood = (!ItemMechanicInspector.isFoodSevered(stack) && stack.isEdible())
                ? stack.getFoodProperties(player) : null;
        if (nativeFood != null) {
            nutrition = Math.min(20, Math.max(nutrition, nativeFood.getNutrition()));
            sat = Math.max(sat, nativeFood.getSaturationModifier());
        }
        if (!level.isClientSide) {
            player.getFoodData().eat(nutrition, sat);
            if (nativeFood != null) {
                var severedIdx = ItemMechanicInspector.getSeveredFoodEffectIndices(stack);
                var nativeEffs = nativeFood.getEffects();
                for (int i = 0; i < nativeEffs.size(); i++) {
                    if (severedIdx.contains(i)) {
                        continue;
                    }
                    var pair = nativeEffs.get(i);
                    MobEffectInstance inst = pair.getFirst();
                    if (inst != null && player.getRandom().nextFloat() < pair.getSecond()) {
                        applyGraftedEffectInstance(player, player, inst);
                    }
                }
            }
            ListTag effs = foodTag.getList("effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < effs.size(); i++) {
                CompoundTag eTag = effs.getCompound(i);
                float prob = eTag.contains("prob") ? eTag.getFloat("prob") : 1.0f;
                if (player.getRandom().nextFloat() <= prob) {
                    MobEffectInstance inst = MobEffectInstance.load(eTag);
                    if (inst != null) {
                        applyGraftedEffectInstance(player, player, inst);
                    }
                }
            }
            applyAllGraftedEffectsOnConsume(level, player, stack);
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
            if (stack.isDamageableItem() || stack.getMaxStackSize() == 1
                    || getGraftedTraitsTag(stack).size() > 1 || !stack.isEdible()) {
                player.getCooldowns().addCooldown(stack.getItem(), 80);
            } else if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return stack;
    }

    @SubscribeEvent
    public static void onLivingUseItemFinishGraftedEffects(LivingEntityUseItemEvent.Finish event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        ItemStack stack = event.getItem();
        if (stack.isEmpty() || hasGraftedFood(stack)
                || (stack.isEdible() && !ItemMechanicInspector.isFoodSevered(stack))) {
            return;
        }
        if (!getGraftedEffectSpecs(stack).isEmpty()) {
            applyAllGraftedEffectsOnConsume(entity.level(), entity, stack);
        }
    }

    @SubscribeEvent
    public static void onProjectileJoinGraftedEffects(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (event.getEntity() instanceof ThrownPotion tp) {
            ItemStack tpStack = tp.getItem();
            java.util.List<MobEffectInstance> grafted = getGraftedEffectSpecs(tpStack);
            if (!grafted.isEmpty()) {
                ItemStack copy = tpStack.copy();
                java.util.List<MobEffectInstance> merged = new java.util.ArrayList<>(PotionUtils.getCustomEffects(copy));
                for (MobEffectInstance spec : grafted) {
                    merged.add(new MobEffectInstance(spec));
                }
                PotionUtils.setCustomEffects(copy, merged);
                tp.setItem(copy);
            }
            return;
        }
        if (event.getEntity() instanceof Projectile proj && !(proj instanceof FishingHook)
                && proj.getOwner() instanceof LivingEntity owner) {
            ItemStack firing = owner.isUsingItem() ? owner.getItemInHand(owner.getUsedItemHand()) : ItemStack.EMPTY;
            if (firing.isEmpty()) {
                ItemStack main = owner.getMainHandItem();
                ItemStack off = owner.getOffhandItem();
                if (isProjectileShooterItem(main)) {
                    firing = main;
                } else if (isProjectileShooterItem(off)) {
                    firing = off;
                }
            }
            java.util.List<MobEffectInstance> grafted = getGraftedEffectSpecs(firing);
            if (!grafted.isEmpty()) {
                ListTag effList = new ListTag();
                for (MobEffectInstance spec : grafted) {
                    effList.add(spec.save(new CompoundTag()));
                }
                proj.getPersistentData().put("abovethememe:grafted_proj_effects", effList);
            }
        }
    }

    @SubscribeEvent
    public static void onProjectileImpactGraftedEffects(ProjectileImpactEvent event) {
        Projectile proj = event.getProjectile();
        if (proj.level().isClientSide
                || !proj.getPersistentData().contains("abovethememe:grafted_proj_effects", Tag.TAG_LIST)) {
            return;
        }
        if (!(event.getRayTraceResult() instanceof EntityHitResult ehr)
                || !(ehr.getEntity() instanceof LivingEntity target)) {
            return;
        }
        ListTag effList = proj.getPersistentData().getList("abovethememe:grafted_proj_effects", Tag.TAG_COMPOUND);
        proj.getPersistentData().remove("abovethememe:grafted_proj_effects");
        LivingEntity owner = proj.getOwner() instanceof LivingEntity le ? le : null;
        for (int i = 0; i < effList.size(); i++) {
            MobEffectInstance inst = MobEffectInstance.load(effList.getCompound(i));
            if (inst != null) {
                applyGraftedEffectInstance(owner, target, inst);
            }
        }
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
        if (!canViewerSeeItemModifications(event.getEntity()) && !OobFrameConcept.isNativeOobItem(stack)) {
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

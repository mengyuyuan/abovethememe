package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.neoforged.neoforge.server.ServerLifecycleHooks;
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
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Universal Item Concept Grafting system:
 * Lets ANY JsonTraitPaperItem (enchantments, attributes, unbreakable, food, block traits, mod laws, AI skills, potion effects)
 * be grafted onto ANY target ItemStack (e.g. a stick, armor, sword, block) via crafting OR inventory right-click.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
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
        return ConceptSight.canSee(viewer);
    }

    public static boolean isStealthModifiedItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || OobFrameConcept.isNativeOobItem(stack)) {
            return false;
        }
        CompoundTag tag = StackData.getTag(stack);
        return hasAnyGraft(stack)
                || ItemMechanicInspector.hasAnySeveredModification(stack)
                || ConceptBladeAttachment.isAttached(stack)
                || tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED)
                || tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ATTRS_SAVED)
                || tag.getBoolean(ItemMechanicInspector.TAG_ORIG_UNBREAKABLE_SAVED);
    }

    public static ItemStack createStealthTooltipCopy(ItemStack stack) {
        ItemStack copy = stack.copy();
        if (!StackData.hasTag(copy)) {
            return copy;
        }
        CompoundTag tag = StackData.getTag(copy);
        if (tag.getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED)) {
            String key = ItemEnchantments.isBook(copy)
                    ? ItemMechanicInspector.TAG_ORIG_STORED_ENCHS : ItemMechanicInspector.TAG_ORIG_ENCHS;
            ItemEnchantments.writeRows(copy, tag.getList(key, Tag.TAG_COMPOUND));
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
            StackData.setTag(copy, null);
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
            return -1;
        }
        ListTag list = getGraftedTraitsTag(stack);
        int best = -1;
        for (int i = 0; i < list.size(); i++) {
            String keyId = list.getCompound(i).getString("keyId");
            if (keyId.startsWith("item_power:") || keyId.startsWith(PlacementPower.KEY) || keyId.startsWith(IngredientPower.KEY) ||
                    FluidBody.matches(keyId) ||
                    keyId.startsWith(UpgradePart.KEY) ||
                    keyId.startsWith(MountArmor.KEY) ||
                    keyId.startsWith(LoomPattern.KEY) ||
                    keyId.startsWith(NativeMeal.KEY) ||
                    keyId.startsWith(ArmorShell.KEY) ||
                    JsonTraitPaperItem.KIND_BLOCK_UI.equals(list.getCompound(i).getString("graftKind"))) return 1;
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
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
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack)
                && StackData.getTag(stack).contains(TAG_GRAFTED_FOOD, Tag.TAG_COMPOUND);
    }

    public static boolean hasAnyGraft(ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack)
                && (StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)
                || ItemEnchantments.hasAttached(stack)
                || StackData.getTag(stack).contains(TAG_GRAFTED_ATTRS)
                || StackData.getTag(stack).contains(TAG_GRAFTED_FOOD)
                || StackData.getTag(stack).getBoolean(TAG_GRAFTED_UNBREAKABLE)
                || StackData.getTag(stack).getBoolean(TAG_GRAFTED_FRAGILE));
    }

    public static boolean canGraft(ItemStack target, ItemStack paper) {
        if (ConceptBladeAttachment.isAttached(paper)
                || (ConceptRules.special(paper) && !EffectRoutes.prepared(paper)) || ConceptRules.special(target)) return false;
        if (target == null || target.isEmpty()
                || target == paper || paper == null || paper.isEmpty()
                || !(paper.getItem() instanceof JsonTraitPaperItem)) {
            return false;
        }
        CompoundTag pTag = StackData.getTag(paper);
        if (FluidBody.occupied(target) || pTag == null || pTag.isEmpty()) {
            return false;
        }
        if (ItemReturn.matches(target, pTag)) return true;
        if (!SkillAssessment.available(pTag)) return false;
        if (MealSkills.compatible(pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND),pTag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                && getGraftedTraitsTag(target).size()>=64) return false;
        if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND))) {
            return !hasAnyGraft(paper) && getGraftedBlockUiPaperTag(target) == null
                    && getGraftedTraitsTag(target).size() < 64 && !pTag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID).isEmpty();
        }
        boolean effect = JsonTraitPaperItem.KIND_EFFECT.equals(pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND));
        if (effect && (CarrierEffects.read(pTag, "") == null || hasAnyGraft(paper))) return false;
        if (BlockEssence.isPaper(pTag) && (!BlockEssence.supports(pTag) || hasAnyGraft(paper))) return false;
        if (target.getItem() instanceof JsonTraitPaperItem && !effect && !BlockEssence.isPaper(pTag)) return false;
        if (ItemEnchantments.isPaper(pTag))
            return !hasAnyGraft(paper) && ItemEnchantments.canApply(target,pTag);
        if (EquipmentLoans.passive(pTag))
            return !hasAnyGraft(paper) && EquipmentLoans.supports(pTag) && getGraftedTraitsTag(target).size() < 64;
        String fluidKey=pTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        if (FluidBody.matches(fluidKey))
            return FluidBody.paper(pTag) && FluidBody.resolve(fluidKey)!=null && !hasAnyGraft(paper)
                    && !FluidBody.occupied(target) && getGraftedTraitsTag(target).size()<64
                    && !hasGraftedBlockSpecial(target,fluidKey);
        if (pTag.getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith(UpgradePart.KEY))
            return UpgradePart.paper(pTag) && !hasAnyGraft(paper) && UpgradePart.canAttach(target,pTag);
        if (pTag.getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith(MountArmor.KEY))
            return MountArmor.paper(pTag) && !hasAnyGraft(paper) && MountArmor.canAttach(target,pTag);
        if (pTag.getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith(LoomPattern.KEY))
            return LoomPattern.paper(pTag) && !hasAnyGraft(paper) && LoomPattern.canAttach(target,pTag);
        if (pTag.getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith(NativeMeal.KEY))
            return NativeMeal.paper(pTag) && !hasAnyGraft(paper) && NativeMeal.canAttach(target,pTag);
        if (NativeMeal.has(target) && (pTag.contains(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION)
                || JsonTraitPaperItem.KIND_ITEM_FOOD.equals(pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND)))) return false;
        if (ArmorShell.paper(pTag)) return !hasAnyGraft(paper) && ArmorShell.canAttach(target,pTag);
        if (IngredientPower.paper(pTag)) return !hasAnyGraft(paper) && IngredientPower.canAttach(target,pTag);
        if (target.getItem() instanceof ConceptKnifeItem && !BlockSkillGrafts.supports(pTag)) return false;
        if (ItemPowerActivation.isPower(pTag) && ItemPowerActivation.sanitize(pTag).isEmpty()) return false;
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
        if (ItemReturn.matches(target, ConceptRules.data(paper)))
            return ItemReturn.restore(target, ConceptRules.data(paper));
        if (EffectRoutes.prepared(paper)) return EffectRoutes.installItem(target,ConceptRules.data(paper));
        CompoundTag pTag = StackData.getTag(paper);
        if (pTag == null) {
            return false;
        }
        String kind = pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND);

        if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(kind)) {
            if (target.getCount() != 1) return false;
            recordGraftedDescriptor(target,kind,0,"block_ui",pTag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",pTag);
            var level=machineLevel();
            if (level!=null) PaperCargo.archive(level,target);
            return true;
        }
        if (BlockEssence.isPaper(pTag)) {
            if (target.getCount() > 1 || getGraftedTraitsTag(target).size() >= 64) return false;
            CompoundTag payload = BlockEssence.sanitize(pTag);
            if (payload.isEmpty()) return false;
            recordGraftedDescriptor(target, kind, 0, payload.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    payload.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL), "", "", payload);
            return true;
        }
        if (FluidBody.matches(pTag.getString(JsonTraitPaperItem.TAG_KEY_ID))) {
            if (target.getCount()!=1) return false;
            var fluid=FluidBody.sanitize(pTag);
            if (fluid.isEmpty()) return false;
            String k=fluid.getString(JsonTraitPaperItem.TAG_KEY_ID);
            recordGraftedDescriptor(target,kind,ISeveredCapability.TRAIT_BLOCK_SPECIAL,k,
                    fluid.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"",k,fluid);
            return true;
        }
        if (UpgradePart.paper(pTag)) {
            var part=UpgradePart.sanitize(pTag);
            if (part.isEmpty() || !UpgradePart.canAttach(target,part)) return false;
            recordGraftedDescriptor(target,kind,0,part.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    part.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",part);
            return true;
        }
        if (MountArmor.paper(pTag)) {
            var armor=MountArmor.sanitize(pTag);
            if (armor.isEmpty() || !MountArmor.canAttach(target,armor)) return false;
            recordGraftedDescriptor(target,kind,0,armor.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    armor.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",armor);
            return true;
        }
        if (LoomPattern.paper(pTag)) {
            if (target.getCount()!=1) return false;
            var pattern=LoomPattern.sanitize(pTag);
            if (pattern.isEmpty()) return false;
            recordGraftedDescriptor(target,kind,0,pattern.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    pattern.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",pattern);
            return true;
        }
        if (NativeMeal.paper(pTag)) {
            if (target.getCount()!=1) return false;
            var meal=NativeMeal.sanitize(pTag);
            if (meal.isEmpty()) return false;
            recordGraftedDescriptor(target,kind,0,meal.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    meal.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",meal);
            return true;
        }
        if (ArmorShell.paper(pTag)) {
            if (target.getCount()!=1) return false;
            var armor=ArmorShell.sanitize(pTag);
            if (armor.isEmpty()) return false;
            recordGraftedDescriptor(target,kind,0,armor.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    armor.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",armor);
            return true;
        }
        if (IngredientPower.paper(pTag)) {
            if (target.getCount()!=1) return false;
            var material=IngredientPower.sanitize(pTag);
            if (material.isEmpty()) return false;
            recordGraftedDescriptor(target,kind,0,material.getString(JsonTraitPaperItem.TAG_KEY_ID),
                    material.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),"","",material);
            return true;
        }
        if (ItemPowerActivation.isPower(pTag)) {
            if (target.getCount() > 1 || getGraftedTraitsTag(target).size() >= 64) return false;
            CompoundTag power = ItemPowerActivation.sanitize(pTag);
            if (power.isEmpty()) return false;
            recordGraftedDescriptor(target, JsonTraitPaperItem.KIND_ITEM_SPECIAL, 0,
                    power.getString(JsonTraitPaperItem.TAG_KEY_ID), power.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),
                    "", "", power);
            return true;
        }

        if (ItemEnchantments.isPaper(pTag)) return ItemEnchantments.apply(target,pTag);

        // 2. Unbreakable grafting (and cap non-enchantment grafted traits at 64)
        if (getGraftedTraitsTag(target).size() >= 64) {
            return false;
        }
        if (JsonTraitPaperItem.KIND_ITEM_UNBREAKABLE.equals(kind) || pTag.getBoolean(JsonTraitPaperItem.TAG_ITEM_UNBREAKABLE)) {
            ItemMechanicInspector.snapshotOriginalUnbreakableIfAbsent(target);
            CompoundTag t = StackData.getOrCreateTag(target);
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
            CompoundTag t = StackData.getOrCreateTag(target);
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
            float newSat = FoodEffectTransfer.saturation(pTag,JsonTraitPaperItem.TAG_ITEM_FOOD_SAT);
            CompoundTag root = StackData.getOrCreateTag(target);
            CompoundTag foodTag = root.contains(TAG_GRAFTED_FOOD, Tag.TAG_COMPOUND)
                    ? root.getCompound(TAG_GRAFTED_FOOD).copy() : new CompoundTag();
            if (root.contains(TAG_GRAFTED_FOOD, Tag.TAG_COMPOUND)) {
                int oldNut = Math.max(0, foodTag.getInt("nutrition"));
                float oldSat = FoodEffectTransfer.saturation(foodTag,"saturation");
                foodTag.putInt("nutrition", Math.min(20, Math.max(oldNut, newNut) + Math.min(oldNut, newNut) / 2));
                foodTag.putFloat("saturation", Math.max(oldSat, newSat));
            } else {
                foodTag.putInt("nutrition", Math.min(20, newNut));
                foodTag.putFloat("saturation", newSat);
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
                CompoundTag cursor = StackData.getOrCreateTag(target);
                for (int i = 0; i < parts.length - 1; i++) {
                    String seg = parts[i];
                    if (!cursor.contains(seg, Tag.TAG_COMPOUND)) {
                        cursor.put(seg, new CompoundTag());
                    }
                    cursor = cursor.getCompound(seg);
                }
                cursor.put(parts[parts.length - 1], sanitizeItemGraftNbtTag(rawVal));
            } else {
                StackData.getOrCreateTag(target).put(targetKey, sanitizeItemGraftNbtTag(rawVal));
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
            MobEffect effObj = effRl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(effRl) : null;
            if (effObj != null) {
                MobEffectInstance spec = CarrierEffects.read(pTag, effectId);
                if (spec == null) return false;
                label = effObj.getDisplayName().getString() + " " + (spec.getAmplifier() + 1) + " 级 · "
                        + CarrierEffects.durationLabel(spec) + FoodEffectTransfer.chanceLabel(pTag);
            }
        }
        if (JsonTraitPaperItem.KIND_MOD_GOAL.equals(kind)) {
            if (!keyId.contains("|") || "skill:buff".equals(keyId)) {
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
        CompoundTag payload = JsonTraitPaperItem.KIND_EFFECT.equals(kind) ? BlockSkillGrafts.sanitize(pTag) : pTag;
        if (payload.isEmpty()) return false;
        recordGraftedDescriptor(target, kind, recordedBit, keyId, label, effectId, specialKind, payload);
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
        CompoundTag root = StackData.getOrCreateTag(target);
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

    /** Transport an already-installed block trait without reapplying it as an item upgrade.
     * In particular, carrying one fluid or a full set of skills must not displace its neighbours. */
    static void carryBlockTrait(ItemStack target, ItemStack paper) {
        var tag = ConceptRules.data(paper);
        if (tag == null || tag.isEmpty()) return;
        var kind = tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND);
        var key = JsonTraitPaperItem.KIND_BLOCK_UI.equals(kind) ? "block_ui" : tag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        int bit = tag.getInt(JsonTraitPaperItem.TAG_TRAIT_BIT);
        String label = tag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);
        appendDescriptor(target, kind, bit, key, label.isEmpty() ? paper.getHoverName().getString() : label,
                tag.getString(JsonTraitPaperItem.TAG_EFFECT_ID), bit == ISeveredCapability.TRAIT_BLOCK_SPECIAL ? key : "", tag, "", true);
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
        appendDescriptor(target,graftKind,traitBit,keyId,label,effectId,specialKind,sourcePaperTag,graftAttrId,false);
    }

    private static void appendDescriptor(ItemStack target, String graftKind, int traitBit, String keyId, String label,
                                         String effectId, String specialKind, CompoundTag sourcePaperTag, String graftAttrId, boolean carrying) {
        CompoundTag root = ConceptRules.write(target);
        ListTag list = root.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        if (!carrying && list.size() >= 64) return;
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
        MealSkills.mark(desc);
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
                || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
            return java.util.List.of();
        }
        ListTag list = getGraftedTraitsTag(stack);
        if (list.isEmpty()) {
            return java.util.List.of();
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (kind.equals(c.getString("graftKind")) && !MealSkills.onFood(stack,c)) {
                String k = c.getString("keyId");
                if (!k.isEmpty()) {
                    out.add(k);
                }
            }
        }
        return out;
    }

    public static ListTag getGraftedTraitsTag(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
            return new ListTag();
        }
        return StackData.getTag(stack).getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
    }

    public static boolean hasGraftedTrait(ItemStack stack, int traitBit) {
        if (traitBit == 0 || stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (skillKey == null || stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
            return java.util.List.of();
        }
        ListTag list = getGraftedTraitsTag(stack);
        if (list.isEmpty()) {
            return java.util.List.of();
        }
        java.util.List<MobEffectInstance> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            MobEffectInstance effect = CarrierEffects.fromDescriptor(list.getCompound(i));
            if (effect != null) out.add(effect);
        }
        return out;
    }

    public static void applyGraftedEffectInstance(@Nullable LivingEntity source, LivingEntity target, MobEffectInstance spec) {
        CarrierEffects.apply(source, target, spec);
    }

    public static void applyAllGraftedEffectsOnConsume(Level level, LivingEntity consumer, ItemStack stack) {
        if (level == null || level.isClientSide || consumer == null || stack == null || stack.isEmpty()) {
            return;
        }
        FoodEffectTransfer.consumed(consumer,stack);
    }

    public static String getGraftedBlockSpecialKind(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (kind == null || kind.isEmpty() || stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (keyId == null || keyId.isEmpty() || stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        var raw=rawBlockUi(stack);
        return PaperCargo.backed(raw) ? PaperCargo.resolve(machineLevel(),raw) : raw;
    }

    private static ServerLevel machineLevel() {
        var server=ServerLifecycleHooks.getCurrentServer();
        return server!=null && server.isSameThread() ? server.overworld() : null;
    }

    static CompoundTag rawBlockUi(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (hostStack == null || hostStack.isEmpty() || !StackData.hasTag(hostStack) || updatedBeNbt == null) {
            return;
        }
        var raw=rawBlockUi(hostStack);
        if (raw!=null) PaperCargo.update(machineLevel(),hostStack,raw,updatedBeNbt);
    }

    public static String getGraftedGravityKind(@javax.annotation.Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
            if (st.isEmpty() || !StackData.hasTag(st)) {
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
            if (st.isEmpty() || !StackData.hasTag(st)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
        if (flag == null || flag.isEmpty() || stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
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
            if (st.isEmpty() || !StackData.hasTag(st)) {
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
            if (st.isEmpty() || !StackData.hasTag(st)) {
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
        if (target == null || target.isEmpty() || !StackData.hasTag(target)) {
            return ItemStack.EMPTY;
        }
        CompoundTag root = StackData.getTag(target);
        ListTag list = root.getList(TAG_GRAFTED_TRAITS, Tag.TAG_COMPOUND);
        if (index < 0 || index >= list.size()) {
            return ItemStack.EMPTY;
        }
        CompoundTag removed = list.getCompound(index);
        if (!UpgradePart.matches(removed) || removed.getString("keyId").startsWith(UpgradePart.KEY)
                && target.getCount()!=1) return ItemStack.EMPTY;
        if (!MountArmor.matches(removed) || removed.getString("keyId").startsWith(MountArmor.KEY)
                && target.getCount()!=1) return ItemStack.EMPTY;
        if (!LoomPattern.matches(removed) || removed.getString("keyId").startsWith(LoomPattern.KEY)
                && target.getCount()!=1) return ItemStack.EMPTY;
        if (!NativeMeal.matches(removed) || removed.getString("keyId").startsWith(NativeMeal.KEY)
                && (target.getCount()!=1 || NativeMealUse.busy(target))) return ItemStack.EMPTY;
        if (ItemPowerActivation.inUse(removed.getCompound("paperTag")) || isInItemPowerProxy()) return ItemStack.EMPTY;
        if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(removed.getString("graftKind"))
                && (target.getCount() != 1 || BlockUiGraftManager.isPortableOpen(target))) return ItemStack.EMPTY;
        if (removed.contains("paperTag")) {
            var stored = removed.getCompound("paperTag");
            if ((PlacementPower.paper(stored) && target.getCount()!=1)
                    || (IngredientPower.paper(stored) && target.getCount()!=1)
                    || (ArmorShell.paper(stored) && target.getCount()!=1) || !ArmorShell.matches(removed)
                    || !IngredientPower.descriptorMatches(removed)
                    || !PlacementPower.descriptorMatches(removed)) return ItemStack.EMPTY;
            CurioInheritance.detach(stored);
            if (ItemPowerActivation.spent(stored)) {
                discardConsumedPower(target,removed);
                return ItemStack.EMPTY;
            }
        }
        list.remove(index);
        if (list.isEmpty()) {
            root.remove(TAG_GRAFTED_TRAITS);
        } else {
            root.put(TAG_GRAFTED_TRAITS, list);
        }

        RightClickBinding.prune(target);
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
            var stored=removed.getCompound("paperTag");
            if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(removed.getString("graftKind")) && PaperCargo.backed(stored))
                return PaperCargo.detach(stored);
            ItemStack paper = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
            StackData.setTag(paper, removed.getCompound("paperTag").copy());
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
                float newSat = FoodEffectTransfer.saturation(pt,JsonTraitPaperItem.TAG_ITEM_FOOD_SAT);
                if (merged == null) {
                    merged = new CompoundTag();
                    merged.putInt("nutrition", Math.min(20, newNut));
                    merged.putFloat("saturation", newSat);
                } else {
                    int oldNut = merged.getInt("nutrition");
                    float oldSat = FoodEffectTransfer.saturation(merged,"saturation");
                    merged.putInt("nutrition", Math.min(20, Math.max(oldNut, newNut) + Math.min(oldNut, newNut) / 2));
                    merged.putFloat("saturation", Math.max(oldSat, newSat));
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

    private static void beginItemProxy() {
        IN_ITEM_POWER_PROXY.set(true);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
    }

    private static void endItemProxy() {
        DynamicModBehaviorSniffer.endConceptKnifeCast();
        IN_ITEM_POWER_PROXY.remove();
    }

    public static boolean isInItemPowerProxy() {
        return IN_ITEM_POWER_PROXY.get();
    }

    @javax.annotation.Nullable
    private static Item resolveActiveItemPowerItem(CompoundTag c) {
        if (!JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(c.getString("graftKind"))) {
            return null;
        }
        String keyId = c.getString("keyId");
        if (keyId.startsWith(UpgradePart.KEY) || keyId.startsWith(MountArmor.KEY) || keyId.startsWith(LoomPattern.KEY) || keyId.startsWith(NativeMeal.KEY) || keyId.startsWith(ArmorShell.KEY) || keyId.startsWith(PlacementPower.KEY) || keyId.startsWith(IngredientPower.KEY) || keyId.startsWith("frame:") || "skill:totem".equals(keyId) || "skill:elytra".equals(keyId)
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
        Item it = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
        return (it != null && it != Items.AIR) ? it : null;
    }

    public static boolean hasGraftedItemPower(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack) || !StackData.getTag(stack).contains(TAG_GRAFTED_TRAITS)) {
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

    // ArmorItem.use only swaps equipment. It is not a right-click ability to transplant.
    // Custom armor overrides and Item.use's built-in food handling remain eligible.
    static boolean airUse(Item item) {
        return item != null && !ItemCallbacks.defaultArmorUse(item)
                && (ItemCallbacks.use(item) || item.components().has(net.minecraft.core.component.DataComponents.FOOD));
    }

    public static boolean hasGraftedAirUse(ItemStack host) {
        if (host == null || host.isEmpty() || !StackData.hasTag(host) || !StackData.getTag(host).contains(TAG_GRAFTED_TRAITS)) return false;
        var entries = getGraftedTraitsTag(host);
        for (int i=0; i<entries.size(); ++i) {
            if (airUse(resolveActiveItemPowerItem(entries.getCompound(i)))) return true;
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
                ? String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(proxy.getItem()))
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
            CompoundTag serialized = StackData.serializeNBT(proxy);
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
        return host != null && !host.isEmpty() && StackData.hasTag(host)
                && StackData.getTag(host).contains(TAG_ACTIVE_PROXY_IDX, Tag.TAG_INT);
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
        if (!hasGraftedAirUse(stack)) {
            return true;
        }
        return entity != null && entity.isShiftKeyDown();
    }

    private static java.util.List<ProxyEntry> collectGraftedProxyEntries(ItemStack host) {
        return collectGraftedProxyEntries(host, true);
    }

    private static java.util.List<ProxyEntry> collectGraftedProxyEntries(ItemStack host, boolean trackCaps) {
        java.util.List<ProxyEntry> raw = new java.util.ArrayList<>();
        if (host == null || host.isEmpty() || !StackData.hasTag(host)) {
            return raw;
        }
        ListTag list = getGraftedTraitsTag(host);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            ItemStack proxy = buildProxyFromTraitEntry(c);
            if (!proxy.isEmpty()) {
                CompoundTag beforeTag = PowerComponents.snapshot(proxy);
                CompoundTag beforeCaps = trackCaps ? extractProxyCaps(proxy) : null;
                raw.add(new ProxyEntry(i, raw.size(), c, proxy, beforeTag, beforeCaps));
            }
        }
        if (raw.size() <= 1) {
            return raw;
        }
        int start = Math.floorMod(StackData.getTag(host).getInt(TAG_PROXY_CYCLE_IDX), raw.size());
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
            StackData.getOrCreateTag(host).putInt(TAG_PROXY_CYCLE_IDX, (usedPos + 1) % totalCount);
        }
    }

    @javax.annotation.Nullable
    private static ProxyEntry selectActiveUseProxy(ItemStack host) {
        return selectActiveUseProxy(host, false);
    }

    @javax.annotation.Nullable
    private static ProxyEntry selectActiveUseProxy(ItemStack host, boolean trackCaps) {
        if (!hasGraftedAirUse(host)) return null;
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host, trackCaps);
        if (entries.isEmpty()) {
            return null;
        }
        if (StackData.hasTag(host) && StackData.getTag(host).contains(TAG_ACTIVE_PROXY_IDX, Tag.TAG_INT)) {
            int activeIdx = StackData.getTag(host).getInt(TAG_ACTIVE_PROXY_IDX);
            for (ProxyEntry pe : entries) {
                if (pe.traitIndex == activeIdx && airUse(pe.proxy.getItem())) {
                    return pe;
                }
            }
        }
        beginItemProxy();
        try {
            for (ProxyEntry pe : entries) {
                try {
                    if (airUse(pe.proxy.getItem()) && pe.proxy.getUseDuration(null) > 0) {
                        return pe;
                    }
                } catch (Throwable t) {
                    warnProxyErrorOnce("selectActiveUseProxy", pe.proxy, t);
                }
            }
        } finally {
            endItemProxy();
        }
        return null;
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
                ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(proxyItem);
                CompoundTag full = new CompoundTag();
                full.putString("id", rl != null ? rl.toString() : "minecraft:air");
                full.putByte("Count", (byte) 1);
                if (!clean.isEmpty()) {
                    full.put("tag", clean);
                }
                full.put("ForgeCaps", srcCaps.copy());
                return StackData.load(full);
            }
            pTag.remove("source_item_caps");
        }
        ItemStack proxy = new ItemStack(proxyItem);
        if (!clean.isEmpty() && !PowerComponents.restore(proxy, clean)) return ItemStack.EMPTY;
        return proxy;
    }

    private static void persistEntryProxyNbtBack(CompoundTag entryTag, ItemStack proxy,
                                                 @javax.annotation.Nullable CompoundTag beforeTag,
                                                 @javax.annotation.Nullable CompoundTag beforeCaps) {
        CompoundTag pTag = entryTag.getCompound("paperTag");
        CompoundTag afterTag = PowerComponents.snapshot(proxy);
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

    private static void settleProxy(ItemStack host, ProxyEntry pe, ItemStack result, boolean consumed,
                                    Level level, LivingEntity user) {
        if (level.isClientSide) return;
        if (consumed || (result.isEmpty() && !(user instanceof Player p && p.getAbilities().instabuild))) {
            discardConsumedPower(host, pe.entryTag);
        } else {
            persistEntryProxyNbtBack(pe.entryTag, result, pe.beforeTag, pe.beforeCaps);
            if (user instanceof Player p && !result.isEmpty()) {
                ItemPowerActivation.rememberCooldown(p, result.getItem(), pe.entryTag.getCompound("paperTag"));
            }
        }
    }

    static void discardConsumedPower(ItemStack host, CompoundTag entry) {
        ListTag traits = getGraftedTraitsTag(host);
        for (int i = 0; i < traits.size(); i++) {
            if (traits.getCompound(i) != entry) continue;
            traits.remove(i);
            RightClickBinding.prune(host);
            if (traits.isEmpty()) StackData.getOrCreateTag(host).remove(TAG_GRAFTED_TRAITS);
            if (hasActiveProxyUse(host)) {
                int active = StackData.getTag(host).getInt(TAG_ACTIVE_PROXY_IDX);
                if (active == i) StackData.getOrCreateTag(host).remove(TAG_ACTIVE_PROXY_IDX);
                else if (active > i) StackData.getOrCreateTag(host).putInt(TAG_ACTIVE_PROXY_IDX,active-1);
            }
            StackData.getOrCreateTag(host).remove(TAG_PROXY_CYCLE_IDX);
            return;
        }
    }

    private static void removeFirstWorldRuleTrait(ItemStack host, String worldKey) {
        if (host == null || host.isEmpty() || !StackData.hasTag(host)) {
            return;
        }
        CompoundTag root = StackData.getTag(host);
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
        if (hostStack == null || hostStack.isEmpty() || !StackData.hasTag(hostStack)) {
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
        beginItemProxy();
        try {
            return pe.proxy.getUseAnimation();
        } catch (Throwable t) {
            warnProxyErrorOnce("getGraftedProxyUseAnim", pe.proxy, t);
            return UseAnim.NONE;
        } finally {
            endItemProxy();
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
        beginItemProxy();
        try {
            return Math.max(0, pe.proxy.getUseDuration(null));
        } catch (Throwable t) {
            warnProxyErrorOnce("getGraftedProxyUseDuration", pe.proxy, t);
            return 0;
        } finally {
            endItemProxy();
        }
    }

    public static InteractionResultHolder<ItemStack> executeGraftedUse(Level level, Player player,
                                                                       InteractionHand hand, ItemStack host) {
        return executeGraftedUse(level,player,hand,host,null);
    }

    static InteractionResultHolder<ItemStack> executeGraftedUse(Level level,Player player,
                                                                 InteractionHand hand,ItemStack host,String key) {
        if (IN_ITEM_POWER_PROXY.get() || player == null || !hasGraftedAirUse(host)) {
            return InteractionResultHolder.pass(host);
        }
        if (level instanceof ServerLevel server && HeldItemPower.busy(server, player)) {
            return InteractionResultHolder.consume(host);
        }
        java.util.List<ProxyEntry> entries = collectGraftedProxyEntries(host);
        if (entries.isEmpty()) {
            return InteractionResultHolder.pass(host);
        }
        boolean swapped = player.getItemInHand(hand) == host;
        for (ProxyEntry pe : entries) {
            if (key!=null && !key.equals(pe.entryTag.getString("keyId"))) continue;
            Item origProxyItem = pe.proxy.getItem();
            if (!airUse(origProxyItem)) continue;
            if (player.getCooldowns().isOnCooldown(origProxyItem)
                    || player.level().getGameTime() < pe.entryTag.getCompound("paperTag").getLong(ItemPowerActivation.READY)) {
                continue;
            }
            InteractionResult result = InteractionResult.PASS;
            boolean startedUsing = false;
            boolean consumedProxy = false;
            ItemStack nbtSource = pe.proxy;
            beginItemProxy();
            var cooldown = CooldownTransfer.watch(pe.proxy);
            try (cooldown) {
                if (swapped) {
                    player.setItemInHand(hand, pe.proxy);
                }
                InteractionResultHolder<ItemStack> res;
                // A real armor override may delegate to super.use. Present the same
                // proxy to the vanilla slot comparison so that fallback cannot equip
                // a copy of the source or clear the player's existing armor.
                try (var armor = origProxyItem instanceof ArmorItem piece
                        ? BorrowedEquipment.open(player,BorrowedEquipment.index(player,piece.getEquipmentSlot()),pe.proxy)
                        : null) {
                    try (var report=ObservedItemUse.watch(player,host,pe.proxy,ObservedItemUse.Trigger.USE,hand,null,null)) {
                        res = pe.proxy.use(level, player, hand);
                        if (report!=null && res!=null) report.complete(res.getResult(),res.getObject());
                    }
                }
                if (res != null) {
                    result = res.getResult();
                    ItemStack resStack = res.getObject();
                    if (resStack != null && !resStack.isEmpty() && resStack != pe.proxy && resStack.getItem() == origProxyItem) {
                        nbtSource = resStack;
                    }
                    if (!level.isClientSide && !player.getAbilities().instabuild
                            && (resStack == null || resStack.isEmpty() || resStack.getItem() != origProxyItem
                            || (swapped && !player.getItemInHand(hand).is(origProxyItem)))) {
                        consumedProxy = true;
                    }
                }
                startedUsing = player.isUsingItem() && player.getUseItem() == pe.proxy;
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedUse", pe.proxy, t);
            } finally {
                settleProxy(host, pe, nbtSource, consumedProxy, level, player);
                if (swapped) {
                    player.setItemInHand(hand, host);
                }
                endItemProxy();
            }
            if (consumedProxy && startedUsing) player.stopUsingItem();
            // Some powers signal success only by starting a cooldown, even when that cooldown was cut.
            if (result == InteractionResult.PASS && (consumedProxy || cooldown.blocked()
                    || player.getCooldowns().isOnCooldown(origProxyItem))) {
                result = InteractionResult.CONSUME;
            }
            if (startedUsing && !consumedProxy) {
                clearActiveGraftedFoodUse(player);
                StackData.getOrCreateTag(host).putInt(TAG_ACTIVE_PROXY_IDX, pe.traitIndex);
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                BorrowedUseAccess.substitute(player, pe.proxy, host);
                return new InteractionResultHolder<>(result, host);
            }
            if (result.consumesAction()) {
                advanceProxyCycle(host, pe.cyclePos, entries.size());
                if (!level.isClientSide && !cooldown.blocked() && !player.getCooldowns().isOnCooldown(origProxyItem)) {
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
        if (StackData.hasTag(host)) {
            StackData.getOrCreateTag(host).remove(TAG_ACTIVE_PROXY_IDX);
        }
        if (pe == null) {
            return host;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        Item origProxyItem = pe.proxy.getItem();
        boolean consumedProxy = false;
        ItemStack nbtSource = pe.proxy;
        ItemStack remainder = ItemStack.EMPTY;
        boolean ate = false;
        beginItemProxy();
        try (var cooldown = CooldownTransfer.watch(pe.proxy)) {
            if (swapped) {
                entity.setItemInHand(hand, pe.proxy);
            }
            BorrowedUseAccess.substitute(entity, host, pe.proxy);
            boolean consumedMeal = FoodEffectTransfer.consumable(pe.proxy);
            ItemStack finished;
            try (var report=ObservedItemUse.watch(entity,host,pe.proxy,
                    ObservedItemUse.Trigger.FINISH,hand,null,null,0)) {
                finished=pe.proxy.finishUsingItem(level, entity);
                if (report!=null && finished!=null) report.complete(null,finished);
            }
            if (consumedMeal && !level.isClientSide) {
                ate = true;
                if (finished != null && !finished.isEmpty() && !finished.is(origProxyItem)) remainder = finished.copy();
            }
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
            if (!level.isClientSide && entity instanceof Player p && !cooldown.blocked()
                    && !p.getCooldowns().isOnCooldown(origProxyItem)) {
                p.getCooldowns().addCooldown(origProxyItem, consumedProxy ? 15 : 12);
            }
        } catch (Throwable t) {
            warnProxyErrorOnce("executeGraftedFinishUsing", pe.proxy, t);
        } finally {
            BorrowedUseAccess.substitute(entity, pe.proxy, host);
            settleProxy(host, pe, nbtSource, consumedProxy, level, entity);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            endItemProxy();
        }
        // Restore the occupied equipment slot before inserting a returned bowl or bottle.
        if (ate) {
            if (!remainder.isEmpty() && consumedProxy && entity instanceof Player player
                    && !player.getInventory().add(remainder)) player.drop(remainder,false);
            applyAllGraftedEffectsOnConsume(level,entity,host);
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
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)
                || !StackData.getTag(stack).contains(TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            return builder.build();
        }
        ListTag list = StackData.getTag(stack).getList(TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        String eventSlot = slot.getName();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String s = entry.getString("slot");
            if (!matchesGraftedAttrSlot(s, slot)) {
                continue;
            }
            ResourceLocation attrRl = ResourceLocation.tryParse(entry.getString("attr"));
            Attribute attr = attrRl != null ? net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(attrRl) : null;
            if (attr == null) {
                continue;
            }
            double amt = entry.getDouble("amount");
            int opVal = entry.getInt("op");
            AttributeModifier.Operation op = AttributeModifier.Operation.BY_ID.apply(Math.max(0, Math.min(2, opVal)));
            UUID uuid = UUID.nameUUIDFromBytes(("abovethememe:item_graft_" + i + "_" + attrRl + "_" + eventSlot).getBytes(StandardCharsets.UTF_8));
            builder.put(attr, Port.modifier(uuid, "Grafted Concept Attribute", amt, op));
        }
        return builder.build();
    }

    public static InteractionResult executeGraftedUseOn(UseOnContext ctx, ItemStack host) {
        return graftedBlockAction(ctx, host, false);
    }

    public static InteractionResult executeGraftedUseFirst(UseOnContext ctx, ItemStack host) {
        return graftedBlockAction(ctx, host, true);
    }

    private static InteractionResult graftedBlockAction(UseOnContext ctx, ItemStack host, boolean first) {
        if (IN_ITEM_POWER_PROXY.get() || ctx == null || ctx.getPlayer() == null || host.getCount() != 1)
            return InteractionResult.PASS;
        var entries = collectGraftedProxyEntries(host);
        Player player = ctx.getPlayer();
        InteractionHand hand = ctx.getHand();
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : 40;
        for (ProxyEntry pe : entries) {
            Item source = pe.proxy.getItem();
            if (!(first ? ItemCallbacks.firstUse(source) : ItemCallbacks.useOn(source))) continue;
            if (player.getCooldowns().isOnCooldown(source) || player.level().getGameTime()
                    < pe.entryTag.getCompound("paperTag").getLong(ItemPowerActivation.READY)) continue;
            boolean tool = ItemCallbacks.tool(source);
            if (tool && !toolUsable(pe.proxy)) continue;
            boolean consumed = false;
            ItemStack result = pe.proxy;
            InteractionResult action = InteractionResult.PASS;
            beginItemProxy();
            try (var equipment = BorrowedEquipment.open(player, slot, pe.proxy);
                 var cooldown = CooldownTransfer.watch(pe.proxy)) {
                // The context captures its stack in its constructor. Construct inside the
                // virtual slot so the tool, its Forge events and the player see one stack.
                var hit = new BlockHitResult(ctx.getClickLocation(),ctx.getClickedFace(),ctx.getClickedPos(),ctx.isInside());
                var use = new UseOnContext(player,hand,hit);
                try (var report=ObservedItemUse.watch(player,host,pe.proxy,
                        first ? ObservedItemUse.Trigger.FIRST : ObservedItemUse.Trigger.BLOCK,hand,use,null)) {
                    action = first ? pe.proxy.onItemUseFirst(use) : pe.proxy.useOn(use);
                    if (report!=null) report.complete(action,equipment.result());
                }
                ItemStack after = equipment.result();
                boolean replaced = after.isEmpty() || !after.is(source);
                if (!replaced) result = after;
                if (!ctx.getLevel().isClientSide && action.consumesAction()) {
                    consumed = !player.getAbilities().instabuild && (replaced || tool && !toolUsable(result));
                    // Preserve custom item cooldowns. Ordinary tools such as vanilla axes
                    // and hoes can operate on consecutive blocks without an extra delay.
                    if (!tool && (!first || consumed) && !cooldown.blocked() && !player.getCooldowns().isOnCooldown(source))
                        player.getCooldowns().addCooldown(source, consumed ? 15 : 12);
                }
            } catch (RuntimeException | LinkageError incompatible) {
                warnProxyErrorOnce(first ? "executeGraftedUseFirst" : "executeGraftedUseOn", pe.proxy, incompatible);
            } finally {
                try {
                    settleProxy(host, pe, result, consumed, ctx.getLevel(), player);
                } finally {
                    endItemProxy();
                }
            }
            if (action.consumesAction()) {
                if (!consumed) advanceProxyCycle(host, pe.cyclePos, entries.size());
                return action;
            }
            if (tool && action == InteractionResult.FAIL) return action;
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
            if (!ItemCallbacks.interact(origProxyItem)) continue;
            if (player.getCooldowns().isOnCooldown(origProxyItem)
                    || player.level().getGameTime() < pe.entryTag.getCompound("paperTag").getLong(ItemPowerActivation.READY)) {
                continue;
            }
            boolean consumedProxy = false;
            InteractionResult res = InteractionResult.PASS;
            beginItemProxy();
            try (var cooldown = CooldownTransfer.watch(pe.proxy)) {
                if (swapped) {
                    player.setItemInHand(hand, pe.proxy);
                }
                try (var report=ObservedItemUse.watch(player,host,pe.proxy,ObservedItemUse.Trigger.ENTITY,hand,null,target)) {
                    res = pe.proxy.interactLivingEntity(player, target, hand);
                    if (report!=null) report.complete(res,pe.proxy);
                }
                ItemStack heldAfter = player.getItemInHand(hand);
                if (!player.level().isClientSide && !player.getAbilities().instabuild && res.consumesAction()
                        && (pe.proxy.isEmpty() || pe.proxy.getItem() != origProxyItem || pe.proxy.getCount() < 1
                        || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                    consumedProxy = true;
                }
                if (!player.level().isClientSide && consumedProxy && !cooldown.blocked()
                        && !player.getCooldowns().isOnCooldown(origProxyItem)) {
                    player.getCooldowns().addCooldown(origProxyItem, 15);
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedInteractLiving", pe.proxy, t);
                res = InteractionResult.PASS;
            } finally {
                settleProxy(host, pe, pe.proxy, consumedProxy, player.level(), player);
                if (swapped) {
                    player.setItemInHand(hand, host);
                }
                endItemProxy();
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
        if (host != null && StackData.hasTag(host)) {
            StackData.getOrCreateTag(host).remove(TAG_ACTIVE_PROXY_IDX);
        }
        if (pe == null) {
            return;
        }
        InteractionHand hand = entity.getUsedItemHand();
        boolean swapped = entity.getItemInHand(hand) == host;
        Item origProxyItem = pe.proxy.getItem();
        boolean consumedProxy = false;
        beginItemProxy();
        try (var cooldown = CooldownTransfer.watch(pe.proxy)) {
            if (swapped) {
                entity.setItemInHand(hand, pe.proxy);
            }
            BorrowedUseAccess.substitute(entity, host, pe.proxy);
            try (var report=ObservedItemUse.watch(entity,host,pe.proxy,
                    ObservedItemUse.Trigger.RELEASE,hand,null,null,timeLeft)) {
                pe.proxy.releaseUsing(level, entity, timeLeft);
                if (report!=null) report.complete(null,pe.proxy);
            }
            ItemStack heldAfter = entity.getItemInHand(hand);
            if (!level.isClientSide && !(entity instanceof Player p && p.getAbilities().instabuild)
                    && (pe.proxy.isEmpty() || pe.proxy.getItem() != origProxyItem || pe.proxy.getCount() < 1
                    || (swapped && (heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem || heldAfter.getCount() < 1)))) {
                consumedProxy = true;
            }
            if (!level.isClientSide && consumedProxy && entity instanceof Player p && !cooldown.blocked()
                    && !p.getCooldowns().isOnCooldown(origProxyItem)) {
                p.getCooldowns().addCooldown(origProxyItem, 15);
            }
        } catch (Throwable t) {
            warnProxyErrorOnce("executeGraftedReleaseUsing", pe.proxy, t);
        } finally {
            BorrowedUseAccess.substitute(entity, pe.proxy, host);
            settleProxy(host, pe, pe.proxy, consumedProxy, level, entity);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            endItemProxy();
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
        beginItemProxy();
        try {
            if (swapped) {
                entity.setItemInHand(hand, pe.proxy);
            }
            BorrowedUseAccess.substitute(entity, host, pe.proxy);
            pe.proxy.onUseTick(level, entity, remainingTicks);
        } catch (Throwable t) {
            warnProxyErrorOnce("executeGraftedUseTick", pe.proxy, t);
        } finally {
            BorrowedUseAccess.substitute(entity, pe.proxy, host);
            settleProxy(host, pe, pe.proxy, false, level, entity);
            if (swapped) {
                entity.setItemInHand(hand, host);
            }
            endItemProxy();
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
            beginItemProxy();
            try {
                if (swapped) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, pe.proxy);
                }
                if (UseEmissions.borrowedLeft(pe.proxy,player,target)) {
                    canceled = true;
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedLeftClickEntity", pe.proxy, t);
            } finally {
                settleProxy(host, pe, pe.proxy, false, player.level(), player);
                if (swapped) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, host);
                }
                endItemProxy();
            }
        }
        return canceled;
    }

    /** Physical hand grants win over learned / nearby copies of the same source.
     * Cutting a host's native callback has no bearing on the papers grafted onto it. */
    public static boolean hasHeldSource(LivingEntity owner, Item source) {
        return hasHeldSource(owner,source,false);
    }

    static boolean hasHeldSource(LivingEntity owner,Item source,boolean hit) {
        if (owner == null || source == null) return false;
        ItemStack hand = owner.getMainHandItem();
        if (hand.getCount() != 1 || !StackData.hasTag(hand) || !StackData.getTag(hand).contains(TAG_GRAFTED_TRAITS)) return false;
        ListTag grafts = getGraftedTraitsTag(hand);
        for (int i=0; i<grafts.size(); ++i) {
            var entry = grafts.getCompound(i);
            if (entry.getString("keyId").startsWith("item_power:")
                    && ItemPowerActivation.source(entry.getCompound("paperTag")) == source
                    && (!hit || !ToolRatings.Part.HIT.missing(entry.getCompound("paperTag"),false))) return true;
        }
        return false;
    }

    private static final EquipmentSlot[] EQUIPMENT = EquipmentSlot.values();

    /** Mobs have no Inventory.tick. Only run the attached source, not the native
     * item that is normally inert on a mob. A modded holder may also invoke the
     * vanilla entrypoint itself, which is covered by the same per-tick stamp. */
    public static void tickNonPlayerGear(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity owner = Port.living(event);
        if (owner instanceof Player || !owner.isAlive() || owner.isRemoved() || owner.isSpectator()
                || IN_ITEM_POWER_PROXY.get()) return;
        for (EquipmentSlot slot : EQUIPMENT) {
            ItemStack host = owner.getItemBySlot(slot);
            if (!host.isEmpty() && StackData.hasTag(host) && StackData.getTag(host).contains(TAG_GRAFTED_TRAITS)) {
                executeGraftedInventoryTick(owner.level(),owner,host,BorrowedEquipment.index(owner,slot),
                        slot == EquipmentSlot.MAINHAND);
            }
        }
    }

    /** Players have their own ItemStack.hurtEnemy dispatch. Mobs use Item.hurtEnemy
     * on confirmed direct melee damage and retain their real living identity. */
    public static void hitWithNonPlayerGear(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        var source = event.getSource();
        if (event.getNewDamage() <= 0 || IN_ITEM_POWER_PROXY.get()
                || !(source.getEntity() instanceof LivingEntity owner) || owner instanceof Player
                || !(owner.level() instanceof ServerLevel) || owner == event.getEntity()
                || source.getDirectEntity() != owner || !owner.isAlive()
                || !(source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK)
                || source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO))) return;
        ItemStack hand = owner.getMainHandItem();
        if (!hand.isEmpty() && StackData.hasTag(hand) && StackData.getTag(hand).contains(TAG_GRAFTED_TRAITS))
            executeGraftedHurtEnemy(event.getEntity(),owner,hand);
    }

    public static void executeGraftedHurtEnemy(LivingEntity target, LivingEntity attacker, ItemStack host) {
        if (IN_ITEM_POWER_PROXY.get() || attacker == null || target == null || host.getCount() != 1) return;
        dispatchGraftedCallbacks(attacker.level(),attacker,host,BorrowedEquipment.index(attacker,EquipmentSlot.MAINHAND),
                true,target);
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
            beginItemProxy();
            try {
                if (swapped) {
                    entity.setItemInHand(hand, pe.proxy);
                }
                if (ToolWorkHooks.borrowedSwing(pe.proxy,entity,hand==null ? InteractionHand.MAIN_HAND : hand)) {
                    swung = true;
                }
            } catch (Throwable t) {
                warnProxyErrorOnce("executeGraftedEntitySwing", pe.proxy, t);
            } finally {
                settleProxy(host, pe, pe.proxy, false, entity.level(), entity);
                if (swapped) {
                    entity.setItemInHand(hand, host);
                }
                endItemProxy();
            }
        }
        return swung;
    }

    private static boolean toolUsable(ItemStack tool) {
        return !tool.isEmpty() && (!tool.isDamageableItem() || tool.getDamageValue() < tool.getMaxDamage());
    }

    public static boolean executeGraftedCanPerformAction(ItemStack host, ItemAbility toolAction) {
        if (host.getCount() != 1 || !StackData.hasTag(host) || !StackData.getTag(host).contains(TAG_GRAFTED_TRAITS)
                || isInItemPowerProxy()) return false;
        var traits = getGraftedTraitsTag(host);
        beginItemProxy();
        try {
            for (int i=0; i<Math.min(64,traits.size()); ++i) {
                var entry = traits.getCompound(i);
                try {
                    Item source = ItemPowerActivation.source(entry.getCompound("paperTag"));
                    if (source == null || !ItemCallbacks.mining(source)) continue;
                    var tool = buildProxyFromTraitEntry(entry);
                    if (toolUsable(tool) && tool.canPerformAction(toolAction)) return true;
                } catch (RuntimeException | LinkageError incompatible) {
                    warnProxyErrorOnce("canPerformAction", host, incompatible);
                }
            }
        } finally {
            endItemProxy();
        }
        return false;
    }

    private static boolean hasToolTrigger(ItemStack tool) {
        if (tool.isEmpty() || ItemMechanicInspector.isSpecialSevered(tool)) return false;
        var item = tool.getItem();
        return ItemCallbacks.startBreak(item) || ItemCallbacks.mine(item) && !ItemCallbacks.hasMiningRatings(item);
    }

    /** Rank a single complete tool. Taking the fastest speed and strongest tier separately
     * would combine e.g. a gold pick's speed with a diamond pick's obsidian harvest. */
    public static boolean betterTool(ItemStack candidate, ItemStack previous, BlockState state) {
        if (!toolUsable(candidate) || !ItemCallbacks.tool(candidate.getItem())) return false;
        // Selection below already suppresses proxy recursion, so it compares against
        // the physical stack. A separate loan is compared against the winning graft.
        if (!isInItemPowerProxy() && StackData.hasTag(previous)) {
            var graft = graftedTool(previous, state);
            if (!graft.isEmpty()) previous = graft;
        }
        float speed = candidate.getDestroySpeed(state);
        if (!Float.isFinite(speed) || speed < 0) return false;
        if (state.requiresCorrectToolForDrops()) {
            boolean correct = candidate.isCorrectToolForDrops(state);
            if (correct != previous.isCorrectToolForDrops(state)) return correct;
        }
        float current = previous.isEmpty() ? 1F : previous.getDestroySpeed(state);
        if (speed != current) return speed > current;
        // Equal-rated tools do not cost durability on unrelated blocks. A veto or
        // a callback-only tool can still matter on blocks without a speed bonus.
        return hasToolTrigger(candidate) && !hasToolTrigger(previous);
    }

    private record ToolChoice(CompoundTag entry, ItemStack proxy) {}

    @Nullable
    private static ToolChoice selectGraftedTool(ItemStack host, BlockState state) {
        if (host.getCount() != 1 || !StackData.hasTag(host) || !StackData.getTag(host).contains(TAG_GRAFTED_TRAITS)
                || isInItemPowerProxy() || state.isAir()) return null;
        var traits = getGraftedTraitsTag(host);
        ToolChoice choice = null;
        beginItemProxy();
        try {
            // Preserve insertion order, independently of the right-click action cursor.
            for (int i=0; i<Math.min(64,traits.size()); ++i) {
                var entry = traits.getCompound(i);
                var paper = entry.getCompound("paperTag");
                try {
                    Item source = ItemPowerActivation.source(paper);
                    if (source == null || !ItemCallbacks.tool(source) || ItemPowerActivation.inUse(paper)) continue;
                    ItemStack tool = buildProxyFromTraitEntry(entry);
                    if (betterTool(tool, choice == null ? host : choice.proxy, state)) {
                        choice = new ToolChoice(entry, tool);
                    }
                } catch (RuntimeException | LinkageError incompatible) {
                    warnProxyErrorOnce("selectGraftedTool", host, incompatible);
                }
            }
            return choice;
        } finally {
            endItemProxy();
        }
    }

    /** Isolated source snapshot for read-only speed, loot and harvest checks. */
    public static ItemStack graftedTool(ItemStack host, BlockState state) {
        var choice = selectGraftedTool(host, state);
        return choice == null ? ItemStack.EMPTY : choice.proxy;
    }

    public static float executeGraftedGetDestroySpeed(ItemStack host, BlockState state) {
        var tool = graftedTool(host, state);
        return tool.isEmpty() ? 1F : tool.getDestroySpeed(state);
    }

    public static boolean executeGraftedIsCorrectToolForDrops(ItemStack host, BlockState state) {
        var tool = graftedTool(host, state);
        return !tool.isEmpty() && tool.isCorrectToolForDrops(state);
    }

    /** Null delegates to the host. True vetoes destruction on both prediction and server. */
    @Nullable
    public static Boolean executeGraftedStartBreak(ItemStack host, BlockPos pos, Player player) {
        if (!StackData.hasTag(host) || !StackData.getTag(host).contains(TAG_GRAFTED_TRAITS) || isInItemPowerProxy()) return null;
        var level = player.level();
        var state = level.getBlockState(pos);
        var choice = selectGraftedTool(host, state);
        if (choice == null || !ItemCallbacks.startBreak(choice.proxy.getItem())) return null;
        return invokeTool(choice, host, player, level, pos, state, true);
    }

    /** True means one borrowed tool already handled the dig, suppressing host wear. */
    public static boolean executeGraftedMineBlock(Level level, BlockState state, BlockPos pos, Player player, ItemStack host) {
        var choice = selectGraftedTool(host, state);
        if (choice == null) return false;
        if (ItemCallbacks.mine(choice.proxy.getItem())) invokeTool(choice, host, player, level, pos, state, false);
        return true;
    }

    private static boolean invokeTool(ToolChoice choice, ItemStack host, Player player, Level level,
                                      BlockPos pos, BlockState state, boolean start) {
        var paper = choice.entry.getCompound("paperTag");
        boolean channel = level instanceof ServerLevel server && HeldItemPower.channels(server, player, paper);
        var proxy = channel ? HeldItemPower.channelItem((ServerLevel)level, player, paper) : choice.proxy;
        if (!toolUsable(proxy) || !proxy.is(choice.proxy.getItem())) return false;
        Item source = proxy.getItem();
        var beforeTag = level.isClientSide ? null : PowerComponents.snapshot(proxy);
        var beforeCaps = level.isClientSide ? null : extractProxyCaps(proxy);
        if (!ItemPowerActivation.enterCallback(paper)) return false;
        IN_ITEM_POWER_PROXY.set(true);
        var hand = BorrowedEquipment.open(player, player.getInventory().selected, proxy);
        try (hand) {
            if (start) return !UseEmissions.gesture(proxy,player,UseEmissions.Gesture.CHECK,null,pos,
                    ()->proxy.getItem().canAttackBlock(player.level().getBlockState(pos),player.level(),pos,player));
            ToolCargo.mine(proxy,level,state,pos,player);
        } catch (RuntimeException | LinkageError incompatible) {
            warnProxyErrorOnce(start ? "onBlockStartBreak" : "mineBlock", proxy, incompatible);
        } finally {
            try {
                if (!level.isClientSide) {
                    var result = hand.result();
                    if (!toolUsable(result) || !result.is(source)) {
                        discardConsumedPower(host, choice.entry);
                    } else {
                        if (channel && result != proxy) StackData.deserializeNBT(proxy, StackData.serializeNBT(result));
                        persistEntryProxyNbtBack(choice.entry, result, beforeTag, beforeCaps);
                        ItemPowerActivation.rememberCooldown(player, source, paper);
                    }
                }
            } finally {
                IN_ITEM_POWER_PROXY.remove();
                ItemPowerActivation.leaveCallback();
            }
        }
        return false;
    }

    // Forge normally delegates to ItemStack.inventoryTick, but mods may call either
    // entrypoint directly. Keep one stamp per actual stack, never a persistent NBT field.
    private static final class TickMark {
        long time;
        int age;
        int owner;
    }

    private static final ThreadLocal<java.util.WeakHashMap<ItemStack,TickMark>> PASSIVE_TICKS =
            ThreadLocal.withInitial(java.util.WeakHashMap::new);

    public static void executeGraftedInventoryTick(Level level, Entity entity, ItemStack host, int slot, boolean selected) {
        if (level == null || entity == null || host == null || host.isEmpty() || !StackData.hasTag(host)
                || IN_ITEM_POWER_PROXY.get() || host.getCount() != 1) return;
        ListTag grafts = getGraftedTraitsTag(host);
        if (grafts.isEmpty()) return;
        var marks = PASSIVE_TICKS.get();
        var mark = marks.get(host);
        if (mark != null && mark.time == level.getGameTime() && mark.owner == entity.getId()
                && mark.age == entity.tickCount) return;
        if (mark == null) marks.put(host,mark = new TickMark());
        mark.time = level.getGameTime();
        mark.age = entity.tickCount;
        mark.owner = entity.getId();

        dispatchGraftedCallbacks(level,entity,host,slot,selected,null);
    }

    private static void dispatchGraftedCallbacks(Level level, Entity owner, ItemStack host, int slot, boolean selected,
                                                   @Nullable LivingEntity target) {
        var grafts = getGraftedTraitsTag(host);
        var unique = grafts.size() > 1 ? new java.util.HashSet<Item>() : null;
        int i = 0;
        for (int left = Math.min(64,grafts.size()); left > 0 && i < grafts.size(); --left) {
            CompoundTag entry = grafts.getCompound(i);
            try {
                if (entry.getString("keyId").startsWith("item_power:")) {
                    var paper = entry.getCompound("paperTag");
                    var source = ItemPowerActivation.source(paper);
                    if (source != null && !ItemPowerActivation.inUse(paper)
                            && (target==null || !ToolRatings.Part.HIT.missing(paper,false))
                            && (unique == null || unique.add(source)))
                        runGraftedCallback(level,owner,host,entry,paper,source,slot,selected,target);
                }
            } catch (RuntimeException | LinkageError error) {
                warnProxyErrorOnce("graftedCallback",host,error);
            }
            // A source can expire while ticking. The next paper then occupies the same index.
            if (i < grafts.size() && grafts.getCompound(i) == entry) ++i;
        }
    }

    private static void runGraftedCallback(Level level, Entity owner, ItemStack host, CompoundTag entry,
                                            CompoundTag paper, Item item, int slot, boolean selected,
                                            @Nullable LivingEntity target) {
        if (target == null) {
            boolean armor = owner instanceof Player && (selected || (slot >= 36 && slot <= 40));
            if (!ItemCallbacks.inventory(item) && !(armor && ItemCallbacks.armor(item))) return;
        } else if (!ItemCallbacks.hit(item)) return;
        boolean channel = level instanceof ServerLevel sl && HeldItemPower.channels(sl,owner,paper);
        ItemStack proxy = channel ? HeldItemPower.channelItem((ServerLevel)level,owner,paper) : buildProxyFromTraitEntry(entry);
        if (proxy.isEmpty() || !proxy.is(item)) return;
        CompoundTag before = level.isClientSide ? null : PowerComponents.snapshot(proxy);
        CompoundTag caps = level.isClientSide ? null : extractProxyCaps(proxy);
        ItemStack result = proxy;
        if (!ItemPowerActivation.enterCallback(paper)) return;
        IN_ITEM_POWER_PROXY.set(true);
        try {
            if (target != null && owner instanceof LivingEntity attacker) {
                try (var hand = BorrowedEquipment.open(attacker,slot,proxy)) {
                    ToolWorkHooks.wholeHit(proxy,target,attacker);
                    result = hand.result();
                }
            } else if (owner instanceof LivingEntity user) result = ItemGraftTick.run(level,user,proxy,slot,selected);
            else proxy.inventoryTick(level,owner,slot,selected);
        } catch (RuntimeException | LinkageError error) {
            warnProxyErrorOnce(target == null ? "inventoryTick" : "hurtEnemy",proxy,error);
        } finally {
            try {
                if (!level.isClientSide) {
                    if (result.isEmpty() || !result.is(item)
                            || (result.isDamageableItem() && result.getDamageValue() >= result.getMaxDamage())) {
                        discardConsumedPower(host,entry);
                    } else {
                        if (channel && result != proxy) StackData.deserializeNBT(proxy, StackData.serializeNBT(result));
                        persistEntryProxyNbtBack(entry,result,before,caps);
                        if (owner instanceof Player user) ItemPowerActivation.rememberCooldown(user,item,paper);
                    }
                }
            } finally {
                IN_ITEM_POWER_PROXY.remove();
                ItemPowerActivation.leaveCallback();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemAttributeModifiers(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !StackData.hasTag(stack)) {
            return;
        }
        CompoundTag tag = StackData.getTag(stack);
        for (EquipmentSlot eventPart : EquipmentSlot.values()) {
        String eventSlot = eventPart.getName();
        if (tag.contains(ItemMechanicInspector.TAG_SEVERED_ATTRS, Tag.TAG_LIST)) {
            ListTag severedList = tag.getList(ItemMechanicInspector.TAG_SEVERED_ATTRS, Tag.TAG_STRING);
            for (int i = 0; i < severedList.size(); i++) {
                String entry = severedList.getString(i);
                String[] parts = entry.split("\\|");
                if (parts.length < 2 || !parts[0].equals(eventSlot)) {
                    continue;
                }
                ResourceLocation rl = ResourceLocation.tryParse(parts[1]);
                Attribute attr = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(rl) : null;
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
                    removeSlot(event,attr,eventPart,opVal);
                } else {
                    removeSlot(event,attr,eventPart,-1);
                }
            }
        }
        if (!tag.contains(TAG_GRAFTED_ATTRS, Tag.TAG_LIST)) {
            continue;
        }
        ListTag list = tag.getList(TAG_GRAFTED_ATTRS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String slot = entry.getString("slot");
            if (!matchesGraftedAttrSlot(slot, eventPart)) {
                continue;
            }
            ResourceLocation attrRl = ResourceLocation.tryParse(entry.getString("attr"));
            Attribute attr = attrRl != null ? net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(attrRl) : null;
            if (attr == null) {
                continue;
            }
            double amt = entry.getDouble("amount");
            int opVal = entry.getInt("op");
            AttributeModifier.Operation op = AttributeModifier.Operation.BY_ID.apply(Math.max(0, Math.min(2, opVal)));
            UUID uuid = UUID.nameUUIDFromBytes(("abovethememe:item_graft_" + i + "_" + attrRl + "_" + eventSlot).getBytes(StandardCharsets.UTF_8));
            event.addModifier(Port.attribute(attr), Port.modifier(uuid, "Grafted Concept Attribute", amt, op),
                    net.minecraft.world.entity.EquipmentSlotGroup.bySlot(eventPart));
        }
        }
    }

    private static void removeSlot(ItemAttributeModifierEvent event,Attribute attr, EquipmentSlot slot,int operation) {
        for(var entry : List.copyOf(event.getModifiers())) {
            if(entry.attribute().value()!=attr || !entry.slot().test(slot)
                    || operation>=0 && entry.modifier().operation().id()!=operation) continue;
            event.removeModifier(entry.attribute(),entry.modifier().id());
            for(var other : EquipmentSlot.values()) {
                if(other==slot || !entry.slot().test(other)) continue;
                var mod = entry.modifier();
                var split = new AttributeModifier(mod.id().withSuffix("/"+other.getName()),mod.amount(),mod.operation());
                event.addModifier(entry.attribute(),split,net.minecraft.world.entity.EquipmentSlotGroup.bySlot(other));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !StackData.hasTag(stack)) {
            return;
        }
        CompoundTag tag = StackData.getTag(stack);
        Player player = event.getEntity();

        // Use the portable menu before food, projectiles, skills or the host item consume this click.
        CompoundTag uiPaperTag = getGraftedBlockUiPaperTag(stack);
        var traitMenu = uiPaperTag == null && tag.contains(TAG_GRAFTED_TRAITS, Tag.TAG_LIST)
                ? BlockUiGraftManager.menuTrait(stack) : null;
        boolean openMenu = !player.isShiftKeyDown() && (uiPaperTag != null || traitMenu != null);
        if (!openMenu && NativeMeal.has(stack)) return;

        // Play grafted sound without clobbering other right-click behavior on the same item
        String graftedSound = getGraftedSoundId(stack);
        boolean hasOtherRightClick = openMenu || ConceptBladeAttachment.isConceptBlade(stack)
                || StackData.isEdible(stack)
                || stack.getUseDuration(null) > 0
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem
                || hasGraftedFood(stack)
                || hasGraftedAirUse(stack)
                || !getGraftedActiveSkills(stack).isEmpty()
                || uiPaperTag != null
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

        if (openMenu) {
            if (player instanceof ServerPlayer sp) {
                RightClickBinding.click(sp,event.getHand(),stack,uiPaperTag,traitMenu);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            return;
        }

        if (ConceptBladeAttachment.isConceptBlade(stack)) {
            return;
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
        if (throwGraftedPearl(player,stack)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            return;
        }

        // Right-clicking any non-blade item grafted with an Active Skill or world-rule casts it!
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
            CompoundTag worldRuleTag = getGraftedWorldRuleEntry(stack);
            if (worldRuleTag != null && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                if (player instanceof ServerPlayer sp) {
                    String wk = worldRuleTag.getString(JsonTraitPaperItem.TAG_KEY_ID);
                    ItemStack proxyPaper = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
                    StackData.setTag(proxyPaper, worldRuleTag.copy());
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
                ConceptSight.tell(sp, Component.literal("✦ 已展开 7.5 格「局部时停力场」！").withStyle(ChatFormatting.AQUA), true);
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
            if (!player.level().isClientSide && ConceptSight.canSee(player)) {
                player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".item_severed_disabled")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    static boolean throwGraftedPearl(Player player,ItemStack stack) {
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
            return true;
        }
        return false;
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
        if (ConceptBladeAttachment.isConceptBlade(stack)) {
            return;
        }
        if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem)
                && (hasGraftedConceptRule(stack, "portal_pair") || hasGraftedBlockSpecial(stack, "portal"))) {
            if (event.getEntity() instanceof ServerPlayer sp) {
                ItemStack proxyPortal = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
                CompoundTag stTag = StackData.getOrCreateTag(stack);
                if (stTag.contains("abovethememe:portal_a_pos")) {
                    StackData.getOrCreateTag(proxyPortal).putString("abovethememe:portal_a_dim", stTag.getString("abovethememe:portal_a_dim"));
                    StackData.getOrCreateTag(proxyPortal).putLong("abovethememe:portal_a_pos", stTag.getLong("abovethememe:portal_a_pos"));
                }
                WorldConceptHandler.applyPortalPairStep(sp.serverLevel(), sp, event.getPos(), proxyPortal);
                if (StackData.getOrCreateTag(proxyPortal).contains("abovethememe:portal_a_pos")) {
                    stTag.putString("abovethememe:portal_a_dim", StackData.getOrCreateTag(proxyPortal).getString("abovethememe:portal_a_dim"));
                    stTag.putLong("abovethememe:portal_a_pos", StackData.getOrCreateTag(proxyPortal).getLong("abovethememe:portal_a_pos"));
                } else {
                    stTag.remove("abovethememe:portal_a_pos");
                    stTag.remove("abovethememe:portal_a_dim");
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(stack) && !hasReGraftedActiveBehavior(stack) && !ToolWork.installed(stack)) {
            event.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSevered(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (ConceptBladeAttachment.isConceptBlade(stack)) {
            return;
        }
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
                ConceptSight.particles(sl, ParticleTypes.PORTAL, target.getX(), target.getY() + 0.6, target.getZ(), 24, 0.35, 0.4, 0.35, 0.12);
                ConceptSight.sound(sl, target.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1.0f, 1.3f);
                ConceptSight.tell(sp, Component.literal("✦ 已将你的重生点绑定到移动生物「" + target.getDisplayName().getString() + "」！")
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

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onFluidContactHit(LivingIncomingDamageEvent event) {
        if (event.getEntity().level() instanceof ServerLevel sl) FluidBody.hit(sl,event);
    }

    @SubscribeEvent
    public static void onLivingHurtGraftedRules(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        // Defend wearer/holder with grafted TRAIT_IMMUNITIES
        if (!event.isCanceled()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack eq = victim.getItemBySlot(slot);
                if (eq.isEmpty() || !StackData.hasTag(eq)) {
                    continue;
                }
                if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                        && eq.isDamageableItem()
                        && StackData.getTag(eq).getBoolean(TAG_GRAFTED_FRAGILE)) {
                    eq.hurtAndBreak(2, victim, slot);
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
        if (main.isEmpty() || !StackData.hasTag(main)) {
            return;
        }
        if (main.isDamageableItem() && StackData.getTag(main).getBoolean(TAG_GRAFTED_FRAGILE)) {
            main.hurtAndBreak(2, attacker, EquipmentSlot.MAINHAND);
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
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target == null || target.level().isClientSide || event.getEntity() == target) {
            return;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (hasGraftedTrait(target.getItemBySlot(slot), ISeveredCapability.TRAIT_AI_GOALS)) {
                event.setNewAboutToBeSetTarget(null);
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
        if (!main.isEmpty() && main.isDamageableItem() && StackData.hasTag(main)
                && StackData.getTag(main).getBoolean(TAG_GRAFTED_FRAGILE)) {
            main.hurtAndBreak(2, event.getPlayer(), EquipmentSlot.MAINHAND);
        }
    }

    @SubscribeEvent
    public static void onItemEntityJoinGraftedPhysics(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ItemEntity ie)) {
            return;
        }
        ItemStack st = ie.getItem();
        if (st.isEmpty() || !StackData.hasTag(st)) {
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
                LootTable table = sl.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,rl));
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
        if (!hasGraftedFood(stack) || hasActiveProxyUse(stack) || FoodEffectTransfer.nativeMeal(stack)
                || event.getDuration() % 4 != 0) {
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
        CompoundTag foodTag = StackData.getTag(stack).getCompound(TAG_GRAFTED_FOOD);
        int nutrition = Math.max(1, foodTag.getInt("nutrition"));
        float sat = FoodEffectTransfer.saturation(foodTag,"saturation");
        FoodProperties nativeFood = (!ItemMechanicInspector.isFoodSevered(stack) && StackData.isEdible(stack))
                ? stack.getFoodProperties(player) : null;
        if (nativeFood != null) {
            nutrition = Math.min(20, Math.max(nutrition, nativeFood.nutrition()));
            sat = Math.max(sat, com.abovethememe.port.Port.saturationModifier(nativeFood));
        }
        if (!level.isClientSide) {
            player.getFoodData().eat(nutrition, sat);
            if (nativeFood != null) {
                var severedIdx = ItemMechanicInspector.getSeveredFoodEffectIndices(stack);
                var nativeEffs = nativeFood.effects();
                for (int i = 0; i < nativeEffs.size(); i++) {
                    if (severedIdx.contains(i)) {
                        continue;
                    }
                    var pair = nativeEffs.get(i);
                    MobEffectInstance inst = pair.effect();
                    if (inst != null && player.getRandom().nextFloat() < pair.probability()) {
                        applyGraftedEffectInstance(player, player, inst);
                    }
                }
            }
            FoodEffectTransfer.applyIngredients(player,foodTag.getList("effects",Tag.TAG_COMPOUND));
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
                    || getGraftedTraitsTag(stack).size() > 1 || !StackData.isEdible(stack)) {
                player.getCooldowns().addCooldown(stack.getItem(), 80);
            } else if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return stack;
    }

    /** Run around the real Item.finishUsingItem. The later Forge Finish event also fires
     * for nonfood uses and may carry an already-consumed single-item stack. */
    public static ItemStack onLivingUseItemFinishGraftedEffects(ItemStack stack, LivingEntity consumer,
                                                                java.util.function.Supplier<ItemStack> original) {
        return FoodEffectTransfer.finish(consumer,stack,original);
    }

    @SubscribeEvent
    public static void onProjectileJoinGraftedEffects(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk()
                || (event.getEntity() instanceof Projectile shot && KnifeCombatMemory.isReplay(shot))) {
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
                    effList.add(Port.saveEffect(spec, new CompoundTag()));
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
            StackData.setHoverName(out, Component.literal(customName));
        }
        event.setOutput(out);
        event.setCost(1);
        event.setMaterialCost(1);
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !StackData.hasTag(stack)) {
            return;
        }
        if (!canViewerSeeItemModifications(event.getEntity())) {
            return;
        }
        PlayerMaterials.describe(stack,event.getToolTip());
        DeathMeal.describe(stack,event.getToolTip());
        CompoundTag tag = StackData.getTag(stack);
        if (UpgradePart.cut(stack))
            event.getToolTip().add(Component.literal("升级组件已切除").withStyle(ChatFormatting.DARK_GRAY));
        if (MountArmor.cut(stack))
            event.getToolTip().add(Component.literal("坐骑护甲已切除").withStyle(ChatFormatting.DARK_GRAY));
        if (LoomPattern.cut(stack))
            event.getToolTip().add(Component.literal("原织布图案已切除").withStyle(ChatFormatting.DARK_GRAY));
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
        if (!getGraftedEffectSpecs(stack).isEmpty()) {
            String meal = FoodEffectTransfer.instructions(stack);
            if (!meal.isEmpty()) event.getToolTip().add(Component.literal(meal).withStyle(ChatFormatting.GOLD));
            event.getToolTip().add(Component.literal("手持或穿戴 · V 选择效果 · G 施放").withStyle(ChatFormatting.AQUA));
        }
        for (int i = 0; i < grafted.size(); i++) {
            var data=grafted.getCompound(i).getCompound("paperTag");
            if (UpgradePart.paper(data)) {
                event.getToolTip().add(Component.literal("升级组件 · ").append(UpgradePart.name(UpgradePart.proxy(data)))
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                continue;
            }
            if (MountArmor.paper(data)) {
                event.getToolTip().add(Component.literal("坐骑护甲 · ").append(MountArmor.proxy(data).getHoverName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                continue;
            }
            if (LoomPattern.paper(data)) {
                event.getToolTip().add(Component.literal("织布图案 · ").append(LoomPattern.name(
                        data.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))).withStyle(ChatFormatting.LIGHT_PURPLE));
                continue;
            }
            String lbl = grafted.getCompound(i).getString("label");
            if (!lbl.isEmpty()) {
                event.getToolTip().add(Component.literal("✦ 概念赋予：" + lbl).withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
    }
}

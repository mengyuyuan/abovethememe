package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.EntityReturn;
import com.abovethememe.core.conceptknife.BlockReturn;
import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.core.conceptknife.GraftSlot;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.RightClickChoices;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.PaperAssembly;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.EquipmentLoans;
import com.abovethememe.core.conceptknife.SkillChannels;
import com.abovethememe.core.conceptknife.SkillAssessment;
import com.abovethememe.core.conceptknife.SkillInk;
import com.abovethememe.core.conceptknife.ItemPowerActivation;
import com.abovethememe.core.conceptknife.FoodEffectTransfer;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.core.conceptknife.NativeMealUse;
import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.core.conceptknife.UpgradePart;
import com.abovethememe.core.conceptknife.FluidBody;
import com.abovethememe.core.conceptknife.MountArmor;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class JsonTraitPaperItem extends Item {
    public static final String TAG_TRAIT_BIT = "trait_bit";
    public static final String TAG_LOOT_TABLE = "loot_table_id";
    public static final String TAG_SOURCE_NAME = "source_name";
    public static final String TAG_SOURCE_ITEM_ID = "source_item_id";
    public static final String TAG_SOURCE_ITEM_NBT = "source_item_nbt";
    public static final String TAG_ENTITY_TYPE = "source_entity_type";
    public static final String TAG_APPEARANCE_NBT = "source_appearance_nbt";
    public static final String TAG_STEAL_ATK = "steal_atk";
    public static final String TAG_STEAL_ARMOR = "steal_armor";
    public static final String TAG_STEAL_SPEED = "steal_speed";
    public static final String TAG_EFFECT_ID = "effect_id";
    public static final String TAG_EFFECT_AMP = "effect_amp";
    public static final String TAG_EFFECT_DUR = "effect_dur";

    public static final String TAG_PAPER_KIND = "paper_kind";
    public static final String TAG_KEY_ID = "key_id";
    public static final String TAG_MOD_VALUE = "mod_value";
    public static final String TAG_DISPLAY_LABEL = "display_label";
    public static final String TAG_ITEM_SLOT = "item_slot";
    public static final String TAG_ITEM_OP = "item_op";
    public static final String TAG_ITEM_ENCH_ID = "item_ench_id";
    public static final String TAG_ITEM_ENCH_LVL = "item_ench_lvl";
    public static final String TAG_ITEM_UNBREAKABLE = "item_unbreakable";
    public static final String TAG_ITEM_FOOD_NUTRITION = "item_food_nutrition";
    public static final String TAG_ITEM_FOOD_SAT = "item_food_sat";
    public static final String TAG_ITEM_FOOD_EFFECTS = "item_food_effects";
    public static final String TAG_BLOCK_SOURCE_ID = "block_source_id";
    public static final String TAG_BLOCK_HARDNESS = "block_hardness";
    public static final String TAG_BLOCK_FE_RATE = "block_fe_rate";
    public static final String TAG_BLOCK_LIGHT = "block_light";
    public static final String TAG_IMMUNITY_FLAGS = "immunity_flags";
    public static final String TAG_UI_STATE_NBT = "ui_state_nbt";
    public static final String TAG_UI_BE_NBT = "ui_be_nbt";
    public static final String TAG_UI_HAS_BE = "ui_has_be";
    public static final String TAG_UI_REMOTE_LINK = "ui_remote_link";
    public static final String TAG_UI_REMOTE_DIM = "ui_remote_dim";
    public static final String TAG_UI_REMOTE_POS = "ui_remote_pos";

    public static final String KIND_CORE = "core";
    public static final String KIND_EFFECT = "effect";
    public static final String KIND_MOD_MECH = "mod_mech";
    public static final String KIND_MOD_ATTR = "mod_attr";
    public static final String KIND_MOD_GOAL = "mod_goal";
    public static final String KIND_MOD_NBT = "mod_nbt";
    public static final String KIND_BLOCK_TRAIT = "block_trait";
    public static final String KIND_BLOCK_UI = "block_ui";
    public static final String KIND_ITEM_ATTR = "item_attr";
    public static final String KIND_ITEM_ENCH = "item_ench";
    public static final String KIND_ITEM_UNBREAKABLE = "item_unbreakable";
    public static final String KIND_ITEM_FOOD = "item_food";
    public static final String KIND_ITEM_SPECIAL = "item_special";
    public static final String KIND_NATIVE_ON_HIT = "native_hit";
    public static final String KIND_NATIVE_SKILL = "native_skill";
    public static final String KIND_BIO_PASSIVE = "bio_passive";
    public static final String KIND_FACTION = "faction";
    public static final String KIND_CONCEPT_RULE = "concept_rule";
    public static final String TAG_SCALE_FACTOR = "scale_factor";
    public static final String TAG_TARGET_HEIGHT = "scale_target_height";
    public static final String TAG_RAW_NBT_VALUE = "raw_nbt_val";
    public static final String TAG_SOURCE_NS = "source_ns";

    private static final Set<String> EXCLUDED_APPEARANCE_KEYS = Set.of(
            "UUID", "Pos", "Motion", "Rotation", "Dimension", "Passengers", "Leash",
            "PortalCooldown", "HurtTime", "DeathTime", "HurtByTimestamp", "FallDistance",
            "Brain", "Memories", "ActiveEffects", "Attributes", "NeoForgeData", "ForgeCaps",
            "Inventory", "Offers", "Gossips", "LootTable", "LootTableSeed",
            "DeathLootTable", "DeathLootTableSeed", "AngerTime", "AngryAt", "Owner",
            "Trusted", "OnGround", "Air", "Fire", "Invulnerable", "PersistenceRequired",
            "CanPickUpLoot", "AbsorptionAmount", "Health",
            "HomePosX", "HomePosY", "HomePosZ", "TravelPosX", "TravelPosY", "TravelPosZ",
            "HomeAreaX", "HomeAreaY", "HomeAreaZ", "AreaX", "AreaY", "AreaZ", "PodiumPos",
            "TrackedEntities", "IgnoredEntities", "IgnoredTargets", "ConsumedPets",
            "PlayingJukeboxes", "EvolutionProfiler", "PlayDeadManager",
            "SleepingX", "SleepingY", "SleepingZ", "CanUpdate",
            "Bukkit.updateLevel", "Paper.Origin", "Paper.OriginWorld"
    );

    public static final UUID BORROWED_ARMOR_UUID = UUID.fromString("3b290a8c-44c0-4a8e-a187-7a1d11c09001");
    public static final UUID BORROWED_ATK_UUID = UUID.fromString("3b290a8c-44c0-4a8e-a187-7a1d11c09002");
    public static final UUID BORROWED_SPEED_UUID = UUID.fromString("3b290a8c-44c0-4a8e-a187-7a1d11c09003");
    public static final String TAG_ARMOR_EXPIRE = "abovethememe:borrowed_armor_expire";

    public JsonTraitPaperItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE));
    }

    public static ItemStack createTraitPaper(int traitBit, String sourceName, @Nullable ResourceLocation lootTable) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_CORE);
        tag.putInt(TAG_TRAIT_BIT, traitBit);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        if (lootTable != null) {
            tag.putString(TAG_LOOT_TABLE, lootTable.toString());
        }
        return stack;
    }

    public static ItemStack createStatTraitPaper(String sourceName, double atk, double armor, double speed) {
        ItemStack stack = createTraitPaper(ISeveredCapability.TRAIT_ATTRIBUTES, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putDouble(TAG_STEAL_ATK, Math.max(2.0, Math.min(200.0, atk)));
        tag.putDouble(TAG_STEAL_ARMOR, Math.max(4.0, Math.min(40.0, armor)));
        tag.putDouble(TAG_STEAL_SPEED, Math.max(0.02, Math.min(0.18, speed)));
        return stack;
    }

    public static ItemStack createImmunityTraitPaper(String sourceName, String immunityFlags) {
        ItemStack stack = createTraitPaper(ISeveredCapability.TRAIT_IMMUNITIES, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_IMMUNITY_FLAGS, immunityFlags == null || immunityFlags.isEmpty() ? "none" : immunityFlags);
        return stack;
    }

    public static ItemStack createEffectTraitPaper(ResourceLocation effectId, MobEffectInstance instance, String sourceName) {
        ItemStack paper = createEffectTraitPaper(effectId, instance.getAmplifier(), instance.getDuration(), sourceName);
        com.abovethememe.core.conceptknife.CarrierEffects.appearance(StackData.getOrCreateTag(paper), instance);
        return paper;
    }

    public static ItemStack createEffectTraitPaper(ResourceLocation effectId, int amp, int dur, String sourceName) {
        ItemStack stack = createTraitPaper(ISeveredCapability.TRAIT_IMMUNITIES, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_EFFECT);
        tag.putString(TAG_EFFECT_ID, effectId.toString());
        tag.putInt(TAG_EFFECT_AMP, Math.max(0, amp));
        tag.putInt(TAG_EFFECT_DUR, dur == MobEffectInstance.INFINITE_DURATION ? dur : Math.max(1, dur));
        return stack;
    }

    public static ItemStack createModMechanicPaper(int traitBit, String keyId, String sourceName) {
        ItemStack stack = createTraitPaper(traitBit, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_MOD_MECH);
        tag.putString(TAG_KEY_ID, keyId == null ? "" : keyId);
        return stack;
    }

    public static ItemStack createModAttributePaper(String attrId, double val, String attrLabel, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_MOD_ATTR);
        tag.putString(TAG_KEY_ID, attrId);
        tag.putDouble(TAG_MOD_VALUE, val);
        tag.putString(TAG_DISPLAY_LABEL, attrLabel == null ? attrId : attrLabel);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createModGoalPaper(String skillKey, String skillLabel, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_MOD_GOAL);
        tag.putString(TAG_KEY_ID, skillKey);
        tag.putString(TAG_DISPLAY_LABEL, skillLabel);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createModNbtPaper(String nbtKey, double val, String sourceName) {
        return createModNbtPaper(nbtKey, val, sourceName, null, null);
    }

    public static ItemStack createModNbtPaper(String nbtKey, double val, String sourceName,
                                              @Nullable Tag rawTag, @Nullable String sourceNs) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_MOD_NBT);
        tag.putString(TAG_KEY_ID, nbtKey);
        tag.putDouble(TAG_MOD_VALUE, val);
        if (rawTag != null) {
            tag.put(TAG_RAW_NBT_VALUE, rawTag.copy());
        }
        if (sourceNs != null && !sourceNs.isEmpty()) {
            tag.putString(TAG_SOURCE_NS, sourceNs);
        }
        tag.putString(TAG_DISPLAY_LABEL, nbtKey + " 演化能量");
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createBlockTraitPaper(int traitBit, String specialKind, String blockName) {
        return createBlockTraitPaper(traitBit, specialKind, blockName, "", 1.5f, 0);
    }

    public static ItemStack createBlockTraitPaper(int traitBit, String specialKind, String blockName,
                                                  String blockId, float hardness, int fePerTick) {
        ItemStack stack = createTraitPaper(traitBit, blockName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_BLOCK_TRAIT);
        tag.putString(TAG_KEY_ID, specialKind == null ? "" : specialKind);
        if (blockId != null && !blockId.isEmpty()) {
            tag.putString(TAG_BLOCK_SOURCE_ID, blockId);
        }
        tag.putFloat(TAG_BLOCK_HARDNESS, hardness);
        if (fePerTick > 0) {
            tag.putInt(TAG_BLOCK_FE_RATE, fePerTick);
        }
        tag.putString(TAG_DISPLAY_LABEL, getTraitDisplayKey(traitBit).getString()
                + (specialKind != null && !specialKind.isEmpty() ? " [" + specialKind + "]" : ""));
        if (traitBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL && ("redstone".equals(specialKind) || FluidBody.matches(specialKind) || "fluid_flow_water".equals(specialKind)
                || "fluid_flow_lava".equals(specialKind) || "fluid_flow_fire".equals(specialKind))) {
            tag.putString(TAG_DISPLAY_LABEL, shortBlockSpecialTitle(specialKind));
        }
        return stack;
    }

    public static ItemStack createBlockUiPaper(String sourceBlockId, String displayName,
                                               CompoundTag stateNbt, boolean hasBe, CompoundTag beNbt,
                                               String remoteDim, long remotePos) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_BLOCK_UI);
        tag.putString(TAG_BLOCK_SOURCE_ID, sourceBlockId == null ? "" : sourceBlockId);
        tag.putString(TAG_DISPLAY_LABEL, displayName == null || displayName.isEmpty() ? sourceBlockId : displayName);
        tag.putString(TAG_SOURCE_NAME, displayName == null ? "" : displayName);
        if (stateNbt != null && !stateNbt.isEmpty()) {
            tag.put(TAG_UI_STATE_NBT, stateNbt.copy());
        }
        tag.putBoolean(TAG_UI_HAS_BE, hasBe);
        if (beNbt != null && !beNbt.isEmpty()) {
            tag.put(TAG_UI_BE_NBT, beNbt.copy());
        }
        tag.putBoolean(TAG_UI_REMOTE_LINK, false);
        tag.putString(TAG_UI_REMOTE_DIM, remoteDim == null ? "" : remoteDim);
        tag.putLong(TAG_UI_REMOTE_POS, remotePos);
        return stack;
    }

    public static ItemStack createItemEnchantPaper(String enchId, int level, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_ITEM_ENCH);
        tag.putString(TAG_ITEM_ENCH_ID, enchId);
        tag.putInt(TAG_ITEM_ENCH_LVL, Math.max(1, level));
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createItemAttrPaper(String attrId, double amount, int op, String slot,
                                              String attrLabel, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_ITEM_ATTR);
        tag.putString(TAG_KEY_ID, attrId);
        tag.putDouble(TAG_MOD_VALUE, amount);
        tag.putInt(TAG_ITEM_OP, op);
        tag.putString(TAG_ITEM_SLOT, slot == null ? "mainhand" : slot);
        tag.putString(TAG_DISPLAY_LABEL, attrLabel == null ? attrId : attrLabel);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createItemUnbreakablePaper(String sourceName) {
        ItemStack stack = createTraitPaper(ISeveredCapability.TRAIT_BLOCK_HARDNESS, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_ITEM_UNBREAKABLE);
        tag.putBoolean(TAG_ITEM_UNBREAKABLE, true);
        tag.putString(TAG_DISPLAY_LABEL, "无法破坏 (Unbreakable)");
        return stack;
    }

    public static ItemStack createItemFoodPaper(int nutrition, float saturation, ListTag effects, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_ITEM_FOOD);
        tag.putInt(TAG_ITEM_FOOD_NUTRITION, Math.max(1, nutrition));
        tag.putFloat(TAG_ITEM_FOOD_SAT, FoodEffectTransfer.saturation(saturation));
        tag.put(TAG_ITEM_FOOD_EFFECTS, effects == null ? new ListTag() : effects.copy());
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createItemSpecialPaper(String skillKey, String label, String sourceName) {
        return createItemSpecialPaper(skillKey, label, sourceName, null, null);
    }

    public static ItemStack createItemSpecialPaper(String skillKey, String label, String sourceName,
                                                   @Nullable ResourceLocation sourceItemId,
                                                   @Nullable CompoundTag sourceItemNbt) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_ITEM_SPECIAL);
        tag.putString(TAG_KEY_ID, skillKey == null ? "" : skillKey);
        tag.putString(TAG_DISPLAY_LABEL, label == null ? (skillKey == null ? "" : skillKey) : label);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        if (sourceItemId != null) {
            tag.putString(TAG_SOURCE_ITEM_ID, sourceItemId.toString());
        }
        if (sourceItemNbt != null && !sourceItemNbt.isEmpty()) {
            CompoundTag cleanNbt = new CompoundTag();
            for (String key : sourceItemNbt.getAllKeys()) {
                if (!key.startsWith("abovethememe:") && !"AttributeModifiers".equals(key)) {
                    var val = sourceItemNbt.get(key);
                    if (val != null) {
                        cleanNbt.put(key, val.copy());
                    }
                }
            }
            if (!cleanNbt.isEmpty()) {
                tag.put(TAG_SOURCE_ITEM_NBT, cleanNbt);
            }
        }
        return stack;
    }

    public static ItemStack createNativeOnHitPaper(String entityTypeId, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_NATIVE_ON_HIT);
        tag.putString(TAG_KEY_ID, entityTypeId == null ? "" : entityTypeId);
        tag.putString(TAG_DISPLAY_LABEL, (sourceName == null || sourceName.isEmpty() ? entityTypeId : sourceName) + " 原生攻击特效");
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createNativeSkillPaper(String skillSpec, String sourceName) {
        if (skillSpec != null && skillSpec.startsWith(BlockEssence.LEARNED + "|")) return BlockEssence.recoverSkill(skillSpec);
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_NATIVE_SKILL);
        tag.putString(TAG_KEY_ID, skillSpec == null ? "" : skillSpec);
        tag.putString(TAG_DISPLAY_LABEL, "主动绝技：" + com.abovethememe.core.conceptknife.NativeMobMechanicEngine.extractSkillLabel(skillSpec));
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createBioPassivePaper(String passiveSpec, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_BIO_PASSIVE);
        tag.putString(TAG_KEY_ID, passiveSpec == null ? "" : passiveSpec);
        tag.putString(TAG_DISPLAY_LABEL, com.abovethememe.core.conceptknife.NativeMobMechanicEngine.describeBioPassiveTitle(passiveSpec));
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createFactionPaper(String factionKey, String sourceName) {
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_FACTION);
        tag.putString(TAG_KEY_ID, factionKey == null ? "" : factionKey);
        tag.putString(TAG_DISPLAY_LABEL, com.abovethememe.core.conceptknife.NativeMobMechanicEngine.describeFactionTitle(factionKey));
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        return stack;
    }

    public static ItemStack createGenericConceptPaper(int traitBit, String keyId, String displayLabel, String sourceName) {
        ItemStack stack = createTraitPaper(traitBit, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        tag.putString(TAG_PAPER_KIND, KIND_CONCEPT_RULE);
        tag.putString(TAG_KEY_ID, keyId == null ? "" : keyId);
        tag.putString(TAG_DISPLAY_LABEL, displayLabel == null || displayLabel.isEmpty() ? keyId : displayLabel);
        return stack;
    }

    public static ItemStack createScaleConceptPaper(float scaleFactor, String sourceName) {
        return createScaleConceptPaper(scaleFactor, scaleFactor * EntityConceptRulesHandler.HUMAN_BASE_HEIGHT, sourceName);
    }

    public static ItemStack createScaleConceptPaper(float scaleFactor, float targetHeight, String sourceName) {
        float safeH = Float.isFinite(targetHeight) && targetHeight > 0.1f
                ? targetHeight
                : scaleFactor * EntityConceptRulesHandler.HUMAN_BASE_HEIGHT;
        String title = scaleFactor >= 1.15f
                ? String.format(Locale.ROOT, "巨大体型法则 (高%.1fm · ×%.2f)", safeH, scaleFactor)
                : (scaleFactor <= 0.88f
                ? String.format(Locale.ROOT, "微缩体型法则 (高%.1fm · ×%.2f)", safeH, scaleFactor)
                : String.format(Locale.ROOT, "标准体型法则 (高%.1fm · ×%.2f)", safeH, scaleFactor));
        ItemStack stack = createGenericConceptPaper(ISeveredCapability.TRAIT_PHYSICS, EntityConceptRulesHandler.BIO_SCALE, title, sourceName);
        StackData.getOrCreateTag(stack).putFloat(TAG_SCALE_FACTOR, scaleFactor);
        StackData.getOrCreateTag(stack).putFloat(TAG_TARGET_HEIGHT, safeH);
        return stack;
    }

    public static ItemStack createSoundConceptPaper(String soundId, String sourceName) {
        String tail = soundId != null && soundId.contains(".") ? soundId.substring(soundId.lastIndexOf('.') + 1) : soundId;
        return createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "sound:" + (soundId == null ? "minecraft:block.note_block.harp" : soundId),
                "声音法则 · " + (sourceName == null || sourceName.isEmpty() ? tail : sourceName), sourceName);
    }

    public static CompoundTag extractSafeAppearanceNbt(LivingEntity target) {
        CompoundTag out = new CompoundTag();
        if (target == null) {
            return out;
        }
        try {
            CompoundTag full = new CompoundTag();
            target.saveWithoutId(full);
            if (target instanceof net.minecraft.world.entity.player.Player player) {
                out.putString("abovethememe:player_uuid", player.getUUID().toString());
                out.putString("abovethememe:player_name", player.getGameProfile().getName());
            }
            for (String key : full.getAllKeys()) {
                if (EXCLUDED_APPEARANCE_KEYS.contains(key)) {
                    continue;
                }
                Tag v = full.get(key);
                if (v instanceof net.minecraft.nbt.NumericTag) {
                    out.put(key, v.copy());
                } else if (v instanceof net.minecraft.nbt.StringTag st && st.getAsString().length() <= 256) {
                    out.put(key, v.copy());
                }
            }
            for (String key : full.getAllKeys()) {
                if (EXCLUDED_APPEARANCE_KEYS.contains(key) || out.contains(key)) {
                    continue;
                }
                if (shouldSkipStructuredAppearanceKey(key)) {
                    continue;
                }
                Tag v = full.get(key);
                if (v == null) {
                    continue;
                }
                Tag copy = v.copy();
                stripMinedBlockEntries(copy, 0);
                String serialized = copy.toString();
                if (serialized.length() > 4096 || out.toString().length() + serialized.length() > 12000) {
                    continue;
                }
                out.put(key, copy);
            }
            if (full.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
                CompoundTag rawForge = full.getCompound("NeoForgeData");
                CompoundTag cleanForge = new CompoundTag();
                for (String fk : rawForge.getAllKeys()) {
                    if (fk.startsWith("abovethememe:") || "abovethememe".equals(fk)
                            || shouldSkipStructuredAppearanceKey(fk)) {
                        continue;
                    }
                    Tag fv = rawForge.get(fk);
                    if (fv instanceof net.minecraft.nbt.NumericTag) {
                        cleanForge.put(fk, fv.copy());
                    } else if (fv instanceof net.minecraft.nbt.StringTag fst && fst.getAsString().length() <= 128) {
                        cleanForge.put(fk, fv.copy());
                    }
                }
                if (!cleanForge.isEmpty() && out.toString().length() + cleanForge.toString().length() <= 12000) {
                    out.put("NeoForgeData", cleanForge);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static boolean shouldSkipStructuredAppearanceKey(String key) {
        if ("ArmorItems".equals(key) || "HandItems".equals(key)
                || "VillagerData".equals(key) || "Items".equals(key)) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        return lower.contains("pos") || lower.contains("uuid")
                || lower.contains("memory") || lower.contains("brain")
                || lower.contains("target") || lower.contains("history")
                || lower.contains("track") || lower.contains("path")
                || lower.contains("loot")
                || lower.contains("heads") || lower.contains("playdead")
                || lower.contains("evolutionprofiler") || lower.contains("segment")
                || lower.contains("bowels") || lower.contains("consumed")
                || lower.contains("summon") || lower.contains("debris")
                || lower.contains("cluster") || lower.contains("podium");
    }

    private static void stripMinedBlockEntries(@Nullable Tag node, int depth) {
        if (node == null || depth > 8) {
            return;
        }
        if (node instanceof CompoundTag ct) {
            for (String k : List.copyOf(ct.getAllKeys())) {
                Tag ch = ct.get(k);
                if (ch instanceof CompoundTag child && "abovethememe:mined_entity_block".equals(child.getString("id"))) {
                    ct.put(k, new CompoundTag());
                } else {
                    stripMinedBlockEntries(ch, depth + 1);
                }
            }
        } else if (node instanceof ListTag lt && lt.getElementType() == Tag.TAG_COMPOUND) {
            for (int i = lt.size() - 1; i >= 0; i--) {
                CompoundTag itemTag = lt.getCompound(i);
                if ("abovethememe:mined_entity_block".equals(itemTag.getString("id"))) {
                    lt.remove(i);
                } else {
                    stripMinedBlockEntries(itemTag, depth + 1);
                }
            }
        }
    }

    public static ItemStack createModelTexturePaper(@Nullable ResourceLocation entityTypeId, String sourceName) {
        return createModelTexturePaper(entityTypeId, sourceName, null);
    }

    public static ItemStack createModelTexturePaper(@Nullable ResourceLocation entityTypeId, String sourceName,
                                                    @Nullable CompoundTag appearanceNbt) {
        ItemStack stack = createTraitPaper(ISeveredCapability.TRAIT_MODEL_TEXTURE, sourceName, null);
        CompoundTag tag = StackData.getOrCreateTag(stack);
        if (entityTypeId != null) {
            tag.putString(TAG_ENTITY_TYPE, entityTypeId.toString());
        }
        if (appearanceNbt != null && !appearanceNbt.isEmpty()) {
            tag.put(TAG_APPEARANCE_NBT, appearanceNbt.copy());
        }
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (!StackData.hasTag(stack)) {
            return super.getName(stack);
        }
        CompoundTag tag = StackData.getTag(stack);
        String kind = tag.getString(TAG_PAPER_KIND);

        if (KIND_ITEM_ENCH.equals(kind) || tag.contains(TAG_ITEM_ENCH_ID)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_ITEM_ENCH_ID));
            Enchantment ench = id != null ? Port.enchantments().get(id) : null;
            if (ench != null) {
                return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                        net.minecraft.world.item.enchantment.Enchantment.getFullname(com.abovethememe.port.Port.enchantments().wrapAsHolder(ench), tag.getInt(TAG_ITEM_ENCH_LVL)).getString());
            }
        }
        if (KIND_ITEM_FOOD.equals(kind) || tag.contains(TAG_ITEM_FOOD_NUTRITION)) {
            return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                    "可食用概念 (" + tag.getInt(TAG_ITEM_FOOD_NUTRITION) + "饱食度)");
        }
        if (KIND_ITEM_UNBREAKABLE.equals(kind) || tag.getBoolean(TAG_ITEM_UNBREAKABLE)) {
            return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named", "无法破坏 (Unbreakable)");
        }
        if (KIND_BLOCK_UI.equals(kind)) {
            return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                    "[方块UI] " + tag.getString(TAG_DISPLAY_LABEL));
        }
        if (BlockEssence.isPaper(tag)) return Component.literal("方块特性 · " + tag.getString(TAG_DISPLAY_LABEL));
        if (KIND_BLOCK_TRAIT.equals(kind) && tag.contains(TAG_TRAIT_BIT)) {
            int bit = tag.getInt(TAG_TRAIT_BIT);
            String src = tag.getString(TAG_SOURCE_NAME);
            if (bit == ISeveredCapability.TRAIT_BLOCK_HARDNESS) {
                float h = tag.contains(TAG_BLOCK_HARDNESS) ? tag.getFloat(TAG_BLOCK_HARDNESS) : 1.5f;
                String hText = h < 0.0f ? "基岩不可破坏" : String.format(Locale.ROOT, "%.1f", h);
                String prefix = src.isEmpty() ? "方块硬度" : ("方块硬度 · " + src);
                return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                        prefix + " (" + hText + ")");
            }
            if (bit == ISeveredCapability.TRAIT_BLOCK_LIGHT) {
                int lvl = tag.contains(TAG_BLOCK_LIGHT) ? net.minecraft.util.Mth.clamp(tag.getInt(TAG_BLOCK_LIGHT), 1, 15) : 15;
                return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                        "光照亮度 (Lv." + lvl + ")");
            }
            if (bit == ISeveredCapability.TRAIT_BLOCK_SPECIAL) {
                String k = tag.getString(TAG_KEY_ID);
                if (!k.isEmpty()) {
                    return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                            "方块法则 · " + shortBlockSpecialTitle(k));
                }
            }
        }
        if ((KIND_MOD_ATTR.equals(kind) || KIND_ITEM_ATTR.equals(kind) || KIND_MOD_GOAL.equals(kind)
                || KIND_MOD_NBT.equals(kind) || KIND_ITEM_SPECIAL.equals(kind)
                || KIND_NATIVE_ON_HIT.equals(kind) || KIND_NATIVE_SKILL.equals(kind)
                || KIND_BIO_PASSIVE.equals(kind) || KIND_FACTION.equals(kind)
                || KIND_CONCEPT_RULE.equals(kind))
                && tag.contains(TAG_DISPLAY_LABEL)) {
            return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                    com.abovethememe.core.conceptknife.HitStatuses.localTitle(
                            tag.getString(TAG_KEY_ID),tag.getString(TAG_DISPLAY_LABEL)));
        }
        if (tag.contains(TAG_EFFECT_ID)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_EFFECT_ID));
            MobEffect effect = id != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id) : null;
            if (effect != null) {
                return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                        effect.getDisplayName().getString() + " Lv." + (tag.getInt(TAG_EFFECT_AMP) + 1));
            }
        }
        if (tag.contains(TAG_TRAIT_BIT)) {
            int bit = tag.getInt(TAG_TRAIT_BIT);
            if (bit == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
                String src = tag.getString(TAG_SOURCE_NAME);
                if (!src.isEmpty()) {
                    return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.skin_named", src);
                }
            }
            if (bit == ISeveredCapability.TRAIT_PHYSICS && "physics_zero_g".equals(tag.getString(TAG_KEY_ID))) {
                return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                        "无重力浮空 (Zero-G Hover)");
            }
            if (bit == ISeveredCapability.TRAIT_IMMUNITIES && tag.contains(TAG_IMMUNITY_FLAGS)) {
                return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                        "免疫判定 · " + ConceptKnifeDispatcher.describeImmunityFlags(tag.getString(TAG_IMMUNITY_FLAGS)));
            }
            return Component.translatable("item." + AboveTheMemeMod.MOD_ID + ".json_trait_paper.named",
                    getTraitDisplayKey(bit).getString());
        }
        return super.getName(stack);
    }

    public static String shortBlockSpecialTitle(String kind) {
        if (FluidBody.matches(kind)) return "流体化身 · "+FluidBody.name(kind);
        return switch (kind == null ? "" : kind) {
            case "chest" -> "随身 27 格箱子";
            case "ender_chest" -> "随身末影箱";
            case "crafting_table" -> "便携工作台";
            case "anvil" -> "便携铁砧·高空砸击";
            case "stonecutter" -> "便携切石机";
            case "enchanting_table" -> "便携附魔台";
            case "grindstone" -> "便携砂轮";
            case "loom" -> "便携织布机";
            case "furnace" -> "随身自动熔炉";
            case "hopper" -> "人形真空漏斗";
            case "dispenser" -> "随身发射器";
            case "bed" -> "随身床";
            case "sponge" -> "海绵瞬间吸水";
            case "beacon" -> "信标增益光环";
            case "note_block" -> "音符共鸣";
            case "bell" -> "敲钟透视敌怪";
            case "portal" -> "传送门跨维跃迁";
            case "plant_growth" -> "植物光合生长";
            case "edible_block" -> "可啃食实体";
            case "energy_gen" -> "移动 FE 发电机";
            case "redstone" -> "化身电流 · 移动红石电源";
            case "tnt" -> "遇火/红石自爆";
            case "ice" -> "冰霜行者与滑行";
            case "slime" -> "史莱姆弹性回弹";
            case "honey" -> "蜂蜜贴壁与黏滞";
            case "cobweb" -> "蛛网无视与困敌";
            case "ladder" -> "任意墙面攀爬";
            case "soul_sand" -> "水下气泡喷射";
            case "magma" -> "岩浆灼伤反击";
            case "fluid_flow_water" -> "水的可流动性";
            case "fluid_flow_lava" -> "岩浆的可流动性";
            case "fluid_flow_fire" -> "火的可流动性与蔓延";
            case "water_cushion" -> "落水免摔缓冲";
            case "water_extinguish" -> "水的灭火性";
            case "lava_burn" -> "岩浆高温灼伤性";
            case "fire_burn" -> "火焰点燃灼伤性";
            case "lava_destroy_items" -> "岩浆烧毁掉落物";
            case "gravity:anvil" -> "重压重力下落（铁砧）";
            case "gravity:sand" -> "重力下落（沙砾）";
            case "bounce_slime" -> "史莱姆弹性回弹";
            case "slippery_ice" -> "极低摩擦超滑冰面";
            case "sticky_honey" -> "蜂蜜贴壁粘滞";
            case "sticky_cobweb" -> "蛛网粘滞缠绕";
            case "block_solid_collision" -> "实体碰撞体 (Solid Collision)";
            case "physics_gravity" -> "重力概念 (Gravity)";
            case "physics_zero_g" -> "无重力浮空 (Zero-G Hover)";
            case "block_transparent" -> "透明透光性 (Transparency)";
            case "block_opaque" -> "不透明遮光性 (Opacity)";
            case "block_explosive" -> "引爆爆炸法则 (Explosive)";
            case "portal_pair" -> "空间折叠任意门对";
            case "climate_nether" -> "下界炽热蒸发气候";
            case "climate_cold" -> "极寒暴雪冻冰气候";
            case "respawn_bind" -> "活体生物重生锚绑定";
            default -> kind != null && kind.startsWith("sound:") ? ("声音印记 " + kind.substring(6)) : kind;
        };
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (ConceptBladeAttachment.isAttached(context.getItemInHand())) return InteractionResult.FAIL;
        if (ConceptRules.special(context.getItemInHand())) return ConceptRules.place(context);
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        CompoundTag tag = StackData.getTag(stack);
        if (player == null || tag == null) {
            return InteractionResult.PASS;
        }
        var returned = BlockReturn.apply(context.getLevel(), context.getClickedPos(), player, stack, true);
        if (returned != InteractionResult.PASS) return returned;
        String kind = tag.getString(TAG_PAPER_KIND);
        String keyId = tag.getString(TAG_KEY_ID);
        boolean allowPlainBlockUse = keyId != null && keyId.startsWith("sound:");
        if (!player.isShiftKeyDown() && !allowPlainBlockUse) {
            return InteractionResult.PASS;
        }
        if (!player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (KIND_BLOCK_UI.equals(kind)) {
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            if (!level.mayInteract(player, pos)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!BlockUiGraftManager.graftUiPaperOntoBlock(sl, sp, pos, stack)) {
                return InteractionResult.FAIL;
            }
            ConceptSight.sound(sl, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0f, 1.2f);
            GraftWeave.block(sp,pos,stack);
            ConceptSight.tell(sp, Component.literal("✦ 已将「" + tag.getString(TAG_DISPLAY_LABEL)
                            + "」安装到「" + sl.getBlockState(pos).getBlock().getName().getString() + "」。原有交互的方块请空手潜行右键顶面。")
                    .withStyle(ChatFormatting.AQUA), true);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        int traitBit = tag.getInt(TAG_TRAIT_BIT);
        if (!isBlockGraftableTrait(kind, traitBit, keyId)) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        boolean fluidHitMatch = false;
        BlockPos fluidHitPos = null;
        if (isFluidRaycastPaperKey(keyId) || KIND_EFFECT.equals(kind) || BlockEssence.isPaper(tag) || EquipmentLoans.kind(kind)) {
            var fluidHit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.ANY);
            if (fluidHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && !level.getFluidState(fluidHit.getBlockPos()).isEmpty()) {
                fluidHitMatch = true;
                fluidHitPos = fluidHit.getBlockPos();
            }
        }
        BlockPos pos = context.getClickedPos();
        if (!fluidHitMatch && level.getBlockState(pos).isAir()) {
            return InteractionResult.PASS;
        }
        BlockPos checkPos = (fluidHitMatch && fluidHitPos != null) ? fluidHitPos : pos;
        if (!level.mayInteract(player, checkPos)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide || !(level instanceof ServerLevel sl)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (fluidHitMatch && fluidHitPos != null) {
            return applyBlockGraftFromPaper(sl, player, fluidHitPos, stack, traitBit, keyId, tag);
        }
        return applyBlockGraftInternal(sl, player, pos, stack, traitBit, keyId, tag,true,context.getClickedFace());
    }

    public static boolean isBlockGraftableTrait(String kind, int traitBit, String keyId) {
        if (com.abovethememe.core.conceptknife.BlockSkillGrafts.isAbility(kind, keyId)) {
            return true;
        }
        if (KIND_ITEM_FOOD.equals(kind) || KIND_ITEM_UNBREAKABLE.equals(kind)) {
            return true;
        }
        if (KIND_BIO_PASSIVE.equals(kind)
                && com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_SLIME_BOUNCE.equals(keyId)) {
            return true;
        }
        if (kind != null && !kind.isEmpty() && !KIND_CORE.equals(kind) && !KIND_BLOCK_TRAIT.equals(kind) && !KIND_CONCEPT_RULE.equals(kind)) {
            return false;
        }
        if (keyId != null && (keyId.startsWith("gravity:") || "physics_gravity".equals(keyId)
                || "bounce_slime".equals(keyId) || "slippery_ice".equals(keyId)
                || "sticky_honey".equals(keyId) || "sticky_cobweb".equals(keyId)
                || "block_transparent".equals(keyId) || "block_opaque".equals(keyId)
                || "block_solid_collision".equals(keyId)
                || "block_explosive".equals(keyId) || "portal_pair".equals(keyId)
                || "climate_nether".equals(keyId) || "climate_cold".equals(keyId)
                || "weather:rain".equals(keyId) || "weather:thunder".equals(keyId)
                || "world:time_stop".equals(keyId) || keyId.startsWith("sound:"))) {
            return true;
        }
        return traitBit == ISeveredCapability.TRAIT_BLOCK_HARDNESS
                || traitBit == ISeveredCapability.TRAIT_BLOCK_LIGHT
                || traitBit == ISeveredCapability.TRAIT_BLOCK_BLAST
                || traitBit == ISeveredCapability.TRAIT_BLOCK_PHASE
                || (traitBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL && (
                "redstone".equals(keyId) || "plant_growth".equals(keyId)
                        || "fluid_flow_water".equals(keyId) || "fluid_flow_lava".equals(keyId)
                        || "fluid_flow_fire".equals(keyId) || "water_cushion".equals(keyId)
                        || "water_extinguish".equals(keyId) || "lava_burn".equals(keyId)
                        || "fire_burn".equals(keyId) || "slime".equals(keyId)
                        || "ice".equals(keyId) || "honey".equals(keyId)
                        || "cobweb".equals(keyId) || "tnt".equals(keyId) || "portal".equals(keyId)
                        || "edible_block".equals(keyId)));
    }

    private static boolean isFluidRaycastPaperKey(String keyId) {
        return FluidBody.matches(keyId) || "lava_burn".equals(keyId) || "fire_burn".equals(keyId)
                || "water_cushion".equals(keyId) || "water_extinguish".equals(keyId)
                || "climate_nether".equals(keyId) || "climate_cold".equals(keyId);
    }

    private static int coreBit(@Nullable CompoundTag tag) {
        if (tag==null) return 0;
        int bit=tag.getInt(TAG_TRAIT_BIT);
        if (!tag.contains(TAG_TRAIT_BIT)) {
            String key=tag.getString(TAG_KEY_ID);
            if ("physics_zero_g".equals(key) || "physics_gravity".equals(key)) return ISeveredCapability.TRAIT_PHYSICS;
        }
        return bit>0 && bit<=ISeveredCapability.TRAIT_BLOCK_SPECIAL && Integer.bitCount(bit)==1 ? bit : 0;
    }

    private static boolean isBlockOnlyRuleKey(String keyId) {
        return keyId != null && (keyId.startsWith("gravity:")
                || "portal_pair".equals(keyId)
                || "world:time_stop".equals(keyId));
    }

    private static boolean isItemOnlyPaper(String kind, String keyId) {
        if (KIND_ITEM_UNBREAKABLE.equals(kind)) {
            return true;
        }
        if (KIND_ITEM_SPECIAL.equals(kind) && keyId != null) {
            return "food_always_eat".equals(keyId)
                    || keyId.startsWith("item_prop:")
                    || keyId.startsWith("pearl:")
                    || keyId.startsWith(com.abovethememe.core.conceptknife.IngredientPower.KEY)
                    || keyId.startsWith(LoomPattern.KEY)
                    || keyId.startsWith(UpgradePart.KEY)
                    || keyId.startsWith(MountArmor.KEY)
                    || keyId.startsWith(com.abovethememe.core.conceptknife.NativeMeal.KEY)
                    || keyId.startsWith(com.abovethememe.core.conceptknife.ArmorShell.KEY)
                    || keyId.startsWith("placement:") || keyId.startsWith("item_power:");
        }
        return false;
    }

    public static boolean applyBlockGraftFromPaperSilent(ServerLevel sl, @Nullable Player player, BlockPos pos,
                                                       ItemStack stack, int traitBit, String keyId, CompoundTag tag) {
        return applyBlockGraftInternal(sl, player, pos, stack, traitBit, keyId, tag, false,null).consumesAction();
    }

    private static InteractionResult applyBlockGraftFromPaper(ServerLevel sl, Player player, BlockPos pos,
                                                            ItemStack stack, int traitBit, String keyId, CompoundTag tag) {
        return applyBlockGraftInternal(sl, player, pos, stack, traitBit, keyId, tag, true,null);
    }

    private static InteractionResult applyBlockGraftInternal(ServerLevel sl, @Nullable Player player, BlockPos pos,
                                                             ItemStack stack, int traitBit, String keyId, CompoundTag tag,
                                                             boolean interactive, @Nullable net.minecraft.core.Direction face) {
        var returned = BlockReturn.apply(sl, pos, player, stack, interactive);
        if (returned != InteractionResult.PASS) return returned;
        var reaction = com.abovethememe.core.conceptknife.TraitReactions.onBlockPaper(sl, player, pos, stack, keyId, interactive);
        if (reaction != InteractionResult.PASS) {
            if (interactive && reaction==InteractionResult.SUCCESS) GraftWeave.block(player,pos,stack);
            return reaction;
        }
        if (com.abovethememe.core.conceptknife.BlockSkillGrafts.isAbility(tag.getString(TAG_PAPER_KIND), keyId)) {
            var installed=com.abovethememe.core.conceptknife.BlockSkillGrafts.install(sl, player, pos, stack, interactive,face);
            if (interactive && installed==InteractionResult.SUCCESS) GraftWeave.block(player,pos,stack);
            return installed;
        }
        if (("portal_pair".equals(keyId) || "portal".equals(keyId))) {
            if (interactive && player instanceof ServerPlayer sp) {
                WorldConceptHandler.applyPortalPairStep(sl, sp, pos, stack);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        int before = BlockMechanicManager.getGraftMask(sl,pos);
        if (keyId != null && (keyId.startsWith("gravity:") || "physics_gravity".equals(keyId))) {
            if (!BlockPhysicsTraitHandler.canAcceptGravityGraft(sl, pos, sl.getBlockState(pos))) {
                if (interactive && player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("✦ 该方块（不可破坏/容器/双格结构）拒绝接受重力下落嫁接！")
                            .withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.FAIL;
            }
            String gKind = keyId.startsWith("gravity:") ? keyId.substring("gravity:".length()) : "sand";
            BlockMechanicManager.setBlockGravityKind(sl, pos, gKind);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_GRAVITY, 1.5f, 0);
        } else if ("block_solid_collision".equals(keyId)) {
            BlockMechanicManager.clearSpecificBlockFlag(sl, pos, BlockMechanicManager.BLOCK_COLLISION);
            BlockMechanicManager.clearSpecificGraftFlag(sl, pos, BlockMechanicManager.GRAFT_NO_COLLISION);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_SOLID_COLLISION, 1.5f, 0);
        } else if ("bounce_slime".equals(keyId) || "slime".equals(keyId)
                || com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_SLIME_BOUNCE.equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_BOUNCE, 1.5f, 0);
        } else if ("slippery_ice".equals(keyId) || "ice".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_SLIPPERY, 1.5f, 0);
        } else if ("sticky_honey".equals(keyId) || "honey".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_STICKY_HONEY, 1.5f, 0);
        } else if ("sticky_cobweb".equals(keyId) || "cobweb".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_STICKY_COBWEB, 1.5f, 0);
        } else if ("block_transparent".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_TRANSPARENT, 1.5f, 0);
        } else if ("block_opaque".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_OPAQUE, 1.5f, 0);
        } else if ("block_explosive".equals(keyId) || "tnt".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_EXPLOSIVE, 1.5f, 0);
        } else if ("climate_nether".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_CLIMATE_NETHER, 1.5f, 0);
        } else if ("climate_cold".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_CLIMATE_COLD, 1.5f, 0);
        } else if ("weather:rain".equals(keyId) || "weather:thunder".equals(keyId)) {
            boolean thunder = "weather:thunder".equals(keyId);
            WorldConceptSavedData.get(sl.getServer()).addBlockStormCloud(sl.getServer(), sl.dimension().location().toString(), pos, thunder);
        } else if ("world:time_stop".equals(keyId)) {
            UUID ownerId = player != null ? player.getUUID() : new UUID(0L, 0L);
            WorldConceptHandler.createTimeStopZone(sl, net.minecraft.world.phys.Vec3.atCenterOf(pos), 7.5f, 400, ownerId, pos);
        } else if (keyId != null && keyId.startsWith("sound:")) {
            String soundId = keyId.substring("sound:".length());
            BlockMechanicManager.setBlockSoundTrap(sl, pos, soundId);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_SOUND_TRAP, 1.5f, 0);
            EntityConceptRulesHandler.playGraftedSoundAt(sl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, soundId, true);
        } else if (KIND_ITEM_UNBREAKABLE.equals(tag.getString(TAG_PAPER_KIND))) {
            if (sl.getBlockState(pos).getDestroySpeed(sl, pos) < 0.0f) {
                if (interactive && player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("✦ 该方块原本即为不可破坏基底！")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
                return InteractionResult.PASS;
            }
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_HARDNESS, -1.0f, 0);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_BLAST, 1.5f, 0);
        } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_HARDNESS) {
            float h = tag.contains(TAG_BLOCK_HARDNESS) ? tag.getFloat(TAG_BLOCK_HARDNESS) : 1.5f;
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_HARDNESS, h, 0);
        } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_LIGHT) {
            int lightLvl = tag.contains(TAG_BLOCK_LIGHT) ? net.minecraft.util.Mth.clamp(tag.getInt(TAG_BLOCK_LIGHT), 1, 15) : 15;
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_LIGHT, 1.5f, lightLvl);
        } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_BLAST) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_BLAST, 1.5f, 0);
        } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_PHASE) {
            BlockMechanicManager.clearSpecificBlockFlag(sl, pos, BlockMechanicManager.BLOCK_NO_COLLISION);
            BlockMechanicManager.clearSpecificGraftFlag(sl, pos, BlockMechanicManager.GRAFT_SOLID_COLLISION);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_NO_COLLISION, 1.5f, 0);
        } else if ("plant_growth".equals(keyId)) {
            String srcCropId = tag.getString(TAG_BLOCK_SOURCE_ID);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_PLANT_GROWTH, 1.5f, 0, srcCropId);
        } else if ("fluid_flow_water".equals(keyId)) {
            if (!BlockMechanicManager.canCloneFlowBlock(sl, pos, sl.getBlockState(pos))) {
                if (interactive && player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("✦ 该方块（容器/不可破坏/非完整块/重力块）无法直接液化流淌！")
                            .withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.FAIL;
            }
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_NO_COLLISION, 1.5f, 0, "", 8);
            BlockMechanicManager.seedFlowSteps(sl, pos, 8);
            ConceptSight.sound(sl, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.9f, 1.1f);
        } else if ("fluid_flow_lava".equals(keyId)) {
            if (!BlockMechanicManager.canCloneFlowBlock(sl, pos, sl.getBlockState(pos))) {
                if (interactive && player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("✦ 该方块（容器/不可破坏/非完整块/重力块）无法直接液化流淌！")
                            .withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.FAIL;
            }
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_FLOW_LAVA | BlockMechanicManager.GRAFT_LIGHT | BlockMechanicManager.GRAFT_NO_COLLISION, 1.5f, 12, "", 8);
            BlockMechanicManager.seedFlowSteps(sl, pos, 8);
            ConceptSight.sound(sl, pos, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.9f, 1.0f);
        } else if ("fluid_flow_fire".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_FLOW_FIRE | BlockMechanicManager.GRAFT_LIGHT, 1.5f, 14);
        } else if ("water_cushion".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_WATER_CUSHION, 1.5f, 0);
        } else if ("water_extinguish".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_WATER_EXTINGUISH, 1.5f, 0);
        } else if ("lava_burn".equals(keyId) || "fire_burn".equals(keyId)) {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_BURN, 1.5f, 0);
        } else if (KIND_ITEM_FOOD.equals(tag.getString(TAG_PAPER_KIND)) || tag.contains(TAG_ITEM_FOOD_NUTRITION) || "edible_block".equals(keyId)) {
            CompoundTag foodData = new CompoundTag();
            if (KIND_ITEM_FOOD.equals(tag.getString(TAG_PAPER_KIND)) || tag.contains(TAG_ITEM_FOOD_NUTRITION)) {
                int nutrition = Math.max(1, tag.getInt(TAG_ITEM_FOOD_NUTRITION));
                float saturation = FoodEffectTransfer.saturation(tag,TAG_ITEM_FOOD_SAT);
                foodData.putInt("nutrition", nutrition);
                foodData.putFloat("saturation", saturation);
                int maxBites = tag.contains("edibleMaxBites") ? Math.max(1, tag.getInt("edibleMaxBites")) : 6;
                int bitesLeft = tag.contains("edibleBitesLeft")
                        ? net.minecraft.util.Mth.clamp(tag.getInt("edibleBitesLeft"), 1, maxBites) : maxBites;
                foodData.putInt("bitesLeft", bitesLeft);
                foodData.putInt("maxBites", maxBites);
                if (tag.contains(TAG_ITEM_FOOD_EFFECTS, Tag.TAG_LIST)) {
                    foodData.put("effects", tag.getList(TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND).copy());
                }
            } else {
                foodData.putInt("nutrition", 2);
                foodData.putFloat("saturation", 0.2f);
                int maxBites = tag.contains("edibleMaxBites") ? Math.max(1, tag.getInt("edibleMaxBites")) : 7;
                int bitesLeft = tag.contains("edibleBitesLeft")
                        ? net.minecraft.util.Mth.clamp(tag.getInt("edibleBitesLeft"), 1, maxBites) : maxBites;
                foodData.putInt("bitesLeft", bitesLeft);
                foodData.putInt("maxBites", maxBites);
            }
            BlockMechanicManager.setBlockEdibleData(sl, pos, foodData);
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_EDIBLE, 1.5f, 0);
        } else {
            BlockMechanicManager.applyBlockGraft(sl, pos, BlockMechanicManager.GRAFT_REDSTONE, 1.5f, 0);
        }
        com.abovethememe.core.conceptknife.BlockPhysicalTraits.installed(sl,pos,before,
                player != null && player.getAbilities().instabuild, stack);
        if (interactive) GraftWeave.block(player,pos,stack);
        if (interactive && keyId != null && (keyId.startsWith("gravity:") || "physics_gravity".equals(keyId))) {
            BlockPhysicsTraitHandler.tryTriggerGraftedGravityAt(sl,pos);
        }
        if ("fluid_flow_lava".equals(keyId) || "fluid_flow_fire".equals(keyId)
                || "lava_burn".equals(keyId) || "fire_burn".equals(keyId)) {
            ConceptSight.particles(sl, ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5,
                    14, 0.4, 0.3, 0.4, 0.05);
            ConceptSight.particles(sl, ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5,
                    16, 0.4, 0.35, 0.4, 0.04);
            ConceptSight.sound(sl, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1.0f, 1.0f);
        } else if ("fluid_flow_water".equals(keyId) || "water_cushion".equals(keyId) || "water_extinguish".equals(keyId)) {
            ConceptSight.particles(sl, ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                    22, 0.4, 0.3, 0.4, 0.1);
            ConceptSight.sound(sl, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.9f, 1.15f);
        }
        ConceptSight.sound(sl, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.25f);
        if (interactive && player != null && !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (ConceptBladeAttachment.isAttached(player.getItemInHand(hand))) return InteractionResultHolder.fail(player.getItemInHand(hand));
        if (SkillChannels.joining(player)) {
            if (hand!=InteractionHand.MAIN_HAND) return InteractionResultHolder.fail(player.getItemInHand(hand));
            if (player instanceof ServerPlayer sp && !SkillChannels.join(sp))
                return InteractionResultHolder.fail(player.getItemInHand(hand));
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
        }
        if (PaperAssembly.inHand(player,hand))
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
        if (player.isCreative() && hand==InteractionHand.MAIN_HAND && player.isShiftKeyDown()
                && !player.getOffhandItem().isEmpty() && !ConceptRules.special(player.getMainHandItem())
                && ConceptItemGrafting.canGraft(player.getOffhandItem(),player.getMainHandItem())
                && RightClickChoices.preview(player,null,player.getOffhandItem(),player.getMainHandItem(),false))
            return InteractionResultHolder.sidedSuccess(player.getMainHandItem(),level.isClientSide);
        if (ConceptRules.special(player.getItemInHand(hand))) return ConceptRules.use(player,hand);
        ItemStack stack = player.getItemInHand(hand);
        CompoundTag tag = StackData.getTag(stack);
        if (tag == null || tag.isEmpty()) {
            if (player instanceof ServerPlayer sp) ConceptRules.missed(sp,stack);
            return InteractionResultHolder.fail(stack);
        }
        int traitBit = tag.getInt(TAG_TRAIT_BIT);
        String kind = tag.getString(TAG_PAPER_KIND);
        String keyId = tag.getString(TAG_KEY_ID);

        if (isFluidRaycastPaperKey(keyId) || KIND_BIO_PASSIVE.equals(kind)
                || BlockEssence.isPaper(tag) || tag.contains("abovethememe:cut")) {
            var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.ANY);
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && !level.getFluidState(hit.getBlockPos()).isEmpty()) {
                var result = BlockReturn.apply(level, hit.getBlockPos(), player, stack, true);
                if (result != InteractionResult.PASS) return result.consumesAction()
                        ? InteractionResultHolder.sidedSuccess(stack, level.isClientSide) : InteractionResultHolder.fail(stack);
            }
        }
        if (player.isShiftKeyDown() && (isFluidRaycastPaperKey(keyId) || KIND_EFFECT.equals(kind) || BlockEssence.isPaper(tag) || EquipmentLoans.kind(kind))
                && isBlockGraftableTrait(kind, traitBit, keyId)) {
            var fluidHit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.ANY);
            if (fluidHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && !level.getFluidState(fluidHit.getBlockPos()).isEmpty()
                    && player.mayBuild() && level.mayInteract(player, fluidHit.getBlockPos())) {
                if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }
                InteractionResult graftRes = applyBlockGraftFromPaper(sl, sp, fluidHit.getBlockPos(), stack, traitBit, keyId, tag);
                return graftRes.consumesAction() ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
            }
        }

        if (level instanceof ServerLevel home && player instanceof ServerPlayer owner
                && !(player.isShiftKeyDown() && traitBit == ISeveredCapability.TRAIT_LOOT_TABLE && KIND_CORE.equals(kind))
                && returnToSource(home, owner, owner, stack, tag))
            return InteractionResultHolder.success(stack);

        if (isItemOnlyPaper(kind, keyId)) {
            if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (NativeMeal.paper(tag)) {
                return feedFromSheet(stack,sp,sp).consumesAction()
                        ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
            }
            Component appliedLabel = PlayerUniversalTraitHandler.applyItemTraitToEntity(sl, sp, stack);
            if (appliedLabel != null) {
                ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".json_paper.applied_perm",
                        appliedLabel).withStyle(ChatFormatting.AQUA), true);
                finishUse(sl, sp, stack);
                return InteractionResultHolder.success(stack);
            }
            ConceptRules.missed(sp,stack);
            return InteractionResultHolder.fail(stack);
        }

        if (KIND_BLOCK_UI.equals(kind)) {
            if (!player.isShiftKeyDown()) {
                if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }
                Component appliedLabel = PlayerUniversalTraitHandler.applyBlockUiToEntity(sl, sp, stack);
                if (appliedLabel != null) {
                    ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".json_paper.applied_perm",
                            appliedLabel).withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    finishUse(sl, sp, stack);
                    return InteractionResultHolder.success(stack);
                }
                ConceptRules.missed(sp,stack);
                return InteractionResultHolder.fail(stack);
            }
            var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.NONE);
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                return InteractionResultHolder.pass(stack);
            }
            if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (!tag.getBoolean(TAG_UI_REMOTE_LINK) && tag.contains(TAG_UI_BE_NBT, Tag.TAG_COMPOUND)) {
                CompoundTag beNbt = tag.getCompound(TAG_UI_BE_NBT);
                if ((beNbt.contains("Items", Tag.TAG_LIST) && !beNbt.getList("Items", Tag.TAG_COMPOUND).isEmpty())
                        || (beNbt.contains("Inventory", Tag.TAG_COMPOUND) && !beNbt.getCompound("Inventory").isEmpty())) {
                    sp.displayClientMessage(Component.literal("✦ 该 UI 纸内封存了物品，无法切换为远程链接模式！请先嫁接取出物品。")
                            .withStyle(ChatFormatting.RED), true);
                    return InteractionResultHolder.fail(stack);
                }
            }
            ItemStack editStack = stack;
            if (!sp.getAbilities().instabuild && stack.getCount() > 1) {
                editStack = stack.split(1);
                boolean next = !StackData.getOrCreateTag(editStack).getBoolean(TAG_UI_REMOTE_LINK);
                StackData.getOrCreateTag(editStack).putBoolean(TAG_UI_REMOTE_LINK, next);
                if (!sp.getInventory().add(editStack)) {
                    sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), editStack));
                }
                ConceptSight.sound(sl, sp.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8f, next ? 1.35f : 0.9f);
                ConceptSight.tell(sp, Component.literal(next
                                ? "✦ 已将单张纸切换为【远程链接原址模式】"
                                : "✦ 已将单张纸切换为【独立虚拟本体模式】")
                        .withStyle(next ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA), true);
                return InteractionResultHolder.success(stack);
            }
            boolean next = !tag.getBoolean(TAG_UI_REMOTE_LINK);
            tag.putBoolean(TAG_UI_REMOTE_LINK, next);
            ConceptSight.sound(sl, sp.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8f, next ? 1.35f : 0.9f);
            ConceptSight.tell(sp, Component.literal(next
                            ? "✦ 已切换为【远程链接原址模式】（潜行右键方块连接原址）"
                            : "✦ 已切换为【独立虚拟本体模式】（潜行右键方块安装独立机器）")
                    .withStyle(next ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA), true);
            return InteractionResultHolder.success(stack);
        }

        if ("world:time_stop".equals(keyId)) {
            if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (!player.isShiftKeyDown()) {
                Component appliedLabel = PlayerUniversalTraitHandler.applyBlockOnlyRuleToEntity(sl, sp, stack, keyId);
                if (appliedLabel != null) {
                    ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".json_paper.applied_perm",
                            appliedLabel).withStyle(ChatFormatting.AQUA), true);
                    finishUse(sl, sp, stack);
                    return InteractionResultHolder.success(stack);
                }
            }
            WorldConceptHandler.createTimeStopZone(sl, sp.position(), 7.5f, 240, sp.getUUID(), null);
            ConceptSight.tell(sp, Component.literal("✦ 已展开 7.5 格「局部时停力场」！")
                    .withStyle(ChatFormatting.AQUA), true);
            finishUse(sl, sp, stack);
            return InteractionResultHolder.success(stack);
        }

        if (WorldConceptHandler.isWorldRulePaperKey(keyId)
                || ((WorldConceptHandler.KEY_KEEP_INVENTORY.equals(keyId) || WorldConceptHandler.KEY_FORCE_DROP.equals(keyId))
                && player.isShiftKeyDown() && player.getXRot() < -20.0f)) {
            if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (WorldConceptHandler.isWorldRulePaperKey(keyId)
                    && player.isShiftKeyDown() && player.getXRot() >= -20.0f) {
                Component selfLabel = PlayerUniversalTraitHandler.applyWorldRuleToEntity(sl, sp, stack, keyId);
                if (selfLabel != null) {
                    ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".json_paper.applied_perm",
                            selfLabel).withStyle(ChatFormatting.AQUA), true);
                    finishUse(sl, sp, stack);
                    return InteractionResultHolder.success(stack);
                }
            }
            if (WorldConceptHandler.handleWorldRulePaperUse(sl, sp, stack, keyId)) {
                finishUse(sl, sp, stack);
                return InteractionResultHolder.success(stack);
            }
            if (!WorldConceptHandler.isWorldRulePaperKey(keyId)
                    || (player.isShiftKeyDown() && player.getXRot() < -20.0f)) {
                return InteractionResultHolder.fail(stack);
            }
        }

        if ("respawn_bind".equals(keyId)) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("✦ 请对着一只存活生物右键，将其绑定为你的「移动活体灵魂重生锚」！")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            return InteractionResultHolder.pass(stack);
        }

        if (isBlockOnlyRuleKey(keyId)) {
            if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            Component appliedLabel = PlayerUniversalTraitHandler.applyBlockOnlyRuleToEntity(sl, sp, stack, keyId);
            if (appliedLabel != null) {
                ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".json_paper.applied_perm",
                        appliedLabel).withStyle(ChatFormatting.AQUA), true);
                finishUse(sl, sp, stack);
                return InteractionResultHolder.success(stack);
            }
            ConceptRules.missed(sp,stack);
            return InteractionResultHolder.fail(stack);
        }

        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if ((kind.isEmpty() || KIND_CORE.equals(kind)) && traitBit == ISeveredCapability.TRAIT_LOOT_TABLE
                && !tag.contains(TAG_EFFECT_ID) && player.isShiftKeyDown()) {
            if (!extractLootDrops(sl, sp, tag.getString(TAG_LOOT_TABLE), tag.getString(TAG_ENTITY_TYPE))) {
                sp.displayClientMessage(Component.literal("✦ 该战利品表为空或无法解析！").withStyle(ChatFormatting.YELLOW), true);
                return InteractionResultHolder.fail(stack);
            }
            ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".json_paper.loot_extracted")
                    .withStyle(ChatFormatting.GOLD), true);
            finishUse(sl, sp, stack);
            return InteractionResultHolder.success(stack);
        }

        Component appliedLabel = applyPaperPermanentlyToEntity(sl, sp, stack, !sp.getAbilities().instabuild);
        if (appliedLabel != null) {
            if (keyId.startsWith("sound:")) {
                String sndId = keyId.substring("sound:".length());
                EntityConceptRulesHandler.playGraftedSoundAt(sl, sp.getX(), sp.getY() + sp.getEyeHeight() * 0.85, sp.getZ(), sndId, true);
                ConceptSight.tell(sp, Component.literal("[G] 发声  ·  攻击或受击时自动触发")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            finishUse(sl, sp, stack);
            return InteractionResultHolder.success(stack);
        }
        if (KIND_ITEM_ENCH.equals(kind))
            sp.displayClientMessage(Component.literal("附魔已存在、已满或未加载。可先从自身面板切回原附魔。")
                    .withStyle(ChatFormatting.YELLOW),true);
        else ConceptRules.missed(sp,stack);
        return InteractionResultHolder.fail(stack);
    }

    public static boolean isBeneficialOrCooperativePaper(ItemStack stack) {
        CompoundTag tag = StackData.getTag(stack);
        if (tag == null) {
            return false;
        }
        String kind = tag.getString(TAG_PAPER_KIND);
        String keyId = tag.getString(TAG_KEY_ID);
        int traitBit = tag.getInt(TAG_TRAIT_BIT);
        if (KIND_ITEM_ENCH.equals(kind)) {
            var enchantment = com.abovethememe.core.conceptknife.ItemEnchantments.resolve(tag);
            return enchantment != null && !com.abovethememe.port.Port.curse(enchantment);
        }
        if (KIND_BLOCK_UI.equals(kind) || KIND_ITEM_UNBREAKABLE.equals(kind)
                || KIND_FACTION.equals(kind) || KIND_MOD_NBT.equals(kind)
                || KIND_ITEM_FOOD.equals(kind) || tag.contains(TAG_ITEM_FOOD_NUTRITION)) {
            return true;
        }
        if (KIND_EFFECT.equals(kind) || tag.contains(TAG_EFFECT_ID)) {
            ResourceLocation effId = ResourceLocation.tryParse(tag.getString(TAG_EFFECT_ID));
            MobEffect eff = effId != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(effId) : null;
            return eff != null && eff.isBeneficial();
        }
        if (KIND_MOD_ATTR.equals(kind) || KIND_ITEM_ATTR.equals(kind)) {
            return tag.getDouble(TAG_MOD_VALUE) > 0.0;
        }
        if (KIND_MOD_GOAL.equals(kind)) {
            return tag.getString(TAG_KEY_ID).contains("|");
        }
        if (KIND_NATIVE_SKILL.equals(kind) || KIND_NATIVE_ON_HIT.equals(kind)) {
            return true;
        }
        if (KIND_ITEM_SPECIAL.equals(kind)) {
            return !"item_prop:fragile".equals(keyId) && !"pearl:recoil".equals(keyId) && !"skill:buff".equals(keyId);
        }
        if (KIND_BIO_PASSIVE.equals(kind)) {
            return !NativeMobMechanicEngine.BIO_KINDNESS_MEME.equals(keyId)
                    && !EntityConceptRulesHandler.BIO_HATRED_MAGNET.equals(keyId)
                    && !EntityConceptRulesHandler.BIO_HEAVY_GRAVITY.equals(keyId)
                    && !NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN.equals(keyId)
                    && !NativeMobMechanicEngine.BIO_WATER_SENSITIVE.equals(keyId)
                    && !NativeMobMechanicEngine.BIO_MADUBIAO_MEME.equals(keyId)
                    && !NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY.equals(keyId)
                    && !NativeMobMechanicEngine.BIO_FLAT_2D.equals(keyId)
                    && !NativeMobMechanicEngine.BIO_IMPOSTOR_MIMICRY.equals(keyId);
        }
        if (KIND_BLOCK_TRAIT.equals(kind)) {
            return !keyId.contains("lava") && !keyId.contains("fire") && !keyId.contains("tnt")
                    && !keyId.contains("cobweb") && !keyId.contains("wither");
        }
        if ("portal_pair".equals(keyId) || "world:time_stop".equals(keyId) || "respawn_bind".equals(keyId)
                || com.abovethememe.core.conceptknife.WorldConceptHandler.isWorldRulePaperKey(keyId)
                || com.abovethememe.core.conceptknife.WorldConceptHandler.KEY_KEEP_INVENTORY.equals(keyId)
                || com.abovethememe.core.conceptknife.EntityConceptRulesHandler.BIO_SCALE.equals(keyId)
                || com.abovethememe.core.conceptknife.EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS.equals(keyId)
                || keyId.startsWith("block_") || "bounce_slime".equals(keyId)
                || "slippery_ice".equals(keyId) || "sticky_honey".equals(keyId)
                || keyId.startsWith("weather:") || keyId.startsWith("climate_")
                || "physics_gravity".equals(keyId)) {
            return true;
        }
        if (KIND_CORE.equals(kind) || KIND_MOD_MECH.equals(kind) || kind.isEmpty()) {
            return traitBit == ISeveredCapability.TRAIT_IMMUNITIES
                    || traitBit == ISeveredCapability.TRAIT_PHYSICS
                    || traitBit == ISeveredCapability.TRAIT_ATTRIBUTES
                    || traitBit == ISeveredCapability.TRAIT_AI_GOALS
                    || traitBit == ISeveredCapability.TRAIT_TRUE_DAMAGE
                    || traitBit == ISeveredCapability.TRAIT_REBIRTH_SUMMON
                    || traitBit == ISeveredCapability.TRAIT_MODEL_TEXTURE
                    || traitBit == ISeveredCapability.TRAIT_DAMAGE_CAP
                    || traitBit == ISeveredCapability.TRAIT_REGEN_COLONY
                    || traitBit == ISeveredCapability.TRAIT_BLOCK_HARDNESS
                    || traitBit == ISeveredCapability.TRAIT_BLOCK_LIGHT
                    || traitBit == ISeveredCapability.TRAIT_BLOCK_BLAST
                    || traitBit == ISeveredCapability.TRAIT_BLOCK_PHASE
                    || traitBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL
                    || traitBit == ISeveredCapability.TRAIT_LOOT_TABLE
                    || "physics_gravity".equals(keyId)
                    || "physics_zero_g".equals(keyId);
        }
        return keyId != null && keyId.startsWith("sound:");
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (ConceptBladeAttachment.isAttached(stack)) return InteractionResult.FAIL;
        if (PaperAssembly.channel(stack,player,target)) return InteractionResult.sidedSuccess(player.level().isClientSide);
        if (ConceptRules.special(stack)) return ConceptRules.touch(player,stack,target);
        CompoundTag tag = StackData.getTag(stack);
        String kind = tag != null ? tag.getString(TAG_PAPER_KIND) : "";
        String keyId = tag != null ? tag.getString(TAG_KEY_ID) : "";
        if (!target.isAlive() || (target instanceof Player tp && tp.isSpectator())) {
            return InteractionResult.CONSUME;
        }
        if (!(target instanceof Player) && com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_WORLD_PARASITISM.equals(keyId)) {
            return InteractionResult.PASS;
        }
        if ("respawn_bind".equals(keyId)) {
            if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.sidedSuccess(player.level().isClientSide);
            }
            if (target instanceof Player tp && tp != sp && !isBeneficialOrCooperativePaper(stack)) {
                return InteractionResult.CONSUME;
            }
            SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
                cap.setRespawnAnchorEntityUuid(target.getUUID());
                cap.setRespawnAnchorDim(sl.dimension().location().toString());
                cap.setRespawnAnchorLastPos(target.getX(), target.getY() + 0.15, target.getZ());
                SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                ConceptKnifeDispatcher.syncSever(sp);
            });
            ConceptSight.particles(sl, ParticleTypes.PORTAL, target.getX(), target.getY() + 0.6, target.getZ(), 24, 0.35, 0.4, 0.35, 0.12);
            ConceptSight.sound(sl, target.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1.0f, 1.3f);
            GraftWeave.graft(sp,target,stack);
            ConceptSight.tell(sp, Component.literal("✦ 已将你的重生点绑定到移动目标「" + target.getDisplayName().getString() + "」！")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl)) {
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        boolean stealthToPlayer = player.isShiftKeyDown() && target instanceof ServerPlayer tp && tp != player;
        if (returnToSource(sl, player, target, stack, tag)) return InteractionResult.SUCCESS;
        if (!isBeneficialOrCooperativePaper(stack)
                && player instanceof ServerPlayer sp && target instanceof Player tp && tp != sp
                && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, tp)) {
            sp.displayClientMessage(Component.literal("✦ 当前目标处于不可攻击/关PvP/保护状态！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }

        if (NativeMeal.paper(tag)) return feedFromSheet(stack,player,target);
        Component graftedLabel = applyPaperPermanentlyToEntity(sl, target, stack, !player.getAbilities().instabuild);
        if (graftedLabel == null) {
            if (KIND_ITEM_ENCH.equals(kind))
                player.displayClientMessage(Component.literal("目标附魔已存在、已满或未加载，保留原纸。")
                        .withStyle(ChatFormatting.YELLOW),true);
            else ConceptRules.missed(player,stack);
            return InteractionResult.FAIL;
        }

        GraftWeave.graft(player,target,stack);
        if (!stealthToPlayer) {
            if (keyId.startsWith("sound:")) {
                EntityConceptRulesHandler.playGraftedSoundAt(sl, target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(),
                        keyId.substring("sound:".length()), true);
            }
            com.abovethememe.core.resonance.RuleEcho.graft(sl, target, stack);
            ConceptSight.sound(sl, target.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.25f);
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean returnToSource(ServerLevel level, Player player, LivingEntity target,
                                          ItemStack paper, CompoundTag tag) {
        if (!EntityReturn.restore(target, tag)) return false;
        GraftWeave.graft(player, target, paper,true);
        ConceptSight.sound(level, target.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.25f);
        if (!player.getAbilities().instabuild) paper.shrink(1);
        return true;
    }

    /**
     * Applies ANY trait paper (Entity JSON, Mod Law, Mod Attr, Mod AI Goal, Mod NBT, Block Trait,
     * Food, Potion Effect, Enchantment, or Special Skill) PERMANENTLY onto a living entity!
     */
    @Nullable
    public static Component applyPaperPermanentlyToEntity(ServerLevel sl, LivingEntity target, ItemStack paper) {
        return applyPaperPermanentlyToEntity(sl, target, paper, true);
    }

    @Nullable
    private static Component applyPaperPermanentlyToEntity(ServerLevel sl, LivingEntity target, ItemStack paper, boolean returnable) {
        if (ConceptBladeAttachment.isAttached(paper)) return null;
        if (ConceptRules.special(paper)) return null;
        CompoundTag tag = StackData.getOrCreateTag(paper);
        String kind = tag.getString(TAG_PAPER_KIND);
        String keyCheck = tag.getString(TAG_KEY_ID);
        if (EntityReturn.restore(target, tag)) return paper.getHoverName();
        if (!SkillAssessment.available(tag)) return null;
        if (FluidBody.matches(keyCheck)) return FluidBody.learn(target,paper);
        if (("fluid_flow_water".equals(keyCheck) || "fluid_flow_lava".equals(keyCheck) || "fluid_flow_fire".equals(keyCheck))
                && FluidBody.conflicts(target,keyCheck)) return null;
        if (BlockEssence.isPaper(tag)) return BlockEssence.learn(target,tag);
        if (KIND_BLOCK_UI.equals(kind)) {
            return com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.applyBlockUiToEntity(sl, target, paper);
        }
        if (isItemOnlyPaper(kind, keyCheck)) {
            return com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.applyItemTraitToEntity(sl, target, paper);
        }
        if (isBlockOnlyRuleKey(keyCheck)) {
            return com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.applyBlockOnlyRuleToEntity(sl, target, paper, keyCheck);
        }
        if (WorldConceptHandler.isWorldRulePaperKey(keyCheck)) {
            return com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.applyWorldRuleToEntity(sl, target, paper, keyCheck);
        }
        int checkBit = tag.getInt(TAG_TRAIT_BIT);
        if ((kind.isEmpty() || KIND_CORE.equals(kind)) && checkBit == ISeveredCapability.TRAIT_LOOT_TABLE
                && !tag.contains(TAG_EFFECT_ID) && tag.contains(TAG_LOOT_TABLE)) {
            return com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.applyLootTableToEntity(sl, target, paper);
        }
        int perm = ISeveredCapability.PERMANENT_DURATION;

        // 1. Stolen Potion Effect -> permanent passive effect
        if (KIND_EFFECT.equals(kind) || tag.contains(TAG_EFFECT_ID)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_EFFECT_ID));
            MobEffect eff = id != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id) : null;
            if (eff == null) {
                return null;
            }
            int amp = tag.getInt(TAG_EFFECT_AMP);
            var initial = new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 120, amp, true, false);
            return com.abovethememe.core.conceptknife.DoseMemory.install(target, id.toString(), tag, initial)
                    ? eff.getDisplayName() : null;
        }

        // 2. Stolen Food Paper used on self -> eat immediately!
        if (KIND_ITEM_FOOD.equals(kind) || tag.contains(TAG_ITEM_FOOD_NUTRITION)) {
            if (target instanceof Player p) {
                p.getFoodData().eat(Math.max(1, tag.getInt(TAG_ITEM_FOOD_NUTRITION)),
                        FoodEffectTransfer.saturation(tag,TAG_ITEM_FOOD_SAT));
            } else {
                target.heal(Math.max(4.0f, tag.getInt(TAG_ITEM_FOOD_NUTRITION)));
            }
            FoodEffectTransfer.applyIngredients(target,tag.getList(TAG_ITEM_FOOD_EFFECTS,Tag.TAG_COMPOUND));
            return Component.literal("食物精华");
        }

        // 3. Stolen Mod/Item Attribute -> permanent custom attribute modifier
        if (KIND_MOD_ATTR.equals(kind) || KIND_ITEM_ATTR.equals(kind)) {
            String attrId = tag.getString(TAG_KEY_ID);
            if (attrId.isEmpty()) {
                return null;
            }
            int op = tag.contains(TAG_ITEM_OP, Tag.TAG_INT) ? tag.getInt(TAG_ITEM_OP) : 0;
            String storageKey = com.abovethememe.core.conceptknife.LivingAttributes.storageKey(attrId, op);
            double val = tag.getDouble(TAG_MOD_VALUE);
            if (storageKey == null || !Double.isFinite(val) || val == 0.0
                    || !net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.containsKey(ResourceLocation.tryParse(attrId))) return null;
            var cap = SeveredCapabilityProvider.get(target).orElse(null);
            if (cap == null) return null;
            double sum = cap.getBorrowedCustomAttributes().getOrDefault(storageKey, 0.0) + val;
            if (!Double.isFinite(sum)) return null;
            cap.putBorrowedCustomAttribute(storageKey, sum);
            ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
            return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
        }

        // 4. Stolen Mod Goal or Item Special Skill -> permanent skill key
        if (KIND_MOD_GOAL.equals(kind) || KIND_ITEM_SPECIAL.equals(kind)) {
            String skillKey = tag.getString(TAG_KEY_ID);
            if (skillKey.isEmpty() || "skill:buff".equals(skillKey)) {
                return null;
            }
            if (KIND_MOD_GOAL.equals(kind) && !skillKey.contains("|")) {
                return null;
            }
            String label = tag.getString(TAG_DISPLAY_LABEL);
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedSkillKey(skillKey);
                if (KIND_MOD_GOAL.equals(kind) && skillKey.contains("|")) {
                    cap.addBorrowedActiveSkill(skillKey);
                    SkillInk.learn(cap, skillKey, tag);
                }
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal(label.isEmpty() ? skillKey : label);
        }

        // 4b. True Native On-Hit Proxy -> permanent attack inheritance
        if (KIND_NATIVE_ON_HIT.equals(kind)) {
            String entId = tag.getString(TAG_KEY_ID);
            if (entId.isEmpty()) {
                return null;
            }
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedNativeOnHitEntity(entId);
                SkillInk.learn(cap, "native_hit:" + entId, tag);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
        }

        // 4c. Native Active Skill [G] -> permanent castable skill
        if (KIND_NATIVE_SKILL.equals(kind)) {
            if (com.abovethememe.core.conceptknife.ItemPowerActivation.isPower(kind, tag.getString(TAG_KEY_ID))) {
                CompoundTag power = com.abovethememe.core.conceptknife.ItemPowerActivation.sanitize(tag);
                if (power.isEmpty()) return null;
                ItemStack normalized = paper.copy();
                StackData.setTag(normalized, power);
                return PlayerUniversalTraitHandler.applyItemTraitToEntity(sl, target, normalized);
            }
            String skillSpec = tag.getString(TAG_KEY_ID);
            var cap = SeveredCapabilityProvider.get(target).orElse(null);
            if (skillSpec.isEmpty() || cap == null || cap.getBorrowedActiveSkills().contains(skillSpec)) return null;
            if (SkillAssessment.originalBreath(skillSpec,target)) {
                // Names change on rename or on another language client. Match the source type.
                if (!cap.getSeveredKeys().removeIf(k -> k.startsWith("active_skill:dragon_breath|iceandfire:"))) return null;
            } else {
                cap.addBorrowedActiveSkill(skillSpec);
                SkillInk.learn(cap, skillSpec, tag);
                EntityReturn.lend(cap, "active_skill:" + skillSpec, tag);
            }
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
            return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
        }

        // 4d. Real Biological Passive -> permanent physiology / parasite convert / evolution / MEME-001
        if (KIND_BIO_PASSIVE.equals(kind)) {
            String passive = tag.getString(TAG_KEY_ID);
            if (passive.isEmpty()) {
                return null;
            }
            if (com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_KINDNESS_MEME.equals(passive)) {
                if (com.abovethememe.core.kindness.KindnessManager.isWorldContained(sl)) {
                    return null;
                }
                com.abovethememe.core.kindness.KindnessManager.infectEntity(target, null, true);
                return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
            }
            if (com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_FLAT_2D.equals(passive)) {
                com.abovethememe.core.dayun.DayunManager.flattenEntityTo2d(sl, target, null, false);
                return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
            }
            if (com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_IMPOSTOR_MIMICRY.equals(passive)) {
                if (target instanceof ServerPlayer spTarget) {
                    com.abovethememe.core.impostor.ImpostorManager.addAssimilation(sl, spTarget, 35.0f);
                } else {
                    com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(target).ifPresent(mCap -> {
                        mCap.setAfflicted(true);
                        mCap.setProgress(Math.min(100.0f, mCap.getProgress() + 35.0f));
                        com.abovethememe.capability.mimicry.MimicryCapabilityEvents.syncToClient(target);
                    });
                }
                return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
            }
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.getSeveredKeys().remove("bio:" + passive);
                    cap.getSeveredKeys().remove(passive);
                    if (NativeMobMechanicEngine.BIO_FLIGHT.equals(passive)) {
                        target.getPersistentData().remove("abovethememe:severed_flight");
                    }
                    EntityReturn.lend(cap, "bio:" + passive, tag);
                cap.addBorrowedBioPassive(passive);
                    if (EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE.equals(passive)) {
                        cap.getSeveredKeys().remove(EntityConceptRulesHandler.KEY_SEVERED_ATTACK);
                    } else if (EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS.equals(passive)) {
                        cap.getSeveredKeys().remove(EntityConceptRulesHandler.KEY_SEVERED_DEFENSE);
                    } else if (EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME.equals(passive)) {
                        cap.getSeveredKeys().remove(EntityConceptRulesHandler.KEY_SEVERED_INVULN);
                    }
                    if (NativeMobMechanicEngine.BIO_CHICKEN_EGG.equals(passive)) {
                        cap.addBorrowedActiveSkill("lay_egg|minecraft:chicken|鸡·产蛋/投蛋");
                    } else if (NativeMobMechanicEngine.BIO_ENDERMAN_CARRY.equals(passive)) {
                        cap.addBorrowedActiveSkill("enderman_carry|minecraft:enderman|末影徒手搬运方块");
                    } else if (NativeMobMechanicEngine.BIO_VILLAGER_TRADE.equals(passive)) {
                        if (tag.contains(NativeMobMechanicEngine.TAG_VILLAGER_OFFERS, Tag.TAG_COMPOUND)) {
                            cap.setBorrowedVillagerOffers(tag.getCompound(NativeMobMechanicEngine.TAG_VILLAGER_OFFERS).copy());
                            NativeMobMechanicEngine.invalidatePortableMerchantCache(target.getUUID());
                        }
                        cap.addBorrowedActiveSkill("villager_trade|minecraft:villager|随身村民交易");
                    } else if (NativeMobMechanicEngine.BIO_SNOW_TRAIL.equals(passive)) {
                        cap.addBorrowedActiveSkill("snow_volley|minecraft:snow_golem|冰霜雪球三连发");
                    } else if (NativeMobMechanicEngine.BIO_WITHER_STORM_TRACTOR.equals(passive)) {
                        cap.addBorrowedActiveSkill("wither_storm_tractor|witherstormmod:wither_storm|凋灵风暴·牵引光束");
                    } else if (NativeMobMechanicEngine.BIO_WITHER_STORM_DEVOUR.equals(passive)) {
                        cap.addBorrowedActiveSkill("wither_storm_devour|witherstormmod:wither_storm|凋灵风暴·方块簇吞噬轰击");
                    }
                    NativeMobMechanicEngine.refreshEvolutionAttributes(target);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
        }

        // 4e. Faction Affinity -> whole faction ignores player unless provoked
        if (KIND_FACTION.equals(kind)) {
            String factionKey = tag.getString(TAG_KEY_ID);
            if (factionKey.isEmpty()) {
                return null;
            }
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedFactionNamespace(factionKey);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
        }

        // 4f. Concept Rules (Scale, Clouds, Sound, Hatred Magnet, Stealth, Body Transparency/Explosive, Climate, Loot rules)
        if (KIND_CONCEPT_RULE.equals(kind) || (KIND_BLOCK_TRAIT.equals(kind) && !tag.getString(TAG_KEY_ID).isEmpty()
                && isEntityMappedRuleKey(tag.getString(TAG_KEY_ID)))) {
            String ruleKey = tag.getString(TAG_KEY_ID);
            if (EntityConceptRulesHandler.BIO_SCALE.equals(ruleKey)) {
                var size=SeveredCapabilityProvider.get(target).orElse(null);
                if (size==null) return null;
                float factor = tag.contains(TAG_SCALE_FACTOR) ? tag.getFloat(TAG_SCALE_FACTOR) : 1.55f;
                if (tag.contains(TAG_TARGET_HEIGHT) && tag.getFloat(TAG_TARGET_HEIGHT) > 0.1f) {
                    factor = EntityConceptRulesHandler.computeScaleFactorForHeight(
                            tag.getFloat(TAG_TARGET_HEIGHT),
                            EntityConceptRulesHandler.getUnscaledHeight(target));
                }
                if (!Float.isFinite(factor) || factor<=0) return null;
                float before=size.getCustomScaleFactor();
                String slot="bio:"+EntityConceptRulesHandler.BIO_SCALE;
                if (!size.hasSeveredKey(slot) && Math.abs(before-factor)<.0001f) {
                    if (target instanceof ServerPlayer player && Math.abs(factor-1f)<.0001f
                            && com.abovethememe.core.conceptknife.PlayerMeasures.rememberHeight(player,tag))
                        return Component.literal("标准身高 · V 选择，G 恢复");
                    return null;
                }
                EntityConceptRulesHandler.applyCustomScale(target, factor);
                if (size.getCustomScaleFactor()==before && Math.abs(before-factor)>=.0001f) return null;
                if (size.getSeveredKeys().remove(slot)) ConceptKnifeDispatcher.syncAndPersist(target,size);
                return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
            }
            if ("block_opaque".equals(ruleKey)) {
                var body=SeveredCapabilityProvider.get(target).orElse(null);
                if (body==null || body.getBorrowedBioPassives().contains(PlayerUniversalTraitHandler.BIO_OPAQUE)) return null;
                target.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);
                target.setInvisible(false);
                body.removeBorrowedBioPassive(EntityConceptRulesHandler.BIO_TRANSPARENT_BODY);
                EntityReturn.lend(body,"bio:"+PlayerUniversalTraitHandler.BIO_OPAQUE,tag);
                body.addBorrowedBioPassive(PlayerUniversalTraitHandler.BIO_OPAQUE);
                SeveredCapabilityProvider.syncToPersistentData(target,body);
                ConceptKnifeDispatcher.syncSever(target);
                return Component.literal("不透明遮光性（持续显形）");
            }
            if ("physics_gravity".equals(ruleKey)) {
                int gravityAxis = com.abovethememe.core.conceptknife.DirectionRules.state(tag);
                target.removeEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
                target.setNoGravity(false);
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    boolean hadSeveredOrBorrowed = cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)
                            || cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS);
                    ConceptKnifeDispatcher.restoreSeveredCoreTrait(target, cap, ISeveredCapability.TRAIT_PHYSICS);
                    cap.removeBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS);
                    com.abovethememe.core.conceptknife.GravityAxis.set(target,gravityAxis);
                    if (!hadSeveredOrBorrowed && gravityAxis==0) {
                        cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_HEAVY_GRAVITY);
                        target.setDeltaMovement(target.getDeltaMovement().x, Math.min(target.getDeltaMovement().y, -1.6), target.getDeltaMovement().z);
                        target.hurtMarked = true;
                    }
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal("重力概念 (Gravity)");
            }
            if ("block_solid_collision".equals(ruleKey)) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_PHASE);
                    cap.putBorrowedCustomAttribute("minecraft:generic.armor",
                            Math.max(4.0, cap.getBorrowedCustomAttributes().getOrDefault("minecraft:generic.armor", 0.0)));
                    cap.putBorrowedCustomAttribute("minecraft:generic.knockback_resistance",
                            Math.max(1.0, cap.getBorrowedCustomAttributes().getOrDefault("minecraft:generic.knockback_resistance", 0.0)));
                    ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal("实体碰撞体（稳固磐石）");
            }
            if ("weather:rain".equals(ruleKey) || "weather:thunder".equals(ruleKey)) {
                String cMode = "weather:thunder".equals(ruleKey) ? "thunder" : "rain";
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.setPersonalCloudMode(cMode);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal("thunder".equals(cMode) ? "随身雷暴乌云" : "随身降雨乌云");
            }
            if (ruleKey.startsWith("sound:")) {
                String sndId = ruleKey.substring("sound:".length());
                String srcName = tag.getString(TAG_SOURCE_NAME);
                String dispLabel = tag.getString(TAG_DISPLAY_LABEL);
                String voiceTitle = !srcName.isEmpty() ? srcName : (!dispLabel.isEmpty() ? dispLabel : sndId);
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    if ("minecraft:block.stone.step".equals(sndId)
                            && cap.getSeveredKeys().remove("bio:" + EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS)) {
                        // Pasting footstep vibration onto a silenced entity restores footsteps
                    } else {
                        cap.getSeveredKeys().remove("bio:" + EntityConceptRulesHandler.BIO_VOICE);
                        target.setSilent(false);
                        cap.setGraftedSoundId(sndId);
                        cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("voice_mimic|"));
                        cap.addBorrowedActiveSkill("voice_mimic|" + sndId + "|发声 · " + voiceTitle);
                    }
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
            }
            String mappedBlockSp = switch (ruleKey) {
                case "bounce_slime" -> "slime";
                case "slippery_ice" -> "ice";
                case "sticky_honey" -> "honey";
                case "sticky_cobweb" -> "cobweb";
                default -> "";
            };
            if (!mappedBlockSp.isEmpty()) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, perm);
                    cap.addBorrowedBlockSpecial(mappedBlockSp, "");
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal(shortBlockSpecialTitle(ruleKey));
            }
            String mappedBio = mapConceptRuleToBioPassive(ruleKey);
            if (!mappedBio.isEmpty()) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    EntityReturn.lend(cap, "bio:" + mappedBio, tag);
                    if (EntityConceptRulesHandler.BIO_TRANSPARENT_BODY.equals(mappedBio))
                        cap.removeBorrowedBioPassive(PlayerUniversalTraitHandler.BIO_OPAQUE);
                    cap.addBorrowedBioPassive(mappedBio);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                String lbl = tag.getString(TAG_DISPLAY_LABEL);
                return Component.literal(lbl.isEmpty() ? ruleKey : lbl);
            }
            if (KIND_CONCEPT_RULE.equals(kind)) {
                return null;
            }
        }

        // 5. Stolen Mod NBT -> universal raw state replay (same-namespace/NeoForgeData) + 13-domain semantic adaptation
        if (KIND_MOD_NBT.equals(kind)) {
            String rawKey = tag.getString(TAG_KEY_ID);
            String leafKey = rawKey;
            int hashIdx = leafKey.lastIndexOf('#');
            if (hashIdx >= 0 && hashIdx + 1 < leafKey.length()) {
                leafKey = leafKey.substring(hashIdx + 1);
            } else if (leafKey.contains(".")) {
                leafKey = leafKey.substring(leafKey.lastIndexOf('.') + 1);
            }
            String nbtKey = leafKey.toLowerCase(Locale.ROOT);
            double val = Math.max(1.0, Math.min(20.0, tag.getDouble(TAG_MOD_VALUE)));
            Tag rawVal = tag.get(TAG_RAW_NBT_VALUE);
            if (rawVal != null) {
                if (rawKey.startsWith("synched:")) {
                    com.abovethememe.core.conceptknife.ModEntityDeepInspector.setSynchedFieldValue(target, rawKey, rawVal);
                } else {
                    String srcNs = tag.getString(TAG_SOURCE_NS);
                    ResourceLocation dstId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
                    boolean sameNs = !srcNs.isEmpty() && dstId != null && srcNs.equals(dstId.getNamespace());
                    if (sameNs || rawKey.contains(".")) {
                        com.abovethememe.core.conceptknife.ModEntityDeepInspector.tryReflectivelyApplyNbtField(target, leafKey, rawVal);
                        writePersistentTagByPath(target.getPersistentData(), rawKey, rawVal);
                    }
                }
            }
            if (nbtKey.contains("shield") || nbtKey.contains("armor") || nbtKey.contains("absorb")
                    || nbtKey.contains("barrier") || nbtKey.contains("guard") || nbtKey.contains("carapace")) {
                float addAbsorb = (float) Math.min(20.0, Math.max(6.0, val * 1.5));
                target.setAbsorptionAmount(Math.max(target.getAbsorptionAmount(), addAbsorb));
                addBorrowedScalarAttr(target, "minecraft:generic.armor", Math.min(8.0, Math.max(2.0, val * 0.5)));
            } else if (nbtKey.contains("evo") || nbtKey.contains("kill") || nbtKey.contains("mutat")
                    || nbtKey.contains("biomass") || nbtKey.contains("stage") || nbtKey.contains("phase")
                    || nbtKey.contains("tier") || nbtKey.contains("rank") || nbtKey.contains("level")
                    || nbtKey.contains("adapt")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_SPORE_EVOLUTION);
                    cap.addEvolutionPoints(Math.max(3, (int) Math.round(val)));
                    NativeMobMechanicEngine.refreshEvolutionAttributes(target);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else if (nbtKey.contains("energy") || nbtKey.contains("power") || nbtKey.contains("charge")
                    || nbtKey.contains("mana") || nbtKey.contains("magic") || nbtKey.contains("arcane")
                    || nbtKey.contains("flux")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.setBorrowedEnergyPerTick(Math.max(40, cap.getBorrowedEnergyPerTick() + (int) Math.round(val * 10)));
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else if (nbtKey.contains("fire") || nbtKey.contains("flame") || nbtKey.contains("heat")
                    || nbtKey.contains("burn") || nbtKey.contains("lava") || nbtKey.contains("magma")
                    || nbtKey.contains("inferno")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("fire");
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, perm);
                    cap.addBorrowedBlockSpecial("fire_burn", "");
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else if (nbtKey.contains("ice") || nbtKey.contains("frost") || nbtKey.contains("cold")
                    || nbtKey.contains("freez") || nbtKey.contains("snow")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, perm);
                    cap.addBorrowedBlockSpecial("ice", "");
                    cap.addBorrowedImmunityFlag("freeze");
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else if (nbtKey.contains("poison") || nbtKey.contains("venom") || nbtKey.contains("toxic")
                    || nbtKey.contains("acid") || nbtKey.contains("plague") || nbtKey.contains("infect")
                    || nbtKey.contains("spore") || nbtKey.contains("sculk") || nbtKey.contains("wither")
                    || nbtKey.contains("corrupt")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("magic");
                    cap.addBorrowedImmunityFlag("poison");
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else if (nbtKey.contains("speed") || nbtKey.contains("haste") || nbtKey.contains("agil")
                    || nbtKey.contains("swift") || nbtKey.contains("dash")) {
                addBorrowedScalarAttr(target, "minecraft:generic.movement_speed", Math.min(0.12, Math.max(0.03, val * 0.008)));
            } else if (nbtKey.contains("fly") || nbtKey.contains("flight") || nbtKey.contains("wing")
                    || nbtKey.contains("hover") || nbtKey.contains("float") || nbtKey.contains("grav")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_FLIGHT);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else if (nbtKey.contains("size") || nbtKey.contains("scale") || nbtKey.contains("giant") || nbtKey.contains("titan")) {
                float nbtScale = (val > 0.05 && val < 0.99)
                        ? net.minecraft.util.Mth.clamp((float) val, EntityConceptRulesHandler.MIN_SCALE, 0.85f)
                        : net.minecraft.util.Mth.clamp((float) (1.0 + val * 0.12), 1.2f, 4.0f);
                EntityConceptRulesHandler.applyCustomScale(target, nbtScale);
            } else if (nbtKey.contains("health") || nbtKey.contains("vital") || nbtKey.contains("life")
                    || nbtKey.contains("regen") || nbtKey.contains("heal") || nbtKey.contains("blood")) {
                addBorrowedScalarAttr(target, "minecraft:generic.max_health", Math.min(40.0, Math.max(6.0, val * 2.0)));
                target.heal((float) Math.max(4.0, val));
            } else if (nbtKey.contains("rage") || nbtKey.contains("fury") || nbtKey.contains("wrath")
                    || nbtKey.contains("crit") || nbtKey.contains("dmg") || nbtKey.contains("damage")
                    || nbtKey.contains("atk") || nbtKey.contains("str") || nbtKey.contains("soul")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_CONCEPT_ATTACK_SURGE);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                addBorrowedScalarAttr(target, "minecraft:generic.attack_damage", Math.min(10.0, Math.max(2.0, val * 0.6)));
            } else if (nbtKey.contains("stealth") || nbtKey.contains("invis") || nbtKey.contains("shadow")
                    || nbtKey.contains("cloak") || nbtKey.contains("phantom")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, 200, 0, true, false));
            } else if (nbtKey.contains("invuln") || nbtKey.contains("immortal") || nbtKey.contains("god")
                    || nbtKey.contains("undying") || nbtKey.contains("aegis")) {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_CONCEPT_DEFENSE_AEGIS);
                    cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_CONCEPT_INVULN_FRAME);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            } else {
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.putBorrowedCustomAttribute("minecraft:generic.attack_damage",
                            cap.getBorrowedCustomAttributes().getOrDefault("minecraft:generic.attack_damage", 0.0)
                                    + Math.min(8.0, Math.max(2.0, val * 0.5)));
                    cap.putBorrowedCustomAttribute("minecraft:generic.armor",
                            cap.getBorrowedCustomAttributes().getOrDefault("minecraft:generic.armor", 0.0)
                                    + Math.min(8.0, Math.max(2.0, val * 0.5)));
                    ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
            }
            return Component.literal(tag.getString(TAG_DISPLAY_LABEL));
        }

        // 6. Keep the registered enchantment and let its native hooks run.
        if (KIND_ITEM_ENCH.equals(kind) || tag.contains(TAG_ITEM_ENCH_ID))
            return com.abovethememe.core.conceptknife.LivingEnchantments.give(target, paper, returnable);

        // 7. Standard Trait Bit (Core JSON, Universal Mod Mechanic Laws, Block Mechanics)
        // Only older physical sheets with an explicit key may omit the bit.
        int traitBit = coreBit(tag);
        if (traitBit==0) return null;
        String disguiseId = traitBit == ISeveredCapability.TRAIT_MODEL_TEXTURE
                ? (tag.contains(TAG_ENTITY_TYPE) && !tag.getString(TAG_ENTITY_TYPE).isEmpty()
                ? tag.getString(TAG_ENTITY_TYPE) : "minecraft:pig")
                : "";
        CompoundTag disguiseNbt = traitBit == ISeveredCapability.TRAIT_MODEL_TEXTURE && tag.contains(TAG_APPEARANCE_NBT)
                ? tag.getCompound(TAG_APPEARANCE_NBT).copy()
                : new CompoundTag();
        String keyId = tag.getString(TAG_KEY_ID);

        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            EntityReturn.lend(cap, "bit:" + traitBit, tag);
            if (traitBit == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
                ResourceLocation selfKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
                boolean revertSelf;
                if ("minecraft:player".equals(disguiseId) && target instanceof Player tp) {
                    String skinUuid = disguiseNbt.getString("abovethememe:player_uuid");
                    revertSelf = skinUuid.isEmpty() || tp.getUUID().toString().equals(skinUuid);
                } else {
                    revertSelf = selfKey != null && selfKey.toString().equals(disguiseId) && disguiseNbt.isEmpty();
                }
                if (revertSelf) {
                    cap.removeBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE);
                } else {
                    cap.addBorrowedTrait(traitBit, perm);
                    cap.setBorrowedDisguiseEntityId(disguiseId);
                    cap.setBorrowedDisguiseNbt(disguiseNbt);
                }
            } else {
                cap.addBorrowedTrait(traitBit, perm);
            }
            if (traitBit == ISeveredCapability.TRAIT_IMMUNITIES) {
                if (tag.contains(TAG_IMMUNITY_FLAGS)) {
                    String rawFlags = tag.getString(TAG_IMMUNITY_FLAGS);
                    if (rawFlags.isEmpty() || "none".equals(rawFlags)) {
                        cap.addBorrowedImmunityFlag("none");
                    } else {
                        for (String f : rawFlags.split(",")) {
                            if (!f.trim().isEmpty()) {
                                cap.addBorrowedImmunityFlag(f.trim());
                            }
                        }
                    }
                }
            } else if (traitBit == ISeveredCapability.TRAIT_PHYSICS) {
                cap.removeBorrowedBioPassive(EntityConceptRulesHandler.BIO_HEAVY_GRAVITY);
            } else if (traitBit == ISeveredCapability.TRAIT_AI_GOALS) {
                cap.addBorrowedActiveSkill("ai_dominate|minecraft:zombie|AI 仇恨支配");
            } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_PHASE) {
                cap.addBorrowedActiveSkill("phase_ghost|minecraft:vex|相位穿墙虚化");
            } else if (traitBit == ISeveredCapability.TRAIT_INFECTION_AURA && !keyId.isEmpty()) {
                cap.setBorrowedInfectionEffectId(keyId);
            } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_HARDNESS) {
                if (tag.contains(TAG_BLOCK_SOURCE_ID)) {
                    cap.setBorrowedBlockId(tag.getString(TAG_BLOCK_SOURCE_ID));
                }
                cap.setBorrowedBlockHardness(tag.contains(TAG_BLOCK_HARDNESS) ? tag.getFloat(TAG_BLOCK_HARDNESS) : 1.5f);
                cap.setEntityMineProgress(0.0f);
            } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_LIGHT) {
                int lightLvl = tag.contains(TAG_BLOCK_LIGHT) ? net.minecraft.util.Mth.clamp(tag.getInt(TAG_BLOCK_LIGHT), 1, 15) : 15;
                cap.putBorrowedCustomAttribute("block:light", lightLvl);
            } else if (traitBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL) {
                String srcBlock = tag.contains(TAG_BLOCK_SOURCE_ID) ? tag.getString(TAG_BLOCK_SOURCE_ID) : "";
                if (!keyId.isEmpty()) {
                    if ("fluid_flow_water".equals(keyId) || "fluid_flow_lava".equals(keyId) || "fluid_flow_fire".equals(keyId)) {
                        cap.removeBorrowedBlockSpecial("fluid_flow_water");
                        cap.removeBorrowedBlockSpecial("fluid_flow_lava");
                        cap.removeBorrowedBlockSpecial("fluid_flow_fire");
                        cap.setLiquidSolidifyTicks(0);
                    }
                    cap.addBorrowedBlockSpecial(keyId, srcBlock);
                }
                if (!srcBlock.isEmpty() && cap.getBorrowedBlockId().isEmpty()) {
                    cap.setBorrowedBlockId(srcBlock);
                }
                if (tag.contains(TAG_BLOCK_FE_RATE)) {
                    cap.setBorrowedEnergyPerTick(Math.max(cap.getBorrowedEnergyPerTick(), tag.getInt(TAG_BLOCK_FE_RATE)));
                }
                if ("energy_gen".equals(keyId)) {
                    cap.setBorrowedEnergyPerTick(Math.max(80, cap.getBorrowedEnergyPerTick()));
                }
                String autoSkill = resolveActiveSkillForBlockSpecial(keyId);
                if (!autoSkill.isEmpty()) {
                    cap.addBorrowedActiveSkill(autoSkill);
                }
            } else if (traitBit == ISeveredCapability.TRAIT_ATTRIBUTES) {
                double atk = tag.contains(TAG_STEAL_ATK) ? tag.getDouble(TAG_STEAL_ATK) : 6.0;
                double armorVal = tag.contains(TAG_STEAL_ARMOR) ? tag.getDouble(TAG_STEAL_ARMOR) : 12.0;
                double speed = tag.contains(TAG_STEAL_SPEED) ? tag.getDouble(TAG_STEAL_SPEED) : 0.04;
                cap.putBorrowedCustomAttribute("core:atk", atk);
                cap.putBorrowedCustomAttribute("core:armor", armorVal);
                cap.putBorrowedCustomAttribute("core:speed", speed);
                applyTempAttr(target, Attributes.ATTACK_DAMAGE.value(), ModMechanicSeverHandler.permAttrUuid("core:atk"), "Perm Borrowed Attack", atk);
                applyTempAttr(target, Attributes.ARMOR.value(), ModMechanicSeverHandler.permAttrUuid("core:armor"), "Perm Borrowed Armor", armorVal);
                applyTempAttr(target, Attributes.MOVEMENT_SPEED.value(), ModMechanicSeverHandler.permAttrUuid("core:speed"), "Perm Borrowed Speed", speed);
            }
            ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        });

        if (traitBit == ISeveredCapability.TRAIT_MODEL_TEXTURE
                || (traitBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL
                && ("fluid_flow_water".equals(keyId) || "fluid_flow_lava".equals(keyId) || "fluid_flow_fire".equals(keyId)))) {
            target.refreshDimensions();
        }
        return getTraitDisplayKey(traitBit);
    }

    public static String resolveActiveSkillForBlockSpecial(String spKind) {
        return switch (spKind == null ? "" : spKind) {
            case "chest" -> "open_chest|minecraft:chest|随身 27 格箱子";
            case "ender_chest" -> "open_ender_chest|minecraft:ender_chest|随身末影箱";
            case "crafting_table" -> "crafting_table|minecraft:crafting_table|便携工作台";
            case "anvil" -> "open_anvil|minecraft:anvil|便携铁砧";
            case "stonecutter" -> "open_stonecutter|minecraft:stonecutter|便携切石机";
            case "enchanting_table" -> "open_enchanting|minecraft:enchanting_table|便携附魔台";
            case "grindstone" -> "open_grindstone|minecraft:grindstone|便携砂轮";
            case "loom" -> "open_loom|minecraft:loom|便携织布机";
            case "bed" -> "use_bed|minecraft:red_bed|随身床·设重生点";
            case "dispenser" -> "fire_dispenser|minecraft:dispenser|随身发射器";
            case "note_block" -> "play_note|minecraft:note_block|音符盒演奏";
            case "bell" -> "ring_bell|minecraft:bell|敲钟探测袭击者";
            case "portal" -> "portal_blink|minecraft:obsidian|传送门跨维穿梭";
            case "edible_block" -> "eat_self_bite|minecraft:cake|咬自己一口回饱食";
            default -> "";
        };
    }

    private static void addBorrowedScalarAttr(LivingEntity target, String attrId, double delta) {
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            cap.putBorrowedCustomAttribute(attrId,
                    cap.getBorrowedCustomAttributes().getOrDefault(attrId, 0.0) + delta);
            ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        });
    }

    private static void writePersistentTagByPath(CompoundTag root, String path, Tag val) {
        if (root == null || path == null || path.isEmpty() || val == null) {
            return;
        }
        String[] parts = path.split("\\.");
        if (parts.length == 0) {
            return;
        }
        for (String seg : parts) {
            if (seg.isEmpty()) {
                return;
            }
        }
        CompoundTag cur = root;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!cur.contains(parts[i], Tag.TAG_COMPOUND)) {
                cur.put(parts[i], new CompoundTag());
            }
            cur = cur.getCompound(parts[i]);
        }
        cur.put(parts[parts.length - 1], val.copy());
    }

    private static boolean isEntityMappedRuleKey(String key) {
        return !mapConceptRuleToBioPassive(key).isEmpty()
                || "block_opaque".equals(key)
                || "physics_gravity".equals(key)
                || "block_solid_collision".equals(key)
                || "weather:rain".equals(key) || "weather:thunder".equals(key)
                || "bounce_slime".equals(key) || "slippery_ice".equals(key)
                || "sticky_honey".equals(key) || "sticky_cobweb".equals(key)
                || (key != null && key.startsWith("sound:"));
    }

    private static String mapConceptRuleToBioPassive(String key) {
        return switch (key == null ? "" : key) {
            case EntityConceptRulesHandler.BIO_HATRED_MAGNET -> EntityConceptRulesHandler.BIO_HATRED_MAGNET;
            case EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS -> EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS;
            case EntityConceptRulesHandler.BIO_TRANSPARENT_BODY, "block_transparent" -> EntityConceptRulesHandler.BIO_TRANSPARENT_BODY;
            case EntityConceptRulesHandler.BIO_EXPLOSIVE_BODY, "block_explosive" -> EntityConceptRulesHandler.BIO_EXPLOSIVE_BODY;
            case EntityConceptRulesHandler.BIO_CLIMATE_NETHER, "climate_nether" -> EntityConceptRulesHandler.BIO_CLIMATE_NETHER;
            case EntityConceptRulesHandler.BIO_CLIMATE_COLD, "climate_cold" -> EntityConceptRulesHandler.BIO_CLIMATE_COLD;
            case EntityConceptRulesHandler.BIO_KEEP_INVENTORY -> EntityConceptRulesHandler.BIO_KEEP_INVENTORY;
            case EntityConceptRulesHandler.BIO_FORCE_DROP -> EntityConceptRulesHandler.BIO_FORCE_DROP;
            default -> "";
        };
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack paperStack, Slot slot, ClickAction action, Player player) {
        if (ConceptBladeAttachment.isAttached(paperStack)) return false;
        if (GraftSlot.stage(player,slot,action,paperStack,slot.getItem(),false)) return true;
        if (PaperAssembly.inSlot(paperStack,slot,action,player)) return true;
        if (ConceptRules.special(paperStack)) return ConceptRules.attach(paperStack,slot,action,player);
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) {
            return false;
        }
        ItemStack target = slot.getItem();
        if (!ConceptItemGrafting.canGraft(target, paperStack)) {
            return false;
        }
        if (RightClickChoices.preview(player,slot,target,paperStack,false)) return true;
        int ink=GraftWeave.itemInk(paperStack,target);
        ItemStack grafted;
        if (target.getCount() == 1) {
            if (!ConceptItemGrafting.graftTraitOntoItem(target, paperStack)) {
                return false;
            }
            grafted = target;
            slot.set(target);
        } else {
            ItemStack single = target.copyWithCount(1);
            if (!ConceptItemGrafting.graftTraitOntoItem(single, paperStack)) {
                return false;
            }
            target.shrink(1);
            grafted = single;
            slot.set(target);
            if (!player.level().isClientSide && !player.getInventory().add(grafted)) {
                player.drop(grafted, false);
            }
        }
        com.abovethememe.photo.PhotoBlade.item(player,paperStack);
        GraftWeave.inventory(player,slot.index,ink);
        if (!player.getAbilities().instabuild) {
            paperStack.shrink(1);
        }
        if (player.level().isClientSide) {
            if (ConceptSight.canSee(player)) player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack paperStack, ItemStack other, Slot slot,
                                            ClickAction action, Player player, SlotAccess access) {
        if (ConceptBladeAttachment.isAttached(paperStack)) return false;
        if (action==ClickAction.PRIMARY && other.isEmpty()) GraftSlot.rememberPickup(player,slot);
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) {
            return false;
        }
        if (GraftSlot.stage(player,slot,action,paperStack,other,true)) return true;
        if (ConceptRules.special(paperStack)) return ConceptRules.attachReverse(paperStack,other,slot,player);
        if (!ConceptItemGrafting.canGraft(other, paperStack)) {
            return false;
        }
        if (RightClickChoices.preview(player,slot,other,paperStack,true)) return true;
        int ink=GraftWeave.itemInk(paperStack,other);
        ItemStack grafted = other.copyWithCount(1);
        if (!ConceptItemGrafting.graftTraitOntoItem(grafted, paperStack)) {
            return false;
        }
        if (paperStack.getCount() == 1 && !player.getAbilities().instabuild) {
            if (!slot.mayPlace(grafted)) {
                return false;
            }
            other.shrink(1);
            slot.set(grafted);
            access.set(other);
        } else {
            other.shrink(1);
            if (!player.getAbilities().instabuild) {
                paperStack.shrink(1);
            }
            slot.set(paperStack);
            access.set(other);
            if (!player.level().isClientSide && !player.getInventory().add(grafted)) {
                player.drop(grafted, false);
            }
        }
        com.abovethememe.photo.PhotoBlade.item(player,paperStack);
        GraftWeave.inventory(player,slot.index,ink);
        if (player.level().isClientSide) {
            if (ConceptSight.canSee(player)) player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
        }
        return true;
    }

    private static void applyTempAttr(LivingEntity target, Attribute attrType, UUID uuid, String name, double amount) {
        AttributeInstance inst = target.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attrType));
        if (inst != null) {
            Port.removeModifier(inst, uuid);
            inst.addTransientModifier(Port.modifier(uuid, name, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public static boolean extractLootDrops(ServerLevel sl, ServerPlayer sp, String lootStr) {
        return extractLootDrops(sl, sp, lootStr, "");
    }

    public static boolean extractLootDrops(ServerLevel sl, ServerPlayer sp, String lootStr,
                                           @Nullable String sourceEntityTypeId) {
        if (sl == null || sp == null || lootStr == null || lootStr.isEmpty()) {
            return false;
        }
        Entity realSource = null;
        try {
            ResourceLocation id = ResourceLocation.tryParse(lootStr);
            if (id == null || BuiltInLootTables.EMPTY.equals(id)) {
                return false;
            }
            LootTable table = sl.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,id));
            if (table == LootTable.EMPTY) {
                return false;
            }
            LootParams params;
            String path = id.getPath();
            if (path.startsWith("blocks/")) {
                Block srcBlock = resolveSourceBlockForLoot(id);
                params = new LootParams.Builder(sl)
                        .withParameter(LootContextParams.ORIGIN, sp.position())
                        .withParameter(LootContextParams.TOOL, sp.getMainHandItem())
                        .withParameter(LootContextParams.BLOCK_STATE, (srcBlock != null ? srcBlock : Blocks.STONE).defaultBlockState())
                        .withOptionalParameter(LootContextParams.THIS_ENTITY, sp)
                        .create(LootContextParamSets.BLOCK);
            } else if (path.startsWith("chests/") || path.startsWith("archaeology/") || path.startsWith("gameplay/")) {
                params = new LootParams.Builder(sl)
                        .withParameter(LootContextParams.ORIGIN, sp.position())
                        .withOptionalParameter(LootContextParams.THIS_ENTITY, sp)
                        .create(LootContextParamSets.CHEST);
            } else {
                net.minecraft.world.entity.EntityType<?> srcType = resolveSourceEntityTypeForLoot(id, sourceEntityTypeId);
                if (srcType == null || srcType == EntityType.PLAYER) {
                    return false;
                }
                realSource = srcType.create(sl);
                if (realSource == null) {
                    return false;
                }
                realSource.setPos(sp.getX(), sp.getY(), sp.getZ());
                DamageSource src = sl.damageSources().playerAttack(sp);
                params = new LootParams.Builder(sl)
                        .withParameter(LootContextParams.ORIGIN, sp.position())
                        .withParameter(LootContextParams.THIS_ENTITY, realSource)
                        .withParameter(LootContextParams.DAMAGE_SOURCE, src)
                        .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, sp)
                        .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, sp)
                        .withOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER, sp)
                        .create(LootContextParamSets.ENTITY);
            }
            List<ItemStack> items = table.getRandomItems(params);
            for (ItemStack drop : items) {
                if (!drop.isEmpty()) {
                    sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), drop));
                }
            }
            return true;
        } catch (Exception ex) {
            AboveTheMemeMod.LOGGER.warn("Failed to extract loot drops for {}: {}", lootStr, ex.toString());
            return false;
        } finally {
            if (realSource != null) {
                realSource.discard();
            }
        }
    }

    @Nullable
    private static EntityType<?> resolveSourceEntityTypeForLoot(ResourceLocation lootId, @Nullable String explicitEntityTypeId) {
        if (explicitEntityTypeId != null && !explicitEntityTypeId.isEmpty()) {
            ResourceLocation rl = ResourceLocation.tryParse(explicitEntityTypeId);
            if (rl != null) {
                EntityType<?> explicit = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
                if (explicit != null) {
                    return explicit;
                }
            }
        }
        String path = lootId.getPath();
        if (path.startsWith("entities/")) {
            ResourceLocation guess = ResourceLocation.tryBuild(lootId.getNamespace(), path.substring("entities/".length()));
            if (guess != null) {
                EntityType<?> guessed = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(guess).orElse(null);
                if (guessed != null) {
                    return guessed;
                }
            }
        }
        for (EntityType<?> candidate : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream().toList()) {
            if (lootId.equals(candidate.getDefaultLootTable())) {
                return candidate;
            }
        }
        return null;
    }

    @Nullable
    private static Block resolveSourceBlockForLoot(ResourceLocation lootId) {
        String path = lootId.getPath();
        if (path.startsWith("blocks/")) {
            ResourceLocation guess = ResourceLocation.tryBuild(lootId.getNamespace(), path.substring("blocks/".length()));
            if (guess != null) {
                Block guessed = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(guess).orElse(null);
                if (guessed != null && guessed != Blocks.AIR) {
                    return guessed;
                }
            }
        }
        for (Block candidate : net.minecraft.core.registries.BuiltInRegistries.BLOCK.stream().toList()) {
            if (lootId.equals(candidate.getLootTable())) {
                return candidate;
            }
        }
        return null;
    }

    private static InteractionResult feedFromSheet(ItemStack stack,Player user,LivingEntity target) {
        String name=StackData.getOrCreateTag(stack).getString(TAG_SOURCE_NAME);
        var result=NativeMealUse.feed(target,stack);
        if (result==NativeMealUse.Serving.FAILED) {
            user.displayClientMessage(Component.literal("现在无法食用，餐点已保留"),true);
            return InteractionResult.FAIL;
        }
        if (result==NativeMealUse.Serving.USED && !user.getAbilities().instabuild) stack.shrink(1);
        ConceptSight.tell(user, Component.literal(target.getName().getString()+" 食用了 "+name).withStyle(ChatFormatting.AQUA),true);
        return InteractionResult.SUCCESS;
    }

    private static void finishUse(ServerLevel sl, ServerPlayer sp, ItemStack stack) {
        GraftWeave.graft(sp,sp,stack);
        com.abovethememe.core.resonance.RuleEcho.graft(sl, sp, stack);
        ConceptSight.sound(sl, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.2f);
        if (!sp.isCreative()) {
            stack.shrink(1);
        }
    }

    public static Component getTraitDisplayKey(int traitBit) {
        String suffix = switch (traitBit) {
            case ISeveredCapability.TRAIT_IMMUNITIES -> "immunities";
            case ISeveredCapability.TRAIT_PHYSICS -> "physics";
            case ISeveredCapability.TRAIT_ATTRIBUTES -> "attributes";
            case ISeveredCapability.TRAIT_LOOT_TABLE -> "loot_table";
            case ISeveredCapability.TRAIT_MODEL_TEXTURE -> "model_texture";
            case ISeveredCapability.TRAIT_DAMAGE_CAP -> "damage_cap";
            case ISeveredCapability.TRAIT_TRUE_DAMAGE -> "true_damage";
            case ISeveredCapability.TRAIT_INFECTION_AURA -> "infection_aura";
            case ISeveredCapability.TRAIT_REBIRTH_SUMMON -> "rebirth_summon";
            case ISeveredCapability.TRAIT_REGEN_COLONY -> "regen_colony";
            case ISeveredCapability.TRAIT_BLOCK_HARDNESS -> "block_hardness";
            case ISeveredCapability.TRAIT_BLOCK_PHASE -> "block_phase";
            case ISeveredCapability.TRAIT_BLOCK_LIGHT -> "block_light";
            case ISeveredCapability.TRAIT_BLOCK_BLAST -> "block_blast";
            case ISeveredCapability.TRAIT_BLOCK_SPECIAL -> "block_special";
            default -> "ai_goals";
        };
        return Component.translatable("trait." + AboveTheMemeMod.MOD_ID + "." + suffix);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        if (PaperAssembly.describe(stack,tooltip)) return;
        if (ConceptRules.special(stack)) { ConceptRules.describe(stack,tooltip); return; }
        CompoundTag tag = StackData.getTag(stack);
        String kind = tag != null ? tag.getString(TAG_PAPER_KIND) : "";
        if (SkillInk.read(tag) != 1) tooltip.add(Component.literal("技能倍率 ×" +
                com.abovethememe.core.authorbrush.InkSentence.decimal(SkillInk.read(tag))).withStyle(ChatFormatting.AQUA));
        if (tag != null && !SkillAssessment.available(tag)) {
            tooltip.add(Component.literal("继续观察 · 来源未加载或已失效，保留原纸").withStyle(ChatFormatting.YELLOW));
            tooltip.add(Component.literal(tag.getString(TAG_KEY_ID)).withStyle(ChatFormatting.GRAY));
            return;
        }
        if (tag != null && tag.contains(TAG_EFFECT_ID)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_EFFECT_ID));
            MobEffect eff = id != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id) : null;
            String effName = eff != null ? eff.getDisplayName().getString() : tag.getString(TAG_EFFECT_ID);
            int ticks = tag.contains(TAG_EFFECT_DUR) ? tag.getInt(TAG_EFFECT_DUR) : 200;
            String duration = eff != null && eff.isInstantenous() ? "瞬间" : ticks == -1 ? "永久" : ticks + " 刻";
            tooltip.add(Component.literal(effName + " " + (tag.getInt(TAG_EFFECT_AMP) + 1) + " 级 · " + duration)
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("背包右键贴给食物或饮品，吃喝后作用于食用者" + FoodEffectTransfer.chanceLabel(tag))
                    .withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("贴入物品后手持或穿戴 · V 选择 · G 施放" +
                    (eff != null && eff.isBeneficial() ? "给自己" : "给瞄准目标"))
                    .withStyle(ChatFormatting.GREEN));
        } else if (tag != null && (KIND_ITEM_ENCH.equals(kind) || tag.contains(TAG_ITEM_ENCH_ID))) {
            tooltip.add(Component.literal("背包右键贴物品，手持右键赋予自己或目标生物").withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.literal("潜行右键贴方块，站上借用，离开解除").withStyle(ChatFormatting.AQUA));
        } else if (tag != null && KIND_BLOCK_UI.equals(kind)) {
            boolean remote = tag.getBoolean(TAG_UI_REMOTE_LINK);
            BlockPos rp = BlockPos.of(tag.getLong(TAG_UI_REMOTE_POS));
            tooltip.add(Component.literal("来源功能方块: " + tag.getString(TAG_BLOCK_SOURCE_ID))
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("运行模式: " + (remote
                            ? ("远程链接原址 (" + rp.getX() + ", " + rp.getY() + ", " + rp.getZ() + ")")
                            : "独立运行（潜行右键安装，原方块保留自己的库存）"))
                    .withStyle(remote ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GREEN));
            tooltip.add(Component.literal("右键空气赋予自己，潜行右键空气切换模式。")
                    .withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("已有交互的方块，空手潜行右键顶面打开机器。用概念刀取回。")
                    .withStyle(ChatFormatting.GOLD));
        } else if (tag != null && KIND_BIO_PASSIVE.equals(kind)) {
            String bioKey = tag.getString(TAG_KEY_ID);
            tooltip.add(Component.literal("真实生态/生理: " + NativeMobMechanicEngine.describeBioPassiveDetail(bioKey))
                    .withStyle(ChatFormatting.GREEN));
        } else if (tag != null && KIND_NATIVE_SKILL.equals(kind)) {
            String spec = tag.getString(TAG_KEY_ID);
            String pair = SkillChannels.pairHint(spec);
            if (!pair.isEmpty()) tooltip.add(Component.literal(pair).withStyle(ChatFormatting.YELLOW));
            String assessment = SkillAssessment.describe(spec);
            if (!assessment.isEmpty()) tooltip.add(Component.literal(assessment).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("主动绝技 [按 G 释放]: " + NativeMobMechanicEngine.extractSkillLabel(spec))
                    .withStyle(ChatFormatting.GOLD));
        } else if (tag != null && KIND_NATIVE_ON_HIT.equals(kind)) {
            tooltip.add(Component.literal("原生攻击特效: 攻击时直接触发 " + tag.getString(TAG_KEY_ID) + " 原生近战与状态")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (tag != null && KIND_FACTION.equals(kind)) {
            tooltip.add(Component.literal("阵营同化: 同阵营生物不再主动攻击你（" + tag.getString(TAG_KEY_ID) + "）")
                    .withStyle(ChatFormatting.AQUA));
        } else if (tag != null && KIND_MOD_NBT.equals(kind)) {
            tooltip.add(Component.literal("模组演化数据: " + tag.getString(TAG_KEY_ID) + "（按字段转化为护盾 / 进化点 / 过载冷却）")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (tag != null && (KIND_ITEM_FOOD.equals(kind) || tag.contains(TAG_ITEM_FOOD_NUTRITION))) {
            tooltip.add(Component.literal("可食用概念: 恢复 " + tag.getInt(TAG_ITEM_FOOD_NUTRITION) + " 饱食度（可贴物品变成食物，或潜行右键方块让方块可啃食！）")
                    .withStyle(ChatFormatting.GOLD));
        } else if (tag != null && (KIND_ITEM_UNBREAKABLE.equals(kind) || tag.getBoolean(TAG_ITEM_UNBREAKABLE))) {
            tooltip.add(Component.literal("无法破坏概念: 嫁接给任意工具或护甲永久免损耗！")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (tag != null && (KIND_ITEM_SPECIAL.equals(kind) || KIND_MOD_GOAL.equals(kind) || KIND_CONCEPT_RULE.equals(kind))) {
            tooltip.add((LoomPattern.paper(tag)
                    ? Component.literal("织布图案 · ").append(LoomPattern.name(tag.getString(TAG_SOURCE_ITEM_ID)))
                    : Component.literal("概念法则: " + tag.getString(TAG_DISPLAY_LABEL)))
                    .withStyle(ChatFormatting.AQUA));
            String kId = tag.getString(TAG_KEY_ID);
            if (WorldConceptHandler.isWorldRulePaperKey(kId) || WorldConceptHandler.KEY_KEEP_INVENTORY.equals(kId) || WorldConceptHandler.KEY_FORCE_DROP.equals(kId)) {
                tooltip.add(Component.literal("潜行仰望天空右键：将法则归还/恢复至世界；直接右键：激发个人法则之力！")
                        .withStyle(ChatFormatting.GOLD));
            } else if (UpgradePart.paper(tag)) {
                for (String line:UpgradePart.hint(tag).split("\\n"))
                    tooltip.add(Component.literal(line).withStyle(ChatFormatting.GOLD));
            } else if (MountArmor.paper(tag)) {
                for (String line:MountArmor.hint(tag).split("\\n"))
                    tooltip.add(Component.literal(line).withStyle(ChatFormatting.GOLD));
            } else if (LoomPattern.paper(tag)) {
                tooltip.add(Component.literal("宿主放入织布机图案槽 · 原图案可反复印染").withStyle(ChatFormatting.GOLD));
            } else if (com.abovethememe.core.conceptknife.NativeMeal.paper(tag)) {
                tooltip.add(Component.literal("保留原食物的动作、效果、消耗规则和返还物").withStyle(ChatFormatting.GOLD));
            } else if (com.abovethememe.core.conceptknife.ArmorShell.paper(tag)) {
                tooltip.add(Component.literal("同部位实穿优先 · 受伤消耗原甲耐久 · 耗尽后消失").withStyle(ChatFormatting.GOLD));
            } else if (com.abovethememe.core.conceptknife.IngredientPower.paper(tag)) {
                tooltip.add(Component.literal("嫁接到物品后可充当原材料，合成会消耗宿主，按配方返还容器")
                        .withStyle(ChatFormatting.GOLD));
            } else if (com.abovethememe.core.conceptknife.ItemPowerActivation.isPower(kind, kId)) {
                tooltip.add(Component.literal(ItemPowerActivation.lends(tag)
                                ? ItemPowerActivation.loanHint(tag) : "施放时沿用原物品的耐久、消耗和冷却")
                        .withStyle(ChatFormatting.GOLD));
            } else if (isBlockGraftableTrait(kind, tag.getInt(TAG_TRAIT_BIT), kId)) {
                tooltip.add(Component.literal("方块嫁接: 潜行右键世界任意方块即可直接注入生效！")
                        .withStyle(ChatFormatting.GOLD));
            }
        } else if (tag != null && (KIND_MOD_ATTR.equals(kind) || KIND_ITEM_ATTR.equals(kind))) {
            int op = tag.getInt(TAG_ITEM_OP);
            double amount = tag.getDouble(TAG_MOD_VALUE);
            String number = op == 0 ? String.format(Locale.ROOT, "%+.3f", amount)
                    : String.format(Locale.ROOT, "%+.2f%%", amount * 100) + (op == 1 ? "（基础倍率）" : "（总倍率）");
            tooltip.add(Component.literal(tag.getString(TAG_DISPLAY_LABEL) + " " + number).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("可贴物品或生物，潜行右键贴方块，站上生效").withStyle(ChatFormatting.GRAY));
        } else {
            int traitBit = coreBit(tag);
            if (traitBit==0 && (tag==null || (kind.isEmpty() && tag.getString(TAG_KEY_ID).isEmpty()) || KIND_CORE.equals(kind))) {
                tooltip.add(Component.literal("空白或残缺的纸 · 未携带有效特性").withStyle(ChatFormatting.GRAY));
                return;
            }
            if (traitBit!=0)
                tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".json_paper.trait",
                        getTraitDisplayKey(traitBit)).withStyle(ChatFormatting.YELLOW));
            if (tag != null && traitBit == ISeveredCapability.TRAIT_ATTRIBUTES && tag.contains(TAG_STEAL_ATK)) {
                tooltip.add(Component.literal(String.format(Locale.ROOT,
                                "ATK +%.1f | ARMOR +%.1f | SPD +%.2f",
                                tag.getDouble(TAG_STEAL_ATK), tag.getDouble(TAG_STEAL_ARMOR), tag.getDouble(TAG_STEAL_SPEED)))
                        .withStyle(ChatFormatting.AQUA));
            } else if (tag != null && traitBit == ISeveredCapability.TRAIT_LOOT_TABLE && tag.contains(TAG_LOOT_TABLE)) {
                tooltip.add(Component.literal(tag.getString(TAG_LOOT_TABLE)).withStyle(ChatFormatting.GOLD));
            } else if (tag != null && traitBit == ISeveredCapability.TRAIT_MODEL_TEXTURE && tag.contains(TAG_ENTITY_TYPE)) {
                tooltip.add(Component.literal("外观模型: " + tag.getString(TAG_ENTITY_TYPE)).withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (tag != null && traitBit == ISeveredCapability.TRAIT_INFECTION_AURA && tag.contains(TAG_KEY_ID)) {
                tooltip.add(Component.literal("传染效果: " + tag.getString(TAG_KEY_ID)).withStyle(ChatFormatting.GREEN));
            } else if (tag != null && traitBit == ISeveredCapability.TRAIT_IMMUNITIES && tag.contains(TAG_IMMUNITY_FLAGS)) {
                tooltip.add(Component.literal("继承免疫: " + ConceptKnifeDispatcher.describeImmunityFlags(tag.getString(TAG_IMMUNITY_FLAGS)))
                        .withStyle(ChatFormatting.AQUA));
            } else if (tag != null && traitBit == ISeveredCapability.TRAIT_BLOCK_HARDNESS) {
                float h = tag.contains(TAG_BLOCK_HARDNESS) ? tag.getFloat(TAG_BLOCK_HARDNESS) : 1.5f;
                String hDesc = h < 0.0f ? "基岩级不可破坏" : String.format(Locale.ROOT, "%.1f", h);
                tooltip.add(Component.literal("真实硬度: " + hDesc + " · 贴身按工具被挖出自身3D方块，或潜行右键方块嫁接硬度！")
                        .withStyle(ChatFormatting.AQUA));
            } else if (tag != null && traitBit == ISeveredCapability.TRAIT_BLOCK_SPECIAL && !tag.getString(TAG_KEY_ID).isEmpty()) {
                tooltip.add(Component.literal(BlockMechanicManager.describeBlockSpecialDetail(tag.getString(TAG_KEY_ID)))
                        .withStyle(ChatFormatting.AQUA));
            }
            if (tag != null && isBlockGraftableTrait(kind, traitBit, tag.getString(TAG_KEY_ID))) {
                tooltip.add(Component.literal("方块嫁接: 潜行右键世界任意方块，直接贴给该方块生效！")
                        .withStyle(ChatFormatting.GOLD));
            }
        }
        if (tag!=null && KIND_BLOCK_TRAIT.equals(kind) && "redstone".equals(tag.getString(TAG_KEY_ID))) {
            tooltip.add(Component.literal("对空右键学习 · 空主手右键铺好的红石线进入").withStyle(ChatFormatting.RED));
            tooltip.add(Component.literal("沿线移动 · 跳跃键通断 · 潜行还原").withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("中继器仅限顺向，按档位延迟，锁定时无法穿过").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("退出线路后恢复随身供电 · 也能潜行贴给方块持续供电").withStyle(ChatFormatting.GRAY));
        }
        if (FluidBody.paper(tag)) {
            tooltip.add(Component.literal("对空右键液化自己，右键生物使其液化，空桶可舀起").withStyle(ChatFormatting.GREEN));
            tooltip.add(Component.literal("贴物近战触发 · 潜行贴方块或载具，踩踏或乘坐触发").withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("换液前先切下旧形态，接触效果取决于原模组").withStyle(ChatFormatting.GRAY));
        } else if (BlockEssence.isPaper(tag)) {
            tooltip.add(Component.literal(BlockEssence.family(tag) == BlockEssence.SWITCH
                    ? "对空气右键学习 · 仅玩家可遥控红石" : "对空气右键学习 · 也可右键赋予生物").withStyle(ChatFormatting.GREEN));
            tooltip.add(Component.literal(BlockEssence.instructions(BlockEssence.family(tag), true)).withStyle(ChatFormatting.YELLOW));
            tooltip.add(Component.literal("潜行右键方块安装 · " + BlockEssence.instructions(BlockEssence.family(tag), false)).withStyle(ChatFormatting.AQUA));
        } else if (tag != null && EquipmentLoans.kind(kind)) {
            tooltip.add(Component.literal("潜行右键贴载具，乘坐时生效，持刀潜行右键取回").withStyle(ChatFormatting.GRAY));
        } else if (ItemPowerActivation.lends(tag)) {
            tooltip.add(Component.literal("持纸右键赋予自己或生物，沿用原物品的触发条件").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal("潜行右键贴方块或载具，站上或乘坐时借用").withStyle(ChatFormatting.AQUA));
            if (!ItemPowerActivation.passiveOnly(tag))
                tooltip.add(Component.literal("主动能力也可潜行空手右键方块或红石触发").withStyle(ChatFormatting.GREEN));
        } else if (UpgradePart.paper(tag)) {
            tooltip.add(Component.literal("对空从自己移植，瞄准可从生物、方块或载具移植").withStyle(ChatFormatting.AQUA));
        } else if (MountArmor.paper(tag)) {
            tooltip.add(Component.literal("潜行贴方块或载具 · 站上或乘坐时借用防御").withStyle(ChatFormatting.AQUA));
        } else if (LoomPattern.paper(tag)) {
            tooltip.add(Component.literal("图案槽留空可用已学图案、四格内生物和脚下方块的图案").withStyle(ChatFormatting.AQUA));
        } else if (com.abovethememe.core.conceptknife.NativeMeal.paper(tag)) {
            tooltip.add(Component.literal("潜行贴入方块或载具 · 潜行空主手右键享用一份").withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("直接右键自己或生物可立即喂食").withStyle(ChatFormatting.GREEN));
        } else if (tag != null && com.abovethememe.core.conceptknife.BlockSkillGrafts.supports(tag)) {
            if (KIND_EFFECT.equals(kind)) {
                tooltip.add(Component.literal("贴地面或水格可接触触发，贴蛋糕则每口生效").withStyle(ChatFormatting.GREEN));
            }
            tooltip.add(Component.literal("潜行右键贴入方块 · 潜行空手右键或红石上升沿触发")
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("船、矿车和物品展示框也可潜行右键赋予，持刀潜行右键取回")
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("多项轮流触发 · 用概念刀在方块面板逐项取回")
                    .withStyle(ChatFormatting.GRAY));
        }
        String src = tag != null ? tag.getString(TAG_SOURCE_NAME) : "";
        if (UpgradePart.paper(tag)) src=UpgradePart.name(UpgradePart.proxy(tag)).getString();
        if (!src.isEmpty()) {
            tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".json_paper.source", src)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        String kId = tag != null ? tag.getString(TAG_KEY_ID) : "";
        if (!KIND_BLOCK_UI.equals(kind)) {
            if (UpgradePart.paper(tag) || MountArmor.paper(tag) || LoomPattern.paper(tag)) {
                tooltip.add(Component.literal("持纸点物品或生物 · 右键自己 · 潜行右键方块或载具").withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (com.abovethememe.core.conceptknife.NativeMeal.paper(tag)) {
                tooltip.add(Component.literal("持纸点物品 · 对空长按右键享用 · 中途可松手").withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (com.abovethememe.core.conceptknife.ArmorShell.paper(tag)) {
                tooltip.add(Component.literal("持纸点物品或生物 · 右键自身 · 潜行右键方块").withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (com.abovethememe.core.conceptknife.IngredientPower.paper(tag)) {
                tooltip.add(Component.literal("右键自己或玩家 · V 选择，G 给主手一件物品加印记 · 也可贴给物品或方块")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (isItemOnlyPaper(kind, kId)) {
                tooltip.add(Component.literal("对空右键贴自己，点玩家贴对方。背包里拿起纸，右键贴给物品。")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (isBlockOnlyRuleKey(kId)) {
                tooltip.add(Component.literal("world:time_stop".equals(kId)
                        ? "右键学习时停，点玩家让对方学会。潜行对空右键立即展开力场。"
                        : "对空贴自己，点玩家贴对方，也可潜行右键方块。")
                        .withStyle(ChatFormatting.GRAY));
            } else if (WorldConceptHandler.isWorldRulePaperKey(kId)) {
                tooltip.add(Component.literal("贴给自己 · 副手留空，平视或看向下方，潜行右键。点玩家贴对方。")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if ("respawn_bind".equals(kId)) {
                tooltip.add(Component.literal("生物绑定：手持对着任意存活生物右键，将其设为你的移动重生锚")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else {
                tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".json_paper.hint")
                        .withStyle(ChatFormatting.GRAY));
                if (!KIND_CONCEPT_RULE.equals(kind)) {
                    tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".json_paper.graft_hint")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
    }
}

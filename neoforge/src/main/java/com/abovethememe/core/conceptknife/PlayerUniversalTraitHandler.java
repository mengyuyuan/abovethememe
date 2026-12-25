package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Universal adapter & runtime engine enabling ALL concept trait papers
 * (item-only properties/powers, Block UI, gravity/portal/time-stop block laws,
 * world/contagion laws, and loot tables) to be grafted onto players and mobs with real gameplay effects.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class PlayerUniversalTraitHandler {

    public static final String BIO_ITEM_UNBREAKABLE = "bio:item_unbreakable";
    public static final String BIO_ITEM_FRAGILE = "bio:item_fragile";
    public static final String BIO_ALWAYS_EAT = "bio:always_eat";
    public static final String BIO_ITEM_FOIL = "bio:item_foil";
    public static final String BIO_ITEM_FIRE_RESISTANT = "bio:item_fire_resistant";
    public static final String BIO_OPAQUE = "bio:opaque_body";
    public static final String BIO_ITEM_STACK_MAGNET = "bio:item_stack_magnet";
    public static final String BIO_ITEM_STACK_HEAVY = "bio:item_stack_heavy";
    public static final String BIO_ITEM_FUEL = "bio:item_fuel";
    public static final String BIO_PEARL_RECOIL = "bio:pearl_recoil";
    public static final String BIO_GRAVITY_SLAM = "bio:gravity_slam";

    public static final String BIO_RULE_NO_MOB_SPAWN = "bio:rule_no_mob_spawn";
    public static final String BIO_RULE_NO_INSOMNIA = "bio:rule_no_insomnia";
    public static final String BIO_RULE_FAST_GROWTH = "bio:rule_fast_growth";
    public static final String BIO_RULE_BONUS_DROPS = "bio:rule_bonus_drops";
    public static final String BIO_RULE_ANTI_GRIEF_AURA = "bio:rule_anti_grief_aura";
    public static final String BIO_RULE_TILE_FORTUNE = "bio:rule_tile_fortune";
    public static final String BIO_RULE_NATURAL_REGEN = "bio:rule_natural_regen";
    public static final String BIO_RULE_SOLAR_RADIANCE = "bio:rule_solar_radiance";
    public static final String BIO_RULE_LUNAR_SHADOW = "bio:rule_lunar_shadow";
    public static final String BIO_RULE_CONTAGION_IMMUNE = "bio:rule_contagion_immune";
    public static final String BIO_RULE_CONTAGION_PREFIX = "bio:rule_contagion:";
    public static final String KEY_MOB_LOOT = "rule:mob_loot";

    public static final String TAG_PLAYER_ITEM_POWERS = "abovethememe:player_item_powers";
    public static final String TAG_PLAYER_GRAFTED_UI = "abovethememe:player_grafted_ui";
    public static final String TAG_GRAFTED_LOOT_TABLE = "abovethememe:grafted_loot_table";
    public static final String TAG_GRAFTED_LOOT_ENTITY = "abovethememe:grafted_loot_entity";
    public static final String TAG_PLAYER_PORTAL_ANCHOR = "abovethememe:player_portal_anchor";
    public static final String TAG_GRAVITY_SLAM_KEY = "abovethememe:gravity_slam_key";
    public static final String TAG_NO_PEARL_RECOIL = "abovethememe:no_pearl_recoil";
    public static final String TAG_FIRE_IMMUNE_DROP = "abovethememe:fire_immune_drop";

    private static final ThreadLocal<Boolean> IN_PLAYER_ITEM_POWER = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private PlayerUniversalTraitHandler() {
    }

    // =========================================================================
    // 1. PAPER -> ENTITY / PLAYER APPLICATION HELPERS
    // =========================================================================

    @Nullable
    public static Component applyItemTraitToEntity(ServerLevel sl, LivingEntity target, ItemStack paper) {
        if (IngredientPower.paper(ConceptRules.data(paper))) return PlayerMaterials.learn(target,paper);
        if (UpgradePart.paper(StackData.getTag(paper))) return UpgradePart.learn(target,paper);
        if (MountArmor.paper(StackData.getTag(paper))) return MountArmor.learn(target,paper);
        if (LoomPattern.paper(StackData.getTag(paper))) return LoomPattern.learn(target,paper);
        if (NativeMeal.paper(StackData.getTag(paper))) {
            if (target.level()!=sl || NativeMealUse.feed(target,paper)==NativeMealUse.Serving.FAILED) return null;
            return Component.literal("食用 "+StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_SOURCE_NAME));
        }
        if (ArmorShell.paper(StackData.getTag(paper))) return ArmorShell.learn(target,paper);
        CompoundTag tag = StackData.getOrCreateTag(paper);
        String kind = tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND);
        String keyId = tag.getString(JsonTraitPaperItem.TAG_KEY_ID);
        String label = tag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);

        if (JsonTraitPaperItem.KIND_ITEM_UNBREAKABLE.equals(kind) || "unbreakable".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_ITEM_UNBREAKABLE);
                addCustomAttrFloor(cap, "minecraft:generic.armor_toughness", 4.0);
                addCustomAttrFloor(cap, "minecraft:generic.knockback_resistance", 0.5);
                ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal(label.isEmpty() ? "不灭肉身（装备自修与韧性）" : label);
        }

        if ("item_prop:fragile".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_ITEM_FRAGILE);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("脆裂诅咒（易伤折损）");
        }

        if ("food_always_eat".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_ALWAYS_EAT);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("无限食欲（随时进食转化护盾）");
        }

        if ("item_prop:foil".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_ITEM_FOIL);
                addCustomAttrDelta(cap, "minecraft:generic.luck", 1.5);
                ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("附魔辉光身躯（经验加成+幸运）");
        }

        if ("item_prop:fire_resistant".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, ISeveredCapability.PERMANENT_DURATION);
                cap.addBorrowedImmunityFlag("fire");
                cap.addBorrowedBioPassive(BIO_ITEM_FIRE_RESISTANT);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            target.clearFire();
            return Component.literal("防火耐岩浆体质");
        }

        if (keyId.startsWith("item_prop:max_stack:")) {
            int maxStack = 64;
            try {
                maxStack = Integer.parseInt(keyId.substring("item_prop:max_stack:".length()).trim());
            } catch (NumberFormatException ignored) {
            }
            final int stackLimit = maxStack;
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                if (stackLimit >= 16) {
                    cap.addBorrowedBioPassive(BIO_ITEM_STACK_MAGNET);
                    DirectionRules.installDrop(target,paper);
                    addCustomAttrDelta(cap, "minecraft:generic.movement_speed", 0.02);
                } else {
                    cap.addBorrowedBioPassive(BIO_ITEM_STACK_HEAVY);
                    addCustomAttrDelta(cap, "minecraft:generic.attack_knockback", 1.5);
                }
                ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal(stackLimit >= 16 ? "高堆叠吸物磁场" : "独一排斥重击体");
        }

        if (keyId.startsWith("item_prop:burn_time:")) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_ITEM_FUEL);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("熔炉燃魂体（随身熔炼+引燃攻击）");
        }

        if ("pearl:teleport".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedActiveSkill("pearl_teleport|minecraft:ender_pearl|末影落点瞬移");
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("末影瞬移能力");
        }

        if ("pearl:recoil".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_PEARL_RECOIL);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("末影空间反伤（受击反震）");
        }

        if (keyId.startsWith("item_power:") || tag.contains(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)) {
            boolean placement = keyId.startsWith(PlacementPower.KEY);
            if (placement && !PlacementPower.available(tag)) return null;
            if ((placement || keyId.startsWith("item_power:"))
                    && (!SkillAssessment.available(tag) || ItemPowerActivation.sanitize(tag).isEmpty())) return null;
            String itemId = tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID);
            if (itemId.isEmpty() && keyId.startsWith("item_power:")) {
                itemId = keyId.substring("item_power:".length());
            }
            if (!itemId.isEmpty()) {
                String cleanLabel = label.isEmpty() ? itemId : label;
                CompoundTag srcCaps = tag.contains("source_item_caps", Tag.TAG_COMPOUND)
                        ? tag.getCompound("source_item_caps") : null;
                if (!storePlayerItemPower(target, itemId, tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT),
                        srcCaps, cleanLabel, tag.getLong(ItemPowerActivation.READY),tag)) return null;
                final String finalItemId = itemId;
                final String finalKey = keyId.isEmpty() ? ("item_power:" + finalItemId) : keyId;
                SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                    cap.addBorrowedSkillKey(finalKey);
                    if (ItemPowerActivation.active(ItemPowerActivation.resolve(finalItemId), target instanceof Player))
                        cap.addBorrowedActiveSkill("item_power_cast|" + finalItemId + "|" + cleanLabel);
                    SeveredCapabilityProvider.syncToPersistentData(target, cap);
                    ConceptKnifeDispatcher.syncSever(target);
                });
                return Component.literal(cleanLabel);
            }
        }
        return null;
    }

    @Nullable
    public static Component applyBlockUiToEntity(ServerLevel sl, LivingEntity target, ItemStack paper) {
        CompoundTag tag = StackData.getTag(paper);
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        if (target.getPersistentData().contains(TAG_PLAYER_GRAFTED_UI) || BlockUiGraftManager.isPortableOpen(target))
            return null;
        target.getPersistentData().put(TAG_PLAYER_GRAFTED_UI, tag.copy());
        String srcId = tag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
        if (srcId.isEmpty()) {
            srcId = "minecraft:crafting_table";
        }
        String label = tag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);
        if (label.isEmpty()) {
            label = srcId;
        }
        final String finalSrc = srcId;
        final String finalLabel = label;
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("open_grafted_ui|"));
            cap.addBorrowedActiveSkill("open_grafted_ui|" + finalSrc + "|肉身界面·" + finalLabel);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        });
        return Component.literal("肉身交互界面 (" + label + ")");
    }

    @Nullable
    public static Component applyBlockOnlyRuleToEntity(ServerLevel sl, LivingEntity target, ItemStack paper, String keyId) {
        if (keyId.startsWith("gravity:")) {
            target.getPersistentData().putString(TAG_GRAVITY_SLAM_KEY, keyId);
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_HEAVY_GRAVITY);
                cap.addBorrowedBioPassive(BIO_GRAVITY_SLAM);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("重力坍缩体质（坠地重砸冲击）");
        }
        if ("portal_pair".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedActiveSkill("portal_pair_player|minecraft:obsidian|随身双端空间门");
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("随身空间门跃迁");
        }
        if ("world:time_stop".equals(keyId)) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedActiveSkill("time_stop_dome|minecraft:clock|局部时停力场");
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal("时停领域权能");
        }
        return null;
    }

    @Nullable
    public static Component applyWorldRuleToEntity(ServerLevel sl, LivingEntity target, ItemStack paper, String keyId) {
        int perm = ISeveredCapability.PERMANENT_DURATION;
        if (WorldContagionRuleHandler.isContagionRuleKey(keyId)) {
            WorldContagionRuleHandler.purgeForContagionLaw(target, keyId);
            String lbl = StackData.hasTag(paper) ? StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL) : "";
            String skillLabel = lbl.isEmpty() ? keyId : lbl;
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                cap.addBorrowedBioPassive(BIO_RULE_CONTAGION_PREFIX + keyId);
                if (WorldContagionRuleHandler.KEY_WORLD_VIRUS.equals(keyId)) {
                    cap.addBorrowedBioPassive(BIO_RULE_CONTAGION_IMMUNE);
                } else {
                    long distinctCount = cap.getBorrowedBioPassives().stream()
                            .filter(p -> p.startsWith(BIO_RULE_CONTAGION_PREFIX))
                            .distinct()
                            .count();
                    if (distinctCount >= 3) {
                        cap.addBorrowedBioPassive(BIO_RULE_CONTAGION_IMMUNE);
                    }
                }
                cap.addBorrowedActiveSkill("contagion_pulse|" + keyId + "|" + skillLabel);
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
            return Component.literal(skillLabel);
        }

        final boolean[] applied = {false};
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            switch (keyId) {
                case WorldConceptHandler.KEY_FALL_DAMAGE -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("fall");
                }
                case WorldConceptHandler.KEY_FIRE_DAMAGE -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("fire");
                    target.clearFire();
                }
                case WorldConceptHandler.KEY_DROWNING_DAMAGE -> {
                    cap.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_AQUATIC);
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("drown");
                }
                case WorldConceptHandler.KEY_FREEZE_DAMAGE -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("freeze");
                    cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_CLIMATE_COLD);
                }
                case WorldConceptHandler.KEY_FIRE_TICK -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, perm);
                    cap.addBorrowedBlockSpecial("fire_burn", "");
                }
                case WorldConceptHandler.KEY_MOB_SPAWNING -> cap.addBorrowedBioPassive(BIO_RULE_NO_MOB_SPAWN);
                case WorldConceptHandler.KEY_MOB_GRIEFING -> cap.addBorrowedBioPassive(BIO_RULE_ANTI_GRIEF_AURA);
                case WorldConceptHandler.KEY_TILE_DROPS -> {
                    cap.addBorrowedBioPassive(BIO_RULE_TILE_FORTUNE);
                    addCustomAttrDelta(cap, "minecraft:generic.luck", 2.0);
                    ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                }
                case KEY_MOB_LOOT -> cap.addBorrowedBioPassive(BIO_RULE_BONUS_DROPS);
                case WorldConceptHandler.KEY_WORLD_GRAVITY -> cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_HEAVY_GRAVITY);
                case WorldConceptHandler.KEY_NATURAL_REGEN -> cap.addBorrowedBioPassive(BIO_RULE_NATURAL_REGEN);
                case WorldConceptHandler.KEY_INSOMNIA -> {
                    cap.addBorrowedBioPassive(BIO_RULE_NO_INSOMNIA);
                    cap.putBorrowedPermanentEffect("minecraft:night_vision", 0);
                    if (target instanceof ServerPlayer sp) {
                        sp.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
                    }
                }
                case WorldConceptHandler.KEY_WARDEN_SPAWNING -> cap.addBorrowedBioPassive(EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS);
                case WorldConceptHandler.KEY_RANDOM_TICK_SPEED, WorldConceptHandler.KEY_DAYLIGHT_CYCLE ->
                        cap.addBorrowedBioPassive(BIO_RULE_FAST_GROWTH);
                case WorldConceptHandler.KEY_WATER_INFINITE -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, perm);
                    cap.addBorrowedBlockSpecial("water_extinguish", "");
                    cap.addBorrowedBlockSpecial("fluid_flow_water", "");
                    cap.setLiquidSolidifyTicks(0);
                }
                case WorldConceptHandler.KEY_LAVA_NON_INFINITE -> {
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL, perm);
                    cap.addBorrowedBlockSpecial("lava_burn", "");
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("fire");
                }
                case WorldConceptHandler.KEY_WEATHER_CLEAR, WorldConceptHandler.KEY_WEATHER_CYCLE -> {
                    cap.setPersonalCloudMode("");
                    addCustomAttrDelta(cap, "minecraft:generic.movement_speed", 0.02);
                    addCustomAttrDelta(cap, "minecraft:generic.luck", 1.0);
                    ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(target);
                }
                case WorldConceptHandler.KEY_SUN_DAY -> {
                    cap.addBorrowedBioPassive(BIO_RULE_SOLAR_RADIANCE);
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_LIGHT, perm);
                    cap.putBorrowedCustomAttribute("block:light", 15.0);
                }
                case WorldConceptHandler.KEY_MOON_NIGHT -> {
                    cap.addBorrowedBioPassive(BIO_RULE_LUNAR_SHADOW);
                    cap.putBorrowedPermanentEffect("minecraft:night_vision", 0);
                }
                case WorldConceptHandler.KEY_CLIMATE_TEMPERATE -> {
                    cap.removeBorrowedBioPassive(EntityConceptRulesHandler.BIO_CLIMATE_NETHER);
                    cap.removeBorrowedBioPassive(EntityConceptRulesHandler.BIO_CLIMATE_COLD);
                    cap.addBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES, perm);
                    cap.addBorrowedImmunityFlag("fire");
                    cap.addBorrowedImmunityFlag("freeze");
                    cap.putBorrowedPermanentEffect("minecraft:resistance", 0);
                }
                default -> {
                    return;
                }
            }
            applied[0] = true;
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        });
        if (!applied[0]) {
            return null;
        }
        if (WorldConceptHandler.KEY_WATER_INFINITE.equals(keyId)) {
            target.refreshDimensions();
        }
        String lbl = StackData.hasTag(paper) ? StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL) : "";
        return Component.literal(lbl.isEmpty() ? keyId : lbl);
    }

    @Nullable
    public static Component applyLootTableToEntity(ServerLevel sl, LivingEntity target, ItemStack paper) {
        CompoundTag tag = StackData.getTag(paper);
        String lootStr = tag != null ? tag.getString(JsonTraitPaperItem.TAG_LOOT_TABLE) : "";
        if (lootStr.isEmpty()) {
            return null;
        }
        String srcName = tag.getString(JsonTraitPaperItem.TAG_SOURCE_NAME);
        String dispName = srcName.isEmpty() ? lootStr : srcName;
        target.getPersistentData().putString(TAG_GRAFTED_LOOT_TABLE, lootStr);
        String entType = tag.getString(JsonTraitPaperItem.TAG_ENTITY_TYPE);
        if (!entType.isEmpty()) {
            target.getPersistentData().putString(TAG_GRAFTED_LOOT_ENTITY, entType);
        } else {
            target.getPersistentData().remove(TAG_GRAFTED_LOOT_ENTITY);
        }
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith("loot_burst|"));
            cap.addBorrowedActiveSkill("loot_burst|" + lootStr + "|战利品爆落·" + dispName);
            SeveredCapabilityProvider.syncToPersistentData(target, cap);
            ConceptKnifeDispatcher.syncSever(target);
        });
        return Component.literal("战利品命运印记 (" + dispName + ")");
    }

    // =========================================================================
    // 2. [G] ACTIVE SKILL DISPATCHER FOR UNIVERSAL SKILLS
    // =========================================================================

    public static boolean castUniversalSkill(ServerLevel sl, ServerPlayer player,
                                             String skillType, String paramId, String label) {
        return switch (skillType) {
            case "item_power_cast" -> ItemPowerActivation.cast(sl, player, paramId, label, player.getLookAngle());
            case "pearl_teleport" -> castPearlTeleport(sl, player);
            case "open_grafted_ui" -> openEntityGraftedUi(sl, player, player);
            case "portal_pair_player" -> castPlayerPortalPair(sl, player);
            case "time_stop_dome" -> castTimeStopDome(sl, player);
            case "loot_burst" -> castLootBurst(sl, player, paramId);
            case "contagion_pulse" -> castContagionPulse(sl, player, paramId);
            default -> false;
        };
    }

    static boolean useItemPower(ServerLevel sl, ServerPlayer player, CompoundTag entry, String label, HeldItemPower channel) {
        if (IN_PLAYER_ITEM_POWER.get() || player.isUsingItem()) return false;
        String itemId = entry.getString("itemId");
        ItemStack proxy = createProxyFromEntry(entry);
        if (proxy.isEmpty()) {
            ConceptSight.tell(player, Component.literal("✦ 找不到对应的物品权能原型：" + itemId).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (player.getCooldowns().isOnCooldown(proxy.getItem())) {
            ConceptSight.tell(player, Component.literal("✦ 「" + label + "」冷却中！").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        CompoundTag beforeTag = PowerComponents.snapshot(proxy);
        CompoundTag beforeCaps = ConceptItemGrafting.extractProxyCaps(proxy);
        ItemStack origMain = player.getMainHandItem();
        Item origProxyItem = proxy.getItem();
        int origCount = proxy.getCount();

        double blockReach = Math.max(4.5, player.blockInteractionRange());
        double entityReach = Math.max(4.5, player.entityInteractionRange());
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        BlockHitResult bhr = sl.clip(new ClipContext(eye, eye.add(look.scale(blockReach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDistSq = bhr.getType() == HitResult.Type.BLOCK ? bhr.getLocation().distanceToSqr(eye) : Double.MAX_VALUE;
        LivingEntity aimedEntity = findAimedLivingForItemInteract(sl, player, entityReach, blockDistSq);

        InteractionResult actionResult = InteractionResult.PASS;
        ItemStack resultStack = proxy;
        ItemStack heldAfter = ItemStack.EMPTY;
        boolean threwException = false;

        IN_PLAYER_ITEM_POWER.set(Boolean.TRUE);
        // An armor skill may delegate to Equipable.swapWithEquipmentSlot. Present the same
        // stack there so vanilla's equality guard leaves the real armor untouched.
        var cooldown = CooldownTransfer.watch(proxy);
        try (cooldown; var armor = origProxyItem instanceof net.minecraft.world.item.Equipable wearable
                ? BorrowedEquipment.open(player,BorrowedEquipment.index(player,wearable.getEquipmentSlot()),proxy) : null) {
            player.setItemInHand(InteractionHand.MAIN_HAND, proxy);

            if (aimedEntity != null) {
                InteractionResult entRes = proxy.interactLivingEntity(player, aimedEntity, InteractionHand.MAIN_HAND);
                if (entRes.consumesAction()) {
                    actionResult = entRes;
                    resultStack = player.getMainHandItem();
                }
            }

            if (!actionResult.consumesAction() && bhr.getType() == HitResult.Type.BLOCK
                    && player.mayBuild() && sl.mayInteract(player, bhr.getBlockPos())) {
                UseOnContext uoc = new UseOnContext(player, InteractionHand.MAIN_HAND, bhr);
                InteractionResult firstRes = proxy.onItemUseFirst(uoc);
                if (firstRes.consumesAction()) {
                    actionResult = firstRes;
                    resultStack = player.getMainHandItem();
                } else {
                    InteractionResult useOnRes = proxy.useOn(uoc);
                    if (useOnRes.consumesAction()) {
                        actionResult = useOnRes;
                        resultStack = player.getMainHandItem();
                    }
                }
            }

            if (!actionResult.consumesAction()) {
                try (var grip = WeaponUseProfile.grip(player,proxy)) {
                    InteractionResultHolder<ItemStack> useRes = proxy.use(sl, player, InteractionHand.MAIN_HAND);
                    if (useRes != null) {
                        actionResult = useRes.getResult();
                        resultStack = useRes.getObject();
                    }
                }
            }
            if (player.isUsingItem() && player.getUseItem() == proxy && !proxy.isEmpty()
                    && player.getUseItemRemainingTicks() > 0 && actionResult != InteractionResult.FAIL) {
                actionResult = channel.start(proxy) ? InteractionResult.CONSUME : InteractionResult.FAIL;
            }
        } catch (Throwable t) {
            threwException = true;
            AboveTheMemeMod.LOGGER.warn("castItemPowerUse error for {}: {}", itemId, t.toString());
        } finally {
            if (player.isUsingItem()) {
                player.stopUsingItem();
            }
            heldAfter = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, origMain);
            IN_PLAYER_ITEM_POWER.set(Boolean.FALSE);
        }


        ItemStack afterStack = (resultStack != null && resultStack != proxy && resultStack.getItem() == origProxyItem)
                ? resultStack
                : ((!heldAfter.isEmpty() && heldAfter != proxy && heldAfter.getItem() == origProxyItem) ? heldAfter : proxy);
        boolean consumedProxy = !player.isCreative() && (resultStack == null || resultStack.isEmpty()
                || resultStack.getItem() != origProxyItem
                || resultStack.getCount() < origCount
                || heldAfter.isEmpty() || heldAfter.getItem() != origProxyItem
                || heldAfter.getCount() < origCount
                || (afterStack.isDamageableItem() && afterStack.getDamageValue() >= afterStack.getMaxDamage()));

        // A callback may consume a charge even when it subsequently returns PASS or throws.
        if (consumedProxy) entry.putBoolean(ItemPowerActivation.SPENT, true);
        else {
            persistEntryItemPowerNbt(entry, afterStack, beforeTag, beforeCaps);
            ItemPowerActivation.rememberCooldown(player, origProxyItem, entry);
        }
        // Some real use callbacks (e.g. I&F's feather bundle) fire and consume their stack, then return PASS.
        boolean used = actionResult.consumesAction() || (actionResult == InteractionResult.PASS
                && (consumedProxy || cooldown.blocked() || player.getCooldowns().isOnCooldown(origProxyItem)));
        if (threwException || !used) {
            ConceptSight.tell(player, Component.literal("「" + label + "」未触发，请检查使用条件。")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, sl.getGameTime() + 16L);
        if (!channel.running()) ConceptSight.tell(player, Component.literal(consumedProxy
                        ? "✦ 已消耗并施放一次性「" + label + "」！"
                        : "✦ 已施放「" + label + "」！").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** One normal living-entity use tick. The real hand is never left swapped between server ticks. */
    static int continueItemPower(ServerPlayer player, CompoundTag entry, ItemStack item, int remaining, boolean release) {
        if (IN_PLAYER_ITEM_POWER.get() || player.isUsingItem() || item.isEmpty()) return 0;
        ItemStack original = player.getMainHandItem();
        Item source = item.getItem();
        // A passive tick can update this same channel between two held-use callbacks.
        CompoundTag before = entry.contains("itemNbt") ? entry.getCompound("itemNbt") : null;
        CompoundTag caps = entry.contains("source_item_caps") ? entry.getCompound("source_item_caps") : null;
        BorrowedUseAccess access = (BorrowedUseAccess) player;
        IN_PLAYER_ITEM_POWER.set(Boolean.TRUE);
        int next = 0;
        try (var grip = WeaponUseProfile.grip(player,item)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, item);
            access.abovethememe$channel(item, remaining);
            if (release) player.releaseUsingItem();
            else access.abovethememe$advanceChannel();
            if (player.isUsingItem() && player.getUseItem() == item && player.getMainHandItem() == item) {
                next = player.getUseItemRemainingTicks();
            }
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Held use stopped for {}", entry.getString("itemId"), incompatible);
        } finally {
            ItemStack result = player.getMainHandItem();
            try {
                access.abovethememe$channel(ItemStack.EMPTY, 0);
                player.setItemInHand(InteractionHand.MAIN_HAND, original);
            } finally {
                IN_PLAYER_ITEM_POWER.remove();
            }
            if (!player.getAbilities().instabuild && (item.isEmpty() || !result.is(source)
                    || (result.isDamageableItem() && result.getDamageValue() >= result.getMaxDamage()))) {
                entry.putBoolean(ItemPowerActivation.SPENT, true);
            } else {
                persistEntryItemPowerNbt(entry, result.is(source) ? result : item, before, caps);
                ItemPowerActivation.rememberCooldown(player, source, entry);
            }
        }
        return next;
    }

    @Nullable
    private static LivingEntity findAimedLivingForItemInteract(ServerLevel sl, ServerPlayer player, double maxRange, double maxDistSq) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(maxRange));
        AABB box = player.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(0.8);
        LivingEntity best = null;
        double bestDistSq = maxDistSq;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator()
                        && (!(player instanceof ItemPowerActivation.PowerUser proxy) || proxy.eligible(e)))) {
            Optional<Vec3> hit = cand.getBoundingBox().inflate(0.35).clip(eye, end);
            if (hit.isPresent()) {
                double dSq = eye.distanceToSqr(hit.get());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = cand;
                }
            }
        }
        return best;
    }

    private static boolean castPearlTeleport(ServerLevel sl, ServerPlayer player) {
        ThrownEnderpearl pearl = new ThrownEnderpearl(sl, player);
        pearl.setItem(new ItemStack(Items.ENDER_PEARL));
        pearl.getPersistentData().putBoolean(TAG_NO_PEARL_RECOIL, true);
        pearl.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
        sl.addFreshEntity(pearl);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.8f, 1.0f);
        player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, sl.getGameTime() + 30L);
        ConceptSight.tell(player, Component.literal("✦ 发射末影瞬移珍珠！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    public static boolean openEntityGraftedUi(ServerLevel sl, ServerPlayer viewer, LivingEntity holder) {
        CompoundTag pd = holder.getPersistentData();
        if (!pd.contains(TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
            ConceptSight.tell(viewer, Component.literal("✦ 目标身上尚未嫁接方块交互界面！").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        CompoundTag uiTag = pd.getCompound(TAG_PLAYER_GRAFTED_UI);
        return BlockUiGraftManager.openPortableEntityUi(sl, viewer, holder, uiTag);
    }

    private static boolean castPlayerPortalPair(ServerLevel sl, ServerPlayer player) {
        CompoundTag pd = player.getPersistentData();
        boolean setAnchor = player.isShiftKeyDown() || !pd.contains(TAG_PLAYER_PORTAL_ANCHOR, Tag.TAG_COMPOUND);
        if (setAnchor) {
            CompoundTag anchor = new CompoundTag();
            anchor.putString("dim", sl.dimension().location().toString());
            anchor.putDouble("x", player.getX());
            anchor.putDouble("y", player.getY());
            anchor.putDouble("z", player.getZ());
            pd.put(TAG_PLAYER_PORTAL_ANCHOR, anchor);
            sl.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 0.8, player.getZ(), 24, 0.35, 0.5, 0.35, 0.1);
            sl.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.8f, 1.4f);
            ConceptSight.tell(player, Component.literal("✦ 已锚定随身空间门 A 端！（再次按 [G] 往返传送，潜行按 [G] 重设锚点）")
                    .withStyle(ChatFormatting.AQUA), true);
            return true;
        }
        CompoundTag anchor = pd.getCompound(TAG_PLAYER_PORTAL_ANCHOR);
        String dimStr = anchor.getString("dim");
        ResourceLocation rl = ResourceLocation.tryParse(dimStr);
        ServerLevel dest = rl != null && sl.getServer() != null
                ? sl.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, rl)) : sl;
        if (dest == null) {
            dest = sl;
        }
        double tx = anchor.getDouble("x");
        double ty = anchor.getDouble("y");
        double tz = anchor.getDouble("z");

        CompoundTag swappedAnchor = new CompoundTag();
        swappedAnchor.putString("dim", sl.dimension().location().toString());
        swappedAnchor.putDouble("x", player.getX());
        swappedAnchor.putDouble("y", player.getY());
        swappedAnchor.putDouble("z", player.getZ());
        pd.put(TAG_PLAYER_PORTAL_ANCHOR, swappedAnchor);

        ModNetwork.safeTeleport(player, dest, tx, ty, tz, player.getYRot(), player.getXRot());
        dest.sendParticles(ParticleTypes.PORTAL, tx, ty + 0.8, tz, 24, 0.35, 0.5, 0.35, 0.12);
        dest.playSound(null, BlockPos.containing(tx, ty, tz), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.25f);
        player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, sl.getGameTime() + 30L);
        ConceptSight.tell(player, Component.literal("✦ 穿过随身空间门！（已自动互换返程坐标）").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static boolean castTimeStopDome(ServerLevel sl, ServerPlayer player) {
        WorldConceptHandler.createTimeStopZone(sl, player.position(), 7.5f, 200, player.getUUID(), null);
        player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, sl.getGameTime() + 240L);
        ConceptSight.tell(player, Component.literal("✦ 展开 7.5 格「局部时停力场」（10秒）！").withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    private static boolean castLootBurst(ServerLevel sl, ServerPlayer player, String paramLoot) {
        String lootStr = player.getPersistentData().getString(TAG_GRAFTED_LOOT_TABLE);
        if (lootStr.isEmpty()) {
            lootStr = paramLoot;
        }
        String entityTypeId = player.getPersistentData().getString(TAG_GRAFTED_LOOT_ENTITY);
        if (!JsonTraitPaperItem.extractLootDrops(sl, player, lootStr, entityTypeId)) {
            ConceptSight.tell(player, Component.literal("✦ 该战利品表为空或无法解析！").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.35f);
        player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, sl.getGameTime() + 200L);
        ConceptSight.tell(player, Component.literal("✦ 触发战利品命运爆落！").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    private static boolean castContagionPulse(ServerLevel sl, ServerPlayer player, String ruleKey) {
        String effectiveKey = WorldContagionRuleHandler.isContagionRuleKey(ruleKey)
                ? ruleKey : resolveStoredContagionLaw(player);
        if (effectiveKey == null || !WorldContagionRuleHandler.isContagionRuleKey(effectiveKey)) {
            ConceptSight.tell(player, Component.literal("✦ 未找到对应的传染/生态法则绑定！").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (!WorldContagionRuleHandler.triggerContagionLawPulse(sl, player, effectiveKey)) {
            return false;
        }
        player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN, sl.getGameTime() + 100L);
        return true;
    }

    @Nullable
    private static String resolveStoredContagionLaw(ServerPlayer player) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null) {
            return null;
        }
        for (String p : cap.getBorrowedBioPassives()) {
            if (p.startsWith(BIO_RULE_CONTAGION_PREFIX)) {
                String k = p.substring(BIO_RULE_CONTAGION_PREFIX.length());
                if (WorldContagionRuleHandler.isContagionRuleKey(k)) {
                    return k;
                }
            }
        }
        return null;
    }

    // =========================================================================
    // 3. REAL WORLD EVENT HOOKS FOR ALL UNIVERSAL PLAYER TRAITS
    // =========================================================================

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        CompoundTag oldPd = event.getOriginal().getPersistentData();
        CompoundTag newPd = event.getEntity().getPersistentData();
        if (oldPd.hasUUID(ActionRoutes.TICKET))
            newPd.putUUID(ActionRoutes.TICKET,oldPd.getUUID(ActionRoutes.TICKET));
        if (oldPd.contains(UpgradePart.LEARNED,Tag.TAG_LIST))
            newPd.put(UpgradePart.LEARNED,oldPd.getList(UpgradePart.LEARNED,Tag.TAG_COMPOUND).copy());
        if (oldPd.contains(MountArmor.LEARNED,Tag.TAG_LIST))
            newPd.put(MountArmor.LEARNED,oldPd.getList(MountArmor.LEARNED,Tag.TAG_COMPOUND).copy());
        if (oldPd.contains(PlayerProcesses.RAIN,Tag.TAG_COMPOUND))
            newPd.put(PlayerProcesses.RAIN,oldPd.getCompound(PlayerProcesses.RAIN).copy());
        if (oldPd.contains(PlayerMaterials.LEARNED,Tag.TAG_COMPOUND))
            newPd.put(PlayerMaterials.LEARNED,oldPd.getCompound(PlayerMaterials.LEARNED).copy());
        if (oldPd.contains(LoomPattern.LEARNED,Tag.TAG_LIST))
            newPd.put(LoomPattern.LEARNED,oldPd.getList(LoomPattern.LEARNED,Tag.TAG_COMPOUND).copy());
        if (oldPd.contains(ArmorShell.LEARNED,Tag.TAG_LIST))
            newPd.put(ArmorShell.LEARNED,oldPd.getList(ArmorShell.LEARNED,Tag.TAG_COMPOUND).copy());
        if (oldPd.contains(TAG_PLAYER_ITEM_POWERS, Tag.TAG_LIST)) {
            newPd.put(TAG_PLAYER_ITEM_POWERS, oldPd.getList(TAG_PLAYER_ITEM_POWERS, Tag.TAG_COMPOUND).copy());
        }
        if (oldPd.contains(TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
            newPd.put(TAG_PLAYER_GRAFTED_UI, oldPd.getCompound(TAG_PLAYER_GRAFTED_UI).copy());
        }
        if (oldPd.contains(TAG_GRAFTED_LOOT_TABLE, Tag.TAG_STRING)) {
            newPd.putString(TAG_GRAFTED_LOOT_TABLE, oldPd.getString(TAG_GRAFTED_LOOT_TABLE));
        }
        if (oldPd.contains(TAG_GRAFTED_LOOT_ENTITY, Tag.TAG_STRING)) {
            newPd.putString(TAG_GRAFTED_LOOT_ENTITY, oldPd.getString(TAG_GRAFTED_LOOT_ENTITY));
        }
        if (oldPd.contains(TAG_PLAYER_PORTAL_ANCHOR, Tag.TAG_COMPOUND)) {
            newPd.put(TAG_PLAYER_PORTAL_ANCHOR, oldPd.getCompound(TAG_PLAYER_PORTAL_ANCHOR).copy());
        }
        if (oldPd.contains(TAG_GRAVITY_SLAM_KEY, Tag.TAG_STRING)) {
            newPd.putString(TAG_GRAVITY_SLAM_KEY, oldPd.getString(TAG_GRAVITY_SLAM_KEY));
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity living = Port.living(event);
        if (living.level().isClientSide || !(living.level() instanceof ServerLevel sl) || !living.isAlive()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null || cap.getBorrowedBioPassives().isEmpty()) {
            return;
        }
        int phase = living.tickCount + living.getId();

        if (cap.getBorrowedBioPassives().contains(BIO_OPAQUE) && !living.isSpectator()
                && living.hasEffect(MobEffects.INVISIBILITY)) {
            living.removeEffect(MobEffects.INVISIBILITY);
            living.setInvisible(false);
        }
        if (cap.getBorrowedBioPassives().contains(BIO_ITEM_FIRE_RESISTANT)) {
            if (living.getRemainingFireTicks() > 0) {
                living.clearFire();
            }
        }

        if (phase % 5 == 0 && cap.getBorrowedBioPassives().contains(BIO_ITEM_STACK_MAGNET) && DirectionRules.dropSign(living)!=0) {
            AABB magBox = living.getBoundingBox().inflate(6.0);
            for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, magBox, Entity::isAlive)) {
                if (ie.distanceToSqr(living) > 1.0) {
                    Vec3 pull = living.position().add(0, 0.6, 0).subtract(ie.position()).normalize().scale(0.32 * DirectionRules.dropSign(living));
                    ie.setDeltaMovement(pull);
                    ie.hurtMarked = true;
                }
            }
        }

        if (phase % 10 == 0) {
            if (cap.getBorrowedBioPassives().contains(BIO_ITEM_UNBREAKABLE)) {
                repairStackIfDamaged(living.getMainHandItem());
                repairStackIfDamaged(living.getOffhandItem());
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    repairStackIfDamaged(living.getItemBySlot(slot));
                }
            }
            for (String passive : cap.getBorrowedBioPassives()) {
                if (passive.startsWith(BIO_RULE_CONTAGION_PREFIX)) {
                    String ruleKey = passive.substring(BIO_RULE_CONTAGION_PREFIX.length());
                    WorldContagionRuleHandler.purgeForContagionLaw(living, ruleKey);
                } else if (BIO_RULE_CONTAGION_IMMUNE.equals(passive)) {
                    WorldContagionRuleHandler.purgeForContagionLaw(living, WorldContagionRuleHandler.KEY_WORLD_VIRUS);
                }
            }
            if (cap.getBorrowedBioPassives().contains(BIO_ITEM_STACK_HEAVY) && !living.isShiftKeyDown()) {
                AABB pushBox = living.getBoundingBox().inflate(4.0);
                for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, pushBox, Entity::isAlive)) {
                    Vec3 push = ie.position().subtract(living.position());
                    if (push.lengthSqr() > 0.05) {
                        ie.push(push.x * 0.12, 0.08, push.z * 0.12);
                        ie.hurtMarked = true;
                    }
                }
            }
        }

        if (phase % 12 == 0 && cap.getBorrowedBioPassives().contains(BIO_ITEM_FOIL)) {
            sl.sendParticles(ParticleTypes.ENCHANT, living.getX(), living.getY() + living.getBbHeight() * 0.6, living.getZ(),
                    2, 0.35, 0.4, 0.35, 0.05);
        }

        if (phase % 20 == 0) {
            if (cap.getBorrowedBioPassives().contains(BIO_RULE_FAST_GROWTH)) {
                BlockPos c = living.blockPosition();
                for (int dx = -4; dx <= 4; dx += 2) {
                    for (int dz = -4; dz <= 4; dz += 2) {
                        for (int dy = -1; dy <= 1; dy++) {
                            BlockPos p = c.offset(dx, dy, dz);
                            if (!sl.isLoaded(p)) continue;
                            BlockState st = sl.getBlockState(p);
                            if (st.isRandomlyTicking()) {
                                st.randomTick(sl, p, sl.random);
                            }
                        }
                    }
                }
            }
            if (cap.getBorrowedBioPassives().contains(BIO_RULE_SOLAR_RADIANCE)) {
                AABB sunBox = living.getBoundingBox().inflate(8.0);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, sunBox,
                        t -> t != living && t.isAlive() && t.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD))) {
                    e.igniteForSeconds(4);
                }
            }
            if (cap.getBorrowedBioPassives().contains(BIO_RULE_LUNAR_SHADOW)
                    && sl.getMaxLocalRawBrightness(living.blockPosition()) <= 7) {
                living.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 45, 0, true, false));
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 45, 0, true, false));
            }
        }

        if (phase % 30 == 0 && cap.getBorrowedBioPassives().contains(BIO_ITEM_FUEL)) {
            tryAutoSmeltOffhand(sl, living);
        }

        if (phase % 40 == 0 && cap.getBorrowedBioPassives().contains(BIO_RULE_NO_INSOMNIA)
                && living instanceof ServerPlayer sp) {
            sp.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        }

        if (phase % 80 == 0 && cap.getBorrowedBioPassives().contains(BIO_RULE_NATURAL_REGEN)
                && living.getHealth() > 0.0f
                && living.getHealth() < living.getMaxHealth()) {
            if (living instanceof ServerPlayer sp) {
                if (sp.getFoodData().getFoodLevel() >= 18) {
                    sp.heal(1.0f);
                    sp.causeFoodExhaustion(6.0f);
                }
            } else {
                living.heal(1.0f);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityMobGriefing(EntityMobGriefingEvent event) {
        Entity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        AABB search = entity.getBoundingBox().inflate(16.0);
        for (LivingEntity holder : sl.getEntitiesOfClass(LivingEntity.class, search, Entity::isAlive)) {
            if (holder.distanceToSqr(entity) <= 16.0 * 16.0
                    && SeveredCapabilityProvider.get(holder)
                            .map(c -> c.getBorrowedBioPassives().contains(BIO_RULE_ANTI_GRIEF_AURA)).orElse(false)) {
                event.setCanGrief(false);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability vCap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (vCap != null) {
            if (vCap.getBorrowedBioPassives().contains(BIO_ITEM_FRAGILE)) {
                event.setAmount(event.getAmount() * 1.35f);
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack armor = victim.getItemBySlot(slot);
                    if (!armor.isEmpty() && armor.isDamageableItem()) {
                        armor.hurtAndBreak(2, victim, slot);
                    }
                }
            }
            if (vCap.getBorrowedBioPassives().contains(BIO_PEARL_RECOIL)
                    && event.getSource().getEntity() instanceof LivingEntity attacker
                    && event.getSource().getDirectEntity() == attacker
                    && attacker != victim && attacker.isAlive()) {
                long now = sl.getGameTime();
                long nextCd = victim.getPersistentData().getLong("abovethememe:pearl_recoil_cd");
                if (now >= nextCd) {
                    victim.getPersistentData().putLong("abovethememe:pearl_recoil_cd", now + 20L);
                    var magicSrc = sl.damageSources().magic();
                    ModMechanicSeverHandler.executeConceptBypassHit(
                            attacker, magicSrc, 2.5f,
                            () -> attacker.hurt(magicSrc, 2.5f), true);
                    sl.sendParticles(ParticleTypes.PORTAL, attacker.getX(), attacker.getY() + 0.8, attacker.getZ(), 10, 0.25, 0.35, 0.25, 0.05);
                }
            }
        }

        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim) {
            ISeveredCapability aCap = SeveredCapabilityProvider.get(attacker).orElse(null);
            if (aCap != null && aCap.getBorrowedBioPassives().contains(BIO_ITEM_FUEL)) {
                victim.igniteForSeconds(5);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide || !(living.level() instanceof ServerLevel sl) || event.getDistance() < 1.5f) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null || !cap.getBorrowedBioPassives().contains(BIO_GRAVITY_SLAM)) {
            return;
        }
        event.setDamageMultiplier(event.getDamageMultiplier() * 0.45f);
        if (!"gravity:anvil".equals(living.getPersistentData().getString(TAG_GRAVITY_SLAM_KEY))) {
            return;
        }
        releaseImpact(sl, living, event.getDistance(), false);
    }

    static void releaseImpact(ServerLevel sl, LivingEntity living, float distance, boolean liquid) {
        float dmg = Math.min(18.0f, 3.0f + distance * 2.0f);
        AABB box = living.getBoundingBox().inflate(4.0, 1.5, 4.0);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != living && e.isAlive())) {
            if (living instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp, target)) {
                continue;
            }
            if (liquid && !FluidBody.canTouch(living, target)) continue;
            var slamSrc = sl.damageSources().fallingBlock(living);
            ModMechanicSeverHandler.executeConceptBypassHit(
                    target, slamSrc, dmg,
                    () -> target.hurt(slamSrc, dmg), true);
            if (liquid && target.isAlive()) {
                var wave = target.position().subtract(living.position()).multiply(1, 0, 1).normalize();
                target.push(wave.x * .65, .24, wave.z * .65);
                target.hurtMarked = true;
            }
        }
        sl.sendParticles(ParticleTypes.EXPLOSION, living.getX(), living.getY() + 0.2, living.getZ(), 4, 1.2, 0.2, 1.2, 0.02);
        sl.playSound(null, living.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.9f, 0.85f);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickAlwaysEat(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (player == null || !player.isAlive()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (ConceptBladeAttachment.isConceptBlade(stack)) {
            return;
        }
        if (stack.isEmpty() || !StackData.isEdible(stack) || player.canEat(false)) {
            return;
        }
        FoodProperties food = stack.getItem().getFoodProperties(stack, player);
        if (food == null || food.canAlwaysEat()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null || !cap.getBorrowedBioPassives().contains(BIO_ALWAYS_EAT)) {
            return;
        }
        player.startUsingItem(event.getHand());
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.CONSUME);
    }

    @SubscribeEvent
    public static void onFinishUsingAlwaysEatFood(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        ItemStack stack = event.getItem();
        if (stack.isEmpty() || !StackData.isEdible(stack)) {
            return;
        }
        FoodProperties food = stack.getItem().getFoodProperties(stack, sp);
        if (food == null || food.canAlwaysEat()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        if (cap != null && cap.getBorrowedBioPassives().contains(BIO_ALWAYS_EAT)) {
            sp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, Math.min(1, food.nutrition() / 6), true, true));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreakTileFortune(BlockEvent.BreakEvent event) {
        if (event.isCanceled()
                || !(event.getLevel() instanceof ServerLevel sl)
                || !(event.getPlayer() instanceof ServerPlayer sp)
                || sp.isCreative() || sp.isSpectator()) {
            return;
        }
        BlockState state = event.getState();
        BlockPos pos = event.getPos();
        if (state == null || state.isAir()
                || (state.requiresCorrectToolForDrops() && !sp.hasCorrectToolForDrops(state))
                || BlockMechanicManager.hasFlag(sl, pos, BlockMechanicManager.BLOCK_FLOW_CLONE)
                || sl.getBlockEntity(pos) != null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        if (cap == null || !cap.getBorrowedBioPassives().contains(BIO_RULE_TILE_FORTUNE)) {
            return;
        }
        List<ItemStack> drops = Block.getDrops(state, sl, pos, null, sp, sp.getMainHandItem());
        for (ItemStack drop : drops) {
            if (!drop.isEmpty()) {
                ItemEntity ie = new ItemEntity(sl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, drop.copy());
                ie.setDefaultPickUpDelay();
                sl.addFreshEntity(ie);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEnderPearlTeleport(EntityTeleportEvent.EnderPearl event) {
        if (event.getPearlEntity() != null && event.getPearlEntity().getPersistentData().getBoolean(TAG_NO_PEARL_RECOIL)) {
            event.setAttackDamage(0.0f);
        }
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        try {
            LivingEntity living = event.getEntity();
            if (!(living.level() instanceof ServerLevel sl)) {
                return;
            }
            ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
            if (cap != null && cap.getBorrowedBioPassives().contains(BIO_ITEM_FIRE_RESISTANT)) {
                for (ItemEntity ie : event.getDrops()) {
                    ie.getPersistentData().putBoolean(TAG_FIRE_IMMUNE_DROP, true);
                }
            }
            String lootStr = living.getPersistentData().getString(TAG_GRAFTED_LOOT_TABLE);
            if (!lootStr.isEmpty()) {
                ResourceLocation id = ResourceLocation.tryParse(lootStr);
                if (id != null && sl.getServer() != null) {
                    try {
                        LootTable table = sl.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,id));
                        LootParams params = new LootParams.Builder(sl)
                                .withParameter(LootContextParams.ORIGIN, living.position())
                                .withParameter(LootContextParams.THIS_ENTITY, living)
                                .withParameter(LootContextParams.DAMAGE_SOURCE, event.getSource())
                                .create(LootContextParamSets.ENTITY);
                        for (ItemStack extra : table.getRandomItems(params)) {
                            if (!extra.isEmpty()) {
                                event.getDrops().add(new ItemEntity(sl, living.getX(), living.getY() + 0.5, living.getZ(), extra));
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (!(living instanceof Player) && event.getSource().getEntity() instanceof LivingEntity killer && killer != living) {
                ISeveredCapability kCap = SeveredCapabilityProvider.get(killer).orElse(null);
                if (kCap != null && kCap.getBorrowedBioPassives().contains(BIO_RULE_BONUS_DROPS)) {
                    List<ItemEntity> extras = new ArrayList<>();
                    for (ItemEntity dropEntity : event.getDrops()) {
                        ItemStack st = dropEntity.getItem();
                        if (!st.isEmpty()
                                && !OobFrameConcept.isNativeOobItem(st)
                                && !(st.getItem() instanceof JsonTraitPaperItem)
                                && !ConceptBladeAttachment.isConceptBlade(st)
                                && !isContainerOrPortableUiStack(st)) {
                            ItemEntity extra = new ItemEntity(sl, dropEntity.getX(), dropEntity.getY(), dropEntity.getZ(), st.copy());
                            extra.setDeltaMovement(dropEntity.getDeltaMovement());
                            extra.setDefaultPickUpDelay();
                            extras.add(extra);
                        }
                    }
                    event.getDrops().addAll(extras);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isContainerOrPortableUiStack(ItemStack st) {
        if (ConceptItemGrafting.getGraftedBlockUiPaperTag(st) != null) {
            return true;
        }
        if (!StackData.hasTag(st)) {
            return false;
        }
        CompoundTag tag = StackData.getTag(st);
        if (tag.contains("Items", Tag.TAG_LIST)) {
            return true;
        }
        return st.getItem() instanceof net.minecraft.world.item.BlockItem
                && tag.contains("BlockEntityTag", Tag.TAG_COMPOUND);
    }

    @SubscribeEvent
    public static void onPickupXp(PlayerXpEvent.PickupXp event) {
        Player p = event.getEntity();
        if (p.level().isClientSide || event.getOrb() == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(p).orElse(null);
        if (cap != null && cap.getBorrowedBioPassives().contains(BIO_ITEM_FOIL)) {
            p.giveExperiencePoints(Math.max(1, event.getOrb().value / 4));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMobFinalizeSpawn(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel sl)
                || !(event.getEntity() instanceof Enemy)) {
            return;
        }
        double sx = event.getX(), sy = event.getY(), sz = event.getZ();
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(sx, sy, sz) <= 24.0 * 24.0
                    && SeveredCapabilityProvider.get(sp).map(c -> c.getBorrowedBioPassives().contains(BIO_RULE_NO_MOB_SPAWN)).orElse(false)) {
                event.setSpawnCancelled(true);
                return;
            }
        }
        AABB spawnCheckBox = new AABB(sx - 24.0, sy - 24.0, sz - 24.0, sx + 24.0, sy + 24.0, sz + 24.0);
        for (LivingEntity holder : sl.getEntitiesOfClass(LivingEntity.class, spawnCheckBox, Entity::isAlive)) {
            if (!(holder instanceof ServerPlayer)
                    && holder.distanceToSqr(sx, sy, sz) <= 24.0 * 24.0
                    && SeveredCapabilityProvider.get(holder).map(c -> c.getBorrowedBioPassives().contains(BIO_RULE_NO_MOB_SPAWN)).orElse(false)) {
                event.setSpawnCancelled(true);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onContagionLawEffectApplicable(MobEffectEvent.Applicable event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.getEffectInstance() == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.getBorrowedBioPassives().isEmpty()) {
            return;
        }
        MobEffect eff = event.getEffectInstance().getEffect().value();
        ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(eff);
        if (rl == null) {
            return;
        }
        for (String passive : cap.getBorrowedBioPassives()) {
            if (passive.startsWith(BIO_RULE_CONTAGION_PREFIX)) {
                String ruleKey = passive.substring(BIO_RULE_CONTAGION_PREFIX.length());
                if (WorldContagionRuleHandler.isEffectBlockedByContagionLaw(ruleKey, eff, rl)) {
                    event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
                    return;
                }
            } else if (BIO_RULE_CONTAGION_IMMUNE.equals(passive)) {
                if (WorldContagionRuleHandler.isEffectBlockedByContagionLaw(WorldContagionRuleHandler.KEY_WORLD_VIRUS, eff, rl)) {
                    event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
                    return;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onContagionLawConversion(LivingConversionEvent.Pre event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.getBorrowedBioPassives().isEmpty()) {
            return;
        }
        EntityType<?> outcome = event.getOutcome();
        ResourceLocation outId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(outcome);
        if (outId == null) {
            return;
        }
        String ns = outId.getNamespace();
        var passives = cap.getBorrowedBioPassives();
        if (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_WORLD_VIRUS)
                || passives.contains(BIO_RULE_CONTAGION_IMMUNE)
                || passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_WORLD_PARASITISM)) {
            event.setCanceled(true);
            return;
        }
        if (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_ZOMBIE_INFECTION)
                && (outcome == EntityType.ZOMBIE_VILLAGER || outcome == EntityType.ZOMBIFIED_PIGLIN
                || outcome == EntityType.ZOGLIN || outcome == EntityType.ZOMBIE_HORSE || outcome == EntityType.ZOMBIE)) {
            event.setCanceled(true);
            return;
        }
        if ((passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_INF_SCULKHORDE) && "sculkhorde".equals(ns))
                || (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_INF_SPORE) && "spore".equals(ns))
                || (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_INF_PHAYRIOSIS) && "phayriosisreborn".equals(ns))
                || (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_INF_SRPSYSTEM) && "srpsystem".equals(ns))
                || (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_INF_MUTATIONCRAFT) && "mutationcraft".equals(ns))
                || (passives.contains(BIO_RULE_CONTAGION_PREFIX + WorldContagionRuleHandler.KEY_INF_WITHERSTORM) && "witherstormmod".equals(ns))) {
            event.setCanceled(true);
        }
    }

    // =========================================================================
    // INTERNAL UTILITIES
    // =========================================================================

    @Nullable
    public static CompoundTag consumeStoredItemPower(LivingEntity target, String itemId) {
        if (target == null || itemId == null || itemId.isEmpty()) {
            return null;
        }
        CompoundTag pd = target.getPersistentData();
        if (!pd.contains(TAG_PLAYER_ITEM_POWERS, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = pd.getList(TAG_PLAYER_ITEM_POWERS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (itemId.equals(entry.getString("itemId"))) {
                if (ItemPowerActivation.inUse(entry)) return null;
                CurioInheritance.detach(entry);
                CompoundTag copy = ItemPowerActivation.spent(entry) ? null : entry.copy();
                list.remove(i);
                if (list.isEmpty()) pd.remove(TAG_PLAYER_ITEM_POWERS);
                else pd.put(TAG_PLAYER_ITEM_POWERS, list);
                return copy;
            }
        }
        return null;
    }

    private static boolean storePlayerItemPower(LivingEntity target, String itemId, @Nullable CompoundTag itemNbt,
                                                @Nullable CompoundTag itemCaps, String label, long ready,
                                                CompoundTag paper) {
        CompoundTag pd = target.getPersistentData();
        ListTag list = pd.contains(TAG_PLAYER_ITEM_POWERS, Tag.TAG_LIST)
                ? pd.getList(TAG_PLAYER_ITEM_POWERS, Tag.TAG_COMPOUND)
                : new ListTag();
        // Reject before consuming a second paper. Never silently reset a charge or evict an old grant.
        if (list.size() >= 8 || !ItemPowerActivation.portable(itemNbt) || !ItemPowerActivation.portable(itemCaps)) return false;
        for (int i = 0; i < list.size(); i++) {
            if (itemId.equals(list.getCompound(i).getString("itemId"))) return false;
        }
        CompoundTag entry = new CompoundTag();
        entry.putString("itemId", itemId);
        ActionCustody.copyOrigin(paper,entry);
        SkillInk.copy(paper, entry);
        if (PlacementPower.paper(paper)) {
            entry.putString(JsonTraitPaperItem.TAG_KEY_ID,PlacementPower.KEY+itemId);
            PlacementPower.copyLosses(paper,entry);
        }
        if (itemNbt != null && !itemNbt.isEmpty()) {
            entry.put("itemNbt", itemNbt.copy());
        }
        if (itemCaps != null && !itemCaps.isEmpty() && ConceptItemGrafting.isTagWithinCapsLimit(itemCaps)) {
            entry.put("source_item_caps", itemCaps.copy());
        }
        if (ready > 0) entry.putLong(ItemPowerActivation.READY, ready);
        entry.putString("label", label);
        list.add(0, entry);
        pd.put(TAG_PLAYER_ITEM_POWERS, list);
        return true;
    }


    static void persistEntryItemPowerNbt(CompoundTag entry, ItemStack proxy,
                                                 @Nullable CompoundTag beforeTag,
                                                 @Nullable CompoundTag beforeCaps) {
        if (entry == null || proxy == null || proxy.isEmpty()) {
            return;
        }
        CompoundTag afterTag = PowerComponents.snapshot(proxy);
        if (!java.util.Objects.equals(beforeTag, afterTag)) {
            if (afterTag == null || afterTag.isEmpty()) {
                entry.remove("itemNbt");
            } else {
                CompoundTag clean = new CompoundTag();
                for (String key : afterTag.getAllKeys()) {
                    if (!key.startsWith("abovethememe:") && !"AttributeModifiers".equals(key)) {
                        Tag val = afterTag.get(key);
                        if (val != null) {
                            clean.put(key, val.copy());
                        }
                    }
                }
                if (clean.isEmpty()) {
                    entry.remove("itemNbt");
                } else {
                    entry.put("itemNbt", clean);
                }
            }
        }
        CompoundTag afterCaps = ConceptItemGrafting.extractProxyCaps(proxy);
        if (!java.util.Objects.equals(beforeCaps, afterCaps)) {
            if (afterCaps == null || afterCaps.isEmpty()) {
                entry.remove("source_item_caps");
            } else if (ConceptItemGrafting.isTagWithinCapsLimit(afterCaps)) {
                entry.put("source_item_caps", afterCaps.copy());
            }
        }
    }

    static ItemStack createProxyFromEntry(CompoundTag entry) {
        String idStr = entry.getString("itemId");
        ResourceLocation rl = ResourceLocation.tryParse(idStr);
        Item it = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null) : null;
        if (it == null || it == Items.AIR) {
            return ItemStack.EMPTY;
        }
        CompoundTag nbt = new CompoundTag();
        if (entry.contains("itemNbt", Tag.TAG_COMPOUND)) {
            CompoundTag raw = entry.getCompound("itemNbt").copy();
            raw.remove(ItemMechanicInspector.TAG_SEVERED_SPECIAL);
            raw.remove(ItemMechanicInspector.TAG_SEVERED_ATTRS);
            raw.remove(ItemMechanicInspector.TAG_SEVERED_DURABILITY);
            nbt = raw;
        }
        if (entry.contains("source_item_caps", Tag.TAG_COMPOUND)) {
            CompoundTag srcCaps = entry.getCompound("source_item_caps");
            if (!srcCaps.isEmpty()) {
                CompoundTag full = new CompoundTag();
                full.putString("id", idStr);
                full.putByte("Count", (byte) 1);
                if (!nbt.isEmpty()) {
                    full.put("tag", nbt);
                }
                full.put("ForgeCaps", srcCaps.copy());
                return StackData.load(full);
            }
            entry.remove("source_item_caps");
        }
        ItemStack proxy = new ItemStack(it);
        if (!nbt.isEmpty() && !PowerComponents.restore(proxy, nbt)) return ItemStack.EMPTY;
        return proxy;
    }

    private static void repairStackIfDamaged(ItemStack st) {
        if (!st.isEmpty() && st.isDamageableItem() && st.getDamageValue() > 0) {
            st.setDamageValue(Math.max(0, st.getDamageValue() - 2));
        }
    }

    private static void tryAutoSmeltOffhand(ServerLevel sl, LivingEntity living) {
        ItemStack off = living.getOffhandItem();
        if (off.isEmpty()) {
            return;
        }
        SimpleContainer inv = new SimpleContainer(off.copyWithCount(1));
        Optional<net.minecraft.world.item.crafting.SmeltingRecipe> rec =
                sl.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new net.minecraft.world.item.crafting.SingleRecipeInput(inv.getItem(0)), sl).map(net.minecraft.world.item.crafting.RecipeHolder::value);
        if (rec.isEmpty()) {
            return;
        }
        ItemStack result = rec.get().getResultItem(sl.registryAccess()).copy();
        if (result.isEmpty()) {
            return;
        }
        off.shrink(1);
        if (living instanceof ServerPlayer sp) {
            if (!sp.getInventory().add(result)) {
                sp.drop(result, false);
            }
            sl.playSound(null, sp.blockPosition(), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.PLAYERS, 0.5f, 1.3f);
        } else {
            sl.addFreshEntity(new ItemEntity(sl, living.getX(), living.getY() + 0.6, living.getZ(), result));
        }
    }

    private static void addCustomAttrFloor(ISeveredCapability cap, String attrId, double minVal) {
        double cur = cap.getBorrowedCustomAttributes().getOrDefault(attrId, 0.0);
        if (cur < minVal) {
            cap.putBorrowedCustomAttribute(attrId, minVal);
        }
    }

    private static void addCustomAttrDelta(ISeveredCapability cap, String attrId, double delta) {
        double cur = cap.getBorrowedCustomAttributes().getOrDefault(attrId, 0.0);
        cap.putBorrowedCustomAttribute(attrId, cur + delta);
    }
}

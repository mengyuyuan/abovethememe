package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SeverSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Runtime enforcement for universal modded mechanics (Parasite / Fungal / Sculk / Titan / Boss),
 * permanently grafted self traits, and grafted item traits across hands & armor.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class ModMechanicSeverHandler {

    private record SuppressionBubble(ResourceKey<Level> dim, Vec3 pos, String modNamespace, long expireTick) {}

    private static final Map<LivingEntity, Float> RAW_HURT_AMOUNTS = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<LivingEntity, Float> RAW_DAMAGE_AMOUNTS = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static final UUID SEVER_KB_IMMUNITY_UUID = UUID.fromString("9f4b2c1a-7e3d-4a8b-9c2f-1e5d8a3b6c70");
    private static final Map<LivingEntity, Map<String, Integer>> ADAPT_STACKS = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static final List<SuppressionBubble> SUMMON_SUPPRESSIONS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static boolean hasActiveTraitOrGrafted(LivingEntity entity, int traitBit) {
        if (entity == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.hasBorrowedTrait(traitBit)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (!st.isEmpty() && ConceptItemGrafting.hasGraftedTrait(st, traitBit)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSeveredElytra(ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack)
                && StackData.getTag(stack).getBoolean(ItemMechanicInspector.TAG_SEVERED_SPECIAL);
    }

    public static boolean hasActiveSkillOrGrafted(LivingEntity entity, String skillKey) {
        if (entity == null || skillKey == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.getBorrowedSkillKeys().contains(skillKey)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (!st.isEmpty() && ConceptItemGrafting.hasGraftedSkill(st, skillKey)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static MobEffect resolveActiveInfectionEffect(LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        String idStr = cap != null ? cap.getBorrowedInfectionEffectId() : "";
        if (idStr.isEmpty()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack st = entity.getItemBySlot(slot);
                String found = ConceptItemGrafting.getGraftedInfectionEffectId(st);
                if (!found.isEmpty()) {
                    idStr = found;
                    break;
                }
            }
        }
        if (idStr.isEmpty()) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(idStr);
        return rl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl) : null;
    }

    public static boolean hasActiveBlockSpecial(LivingEntity entity, String kind) {
        if (entity == null || kind == null || kind.isEmpty()) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL)
                && cap.hasBorrowedBlockSpecial(kind)) {
            return true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (ConceptItemGrafting.hasGraftedBlockSpecial(entity.getItemBySlot(slot), kind)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isLavaFlowActive(LivingEntity entity) {
        if (!hasActiveBlockSpecial(entity, "fluid_flow_lava")) {
            return false;
        }
        return SeveredCapabilityProvider.get(entity)
                .map(c -> c.getLiquidSolidifyTicks() <= 0)
                .orElse(true);
    }

    public static boolean hasBorrowedImmunity(LivingEntity entity, String flag) {
        return hasCapabilityOnlyBorrowedImmunity(entity, flag) || hasAnyEquippedImmunity(entity, flag);
    }

    private static boolean hasCapabilityOnlyBorrowedImmunity(LivingEntity entity, String flag) {
        if (entity == null || flag == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        return cap != null
                && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES)
                && cap.getBorrowedImmunityFlags().contains(flag);
    }

    private static boolean hasAnyEquippedImmunity(LivingEntity entity, String flag) {
        if (entity == null || flag == null) {
            return false;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack st = entity.getItemBySlot(slot);
            if (!st.isEmpty() && ConceptItemGrafting.hasGraftedImmunityFlag(st, flag)) {
                return true;
            }
        }
        return false;
    }

    public static void refreshPermanentBorrowedAttributes(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }

        BorrowedFlightSpeed.refresh(entity,cap);
        // Clean any old dynamic borrowed modifiers not currently in cap
        for (Attribute attr : net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.stream().toList()) {
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(attr);
            if (id == null) {
                continue;
            }
            AttributeInstance inst = entity.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr));
            if (inst == null) {
                continue;
            }
            for (int opIdx = 0; opIdx < 3; opIdx++) {
                String mapKey = opIdx == 0 ? id.toString() : ("op" + opIdx + "|" + id);
                AttributeModifier.Operation op = opIdx == 1
                        ? AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                        : (opIdx == 2 ? AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL : AttributeModifier.Operation.ADD_VALUE);
                UUID uuid = permAttrUuid(mapKey);
                Double desired = cap.getBorrowedCustomAttributes().get(mapKey);
                Port.removeModifier(inst, uuid);
                if (desired != null && Math.abs(desired) > 1e-6) {
                    inst.addTransientModifier(Port.modifier(uuid, "Permanent Severed " + id.getPath(),
                            desired, op));
                }
            }
        }

        // Ensure core permanent TRAIT_ATTRIBUTES bonuses sync nicely too
        if (!cap.hasBorrowedTrait(ISeveredCapability.TRAIT_ATTRIBUTES)) {
            clearPermCoreAttr(entity, Attributes.ATTACK_DAMAGE.value(), permAttrUuid("core:atk"));
            clearPermCoreAttr(entity, Attributes.ARMOR.value(), permAttrUuid("core:armor"));
            clearPermCoreAttr(entity, Attributes.MOVEMENT_SPEED.value(), permAttrUuid("core:speed"));
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
            AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
            if (armor != null && Port.getModifier(armor, permAttrUuid("block:hardness")) == null) {
                armor.addTransientModifier(Port.modifier(permAttrUuid("block:hardness"), "Severed Block Hardness",
                        12.0, AttributeModifier.Operation.ADD_VALUE));
            }
        } else {
            clearPermCoreAttr(entity, Attributes.ARMOR.value(), permAttrUuid("block:hardness"));
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_PHASE)) {
            AttributeInstance kb = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null && Port.getModifier(kb, permAttrUuid("block:phase")) == null) {
                kb.addTransientModifier(Port.modifier(permAttrUuid("block:phase"), "Severed Block Phase",
                        0.6, AttributeModifier.Operation.ADD_VALUE));
            }
        } else {
            clearPermCoreAttr(entity, Attributes.KNOCKBACK_RESISTANCE.value(), permAttrUuid("block:phase"));
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_IMMUNITIES)
                && cap.getBorrowedImmunityFlags().contains("knockback")) {
            AttributeInstance kb = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null && Port.getModifier(kb, permAttrUuid("imm:kb")) == null) {
                kb.addTransientModifier(Port.modifier(permAttrUuid("imm:kb"), "Severed Immunity Knockback",
                        1.0, AttributeModifier.Operation.ADD_VALUE));
            }
        } else {
            clearPermCoreAttr(entity, Attributes.KNOCKBACK_RESISTANCE.value(), permAttrUuid("imm:kb"));
        }
    }

    private static void clearPermCoreAttr(LivingEntity entity, Attribute attr, UUID uuid) {
        AttributeInstance inst = entity.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr));
        if (inst != null) {
            Port.removeModifier(inst, uuid);
        }
    }

    public static UUID permAttrUuid(String key) {
        return UUID.nameUUIDFromBytes(("abovethememe:perm_attr:" + key).getBytes(StandardCharsets.UTF_8));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurtHighest(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }

        // Block Blast Immunity & Phase Suffocation Immunity
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION)
                && (hasActiveTraitOrGrafted(victim, ISeveredCapability.TRAIT_BLOCK_BLAST)
                || hasBorrowedImmunity(victim, "explosion"))) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if ((event.getSource().is(DamageTypes.IN_WALL) || event.getSource().is(DamageTypes.CRAMMING))
                && hasActiveTraitOrGrafted(victim, ISeveredCapability.TRAIT_BLOCK_PHASE)) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }

        // Authentic per-flag TRAIT_IMMUNITIES & Fire/Lava/Magma fluidity interception
        if (event.getSource().is(DamageTypeTags.IS_FIRE) && (hasBorrowedImmunity(victim, "fire")
                || hasActiveBlockSpecial(victim, "fluid_flow_lava")
                || hasActiveBlockSpecial(victim, "fluid_flow_fire")
                || hasActiveBlockSpecial(victim, "lava_burn")
                || hasActiveBlockSpecial(victim, "fire_burn")
                || hasActiveBlockSpecial(victim, "magma")
                || hasActiveBlockSpecial(victim, "lava_destroy_items"))) {
            victim.clearFire();
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypes.HOT_FLOOR)
                && (hasActiveBlockSpecial(victim, "magma") || hasActiveBlockSpecial(victim, "lava_destroy_items"))) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypes.THORNS)
                && event.getSource().getEntity() instanceof LivingEntity thornSrc
                && NativeMobMechanicEngine.hasSeveredBio(thornSrc, NativeMobMechanicEngine.BIO_THORNS)) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_FALL) && hasBorrowedImmunity(victim, "fall")) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_DROWNING) && hasBorrowedImmunity(victim, "drown")) {
            victim.setAirSupply(victim.getMaxAirSupply());
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_FREEZING) && hasBorrowedImmunity(victim, "freeze")) {
            victim.setTicksFrozen(0);
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.WITCH_RESISTANT_TO)
                && hasCapabilityOnlyBorrowedImmunity(victim, "magic")
                && !hasAnyEquippedImmunity(victim, "magic")) {
            event.setAmount(event.getAmount() * 0.15f);
        }

        // Severed attacker TRAIT_TRUE_DAMAGE -> curb minimum pierce spam
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            boolean severedTrueDmg = SeveredCapabilityProvider.get(attacker)
                    .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_TRUE_DAMAGE))
                    .orElse(false);
            if (severedTrueDmg) {
                event.setAmount(Math.min(event.getAmount(), 2.0f));
            }
        }
        RAW_HURT_AMOUNTS.put(victim, event.getAmount());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLivingHurtLowest(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        Float raw = RAW_HURT_AMOUNTS.remove(victim);
        if (event.isCanceled()) {
            return;
        }

        ISeveredCapability victimCap = SeveredCapabilityProvider.get(victim).orElse(null);
        // 1. Severed TRAIT_DAMAGE_CAP on victim defeats external DamageLimit / adaptation clamps!
        if (victimCap != null && victimCap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP)) {
            if (raw != null && raw > event.getAmount()) {
                event.setAmount(raw);
            }
            victimCap.setBypassDamageCapUntilTick(victim.level().getGameTime() + 2);
            victim.invulnerableTime = 0;
        }

        // 2. Borrowed / Grafted TRAIT_TRUE_DAMAGE on attacker: armor-piercing % maxHP true damage!
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            if (hasActiveTraitOrGrafted(attacker, ISeveredCapability.TRAIT_TRUE_DAMAGE)) {
                float bonus = Math.min(60.0f, Math.max(4.0f, victim.getMaxHealth() * 0.10f));
                event.setAmount(event.getAmount() + bonus);
                victim.invulnerableTime = 0;
                if (victimCap != null) {
                    victimCap.setBypassDamageCapUntilTick(victim.level().getGameTime() + 2);
                }
            }

            // Borrowed / Grafted TRAIT_INFECTION_AURA on attacker -> inflict exact mod infection effect!
            if (hasActiveTraitOrGrafted(attacker, ISeveredCapability.TRAIT_INFECTION_AURA)) {
                MobEffect eff = resolveActiveInfectionEffect(attacker);
                if (eff != null) {
                    victim.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 200, 1));
                    if (victim.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.WITCH, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                                victim.getZ(), 10, 0.35, 0.4, 0.35, 0.04);
                    }
                }
            }

            // Grafted/Borrowed magma, ice, cobweb, honey combat effects
            if (hasActiveBlockSpecial(attacker, "magma")
                    || isLavaFlowActive(attacker)
                    || hasActiveBlockSpecial(attacker, "fluid_flow_fire")
                    || hasActiveBlockSpecial(attacker, "lava_burn")
                    || hasActiveBlockSpecial(attacker, "fire_burn")) {
                victim.igniteForSeconds(6);
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                            victim.getZ(), 10, 0.3, 0.3, 0.3, 0.04);
                }
            }
            if (hasActiveBlockSpecial(attacker, "fluid_flow_water")) {
                if (attacker.isOnFire()) {
                    attacker.clearFire();
                }
                Vec3 look = attacker.getLookAngle();
                victim.setDeltaMovement(victim.getDeltaMovement().add(look.x * 0.65, 0.25, look.z * 0.65));
                victim.hurtMarked = true;
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SPLASH, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                            victim.getZ(), 14, 0.35, 0.35, 0.35, 0.08);
                }
            }
            if (attacker != victim && event.getSource().getDirectEntity() == attacker
                    && ConceptItemGrafting.hasGraftedSkill(attacker.getMainHandItem(), "pearl:recoil")) {
                event.setAmount(event.getAmount() + 5.0f);
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.PORTAL, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5,
                            victim.getZ(), 10, 0.25, 0.3, 0.25, 0.08);
                }
            }
            if (attacker != victim && event.getSource().getDirectEntity() == attacker) {
                BlockEssence.hit(attacker, victim);
                for (MobEffectInstance graftedEff : ConceptItemGrafting.getGraftedEffectSpecs(attacker.getMainHandItem())) {
                    if (graftedEff.getEffect().value().isBeneficial()) {
                        CarrierEffects.apply(attacker, attacker, graftedEff);
                    } else if (!KnifeCombatMemory.protectedTarget(attacker, victim)) {
                        CarrierEffects.apply(attacker, victim, graftedEff);
                    }
                }
            }
            if (hasActiveBlockSpecial(attacker, "ice")) {
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 180));
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SNOWFLAKE, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                            victim.getZ(), 8, 0.3, 0.3, 0.3, 0.04);
                }
            }
            if (hasActiveBlockSpecial(attacker, "cobweb")) {
                Vec3 vel = victim.getDeltaMovement();
                victim.setDeltaMovement(vel.x * 0.2, 0.0, vel.z * 0.2);
                victim.hurtMarked = true;
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBWEB.defaultBlockState()),
                            victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 10, 0.3, 0.3, 0.3, 0.03);
                }
            }
            if (hasActiveBlockSpecial(attacker, "honey")) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
                if (victim.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FALLING_HONEY, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                            victim.getZ(), 8, 0.25, 0.3, 0.25, 0.02);
                }
            }
        }

        // Authentic Magma thorns-burn retaliation on defender
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim
                && hasActiveBlockSpecial(victim, "magma")) {
            attacker.igniteForSeconds(4);
            attacker.hurt(victim.level().damageSources().hotFloor(), 3.0f);
        }

        // 3. Borrowed / Grafted TRAIT_DAMAGE_CAP on victim -> 15% single-hit clamp + progressive adaptation!
        if (hasActiveTraitOrGrafted(victim, ISeveredCapability.TRAIT_DAMAGE_CAP)) {
            String dmgId = event.getSource().getMsgId();
            Map<String, Integer> adaptMap = ADAPT_STACKS.computeIfAbsent(victim, k -> new HashMap<>());
            int stacks = Math.min(5, adaptMap.getOrDefault(dmgId, 0));
            float adapted = event.getAmount() * (1.0f - stacks * 0.15f);
            adaptMap.put(dmgId, Math.min(5, stacks + 1));

            float capLimit = Math.max(2.0f, victim.getMaxHealth() * 0.15f);
            event.setAmount(Math.min(adapted, capLimit));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobEffectApplicable(MobEffectEvent.Applicable event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null) {
            return;
        }
        if ((inst.getEffect() == MobEffects.POISON && hasBorrowedImmunity(victim, "poison"))
                || (inst.getEffect() == MobEffects.WITHER && hasBorrowedImmunity(victim, "wither"))) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        ResourceLocation checkEffId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
        if ((inst.getEffect() == MobEffects.WITHER
                || (checkEffId != null && "witherstormmod:wither_sickness".equals(checkEffId.toString())))
                && NativeMobMechanicEngine.hasBioPassiveOrGrafted(victim, NativeMobMechanicEngine.BIO_WITHER_STORM_CORE)) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        if (inst.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) {
            return;
        }
        ResourceLocation effId = checkEffId;
        if (effId == null || AboveTheMemeMod.MOD_ID.equals(effId.getNamespace())) {
            return;
        }
        LivingEntity lastAttacker = victim.getLastHurtByMob();
        // Check severed sniffed effect ("obs_eff:<effId>") and bio:venom_spines on attacker
        String obsKey = "obs_eff:" + effId;
        if (lastAttacker != null && SeveredCapabilityProvider.get(lastAttacker)
                .map(c -> (c.hasSeveredKey(obsKey) && KnifeCombatMemory.allowLastAttackerFallback(victim, inst))
                        || (inst.getEffect() == MobEffects.POISON
                        && NativeMobMechanicEngine.hasSeveredBio(lastAttacker, NativeMobMechanicEngine.BIO_VENOM_SPINES)))
                .orElse(false)) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        // Check TRAIT_INFECTION_AURA (scoped to source entity's own mod namespace or vanilla Wither)
        if ("minecraft".equals(effId.getNamespace()) && inst.getEffect() != MobEffects.WITHER) {
            return;
        }
        String effNs = effId.getNamespace();
        if (lastAttacker != null && SeveredCapabilityProvider.get(lastAttacker)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA)).orElse(false)
                && isInfectionAuraMatched(lastAttacker, effNs, inst.getEffect().value())) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        double scanRadius = "witherstormmod".equals(effNs) ? 32.0 : 5.0;
        for (Mob nearby : victim.level().getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(scanRadius))) {
            if (SeveredCapabilityProvider.get(nearby).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA)).orElse(false)
                    && isInfectionAuraMatched(nearby, effNs, inst.getEffect().value())) {
                event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobEffectAddedCheckSource(MobEffectEvent.Added event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null || inst.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) {
            return;
        }
        Entity rawSource = event.getEffectSource();
        LivingEntity effectSource = rawSource instanceof LivingEntity le ? le
                : (rawSource instanceof Projectile proj && proj.getOwner() instanceof LivingEntity owner ? owner : null);
        if (effectSource == null) {
            return;
        }
        ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
        if (effId == null || AboveTheMemeMod.MOD_ID.equals(effId.getNamespace())) {
            return;
        }
        String effNs = effId.getNamespace();
        boolean block = SeveredCapabilityProvider.get(effectSource)
                .map(c -> (inst.getEffect() == MobEffects.POISON
                        && NativeMobMechanicEngine.hasSeveredBio(effectSource, NativeMobMechanicEngine.BIO_VENOM_SPINES))
                        || (!("minecraft".equals(effNs) && inst.getEffect() != MobEffects.WITHER)
                        && c.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA)
                        && isInfectionAuraMatched(effectSource, effNs, inst.getEffect().value())))
                .orElse(false);
        if (block) {
            victim.removeEffect(inst.getEffect());
        }
    }

    private static boolean isInfectionAuraMatched(LivingEntity source, String effNs, MobEffect eff) {
        if ("minecraft".equals(effNs)) {
            return eff == MobEffects.WITHER
                    && (source instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                    || source instanceof net.minecraft.world.entity.monster.WitherSkeleton);
        }
        ResourceLocation srcId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(source.getType());
        if (srcId != null && effNs.equals(srcId.getNamespace())) {
            return true;
        }
        return "srpsystem".equals(effNs) && (source.getPersistentData().contains("srpsystem:colony")
                || source.getPersistentData().contains("srp_colony")
                || source.getPersistentData().contains("Colony"));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingConversionPre(LivingConversionEvent.Pre event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA)).orElse(false)) {
            event.setCanceled(true);
            return;
        }
        if (entity instanceof net.minecraft.world.entity.npc.Villager
                && event.getOutcome() == net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER) {
            LivingEntity attacker = entity.getLastHurtByMob();
            if (attacker instanceof net.minecraft.world.entity.monster.Zombie
                    && NativeMobMechanicEngine.hasSeveredBio(attacker, NativeMobMechanicEngine.BIO_ZOMBIE_INFECT)) {
                event.setCanceled(true);
                return;
            }
        }
        for (Mob nearby : entity.level().getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(8.0))) {
            if (SeveredCapabilityProvider.get(nearby).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_INFECTION_AURA)).orElse(false)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dying = event.getEntity();
        if (dying.level().isClientSide || !(dying.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(dying).orElse(null);

        // 1. Severed TRAIT_REBIRTH_SUMMON -> suppress death-rebirth/parasite bursts cleanly!
        if (cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_REBIRTH_SUMMON)) {
            long purgeNow = sl.getGameTime();
            SUMMON_SUPPRESSIONS.removeIf(b -> purgeNow > b.expireTick());
            while (SUMMON_SUPPRESSIONS.size() >= 64) {
                SUMMON_SUPPRESSIONS.remove(0);
            }
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(dying.getType());
            String ns = id != null ? id.getNamespace() : "minecraft";
            SUMMON_SUPPRESSIONS.add(new SuppressionBubble(sl.dimension(), dying.position(), ns, purgeNow + 20L));
        }

        // 2. Borrowed / Grafted TRAIT_REBIRTH_SUMMON (or skill:totem) -> conceptually cheat ANY fatal blow once every 60s!
        UUID forcedKill = FORCING_ANOMALY_KILL.get();
        if (forcedKill != null && forcedKill.equals(dying.getUUID())) {
            return;
        }
        long now = sl.getGameTime();
        boolean hasRebirth = hasActiveTraitOrGrafted(dying, ISeveredCapability.TRAIT_REBIRTH_SUMMON)
                || hasActiveSkillOrGrafted(dying, "skill:totem");
        long pdCd = dying.getPersistentData().getLong("abovethememe:rebirth_cd");
        long cdEnd = cap != null ? Math.max(cap.getRebirthCooldownEndTick(), pdCd) : pdCd;
        if (hasRebirth && now >= cdEnd) {
            event.setCanceled(true);
            dying.getPersistentData().remove("abovethememe:sever_killed");
            dying.getPersistentData().putLong("abovethememe:rebirth_cd", now + 1200L);
            if (cap != null) {
                cap.setBypassDamageCapUntilTick(now + 4);
                cap.setRebirthCooldownEndTick(now + 1200L); // 60s cooldown
            }
            dying.setHealth(Math.max(6.0f, dying.getMaxHealth() * 0.5f));
            dying.setAbsorptionAmount(Math.max(dying.getAbsorptionAmount(), 8.0f));
            List<MobEffect> harmful = new ArrayList<>();
            for (MobEffectInstance inst : dying.getActiveEffects()) {
                if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    harmful.add(inst.getEffect().value());
                }
            }
            harmful.forEach(effect -> dying.removeEffect(com.abovethememe.port.Port.effect(effect)));

            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, dying.getX(), dying.getY() + 1.0, dying.getZ(),
                    40, 0.6, 0.8, 0.6, 0.2);
            sl.playSound(null, dying.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.9f, 1.1f);
            if (dying instanceof ServerPlayer sp) {
                ConceptSight.tell(sp, Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".mod_trait.rebirth_triggered")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamageHighest(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        RAW_DAMAGE_AMOUNTS.put(victim, event.getNewDamage());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLivingDamageLowest(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        Float raw = RAW_DAMAGE_AMOUNTS.remove(victim);
        if (Port.canceledDamage(event)) {
            return;
        }
        ISeveredCapability victimCap = SeveredCapabilityProvider.get(victim).orElse(null);
        if (victimCap != null && victimCap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP)) {
            if (raw != null && raw > event.getNewDamage()) {
                event.setNewDamage(raw);
            }
            victimCap.setBypassDamageCapUntilTick(victim.level().getGameTime() + 2);
            victim.invulnerableTime = 0;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLivingKnockBack(LivingKnockBackEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        AttributeInstance kbInst = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (cap != null && cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)) {
            if (event.isCanceled()) {
                event.setCanceled(false);
            }
            if (kbInst != null && Port.getModifier(kbInst, SEVER_KB_IMMUNITY_UUID) == null) {
                kbInst.addTransientModifier(Port.modifier(SEVER_KB_IMMUNITY_UUID,
                        "Severed Knockback Immunity", -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            if (event.getStrength() < 0.4f) {
                event.setStrength(Math.max(0.4f, event.getOriginalStrength()));
            }
            return;
        }
        if (kbInst != null && Port.getModifier(kbInst, SEVER_KB_IMMUNITY_UUID) != null) {
            Port.removeModifier(kbInst, SEVER_KB_IMMUNITY_UUID);
        }
        if (hasBorrowedImmunity(entity, "knockback")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || SUMMON_SUPPRESSIONS.isEmpty()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof Mob mob)
                || event.loadedFromDisk()
                || mob.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)) {
            return;
        }
        long now = event.getLevel().getGameTime();
        ResourceKey<Level> dim = event.getLevel().dimension();
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        String ns = id != null ? id.getNamespace() : "minecraft";

        boolean matched = false;
        boolean hasExpired = false;
        for (SuppressionBubble bubble : SUMMON_SUPPRESSIONS) {
            if (now > bubble.expireTick()) {
                hasExpired = true;
                continue;
            }
            if (!matched && bubble.dim().equals(dim) && mob.position().distanceToSqr(bubble.pos()) <= 144.0) {
                boolean matchNs = "minecraft".equals(ns)
                        ? (ns.equals(bubble.modNamespace()) && mob instanceof Enemy)
                        : ns.equals(bubble.modNamespace());
                if (matchNs) {
                    event.setCanceled(true);
                    matched = true;
                }
            }
        }
        if (hasExpired) {
            SUMMON_SUPPRESSIONS.removeIf(b -> now > b.expireTick());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_REGEN_COLONY)).orElse(false)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);

        BorrowedFlightSpeed.refresh(entity,cap);
        if (cap != null && entity instanceof Mob mob) MotionClips.suppress(mob,cap);
        // Victim suppressions (Colony strip, custom AI Goal scrub, SynchedEntityData suppression, Wither Storm laws)
        if (cap != null) {
            if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_REGEN_COLONY) && (entity.tickCount + entity.getId()) % 10 == 0) {
                entity.setAbsorptionAmount(0.0f);
                entity.getPersistentData().remove("srpsystem:colony");
                entity.getPersistentData().remove("srp_colony");
                entity.getPersistentData().remove("Colony");
            }
            if (!cap.getSeveredKeys().isEmpty() && (entity.tickCount + entity.getId()) % 10 == 0) {
                boolean doGoals = (entity.tickCount + entity.getId()) % 20 == 0 && entity instanceof Mob;
                for (String key : cap.getSeveredKeys()) {
                    if (key.startsWith("synched:")) {
                        ModEntityDeepInspector.suppressSynchedField(entity, key);
                    } else if (key.startsWith("nbt:")) {
                        String nbtPath = key.substring(4);
                        ModMechanicInspector.suppressPersistentTagByPath(entity.getPersistentData(), nbtPath);
                        ModEntityDeepInspector.tryReflectivelySuppressNbtField(entity, nbtPath);
                    } else if (doGoals && key.startsWith("goal:")) {
                        ModMechanicInspector.stripGoalClassFromMob((Mob) entity, key.substring(5));
                    }
                }
            }
            if (ModEntityDeepInspector.isWitherStorm(entity)) {
                ModEntityDeepInspector.enforceWitherStormSeveredState(entity, cap);
            }
        }

        // Fast fluid/fire entity aura particles & water cushion droplets (every 10 ticks + fall check)
        if (entity.isAlive()) {
            boolean tick10 = (entity.tickCount + entity.getId()) % 10 == 0;
            if (tick10) {
                int capLiquid = LivingLiquefactionHandler.getLiquidForm(cap);
                if (isLavaFlowActive(entity) && capLiquid != LivingLiquefactionHandler.LIQUID_LAVA) {
                    sl.sendParticles(ParticleTypes.DRIPPING_LAVA, entity.getX(), entity.getY() + entity.getBbHeight() * 0.65,
                            entity.getZ(), 4, 0.35, 0.4, 0.35, 0.02);
                    sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5,
                            entity.getZ(), 2, 0.3, 0.3, 0.3, 0.02);
                }
                if (hasActiveBlockSpecial(entity, "lava_burn") || hasActiveBlockSpecial(entity, "fire_burn")
                        || (hasActiveBlockSpecial(entity, "fluid_flow_fire") && capLiquid != LivingLiquefactionHandler.LIQUID_FIRE)) {
                    sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6,
                            entity.getZ(), 4, 0.35, 0.35, 0.35, 0.03);
                    sl.sendParticles(ParticleTypes.LAVA, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5,
                            entity.getZ(), 1, 0.25, 0.2, 0.25, 0.0);
                }
                if (hasActiveBlockSpecial(entity, "fluid_flow_water")) {
                    if (capLiquid != LivingLiquefactionHandler.LIQUID_WATER) {
                        sl.sendParticles(ParticleTypes.DRIPPING_WATER, entity.getX(), entity.getY() + entity.getBbHeight() * 0.7,
                                entity.getZ(), 4, 0.35, 0.35, 0.35, 0.02);
                    }
                    if (entity.isOnFire()) {
                        entity.clearFire();
                    }
                }
                if (hasActiveBlockSpecial(entity, "lava_destroy_items")) {
                    ConceptSight.particles(sl, ParticleTypes.ENCHANT, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6,
                            entity.getZ(), 3, 0.35, 0.35, 0.35, 0.05);
                    for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, entity.getBoundingBox().inflate(1.5))) {
                        if (proj.isAlive() && proj.getOwner() != entity) {
                            sl.sendParticles(ParticleTypes.LAVA, proj.getX(), proj.getY(), proj.getZ(), 6, 0.15, 0.15, 0.15, 0.03);
                            proj.discard();
                        }
                    }
                }
            }
            if (entity.fallDistance > 1.5f && hasActiveBlockSpecial(entity, "water_cushion")
                    && (entity.tickCount + entity.getId()) % 4 == 0) {
                sl.sendParticles(ParticleTypes.SPLASH, entity.getX(), entity.getY() + 0.1, entity.getZ(),
                        6, 0.3, 0.05, 0.3, 0.05);
            }
        }

        // Permanent & grafted self mechanics maintenance every 20 ticks
        if ((entity.tickCount + entity.getId()) % 20 == 0) {
            if ((hasBorrowedImmunity(entity, "fire")
                    || hasActiveBlockSpecial(entity, "lava_destroy_items")
                    || hasActiveBlockSpecial(entity, "lava_burn")
                    || hasActiveBlockSpecial(entity, "fire_burn")
                    || hasActiveBlockSpecial(entity, "fluid_flow_lava")
                    || hasActiveBlockSpecial(entity, "fluid_flow_fire"))
                    && entity.getRemainingFireTicks() > 0) {
                entity.clearFire();
            }
            if (cap != null) {
                if (hasBorrowedImmunity(entity, "drown")) {
                    entity.setAirSupply(entity.getMaxAirSupply());
                }
                if (hasBorrowedImmunity(entity, "freeze")) {
                    entity.setTicksFrozen(0);
                }
                if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_ATTRIBUTES)) {
                    ensurePermCoreStats(entity);
                }
                if (!cap.getBorrowedPermanentEffects().isEmpty()) {
                    for (Map.Entry<String, Integer> entry : cap.getBorrowedPermanentEffects().entrySet()) {
                        ResourceLocation rl = ResourceLocation.tryParse(entry.getKey());
                        MobEffect eff = rl != null ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl) : null;
                        if (eff != null) {
                            DoseMemory.renew(entity,entry.getKey(),new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 100, entry.getValue(), true, false));
                        }
                    }
                }
            }

            if (hasActiveTraitOrGrafted(entity, ISeveredCapability.TRAIT_REGEN_COLONY)) {
                if (entity.getHealth() < entity.getMaxHealth()) {
                    entity.heal(1.5f);
                }
                if (entity.getAbsorptionAmount() < 6.0f) {
                    entity.setAbsorptionAmount(6.0f);
                }
            }
            if (hasActiveBlockSpecial(entity, "fluid_flow_lava")
                    || hasActiveBlockSpecial(entity, "fluid_flow_fire")
                    || hasActiveBlockSpecial(entity, "lava_burn")
                    || hasActiveBlockSpecial(entity, "fire_burn")
                    || hasActiveBlockSpecial(entity, "magma")
                    || hasActiveBlockSpecial(entity, "lava_destroy_items")) {
                entity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false));
            }
            if (isLavaFlowActive(entity)
                    || hasActiveBlockSpecial(entity, "lava_burn")
                    || hasActiveBlockSpecial(entity, "fire_burn")
                    || hasActiveBlockSpecial(entity, "fluid_flow_fire")) {
                for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(1.8),
                        o -> o != entity && o.isAlive()
                                && !entity.isAlliedTo(o)
                                && (!(entity instanceof ServerPlayer sp) || ConceptKnifeDispatcher.canPlayerConceptAttack(sp, o))
                                && !(o instanceof net.minecraft.world.entity.OwnableEntity own
                                && own.getOwnerUUID() != null && own.getOwnerUUID().equals(entity.getUUID())))) {
                    other.igniteForSeconds(4);
                    other.hurt(sl.damageSources().inFire(), 2.0f);
                    sl.sendParticles(ParticleTypes.FLAME, other.getX(), other.getY() + other.getBbHeight() * 0.5,
                            other.getZ(), 8, 0.25, 0.3, 0.25, 0.03);
                }
            }
            if (hasActiveBlockSpecial(entity, "fluid_flow_water")) {
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, true, false));
                if (entity.isInWater()) {
                    entity.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 60, 0, true, false));
                }
            }
            if (hasActiveBlockSpecial(entity, "water_extinguish")) {
                sl.sendParticles(ParticleTypes.SPLASH, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5,
                        entity.getZ(), 5, 0.3, 0.25, 0.3, 0.04);
                if (entity.isOnFire()) {
                    entity.clearFire();
                }
                if (!(entity instanceof Player p) || p.mayBuild()) {
                    BlockPos center = entity.blockPosition();
                    for (BlockPos fp : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 2, 2))) {
                        if (entity instanceof Player pl && !sl.mayInteract(pl, fp)) {
                            continue;
                        }
                        if (sl.getBlockState(fp).getBlock() instanceof BaseFireBlock) {
                            sl.setBlock(fp, Blocks.AIR.defaultBlockState(), 3);
                            sl.sendParticles(ParticleTypes.SMOKE, fp.getX() + 0.5, fp.getY() + 0.3, fp.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.02);
                            sl.playSound(null, fp, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1.2f);
                        }
                    }
                }
            }
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
                for (MobEffectInstance graftedEff : ConceptItemGrafting.getGraftedEffectSpecs(entity.getItemBySlot(slot))) {
                    if (graftedEff.getEffect().value().isBeneficial() && !graftedEff.getEffect().value().isInstantenous()) {
                        // Keep a short renewable lease for worn gear. Removing it must not leave a permanent buff.
                        int duration = graftedEff.isInfiniteDuration() ? 80 : Math.min(80, graftedEff.getDuration());
                        CarrierEffects.apply(entity, entity, new MobEffectInstance(graftedEff.getEffect(), duration,
                                graftedEff.getAmplifier(), graftedEff.isAmbient(), graftedEff.isVisible(), graftedEff.showIcon()));
                    }
                }
            }
        }

        // Infection aura pulse every 40 ticks
        if ((entity.tickCount + entity.getId()) % 40 == 0
                && hasActiveTraitOrGrafted(entity, ISeveredCapability.TRAIT_INFECTION_AURA)) {
            MobEffect eff = resolveActiveInfectionEffect(entity);
            if (eff != null) {
                ServerPlayer spEntity = entity instanceof ServerPlayer sp ? sp : null;
                for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(4.5),
                        m -> m != entity && m.isAlive() && !entity.isAlliedTo(m)
                                && (m instanceof Enemy || (m instanceof Player && ConceptKnifeDispatcher.canPlayerConceptAttack(spEntity, m))))) {
                    target.addEffect(new MobEffectInstance(com.abovethememe.port.Port.effect(eff), 120, 0));
                }
            }
        }
    }

    private static void ensurePermCoreStats(LivingEntity entity) {
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        applyCoreStatIfMissing(entity, Attributes.ATTACK_DAMAGE.value(), permAttrUuid("core:atk"), "Perm Sever Atk",
                cap.getBorrowedCustomAttributes().getOrDefault("core:atk", 0.0));
        applyCoreStatIfMissing(entity, Attributes.ARMOR.value(), permAttrUuid("core:armor"), "Perm Sever Armor",
                cap.getBorrowedCustomAttributes().getOrDefault("core:armor", 0.0));
        applyCoreStatIfMissing(entity, Attributes.MOVEMENT_SPEED.value(), permAttrUuid("core:speed"), "Perm Sever Speed",
                cap.getBorrowedCustomAttributes().getOrDefault("core:speed", 0.0));
    }

    private static void applyCoreStatIfMissing(LivingEntity entity, Attribute attr, UUID uuid, String name, double val) {
        if (Math.abs(val) <= 1e-6) {
            return;
        }
        AttributeInstance inst = entity.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attr));
        if (inst != null && Port.getModifier(inst, uuid) == null) {
            inst.addTransientModifier(Port.modifier(uuid, name, val, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RAW_HURT_AMOUNTS.clear();
        RAW_DAMAGE_AMOUNTS.clear();
        ADAPT_STACKS.clear();
        SUMMON_SUPPRESSIONS.clear();
        ARCANE_SUPPRESS_UNTIL.clear();
        ARCANE_SUPPRESS_HP_CAP.clear();
        ARCANE_KILLED_PLAYERS.clear();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOutArcaneBridge(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uid = event.getEntity().getUUID();
        ARCANE_SUPPRESS_UNTIL.remove(uid);
        ARCANE_SUPPRESS_HP_CAP.remove(uid);
        ARCANE_KILLED_PLAYERS.remove(uid);
    }

    @SubscribeEvent
    public static void onPlayerRespawnArcaneBridge(PlayerEvent.PlayerRespawnEvent event) {
        clearExecution(event.getEntity());
    }

    private static void clearExecution(LivingEntity entity) {
        UUID uid = entity.getUUID();
        ARCANE_SUPPRESS_UNTIL.remove(uid);
        ARCANE_SUPPRESS_HP_CAP.remove(uid);
        boolean executed = ARCANE_KILLED_PLAYERS.remove(uid);
        entity.getPersistentData().remove(EXECUTED);
        if (executed && entity instanceof ServerPlayer sp) syncExecution(sp, false);
    }

    private static volatile boolean arcaneReflectionInit = false;
    @Nullable
    private static Method arcaneLevelOfStackMethod = null;
    @Nullable
    private static Method arcaneLevelOfPlayerMethod = null;
    @Nullable
    private static Method arcanePlayerProtLevelMethod = null;
    @Nullable
    private static Method arcaneClearProtectionMethod = null;
    @Nullable
    private static Method arcaneClearBothSidesMethod = null;
    @Nullable
    private static Method arcaneEnterMethod = null;
    @Nullable
    private static Method arcaneExitMethod = null;
    @Nullable
    private static Method arcaneAllowRemovalMethod = null;
    @Nullable
    private static Method arcaneReleaseInvulnMethod = null;
    @Nullable
    private static Method arcaneRemoveProtectedUuidMethod = null;
    @Nullable
    private static Method arcaneProtectionSyncTickMethod = null;

    private static final Map<UUID, Long> ARCANE_SUPPRESS_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> ARCANE_SUPPRESS_HP_CAP = new ConcurrentHashMap<>();
    private static final Set<UUID> ARCANE_KILLED_PLAYERS = ConcurrentHashMap.newKeySet();

    private static final ThreadLocal<UUID> FORCING_ANOMALY_HIT = new ThreadLocal<>();
    private static final ThreadLocal<Float> FORCING_ANOMALY_AMOUNT = new ThreadLocal<>();
    private static final ThreadLocal<UUID> FORCING_ANOMALY_KILL = new ThreadLocal<>();

    private static synchronized void ensureArcaneReflection() {
        if (arcaneReflectionInit) {
            return;
        }
        if (!ModList.get().isLoaded("arcanevortex")) {
            arcaneReflectionInit = true;
            return;
        }
        try {
            Class<?> protSource = Class.forName("com.luoee.arcanevortex.Mixin.Protection.ProtectionSource");
            arcaneLevelOfStackMethod = protSource.getMethod("levelOf", ItemStack.class);
            arcaneLevelOfPlayerMethod = protSource.getMethod("levelOf", Player.class);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> playerProt = Class.forName("com.luoee.arcanevortex.Mixin.Protection.PlayerProtection");
            arcanePlayerProtLevelMethod = playerProt.getMethod("level", Entity.class);
            arcaneClearProtectionMethod = playerProt.getMethod("clear", Player.class);
            arcaneClearBothSidesMethod = playerProt.getMethod("clearBothSides", UUID.class);
            arcaneEnterMethod = playerProt.getMethod("enter");
            arcaneExitMethod = playerProt.getMethod("exit");
            arcaneAllowRemovalMethod = playerProt.getMethod("allowRemoval", Player.class, boolean.class);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> scrubber = Class.forName("com.luoee.arcanevortex.Mixin.Protection.ProtectionScrubber");
            arcaneReleaseInvulnMethod = scrubber.getMethod("releaseInvulnerable", Player.class);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> mgr = Class.forName("com.luoee.arcanevortex.Help.PlayerProtectionManager");
            arcaneRemoveProtectedUuidMethod = mgr.getMethod("removeProtectedPlayer", UUID.class);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> syncCls = Class.forName("com.luoee.arcanevortex.Mixin.Protection.ProtectionSync");
            arcaneProtectionSyncTickMethod = syncCls.getMethod("tick", Player.class, float.class);
        } catch (Throwable ignored) {
        }
        arcaneReflectionInit = true;
    }

    private static float getArcaneProtectionLevel(ItemStack stack) {
        ensureArcaneReflection();
        if (arcaneLevelOfStackMethod == null || stack.isEmpty()) {
            return 0.0f;
        }
        try {
            Object res = arcaneLevelOfStackMethod.invoke(null, stack);
            return res instanceof Number n ? n.floatValue() : 0.0f;
        } catch (Throwable ignored) {
            return 0.0f;
        }
    }

    public static boolean isArcaneProtectedPlayer(@Nullable Player player) {
        if (!HAS_ARCANE_VORTEX || player == null) {
            return false;
        }
        ensureArcaneReflection();
        try {
            if (arcanePlayerProtLevelMethod != null
                    && arcanePlayerProtLevelMethod.invoke(null, player) instanceof Number n
                    && n.floatValue() > 1.0E-4f) {
                return true;
            }
            if (arcaneLevelOfPlayerMethod != null
                    && arcaneLevelOfPlayerMethod.invoke(null, player) instanceof Number n
                    && n.floatValue() > 1.0E-4f) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static final String EXECUTED = "abovethememe:sever_killed";

    private static void markExecution(LivingEntity target) {
        if (target.getPersistentData().getBoolean(EXECUTED)) return;
        target.getPersistentData().putBoolean(EXECUTED, true);
        if (HAS_ARCANE_VORTEX && target instanceof ServerPlayer sp) syncExecution(sp, true);
    }

    // Send before vanilla's death packet on forced kills. The local protection cache otherwise hides
    // the death screen and writes full HP directly into synced entity data every frame.
    private static void syncExecution(ServerPlayer player, boolean active) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean(EXECUTED, active);
        ModNetwork.sendToPlayer(player, new SeverSyncPacket(player.getId(), tag));
    }

    public static void clientExecution(Player player, boolean active) {
        if (!player.level().isClientSide) return;
        if (active) {
            player.getPersistentData().putBoolean(EXECUTED, true);
            if (HAS_ARCANE_VORTEX) clearArcaneVortexProtection(player);
        } else {
            player.getPersistentData().remove(EXECUTED);
        }
    }

    private static void clearArcaneVortexProtection(Player player) {
        ensureArcaneReflection();
        try {
            if (arcaneRemoveProtectedUuidMethod != null) {
                arcaneRemoveProtectedUuidMethod.invoke(null, player.getUUID());
            }
        } catch (Throwable ignored) {
        }
        try {
            if (arcaneClearProtectionMethod != null) {
                arcaneClearProtectionMethod.invoke(null, player);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (arcaneClearBothSidesMethod != null) {
                arcaneClearBothSidesMethod.invoke(null, player.getUUID());
            }
        } catch (Throwable ignored) {
        }
        try {
            if (arcaneAllowRemovalMethod != null) {
                arcaneAllowRemovalMethod.invoke(null, player, true);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (arcaneReleaseInvulnMethod != null) {
                arcaneReleaseInvulnMethod.invoke(null, player);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (arcaneProtectionSyncTickMethod != null && !player.level().isClientSide) {
                arcaneProtectionSyncTickMethod.invoke(null, player, 0.0f);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void suppressArcaneProtection(@Nullable Player player, long durationTicks, float hpCap, boolean killed) {
        if (!HAS_ARCANE_VORTEX || player == null || player.level().isClientSide || player.isSpectator()) {
            return;
        }
        UUID uid = player.getUUID();
        long until = player.level().getGameTime() + Math.max(20L, durationTicks);
        ARCANE_SUPPRESS_UNTIL.merge(uid, until, Math::max);
        if (killed) {
            // A lethal bypass hit can finish inside hurt() without needing forceConceptKill.
            markExecution(player);
            ARCANE_KILLED_PLAYERS.add(uid);
            ARCANE_SUPPRESS_HP_CAP.put(uid, 0.0f);
        } else {
            ARCANE_SUPPRESS_HP_CAP.merge(uid, Math.max(0.0f, hpCap), Math::min);
        }
        clearArcaneVortexProtection(player);
    }

    public static void runWithArcaneBypass(@Nullable LivingEntity target, Runnable action) {
        if (action == null) {
            return;
        }
        if (!HAS_ARCANE_VORTEX || !(target instanceof Player p) || p.isSpectator() || p.level().isClientSide) {
            action.run();
            return;
        }
        ensureArcaneReflection();
        clearArcaneVortexProtection(p);
        boolean entered = false;
        try {
            if (arcaneEnterMethod != null) {
                arcaneEnterMethod.invoke(null);
                entered = true;
            }
        } catch (Throwable ignored) {
        }
        try {
            action.run();
        } finally {
            if (entered && arcaneExitMethod != null) {
                try {
                    arcaneExitMethod.invoke(null);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static void forceConceptKill(@Nullable LivingEntity target, DamageSource source) {
        if (target == null || target.level().isClientSide || target.isRemoved()) {
            return;
        }
        if (target instanceof Player p && p.isSpectator()) {
            return;
        }
        SeveredCapabilityProvider.get(target).ifPresent(cap ->
                cap.setBypassDamageCapUntilTick(target.level().getGameTime() + 6));
        UUID prevKill = FORCING_ANOMALY_KILL.get();
        FORCING_ANOMALY_KILL.set(target.getUUID());
        try {
            runWithArcaneBypass(target, () -> {
                markExecution(target);
                if (target instanceof Player p) {
                    suppressArcaneProtection(p, 200L, 0.0f, true);
                }
                boolean wasAlive = target.isAlive() && !target.isDeadOrDying();
                target.invulnerableTime = 0;
                target.setAbsorptionAmount(0.0f);
                target.setHealth(0.0f);
                if (wasAlive && !target.isRemoved()) {
                    target.die(source);
                }
                if (!(target instanceof Player) && !target.isRemoved()
                        && (ModEntityDeepInspector.isWitherStorm(target) || target.isAlive() || target.getHealth() > 0.0f)) {
                    try {
                        java.lang.reflect.Method remSeg = target.getClass().getMethod("removeSegments");
                        remSeg.invoke(target);
                    } catch (Throwable ignored) {
                    }
                    target.kill();
                }
                if (target.isAlive() && target.getHealth() > 0.0f) {
                    clearExecution(target);
                }
            });
        } finally {
            if (prevKill == null) {
                FORCING_ANOMALY_KILL.remove();
            } else {
                FORCING_ANOMALY_KILL.set(prevKill);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void onLivingHurtForceAnomaly(LivingIncomingDamageEvent event) {
        UUID forced = FORCING_ANOMALY_HIT.get();
        if (forced != null && forced.equals(event.getEntity().getUUID()) && event.isCanceled()) {
            event.setCanceled(false);
            Float amt = FORCING_ANOMALY_AMOUNT.get();
            if (amt != null && amt > 0.0f) {
                event.setAmount(Math.max(event.getAmount(), amt));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLivingDeathForceAnomaly(LivingDeathEvent event) {
        UUID forcedKill = FORCING_ANOMALY_KILL.get();
        if (forcedKill != null && forcedKill.equals(event.getEntity().getUUID()) && event.isCanceled()) {
            event.setCanceled(false);
        }
    }

    private static final boolean HAS_ARCANE_VORTEX = ModList.get().isLoaded("arcanevortex");

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerTickArcaneVortexBridge(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide || !HAS_ARCANE_VORTEX) {
            return;
        }
        Player player = event.getEntity();
        UUID uid = player.getUUID();
        long now = player.level().getGameTime();
        Long suppressUntil = ARCANE_SUPPRESS_UNTIL.get(uid);
        boolean activeKillSuppress = ARCANE_KILLED_PLAYERS.contains(uid);
        boolean activeDmgSuppress = suppressUntil != null && now <= suppressUntil;
        if (suppressUntil != null && now > suppressUntil && !activeKillSuppress) {
            ARCANE_SUPPRESS_UNTIL.remove(uid);
            ARCANE_SUPPRESS_HP_CAP.remove(uid);
        }
        if (activeKillSuppress || activeDmgSuppress) {
            clearArcaneVortexProtection(player);
            if (activeKillSuppress && !player.isDeadOrDying() && player.isAlive()) {
                runWithArcaneBypass(player, () -> {
                    player.setAbsorptionAmount(0.0f);
                    player.setHealth(0.0f);
                });
            } else if (activeDmgSuppress && player.isAlive()) {
                Float capHp = ARCANE_SUPPRESS_HP_CAP.get(uid);
                if (capHp != null && player.getHealth() > capHp + 0.05f) {
                    runWithArcaneBypass(player, () -> player.setHealth(capHp));
                }
            }
            return;
        }
        if ((player.tickCount & 7) != 0) {
            return;
        }
        boolean selfImmunitiesSevered = SeveredCapabilityProvider.get(player)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false);
        boolean hasSeveredProtected = false;
        boolean hasIntactProtected = false;
        if (!selfImmunitiesSevered) {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (!st.isEmpty() && getArcaneProtectionLevel(st) > 0.0f) {
                    if (ItemMechanicInspector.isSpecialSevered(st)) {
                        hasSeveredProtected = true;
                    } else {
                        hasIntactProtected = true;
                    }
                }
            }
        }
        if (selfImmunitiesSevered || (hasSeveredProtected && !hasIntactProtected)) {
            clearArcaneVortexProtection(player);
        }
    }

    public static boolean shouldBypassSubclassDamageCap(@Nullable LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        return SeveredCapabilityProvider.get(entity)
                .map(cap -> cap.hasSeveredTrait(ISeveredCapability.TRAIT_DAMAGE_CAP)
                        || cap.hasSeveredKey("bio:" + NativeMobMechanicEngine.BIO_WITHER_STORM_CORE))
                .orElse(false);
    }

    public static boolean executeDamageCapBypassHit(LivingEntity target, DamageSource source, float amount,
                                                     BooleanSupplier normalHurt) {
        return executeBypassHitInternal(target, source, amount, normalHurt, false, false);
    }

    public static boolean executeConceptBypassHit(LivingEntity target, DamageSource source, float amount,
                                                  BooleanSupplier normalHurt) {
        return executeBypassHitInternal(target, source, amount, normalHurt, true, false);
    }

    public static boolean executeConceptBypassHit(LivingEntity target, DamageSource source, float amount,
                                                  BooleanSupplier normalHurt, boolean bypassShield) {
        return executeBypassHitInternal(target, source, amount, normalHurt, true, bypassShield);
    }

    private static boolean executeBypassHitInternal(LivingEntity target, DamageSource source, float amount,
                                                    BooleanSupplier normalHurt, boolean bypassCreativePlayer,
                                                    boolean bypassShield) {
        if (target == null || !target.isAlive() || !Float.isFinite(amount) || amount <= 0.0f) {
            return normalHurt.getAsBoolean();
        }
        boolean hadArcaneProt = HAS_ARCANE_VORTEX && target instanceof Player p && isArcaneProtectedPlayer(p);
        boolean creativeOrInvulnPlayer = bypassCreativePlayer && target instanceof Player p && !p.isSpectator()
                && (p.isCreative() || p.getAbilities().invulnerable || hadArcaneProt);
        if ((target instanceof Player p && p.isSpectator())
                || (!creativeOrInvulnPlayer && target.isInvulnerableTo(source))
                || (!bypassShield && target.isBlocking())) {
            return normalHurt.getAsBoolean();
        }
        SeveredCapabilityProvider.get(target).ifPresent(cap ->
                cap.setBypassDamageCapUntilTick(target.level().getGameTime() + 6));
        target.invulnerableTime = 0;
        ModEntityDeepInspector.clearSubclassDamageBuckets(target);

        final boolean[] out = {false};
        runWithArcaneBypass(target, () -> {
            float hpBefore = target.getHealth();
            float absorbBefore = target.getAbsorptionAmount();
            boolean wasAlive = !target.isDeadOrDying();

            UUID prevHit = FORCING_ANOMALY_HIT.get();
            Float prevAmt = FORCING_ANOMALY_AMOUNT.get();
            boolean normalResult;
            FORCING_ANOMALY_HIT.set(target.getUUID());
            FORCING_ANOMALY_AMOUNT.set(amount);
            try {
                normalResult = normalHurt.getAsBoolean();
            } finally {
                if (prevHit == null) FORCING_ANOMALY_HIT.remove();
                else FORCING_ANOMALY_HIT.set(prevHit);
                if (prevAmt == null) FORCING_ANOMALY_AMOUNT.remove();
                else FORCING_ANOMALY_AMOUNT.set(prevAmt);
            }

            // Honor non-arcane claim cancellation only when not forcing through arcane/creative protection
            if (!normalResult && target instanceof Player p && !p.isCreative() && !p.getAbilities().invulnerable && !hadArcaneProt) {
                out[0] = false;
                return;
            }
            float actualLost = Math.max(0.0f, (hpBefore + absorbBefore) - (target.getHealth() + target.getAbsorptionAmount()));
            if (target.isAlive() && (target.getHealth() > hpBefore || target.getAbsorptionAmount() > absorbBefore + 1.0f)) {
                out[0] = true;
                return;
            }

            float expected = amount;
            if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
                float toughness = target.getAttributes().hasAttribute(Attributes.ARMOR_TOUGHNESS)
                        ? (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS) : 0.0f;
                expected = CombatRules.getDamageAfterAbsorb(target,expected,source, (float) target.getArmorValue(), toughness);
            }
            if (!source.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
                MobEffectInstance res = target.getEffect(MobEffects.DAMAGE_RESISTANCE);
                if (res != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                    int j = Math.max(0, 25 - (res.getAmplifier() + 1) * 5);
                    expected = Math.max(expected * j / 25.0f, 0.0f);
                }
            }
            if (!source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
                float prot = target.level() instanceof ServerLevel sl ? EnchantmentHelper.getDamageProtection(sl,target,source) : 0;
                if (prot > 0) {
                    expected = CombatRules.getDamageAfterMagicAbsorb(expected, (float) prot);
                }
            }

            float deficit = expected - actualLost;
            if (deficit > Math.max(0.5f, expected * 0.25f) && target.isAlive()) {
                float remaining = deficit;
                float curAbsorb = target.getAbsorptionAmount();
                if (curAbsorb > 0.0f) {
                    float absorbTaken = Math.min(curAbsorb, remaining);
                    target.setAbsorptionAmount(curAbsorb - absorbTaken);
                    remaining -= absorbTaken;
                }
                if (remaining > 0.0f) {
                    float nextHp = Math.max(0.0f, target.getHealth() - remaining);
                    target.invulnerableTime = 0;
                    if (nextHp <= 0.0f && wasAlive && !target.isRemoved()) {
                        // forceConceptKill must see a live target so it also calls die().
                        forceConceptKill(target, source);
                    } else {
                        target.setHealth(nextHp);
                    }
                }
                if (hadArcaneProt && target instanceof Player p && !p.isSpectator()) {
                    suppressArcaneProtection(p, 100L, target.getHealth(), !target.isAlive() || target.getHealth() <= 0.0f);
                }
                out[0] = true;
                return;
            }
            if (hadArcaneProt && target instanceof Player p && !p.isSpectator() && actualLost > 0.0f) {
                suppressArcaneProtection(p, 100L, target.getHealth(), !target.isAlive() || target.getHealth() <= 0.0f);
            }
            out[0] = normalResult;
        });
        return out[0];
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.sin.SinScoreTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class EntitySliceProcessor {
    private static final UUID SPLIT_ATTACK_UUID = UUID.fromString("c4a12e88-0921-4d76-a812-3f99100a1001");

    private EntitySliceProcessor() {
    }

    public static void handleLivingPhysicalSplit(ServerLevel level, ServerPlayer player, LivingEntity target,
                                                 ISeveredCapability cap, ConceptKnifeDispatcher.BorrowedForm form) {
        if ((Entity) target instanceof net.neoforged.neoforge.entity.PartEntity<?> || !target.isAlive()) {
            return;
        }
        if (target instanceof Player tp) {
            if (tp.isSpectator()) {
                return;
            }
            int maxDepth = ServerConfig.ENTITY_MAX_SPLIT_DEPTH.get();
            if (cap.getSplitDepth() >= maxDepth) {
                tp.setLastHurtByPlayer(player);
                ModMechanicSeverHandler.forceConceptKill(tp, level.damageSources().playerAttack(player));
                level.sendParticles(ParticleTypes.END_ROD, tp.getX(), tp.getY() + tp.getBbHeight() * 0.5, tp.getZ(), 24, 0.4, 0.5, 0.4, 0.08);
                level.playSound(null, tp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.6f);
                return;
            }
            Vec3 cutNormal = BlockSliceProcessor.computeCutNormal(player, form);
            cap.setSplitDepth(cap.getSplitDepth() + 1);
            cap.setSliceHalfSign(1);
            cap.setSliceNormal((float) cutNormal.x, (float) cutNormal.y, (float) cutNormal.z);
            halveAttackDamage(tp);
            SeveredCapabilityProvider.syncToPersistentData(tp, cap);
            ConceptKnifeDispatcher.syncSever(tp);
            return;
        }
        if (SinScoreTracker.isBossEntity(target) || target.getMaxHealth() >= 200.0f) {
            target.hurt(level.damageSources().playerAttack(player), 6.0f);
            player.displayClientMessage(Component.literal("✦ 首领或超高生命体无法被概念二分为复制体！").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int maxDepth = ServerConfig.ENTITY_MAX_SPLIT_DEPTH.get();
        if (cap.getSplitDepth() >= maxDepth) {
            // Concept sliced too thin -> instant evaporation
            target.setLastHurtByPlayer(player);
            ModMechanicSeverHandler.forceConceptKill(target, level.damageSources().playerAttack(player));
            level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 24, 0.4, 0.5, 0.4, 0.08);
            level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.6f);
            return;
        }

        Vec3 cutNormal = BlockSliceProcessor.computeCutNormal(player, form);
        int nextDepth = cap.getSplitDepth() + 1;

        cap.setSplitDepth(nextDepth);
        cap.setSliceHalfSign(1);
        cap.setSliceNormal((float) cutNormal.x, (float) cutNormal.y, (float) cutNormal.z);
        halveAttackDamage(target);
        SeveredCapabilityProvider.syncToPersistentData(target, cap);
        ConceptKnifeDispatcher.syncSever(target);

        Entity cloned = null;
        try {
            cloned = target.getType().create(level);
        } catch (Throwable ignored) {
        }
        if (cloned instanceof LivingEntity secondHalf) {
            try {
                CompoundTag copyNbt = new CompoundTag();
                target.saveWithoutId(copyNbt);
                copyNbt.remove("UUID");
                copyNbt.remove("Pos");
                copyNbt.remove("Motion");
                copyNbt.remove("Rotation");
                copyNbt.remove("Health");
                copyNbt.remove("HurtTime");
                copyNbt.remove("DeathTime");
                copyNbt.remove("ForgeCaps");
                copyNbt.remove("neoforge:attachments");
                copyNbt.remove("active_effects");
                copyNbt.remove("attributes");
                copyNbt.remove("leash");
                copyNbt.remove("body_armor_item");
                copyNbt.remove("body_armor_drop_chance");
                removeGrants(copyNbt,"NeoForgeData");
                copyNbt.remove("ActiveEffects");
                copyNbt.remove("Passengers");
                copyNbt.remove("Leash");
                copyNbt.remove("Items");
                copyNbt.remove("Inventory");
                copyNbt.remove("ArmorItems");
                copyNbt.remove("HandItems");
                copyNbt.remove("ArmorDropChances");
                copyNbt.remove("HandDropChances");
                copyNbt.remove("Offers");
                copyNbt.remove("SaddleItem");
                copyNbt.remove("ChestedHorse");
                copyNbt.remove("Attributes");
                secondHalf.load(copyNbt);
            } catch (Throwable ignored) {
            }

            secondHalf.moveTo(target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot());
            // Do not clone worn/held equipment onto split halves to prevent equipment duplication.
            if (target.hasCustomName()) {
                secondHalf.setCustomName(target.getCustomName());
                secondHalf.setCustomNameVisible(target.isCustomNameVisible());
            }
            if (target instanceof AgeableMob ageSrc && secondHalf instanceof AgeableMob ageDst) {
                ageDst.setAge(ageSrc.getAge());
            } else if (target instanceof Zombie zSrc && secondHalf instanceof Zombie zDst) {
                zDst.setBaby(zSrc.isBaby());
            }

            if (secondHalf instanceof Mob mob) {
                mob.setPersistenceRequired();
            }
            AttributeInstance origMaxAttr = target.getAttribute(Attributes.MAX_HEALTH);
            AttributeInstance cloneMaxAttr = secondHalf.getAttribute(Attributes.MAX_HEALTH);
            if (origMaxAttr != null && cloneMaxAttr != null) {
                cloneMaxAttr.setBaseValue(Math.max(2.0, origMaxAttr.getBaseValue()));
            }
            secondHalf.setHealth(Math.max(1.0f, target.getHealth()));
            halveAttackDamage(secondHalf);

            SeveredCapabilityProvider.get(secondHalf).ifPresent(cloneCap -> {
                cloneCap.setSplitDepth(nextDepth);
                cloneCap.setMaxHealthCutFactor(cap.getMaxHealthCutFactor());
                ConceptKnifeDispatcher.reapplyHealthBarCut(secondHalf,cloneCap);
                cloneCap.setSliceHalfSign(-1);
                cloneCap.setSliceNormal((float) cutNormal.x, (float) cutNormal.y, (float) cutNormal.z);
                cloneCap.setSeveredJsonMask(cap.getSeveredJsonMask());
                if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
                        && !cap.getBorrowedDisguiseEntityId().isEmpty()) {
                    cloneCap.addBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE, ISeveredCapability.PERMANENT_DURATION);
                    cloneCap.setBorrowedDisguiseEntityId(cap.getBorrowedDisguiseEntityId());
                    cloneCap.setBorrowedDisguiseNbt(cap.getBorrowedDisguiseNbt());
                }
                SeveredCapabilityProvider.syncToPersistentData(secondHalf, cloneCap);
            });

            // Push the two halves apart cleanly along the cut normal
            Vec3 sep = cutNormal.normalize().scale(0.36);
            target.push(sep.x, 0.16, sep.z);
            secondHalf.push(-sep.x, 0.08, -sep.z);

            level.addFreshEntity(secondHalf);
            ConceptKnifeDispatcher.syncSever(secondHalf);
        }
    }

    // Mod serializers can put the live persistent tag directly into saveWithoutId.
    // Keep unrelated variant data. The source remains the sole owner of mounted papers.
    private static void removeGrants(CompoundTag copy, String key) {
        if (!copy.contains(key)) return;
        var data=copy.getCompound(key).copy();
        data.remove(Adhesion.GRANT);
        data.remove(LivingEnchantments.STORED);
        data.remove(ArmorShell.LEARNED);
        data.remove(MountArmor.LEARNED);
        data.remove(PlayerProcesses.RAIN);
        data.remove(PlayerMaterials.LEARNED);
        data.remove(LoomPattern.LEARNED);
        data.remove(UpgradePart.LEARNED);
        data.remove(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
        data.remove(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS);
        data.remove(PlayerUniversalTraitHandler.TAG_GRAFTED_LOOT_TABLE);
        data.remove(PlayerUniversalTraitHandler.TAG_GRAFTED_LOOT_ENTITY);
        data.remove(FollowRules.LIST);
        data.remove(MiningGrants.MOUNT);
        data.remove(ActionRoutes.TICKET);
        data.remove(ActionLinks.SOURCE);
        data.remove(ActionLinks.TOKEN);
        data.remove("abovethememe:severed");
        copy.put(key,data);
    }

    static void halveAttackDamage(LivingEntity entity) {
        AttributeInstance atk = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null && Port.getModifier(atk, SPLIT_ATTACK_UUID) == null) {
            atk.addTransientModifier(Port.modifier(SPLIT_ATTACK_UUID, "Concept Split Half Power", -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}

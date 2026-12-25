package com.abovethememe.core.kindness;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.List;

public final class KindnessLootDispenser {
    private KindnessLootDispenser() {
    }

    /** Modded mobs can intentionally omit a loot table. */
    public static ResourceLocation entityLoot(LivingEntity entity) {
        var key = entity instanceof Mob mob ? mob.getLootTable() : null;
        if (key == null) key = entity.getType().getDefaultLootTable();
        return key == null ? null : key.location();
    }

    public static List<ItemStack> sampleEntityLoot(ServerLevel level, LivingEntity entity, Player virtualOrRealPlayer) {
        List<ItemStack> drops = new ArrayList<>();
        try {
            ResourceLocation tableId = entityLoot(entity);
            if (tableId != null && !tableId.getPath().isEmpty()) {
                LootTable lootTable = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,tableId));
                Player actor = virtualOrRealPlayer != null ? virtualOrRealPlayer : FakePlayerFactory.getMinecraft(level);
                DamageSource source = level.damageSources().playerAttack(actor);
                LootParams params = new LootParams.Builder(level)
                        .withParameter(LootContextParams.ORIGIN, entity.position())
                        .withParameter(LootContextParams.THIS_ENTITY, entity)
                        .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                        .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, actor)
                        .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, actor)
                        .withOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER, actor)
                        .create(LootContextParamSets.ENTITY);
                drops.addAll(lootTable.getRandomItems(params));
            }
        } catch (Exception ex) {
            AboveTheMemeMod.LOGGER.debug("Fallback loot generation for {}: {}", entity.getType(), ex.getMessage());
        }

        drops.removeIf(ItemStack::isEmpty);
        if (drops.isEmpty()) {
            int pick = level.random.nextInt(4);
            ItemStack fallback = switch (pick) {
                case 0 -> new ItemStack(Items.COOKED_BEEF, 1 + level.random.nextInt(2));
                case 1 -> new ItemStack(Items.GOLDEN_CARROT, 1);
                case 2 -> new ItemStack(Items.IRON_NUGGET, 2 + level.random.nextInt(4));
                default -> new ItemStack(Items.GLOW_BERRIES, 2);
            };
            drops.add(fallback);
        }
        return drops;
    }

    static boolean distribute(ServerLevel level,LivingEntity donor) {
        if (DevotionRules.hasChest(donor)) {
            var box=DevotionRules.chest(level,donor);
            if (box==null) return false;
            boolean given=false;
            for (var item:sampleEntityLoot(level,donor,null)) {
                if (!DevotionRules.put(box,item,donor)) {
                    if (!given) return false;
                    donor.spawnAtLocation(item);
                }
                given=true;
            }
            return given;
        }
        var target=level.getEntitiesOfClass(LivingEntity.class,donor.getBoundingBox().inflate(28),
                e->(e instanceof Player || DevotionRules.redirected(donor)) && donor.distanceToSqr(e)<=28*28
                        && DevotionRules.accepts(donor,e,false)).stream()
                .min(java.util.Comparator.comparingDouble(e->donor.distanceToSqr(e))).orElse(null);
        if (target==null) return false;
        toss(level,donor,target);
        return true;
    }

    public static void tossResourcesToPlayer(ServerLevel level, LivingEntity donor, Player targetPlayer) {
        toss(level,donor,targetPlayer);
    }

    private static void toss(ServerLevel level,LivingEntity donor,LivingEntity targetPlayer) {
        if (donor instanceof Mob mob) {
            mob.getLookControl().setLookAt(targetPlayer, 30.0f, 30.0f);
        }
        List<ItemStack> stacks = sampleEntityLoot(level, donor, targetPlayer instanceof Player p?p:null);
        Vec3 from = donor.position().add(0.0, donor.getBbHeight() * 0.65, 0.0);
        Vec3 to = targetPlayer.position().add(0.0, targetPlayer.getBbHeight() * 0.5, 0.0);
        Vec3 delta = to.subtract(from);
        double dist = Math.max(0.5, delta.length());
        Vec3 velocity = delta.normalize().scale(Math.min(0.65, 0.22 + dist * 0.045)).add(0.0, 0.18, 0.0);

        for (ItemStack stack : stacks) {
            ItemEntity itemEntity = new ItemEntity(level, from.x, from.y, from.z, stack.copy());
            itemEntity.setPickUpDelay(5);
            itemEntity.setDeltaMovement(velocity.add(
                    (level.random.nextDouble() - 0.5) * 0.06,
                    0.0,
                    (level.random.nextDouble() - 0.5) * 0.06
            ));
            level.addFreshEntity(itemEntity);
        }

        int xp = 5 + level.random.nextInt(21);
        ExperienceOrb orb = new ExperienceOrb(level, from.x, from.y, from.z, xp);
        orb.setDeltaMovement(velocity);
        level.addFreshEntity(orb);

        level.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 8, 0.3, 0.3, 0.3, 0.04);
        level.sendParticles(ParticleTypes.HEART, from.x, from.y + 0.4, from.z, 3, 0.3, 0.3, 0.3, 0.02);
    }
}

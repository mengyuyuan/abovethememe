package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.BiConsumer;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AnomalyDepthGameTest {
    private static void encounter(GameTestHelper h, BiConsumer<ServerPlayer, ImpostorEntity> test) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h);
            var imp = ModEntities.IMPOSTOR.get().create(h.getLevel());
            imp.setNoAi(true);
            imp.setMobDisguise("minecraft:villager", "Villager");
            imp.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6))));
            player.setYRot(0);
            player.setXRot(0);
            h.assertTrue(h.getLevel().addFreshEntity(imp), "Spawn failed");
            try {
                test.accept(player, imp);
            } finally {
                h.getLevel().getEntitiesOfClass(ItemEntity.class, imp.getBoundingBox().inflate(2))
                        .forEach(ItemEntity::discard);
                imp.discard();
            }
            h.succeed();
        });
    }

    private static void panel(ServerPlayer player, ImpostorEntity imp) {
        ConceptKnifeDispatcher.handleTraitSeverRequest(player, new SeverTraitRequestPacket(
                OpenTraitSeverScreenPacket.MODE_ENTITY, imp.getId(), BlockPos.ZERO,
                SeverTraitRequestPacket.ACTION_HEALTH_BAR, 0, "", 1f));
    }

    private static void checkBar(GameTestHelper h, ImpostorEntity imp, float expected) {
        var bars = h.getLevel().getEntitiesOfClass(ItemEntity.class, imp.getBoundingBox().inflate(2),
                drop -> drop.getItem().getItem() instanceof SeveredHealthBarItem);
        h.assertTrue(expected == 0 ? bars.isEmpty() : bars.size() == 1
                && SeveredHealthBarItem.getSeveredHp(bars.get(0).getItem()) == expected, "Unexpected health bar yield");
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void priorityAppliesToBladeActionsOnly(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            h.assertTrue(AnomalyDepth.NIETZSCHE_FINGER.label().equals("8+")
                    && AnomalyDepth.AUTHOR_BRUSH.outranks(AnomalyDepth.NIETZSCHE_FINGER)
                    && !AnomalyDepth.CONCEPT_KNIFE.outranks(AnomalyDepth.AUTHOR_BRUSH)
                    && !AnomalyDepth.AUTHOR_BRUSH.outranks(AnomalyDepth.CONCEPT_KNIFE), "Wrong depth ordering");
            var cap = KindnessCapabilityProvider.get(p).orElseThrow();
            cap.setInfected(true);
            cap.setKindnessProgress(10f);
            var blade = p.getMainHandItem();
            p.getInventory().setItem(3, blade);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            p.attack(imp);
            h.assertTrue(imp.isAlive() && imp.getHealth() == 20, "Passive inventory blade bypassed infection");
            p.getInventory().setItem(3, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.MAIN_HAND, blade);
            p.attack(imp);
            h.assertFalse(imp.isAlive(), "Infection intercepted a direct concept cut");
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void transformedAttackerCanUseAttachedBlade(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            MadubiaoCapabilityProvider.get(p).orElseThrow().setFullyTransformed(true);
            var stick = new ItemStack(Items.STICK);
            ConceptBladeAttachment.attach(stick);
            p.setItemInHand(InteractionHand.MAIN_HAND, stick);
            p.attack(imp);
            h.assertFalse(imp.isAlive(), "Horse form canceled an active blade");
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void frozenActorCannotUseAlternateEntryPoints(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            var cap = SeveredCapabilityProvider.get(p).orElseThrow();
            cap.setTimeFreezeTicks(30);
            p.attack(imp);
            panel(p, imp);
            ConceptKnifeDispatcher.handleAirLeftClick(p);
            ConceptKnifeDispatcher.triggerSpaceWarp(p);
            h.assertTrue(imp.isAlive() && imp.getHealth() == 20, "Frozen attacker acted");
            checkBar(h, imp, 0);
            cap.setTimeFreezeTicks(0);
            p.attack(imp);
            h.assertFalse(imp.isAlive(), "Thawed actor could not attack");
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void meltingCannotBeHarvestedByPanelOrPath(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            var can = new ItemStack(ModItems.IMPOSTOR_WATERING_CAN.get());
            p.setItemInHand(InteractionHand.OFF_HAND, can);
            imp.startMeltingIntoMud(p, can);
            float hp = imp.getHealth();
            panel(p, imp);
            ConceptKnifeDispatcher.cutEntityHealthBar(p, imp, ConceptKnifeDispatcher.BorrowedForm.DEFAULT, .35f, false, false);
            h.assertTrue(imp.isMelting() && imp.isAlive() && imp.getHealth() == hp, "Melting double was harvested");
            checkBar(h, imp, 0);
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void firstCutSurvivesDisguiseChangeAndManualThaw(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            var level = h.getLevel();
            imp.setMobDisguise("minecraft:sheep", "Sheep");
            float hp = imp.getHealth();
            var entry = RealityLogLedger.catalogEntity(level, imp, p);
            var cap = SeveredCapabilityProvider.get(imp).orElseThrow();
            cap.setTimeFreezeTicks(20);
            p.attack(imp);
            imp.markExposed(level, "witness");
            actor(h).attack(imp);
            WorldConceptHandler.detonateTimeStopBurst(level, imp, cap);
            h.assertTrue(imp.isAlive() && imp.getHealth() > hp && cap.getDelayedBurstDamage() == hp,
                    "Second swing or early release changed pending execution");
            h.assertTrue(RealityLogRewriter.applyEdit(level.getServer(), null, entry.id(), "frozen=false"), "Edit failed");
            h.assertTrue(!imp.isAlive() && cap.getTimeFreezeTicks() == 0 && cap.getDelayedBurstDamage() == 0
                    && imp.getKillCredit() == p, "Manual thaw lost first credit or retained pending hit");
            WorldConceptHandler.detonateTimeStopBurst(level, imp, cap);
            checkBar(h, imp, hp);
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void absentPlayerStillDropsOneOriginalBar(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            var cap = SeveredCapabilityProvider.get(imp).orElseThrow();
            cap.setTimeFreezeTicks(20);
            imp.setHealth(3f);
            p.attack(imp);
            imp.setLastHurtByPlayer(null);
            imp.markExposed(h.getLevel(), "witness");
            cap.setTimeFreezeTicks(0);
            WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), imp, cap);
            h.assertFalse(imp.isAlive(), "Stored hit required player presence");
            checkBar(h, imp, 3);
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void onlyAnActiveDirectBladeFoldsTruck(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var p = actor(h);
            var truck = ModEntities.DAYUN_TRUCK.get().create(level);
            truck.moveTo(p.position().add(0, 0, 2));
            level.addFreshEntity(truck);
            var arrow = new Arrow(level, p,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null);
            try {
                truck.hurt(level.damageSources().arrow(arrow, p), 2f);
                h.assertTrue(truck.isAlive(), "Indirect hit folded truck");
                take(h, ConceptRules.self(p), "blade:identity");
                p.attack(truck);
                h.assertTrue(truck.isAlive() && !VoidPrisonManager.isMetaLevelAnomaly(p.getMainHandItem()),
                        "Blade retained identity privileges");
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                p.attack(truck);
                h.assertFalse(truck.isAlive(), "Valid offhand blade was shadowed");
            } finally {
                truck.discard();
                arrow.discard();
                level.getEntitiesOfClass(com.abovethememe.entity.DayunFlatEntity.class,
                        truck.getBoundingBox().inflate(3)).forEach(e -> e.discard());
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void edgeCannotBeBypassedWithAnotherInput(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            take(h, ConceptRules.self(p), "blade:edge");
            p.attack(imp);
            panel(p, imp);
            ConceptKnifeDispatcher.handleAirLeftClick(p);
            h.assertTrue(imp.isAlive() && imp.getHealth() == 20, "Missing edge still cut a double");
            checkBar(h, imp, 0);
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void oldPendingCutWithoutSnapshotStillResolvesOnce(GameTestHelper h) {
        encounter(h, (p, imp) -> {
            var cap = SeveredCapabilityProvider.get(imp).orElseThrow();
            imp.getPersistentData().putUUID("abovethememe:frozen_impostor_cut", p.getUUID());
            imp.setLastHurtByPlayer(p);
            cap.setDelayedBurstDamage(40);
            float hp = imp.getHealth();
            WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), imp, cap);
            WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), imp, cap);
            h.assertTrue(!imp.isAlive() && cap.getDelayedBurstDamage() == 0 && imp.getKillCredit() == p,
                    "Legacy execution was lost");
            checkBar(h, imp, hp);
        });
    }

    @GameTest(template="arena", batch="anomaly_depth", timeoutTicks=100)
    public static void crystalRequiresEdgeOnRightClick(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            p.setYRot(0);
            p.setXRot(0);
            var level = h.getLevel();
            var crystal = new EndCrystal(level, p.getX(), p.getY(), p.getZ() + 3);
            level.addFreshEntity(crystal);
            try {
                take(h, ConceptRules.self(p), "blade:edge");
                ConceptKnifeDispatcher.handleRightClick(p);
                h.assertFalse(crystal.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE),
                        "Missing edge took explosive trait");
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                ConceptKnifeDispatcher.handleRightClick(p);
                h.assertTrue(crystal.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE),
                        "Intact blade could not take explosive trait");
            } finally {
                crystal.discard();
            }
            h.succeed();
        });
    }
}

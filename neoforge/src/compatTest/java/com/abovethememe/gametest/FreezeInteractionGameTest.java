package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.DesktopActionPacket.Action;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.BiConsumer;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FreezeInteractionGameTest {
    private static final String BATCH = "freeze_interaction";

    private static void encounter(GameTestHelper h, BiConsumer<ServerPlayer, ImpostorEntity> run) {
        CarrierArena.whenTracking(h, () -> {
            var actor = KnifeRuleGameTest.actor(h);
            var target = ModEntities.IMPOSTOR.get().create(h.getLevel());
            target.setNoAi(true);
            target.setMobDisguise("minecraft:villager", "Villager");
            target.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6))));
            h.assertTrue(h.getLevel().addFreshEntity(target), "Spawn failed");
            try {
                run.accept(actor, target);
            } finally {
                target.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = BATCH, timeoutTicks = 100)
    public static void frozenPaperAndMining(GameTestHelper h) {
        encounter(h, (p, target) -> {
            var cap = SeveredCapabilityProvider.get(p).orElseThrow();
            var dest = SeveredCapabilityProvider.get(target).orElseThrow();
            int key = ISeveredCapability.TRAIT_BLOCK_HARDNESS;
            var paper = JsonTraitPaperItem.createBlockTraitPaper(key, "", "Stone", "minecraft:stone", 1.5f, 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, paper);
            cap.setTimeFreezeTicks(60);
            var event = new EntityInteractSpecific(p, InteractionHand.MAIN_HAND, target, Vec3.ZERO);
            Port.post(NeoForge.EVENT_BUS, event);
            h.assertTrue(event.isCanceled() && !dest.hasBorrowedTrait(key) && paper.getCount() == 1,
                    "Frozen entity interaction applied a paper");
            cap.setTimeFreezeTicks(0);
            Port.post(NeoForge.EVENT_BUS, new EntityInteractSpecific(p, InteractionHand.MAIN_HAND, target, Vec3.ZERO));
            h.assertTrue(dest.hasBorrowedTrait(key), "Thaw did not enable grafting");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            cap.setTimeFreezeTicks(60);
            h.assertTrue(!EntityBlockMiningHandler.allowMinePulsePacket(p), "Frozen pulse accepted");
            EntityBlockMiningHandler.handleMinePulse(p, target.getId(), false);
            EntityBlockMiningHandler.advanceMining(h.getLevel(), p, target, p.getMainHandItem(), 1f);
            h.assertTrue(dest.getEntityMineProgress() == 0, "Frozen player mined by direct dispatch");
            cap.setTimeFreezeTicks(0);
            h.assertTrue(EntityBlockMiningHandler.allowMinePulsePacket(p), "Rejected pulse consumed the cooldown");
            EntityBlockMiningHandler.handleMinePulse(p, target.getId(), false);
            h.assertTrue(dest.getEntityMineProgress() > 0, "Thaw did not enable mining");
        });
    }

    @GameTest(template = "arena", batch = BATCH, timeoutTicks = 100)
    public static void brushPriorityIsActionScoped(GameTestHelper h) {
        encounter(h, (p, target) -> {
            var cap = SeveredCapabilityProvider.get(p).orElseThrow();
            var kindness = KindnessCapabilityProvider.get(p).orElseThrow();
            kindness.setInfected(true);
            kindness.setKindnessProgress(10);
            var dest = KindnessCapabilityProvider.get(target).orElseThrow();
            var brush = new ItemStack(ModItems.AUTHOR_BRUSH.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            p.getInventory().setItem(8, brush);
            cap.setTimeFreezeTicks(60);
            p.attack(target);
            h.assertTrue(!dest.isInfected() && dest.getKindnessProgress() == 0, "Frozen touch spread kindness");
            cap.setTimeFreezeTicks(0);
            p.attack(target);
            h.assertTrue(dest.isInfected() || dest.getKindnessProgress() > 0, "Stowed brush suppressed normal touch");
            p.getInventory().setItem(8, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.MAIN_HAND, brush);
            h.assertTrue(!Port.post(NeoForge.EVENT_BUS, new AttackEntityEvent(p, target)), "Kindness blocked brush");
            MadubiaoCapabilityProvider.get(p).orElseThrow().setFullyTransformed(true);
            h.assertTrue(!Port.post(NeoForge.EVENT_BUS, new AttackEntityEvent(p, target)), "Horse blocked brush");
            cap.setTimeFreezeTicks(10);
            h.assertTrue(Port.post(NeoForge.EVENT_BUS, new AttackEntityEvent(p, target)), "Brush bypassed freeze");
        });
    }

    private static void denyDesktop(GameTestHelper h, ServerPlayer p, ImpostorEntity target) {
        var cap = SeveredCapabilityProvider.get(p).orElseThrow();
        var data = p.getPersistentData();
        String selected = "abovethememe:desktop_yanked_uuid";
        cap.setDesktopWalkTicks(200);
        ConceptKnifeDispatcher.handleDesktopAction(p, Action.YANK_MOB, -1, 1f);
        h.assertTrue(!data.hasUUID(selected), "Yanked without permission");
        data.putUUID(selected, target.getUUID());
        ConceptKnifeDispatcher.handleDesktopAction(p, Action.DELETE_MOB, target.getId(), 1f);
        ConceptKnifeDispatcher.handleDesktopAction(p, Action.SLASH_WINDOW, -1, 1f);
        ConceptKnifeDispatcher.handleDesktopCounterAttack(p, false);
        h.assertTrue(!data.contains("abovethememe:desktop_action_cd"), "Denied action consumed cooldown");
        ConceptKnifeDispatcher.handleDesktopAction(p, Action.RETURN_SKY_DROP, -1, 1f);
        h.assertTrue(cap.getDesktopWalkTicks() == 0 && target.isAlive() && target.getHealth() == target.getMaxHealth(),
                "Safe exit blocked or damaged a bystander");
    }

    @GameTest(template = "arena", batch = BATCH, timeoutTicks = 100)
    public static void frozenDesktopExit(GameTestHelper h) {
        encounter(h, (p, target) -> {
            SeveredCapabilityProvider.get(p).orElseThrow().setTimeFreezeTicks(60);
            denyDesktop(h, p, target);
        });
    }

    @GameTest(template = "arena", batch = BATCH, timeoutTicks = 100)
    public static void missingEdgeDesktopExit(GameTestHelper h) {
        encounter(h, (p, target) -> {
            KnifeRuleGameTest.take(h, ConceptRules.self(p), "blade:edge");
            h.assertTrue(BladeRules.lacks(p.getMainHandItem(), "edge"), "Edge still present");
            denyDesktop(h, p, target);
        });
    }

    @GameTest(template = "arena", batch = BATCH, timeoutTicks = 100)
    public static void zoneReleaseKeepsShortFreeze(GameTestHelper h) {
        encounter(h, (p, target) -> {
            var cap = SeveredCapabilityProvider.get(target).orElseThrow();
            cap.setTimeFreezeTicks(5);
            WorldConceptHandler.suspendEntityInTimeStop(target);
            p.attack(target);
            cap.extendTimeFreeze(2);
            WorldConceptHandler.releaseTimeStopEntities(h.getLevel(), List.of(target));
            h.assertTrue(target.isAlive() && cap.getTimeFreezeTicks() == 5 && cap.getDelayedBurstDamage() > 0,
                    "Zone release detonated an independent five-tick freeze");
            cap.setZoneFreezeTicks(4);
            cap.setTimeFreezeTicks(2);
            var copy = new SeveredCapabilityImpl();
            copy.deserializeNBT(cap.serializeNBT());
            h.assertTrue(copy.tickTimeFreeze() == 3, "Zone pulse did not survive reload");
            copy.setZoneFreezeTicks(0);
            h.assertTrue(copy.getTimeFreezeTicks() == 1, "Shorter personal freeze did not tick under zone");
        });
    }

    @GameTest(template = "arena", batch = BATCH, timeoutTicks = 100)
    public static void overlappingProjectileFreeze(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var ball = EntityType.SNOWBALL.create(h.getLevel());
            ball.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 4, 4))));
            ball.setDeltaMovement(0.15, 0.2, 0.05);
            h.assertTrue(h.getLevel().addFreshEntity(ball), "Projectile spawn failed");
            var start = ball.position();
            WorldConceptHandler.freezeProjectile(ball, 6);
            WorldConceptHandler.suspendEntityInTimeStop(ball);
            WorldConceptHandler.freezeProjectile(ball, 1);
            WorldConceptHandler.releaseTimeStopEntities(h.getLevel(), List.of(ball));
            h.runAfterDelay(3, () -> h.assertTrue(ball.position().equals(start) && ball.isNoGravity()
                    && ball.getDeltaMovement().equals(Vec3.ZERO), "Shorter freeze released projectile"));
            h.runAfterDelay(9, () -> {
                h.assertTrue(ball.isAlive() && !ball.isNoGravity() && ball.getX() > start.x
                        && ball.getDeltaMovement().x > 0.1 && ball.getDeltaMovement().y > 0
                        && !ball.getPersistentData().contains(WorldConceptHandler.TAG_TS_SUSPENDED),
                        "Projectile did not resume from original snapshot");
                ball.discard();
                h.succeed();
            });
        });
    }
}

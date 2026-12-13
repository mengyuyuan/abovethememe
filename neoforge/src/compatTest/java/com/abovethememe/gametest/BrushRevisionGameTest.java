package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityImpl;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.network.WorldCodexNetworkHelper;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.MadubiaoWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushRevisionGameTest {
    private static List<RealityLogEntry> rows(Entity subject, RealityLogEntry.Category kind) {
        return RealityLogLedger.getEntriesSnapshot().stream()
                .filter(row -> row.category() == kind && !row.redacted() && row.entityUuids().contains(subject.getUUID()))
                .toList();
    }

    @GameTest(template="arena", batch="brush_revision", timeoutTicks=100)
    public static void staleHealDoesNotReleaseAnImpostorCut(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var server = level.getServer();
            var player = actor(h);
            var imp = ModEntities.IMPOSTOR.get().create(level);
            imp.setNoAi(true);
            imp.setMobDisguise("minecraft:villager", "Villager");
            imp.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6))));
            level.addFreshEntity(imp);
            try {
                var old = RealityLogLedger.catalogEntity(level, imp, player);
                var second = RealityLogLedger.catalogEntity(level, imp, player);
                var cap = SeveredCapabilityProvider.get(imp).orElseThrow();
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, second.id(), "frozen=true")
                        && cap.getTimeFreezeTicks() == 120, "Did not freeze");
                player.attack(imp);
                float burst = cap.getDelayedBurstDamage();
                h.assertTrue(imp.isAlive() && burst > 0, "No pending hit");
                imp.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, player.getUUID());
                var heal = old.text().replaceFirst("hp=[^\\s]+", "hp=FULL");
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, old.id(), heal)
                        && imp.isAlive() && imp.getHealth() == imp.getMaxHealth()
                        && cap.getTimeFreezeTicks() == 120 && cap.getDelayedBurstDamage() == burst
                        && old.text().contains("frozen=true")
                        && player.getUUID().equals(imp.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)),
                        "Healing replayed stale fields or stored the stale snapshot");
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, old.id(), "frozen=false")
                        && !imp.isAlive() && cap.getTimeFreezeTicks() == 0 && cap.getDelayedBurstDamage() == 0
                        && imp.getKillCredit() == player, "Explicit thaw failed to release the original cut");
            } finally {
                imp.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_revision", timeoutTicks=100)
    public static void healthButtonsPreserveConceptsAndLiveFields(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 5);
            try {
                var cap = SeveredCapabilityProvider.get(cow).orElseThrow();
                cap.addSeveredTrait(ISeveredCapability.TRAIT_REBIRTH_SUMMON);
                int original = cap.getSeveredJsonMask();
                long window = cap.getBypassDamageCapUntilTick();
                cow.setCustomName(Component.literal("status=DEAD frozen=false"));
                var row = RealityLogLedger.catalogEntity(level, cow, null);
                cow.moveTo(cow.getX() + 1, cow.getY(), cow.getZ());
                var pos = cow.position();
                cap.setTimeFreezeTicks(300);
                var server = level.getServer();
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, row.id(), "hp=1.0")
                        && cow.getHealth() == 1 && cap.getSeveredJsonMask() == original,
                        "Setting one HP changed severed traits");
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, row.id(), "hp=FULL")
                        && cow.getHealth() == cow.getMaxHealth() && cap.getSeveredJsonMask() == original
                        && !ModMechanicSeverHandler.shouldBypassSubclassDamageCap(cow)
                        && cap.getBypassDamageCapUntilTick() == window && cow.position().equals(pos)
                        && row.text().contains("minecraft:cow") && row.text().endsWith("frozen=true"),
                        "Full heal leaked a bypass or lost entity state");
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, row.id(), "frozen=true")
                        && cap.getTimeFreezeTicks() == 300, "The brush shortened an existing freeze");
                cap.setZoneFreezeTicks(3);
                cap.setDelayedBurstDamage(4);
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, row.id(), "frozen=false")
                        && cap.getTimeFreezeTicks() == 3 && cap.getDelayedBurstDamage() == 4
                        && cow.getHealth() == cow.getMaxHealth() && row.text().endsWith("frozen=true"),
                        "Manual thaw released an active zone's hit");
            } finally {
                cow.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_revision", timeoutTicks=100)
    public static void codexOpensWithSavedAnomalyBeforeAnyRefresh(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            var saved = new MadubiaoCapabilityImpl();
            saved.setFullyTransformed(true);
            MadubiaoCapabilityProvider.get(player).orElseThrow().deserializeNBT(saved.serializeNBT());
            var policy = ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED;
            boolean restore = policy.get();
            try {
                policy.set(false);
                h.assertTrue(rows(player, RealityLogEntry.Category.ANOMALY).isEmpty(), "Expected an empty ledger");
                WorldCodexNetworkHelper.openCodex(player, 0, null, null);
                var found = rows(player, RealityLogEntry.Category.ANOMALY);
                h.assertTrue(found.size() == 1 && found.get(0).toClientView().locked()
                        && found.get(0).meta().getInt("progress") == 100, "Saved state missing or policy ignored");
                policy.set(true);
                WorldCodexNetworkHelper.openCodex(player, 1, player, null);
                var again = rows(player, RealityLogEntry.Category.ANOMALY);
                h.assertTrue(again.size() == 1 && again.get(0).id() == found.get(0).id()
                        && !again.get(0).toClientView().locked(), "Reopen duplicated or locked the row");
            } finally {
                policy.set(restore);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_revision", timeoutTicks=100)
    public static void formerHorseKeepsStageButNotItsRiderOrBadge(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var server = level.getServer();
            var rider = actor(h);
            var host = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 5);
            var policy = ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED;
            boolean restore = policy.get();
            var world = MadubiaoWorldData.get(server);
            var before = world.save(new CompoundTag(),com.abovethememe.port.Port.registries());
            double speed = host.getAttributeValue(Attributes.MOVEMENT_SPEED);
            try {
                policy.set(true);
                var cap = MadubiaoCapabilityProvider.get(host).orElseThrow();
                cap.setFullyTransformed(true);
                cap.setHasBadge(false);
                cap.setSaddled(true);
                h.assertTrue(rider.startRiding(host), "Cannot mount the transformed host");
                RealityLogLedger.refreshAnomalies(level, host);
                var row = rows(host, RealityLogEntry.Category.ANOMALY).get(0);
                h.assertTrue(RealityLogRewriter.applyEdit(server, null, row.id(), "progress=45%")
                        && cap.getStage() == 2 && cap.getProgress() == 45 && !cap.isFullyTransformed()
                        && row.meta().getInt("stage") == 2 && !cap.hasBadge() && !cap.isSaddled()
                        && !host.isVehicle() && !rider.isPassenger() && host.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed,
                        "Partial reversal lost the stage or retained the saddle or rider");
                var restored = new MadubiaoCapabilityImpl();
                restored.deserializeNBT(host.getPersistentData().getCompound(MadubiaoCapabilityProvider.TAG_MIRROR));
                h.assertTrue(!restored.hasBadge() && restored.getStage() == 2, "Saved stage did not survive reload");
                h.assertTrue(RealityLogRewriter.applyRedact(server, null, row.id())
                        && !cap.hasBadge() && cap.getStage() == 0 && cap.getProgress() == 0
                        && host.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed
                        && before.equals(world.save(new CompoundTag(),com.abovethememe.port.Port.registries())), "Cure touched the migrated badge");
                var drops = level.getEntitiesOfClass(ItemEntity.class, host.getBoundingBox().inflate(1),
                        item -> item.getItem().is(Items.SADDLE));
                h.assertTrue(drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "Incorrect saddle refund");
                drops.get(0).discard();
            } finally {
                policy.set(restore);
                rider.stopRiding();
                host.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_revision", timeoutTicks=100)
    public static void groundRowUsesDropWhileRecorderIsOffline(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var server = level.getServer();
            var recorder = actor(h);
            var author = actor(h);
            author.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            author.getInventory().setItem(3, new ItemStack(Items.APPLE, 2));
            var drop = new ItemEntity(level, author.getX(), author.getY(), author.getZ(), new ItemStack(Items.APPLE, 2));
            level.addFreshEntity(drop);
            try {
                h.assertTrue(server.getPlayerList().getPlayer(recorder.getUUID()) == null
                        && RealityLogRewriter.hasPermission(server, author), "Expected an absent recorder and an authorized author");
                RealityLogLedger.catalogGroundItem(recorder, drop);
                var ground = rows(recorder, RealityLogEntry.Category.ITEM).get(0);
                drop.setItem(new ItemStack(Items.APPLE, 1));
                h.assertTrue(!RealityLogRewriter.applyRedact(server, author, ground.id()) && drop.isAlive(),
                        "Edited a changed stack");
                drop.setItem(new ItemStack(Items.APPLE, 2));
                h.assertTrue(!RealityLogRewriter.applyEdit(server, author, ground.id(), "abovethememe:concept_knife x1")
                        && RealityLogRewriter.applyEdit(server, author, ground.id(), "minecraft:diamond x3")
                        && drop.getItem().is(Items.DIAMOND) && drop.getItem().getCount() == 3,
                        "Ground edit depended on the recorder or created a peer artifact");
                h.assertTrue(RealityLogRewriter.applyRedact(server, author, ground.id()) && !drop.isAlive(),
                        "Ground redaction depended on the recorder");
                RealityLogLedger.recordItemEvent(recorder, new ItemStack(Items.APPLE, 2));
                var pickup = rows(recorder, RealityLogEntry.Category.ITEM).get(0);
                h.assertTrue(!RealityLogRewriter.applyRedact(server, author, pickup.id())
                        && author.getInventory().countItem(Items.APPLE) == 2, "Offline pickup consumed another inventory");
            } finally {
                drop.discard();
            }
            h.succeed();
        });
    }
}

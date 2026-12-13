package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.anomaly.Loan;
import com.abovethememe.core.authorbrush.CalligraphyDeathLedger;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.ImpostorWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.BiConsumer;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpostorRecoveryGameTest {
    private static void encounter(GameTestHelper h, BiConsumer<ServerPlayer, ImpostorEntity> probe) {
        CarrierArena.whenTracking(h, () -> {
            var imp = ModEntities.IMPOSTOR.get().create(h.getLevel());
            imp.setNoAi(true);
            imp.setMobDisguise("minecraft:villager", "Villager");
            imp.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6))));
            h.assertTrue(h.getLevel().addFreshEntity(imp), "Could not spawn double");
            try {
                probe.accept(actor(h), imp);
            } finally {
                imp.discard();
            }
            h.succeed();
        });
    }

    private static void swing(ServerPlayer player, ImpostorEntity imp) {
        imp.hurtTime = 0;
        imp.invulnerableTime = 0;
        player.attack(imp);
    }

    @GameTest(template="arena", batch="impostor_recovery", timeoutTicks=100)
    public static void ordinaryPlayerSwingsReachAllFourStages(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            var data = ImpostorWorldData.get(h.getLevel().getServer());
            h.assertFalse(data.isSilentAnchorActive(), "Unexpected existing anchor");
            data.activateSilentAnchor(h.getLevel().dimension().location().toString(), player.blockPosition(), player.getUUID());
            data.setSilentProgressTicks(90);
            try {
                swing(player, imp);
                h.assertTrue(data.getSilentProgressTicks() == 20, "First swing must violate silence exactly once");
            } finally {
                data.clearSilentAnchor();
            }
            float first = imp.getHealth();
            h.assertTrue(first < 20 && imp.hurtTime > 0, "Missing first probe");
            player.attack(imp);
            h.assertTrue(imp.getHealth() == first, "Another swing bypassed the hurt interval");
            swing(player, imp);
            h.assertTrue(imp.getHealth() < first && imp.getMutationMask() == 0, "Missing second probe");
            float afterSecond = imp.getHealth();
            swing(player, imp);
            h.assertTrue(imp.getGazeFreezeTicks() > 0 && imp.hasMutation(ImpostorEntity.MUT_JAW_UNHINGE),
                    "Third swing did not interrupt the disguise");
            swing(player, imp);
            h.assertTrue(imp.hasMutation(ImpostorEntity.MUT_RIBCAGE_SPLIT) && imp.getHealth() == afterSecond
                    && imp.isAlive() && !imp.isExposed(), "Fourth probe killed or exposed the double");
        });
    }

    @GameTest(template="arena", batch="impostor_recovery", timeoutTicks=100)
    public static void ordinaryProbeCannotAdvanceWhileTimeIsFrozen(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            var targetCap = SeveredCapabilityProvider.get(imp).orElseThrow();
            var actorCap = SeveredCapabilityProvider.get(player).orElseThrow();
            targetCap.setTimeFreezeTicks(20);
            swing(player, imp);
            targetCap.setTimeFreezeTicks(0);
            actorCap.setTimeFreezeTicks(20);
            swing(player, imp);
            actorCap.setTimeFreezeTicks(0);
            h.assertTrue(imp.getHealth() == 20 && targetCap.getDelayedBurstDamage() == 0, "Frozen probe dealt damage");
            swing(player, imp);
            swing(player, imp);
            h.assertTrue(imp.getHealth() < 20 && imp.getMutationMask() == 0, "A frozen probe advanced the sequence");
        });
    }

    @GameTest(template="arena", batch="impostor_recovery", timeoutTicks=100)
    public static void strippedBladeOnlyProbesAndCannotHealAWeakDouble(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            take(h, ConceptRules.self(player), "blade:identity");
            swing(player, imp);
            h.assertTrue(imp.isAlive() && imp.getHealth() < 20 && imp.hurtTime > 0, "Stripped blade did not probe normally");
            imp.setHealth(1);
            swing(player, imp);
            h.assertTrue(imp.getHealth() == 1, "A weak double was killed or healed by a physical probe");
        });
    }

    private static void paste(GameTestHelper h, ServerPlayer player, LivingEntity target, ItemStack bar) {
        float before = target.getMaxHealth();
        player.setItemInHand(InteractionHand.MAIN_HAND, bar);
        bar.getItem().interactLivingEntity(bar, player, target, InteractionHand.MAIN_HAND);
        h.assertTrue(bar.isEmpty() && target.getMaxHealth() >= before && target.getHealth() >= before,
                "A positive health graft reduced the restored body's health");
    }

    private static void reconstructAndPaste(GameTestHelper h, ServerPlayer player, ImpostorEntity imp) {
        var sl = h.getLevel();
        float original = imp.getMaxHealth();
        player.attack(imp);
        h.assertFalse(imp.isAlive(), "Execution failed");
        var barDrop = sl.getEntitiesOfClass(ItemEntity.class, imp.getBoundingBox().inflate(1.5),
                drop -> drop.getItem().getItem() instanceof SeveredHealthBarItem).get(0);
        ItemStack bar = barDrop.getItem().copy();
        barDrop.discard();
        var record = CalligraphyDeathLedger.consumeEligibleDeaths(sl, imp.position(), 0.3, System.currentTimeMillis(),
                CalligraphyDeathLedger.MAX_RECORDS).stream().filter(r -> r.recordId().equals(imp.getUUID())).findFirst().orElseThrow();
        var revived = CalligraphyDeathLedger.reconstructEntity(sl, record);
        h.assertTrue(revived instanceof ImpostorEntity, "Could not restore a slain double");
        try {
            var cap = SeveredCapabilityProvider.get(revived).orElseThrow();
            h.assertTrue(cap.getMaxHealthCutFactor() == 1 && revived.getMaxHealth() == original
                    && revived.getHealth() == original, "Restored body carried a phantom wound");
            paste(h, player, revived, bar);
        } finally {
            revived.discard();
        }
    }

    @GameTest(template="arena", batch="impostor_recovery", timeoutTicks=100)
    public static void fullHealthDoubleCanRecoverItsOwnBarAfterResurrection(GameTestHelper h) {
        encounter(h, (player, imp) -> reconstructAndPaste(h, player, imp));
    }

    @GameTest(template="arena", batch="impostor_recovery", timeoutTicks=100)
    public static void injuredDoubleCanRecoverItsOwnBarAfterResurrection(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            imp.setHealth(3);
            reconstructAndPaste(h, player, imp);
        });
    }

    @GameTest(template="arena", batch="impostor_recovery", timeoutTicks=100)
    public static void legacyBodyWithoutTransientModifierAcceptsSuccessiveGrafts(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            // Legacy saves retained the cut factor but not the transient HP modifier.
            var cap = SeveredCapabilityProvider.get(imp).orElseThrow();
            cap.setMaxHealthCutFactor(0.005);
            var saved = imp.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var loaded = ModEntities.IMPOSTOR.get().create(h.getLevel());
            try {
                loaded.load(saved);
                var loadedCap = SeveredCapabilityProvider.get(loaded).orElseThrow();
                h.assertTrue(loadedCap.getMaxHealthCutFactor() < 1 && loaded.getMaxHealth() == 20, "Legacy setup failed");
                for (int i = 0; i < 2; i++) {
                    paste(h, player, loaded, SeveredHealthBarItem.create("Test", 5, 20, 0xFF0000));
                }
                h.assertTrue(loadedCap.getMaxHealthCutFactor() == 1 && loaded.getMaxHealth() == 30, "Lost graft value");
            } finally {
                loaded.discard();
            }
        });
    }

    @GameTest(template="arena", batch="impostor_forced_root", timeoutTicks=100)
    public static void absoluteDeathKeepsTheRootAndTheOriginalDeathPosition(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h);
            var sl = h.getLevel();
            BlockPos crop = h.absolutePos(new BlockPos(8, 2, 5));
            sl.setBlockAndUpdate(crop.below(), Blocks.FARMLAND.defaultBlockState());
            sl.setBlockAndUpdate(crop, Blocks.POTATOES.defaultBlockState());
            var box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            ContainmentBoxItem.sealBitterPotato(box, 2);
            player.setItemInHand(InteractionHand.OFF_HAND, box);
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 6);
            try {
                var paper = take(h, ConceptRules.item(player, MODE_OFFHAND_ITEM, box), "anomaly:" + Loan.Power.ROOT.seal);
                h.assertTrue(ConceptRules.apply(ConceptRules.entity(player, cow), paper) && Loan.rooted(sl, cow),
                        "Failed to grant a root");
                var origin = cow.position();
                player.setShiftKeyDown(true);
                player.attack(cow);
                h.assertTrue(!cow.isAlive() && Loan.rooted(sl, cow) && cow.position().equals(origin)
                        && !cow.getPersistentData().contains("abovethememe:root_bud"), "Forced death spent a root or moved the body");
                sl.getEntitiesOfClass(ItemEntity.class, cow.getBoundingBox().inflate(1.5)).forEach(ItemEntity::discard);
            } finally {
                Loan.recall(sl, box);
                cow.discard();
            }
            h.succeed();
        });
    }
}

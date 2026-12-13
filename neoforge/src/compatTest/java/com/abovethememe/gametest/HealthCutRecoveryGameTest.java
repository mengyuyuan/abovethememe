package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.CalligraphyDeathLedger;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.BiConsumer;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HealthCutRecoveryGameTest {
    private static final String CUT = "abovethememe:frozen_impostor_cut";

    private static <T extends Mob> void encounter(GameTestHelper h, EntityType<T> type, BiConsumer<ServerPlayer, T> test) {
        CarrierArena.whenTracking(h, () -> {
            var target = type.create(h.getLevel());
            target.setNoAi(true);
            if (target instanceof ImpostorEntity imp) imp.setMobDisguise("minecraft:villager", "Villager");
            target.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6))));
            h.assertTrue(h.getLevel().addFreshEntity(target), "Could not spawn target");
            try {
                test.accept(actor(h), target);
            } finally {
                bars(h, target).forEach(ItemEntity::discard);
                var current = h.getLevel().getEntity(target.getUUID());
                if (current != null) current.discard();
            }
            h.succeed();
        });
    }

    // Loading NBT alone bypasses Forge's join event. Replace the original under the same UUID.
    private static LivingEntity reload(GameTestHelper h, LivingEntity old) {
        var tag = old.saveWithoutId(new CompoundTag());
        var next = (LivingEntity) old.getType().create(h.getLevel());
        next.load(tag);
        old.discard();
        h.assertTrue(h.getLevel().addFreshEntity(next) && h.getLevel().getEntity(old.getUUID()) == next,
                "Replacement body did not rejoin the server");
        return next;
    }

    private static List<ItemEntity> bars(GameTestHelper h, LivingEntity target) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, target.getBoundingBox().inflate(2),
                item -> item.getItem().getItem() instanceof SeveredHealthBarItem);
    }

    private static ItemStack takeBar(GameTestHelper h, LivingEntity target, float hp) {
        var drops = bars(h, target);
        h.assertTrue(drops.size() == 1 && SeveredHealthBarItem.getSeveredHp(drops.get(0).getItem()) == hp,
                "Expected exactly one bar worth " + hp);
        var bar = drops.get(0).getItem().copy();
        drops.get(0).discard();
        return bar;
    }

    private static void panel(ServerPlayer p, LivingEntity target, float fraction) {
        ConceptKnifeDispatcher.handleTraitSeverRequest(p, new SeverTraitRequestPacket(
                OpenTraitSeverScreenPacket.MODE_ENTITY, target.getId(), BlockPos.ZERO,
                SeverTraitRequestPacket.ACTION_HEALTH_BAR, 0, "", fraction));
    }

    private static void paste(GameTestHelper h, ServerPlayer p, LivingEntity target, ItemStack bar, float hp, float max) {
        p.setItemInHand(InteractionHand.MAIN_HAND, bar);
        bar.getItem().interactLivingEntity(bar, p, target, InteractionHand.MAIN_HAND);
        h.assertTrue(bar.isEmpty() && target.getHealth() == hp && target.getMaxHealth() == max
                        && SeveredCapabilityProvider.get(target).orElseThrow().getMaxHealthCutFactor() == 1,
                "Pasting the original bar lost or minted health");
    }

    private static void halfCut(GameTestHelper h, ServerPlayer p, LivingEntity target) {
        float max = target.getMaxHealth();
        panel(p, target, .5f);
        h.assertTrue(target.isAlive() && target.getHealth() == max / 2 && target.getMaxHealth() == max / 2,
                "Half-cut setup failed");
        var next = reload(h, reload(h, target));
        h.assertTrue(next.getHealth() == max / 2 && next.getMaxHealth() == max / 2
                        && SeveredCapabilityProvider.get(next).orElseThrow().getMaxHealthCutFactor() == .5,
                "The wound vanished or stacked during reload");
        paste(h, p, next, takeBar(h, next, max / 2), max, max);
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void cowKeepsOneWoundAcrossJoins(GameTestHelper h) {
        encounter(h, EntityType.COW, (p, cow) -> halfCut(h, p, cow));
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void impostorKeepsOneWoundAcrossJoins(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> halfCut(h, p, imp));
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void injuredPanelCutMatchesPreviewAndPastesBack(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> {
            imp.setHealth(2);
            float expected = SeveredHealthBarItem.previewCut(imp.getHealth(), .05f);
            panel(p, imp, .05f);
            h.assertTrue(expected == 1 && imp.isAlive() && imp.getHealth() == 1 && imp.getMaxHealth() == 19,
                    "A small cut executed the injured target or took excess HP");
            paste(h, p, imp, takeBar(h, imp, expected), 2, 20);
        });
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void pastedBarUsesUnclampedMaximumOnTinyMob(GameTestHelper h) {
        encounter(h, EntityType.COW, (p, cow) -> {
            cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2);
            cow.setHealth(2);
            panel(p, cow, .75f);
            var next = reload(h, cow);
            h.assertTrue(next.getHealth() == .5f && next.getMaxHealth() == 1
                            && SeveredCapabilityProvider.get(next).orElseThrow().getMaxHealthCutFactor() == .25,
                    "Expected a live half point with the vanilla maximum clamped to one");
            paste(h, p, next, takeBar(h, next, 1.5f), 2, 2);
        });
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void injuredImpostorStillDiesOnDirectHit(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> {
            imp.setHealth(2);
            p.attack(imp);
            h.assertFalse(imp.isAlive(), "A direct attack downgraded to a probe");
            takeBar(h, imp, 2);
        });
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void fractionalLastPointCannotBeRoundedUp(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> {
            imp.setHealth(.5f);
            panel(p, imp, .05f);
            h.assertTrue(SeveredHealthBarItem.previewCut(.5f, .05f) == .5f && !imp.isAlive(),
                    "Final half point disagrees with preview");
            takeBar(h, imp, .5f);
        });
    }

    private static void swing(ServerPlayer p, ImpostorEntity imp) {
        imp.hurtTime = 0;
        imp.invulnerableTime = 0;
        p.attack(imp);
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void reloadPreservesWoundsAndBothProbeSequences(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            swing(p, imp);
            swing(p, imp);
            imp.recordInteractProbe();
            float hp = imp.getHealth();
            var next = (ImpostorEntity) reload(h, imp);
            h.assertTrue(hp < 20 && next.getHealth() == hp && next.getMutationMask() == 0
                            && next.recordInteractProbe() == 2, "Reload healed a disguise or reset its interaction stage");
            var probes = next.saveWithoutId(new CompoundTag()).getCompound("DisguiseProbes");
            h.assertTrue(probes.getInt("AttackTicks") == 400 && probes.getInt("HealDelay") == 100,
                    "Lost the remaining attack or healing window");
            swing(p, next);
            h.assertTrue(next.hasMutation(ImpostorEntity.MUT_JAW_UNHINGE), "Third attack did not trigger a jaw slip");
            swing(p, next);
            h.assertTrue(next.isAlive() && next.hasMutation(ImpostorEntity.MUT_RIBCAGE_SPLIT)
                    && next.getHealth() == hp, "Fourth probe restarted the sequence");
        });
    }

    private static void checkGravity(GameTestHelper h, LivingEntity target, boolean permanent) {
        target.setNoGravity(permanent);
        var cap = SeveredCapabilityProvider.get(target).orElseThrow();
        cap.setTimeFreezeTicks(60);
        cap.setZoneFreezeTicks(4);
        h.assertTrue(target.isNoGravity(), "Frozen target should ignore gravity");
        h.assertTrue(target.saveWithoutId(new CompoundTag()).getBoolean("NoGravity") == permanent,
                "Temporary freeze changed the native gravity flag on disk");
        var next = reload(h, target);
        var restored = SeveredCapabilityProvider.get(next).orElseThrow();
        h.assertTrue(restored.getTimeFreezeTicks() == 60 && next.isNoGravity(), "Frozen state lost on reload");
        restored.setTimeFreezeTicks(0);
        restored.setZoneFreezeTicks(0);
        h.assertTrue(next.isNoGravity() == permanent, "Thaw changed native gravity after reload");
        restored.setNoGravityOverrideTicks(20);
        h.assertTrue(next.isNoGravity() && next.saveWithoutId(new CompoundTag()).getBoolean("NoGravity") == permanent,
                "Temporary zero gravity leaked into the native flag");
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void freezeAndReloadCannotLeaveOrdinaryMobFloating(GameTestHelper h) {
        encounter(h, EntityType.COW, (p, cow) -> checkGravity(h, cow, false));
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void freezeAndReloadPreservesNativeNoGravity(GameTestHelper h) {
        encounter(h, EntityType.COW, (p, cow) -> checkGravity(h, cow, true));
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void livingReloadKeepsFrozenFirstStrikeOnce(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> {
            imp.setHealth(3);
            SeveredCapabilityProvider.get(imp).orElseThrow().setTimeFreezeTicks(60);
            p.attack(imp);
            var next = (ImpostorEntity) reload(h, imp);
            var cap = SeveredCapabilityProvider.get(next).orElseThrow();
            next.markExposed(h.getLevel(), "witness");
            actor(h).attack(next);
            h.assertTrue(next.isAlive() && cap.getTimeFreezeTicks() == 60 && cap.getDelayedBurstDamage() == 3
                    && p.getUUID().equals(next.getPersistentData().getUUID(CUT)), "Lost the first hit after reload");
            cap.setTimeFreezeTicks(0);
            WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), next, cap);
            WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), next, cap);
            h.assertTrue(!next.isAlive() && cap.getDelayedBurstDamage() == 0, "Thaw failed");
            takeBar(h, next, 3);
        });
    }

    @GameTest(template="arena", batch="health_cut_recovery", timeoutTicks=100)
    public static void newBodyCannotPayOldExecution(GameTestHelper h) {
        encounter(h, ModEntities.IMPOSTOR.get(), (p, imp) -> {
            var sl = h.getLevel();
            panel(p, imp, .5f);
            takeBar(h, imp, 10);
            imp.recordAttackProbe();
            var entry = RealityLogLedger.catalogEntity(sl, imp, p);
            h.assertTrue(RealityLogRewriter.applyEdit(sl.getServer(), null, entry.id(), "frozen=true"), "Freeze failed");
            var old = SeveredCapabilityProvider.get(imp).orElseThrow();
            old.setZoneFreezeTicks(4);
            p.attack(imp);
            h.assertTrue(imp.isAlive() && old.getDelayedBurstDamage() == 10 && imp.getPersistentData().hasUUID(CUT),
                    "No pending execution");
            h.assertTrue(RealityLogRewriter.applyEdit(sl.getServer(), null, entry.id(), "status=DEAD")
                    && !imp.isAlive(), "Independent death failed");
            var rec = CalligraphyDeathLedger.consumeEligibleDeaths(sl, imp.position(), .4, System.currentTimeMillis(),
                    CalligraphyDeathLedger.MAX_RECORDS).stream().filter(r -> r.recordId().equals(imp.getUUID()))
                    .findFirst().orElseThrow();
            var revived = CalligraphyDeathLedger.reconstructEntity(sl, rec);
            h.assertTrue(revived instanceof ImpostorEntity && !revived.getUUID().equals(imp.getUUID()), "No new body");
            try {
                var cap = SeveredCapabilityProvider.get(revived).orElseThrow();
                var data = revived.getPersistentData();
                h.assertTrue(cap.getTimeFreezeTicks() == 0 && cap.getDelayedBurstDamage() == 0
                                && cap.getMaxHealthCutFactor() == 1 && cap.getBypassDamageCapUntilTick() == 0
                                && !data.contains(CUT) && !data.contains(CUT + "_hp") && !data.contains(CUT + "_max")
                                && ((ImpostorEntity) revived).recordAttackProbe() == 1, "New body inherited old damage");
                var row = RealityLogLedger.catalogEntity(sl, revived, p);
                RealityLogRewriter.applyEdit(sl.getServer(), null, row.id(), "frozen=false");
                WorldConceptHandler.detonateTimeStopBurst(sl, revived, cap);
                h.assertTrue(revived.isAlive() && !revived.isNoGravity()
                        && revived.getHealth() == 20 && revived.getMaxHealth() == 20
                        && bars(h, revived).isEmpty(), "Old hit paid twice after resurrection");
            } finally {
                revived.discard();
            }
        });
    }
}

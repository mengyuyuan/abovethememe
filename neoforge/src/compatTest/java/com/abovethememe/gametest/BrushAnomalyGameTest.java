package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.IAlienationCapability;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushAnomalyGameTest {
    private static RealityLogEntry latest(Entity subject, RealityLogEntry.Category category, String token) {
        return RealityLogLedger.getEntriesSnapshot().stream()
                .filter(row -> row.category() == category && row.entityUuids().contains(subject.getUUID())
                        && row.text().contains(token) && !row.redacted())
                .reduce((a,b) -> b).orElseThrow();
    }

    private static void policy(boolean enabled, Runnable assertions) {
        var value = ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED;
        boolean saved = value.get();
        try {
            value.set(enabled);
            assertions.run();
        } finally {
            value.set(saved);
        }
    }

    @GameTest(template="arena", batch="brush_anomaly", timeoutTicks=100)
    public static void fourFinalStatesCanBeRevisedFromACatalog(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var server = level.getServer();
            var host = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 5);
            var k = KindnessCapabilityProvider.get(host).orElseThrow();
            var m = MadubiaoCapabilityProvider.get(host).orElseThrow();
            var b = BitterMelancholyCapabilityProvider.get(host).orElseThrow();
            var i = MimicryCapabilityProvider.get(host).orElseThrow();
            k.setInfected(true);
            m.setHasBadge(true);
            b.setAfflicted(true);
            i.setAfflicted(true);
            List<IAlienationCapability> all = List.of(k,m,b,i);
            all.forEach(cap -> cap.setFullyTransformed(true));
            try {
                policy(true, () -> {
                    RealityLogLedger.catalogEntity(level, host, null);
                    String[] names = {"Kindness","Madubiao","BitterPotato","MEME-007"};
                    for (int n=0; n<all.size(); n++) {
                        var row = latest(host, RealityLogEntry.Category.ANOMALY, names[n]);
                        var cap = all.get(n);
                        h.assertTrue(!row.toClientView().locked() && !row.formattedLine().contains("[LOCKED]"),
                                "Brush action still hidden for " + names[n]);
                        h.assertTrue(RealityLogRewriter.applyEdit(server, null, row.id(), "progress=45%")
                                && cap.getAlienationProgress()==45 && !cap.isFullyTransformed()
                                && row.meta().getInt("progress")==45, "Could not revise " + names[n]);
                        h.assertTrue(RealityLogRewriter.applyRedact(server, null, row.id())
                                && cap.getAlienationProgress()==0 && !cap.isFullyTransformed(),
                                "Could not erase " + names[n]);
                    }
                });
            } finally { host.discard(); }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_anomaly", timeoutTicks=100)
    public static void graftedBitterHitAndServerPolicyAgree(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var server = level.getServer();
            var host = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 5);
            var attacker = KnifeRuleGameTest.actor(h);
            attacker.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            SeveredCapabilityProvider.get(attacker).orElseThrow()
                    .addBorrowedBioPassive(NativeMobMechanicEngine.BIO_BITTER_MELANCHOLY);
            try {
                policy(false, () -> {
                    h.assertTrue(BitterPotatoManager.afflictEntity(level, host, 99.6f), "Infection failed");
                    var row = latest(host, RealityLogEntry.Category.ANOMALY, "BitterPotato");
                    h.assertTrue(!row.locked() && row.meta().getInt("progress")==99, "Premature lock");
                    NativeMobMechanicEngine.onLivingHurtNativeOnHit(
                            new LivingIncomingDamageEvent(host, new net.neoforged.neoforge.common.damagesource.DamageContainer(level.damageSources().playerAttack(attacker), 1.0f)));
                    h.assertTrue(row.toClientView().locked() && row.meta().getInt("progress")==100, "Stale log");
                    row.setLocked(false);
                    h.assertTrue(!RealityLogRewriter.applyEdit(server, null, row.id(), "1%")
                            && !RealityLogRewriter.applyRedact(server, null, row.id()), "Stale row overrode server policy");
                    policy(true, () -> h.assertTrue(RealityLogRewriter.applyRedact(server, null, row.id())
                            && !BitterMelancholyCapabilityProvider.get(host).orElseThrow().isAfflicted(), "Final cure failed"));
                });
            } finally { host.discard(); }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_anomaly", timeoutTicks=100)
    public static void dayunLegacyAndCurrentRowsRestoreThreeDimensions(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level=h.getLevel();
            var host=h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 5);
            var cap=Flat2dCapabilityProvider.get(host).orElseThrow();
            try {
                policy(false, () -> {
                    DayunManager.flattenEntityTo2d(level,host,null,false);
                    var row=latest(host, RealityLogEntry.Category.ANOMALY, "[DAYUN_2D_FLATTEN]");
                    h.assertTrue(cap.is2d() && !row.toClientView().locked(), "Paper state locked");
                    h.assertTrue(!RealityLogRewriter.applyEdit(level.getServer(),null,row.id(),"70%"),"Fake percentage success");
                    h.assertTrue(RealityLogRewriter.applyRedact(level.getServer(),null,row.id()) && !cap.is2d(), "Flat cure failed");
                    cap.set2d(true);
                    var old=RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                            "[DAYUN_2D_FLATTEN] Cow",true,level.dimension().location().toString(),
                            host.blockPosition(),List.of(host.getUUID()),null);
                    h.assertTrue(!old.locked() && RealityLogRewriter.applyEdit(level.getServer(),null,old.id(),"3d")
                            && !cap.is2d(), "Legacy row was not reversible");
                });
            } finally { host.discard(); }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_anomaly", timeoutTicks=100)
    public static void itemLogProtectsPeerArtifactsAndRequiresFullDebit(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var server=h.getLevel().getServer();
            var actor=KnifeRuleGameTest.actor(h);
            actor.setGameMode(GameType.CREATIVE);
            var inv=actor.getInventory();
            inv.clearContent();
            var attached=new ItemStack(Items.APPLE);
            ConceptBladeAttachment.attach(attached);
            int slot=0;
            for (var artifact : List.of(new ItemStack(ModItems.CONCEPT_KNIFE.get()),
                    new ItemStack(ModItems.AUTHOR_BRUSH.get()), attached)) {
                inv.setItem(slot++,artifact);
                RealityLogLedger.recordItemEvent(actor,artifact);
                var row=latest(actor, RealityLogEntry.Category.ITEM, "obtained");
                h.assertTrue(row.toClientView().locked()
                        && !RealityLogRewriter.applyEdit(server,actor,row.id(),"minecraft:diamond x1")
                        && !RealityLogRewriter.applyRedact(server,actor,row.id()) && artifact.getCount()==1,
                        "Peer artifact was overwritten");
            }
            inv.setItem(5,new ItemStack(Items.APPLE,2));
            RealityLogLedger.recordItemEvent(actor,new ItemStack(Items.APPLE,3));
            var row=latest(actor, RealityLogEntry.Category.ITEM, "obtained");
            h.assertTrue(!RealityLogRewriter.applyEdit(server,actor,row.id(),"minecraft:diamond x2")
                    && !RealityLogRewriter.applyRedact(server,actor,row.id())
                    && inv.countItem(Items.APPLE)==3 && inv.countItem(Items.DIAMOND)==0, "Partial debit or free output");
            inv.setItem(6,new ItemStack(Items.APPLE));
            h.assertTrue(RealityLogRewriter.applyEdit(server,actor,row.id(),"minecraft:diamond x2")
                    && inv.countItem(Items.DIAMOND)==2 && inv.countItem(Items.APPLE)==1
                    && ConceptBladeAttachment.isAttached(inv.getItem(2)), "Ordinary stack failed or attached blade consumed");
            inv.clearContent();
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_anomaly", timeoutTicks=100)
    public static void groundCatalogDoesNotDebitAnUnrelatedInventory(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level=h.getLevel();
            var actor=KnifeRuleGameTest.actor(h);
            actor.setGameMode(GameType.CREATIVE);
            var item=new ItemEntity(level,actor.getX(),actor.getY(),actor.getZ(),new ItemStack(Items.APPLE,2));
            level.addFreshEntity(item);
            try {
                actor.getInventory().setItem(3,new ItemStack(Items.APPLE,2));
                RealityLogLedger.catalogGroundItem(actor,item);
                var row=latest(actor,RealityLogEntry.Category.ITEM,"Ground");
                h.assertTrue(RealityLogRewriter.applyEdit(level.getServer(),actor,row.id(),"minecraft:diamond x3")
                        && item.getItem().is(Items.DIAMOND) && item.getItem().getCount()==3
                        && actor.getInventory().countItem(Items.APPLE)==2, "Ground rewrite took an inventory stack");
                item.discard();
                h.assertTrue(!RealityLogRewriter.applyEdit(level.getServer(),actor,row.id(),"minecraft:apple x1"),
                        "Ground rewrite duplicated a missing drop");
            } finally { item.discard(); }
            h.succeed();
        });
    }
}

package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.ImpostorWateringCanItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.BiConsumer;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpostorBladeGameTest {
    private static void encounter(GameTestHelper h, BiConsumer<ServerPlayer, ImpostorEntity> test) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h);
            var imp = ModEntities.IMPOSTOR.get().create(h.getLevel());
            imp.setNoAi(true);
            imp.setMimicIdentity(UUID.randomUUID(), "Moss", new ItemStack(Items.DIAMOND_SWORD));
            imp.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 6))));
            h.assertTrue(h.getLevel().addFreshEntity(imp), "Could not spawn double");
            try {
                h.assertTrue(!imp.isExposed() && imp.isAlive(), "Double was already exposed or dead");
                test.accept(player, imp);
            } finally {
                imp.discard();
            }
            h.succeed();
        });
    }

    private static void checkExecution(GameTestHelper h, ServerPlayer player, ImpostorEntity imp, float hp) {
        h.assertTrue(!imp.isAlive() && imp.getHealth() <= 0 && imp.getKillCredit() == player,
                "Knife must kill the double in one cut and credit the attacker");
        var nearby = imp.getBoundingBox().inflate(1.5);
        h.assertTrue(h.getLevel().getEntitiesOfClass(ImpostorEntity.class, nearby, e -> e != imp).isEmpty(),
                "Execution created a second impostor");
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, nearby);
        try {
            h.assertTrue(drops.size() == 1, "Expected one bar without trait paper or cosmetic gear");
            var bar = drops.get(0).getItem();
            h.assertTrue(imp.hasMutation(ImpostorEntity.MUT_MULTI_EYES)
                    && SeveredHealthBarItem.getSourceName(bar).equals(imp.getType().getDescription().getString()),
                    "The dead double kept its disguise or credited the bar to the copied identity");
            h.assertTrue(bar.getItem() instanceof SeveredHealthBarItem && bar.getCount() == 1
                    && SeveredHealthBarItem.getSeveredHp(bar) == hp, "Cut did not preserve the original health bar");
        } finally {
            drops.forEach(ItemEntity::discard);
        }
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void ordinaryLeftClickExecutesDisguisedDouble(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            var can = new ItemStack(ModItems.IMPOSTOR_WATERING_CAN.get());
            player.setItemInHand(InteractionHand.OFF_HAND, can);
            float hp = imp.getHealth();
            player.attack(imp);
            checkExecution(h, player, imp, hp);
            h.assertTrue(ImpostorWateringCanItem.getMeltedCount(can) == 0, "Knife credited the watering can");
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void exposedDoubleCannotResetHealthOnHit(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            imp.markExposed(h.getLevel(), "witness");
            h.assertTrue(imp.isExposed(), "Failed to expose double");
            float hp = imp.getHealth();
            player.setShiftKeyDown(true);
            player.attack(imp);
            checkExecution(h, player, imp, hp);
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void plainSwordFailsButAttachedBladeCutsThroughAnimalDisguise(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            imp.setMobDisguise("minecraft:cow", "Cow");
            var sword = new ItemStack(Items.IRON_SWORD);
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            player.attack(imp);
            h.assertTrue(imp.isAlive() && !imp.isExposed(), "Ordinary sword executed or exposed the mimic");
            ConceptBladeAttachment.attach(sword);
            float hp = imp.getMaxHealth();
            imp.setHealth(hp);
            player.attack(imp);
            checkExecution(h, player, imp, hp);
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void rangedSlashUsesTheSameExecution(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            player.setYRot(0);
            player.setXRot(0);
            float hp = imp.getHealth();
            ConceptKnifeDispatcher.handleAirLeftClick(player);
            checkExecution(h, player, imp, hp);
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void meltingDoubleCannotPayOutTwice(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            var can = new ItemStack(ModItems.IMPOSTOR_WATERING_CAN.get());
            player.setItemInHand(InteractionHand.OFF_HAND, can);
            imp.startMeltingIntoMud(player, can);
            player.attack(imp);
            h.assertTrue(imp.isMelting() && imp.isAlive() && ImpostorWateringCanItem.getMeltedCount(can) == 1,
                    "Knife interrupted or duplicated a melt");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, imp.getBoundingBox().inflate(1.5)).isEmpty(),
                    "Melting double also produced a drop");
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void firstCutExposesShellWithoutKillingItsRealHost(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h);
            var sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, 4, 2, 6);
            try {
                var shell = MimicryCapabilityProvider.get(sheep).orElseThrow();
                shell.setShell(true);
                float hp = sheep.getHealth();
                player.attack(sheep);
                h.assertTrue(sheep.isAlive() && sheep.getHealth() == hp && shell.isExposed(),
                        "First cut should expose the parasite and spare its host");
            } finally {
                sheep.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void assimilationDoesNotMakeAPlayerAnImpostor(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h);
            var host = actor(h);
            var cap = MimicryCapabilityProvider.get(host).orElseThrow();
            cap.setAfflicted(true);
            cap.setProgress(80.0f);
            player.attack(host);
            h.assertTrue(host.isAlive(), "An afflicted player was executed as a double");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="impostor_blade", timeoutTicks=100)
    public static void frozenDoubleDiesWhenStoredCutResolves(GameTestHelper h) {
        encounter(h, (player, imp) -> {
            imp.setMobDisguise("minecraft:sheep", "Sheep");
            var cap = SeveredCapabilityProvider.get(imp).orElseThrow();
            cap.setTimeFreezeTicks(20);
            float hp = imp.getHealth();
            player.attack(imp);
            h.assertTrue(imp.isAlive() && imp.getHealth() == hp && cap.getDelayedBurstDamage() == hp,
                    "Frozen double must store the full cut without healing or dying early");
            h.assertTrue(!imp.hasMutation(ImpostorEntity.MUT_MULTI_EYES), "Disguise broke before thaw");
            cap.setTimeFreezeTicks(0);
            WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), imp, cap);
            h.assertTrue(cap.getDelayedBurstDamage() == 0, "Stored execution was not cleared");
            checkExecution(h, player, imp, hp);
        });
    }
}

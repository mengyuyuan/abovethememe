package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeGoalInheritance;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeDelayedGoalGameTest {
    private static ServerPlayer actor(GameTestHelper h, int x) {
        var actor = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "GoalWindupQA"));
        var pos = h.absolutePos(new BlockPos(x, 2, 5));
        actor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 18);
        return actor;
    }

    private static Mob target(GameTestHelper h, ServerPlayer actor) {
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 7);
        cow.setNoGravity(true);
        cow.moveTo(actor.getX(), actor.getY(), actor.getZ() + 1.4);
        return cow;
    }

    private static ItemStack crowPaper(GameTestHelper h) {
        var level = h.getLevel();
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("alexsmobs", "crow"));
        Mob crow = (Mob)type.create(level);
        var cutter = actor(h, 3);
        crow.moveTo(cutter.getX(), cutter.getY(), cutter.getZ() - 2);
        crow.setNoAi(true);
        try {
            h.assertTrue(level.addFreshEntity(crow), "Alex's Mobs crow must actually spawn");
            var cap = SeveredCapabilityProvider.get(crow).orElseThrow();
            var goal = ModMechanicInspector.collectModTraitEntries(crow, cap).stream()
                    .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL && e.keyId().endsWith(".CrowAIMelee"))
                    .findFirst().orElseThrow(() -> new AssertionError("Crow's real goal not available"));
            h.assertTrue(ModMechanicInspector.mapGoalToActiveSkillSpec(crow, goal.keyId(), "CrowAIMelee").isEmpty(),
                    "A pre-existing adapter masked this test");
            h.assertTrue(ModMechanicInspector.severModAiGoal(level, crow, cap, goal.keyId(), cutter), "Crow goal cut failed");
            var paper = cutter.getInventory().removeItemNoUpdate(0);
            h.assertTrue(paper.getItem() instanceof JsonTraitPaperItem && paper.getOrCreateTag()
                            .getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith("native_goal|alexsmobs:crow;" + goal.keyId() + "|"),
                    "The paper must contain the actual crow goal");
            return paper;
        } finally {
            crow.discard();
            cutter.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "knife_goal_windup", timeoutTicks = 290)
    public static void realCrowUsesItsOwnCirclingDelay(GameTestHelper h) {
        var actor = actor(h, 5);
        var cow = target(h, actor);
        var paper = crowPaper(h);
        var level = h.getLevel();
        actor.setItemInHand(InteractionHand.MAIN_HAND, paper);
        h.assertTrue(paper.use(level, actor, InteractionHand.MAIN_HAND).getResult().consumesAction() && paper.isEmpty(),
                "Failed to learn the crow's native attack");
        float before = cow.getHealth();
        long start = level.getGameTime();
        NativeMobMechanicEngine.castActiveSkill(actor, false);
        h.assertTrue(NativeGoalInheritance.isPending(actor) && cow.getHealth() == before,
                "The first crow callback must start circling, with no instant damage");
        long[] elapsed = {-1};
        h.onEachTick(() -> {
            if (cow.getHealth() < before && elapsed[0] < 0) elapsed[0] = level.getGameTime() - start;
        });
        h.runAfterDelay(36, () -> h.assertTrue(cow.getHealth() == before && NativeGoalInheritance.isPending(actor),
                "The 20–119 circling callbacks must respect the native two-tick interval"));
        h.runAfterDelay(248, () -> {
            h.assertTrue(elapsed[0] >= 40 && elapsed[0] <= 244
                            && Math.abs(cow.getHealth() - before + 1f) < .001 && !NativeGoalInheritance.isPending(actor),
                    "Expected one delayed crow peck, elapsed=" + elapsed[0] + " damage=" + (before - cow.getHealth()));
            AboveTheMemeMod.LOGGER.info("KNIFE_DELAYED_GOAL source=alexsmobs:crow delay={} damage={} finished=true",
                    elapsed[0], before - cow.getHealth());
            actor.getInventory().clearContent();
            cow.discard();
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_goal_cancel", timeoutTicks = 100)
    public static void delayedAttackStopsWhenCutUnequippedOrTargetRemoved(GameTestHelper h) {
        var level = h.getLevel();
        var learned = actor(h, 4);
        var equipped = actor(h, 8);
        var lost = actor(h, 12);
        var a = target(h, learned);
        var b = target(h, equipped);
        var c = target(h, lost);
        var sheet = crowPaper(h);
        String spec = sheet.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
        SeveredCapabilityProvider.get(learned).orElseThrow().addBorrowedActiveSkill(spec);
        SeveredCapabilityProvider.get(lost).orElseThrow().addBorrowedActiveSkill(spec);
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, sheet), "Stick rejected the captured Goal");
        equipped.setItemInHand(InteractionHand.OFF_HAND, stick);
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, learned, a, spec)
                        && NativeMobMechanicEngine.castSkillFromHost(level, equipped, b, spec)
                        && NativeMobMechanicEngine.castSkillFromHost(level, lost, c, spec)
                        && NativeGoalInheritance.isPending(learned) && NativeGoalInheritance.isPending(equipped)
                        && NativeGoalInheritance.isPending(lost), "Three independent pending callbacks required");
        h.runAfterDelay(6, () -> {
            ConceptKnifeDispatcher.severBorrowedTrait(level, equipped, learned, "active_skill:" + spec);
            equipped.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            c.discard();
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(!NativeGoalInheritance.isPending(learned) && !NativeGoalInheritance.isPending(equipped)
                            && !NativeGoalInheritance.isPending(lost) && a.getHealth() == a.getMaxHealth()
                            && b.getHealth() == b.getMaxHealth(), "A lost source or removed target kept a goal running");
            equipped.getInventory().clearContent();
            a.discard();
            b.discard();
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_goal_cancel", timeoutTicks = 80)
    public static void delayedAttackRechecksOwnerAndReach(GameTestHelper h) {
        var level = h.getLevel();
        var first = actor(h, 4);
        var second = actor(h, 9);
        var allied = target(h, first);
        var distant = target(h, second);
        String spec = crowPaper(h).getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
        SeveredCapabilityProvider.get(first).orElseThrow().addBorrowedActiveSkill(spec);
        SeveredCapabilityProvider.get(second).orElseThrow().addBorrowedActiveSkill(spec);
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, first, allied, spec)
                        && NativeMobMechanicEngine.castSkillFromHost(level, second, distant, spec)
                        && NativeGoalInheritance.isPending(first) && NativeGoalInheritance.isPending(second),
                "The initial targets must both be valid");
        h.runAfterDelay(6, () -> {
            allied.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, first.getUUID());
            distant.moveTo(second.getX(), second.getY(), second.getZ() + 7);
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(!NativeGoalInheritance.isPending(first) && !NativeGoalInheritance.isPending(second)
                            && allied.getHealth() == allied.getMaxHealth() && distant.getHealth() == distant.getMaxHealth(),
                    "A changed alliance or an out-of-reach target must interrupt the original combat action");
            allied.discard();
            distant.discard();
            h.succeed();
        });
    }
}

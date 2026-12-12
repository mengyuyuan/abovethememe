package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ModEntityDeepInspector;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeGoalInheritanceGameTest {
    @GameTest(template = "arena", batch = "knife_native_goal", timeoutTicks = 80)
    public static void anacondaMeleeMovesToAnotherPlayer(GameTestHelper h) {
        var level = h.getLevel();
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("alexsmobs", "anaconda"));
        var source = (Mob)type.create(level);
        var cutter = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "GoalCutterQA"));
        var actor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "GoalOwnerQA"));
        var pos = h.absolutePos(new BlockPos(5, 2, 6));
        source.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 3.5);
        source.setNoAi(true);
        cutter.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 2.5);
        actor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0f, 18f);
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 8);
        cow.moveTo(actor.getX(), actor.getY(), actor.getZ() + 1.4);
        try {
            h.assertTrue(level.addFreshEntity(source), "Alex's Mobs anaconda failed to spawn");
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            var entry = ModMechanicInspector.collectModTraitEntries(source, cap).stream()
                    .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL
                            && e.keyId().endsWith("EntityAnaconda$AIMelee"))
                    .findFirst().orElseThrow(() -> new AssertionError("Alex's Mobs melee Goal missing from the panel"));
            String goal = entry.keyId();
            String legacy = ModMechanicInspector.mapGoalToActiveSkillSpec(source, goal, "AIMelee");
            h.assertTrue(legacy.isEmpty(), "Expected a previously unmapped attack, got " + legacy);
            h.assertTrue(ModMechanicInspector.severModAiGoal(level, source, cap, goal, cutter)
                            && !ModMechanicInspector.severModAiGoal(level, source, cap, goal, cutter)
                            && cap.hasSeveredKey("goal:" + goal), "Goal must be physically removable exactly once");
            h.assertTrue(ModEntityDeepInspector.collectAllGoalSelectors(source).stream()
                    .flatMap(s -> s.getAvailableGoals().stream())
                    .noneMatch(w -> goal.equals(w.getGoal().getClass().getName())), "Original retained its attack");
            var sheet = cutter.getInventory().getItem(0);
            h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.hasTag(), "Expected a real native Goal paper");
            String spec = sheet.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
            String param = "alexsmobs:anaconda;" + goal;
            h.assertTrue(spec.startsWith(NativeGoalInheritance.KIND + "|" + param + "|")
                    && sheet.interactLivingEntity(cutter, actor, InteractionHand.MAIN_HAND).consumesAction()
                    && NativeMobMechanicEngine.collectAllAvailableActiveSkills(actor).contains(spec),
                    "The recipient failed to learn the exact registered Goal");
            Vec3 eye = actor.getEyePosition(), look = actor.getLookAngle();
            float before = cow.getHealth();
            h.assertTrue(!NativeGoalInheritance.cast(level, actor, cow, "alexsmobs:anaconda;java.lang.String", eye, look)
                    && !NativeGoalInheritance.cast(level, actor, cow, "minecraft:cow;" + goal, eye, look)
                    && !NativeGoalInheritance.cast(level, actor, actor, param, eye, look)
                    && !NativeGoalInheritance.cast(level, actor, null, param, eye, look),
                    "A forged, mismatched or absent target was accepted");
            cow.moveTo(actor.getX(), actor.getY(), actor.getZ() + 4);
            h.assertTrue(!NativeGoalInheritance.cast(level, actor, cow, param, eye, look) && cow.getHealth() == before,
                    "Merely starting navigation must not count as a hit");
            cow.moveTo(actor.getX(), actor.getY(), actor.getZ() + 1.4);
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            var hit = cow.getLastDamageSource();
            var proxy = hit == null ? null : hit.getEntity();
            h.assertTrue(Math.abs(before - cow.getHealth() - 4f) < .001 && proxy instanceof Mob
                    && proxy != source && proxy.getType() == type && !proxy.isAddedToWorld()
                    && actor.getUUID().equals(proxy.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)),
                    "Expected exactly four damage from the detached anaconda Goal, actual " + (before - cow.getHealth()));
            AboveTheMemeMod.LOGGER.info("KNIFE_GOAL source=alexsmobs:anaconda goal={} owner=player damage={} detached=true",
                    goal, before - cow.getHealth());
        } finally {
            cow.discard();
            source.discard();
            cutter.getInventory().clearContent();
            actor.getInventory().clearContent();
        }
        h.succeed();
    }
}

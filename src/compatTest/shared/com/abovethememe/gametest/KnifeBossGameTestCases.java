package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.item.SeveredHealthBarItem;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.phys.Vec3;

final class KnifeBossGameTestCases {
    private static LivingEntity spawn(GameTestHelper h, String id, Vec3 at) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.tryParse(id)).orElseThrow();
        var mob = (LivingEntity) type.create(h.getLevel());
        if (mob instanceof Mob m) m.setNoAi(true);
        mob.moveTo(at);
        h.assertTrue(h.getLevel().addFreshEntity(mob), "Failed to spawn " + id);
        return mob;
    }

    private static void checkKill(GameTestHelper h, LivingEntity target, float hp) {
        h.assertTrue(!target.isAlive(), "Survived normal click: " + target + " HP " + target.getHealth());
        var bars = h.getLevel().getEntitiesOfClass(ItemEntity.class, target.getBoundingBox().inflate(2),
                i -> i.getItem().getItem() instanceof SeveredHealthBarItem);
        h.assertTrue(bars.size() == 1 && SeveredHealthBarItem.getSeveredHp(bars.get(0).getItem()) == hp,
                "Expected a single " + hp + " HP bar for " + target + ", got " + bars);
        bars.get(0).discard();
    }

    static void bossAndMinion(GameTestHelper h) {
        var p = KnifeRuleGameTest.actor(h);
        var pos = p.position().add(0, 0, 2);
        var boss = (Mob) spawn(h, "minecraft:wither", pos);
        var minion = (Vex) spawn(h, "minecraft:vex", pos);
        minion.setOwner(boss);
        float mobHp = minion.getHealth();
        p.attack(minion);
        checkKill(h, minion, mobHp);
        h.assertTrue(boss.isAlive(), "Minion redirected a hit to its owner");
        float hp = boss.getHealth();
        boss.setInvulnerable(true);
        p.attack(boss);
        checkKill(h, boss, hp);
        var cow = spawn(h, "minecraft:cow", pos);
        float before = cow.getHealth();
        p.attack(cow);
        h.assertTrue(cow.isAlive() && cow.getHealth() == before / 2, "Ordinary living split changed");
        h.succeed();
    }

    static void precisionAndThaw(GameTestHelper h) {
        var p = KnifeRuleGameTest.actor(h);
        var boss = spawn(h, "minecraft:wither", p.position().add(0, 0, 2));
        float hp = boss.getHealth();
        ConceptKnifeDispatcher.cutEntityHealthBar(p, boss, ConceptKnifeDispatcher.BorrowedForm.DEFAULT, .25f, false, false);
        h.assertTrue(boss.isAlive() && boss.getHealth() == hp * .75f, "Partial panel cut became lethal");
        h.getLevel().getEntitiesOfClass(ItemEntity.class, boss.getBoundingBox().inflate(2)).forEach(ItemEntity::discard);
        var cap = SeveredCapabilityProvider.get(boss).orElseThrow();
        cap.setTimeFreezeTicks(30);
        p.attack(boss);
        p.attack(boss);
        h.assertTrue(boss.isAlive() && cap.getDelayedBurstDamage() == hp * .75f, "Duplicate frozen hit");
        cap.setTimeFreezeTicks(0);
        WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), boss, cap);
        WorldConceptHandler.detonateTimeStopBurst(h.getLevel(), boss, cap);
        checkKill(h, boss, hp * .75f);
        h.succeed();
    }

    static void storm(GameTestHelper h) throws ReflectiveOperationException {
        if (BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.tryParse("witherstormmod:wither_storm"))) {
            var p = KnifeRuleGameTest.actor(h);
            var at = p.position().add(0, 52, 0);
            var storm = spawn(h, "witherstormmod:wither_storm", at);
            storm.getClass().getMethod("setPhase", int.class).invoke(storm, 5);
            float hp = storm.getHealth();
            p.lookAt(EntityAnchorArgument.Anchor.EYES, storm.getBoundingBox().getCenter());
            h.assertTrue(!p.isShiftKeyDown(), "Expected a plain left click");
            ConceptKnifeDispatcher.handleAirLeftClick(p);
            checkKill(h, storm, hp);
            var second = spawn(h, "witherstormmod:wither_storm", at);
            var segment = spawn(h, "witherstormmod:wither_storm_segment", p.position().add(0, 0, 2));
            segment.getClass().getMethod("setParent", second.getClass()).invoke(segment, second);
            var manager = ((java.util.Optional<?>) second.getClass().getMethod("getSegmentsManager").invoke(second)).orElseThrow();
            manager.getClass().getMethod("setSegment", segment.getClass(), int.class).invoke(manager, segment, 0);
            float secondHp = second.getHealth();
            p.attack(segment);
            checkKill(h, second, secondHp);
            h.assertTrue(segment.isRemoved(), "Linked segment survived its storm");
            AboveTheMemeMod.LOGGER.info("KNIFE_STORM_PASS phase=5 distance=52 segment=true");
        }
        h.succeed();
    }

    static void fighters(GameTestHelper h) {
        var p = KnifeRuleGameTest.actor(h);
        for (String id : new String[]{"witherstormmod:withered_symbiont", "witherstormmod:wither_storm_head",
                "witherstormmod:tentacle", "witherstormmod:command_block", "witherstormmod:sickened_zombie",
                "cataclysm:ignis", "cataclysm:ender_guardian"}) {
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.tryParse(id))) continue;
            var target = spawn(h, id, p.position().add(0, 0, 2));
            float hp = target.getHealth();
            p.attack(target);
            checkKill(h, target, hp);
            target.discard();
            AboveTheMemeMod.LOGGER.info("KNIFE_FIGHTER_PASS {}", id);
        }
        h.succeed();
    }
}

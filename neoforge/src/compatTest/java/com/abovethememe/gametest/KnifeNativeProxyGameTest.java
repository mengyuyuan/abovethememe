package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeNativeProxyGameTest {
    private static final String SKELETON = "ranged|minecraft:skeleton|骷髅弹幕";

    /** Simulates a second mod spawning an unrelated shot synchronously in the firing callback. */
    public static final class EmissionProbe {
        private final ServerLevel level;
        private final Mob witness;
        private Arrow arrow;
        private Vec3 position;
        private Vec3 velocity;
        private Snowball other;
        private Vec3 otherPosition;
        private WitherSkull skull;
        private Vec3 acceleration;
        private Vec3 skullVelocity;

        EmissionProbe(ServerLevel level, Mob witness) {
            this.level = level;
            this.witness = witness;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onJoin(EntityJoinLevelEvent event) {
            if (event.getLevel() != level) return;
            if (event.getEntity() instanceof Arrow shot && arrow == null) {
                arrow = shot;
                position = shot.position();
                velocity = shot.getDeltaMovement();
                other = new Snowball(level, witness);
                otherPosition = other.position();
                other.setDeltaMovement(.11, -.2, .7);
                level.addFreshEntity(other);
            } else if (event.getEntity() instanceof WitherSkull shot && skull == null) {
                skull = shot;
                acceleration = shot.getDeltaMovement().normalize().scale(shot.accelerationPower);
                skullVelocity = shot.getDeltaMovement();
            }
        }
    }

    @GameTest(template = "arena", batch = "knife_native_proxy", timeoutTicks = 80)
    public static void nativeMotionAndNestedEmissionArePreserved(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(4, 2, 5));
        ArmorStand caster = new ArmorStand(level, p.getX() + .5, p.getY(), p.getZ() + .5);
        Mob witness = h.spawnWithNoFreeWill(EntityType.COW, 11, 2, 5);
        EmissionProbe probe = new EmissionProbe(level, witness);
        NeoForge.EVENT_BUS.register(probe);
        try {
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, caster, witness, SKELETON),
                    "Skeleton proxy failed to fire");
            h.assertTrue(probe.arrow != null && probe.arrow.getOwner() == caster
                            && probe.position.equals(probe.arrow.position())
                            && probe.velocity.equals(probe.arrow.getDeltaMovement()),
                    "The native arrow's origin, speed or scatter was overwritten");
            h.assertTrue(probe.other != null && probe.other.isAddedToLevel() && probe.other.getOwner() == witness
                            && probe.otherPosition.equals(probe.other.position())
                            && probe.other.getDeltaMovement().equals(new Vec3(.11, -.2, .7)),
                    "An unrelated nested emission was stolen or moved");
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, caster, witness,
                    "ranged|minecraft:wither|凋灵"), "Wither proxy failed to fire");
            h.assertTrue(probe.skull != null && probe.skull.getOwner() == caster
                            && probe.skullVelocity.equals(probe.skull.getDeltaMovement())
                            && probe.acceleration.lengthSqr() > 0
                            && probe.acceleration.equals(probe.skull.getDeltaMovement().normalize().scale(probe.skull.accelerationPower)),
                    "The native accelerating shot was replaced with a fixed velocity");
            h.succeed();
        } finally {
            NeoForge.EVENT_BUS.unregister(probe);
            if (probe.arrow != null) probe.arrow.discard();
            if (probe.other != null) probe.other.discard();
            if (probe.skull != null) probe.skull.discard();
            witness.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_proxy", timeoutTicks = 80)
    public static void preciseCutsLeaveOtherShotsAndGraftsUsable(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(4, 2, 5));
        Skeleton source = new Skeleton(EntityType.SKELETON, level);
        source.moveTo(p.getX() + .5, p.getY(), p.getZ() + .5);
        source.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        h.assertTrue(level.addFreshEntity(source), "Could not spawn skeleton");
        Mob target = h.spawnWithNoFreeWill(EntityType.COW, 11, 2, 5);
        var cap = SeveredCapabilityProvider.get(source).orElseThrow();
        var box = source.getBoundingBox().inflate(12);
        try {
            int goals = source.goalSelector.getAvailableGoals().size();
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, source, cap,
                    "mod_proj|minecraft:snowball|雪球", null), "Cannot cut a specific snowball attack");
            h.assertTrue(!level.addFreshEntity(new Snowball(level, source)), "Exact snowball cut was ignored");
            source.performRangedAttack(target, 1);
            var arrows = level.getEntitiesOfClass(Arrow.class, box, shot -> shot.getOwner() == source);
            h.assertTrue(!arrows.isEmpty(), "Cutting snowballs should not prevent shooting arrows");
            arrows.forEach(Arrow::discard);

            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, source, cap,
                    "mod_vfx_entity|minecraft:arrow|箭", null), "Cannot cut a specific attack entity");
            ModMechanicInspector.reenforceSeveredMobGoals(source, cap);
            h.assertTrue(source.goalSelector.getAvailableGoals().size() == goals,
                    "Projectile-specific cuts must not delete shared shooting goals");
            source.performRangedAttack(target, 1);
            h.assertTrue(level.getEntitiesOfClass(Arrow.class, box, shot -> shot.getOwner() == source).isEmpty(),
                    "Original attack should now be disabled");
            cap.addBorrowedActiveSkill(SKELETON);
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, source, target, SKELETON),
                    "An explicit granted cast should still fire");
            var replay = level.getEntitiesOfClass(Arrow.class, box, shot -> shot.getOwner() == source);
            h.assertTrue(replay.size() == 1, "Expected one re-granted arrow with its new host");
            source.performRangedAttack(target, 1);
            h.assertTrue(level.getEntitiesOfClass(Arrow.class, box, shot -> shot.getOwner() == source).size() == 1,
                    "Cooldown must not re-enable the native shot");
            h.assertTrue(level.addFreshEntity(new ThrownEgg(level, source)), "A third, unrelated shot must still work");
            h.succeed();
        } finally {
            level.getEntitiesOfClass(Projectile.class, box, shot -> shot.getOwner() == source).forEach(Projectile::discard);
            source.discard();
            target.discard();
        }
    }
}

package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeHostSkillGameTest {
    private static final String VOLLEY = "snow_volley|minecraft:snow_golem|冰雪齐射";
    private static final String CD = "abovethememe:mob_skill_cd";
    private static final String OWNER = NativeMobMechanicEngine.TAG_ALLIED_OWNER;

    private static ArmorStand stand(GameTestHelper h) {
        BlockPos p = h.absolutePos(new BlockPos(5, 2, 5));
        ArmorStand host = new ArmorStand(h.getLevel(), p.getX() + .5, p.getY(), p.getZ() + .5);
        host.setNoGravity(true);
        return host;
    }

    private static List<Snowball> shots(GameTestHelper h, LivingEntity owner) {
        return h.getLevel().getEntitiesOfClass(Snowball.class, owner.getBoundingBox().inflate(6),
                shot -> shot.getOwner() == owner);
    }

    private static void pulse(LivingEntity host) {
        host.tickCount = 40 + Math.floorMod(-host.getId(), 10);
        NativeMobMechanicEngine.onLivingTickBioPassivesAndAllies(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(host));
    }

    @GameTest(template = "arena", batch = "knife_hosts", timeoutTicks = 80)
    public static void detachedProxyKeepsItsOwnerAndDirection(GameTestHelper h) {
        var level = h.getLevel();
        ArmorStand host = stand(h);
        UUID owner = UUID.randomUUID();
        host.getPersistentData().putUUID(OWNER, owner);
        Mob ally = h.spawnWithNoFreeWill(EntityType.HUSK, 8, 2, 5);
        ally.getPersistentData().putUUID(OWNER, owner);
        h.assertTrue(!NativeMobMechanicEngine.canCastSkillFromHost("open_chest|minecraft:chest|UI"),
                "A host cannot open a player menu");
        h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(level, host, ally, VOLLEY)
                        && !NativeMobMechanicEngine.castSkillFromHost(level, host, host, VOLLEY),
                "Explicit ally and self targets must be rejected");
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, host, null, VOLLEY),
                "A detached host with no online player must cast along its look");
        var shots = shots(h, host);
        h.assertTrue(shots.size() == 3 && shots.stream().allMatch(s ->
                        s.getDeltaMovement().normalize().dot(host.getLookAngle()) > .95),
                "Incorrect direction, count or owner on detached shot");
        h.assertTrue(level.getEntity(host.getUUID()) == null && !host.getPersistentData().contains(CD)
                        && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress(),
                "Detached host must stay detached, with no transient cast state");
        shots.forEach(Snowball::discard);
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, host, null, "summon_ally|minecraft:pig|同化"),
                "Detached host must be able to summon");
        var allies = level.getEntitiesOfClass(Mob.class, host.getBoundingBox().inflate(8),
                mob -> mob.getType() == EntityType.PIG && mob.getPersistentData().hasUUID(OWNER)
                        && owner.equals(mob.getPersistentData().getUUID(OWNER)));
        h.assertTrue(allies.size() == 1, "Summon must inherit the player UUID, not the proxy UUID");
        allies.forEach(Mob::discard);
        ally.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_hosts", timeoutTicks = 80)
    public static void livingGearRotatesWithoutLearningOrResettingCooldown(GameTestHelper h) {
        var level = h.getLevel();
        ArmorStand host = stand(h);
        h.assertTrue(level.addFreshEntity(host), "Unable to place a stand");
        Mob target = h.spawnWithNoFreeWill(EntityType.HUSK, 11, 2, 5);
        ItemStack armor = new ItemStack(Items.LEATHER_HELMET);
        ItemStack hand = new ItemStack(Items.STICK);
        for (ItemStack item : List.of(armor, hand)) {
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(item,
                    JsonTraitPaperItem.createNativeSkillPaper(VOLLEY, "Snow Golem")), "Failed to graft item");
        }
        host.setItemSlot(EquipmentSlot.HEAD, armor);
        host.setItemSlot(EquipmentSlot.OFFHAND, hand);
        h.assertTrue(NativeMobMechanicEngine.collectAllAvailableActiveSkills(host).equals(List.of(VOLLEY)),
                "Two copies of one skill must yield one cast");
        var cap = SeveredCapabilityProvider.get(host).orElseThrow();
        cap.setTimeFreezeTicks(4);
        pulse(host);
        h.assertTrue(shots(h, host).isEmpty() && !host.getPersistentData().contains(CD),
                "Frozen stand must not spend cooldown");
        cap.setTimeFreezeTicks(0);
        pulse(host);
        var shots = shots(h, host);
        h.assertTrue(shots.size() == 3 && shots.stream().allMatch(shot -> shot.getDeltaMovement().dot(
                        target.position().subtract(host.position())) > 0),
                "Stand did not aim its actual volley at the visible enemy");
        shots.forEach(Snowball::discard);
        h.assertTrue(host.getPersistentData().getLong(CD) == level.getGameTime() + 60, "Wrong shared cooldown");
        host.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        pulse(host);
        h.assertTrue(shots(h, host).isEmpty(), "Changing slots must not bypass the shared cooldown");
        host.getPersistentData().remove(CD);
        pulse(host);
        h.assertTrue(shots(h, host).size() == 3, "Offhand did not activate after cooldown");
        shots(h, host).forEach(Snowball::discard);
        host.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        host.getPersistentData().remove(CD);
        pulse(host);
        h.assertTrue(shots(h, host).isEmpty() && cap.getBorrowedActiveSkills().isEmpty()
                && !host.getPersistentData().contains(CD), "Gear skill leaked onto stand");
        target.discard();
        host.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_hosts", timeoutTicks = 80)
    public static void realLivingTicksUsePaperAndMainHand(GameTestHelper h) {
        var level = h.getLevel();
        ArmorStand host = stand(h);
        h.assertTrue(level.addFreshEntity(host), "Unable to place a living stand");
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 8);
        Mob target = h.spawnWithNoFreeWill(EntityType.HUSK, 11, 2, 5);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, host,
                JsonTraitPaperItem.createNativeSkillPaper(VOLLEY, "Snow Golem"));
        ItemStack gear = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(gear,
                JsonTraitPaperItem.createNativeSkillPaper(VOLLEY, "Snow Golem")), "Failed to graft main-hand item");
        cow.setItemSlot(EquipmentSlot.MAINHAND, gear);
        h.runAfterDelay(14, () -> {
            for (LivingEntity caster : List.of(host, cow)) {
                h.assertTrue(caster.getPersistentData().getLong(CD) > level.getGameTime(),
                        "Native living ticks did not activate " + caster.getType());
                shots(h, caster).forEach(Snowball::discard);
                caster.discard();
            }
            target.discard();
            h.succeed();
        });
    }
}

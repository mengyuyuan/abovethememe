package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeDirectRangedGameTest {
    private static final String SHOOTER = "mutationcraft:parasitic_shooter";
    private static final String ORB = "mutationcraft:poisoned_orb";

    private static ServerPlayer actor(GameTestHelper h) {
        var actor = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "NativeRangeQA"));
        var p = h.absolutePos(new BlockPos(6, 3, 3));
        actor.moveTo(p.getX() + .5, p.getY(), p.getZ() + .5, 0, 7);
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        return actor;
    }

    private static boolean is(Projectile shot, String id) {
        return id.equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(shot.getType())));
    }

    /** No sample, no first attack, no hardcoded skill paper. Exercise the server menu and actual cut. */
    private static ItemStack cut(GameTestHelper h, ServerPlayer actor, String id, String ammo, Mob victim) {
        return cut(h, actor, id, ammo, victim, -1);
    }

    private static ItemStack cut(GameTestHelper h, ServerPlayer actor, String id, String ammo, Mob victim, int variant) {
        var level = h.getLevel();
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse(id));
        Mob source = (Mob)type.create(level);
        source.setNoAi(true);
        source.moveTo(actor.getX() - 2, actor.getY(), actor.getZ());
        try {
            h.assertTrue(level.addFreshEntity(source) && source instanceof RangedAttackMob, "Invalid donor " + id);
            if (variant >= 0) {
                try {
                    source.getClass().getMethod("setVariant", int.class).invoke(source, variant);
                } catch (ReflectiveOperationException unavailable) {
                    throw new AssertionError("Cannot select source variant", unavailable);
                }
            }
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            var menu = ModMechanicInspector.collectModTraitEntries(source, cap);
            h.assertTrue(menu.stream().anyMatch(e -> e.keyId().startsWith("mod_vfx|" + id + "|"))
                            && menu.stream().noneMatch(e -> e.keyId().startsWith("observed_volley|")),
                    "The distinct signature skill must remain visible with no recorded attack");
            var skill = menu.stream().filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL
                    && e.keyId().startsWith("ranged|" + id + "|")).findFirst()
                    .orElseThrow(() -> new AssertionError("Ranged callback hidden by mod_vfx for " + id)).keyId();
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, source, cap, skill, actor)
                    && !ModMechanicInspector.severNativeActiveSkill(level, source, cap, skill + " renamed", actor),
                    "Must cut once irrespective of the label");
            ((RangedAttackMob)source).performRangedAttack(victim, 1f);
            var bounds = source.getBoundingBox().inflate(6);
            var slipped = level.getEntitiesOfClass(Projectile.class, bounds, e -> e.getOwner() == source);
            slipped.forEach(Projectile::discard);
            h.assertTrue(slipped.isEmpty(), "Calling the original ranged hook still spawned ammunition");
            var shot = (Projectile)ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse(ammo)).create(level);
            shot.setOwner(source);
            shot.setPos(source.position());
            try {
                h.assertTrue(level.addFreshEntity(shot), "Cut silenced a distinct action using the same ammo");
            } finally {
                shot.discard();
            }
            var paper = actor.getInventory().removeItemNoUpdate(0);
            String expected = variant < 0 ? skill : skill.replace("|" + id + "|", "|" + id + ";" + variant + "|");
            h.assertTrue(paper.getItem() instanceof JsonTraitPaperItem && paper.getOrCreateTag()
                    .getString(JsonTraitPaperItem.TAG_KEY_ID).equals(expected), "Expected one exact callback paper");
            return paper;
        } finally {
            source.discard();
        }
    }

    private static AbstractArrow orb(GameTestHelper h, AABB box) {
        return orb(h,box,"mob");
    }

    private static AbstractArrow orb(GameTestHelper h, AABB box, String stage) {
        var shots = h.getLevel().getEntitiesOfClass(AbstractArrow.class, box, e -> is(e, ORB));
        h.assertTrue(shots.size() == 1, stage + " expected one real poisoned orb, found " + shots.size());
        var shot = shots.get(0);
        h.assertTrue(shot.getBaseDamage() == 5 && shot.getKnockback() == 2 && shot.isSilent() && !shot.isCritArrow()
                        && shot.pickup == AbstractArrow.Pickup.DISALLOWED && shot.getDeltaMovement().z > 1.6,
                "Lost the original projectile's damage, knockback, flags or trajectory");
        return shot;
    }

    @GameTest(template = "arena", batch = "knife_native_ranged", timeoutTicks = 80)
    public static void spitterRetainsNativeDoubleShotVariantWithoutCombatSampling(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> spitterRetainsNativeDoubleShotVariantWithoutCombatSamplingReady(h));
    }

    private static void spitterRetainsNativeDoubleShotVariantWithoutCombatSamplingReady(GameTestHelper h) {
        // Other batches may have fired a Spitter already. This scenario specifically exercises
        // the very first encounter on a server, before any specimen has demonstrated its skill.
        com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer.clearSpeciesCaches();
        var actor = actor(h);
        var victim = h.spawnWithNoFreeWill(EntityType.VILLAGER, 6, 3, 11);
        var bounds = actor.getBoundingBox().inflate(5);
        try {
            ItemStack paper = cut(h, actor, "spore:spitter", "spore:acid_ball", victim, 3);
            actor.setItemInHand(InteractionHand.MAIN_HAND, paper);
            h.assertTrue(paper.use(h.getLevel(), actor, InteractionHand.MAIN_HAND).getResult().consumesAction()
                    && paper.isEmpty(), "Cannot learn the third Spitter variant");
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            var shots = h.getLevel().getEntitiesOfClass(Projectile.class, bounds, e -> e.getOwner() == actor);
            h.assertTrue(shots.size() == 2 && shots.stream().allMatch(e -> is(e, "spore:acid_ball")
                            && e instanceof AbstractArrow a && a.getKnockback() == 1 && a.getDeltaMovement().z > 1.2),
                    "Expected two native acid shots from variant 3, got " + shots);
            AboveTheMemeMod.LOGGER.info("KNIFE_DIRECT_RANGED source=spore:spitter variant=3 nativeShots=2 player=true");
            h.succeed();
        } finally {
            h.getLevel().getEntitiesOfClass(Projectile.class, bounds, e -> e.getOwner() == actor).forEach(Projectile::discard);
            actor.getInventory().clearContent();
            victim.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_ranged", timeoutTicks = 80)
    public static void parasiticShooterCallbackTransfersBeforeFiring(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> parasiticShooterCallbackTransfersBeforeFiringReady(h));
    }

    private static void parasiticShooterCallbackTransfersBeforeFiringReady(GameTestHelper h) {
        var actor = actor(h);
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 6, 3, 11);
        var bounds = actor.getBoundingBox().inflate(4);
        try {
            ItemStack paper = cut(h, actor, SHOOTER, ORB, victim);
            actor.setItemInHand(InteractionHand.MAIN_HAND, paper);
            h.assertTrue(paper.use(h.getLevel(), actor, InteractionHand.MAIN_HAND).getResult().consumesAction()
                    && paper.isEmpty(), "Player cannot learn the captured callback");
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            var shot = orb(h, bounds);
            h.assertTrue(shot.getOwner() == actor, "Native ammo still points at the detached proxy");
            AboveTheMemeMod.LOGGER.info("KNIFE_DIRECT_RANGED source={} ammo={} damage={} knockback={} player=true",
                    SHOOTER, ORB, shot.getBaseDamage(), shot.getKnockback());
            h.succeed();
        } finally {
            h.getLevel().getEntitiesOfClass(Projectile.class, bounds, e -> is(e, ORB)).forEach(Projectile::discard);
            actor.getInventory().clearContent();
            victim.discard();
        }
    }

    private static BlockHitResult hit(BlockPos p) {
        return new BlockHitResult(Vec3.atCenterOf(p).add(0, .5, 0), Direction.UP, p, false);
    }

    public static final class DeniedShot {
        private final ServerPlayer caster;
        int count;
        DeniedShot(ServerPlayer caster) { this.caster = caster; }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void deny(EntityJoinLevelEvent event) {
            if (event.getLevel() == caster.level() && event.getEntity() instanceof Projectile shot
                    && shot.getOwner() == caster && is(shot, ORB)) {
                count++;
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template = "arena", batch = "knife_native_ranged", timeoutTicks = 80)
    public static void deniedOriginalShotDoesNotFabricateReplacementOrCoolDown(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> deniedOriginalShotDoesNotFabricateReplacementOrCoolDownReady(h));
    }

    private static void deniedOriginalShotDoesNotFabricateReplacementOrCoolDownReady(GameTestHelper h) {
        var level = h.getLevel();
        var actor = actor(h);
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 6, 3, 11);
        var bounds = actor.getBoundingBox().inflate(5);
        try {
            var sheet = cut(h, actor, SHOOTER, ORB, victim);
            String spec = sheet.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
            var denied = new DeniedShot(actor);
            MinecraftForge.EVENT_BUS.register(denied);
            try {
                victim.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, actor.getUUID());
                h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(level, actor, victim, spec) && denied.count == 0,
                        "Should not fire at an ally");
                victim.getPersistentData().remove(NativeMobMechanicEngine.TAG_ALLIED_OWNER);
                h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(level, actor, victim, spec) && denied.count == 1
                                && level.getEntitiesOfClass(Projectile.class, bounds, e -> e.getOwner() == actor).isEmpty(),
                        "An emission veto was ignored or substituted");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(denied);
            }
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, actor, victim, spec)
                            && orb(h, bounds).getOwner() == actor,
                    "A canceled callback consumed the player's cooldown");
            h.succeed();
        } finally {
            level.getEntitiesOfClass(Projectile.class, bounds, e -> e.getOwner() == actor).forEach(Projectile::discard);
            actor.getInventory().clearContent();
            victim.discard();
        }
    }

    private static void click(ServerPlayer actor, BlockPos p) {
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(actor, InteractionHand.MAIN_HAND, p, hit(p)));
    }

    @GameTest(template = "arena", batch = "knife_native_ranged", timeoutTicks = 80)
    public static void heldAndPlacedPlanksRetainTheOriginalShooterCallback(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> heldAndPlacedPlanksRetainTheOriginalShooterCallbackReady(h));
    }

    private static void heldAndPlacedPlanksRetainTheOriginalShooterCallbackReady(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var actor = actor(h);
        var pos = h.absolutePos(new BlockPos(6, 3, 6));
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 6, 3, 11);
        var bounds = new AABB(pos).inflate(5);
        // Mutationcraft may spawn a miter near the donor or held-shot proxy. The block
        // targets the nearest mob, so isolate this synchronous trial's own bystanders.
        var arena = new AABB(pos).inflate(6);
        var originalMobs = level.getEntitiesOfClass(Mob.class, arena);
        Runnable removeCompanions = () -> level.getEntitiesOfClass(Mob.class, arena,
                e -> !originalMobs.contains(e) && "mutationcraft:miter".equals(
                        String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(e.getType())))).forEach(Mob::discard);
        try {
            var sheet = cut(h, actor, SHOOTER, ORB, victim);
            removeCompanions.run();
            var planks = new ItemStack(Items.OAK_PLANKS);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(planks, sheet), "Planks rejected the active skill");
            actor.setItemInHand(InteractionHand.MAIN_HAND, planks);
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            var held = orb(h, bounds,"held");
            h.assertTrue(held.getOwner() == actor, "Held-item shot lost the actor");
            held.discard();
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.removeBlock(pos, false);
            click(actor, pos.below());
            h.assertTrue(planks.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit(pos.below())))
                    .consumesAction() && planks.isEmpty(), "Cannot place the final grafted stack");
            h.assertTrue(NativeMobMechanicEngine.collectAllAvailableActiveSkills(actor).stream()
                    .noneMatch(s -> s.startsWith("ranged|" + SHOOTER + "|")), "Placing the item also taught the actor");
            removeCompanions.run();
            Vec3 center = Vec3.atCenterOf(pos);
            double range = center.distanceToSqr(victim.getEyePosition());
            var nearest = level.getEntitiesOfClass(Mob.class, arena,
                    e -> e.isAlive() && !e.isSpectator() && center.distanceToSqr(e.getEyePosition()) <= range);
            h.assertTrue(nearest.size() == 1 && nearest.get(0) == victim,
                    "Expected the cow as the unique nearest target before activation, found " + nearest);
            actor.setShiftKeyDown(true);
            click(actor, pos);
            var placed = orb(h, bounds,"placed");
            var key = NativeMobMechanicEngine.TAG_ALLIED_OWNER;
            h.assertTrue(placed.getOwner() instanceof ArmorStand stand && !stand.isAddedToWorld()
                            && stand.getPersistentData().hasUUID(key) && actor.getUUID().equals(stand.getPersistentData().getUUID(key))
                            && stand.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) < 1,
                    "Placed-block shot lost the block position or ownership");
            AboveTheMemeMod.LOGGER.info("KNIFE_DIRECT_RANGED source={} held=true placed=true owner=true", SHOOTER);
            h.succeed();
        } finally {
            removeCompanions.run();
            level.getEntitiesOfClass(Projectile.class, bounds, e -> is(e, ORB)).forEach(Projectile::discard);
            BlockMechanicManager.clearBlockMask(level, pos);
            level.removeBlock(pos, false);
            level.removeBlock(pos.below(), false);
            actor.getInventory().clearContent();
            victim.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_native_ranged", timeoutTicks = 80)
    public static void duneSentinelOriginalAmmoTransfersToMob(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> duneSentinelOriginalAmmoTransfersToMobReady(h));
    }

    private static void duneSentinelOriginalAmmoTransfersToMobReady(GameTestHelper h) {
        var level = h.getLevel();
        var actor = actor(h);
        var host = h.spawnWithNoFreeWill(EntityType.COW, 6, 3, 5);
        var victim = h.spawnWithNoFreeWill(EntityType.PIG, 6, 3, 11);
        var bounds = host.getBoundingBox().inflate(5);
        try {
            var paper = cut(h, actor, "legendary_monsters:dune_sentinel", "legendary_monsters:bomb", victim);
            String spec = paper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
            h.assertTrue(paper.interactLivingEntity(actor, host, InteractionHand.MAIN_HAND).consumesAction()
                            && NativeMobMechanicEngine.collectAllAvailableActiveSkills(host).contains(spec)
                            && NativeMobMechanicEngine.castSkillFromHost(level, host, victim, spec),
                    "Mob cannot inherit the original Dune Sentinel callback");
            var shots = level.getEntitiesOfClass(Projectile.class, bounds, e -> is(e, "legendary_monsters:bomb"));
            h.assertTrue(shots.size() == 1 && shots.get(0).getOwner() == host
                            && shots.get(0).getDeltaMovement().z > .4, "Expected one native, mob-owned projectile");
            AboveTheMemeMod.LOGGER.info("KNIFE_DIRECT_RANGED source=legendary_monsters:dune_sentinel ammo=bomb mob=true");
            h.succeed();
        } finally {
            level.getEntitiesOfClass(Projectile.class, bounds, e -> is(e, "legendary_monsters:bomb")).forEach(Projectile::discard);
            actor.getInventory().clearContent();
            host.discard();
            victim.discard();
        }
    }
}

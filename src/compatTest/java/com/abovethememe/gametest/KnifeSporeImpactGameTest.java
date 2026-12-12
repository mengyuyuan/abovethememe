package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeSporeImpactGameTest {
    private record Impact(double baseDamage, int knockback, float healthLost, int duration, int amplifier) {}
    // The arena is 10 x 10. Keep both shots, their targets and the recipient inside the prepared area.
    private static final int SOURCE_X = 3, RECIPIENT_X = 7, START_Z = 1, TARGET_Z = 8;

    private static ServerPlayer player(GameTestHelper h, int x, String name) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos pos = h.absolutePos(new BlockPos(x, 2, START_Z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        return player;
    }

    private static List<Projectile> shots(GameTestHelper h, LivingEntity owner) {
        return h.getLevel().getEntitiesOfClass(Projectile.class, owner.getBoundingBox().inflate(12),
                shot -> shot.getOwner() == owner);
    }

    private static ItemStack sample(ServerPlayer player, String prefix) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); ++slot) {
            ItemStack item = player.getInventory().getItem(slot);
            if (item.getItem() instanceof JsonTraitPaperItem && item.hasTag()
                    && item.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith(prefix + ";")) return item;
        }
        throw new AssertionError("Missing severed Spore paper for " + prefix);
    }

    private static Impact impact(GameTestHelper h, Projectile shot, Mob villager) {
        h.assertTrue(shot instanceof AbstractArrow, "Spitter at long range should use its arrow-based acid shot");
        AbstractArrow arrow = (AbstractArrow) shot;
        double base = arrow.getBaseDamage();
        int knockback = arrow.getKnockback();
        var corrosion = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:corrosion"));
        h.assertTrue(corrosion != null && !villager.hasEffect(corrosion), "Expected an unaffected villager and registered corrosion");
        villager.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        villager.setHealth(villager.getMaxHealth());
        float health = villager.getHealth();
        // Spore randomizes its aim. Put each fresh villager in the actual first flight segment without
        // editing either shot, then execute the mod's tick, Forge collision and original impact code.
        Vec3 center = shot.position().add(shot.getDeltaMovement().scale(.75));
        villager.moveTo(center.x, center.y - villager.getBbHeight() * .5, center.z);
        shot.tick();
        var effect = villager.getEffect(corrosion);
        AboveTheMemeMod.LOGGER.info("KNIFE_SPORE_CONTACT id={} owner={} damage={} corrosion={}",
                shot.getType(), shot.getOwner(), health - villager.getHealth(), effect);
        h.assertTrue(effect != null && effect.getDuration() > 0,
                "The real Spore projectile must inflict its registered corrosion on collision");
        h.assertTrue(villager.getHealth() < health, "Impact did not damage the villager");
        return new Impact(base, knockback, health - villager.getHealth(), effect.getDuration(), effect.getAmplifier());
    }

    @GameTest(template = "arena", batch = "knife_spore_impact", timeoutTicks = 100)
    public static void spitterImpactSurvivesTransferToAnotherPlayer(GameTestHelper h) {
        var level = h.getLevel();
        // A new batch can straddle a chunk boundary. Wait for entity tracking before creating
        // fixtures. Never retry the attack itself or replace a projectile that was not emitted.
        for (int x : new int[]{SOURCE_X, RECIPIENT_X}) {
            for (int z : new int[]{START_Z, TARGET_Z}) {
                BlockPos point = h.absolutePos(new BlockPos(x, 2, z));
                if (!level.isPositionEntityTicking(point)) {
                    if (h.getTick() >= 60) h.fail("Spore arena not entity-ticking at " + point);
                    else h.runAfterDelay(1, () -> spitterImpactSurvivesTransferToAnotherPlayer(h));
                    return;
                }
            }
        }
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse("spore:spitter"));
        h.assertTrue(type != null, "Spore compatibility mod must be installed");
        Mob source = (Mob) type.create(level);
        BlockPos pos = h.absolutePos(new BlockPos(SOURCE_X, 2, START_Z));
        source.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        source.setNoAi(true);
        h.assertTrue(level.addFreshEntity(source), "Spitter must spawn");
        var cutter = player(h, 1, "SporeCutQA");
        var recipient = player(h, RECIPIENT_X, "SporeCastQA");
        cutter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        // Default Spore rules exclude animals from acid impacts and explicitly permit villagers.
        Mob first = h.spawnWithNoFreeWill(EntityType.VILLAGER, SOURCE_X, 2, TARGET_Z);
        Mob second = h.spawnWithNoFreeWill(EntityType.VILLAGER, RECIPIENT_X, 2, TARGET_Z);
        try {
            // Pin the standard variant. Its real callback switches to AcidBall at distance² >= 32.
            try {
                source.getClass().getMethod("setVariant", int.class).invoke(source, 0);
                h.assertTrue(Integer.valueOf(0).equals(source.getClass().getMethod("getTypeVariant").invoke(source)),
                        "Spore rejected its standard Spitter variant");
            } catch (ReflectiveOperationException missingApi) {
                throw new AssertionError("Spore Spitter variant API unavailable", missingApi);
            }
            h.assertTrue(source.distanceToSqr(first) >= 32 && level.getEntity(source.getUUID()) == source
                            && level.getEntity(first.getUUID()) == first && level.getEntity(second.getUUID()) == second,
                    "Source or contact targets not tracked in Spore arena at " + pos);
            ((RangedAttackMob) source).performRangedAttack(first, 1f);
            List<Projectile> original = shots(h, source);
            h.assertTrue(original.size() == 1, "Expected one native Spitter shot at " + pos + ", got " + original.size());
            Projectile shot = original.get(0);
            var id = ForgeRegistries.ENTITY_TYPES.getKey(shot.getType());
            h.assertTrue(ResourceLocation.tryParse("spore:acid_ball").equals(id), "Expected a real Spore acid ball, got " + id);
            Impact expected = impact(h, shot, first);
            original.forEach(Projectile::discard);

            String prefix = "observed_volley|" + id;
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            var entry = DynamicModBehaviorSniffer.collectObservedEntries(source, cap).stream()
                    .filter(e -> e.keyId().startsWith(prefix + "|")).findFirst().orElseThrow();
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, source, cap, entry.keyId(), cutter),
                    "Failed to extract a real observed skill after impact");
            ItemStack paper = sample(cutter, prefix);
            String spec = paper.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
            h.assertTrue(paper.interactLivingEntity(cutter, recipient, InteractionHand.MAIN_HAND).consumesAction()
                            && NativeMobMechanicEngine.collectAllAvailableActiveSkills(recipient).contains(spec),
                    "A second player must be able to learn the sampled skill");
            NativeMobMechanicEngine.castActiveSkill(recipient, false);
            var replay = shots(h, recipient);
            h.assertTrue(replay.size() == original.size() && replay.get(0).getType() == shot.getType()
                            && replay.get(0).getClass() == shot.getClass(),
                    "Replay must use the original projectile class and count under the recipient's ownership");
            Impact actual = impact(h, replay.get(0), second);
            AboveTheMemeMod.LOGGER.info("KNIFE_SPORE_IMPACT id={} original={} player={}", id, expected, actual);
            h.assertTrue(actual.duration() == expected.duration() && actual.amplifier() == expected.amplifier(),
                    "Transferred shot changed Spore's corrosion effect");
            h.assertTrue(Math.abs(actual.baseDamage() - expected.baseDamage()) < .0001
                            && actual.knockback() == expected.knockback(),
                    "Transferred shot lost its native base damage or knockback");
            h.succeed();
        } finally {
            shots(h, recipient).forEach(Projectile::discard);
            shots(h, source).forEach(Projectile::discard);
            cutter.getInventory().clearContent();
            recipient.getInventory().clearContent();
            source.discard();
            first.discard();
            second.discard();
        }
    }
}

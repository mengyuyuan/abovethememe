package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.VanillaAndForgeCloud;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.mixin.AreaCloudAccess;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCloudGameTest {
    private static final ResourceLocation CORROSION = ResourceLocation.fromNamespaceAndPath("spore", "corrosion");
    private static final ResourceLocation SPORES = ResourceLocation.fromNamespaceAndPath("spore", "spore_particle");

    private static AreaEffectCloud create(ServerLevel level, LivingEntity source) {
        var cloud = new AreaEffectCloud(level, source.getX(), source.getY(), source.getZ());
        cloud.setOwner(source);
        cloud.setWaitTime(5);
        cloud.setDuration(270);
        cloud.setDurationOnUse(-4);
        cloud.setRadius(2.75f);
        cloud.setRadiusOnUse(-.2f);
        cloud.setRadiusPerTick(-.005f);
        cloud.setPotion(Potions.SLOWNESS);
        cloud.addEffect(new MobEffectInstance(ForgeRegistries.MOB_EFFECTS.getValue(CORROSION), 111, 1));
        cloud.setParticle((SimpleParticleType)ForgeRegistries.PARTICLE_TYPES.getValue(SPORES));
        cloud.setFixedColor(0x285F60);
        ((AreaCloudAccess)cloud).abovethememe$setRepeatDelay(15);
        return cloud;
    }

    @GameTest(template = "arena", batch = "knife_cloud", timeoutTicks = 80)
    public static void cloudSurvivesPaperAndAppliesOriginalForgeEffects(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> cloudSurvivesPaperAndAppliesOriginalForgeEffectsReady(h));
    }

    private static void cloudSurvivesPaperAndAppliesOriginalForgeEffectsReady(GameTestHelper h) {
        var level = h.getLevel();
        var source = h.spawnWithNoFreeWill(EntityType.SHEEP, 3, 2, 4);
        var other = h.spawnWithNoFreeWill(EntityType.SHEEP, 6, 2, 4);
        var recipient = h.spawnWithNoFreeWill(EntityType.CHICKEN, 9, 2, 4);
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 14, 2, 4);
        var cutter = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CloudCutter"));
        cutter.moveTo(source.getX()+1,source.getY(),source.getZ());
        cutter.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var cloud = create(level,source);
        h.assertTrue(level.addFreshEntity(cloud), "Cannot launch the original cloud");
        var cap = SeveredCapabilityProvider.get(source).orElseThrow();
        var key = DynamicModBehaviorSniffer.collectObservedEntries(source,cap).stream()
                .filter(e -> e.keyId().startsWith("observed_cloud|")).findFirst().orElseThrow().keyId();
        h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level,source,cap,key,cutter), "Failed to cut original");
        String frozen = "";
        for (int i = 0; i < cutter.getInventory().getContainerSize(); i++) {
            var item = cutter.getInventory().getItem(i);
            if (item.getItem() instanceof JsonTraitPaperItem && item.hasTag()) {
                String skill = item.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
                if (skill.startsWith("observed_cloud|")) frozen = skill;
            }
        }
        h.assertTrue(!frozen.isEmpty() && !frozen.equals(key), "Paper is missing the frozen recipe");
        cloud.discard();
        var duplicate = create(level,source);
        duplicate.setRadius(4.5f);
        h.assertTrue(!level.addFreshEntity(duplicate), "Varying radius bypassed the cut");
        duplicate.discard();
        var different = create(level,source);
        different.setPotion(Potions.POISON);
        h.assertTrue(level.addFreshEntity(different), "Different cloud formula was silenced");
        different.discard();
        var uncut = create(level,other);
        h.assertTrue(level.addFreshEntity(uncut), "Another sheep's cloud was blocked");
        uncut.discard();
        source.discard();
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,recipient,victim,frozen), "Transferred cast failed");
        var replay = level.getEntitiesOfClass(AreaEffectCloud.class,victim.getBoundingBox().inflate(1),
                c -> c.getOwner() == recipient).stream().findFirst().orElseThrow();
        h.assertTrue(VanillaAndForgeCloud.isReplay(replay) && VanillaAndForgeCloud.firstSample(recipient).isEmpty(),
                "Replay was captured recursively");
        h.assertTrue(replay.position().distanceToSqr(victim.position()) < .01 && replay.getDuration()==270
                        && replay.getWaitTime()==5 && replay.getDurationOnUse()==-4 && replay.getRadius()==2.75f
                        && replay.getRadiusOnUse()==-.2f && replay.getRadiusPerTick()==-.005f
                        && ((AreaCloudAccess)replay).abovethememe$repeatDelay()==15,
                "Cloud position, geometry or timing changed");
        h.assertTrue(replay.getColor()==0x285F60 && replay.getPotion()==Potions.SLOWNESS
                && replay.getParticle().getType()==ForgeRegistries.PARTICLE_TYPES.getValue(SPORES), "Appearance changed");
        var corrosion = ForgeRegistries.MOB_EFFECTS.getValue(CORROSION);
        recipient.setPos(victim.position());
        for (int i = 0; i < 4; i++) level.tickNonPassenger(replay);
        h.assertTrue(!victim.hasEffect(corrosion), "Wait time was skipped");
        level.tickNonPassenger(replay);
        var first = victim.getEffect(corrosion);
        var slow = victim.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        h.assertTrue(first != null && first.getDuration()==111 && first.getAmplifier()==1 && slow != null
                        && slow.getDuration()==Potions.SLOWNESS.getEffects().get(0).getDuration()/4
                        && !recipient.hasEffect(corrosion), "Wrong Forge or vanilla duration, potency or self protection");
        victim.removeEffect(corrosion);
        for (int i = 0; i < 14; i++) level.tickNonPassenger(replay);
        h.assertTrue(!victim.hasEffect(corrosion), "Cloud ignored its reapplication delay");
        level.tickNonPassenger(replay);
        h.assertTrue(victim.hasEffect(corrosion), "Forge effect was never reapplied");
        AboveTheMemeMod.LOGGER.info("KNIFE_CLOUD_TRANSFER effect={} particle={} delay=15 sourceRemoved=true",CORROSION,SPORES);
        replay.discard();
        other.discard();
        victim.discard();
        recipient.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_cloud", timeoutTicks = 80)
    public static void playerCloudKeepsParameterizedParticleAndOriginalRadius(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> playerCloudKeepsParameterizedParticleAndOriginalRadiusReady(h));
    }

    private static void playerCloudKeepsParameterizedParticleAndOriginalRadiusReady(GameTestHelper h) {
        var level = h.getLevel();
        var source = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CloudSource"));
        var recipient = h.spawnWithNoFreeWill(EntityType.CHICKEN, 5, 2, 6);
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 9, 2, 6);
        source.moveTo(recipient.getX()-4,recipient.getY(),recipient.getZ());
        var first = create(level,source);
        var rgb = new Vector3f(.1f,.55f,.86f);
        first.setParticle(new DustParticleOptions(rgb, 1.35f));
        h.assertTrue(level.addFreshEntity(first), "Cannot launch player cloud");
        String frozen = VanillaAndForgeCloud.firstSample(source);
        h.assertTrue(!frozen.isEmpty(), "Player cloud was not captured");
        first.discard();
        var later = create(level,source);
        later.setRadius(5);
        h.assertTrue(level.addFreshEntity(later), "Cannot launch revised cloud");
        h.assertTrue(!frozen.equals(VanillaAndForgeCloud.firstSample(source)), "Later measurement did not change");
        later.discard();
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,recipient,victim,frozen), "Cannot replay frozen copy");
        var cloud = level.getEntitiesOfClass(AreaEffectCloud.class,victim.getBoundingBox().inflate(1),
                c -> c.getOwner()==recipient).stream().findFirst().orElseThrow();
        h.assertTrue(cloud.getRadius()==2.75f && cloud.getParticle() instanceof DustParticleOptions dust
                && dust.getColor().equals(rgb) && dust.getScale()==1.35f, "A later cast mutated a saved particle or radius");
        AboveTheMemeMod.LOGGER.info("KNIFE_CLOUD_PLAYER radius={} particle=custom_dust", cloud.getRadius());
        cloud.discard();
        victim.discard();
        recipient.discard();
        h.succeed();
    }
}

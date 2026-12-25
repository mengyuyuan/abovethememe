package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCombatMemoryGameTest {
    private static ServerPlayer tester(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "KnifeMemoryQA"));
        var start = h.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0f, 0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return player;
    }

    private static ItemStack paper(ServerPlayer player, String keyField, String prefix) {
        for (int i = 0; i < player.getInventory().getContainerSize(); ++i) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof JsonTraitPaperItem && stack.hasTag()
                    && stack.getTag().getString(keyField).startsWith(prefix)) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Exercise the foreign mod's own attack, not a mock observation or a hand-written spec. */
    @GameTest(template = "arena", batch = "knife_real_transfer", timeoutTicks = 100)
    public static void realSpitterToPlayerAndItem(GameTestHelper h) {
        var level = h.getLevel();
        var mobType = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse("spore:spitter"));
        var caster = tester(h);
        Mob victim = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 14);
        try {
            for (int mode = 0; mode < 2; ++mode) {
                var source = (Mob) mobType.create(level);
                var spawn = h.absolutePos(new BlockPos(5, 2, 5));
                source.moveTo(spawn.getX()+.5, spawn.getY(), spawn.getZ()+.5, 0, 0);
                source.setNoAi(true);
                h.assertTrue(level.addFreshEntity(source), "Spore spitter must spawn");
                var box = source.getBoundingBox().inflate(12);
                try {
                    ((RangedAttackMob)source).performRangedAttack(victim, 1f);
                    var original = level.getEntitiesOfClass(Projectile.class,box,q -> q.getOwner()==source);
                    h.assertTrue(!original.isEmpty(), "Spore must fire an owned shot");
                    var kind = original.get(0).getType();
                    var id = ForgeRegistries.ENTITY_TYPES.getKey(kind);
                    h.assertTrue(id != null && id.getNamespace().equals("spore"), "Must originate from Spore");
                    double speed = original.get(0).getDeltaMovement().length();
                    long count = original.stream().filter(q -> q.getType()==kind).count();
                    original.forEach(Projectile::discard);
                    var cap = SeveredCapabilityProvider.get(source).orElseThrow();
                    String prefix = "observed_volley|" + id;
                    var entry = DynamicModBehaviorSniffer.collectObservedEntries(source, cap).stream()
                            .filter(e -> e.keyId().startsWith(prefix + "|")).findFirst()
                            .orElseThrow(() -> new AssertionError("Missing observed skill " + id));
                    h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level,source,cap,entry.keyId(),caster),
                            "Extraction must issue a paper from a real attack");
                    ((RangedAttackMob)source).performRangedAttack(victim, 1f);
                    h.assertTrue(level.getEntitiesOfClass(Projectile.class,box,
                            q -> q.getOwner()==source && q.getType()==kind).isEmpty(),"Source retained removed shot");
                    ItemStack sample = paper(caster,JsonTraitPaperItem.TAG_KEY_ID,prefix+";");
                    h.assertTrue(!sample.isEmpty(),"Missing skill paper");
                    String spec = sample.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
                    ServerPlayer recipient = tester(h);
                    recipient.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    if (mode == 0) {
                        h.assertTrue(sample.interactLivingEntity(caster, recipient, InteractionHand.MAIN_HAND).consumesAction(),
                                "Skill paper should attach to a second player");
                        h.assertTrue(SeveredCapabilityProvider.get(recipient).orElseThrow().getBorrowedActiveSkills().contains(spec),
                                "Recipient must learn the exact captured formation without any held item");
                    } else {
                        // Food activates this volley when eaten. Use an ordinary non-food host for the held selector.
                        ItemStack host = new ItemStack(Items.STICK);
                        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,sample),"Ordinary stick rejected");
                        recipient.getInventory().setItem(12,ItemStack.of(host.save(new CompoundTag())));
                        h.assertTrue(!NativeMobMechanicEngine.collectAllAvailableActiveSkills(recipient).contains(spec),
                                "Carrying in the backpack must not activate the graft");
                        recipient.setItemInHand(InteractionHand.OFF_HAND,recipient.getInventory().removeItemNoUpdate(12));
                    }
                    h.assertTrue(NativeMobMechanicEngine.collectAllAvailableActiveSkills(recipient).contains(spec),
                            "The real active-skill selector must expose the skill");
                    NativeMobMechanicEngine.castActiveSkill(recipient,false);
                    var replay = level.getEntitiesOfClass(Projectile.class,box,
                            q -> q.getOwner()==recipient && q.getType()==kind);
                    h.assertTrue(replay.size()==count,"Replay must create identical registered shots with the new owner");
                    h.assertTrue(Math.abs(replay.get(0).getDeltaMovement().length()-speed)<.04,"Speed changed");
                    AboveTheMemeMod.LOGGER.info("KNIFE_TRANSFER source=spore:spitter skill={} holder={} count={} speed={} replay={} originalBlocked=true",
                            id,mode==0?"player":"offhand_stick",count,speed,replay.get(0).getDeltaMovement().length());
                    replay.forEach(Projectile::discard);
                    recipient.getInventory().clearContent();
                    sample.setCount(0);
                } finally {
                    level.getEntitiesOfClass(Projectile.class,box,q -> q.getOwner()==source).forEach(Projectile::discard);
                    source.discard();
                }
            }
            h.succeed();
        } finally {
            caster.getInventory().clearContent();
            victim.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_observation", timeoutTicks = 80)
    public static void knifeVolleySurvivesPaperAndGraft(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runScenario(h));
    }

    private static void runScenario(GameTestHelper h) {
        var level = h.getLevel();
        var player = tester(h);
        Mob shooter = h.spawnWithNoFreeWill(EntityType.FOX, 4, 2, 5);
        for (double x : new double[]{-0.5, 0, 0.5}) {
            Arrow arrow = new Arrow(level, shooter);
            arrow.setDeltaMovement(x, 0, 1.5);
            h.assertTrue(level.addFreshEntity(arrow), "Original arrow must be accepted");
            arrow.discard();
        }
        var cap = SeveredCapabilityProvider.get(shooter).orElseThrow();
        var entry = DynamicModBehaviorSniffer.collectObservedEntries(shooter, cap).stream()
                .filter(e -> e.keyId().startsWith("observed_volley|minecraft:arrow|")).findFirst().orElseThrow();
        String frozen = DynamicModBehaviorSniffer.observedVolley(shooter);
        h.assertTrue(!frozen.isBlank() && frozen.length() < 240, "Volley must fit the paper and self-sever packet");
        h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, shooter, cap, entry.keyId(), player),
                "Must extract a server-side snapshot");
        h.assertTrue(!ModMechanicInspector.severNativeActiveSkill(level, shooter, cap, entry.keyId(), player),
                "Cannot harvest the same source twice");
        h.assertTrue(!ModMechanicInspector.severNativeActiveSkill(level, shooter, cap, "mod_proj|minecraft:arrow|old", player)
                        && DynamicModBehaviorSniffer.observedVolley(shooter).isEmpty(),
                "An old-style projectile alias must not duplicate a measured burst");
        shooter.getPersistentData().putLong("abovethememe:mob_skill_cd", level.getGameTime() + 60);
        Arrow denied = new Arrow(level, shooter);
        denied.setDeltaMovement(0, 0, 1.5);
        h.assertTrue(!level.addFreshEntity(denied), "Observation cooldown must not restore the exact severed attack");
        shooter.getPersistentData().remove("abovethememe:mob_skill_cd");
        Snowball retained = new Snowball(level, shooter);
        retained.setDeltaMovement(0, 0, 1.25);
        h.assertTrue(level.addFreshEntity(retained), "Unrelated projectile must remain usable");
        retained.discard();
        ItemStack sample = paper(player, JsonTraitPaperItem.TAG_KEY_ID, "observed_volley|");
        ItemStack host = new ItemStack(Items.STICK);
        h.assertTrue(!sample.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(host, sample), "Expected graftable volley paper");
        var debuff = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.fromNamespaceAndPath("minecraft", "weakness"), 1, 260, "sample");
        var buff = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.fromNamespaceAndPath("minecraft", "speed"), 2, 240, "sample");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, debuff)
                        && ConceptItemGrafting.graftTraitOntoItem(host, buff), "The volley host should accept effect grafts");
        host = ItemStack.of(host.save(new CompoundTag()));
        h.assertTrue(ConceptItemGrafting.getGraftedActiveSkills(host).contains(frozen), "Paper must keep the measured formation");
        player.setItemInHand(InteractionHand.MAIN_HAND, host);
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, frozen), "Player volley failed");
        var shots = level.getEntitiesOfClass(Arrow.class, player.getBoundingBox().inflate(3),
                a -> a.getOwner() == player);
        h.assertTrue(shots.size() == 3, "Expected 3 replayed arrows, got " + shots.size());
        var blocked = new ProjectileImpactEvent(shots.get(0), new EntityHitResult(player));
        MinecraftForge.EVENT_BUS.post(blocked);
        h.assertTrue(blocked.getImpactResult() == ProjectileImpactEvent.ImpactResult.SKIP_ENTITY
                        && !player.hasEffect(MobEffects.WEAKNESS), "A replay must skip its owner and keep the payload");
        MinecraftForge.EVENT_BUS.post(new ProjectileImpactEvent(shots.get(0), new EntityHitResult(shooter)));
        h.assertTrue(shooter.hasEffect(MobEffects.WEAKNESS) && shooter.getEffect(MobEffects.WEAKNESS).getAmplifier() == 1
                        && !shooter.hasEffect(MobEffects.MOVEMENT_SPEED) && player.hasEffect(MobEffects.MOVEMENT_SPEED)
                        && player.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier() == 2,
                "Negative grafts must affect the target and beneficial grafts the caster");
        shooter.removeEffect(MobEffects.WEAKNESS);
        MinecraftForge.EVENT_BUS.post(new ProjectileImpactEvent(shots.get(0), new EntityHitResult(shooter)));
        h.assertTrue(!shooter.hasEffect(MobEffects.WEAKNESS), "Each projectile must consume its grafts at most once");
        for (var shot : shots) {
            h.assertTrue(Math.abs(shot.getDeltaMovement().length() - 1.54) < 0.08, "Observed speed must be retained");
            shot.discard();
        }
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level, player, frozen), "Cooldown must survive grafting");
        player.getInventory().clearContent();
        shooter.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_observation", timeoutTicks = 80)
    public static void knifeEffectFromSameSpeciesIsSeverableOnce(GameTestHelper h) {
        var level = h.getLevel();
        var player = tester(h);
        Mob source = h.spawnWithNoFreeWill(EntityType.PARROT, 4, 2, 4);
        Mob peer = h.spawnWithNoFreeWill(EntityType.PARROT, 3, 2, 3);
        Mob victim = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 5);
        victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 137, 2), source);
        peer.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 0), player);
        var cap = SeveredCapabilityProvider.get(peer).orElseThrow();
        var entry = DynamicModBehaviorSniffer.collectObservedEntries(peer, cap).stream()
                .filter(e -> "obs_eff:minecraft:weakness".equals(e.keyId())).findFirst().orElseThrow();
        var request = new SeverTraitRequestPacket(peer.getId(), entry.kind(), entry.traitBit(), entry.keyId(), 0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(player, request);
        ItemStack sample = paper(player, JsonTraitPaperItem.TAG_EFFECT_ID, "minecraft:weakness");
        h.assertTrue(!sample.isEmpty() && sample.getTag().getInt(JsonTraitPaperItem.TAG_EFFECT_AMP) == 2
                && sample.getTag().getInt(JsonTraitPaperItem.TAG_EFFECT_DUR) == 137,
                "Observed effect paper must preserve actual amplifier and duration");
        h.assertTrue(peer.hasEffect(MobEffects.WEAKNESS) && cap.hasSeveredKey(entry.keyId()),
                "A current buff and an observed ability with the same id must remain distinct");
        h.assertTrue(!victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 3), peer)
                        && victim.hasEffect(MobEffects.WEAKNESS) && victim.getEffect(MobEffects.WEAKNESS).getAmplifier() == 2,
                "A severed source must not replace or remove a previous legitimate effect");
        victim.removeEffect(MobEffects.WEAKNESS);
        h.assertTrue(!victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 3), peer)
                        && !victim.hasEffect(MobEffects.WEAKNESS), "Known source must be denied before potion insertion");
        victim.setLastHurtByMob(peer);
        h.assertTrue(victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1), player),
                "An explicit unrelated source must outrank the last attacker");
        sample.setCount(0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(player, request);
        h.assertTrue(paper(player, JsonTraitPaperItem.TAG_EFFECT_ID, "minecraft:weakness").isEmpty(),
                "Species-level memory must not duplicate a severed paper");
        player.getInventory().clearContent();
        source.discard();
        peer.discard();
        victim.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_observation", timeoutTicks = 80)
    public static void knifeReplaysForeignDamageRegistryType(GameTestHelper h) {
        var level = h.getLevel();
        var player = tester(h);
        Mob source = h.spawnWithNoFreeWill(EntityType.PIG, 3, 2, 5);
        Mob victim = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 5);
        Mob recipient = h.spawnWithNoFreeWill(EntityType.COW, 7, 2, 5);
        Mob caster = h.spawnWithNoFreeWill(EntityType.CHICKEN, 6, 2, 5);
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("spore", "acid"));
        var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key);
        DamageSource acid = new DamageSource(type, source);
        h.assertTrue(victim.hurt(acid, 3.5f), "Initial real Spore damage sample failed");
        var cap = SeveredCapabilityProvider.get(source).orElseThrow();
        var entry = DynamicModBehaviorSniffer.collectObservedEntries(source, cap).stream()
                .filter(e -> e.keyId().startsWith("observed_strike|spore:acid|")).findFirst().orElseThrow();
        String brushSample = DynamicModBehaviorSniffer.observedStrike(source);
        h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, source, cap, entry.keyId(), player), "Damage extraction failed");
        h.assertTrue(!recipient.hurt(acid, 3.5f), "Original source must lose this damage type");
        ItemStack sample = paper(player, JsonTraitPaperItem.TAG_KEY_ID, "observed_strike|spore:acid;");
        h.assertTrue(!sample.isEmpty(), "Missing Spore damage paper");
        String skill = sample.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
        h.assertTrue(brushSample.equals(skill) && DynamicModBehaviorSniffer.observedStrike(source).isEmpty(),
                "Brush must sample the same registered skill and respect severance");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpecByMob(level, caster, recipient, skill), "Replaying damage from a mob failed");
        h.assertTrue(recipient.getLastDamageSource() != null && recipient.getLastDamageSource().is(key),
                "Replay must call through Spore's actual damage type");
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpecByMob(level, caster, recipient,
                "observed_strike|spore:acid;99999|invalid"), "Invalid damage must be rejected");
        player.getInventory().clearContent();
        source.discard();
        victim.discard();
        recipient.discard();
        caster.discard();
        h.succeed();
    }
}

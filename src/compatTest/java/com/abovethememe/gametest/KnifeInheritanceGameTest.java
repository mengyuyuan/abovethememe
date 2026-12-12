package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeInheritanceGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "TransferTest"));
        BlockPos start = h.absolutePos(new BlockPos(4, 3, 4));
        player.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0f, 0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return player;
    }

    private static ItemStack paper(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items)
            if (stack.getItem() instanceof JsonTraitPaperItem) return stack;
        return ItemStack.EMPTY;
    }

    @GameTest(template = "arena", batch = "knife_inheritance", timeoutTicks = 80)
    public static void twoDistinctShotsFromOnePlayerToAnother(GameTestHelper h) {
        var sl = h.getLevel();
        var source = player(h);
        var recipient = player(h);
        for (int i = 0; i < 2; i++) {
            Arrow arrow = new Arrow(sl, source);
            arrow.setBaseDamage(4.75 + i);
            arrow.setKnockback(i + 1);
            arrow.setCritArrow(i == 0);
            arrow.setPierceLevel((byte)(i + 1));
            arrow.setSecondsOnFire(4 + i);
            arrow.addEffect(new MobEffectInstance(MobEffects.POISON, 140, i));
            arrow.getPersistentData().putString("not-a-skill", "original private tag");
            arrow.setDeltaMovement(i == 0 ? -.25 : .25, 0, 1.5);
            h.assertTrue(sl.addFreshEntity(arrow), "Player must be able to demonstrate an attack");
            arrow.discard();
        }
        var cap = SeveredCapabilityProvider.get(source).orElseThrow();
        var entry = DynamicModBehaviorSniffer.collectObservedEntries(source, cap).stream()
                .filter(e -> e.keyId().startsWith("observed_volley|minecraft:arrow|")).findFirst().orElseThrow();
        h.assertTrue(DynamicModBehaviorSniffer.observedVolley(recipient).isEmpty(), "Player memory crossed profiles");
        var req = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_SELF, source.getId(),
                BlockPos.ZERO, entry.kind(), entry.traitBit(), entry.keyId(), 0f);
        ConceptKnifeDispatcher.handleTraitSeverRequest(source, req);
        ConceptKnifeDispatcher.handleTraitSeverRequest(source, req);
        ItemStack sample = paper(source);
        h.assertTrue(!sample.isEmpty() && source.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                "Two self-cut requests should yield one paper");
        Arrow denied = new Arrow(sl, source);
        denied.setDeltaMovement(0, 0, 1);
        h.assertTrue(!sl.addFreshEntity(denied), "Player retained the cut attack");
        Snowball separate = new Snowball(sl, source);
        separate.setDeltaMovement(0, 0, 1);
        h.assertTrue(sl.addFreshEntity(separate), "Unrelated player ability was cut");
        separate.discard();
        ItemStack knife = recipient.getMainHandItem();
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(knife, sample), "The knife must accept a combat paper");
        knife = ItemStack.of(knife.save(new CompoundTag()));
        recipient.setItemInHand(InteractionHand.MAIN_HAND, knife);
        h.assertTrue(ItemMechanicInspector.collectItemEntries(knife).stream().anyMatch(e -> e.keyId().equals("ungraft:0")),
                "The knife should allow recovering the graft");
        NativeMobMechanicEngine.castActiveSkill(recipient, false);
        var shots = sl.getEntitiesOfClass(Arrow.class, recipient.getBoundingBox().inflate(6), q -> q.getOwner() == recipient)
                .stream().sorted(Comparator.comparingDouble(Arrow::getBaseDamage)).toList();
        h.assertTrue(shots.size() == 2, "The transferred player burst should have two shots");
        for (int i = 0; i < shots.size(); ++i) {
            var shot = shots.get(i);
            var saved = shot.saveWithoutId(new CompoundTag());
            h.assertTrue(shot.getBaseDamage() == 4.75 + i && shot.getKnockback() == i + 1
                    && shot.isCritArrow() == (i == 0) && shot.getPierceLevel() == i + 1 && shot.isOnFire(),
                    "Independent arrow settings lost " + saved);
            h.assertTrue(saved.getList("CustomPotionEffects", 10).getCompound(0).getInt("Duration") == 140
                    && saved.getList("CustomPotionEffects", 10).getCompound(0).getInt("Amplifier") == i,
                    "Custom effect lost " + saved);
            h.assertTrue(!shot.getPersistentData().contains("not-a-skill") && shot.pickup == AbstractArrow.Pickup.DISALLOWED,
                    "Ownership or pickup data leaked");
            shot.discard();
        }
        h.assertTrue(DynamicModBehaviorSniffer.observedVolley(recipient).isEmpty(), "Replay was itself learned");
        AboveTheMemeMod.LOGGER.info("PLAYER_TRANSFER selfCut=true separated=true distinctShots=2 originalBlocked=true unrelatedSnowball=true replayLearned=false");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_inheritance", timeoutTicks = 80)
    public static void preserveWideHighSpeedFormation(GameTestHelper h) {
        var sl = h.getLevel();
        var source = player(h);
        var receiver = player(h);
        for (int i = -6; i <= 6; ++i) {
            var shot = new Arrow(sl, source);
            shot.setPos(source.getEyePosition().add(i * .125, -.25, .75));
            shot.setDeltaMovement(0, 0, 5.01 + i * .001);
            shot.setBaseDamage(10 + i);
            h.assertTrue(sl.addFreshEntity(shot), "Wide shot rejected");
            shot.discard();
        }
        var frozen = DynamicModBehaviorSniffer.observedVolley(source);
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(sl, receiver, frozen), "Archive lookup failed");
        var burst = sl.getEntitiesOfClass(Arrow.class, receiver.getBoundingBox().inflate(6), s -> s.getOwner() == receiver)
                .stream().sorted(Comparator.comparingDouble(Arrow::getBaseDamage)).toList();
        h.assertTrue(burst.size() == 13, "Compact preview truncated the real formation");
        for (int i = -6; i <= 6; ++i) {
            var shot = burst.get(i + 6);
            h.assertTrue(Math.abs(shot.getDeltaMovement().length() - (5.01 + i * .001)) < 1e-7,
                    "A shot lost speed or order");
            h.assertTrue(shot.position().distanceTo(receiver.getEyePosition().add(i * .125, -.25, .75)) < .001,
                    "Muzzle offset changed " + shot.position().subtract(receiver.getEyePosition()));
            shot.discard();
        }
        AboveTheMemeMod.LOGGER.info("KNIFE_FORMATION count=13 exactSpeed=true relativeMuzzles=true");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_inheritance", timeoutTicks = 80)
    public static void recutBorrowedSkillWithoutLosingItsSettings(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var sl = h.getLevel();
            var player = player(h);
            var source = h.spawnWithNoFreeWill(EntityType.COW, 4, 3, 6);
            h.assertTrue(sl.getEntity(source.getId()) == source, "Borrowed skill target not tracked in its arena");
            var arrow = new Arrow(sl, player);
            arrow.setDeltaMovement(0, 0, 1.4);
            arrow.setBaseDamage(7.25);
            h.assertTrue(sl.addFreshEntity(arrow), "Initial shot missing");
            arrow.discard();
            String ability = DynamicModBehaviorSniffer.observedVolley(player);
            h.assertTrue(ability != null && !ability.isEmpty(), "No usable volley was observed");
            ItemStack grant = JsonTraitPaperItem.createNativeSkillPaper(ability, "QA");
            h.assertTrue(grant.interactLivingEntity(player, source, InteractionHand.MAIN_HAND).consumesAction(), "Cow rejected skill");
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            h.assertTrue(cap.getBorrowedActiveSkills().contains(ability), "Original volley settings not learned");
            var entry = ModMechanicInspector.collectModTraitEntries(source, cap).stream()
                    .filter(e -> e.keyId().startsWith("transfer_skill|")).findFirst().orElseThrow();
            var req = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_ENTITY, source.getId(), BlockPos.ZERO,
                    entry.kind(), entry.traitBit(), entry.keyId(), 0f);
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, req);
            h.assertTrue(!cap.getBorrowedActiveSkills().contains(ability), "First cut did not remove the borrowed skill");
            ItemStack recovered = paper(player);
            h.assertTrue(!recovered.isEmpty() && player.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                    "First cut did not return exactly one paper");
            h.assertTrue(recovered.hasTag() && ability.equals(recovered.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID)),
                    "First cut changed the original volley settings");
            ItemStack saved = recovered.copy();
            ConceptKnifeDispatcher.handleTraitSeverRequest(player, req);
            h.assertTrue(!cap.getBorrowedActiveSkills().contains(ability)
                    && player.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1
                    && ItemStack.matches(saved, paper(player)), "Replaying the stale menu changed or duplicated the paper");
            source.discard();
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_inheritance", timeoutTicks = 80)
    public static void directStrikeCarriesAttributedStatusOnly(GameTestHelper h) {
        var level = h.getLevel();
        var attacker = player(h);
        var victim = h.spawnWithNoFreeWill(EntityType.COW, 5, 3, 5);
        var recipient = h.spawnWithNoFreeWill(EntityType.COW, 7, 3, 5);
        var caster = h.spawnWithNoFreeWill(EntityType.CHICKEN, 6, 3, 5);
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                ResourceLocation.tryParse("spore:acid"));
        var type = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(key);
        h.assertTrue(victim.hurt(new net.minecraft.world.damagesource.DamageSource(type, attacker), 2.375f), "Source hit rejected");
        victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 350, 2, true, false, false), attacker);
        victim.addEffect(new MobEffectInstance(MobEffects.POISON, 70, 1), caster);
        String skill = DynamicModBehaviorSniffer.observedStrike(attacker);
        float before = recipient.getHealth();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpecByMob(level, caster, recipient, skill), "Direct strike failed");
        var effect = recipient.getEffect(MobEffects.WEAKNESS);
        h.assertTrue(effect != null && effect.getDuration() == 350 && effect.getAmplifier() == 2
                        && effect.isAmbient() && !effect.isVisible() && !effect.showIcon() && !recipient.hasEffect(MobEffects.POISON),
                "Missing or unowned attached effect");
        h.assertTrue(Math.abs(before - recipient.getHealth() - 2.375f) < .001,
                "Fractional strength lost " + (before - recipient.getHealth()));
        victim.discard();
        recipient.discard();
        caster.discard();
        h.succeed();
    }

    private static void click(ServerPlayer p, Minecart cart) {
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(p, InteractionHand.MAIN_HAND, cart, Vec3.ZERO));
    }

    @GameTest(template = "arena", batch = "knife_inheritance", timeoutTicks = 80)
    public static void nonlivingCarrierPersistsAndReturnsOnePaper(GameTestHelper h) {
        ServerPlayer p = player(h);
        p.setShiftKeyDown(true);
        Minecart cart = h.spawn(EntityType.MINECART, 4, 3, 5);
        ItemStack buff = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:speed"), 2, -1, "QA");
        p.setItemInHand(InteractionHand.MAIN_HAND, buff);
        click(p, cart);
        h.assertTrue(buff.isEmpty(), "Cart did not accept the paper");
        CompoundTag saved = cart.saveWithoutId(new CompoundTag());
        cart.discard();
        Minecart restored = new Minecart(h.getLevel(), p.getX(), p.getY(), p.getZ() + 1);
        saved.remove("UUID");
        restored.load(saved);
        h.assertTrue(h.getLevel().addFreshEntity(restored), "Restored carrier could not spawn");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click(p, restored);
        var received = p.getEffect(MobEffects.MOVEMENT_SPEED);
        h.assertTrue(received != null && received.isInfiniteDuration() && received.getAmplifier() == 2, "Restored cart failed");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        click(p, restored);
        click(p, restored);
        h.assertTrue(p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1
                && paper(p).getTag().getInt(JsonTraitPaperItem.TAG_EFFECT_DUR) == -1, "Duplicate or altered paper from cart");
        restored.discard();
        h.succeed();
    }
}

package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeVariantGameTest {
    private static ServerPlayer actor(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "VariantQA"));
        var start = h.absolutePos(new BlockPos(5, 3, 5));
        player.moveTo(start.getX() + .5, start.getY(), start.getZ() + .5, 0f, 0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return player;
    }

    private static List<TraitEntry> entries(ServerPlayer owner, String id) {
        return DynamicModBehaviorSniffer.collectObservedEntries(owner, SeveredCapabilityProvider.get(owner).orElseThrow())
                .stream().filter(e -> e.keyId().startsWith("observed_volley|" + id + "|")).toList();
    }

    private static String cut(GameTestHelper h, ServerPlayer owner, TraitEntry entry) {
        var request = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_SELF, owner.getId(), BlockPos.ZERO,
                entry.kind(), entry.traitBit(), entry.keyId(), 0f);
        ConceptKnifeDispatcher.handleTraitSeverRequest(owner, request);
        ConceptKnifeDispatcher.handleTraitSeverRequest(owner, request);
        h.assertTrue(owner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1, "Stale request duplicated a variant");
        ItemStack paper = owner.getInventory().items.stream().filter(s -> s.getItem() instanceof JsonTraitPaperItem)
                .findFirst().orElseThrow();
        String skill = StackData.getTag(StackData.load(StackData.save(paper, new CompoundTag()))).getString(JsonTraitPaperItem.TAG_KEY_ID);
        paper.shrink(1);
        return skill;
    }

    private static boolean throwBottle(ServerPlayer p, ItemStack bottle) {
        p.setItemInHand(InteractionHand.OFF_HAND, bottle.copy());
        p.getOffhandItem().use(p.level(), p, InteractionHand.OFF_HAND);
        var shots = p.level().getEntitiesOfClass(ThrownPotion.class, p.getBoundingBox().inflate(3), x -> x.getOwner() == p);
        shots.forEach(ThrownPotion::discard);
        return shots.size() == 1;
    }

    @GameTest(template = "arena", batch = "knife_variant", timeoutTicks = 90)
    public static void cutOnePotionWithoutBlockingOtherDoses(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runCutOnePotionWithoutBlockingOtherDoses(h));
    }

    private static void runCutOnePotionWithoutBlockingOtherDoses(GameTestHelper h) {
        var source = actor(h);
        var learner = actor(h);
        ItemStack poison = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.POISON);
        ItemStack slow = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.SLOWNESS);
        ItemStack lingering = PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION), Potions.POISON);
        h.assertTrue(throwBottle(source, poison) && throwBottle(source, slow) && throwBottle(source, lingering),
                "Source could not fire the three original potions");
        List<TraitEntry> variants = entries(source, "minecraft:potion");
        h.assertTrue(variants.size() == 3, "One shared projectile collapsed different recipes " + variants);
        var entry = variants.stream().filter(e -> e.detail().contains("minecraft:slowness")).findFirst().orElseThrow();
        String skill = cut(h, source, entry);
        h.assertTrue(!throwBottle(source, slow), "Cut dose still active");
        h.assertTrue(throwBottle(source, poison) && throwBottle(source, lingering), "Unrelated potion blocked");
        h.assertTrue(entries(source, "minecraft:potion").stream().filter(TraitEntry::severed).count() == 1,
                "Menu must identify only the exact cut dose");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(), learner, skill), "Transferred potion failed");
        var shot = h.getLevel().getEntitiesOfClass(ThrownPotion.class, learner.getBoundingBox().inflate(3),
                e -> e.getOwner() == learner).stream().findFirst().orElseThrow();
        h.assertTrue(PotionUtils.getPotion(shot.getItem()) == Potions.SLOWNESS.value() && shot.getItem().is(Items.SPLASH_POTION),
                "Wrong bottle after native replay");
        shot.discard();
        AboveTheMemeMod.LOGGER.info("KNIFE_VARIANTS sameTick=3 cut=splash_slowness preserved=splash_poison,lingering_poison");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_variant", timeoutTicks = 90)
    public static void customPotionWithoutVanillaBaseTransfersTheHit(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runCustomPotionWithoutVanillaBaseTransfersTheHit(h));
    }

    private static void runCustomPotionWithoutVanillaBaseTransfersTheHit(GameTestHelper h) {
        var source = actor(h);
        var learner = actor(h);
        var bottle = new ItemStack(Items.SPLASH_POTION);
        PotionUtils.setCustomEffects(bottle, List.of(new MobEffectInstance(MobEffects.WEAKNESS, 455, 2),
                new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 320, 3)));
        PotionUtils.setColor(bottle, 0x204060);
        StackData.getOrCreateTag(bottle).putString("private", "do not copy");
        h.assertTrue(throwBottle(source, bottle), "Custom bottle not accepted");
        var entry = entries(source, "minecraft:potion").get(0);
        String skill = cut(h, source, entry);
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(), learner, skill), "Custom bottle replay failed");
        var shot = h.getLevel().getEntitiesOfClass(ThrownPotion.class, learner.getBoundingBox().inflate(4),
                e -> e.getOwner() == learner).stream().findFirst().orElseThrow();
        var stack = shot.getItem();
        h.assertTrue(PotionUtils.getCustomEffects(stack).size() == 2 && PotionUtils.contents(stack).customColor().orElse(-1) == 0x204060
                && (!StackData.hasTag(stack) || !StackData.getTag(stack).contains("private")), "Lost dosage, color or copied unintended fields " + StackData.getTag(stack));
        var target = h.spawnWithNoFreeWill(EntityType.COW, 6, 3, 5);
        // Start outside the collision box. A ray starting inside a cow can miss its entry face.
        var contact = shot.position().add(shot.getDeltaMovement().scale(4.2)).add(0, -.3, 0);
        target.setPos(contact.x, contact.y - .65, contact.z);
        for (int i = 0; i < 8 && !shot.isRemoved(); i++) shot.tick();
        h.assertTrue(shot.isRemoved(), "Bottle did not impact " + shot.position() + " vs " + target.position());
        var weakness = target.getEffect(MobEffects.WEAKNESS);
        var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        h.assertTrue(weakness != null && weakness.getAmplifier() == 2 && weakness.getDuration() == 455
                && slow != null && slow.getAmplifier() == 3 && slow.getDuration() == 320,
                "Original splash did not deliver both statuses " + target.getActiveEffects());
        AboveTheMemeMod.LOGGER.info("KNIFE_CUSTOM_POTION weaknessTicks=455 slowTicks=320 customColor=true hit=true");
        target.discard();
        h.succeed();
    }

    private static boolean shootItem(ServerPlayer source, boolean crossbow) {
        ItemStack item = new ItemStack(crossbow ? Items.CROSSBOW : Items.BOW);
        ItemStack ammo = new ItemStack(Items.ARROW);
        source.setItemInHand(InteractionHand.OFF_HAND, item);
        if (crossbow) {
            var loaded = new net.minecraft.nbt.ListTag();
            loaded.add(StackData.save(ammo, new CompoundTag()));
            StackData.getOrCreateTag(item).put("ChargedProjectiles", loaded);
            item.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,net.minecraft.world.item.component.ChargedProjectiles.of(ammo));
            item.use(source.level(), source, InteractionHand.OFF_HAND);
        } else {
            source.getInventory().setItem(15, ammo);
            item.releaseUsing(source.level(), source, item.getUseDuration(null) - 20);
        }
        var shots = source.level().getEntitiesOfClass(Arrow.class, source.getBoundingBox().inflate(4), x -> x.getOwner() == source);
        shots.forEach(Arrow::discard);
        return shots.size() == 1;
    }

    @GameTest(template = "arena", batch = "knife_variant", timeoutTicks = 90)
    public static void offhandItemCallbackDistinguishesTwoArrowSkills(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runOffhandItemCallbackDistinguishesTwoArrowSkills(h));
    }

    private static void runOffhandItemCallbackDistinguishesTwoArrowSkills(GameTestHelper h) {
        var source = actor(h);
        h.assertTrue(shootItem(source, false), "Bow failed to fire");
        var bow = entries(source, "minecraft:arrow").get(0);
        h.assertTrue(shootItem(source, true), "Crossbow failed to fire");
        h.assertTrue(entries(source, "minecraft:arrow").size() == 2, "Real offhand callback types were merged");
        String skill = cut(h, source, bow);
        h.assertTrue(!shootItem(source, false) && shootItem(source, true), "Cut did not distinguish the source stack");
        var recipient = actor(h);
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(), recipient, skill), "Bow technique not usable");
        var copied = recipient.level().getEntitiesOfClass(Arrow.class, recipient.getBoundingBox().inflate(4), x -> x.getOwner() == recipient);
        h.assertTrue(copied.size() == 1 && !copied.get(0).shotFromCrossbow(), "Wrong transferred item callback");
        copied.forEach(Arrow::discard);
        AboveTheMemeMod.LOGGER.info("KNIFE_ITEM_VARIANT registry=minecraft:arrow bowCut=true crossbowAvailable=true");
        h.succeed();
    }

    private static boolean shoot(ServerPlayer source, String type) {
        var shot = new Arrow(source.level(), source,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null);
        shot.getPersistentData().putString("testmod:spell_id", type);
        shot.getPersistentData().putString("testmod:owner", "must_not_transfer");
        shot.setDeltaMovement(0, 0, 1.7);
        boolean added = source.level().addFreshEntity(shot);
        if (added) shot.discard();
        return added;
    }

    @GameTest(template = "arena", batch = "knife_variant", timeoutTicks = 90)
    public static void forgeSpellIdentitySurvivesWithoutCopyingTheOwner(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runForgeSpellIdentitySurvivesWithoutCopyingTheOwner(h));
    }

    private static void runForgeSpellIdentitySurvivesWithoutCopyingTheOwner(GameTestHelper h) {
        var source = actor(h);
        var learner = actor(h);
        h.assertTrue(shoot(source, "testmod:sun") && shoot(source, "testmod:moon"), "Initial casts failed");
        var variants = entries(source, "minecraft:arrow");
        h.assertTrue(variants.size() == 2, "Different Forge spell metadata must remain separate");
        var entry = variants.stream().filter(e -> e.title().contains("moon")).findFirst().orElseThrow();
        String skill = cut(h, source, entry);
        h.assertTrue(shoot(source, "testmod:sun") && !shoot(source, "testmod:moon"), "Wrong ability suppressed");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(), learner, skill), "Spell replay failed");
        var shot = h.getLevel().getEntitiesOfClass(Arrow.class, learner.getBoundingBox().inflate(4), e -> e.getOwner() == learner)
                .stream().findFirst().orElseThrow();
        h.assertTrue("testmod:moon".equals(shot.getPersistentData().getString("testmod:spell_id"))
                && !shot.getPersistentData().contains("testmod:owner"), "Crossed spell or ownership data");
        shot.discard();
        h.succeed();
    }
}

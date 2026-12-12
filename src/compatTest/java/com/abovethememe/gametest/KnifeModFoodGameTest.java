package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeModFoodGameTest {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    /** FakePlayer skips its normal tick. Advance the vanilla use loop including Forge Finish instead. */
    private static final class Taster extends FakePlayer {
        Taster(GameTestHelper h) {
            super(h.getLevel(), new GameProfile(UUID.randomUUID(), "ModFoodQA"));
            var eye = h.absolutePos(new BlockPos(5, 3, 4));
            moveTo(eye.getX() + .5, eye.getY(), eye.getZ() + .5, 0, 0);
            getAbilities().instabuild = false;
            getAbilities().mayBuild = true;
            getFoodData().setFoodLevel(10);
        }

        void begin(GameTestHelper h, UseAnim anim, int duration) {
            var stack = getItemInHand(HAND);
            var action = gameMode.useItem(this, h.getLevel(), stack, HAND);
            h.assertTrue(action.consumesAction() && isUsingItem() && getUseItem().getUseAnimation() == anim
                            && getUseItemRemainingTicks() == duration, "Native food animation or use duration changed");
        }

        void advance(int ticks) {
            for (int i = 0; i < ticks && isUsingItem(); ++i) updateUsingItem(getUseItem());
        }
    }

    private static Item item(GameTestHelper h, String id) {
        var type = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        h.assertTrue(type != null && type != Items.AIR, "Missing mod item " + id);
        return type;
    }

    private static void graft(GameTestHelper h, ItemStack stack, MobEffect type, int ticks, int amplifier) {
        var dose = new MobEffectInstance(type, ticks, amplifier, true, false, false);
        var sheet = JsonTraitPaperItem.createEffectTraitPaper(ForgeRegistries.MOB_EFFECTS.getKey(type), dose, "Food QA");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stack, sheet), "Rejected food graft " + type);
    }

    private static boolean poisoned(LivingEntity entity) {
        var dose = entity.getEffect(MobEffects.POISON);
        return dose != null && dose.getDuration() == 171 && dose.getAmplifier() == 1
                && dose.isAmbient() && !dose.isVisible() && !dose.showIcon();
    }

    @GameTest(template = "arena", batch = "knife_mod_food", timeoutTicks = 60)
    public static void ambrosiaRetainsItsNativeMealBuffsAndBowl(GameTestHelper h) {
        var player = new Taster(h);
        var ambrosia = new ItemStack(item(h, "iceandfire:ambrosia"));
        h.assertTrue(ambrosia.getFoodProperties(player).getEffects().isEmpty(),
                "Fixture must use Ice and Fire's onFoodEaten override for its four buffs");
        graft(h, ambrosia, MobEffects.POISON, 171, 1);
        player.setItemInHand(HAND, ambrosia);
        var result = ambrosia.finishUsingItem(h.getLevel(), player);
        h.assertTrue(result.is(Items.BOWL) && result.getCount() == 1 && ambrosia.isEmpty()
                        && player.getInventory().countItem(Items.BOWL) == 0 && player.getFoodData().getFoodLevel() == 15,
                "Direct finish lost the bowl, added a second bowl, or changed the original nutrition");
        for (var type : new MobEffect[]{MobEffects.DAMAGE_BOOST, MobEffects.ABSORPTION, MobEffects.JUMP, MobEffects.LUCK}) {
            var effect = player.getEffect(type);
            h.assertTrue(effect != null && effect.getDuration() == 3600 && effect.getAmplifier() == 2,
                    "Missing Ice and Fire Ambrosia effect " + type);
        }
        h.assertTrue(poisoned(player), "Ambrosia's native effects replaced the grafted poison");
        AboveTheMemeMod.LOGGER.info("KNIFE_MOD_FOOD iceandfire:ambrosia nativeBuffs=4 poison=171/1 bowl=1");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_mod_food", timeoutTicks = 60)
    public static void experienceFlaskHonorsInterruptionAndBothContainerPaths(GameTestHelper h) {
        var player = new Taster(h);
        var empty = item(h, "phayriosisreborn:empty_flask");
        var drink = new ItemStack(item(h, "phayriosisreborn:flask_of_experience"), 2);
        graft(h, drink, MobEffects.POISON, 171, 1);
        graft(h, drink, MobEffects.HEAL, 1, 0);
        player.setHealth(6);
        player.setItemInHand(HAND, drink);
        player.begin(h, UseAnim.DRINK, 16);
        player.advance(15);
        player.releaseUsingItem();
        h.assertTrue(!player.isUsingItem() && player.getMainHandItem().getCount() == 2
                        && player.experienceLevel == 0 && player.getHealth() == 6 && !player.hasEffect(MobEffects.POISON)
                        && player.getInventory().countItem(empty) == 0, "Interrupted drink changed inventory, XP or effects");
        for (int i = 1; i <= 2; ++i) {
            player.begin(h, UseAnim.DRINK, 16);
            player.advance(16);
            h.assertTrue(!player.isUsingItem() && player.experienceLevel == 3 * i
                            && player.getInventory().countItem(empty) == i && player.getFoodData().getFoodLevel() == 10,
                    "A zero-nutrition XP drink must award three levels and exactly one empty flask per use");
            h.assertTrue(poisoned(player) && player.getHealth() == 6 + 4 * i,
                    "Finish and eat hooks lost or doubled instant healing on use " + i);
            player.removeEffect(MobEffects.POISON);
        }
        h.assertTrue(player.getMainHandItem().is(empty), "Last flask must replace the held stack with its container");
        AboveTheMemeMod.LOGGER.info("KNIFE_MOD_FOOD phayriosisreborn:flask_of_experience drink=16 interrupted=0 xp=6 containers=2 heal=8");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_mod_food", timeoutTicks = 60)
    public static void severedExperienceFlaskPoursOnceFromAStick(GameTestHelper h) {
        var player = new Taster(h);
        String id = "phayriosisreborn:flask_of_experience";
        var original = new ItemStack(item(h, id));
        var empty = item(h, "phayriosisreborn:empty_flask");
        var entry = ItemMechanicInspector.collectItemEntries(original).stream()
                .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && e.keyId().equals("item_power:" + id) && !e.severed())
                .findFirst().orElseThrow(() -> new AssertionError("XP flask has no item_power entry"));
        var power = ItemMechanicInspector.severItemTrait(original, entry.kind(), entry.traitBit(), entry.keyId());
        h.assertTrue(!power.isEmpty() && ItemMechanicInspector.isSpecialSevered(original)
                        && ItemMechanicInspector.severItemTrait(original, entry.kind(), entry.traitBit(), entry.keyId()).isEmpty(),
                "XP flask must yield a single copy of the real callback");
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, power) && ConceptItemGrafting.hasGraftedItemPower(stick)
                        && !ConceptItemGrafting.hasGraftedFood(stick), "Stick must use the item power, not nutrition");
        graft(h, stick, MobEffects.POISON, 171, 1);
        // Instant healing II distinguishes one dose from duplicate callbacks with identical durations.
        graft(h, stick, MobEffects.HEAL, 1, 1);
        player.setHealth(6);
        player.setItemInHand(HAND, stick);
        player.begin(h, UseAnim.DRINK, 16);
        player.advance(15);
        h.assertTrue(player.isUsingItem() && player.experienceLevel == 0 && player.getHealth() == 6
                        && !player.hasEffect(MobEffects.POISON) && player.getInventory().countItem(empty) == 0,
                "The borrowed drink fired before the last tick");
        player.advance(1);
        h.assertTrue(!player.isUsingItem() && player.getMainHandItem().is(Items.STICK)
                        && player.getInventory().countItem(Items.STICK) == 1 && player.getInventory().countItem(empty) == 1
                        && player.experienceLevel == 3 && player.getFoodData().getFoodLevel() == 10,
                "The borrowed flask must return one container, preserve the stick and award three levels");
        h.assertTrue(poisoned(player) && player.getHealth() == 14,
                "The borrowed drink must deliver both stick effects exactly once");
        var spent = player.getMainHandItem();
        h.assertTrue(!ConceptItemGrafting.hasGraftedItemPower(spent)
                        && ConceptItemGrafting.getGraftedEffectSpecs(spent).size() == 2,
                "Consumption must remove only the flask power, leaving the stick's effects");
        player.removeEffect(MobEffects.POISON);
        player.getCooldowns().removeCooldown(original.getItem());
        player.getCooldowns().removeCooldown(Items.STICK);
        player.gameMode.useItem(player, h.getLevel(), spent, HAND);
        player.advance(16);
        h.assertTrue(!player.isUsingItem() && !player.hasEffect(MobEffects.POISON) && player.getHealth() == 14
                        && player.experienceLevel == 3 && player.getInventory().countItem(empty) == 1,
                "A spent item power produced another drink after cooldown");
        AboveTheMemeMod.LOGGER.info("KNIFE_MOD_FOOD item_power:flask_of_experience stick=1 xp=3 containers=1 poison=171/1 heal=8 spent=true");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_mod_food", timeoutTicks = 60)
    public static void alexsMobsRainbowJellyKeepsTheCustomFinishPath(GameTestHelper h) {
        var player = new Taster(h);
        var jelly = new ItemStack(item(h, "alexsmobs:rainbow_jelly"));
        graft(h, jelly, MobEffects.POISON, 171, 1);
        player.setItemInHand(HAND, jelly);
        try {
            // This item skips Item.finishUsingItem, sets a Citadel property and calls LivingEntity.eat directly.
            var rainbow = Class.forName("com.github.alexthe666.alexsmobs.entity.util.RainbowUtil");
            var getter = rainbow.getMethod("getRainbowType", LivingEntity.class);
            int expected = (int) rainbow.getMethod("getRainbowTypeFromStack", ItemStack.class).invoke(null, jelly);
            h.assertTrue(expected > 0 && (int) getter.invoke(null, player) == 0, "Jelly fixture already has a rainbow type");
            player.begin(h, UseAnim.EAT, 64);
            player.advance(64);
            h.assertTrue((int) getter.invoke(null, player) == expected && player.getFoodData().getFoodLevel() == 11
                            && player.getMainHandItem().isEmpty() && poisoned(player),
                    "Replacing the custom finish dropped the rainbow type, meal, consumption or poison");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot inspect the Alex's Mobs rainbow property", error);
        }
        AboveTheMemeMod.LOGGER.info("KNIFE_MOD_FOOD alexsmobs:rainbow_jelly finish=64 rainbow=true poison=171/1");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_mod_food", timeoutTicks = 80)
    public static void poisonedWheatAffectsOnlyTheAnimalThatActuallyAte(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = new Taster(h);
            var wheat = new ItemStack(Items.WHEAT, 2);
            graft(h, wheat, MobEffects.POISON, 171, 1);
            player.setItemInHand(HAND, wheat);
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 5, 3, 5);
            var sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, 6, 3, 5);
            try {
                cow.setAge(0);
                sheep.setAge(0);
                h.assertTrue(player.interactOn(cow, HAND).consumesAction() && cow.isInLove() && wheat.getCount() == 1
                                && poisoned(cow) && !sheep.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.POISON),
                        "Feeding the cow should transfer exactly one wheat dose to the cow alone");
                cow.removeEffect(MobEffects.POISON);
                player.interactOn(cow, HAND);
                h.assertTrue(wheat.getCount() == 1 && !cow.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.POISON),
                        "An adult already in love cannot consume another wheat or receive another dose");
                h.assertTrue(player.interactOn(sheep, HAND).consumesAction() && sheep.isInLove() && player.getMainHandItem().isEmpty()
                                && poisoned(sheep) && !cow.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.POISON),
                        "Feeding the final wheat lost its effect or applied it to the wrong entity");
                AboveTheMemeMod.LOGGER.info("KNIFE_MOD_FOOD wheat cow=1 refused=0 sheep=1 player=0");
                h.succeed();
            } finally {
                cow.discard();
                sheep.discard();
            }
        });
    }
}

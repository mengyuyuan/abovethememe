package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.DeathMeal;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeDeathMealGameTest {
    private record Capture(ServerPlayer maker, Pig source, ItemStack sheet) {
        void trigger(GameTestHelper h) {
            source.hurt(maker.damageSources().playerAttack(maker), 100);
            h.assertTrue(source.isAlive() && source.getHealth() == 1, "Lethal hit did not stop in the donor");
        }

        void checkTransfer(GameTestHelper h, ItemStack food) {
            h.assertTrue(sheet.isEmpty() && DeathMeal.has(food) && food.getCount() == 1
                            && maker.isAlive() && source.isAlive() && source.getHealth() == 1
                            && ConceptRules.entries(ConceptRules.entity(maker, source)).stream()
                                .anyMatch(e -> e.keyId().equals("process:death")),
                    "Successful transfer must free the donor and consume one continuation");
        }
    }

    private static Capture arm(GameTestHelper h) {
        var maker = actor(h);
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, 6, 2, 4);
        return new Capture(maker, pig, take(h, ConceptRules.entity(maker, pig), "process:death"));
    }

    private static ItemStack prepare(GameTestHelper h, Capture c, ItemStack food) {
        c.trigger(h);
        c.maker.getInventory().setItem(11, food);
        var menu = c.maker.inventoryMenu;
        menu.setCarried(c.sheet);
        menu.clicked(11, 1, ClickType.PICKUP, c.maker);
        h.assertTrue(menu.getCarried().isEmpty(), "Inventory graft left the paper on the cursor");
        var meal = c.maker.getInventory().removeItemNoUpdate(11);
        c.checkTransfer(h, meal);
        var restored = StackData.load(StackData.save(meal, new CompoundTag()));
        h.assertTrue(DeathMeal.has(restored), "Item save/load lost the transferred death");
        return restored;
    }

    private static final class Diner extends FakePlayer {
        final InteractionHand hand;
        int deaths;
        ItemStack heldAtDeath = ItemStack.EMPTY;

        Diner(GameTestHelper h, InteractionHand hand, ItemStack meal) {
            super(h.getLevel(), new GameProfile(UUID.randomUUID(), "DeathMealQA"));
            this.hand = hand;
            setGameMode(GameType.SURVIVAL);
            moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 2, 5))));
            getFoodData().setFoodLevel(4);
            setItemInHand(hand, meal);
        }

        // Forge's FakePlayer.die is empty. Check both the callback and the resulting health.
        @Override public void die(DamageSource source) {
            deaths++;
            heldAtDeath = getItemInHand(hand).copy();
            if (!(getCombatTracker().getDeathMessage().getContents() instanceof
                    net.minecraft.network.chat.contents.TranslatableContents cause)
                    || !"death.attack.abovethememe.last_breath".equals(cause.getKey()))
                throw new AssertionError("Death screen attributed the meal to another cause");
            super.die(source);
        }

        void chew(GameTestHelper h, boolean cancel) {
            var before = getItemInHand(hand).copy();
            var result = gameMode.useItem(this, level(), getItemInHand(hand), hand);
            int ticks = getUseItemRemainingTicks();
            h.assertTrue(result.consumesAction() && isUsingItem() && getUsedItemHand() == hand
                    && ticks > 1 && ticks <= 100, "Failed to begin meal " + before);
            for (int i = 1; i < ticks && isUsingItem(); i++) updateUsingItem(getUseItem());
            h.assertTrue(isUsingItem() && getUseItemRemainingTicks() == 1 && deaths == 0 && isAlive()
                    && ItemStack.matches(before, getItemInHand(hand)), "Death ran before the last bite");
            if (cancel) releaseUsingItem();
            else updateUsingItem(getUseItem());
            h.assertTrue(!isUsingItem(), "Meal did not stop");
            if (cancel) h.assertTrue(isAlive() && deaths == 0 && ItemStack.matches(before, getItemInHand(hand)),
                    "Interrupting on the penultimate tick spent the death");
        }

        void diedOnce(GameTestHelper h) {
            h.assertTrue(isDeadOrDying() && deaths == 1, "Expected immediate death once. HP=" + getHealth() + " calls=" + deaths);
        }
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void requireLiveHeldDeathAndConsumeOnlyTheMatchingHandle(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var food = new ItemStack(Items.APPLE);
            var focus = ConceptRules.item(c.maker, MODE_OFFHAND_ITEM, food);
            h.assertFalse(ConceptRules.apply(focus, c.sheet), "A pre-cut that never triggered became a death");
            c.trigger(h);
            var sheet = take(h, ConceptRules.entity(c.maker, c.source), "process:recover");
            h.assertFalse(ConceptRules.apply(focus, c.sheet), "A superseded handle still worked");
            h.assertFalse(ConceptRules.apply(ConceptRules.item(actor(h), MODE_OFFHAND_ITEM, food), sheet),
                    "Another player used the owner's handle");
            var here = c.maker.position();
            c.maker.moveTo(here.add(32, 0, 0));
            h.assertFalse(ConceptRules.apply(focus, sheet), "An out-of-range donor was released");
            c.maker.moveTo(here);
            c.maker.setItemInHand(MAIN_HAND, sheet);
            c.maker.setShiftKeyDown(true);
            for (var wrong : new ItemStack[]{new ItemStack(Items.STICK), new ItemStack(Items.STONE, 2)}) {
                c.maker.setItemInHand(OFF_HAND, wrong);
                c.maker.gameMode.useItem(c.maker, h.getLevel(), sheet, MAIN_HAND);
                h.assertTrue(sheet.getCount() == 1 && !DeathMeal.has(wrong) && !DeathMeal.has(food),
                        "A rejected target spent the only death");
            }
            var copy = sheet.copy();
            c.maker.setItemInHand(OFF_HAND, food);
            c.maker.gameMode.useItem(c.maker, h.getLevel(), sheet, MAIN_HAND);
            h.assertTrue(c.maker.getMainHandItem().isEmpty(), "Shift-use left the sheet behind");
            new Capture(c.maker, c.source, sheet).checkTransfer(h, c.maker.getOffhandItem());
            h.assertFalse(ConceptRules.apply(ConceptRules.item(c.maker, MODE_OFFHAND_ITEM,
                    new ItemStack(Items.BREAD)), copy), "Spent handle duplicated a death");
            c.source.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void onlyOneAppleInAStackReceivesTheDeath(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            c.trigger(h);
            var sheet = take(h, ConceptRules.entity(c.maker, c.source), "process:recover");
            c.maker.setItemInHand(MAIN_HAND, sheet);
            c.maker.setItemInHand(OFF_HAND, new ItemStack(Items.APPLE, 2));
            c.maker.setShiftKeyDown(true);
            c.maker.gameMode.useItem(c.maker, h.getLevel(), sheet, MAIN_HAND);
            var spare = c.maker.getOffhandItem();
            h.assertTrue(spare.is(Items.APPLE) && spare.getCount() == 1 && !DeathMeal.has(spare),
                    "An entire stack received one death");
            var inventory = c.maker.getInventory();
            var found = ItemStack.EMPTY;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var item = inventory.getItem(i);
                if (!DeathMeal.has(item)) continue;
                h.assertTrue(found.isEmpty() && item.is(Items.APPLE), "One transfer produced multiple deaths");
                found = item;
            }
            new Capture(c.maker, c.source, sheet).checkTransfer(h, found);
            c.source.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void interruptedGoldenAppleKillsOnlyTheConsumerAtCompletion(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var meal = prepare(h, c, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            var diner = new Diner(h, MAIN_HAND, meal);
            diner.setItemInHand(OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            diner.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1200, 4));
            diner.setAbsorptionAmount(40);
            diner.chew(h, true);
            diner.chew(h, false);
            diner.diedOnce(h);
            h.assertTrue(diner.heldAtDeath.isEmpty() && diner.getMainHandItem().isEmpty()
                            && diner.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                            && c.maker.isAlive() && c.source.isAlive() && c.source.getHealth() == 1,
                    "The death used a totem, ran before consumption or hit the wrong player");
            c.source.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void soupReturnsOneCleanBowlBeforeDeathInOffhand(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var diner = new Diner(h, OFF_HAND, prepare(h, c, new ItemStack(Items.MUSHROOM_STEW)));
            c.source.discard();
            diner.chew(h, false);
            diner.diedOnce(h);
            h.assertTrue(diner.heldAtDeath.is(Items.BOWL) && diner.getOffhandItem().is(Items.BOWL)
                            && !DeathMeal.has(diner.heldAtDeath) && diner.getInventory().countItem(Items.BOWL) == 1,
                    "The returned bowl was missing, marked or duplicated");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void recutRestoresTheAppleAndTransfersDeathToBread(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var apple = prepare(h, c, new ItemStack(Items.APPLE));
            c.maker.setItemInHand(OFF_HAND, apple);
            var focus = ConceptRules.item(c.maker, MODE_OFFHAND_ITEM, apple);
            var detached = take(h, focus, "process:death_meal");
            h.assertTrue("process:death_meal".equals(ConceptRules.key(detached)) && !DeathMeal.has(apple)
                    && ConceptRules.entries(focus).stream().noneMatch(e -> e.keyId().equals("process:death_meal")),
                    "Cutting the meal failed to remove exactly one death");
            var diner = new Diner(h, MAIN_HAND, c.maker.getOffhandItem());
            var bread = new ItemStack(Items.BREAD);
            c.maker.setItemInHand(OFF_HAND, bread);
            h.assertTrue(ConceptRules.apply(ConceptRules.item(c.maker, MODE_OFFHAND_ITEM, bread), detached)
                            && detached.isEmpty() && DeathMeal.has(bread), "Could not attach the recut death");
            diner.chew(h, false);
            h.assertTrue(diner.isAlive() && diner.deaths == 0 && diner.getMainHandItem().isEmpty()
                    && diner.getFoodData().getFoodLevel() == 8, "The restored apple was still lethal or inedible");
            c.maker.setItemInHand(OFF_HAND, ItemStack.EMPTY);
            diner.setItemInHand(MAIN_HAND, bread);
            diner.chew(h, false);
            diner.diedOnce(h);
            c.source.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void directFinishOnSavedMealLeavesOrdinaryFoodAlone(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var meal = prepare(h, c, new ItemStack(Items.BREAD));
            c.source.discard();
            var diner = new Diner(h, MAIN_HAND, new ItemStack(Items.BREAD));
            diner.chew(h, false);
            h.assertTrue(diner.isAlive() && diner.deaths == 0 && diner.getMainHandItem().isEmpty(),
                    "Grafting a meal changed another stack of the same food");
            diner.setItemInHand(MAIN_HAND, meal);
            var result = meal.finishUsingItem(h.getLevel(), diner);
            diner.diedOnce(h);
            h.assertTrue(result.isEmpty() && meal.isEmpty(), "Direct finish retained the bread");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void creativeUseKeepsTheAppleWithoutAnotherDeath(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var diner = new Diner(h, MAIN_HAND, prepare(h, c, new ItemStack(Items.APPLE)));
            c.source.discard();
            diner.setGameMode(GameType.CREATIVE);
            diner.chew(h, false);
            diner.diedOnce(h);
            var left = diner.getMainHandItem();
            h.assertTrue(left.is(Items.APPLE) && left.getCount() == 1 && !DeathMeal.has(left)
                            && diner.heldAtDeath.is(Items.APPLE) && !DeathMeal.has(diner.heldAtDeath),
                    "Creative meal consumed its host or left the death active");
            var next = new Diner(h, MAIN_HAND, StackData.load(StackData.save(left, new CompoundTag())));
            next.chew(h, false);
            h.assertTrue(next.isAlive() && next.deaths == 0 && next.getMainHandItem().isEmpty(),
                    "A retained creative serving killed a second consumer");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void borrowedStewSettlesTheBowlAndSpendsTheMarkedMeal(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var stew = new ItemStack(Items.MUSHROOM_STEW);
            var sheet = ItemMechanicInspector.severItemTrait(stew, KIND_ITEM_SPECIAL, 0,
                    NativeMeal.KEY + "minecraft:mushroom_stew");
            var stick = new ItemStack(Items.STICK);
            h.assertTrue(!sheet.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(stick, sheet)
                    && NativeMeal.preview(stick).is(Items.MUSHROOM_STEW), "Failed to transfer a native serving");
            var diner = new Diner(h, MAIN_HAND, prepare(h, c, stick));
            c.source.discard();
            diner.chew(h, true);
            h.assertTrue(DeathMeal.has(diner.getMainHandItem()) && NativeMeal.has(diner.getMainHandItem())
                    && diner.getInventory().countItem(Items.BOWL) == 0, "Canceled use spent the native serving");
            diner.chew(h, false);
            diner.diedOnce(h);
            var host = diner.getMainHandItem();
            h.assertTrue(host.is(Items.STICK) && host.getCount() == 1 && !DeathMeal.has(host)
                            && !NativeMeal.has(host) && diner.heldAtDeath.is(Items.STICK)
                            && !DeathMeal.has(diner.heldAtDeath) && !NativeMeal.has(diner.heldAtDeath)
                            && diner.getFoodData().getFoodLevel() == 10 && diner.getInventory().countItem(Items.BOWL) == 1,
                    "Death interrupted the original nutrition, host restoration or bowl settlement");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_death_meal", timeoutTicks=100)
    public static void milkCuresNormallyButCannotWashAwayTheDeath(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var c = arm(h);
            var diner = new Diner(h, MAIN_HAND, prepare(h, c, new ItemStack(Items.MILK_BUCKET)));
            c.source.discard();
            diner.addEffect(new MobEffectInstance(MobEffects.POISON, 1200));
            diner.chew(h, true);
            h.assertTrue(diner.hasEffect(MobEffects.POISON) && diner.getMainHandItem().is(Items.MILK_BUCKET),
                    "Interrupted milk already cured the player or replaced the bucket");
            diner.chew(h, false);
            diner.diedOnce(h);
            h.assertTrue(!diner.hasEffect(MobEffects.POISON) && diner.heldAtDeath.is(Items.BUCKET)
                            && !DeathMeal.has(diner.heldAtDeath) && diner.getMainHandItem().is(Items.BUCKET)
                            && diner.getInventory().countItem(Items.BUCKET) == 1,
                    "Milk rejected the death or failed to cure and return a clean bucket");
            h.succeed();
        });
    }
}

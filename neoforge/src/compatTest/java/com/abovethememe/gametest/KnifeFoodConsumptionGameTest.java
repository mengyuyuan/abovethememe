package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFoodConsumptionGameTest {
    private static final int SLOT = 10;
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static final class Diner extends FakePlayer {
        Diner(GameTestHelper h) {
            super(h.getLevel(), new GameProfile(UUID.randomUUID(), "KnifeDiner"));
            var pos = h.absolutePos(new BlockPos(5, 3, 5));
            moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
            getAbilities().instabuild = false;
            getAbilities().mayBuild = true;
            getFoodData().setFoodLevel(6);
            getFoodData().setSaturation(.5f);
            setHealth(5);
        }

        // FakePlayer.tick() is inert. Drive the vanilla protected use loop, including Forge's finish event.
        void chew(GameTestHelper h, boolean interrupt) {
            ItemStack before = getMainHandItem().copy();
            int hunger = getFoodData().getFoodLevel();
            float health = getHealth();
            var effects = getActiveEffects().stream().map(e -> Port.saveEffect(e, new CompoundTag())).toList();
            var result = gameMode.useItem(this, level(), getMainHandItem(), HAND);
            int duration = getUseItemRemainingTicks();
            h.assertTrue(result.consumesAction() && isUsingItem() && duration > 1 && duration <= 100,
                    "did not start eating " + before + " result=" + result + " duration=" + duration);
            for (int i = 1; i < duration && isUsingItem(); i++) updateUsingItem(getUseItem());
            h.assertTrue(isUsingItem() && getUseItemRemainingTicks() == 1, "early completion " + before);
            if (interrupt) releaseUsingItem();
            h.assertTrue(getHealth() == health && getFoodData().getFoodLevel() == hunger
                            && ItemStack.matches(getMainHandItem(), before)
                            && effects.equals(getActiveEffects().stream().map(e -> Port.saveEffect(e, new CompoundTag())).toList()),
                    "changed before swallowing " + before + " interrupted=" + interrupt);
            if (!interrupt) updateUsingItem(getUseItem());
            h.assertTrue(!isUsingItem(), "use did not stop " + before);
        }
    }

    private static ItemStack paper(MobEffect effect) {
        var dose = effect == MobEffects.HEAL.value() ? new MobEffectInstance(com.abovethememe.port.Port.effect(effect), 1, 0)
                : new MobEffectInstance(com.abovethememe.port.Port.effect(effect), 137, 1, true, false, false);
        return JsonTraitPaperItem.createEffectTraitPaper(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect), dose, "FoodQA");
    }

    private static void click(GameTestHelper h, Diner p, ItemStack paper) {
        p.inventoryMenu.setCarried(paper);
        p.inventoryMenu.clicked(SLOT, 1, ClickType.PICKUP, p);
        h.assertTrue(p.inventoryMenu.getCarried().isEmpty() && paper.isEmpty(), "right click did not consume one paper");
    }

    private static void prepare(GameTestHelper h, Diner p, ItemStack meal, ItemStack... papers) {
        p.getInventory().setItem(SLOT, meal);
        for (var sheet : papers) click(h, p, sheet);
        var ready = p.getInventory().removeItemNoUpdate(SLOT);
        h.assertTrue(ready.getCount() == 1 && ready.is(meal.getItem()), "single food replaced by paper");
        p.setItemInHand(HAND, StackData.load(StackData.save(ready, new CompoundTag())));
    }

    private static void dose(GameTestHelper h, Diner p, MobEffect effect) {
        var got = p.getEffect(com.abovethememe.port.Port.effect(effect));
        h.assertTrue(got != null && got.getAmplifier() == 1 && got.getDuration() == 137
                        && got.isAmbient() && !got.isVisible() && !got.showIcon(),
                "wrong dose " + net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect) + " got " + got);
    }

    private static void singleHeal(GameTestHelper h, Diner p) {
        h.assertTrue(p.getHealth() == 9 && !p.hasEffect(MobEffects.HEAL),
                "instant heal should apply once from 5 to 9, got " + p.getHealth());
    }

    private static void sameNutrition(GameTestHelper h, Diner p, Item vanilla) {
        var control = new Diner(h);
        control.setItemInHand(HAND, new ItemStack(vanilla));
        control.chew(h, false);
        h.assertTrue(p.getFoodData().getFoodLevel() == control.getFoodData().getFoodLevel()
                        && p.getFoodData().getSaturationLevel() == control.getFoodData().getSaturationLevel(),
                "nutrition or saturation changed " + vanilla);
    }

    private static void returned(GameTestHelper h, Diner p, Item shell) {
        var stack = p.getMainHandItem();
        h.assertTrue(stack.getCount() == 1 && stack.is(shell) && !ConceptItemGrafting.hasAnyGraft(stack)
                        && p.getInventory().countItem(shell) == 1,
                "incorrect or duplicated container " + shell + " got " + stack);
    }

    @GameTest(template = "arena", batch = "knife_food_apple", timeoutTicks = 80)
    public static void splitTransferInterruptAndFinish(GameTestHelper h) {
        var maker = new Diner(h);
        var apples = new ItemStack(Items.APPLE, 64);
        StackData.getOrCreateTag(apples).putString("food_qa", "orchard");
        var inv = maker.getInventory();
        inv.setItem(SLOT, apples);
        for (int n = 1; n <= 2; n++) {
            click(h, maker, paper(MobEffects.POISON.value()));
            var plain = inv.getItem(SLOT);
            var ready = inv.getItem(0);
            h.assertTrue(plain.getCount() == 64 - n && !ConceptItemGrafting.hasAnyGraft(plain)
                            && ready.is(Items.APPLE) && ready.getCount() == n && inv.countItem(Items.APPLE) == 64
                            && ConceptItemGrafting.getGraftedEffectSpecs(ready).size() == 1
                            && "orchard".equals(StackData.getOrCreateTag(ready).getString("food_qa")),
                    "one right click should split one apple, plain=" + plain + " ready=" + ready);
        }
        var eater = new Diner(h);
        eater.setItemInHand(HAND, StackData.load(StackData.save(inv.removeItemNoUpdate(0), new CompoundTag())));
        eater.chew(h, true);
        h.assertTrue(!eater.hasEffect(MobEffects.POISON) && eater.getMainHandItem().getCount() == 2, "cancelled bite");
        eater.chew(h, false);
        dose(h, eater, MobEffects.POISON.value());
        sameNutrition(h, eater, Items.APPLE);
        h.assertTrue(eater.getMainHandItem().getCount() == 1
                        && ConceptItemGrafting.getGraftedEffectSpecs(eater.getMainHandItem()).size() == 1,
                "second apple lost its graft");
        eater.removeEffect(MobEffects.POISON);
        eater.chew(h, false);
        dose(h, eater, MobEffects.POISON.value());
        h.assertTrue(eater.getMainHandItem().isEmpty() && !maker.hasEffect(MobEffects.POISON)
                        && inv.countItem(Items.APPLE) == 62 && !ConceptItemGrafting.hasAnyGraft(inv.getItem(SLOT)),
                "last bite or wrong player affected");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_mixed", timeoutTicks = 80)
    public static void goldenAppleRetainsNativeAndMixedEffects(GameTestHelper h) {
        var p = new Diner(h);
        prepare(h, p, new ItemStack(Items.GOLDEN_APPLE), paper(MobEffects.POISON.value()),
                paper(MobEffects.MOVEMENT_SPEED.value()), paper(MobEffects.HEAL.value()));
        p.chew(h, false);
        dose(h, p, MobEffects.POISON.value());
        dose(h, p, MobEffects.MOVEMENT_SPEED.value());
        singleHeal(h, p);
        sameNutrition(h, p, Items.GOLDEN_APPLE);
        h.assertTrue(p.getMainHandItem().isEmpty() && p.hasEffect(MobEffects.REGENERATION)
                && p.hasEffect(MobEffects.ABSORPTION), "golden apple lost native effects or was not consumed");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_stew", timeoutTicks = 80)
    public static void soupReturnsPlainBowl(GameTestHelper h) {
        var p = new Diner(h);
        prepare(h, p, new ItemStack(Items.MUSHROOM_STEW), paper(MobEffects.CONFUSION.value()), paper(MobEffects.HEAL.value()));
        p.chew(h, false);
        dose(h, p, MobEffects.CONFUSION.value());
        singleHeal(h, p);
        returned(h, p, Items.BOWL);
        sameNutrition(h, p, Items.MUSHROOM_STEW);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_honey", timeoutTicks = 80)
    public static void honeyCuresOldPoisonThenAppliesNewDose(GameTestHelper h) {
        var p = new Diner(h);
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 700, 4));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400));
        prepare(h, p, new ItemStack(Items.HONEY_BOTTLE), paper(MobEffects.POISON.value()), paper(MobEffects.HEAL.value()));
        p.chew(h, false);
        dose(h, p, MobEffects.POISON.value());
        singleHeal(h, p);
        returned(h, p, Items.GLASS_BOTTLE);
        sameNutrition(h, p, Items.HONEY_BOTTLE);
        h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SPEED), "honey removed unrelated effect");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_milk", timeoutTicks = 80)
    public static void milkCuresFirstThenGraftsApply(GameTestHelper h) {
        var p = new Diner(h);
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 700, 4));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400));
        prepare(h, p, new ItemStack(Items.MILK_BUCKET), paper(MobEffects.WEAKNESS.value()), paper(MobEffects.HEAL.value()));
        p.chew(h, false);
        dose(h, p, MobEffects.WEAKNESS.value());
        singleHeal(h, p);
        returned(h, p, Items.BUCKET);
        h.assertTrue(!p.hasEffect(MobEffects.MOVEMENT_SPEED) && p.getFoodData().getFoodLevel() == 6,
                "milk lost its original action");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_potion", timeoutTicks = 80)
    public static void originalPotionAndPoison(GameTestHelper h) {
        var p = new Diner(h);
        prepare(h, p, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS),
                paper(MobEffects.POISON.value()), paper(MobEffects.HEAL.value()));
        p.chew(h, false);
        dose(h, p, MobEffects.POISON.value());
        singleHeal(h, p);
        returned(h, p, Items.GLASS_BOTTLE);
        h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SPEED) && p.getFoodData().getFoodLevel() == 6,
                "potion lost its original action");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_edible", timeoutTicks = 80)
    public static void graftedFoodRetainsItsOwnConsumptionRules(GameTestHelper h) {
        var p = new Diner(h);
        prepare(h, p, new ItemStack(Items.STICK), JsonTraitPaperItem.createItemFoodPaper(5, .55f, new ListTag(), "FoodQA"),
                paper(MobEffects.POISON.value()), paper(MobEffects.HEAL.value()));
        p.chew(h, true);
        p.chew(h, false);
        dose(h, p, MobEffects.POISON.value());
        singleHeal(h, p);
        h.assertTrue(p.getMainHandItem().is(Items.STICK) && p.getInventory().countItem(Items.STICK) == 1
                        && p.getFoodData().getFoodLevel() == 11 && p.getCooldowns().isOnCooldown(Items.STICK),
                "edible graft should keep its original host, nutrition and cooldown");
        h.succeed();
    }
}

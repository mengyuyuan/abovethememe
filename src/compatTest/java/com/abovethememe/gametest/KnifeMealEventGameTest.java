package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Compare a genuine serving to the same serving moved onto a non-food carrier.
 * The normal use loop dispatches every event. Neither path calls finishUsingItem by hand. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMealEventGameTest {
    private static final String MARK = "meal_check";
    private static final String MILK = "spore:milky_sack";
    private static final String PASTA = "farmersdelight:pasta_with_meatballs";
    private static final String STAMP = "returned_by_finish_listener";

    private static ItemStack meal(String id) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (item == null || item == Items.AIR) throw new AssertionError("Missing meal " + id);
        var stack = new ItemStack(item);
        stack.getOrCreateTag().putString(MARK, id);
        return stack;
    }

    private static final class Diner extends FakePlayer {
        final Map<Item,Integer> uses = new HashMap<>();

        Diner(Site s, boolean full) {
            super(s.level(), new GameProfile(UUID.randomUUID(), "MealQA"));
            setGameMode(GameType.SURVIVAL);
            moveTo(s.floor().getX() + .5, s.floor().getY() + 1, s.floor().getZ() + .5, 0, 0);
            setOnGround(true);
            getFoodData().setFoodLevel(full ? 20 : 3);
            getFoodData().setSaturation(0);
        }

        // Forge's FakePlayer normally discards these calls.
        @Override public void awardStat(Stat stat, int amount) {
            if (stat.getType() == Stats.ITEM_USED && stat.getValue() instanceof Item item) uses.merge(item, amount, Integer::sum);
            super.awardStat(stat, amount);
        }

        void step(boolean direct) {
            if (direct) {
                if (isUsingItem()) updateUsingItem(getUseItem());
            } else {
                ++tickCount;
                doTick();
            }
        }
    }

    public static final class Trace implements AutoCloseable {
        private final Diner player;
        private final Item expected;
        private final String id;
        final List<Integer> ticks = new ArrayList<>();
        int starts, finishes, doses, startDuration, finishDuration;
        boolean afterFinish = true;
        String badIdentity;
        ItemStack result = ItemStack.EMPTY;

        Trace(Diner player, Item expected, String id) {
            this.player = player;
            this.expected = expected;
            this.id = id;
            MinecraftForge.EVENT_BUS.register(this);
        }

        private void identity(LivingEntityUseItemEvent event) {
            var stack = event.getItem();
            if (badIdentity == null && (!stack.is(expected) || stack.getCount() != 1 || !stack.hasTag()
                    || !id.equals(stack.getTag().getString(MARK)))) {
                badIdentity = event.getClass().getSimpleName() + " " + stack + " " + stack.getTag();
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void start(LivingEntityUseItemEvent.Start event) {
            if (event.getEntity() != player) return;
            starts++;
            startDuration = event.getDuration();
            identity(event);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void tick(LivingEntityUseItemEvent.Tick event) {
            if (event.getEntity() != player) return;
            ticks.add(event.getDuration());
            identity(event);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void finish(LivingEntityUseItemEvent.Finish event) {
            if (event.getEntity() != player) return;
            finishes++;
            finishDuration = event.getDuration();
            identity(event);
            result = event.getResultStack().copy();
            // Only this fixture replaces the result object. Returning a hard-coded bowl
            // or delivering the original result before the event would lose this stamp.
            if (PASTA.equals(id) && result.is(Items.BOWL)) {
                var replacement = result.copy();
                replacement.getOrCreateTag().putBoolean(STAMP, true);
                event.setResultStack(replacement);
            }
        }

        @SubscribeEvent
        public void applied(MobEffectEvent.Added event) {
            if (event.getEntity() != player || event.getEffectInstance().getEffect() != MobEffects.POISON) return;
            doses++;
            afterFinish &= finishes == 1;
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private record Outcome(UseAnim animation, int duration, List<Integer> ticks, int remaining,
                           int nutrition, float saturation, float absorption, Map<MobEffect,CompoundTag> effects,
                           int bowls, CompoundTag finishResult, Map<Item,Integer> stats) {}

    private static ItemStack attach(Site s, ItemStack sheet, boolean poison) {
        var maker = s.owner();
        var stick = new ItemStack(Items.STICK);
        stick.getOrCreateTag().putString(MARK, "host");
        maker.getInventory().setItem(11, stick);
        var papers = new ArrayList<ItemStack>();
        papers.add(sheet);
        if (poison) {
            var potion = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.STRONG_POISON);
            papers.add(s.cut(potion, "potion:0:minecraft:poison"));
            s.h().assertTrue(PotionUtils.getMobEffects(potion).isEmpty(), "Duplicate potion dose on source");
        }
        for (var paper : papers) {
            maker.inventoryMenu.setCarried(paper);
            maker.inventoryMenu.clicked(11, 1, ClickType.PICKUP, maker);
            s.h().assertTrue(maker.inventoryMenu.getCarried().isEmpty() && paper.isEmpty(), "Meal attachment rejected");
        }
        return ItemStack.of(maker.getInventory().removeItemNoUpdate(11).save(new CompoundTag()));
    }

    private static void refused(Site s, ItemStack stack, boolean full, String reason) {
        var diner = new Diner(s, full);
        var before = stack.copy();
        diner.setItemInHand(MAIN_HAND, stack);
        diner.gameMode.useItem(diner, s.level(), stack, MAIN_HAND);
        s.h().assertTrue(!diner.isUsingItem() && ItemStack.matches(diner.getMainHandItem(), before)
                && diner.getActiveEffects().isEmpty() && diner.getInventory().countItem(Items.BOWL) == 0,
                "Meal should be inert " + reason);
    }

    private static Outcome eat(Site s, String id, ItemStack live, boolean grafted, boolean poison, boolean direct) {
        var h = s.h();
        var source = meal(id).getItem();
        var diner = new Diner(s, MILK.equals(id));
        if (MILK.equals(id)) diner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 500));
        diner.setItemInHand(MAIN_HAND, live);
        var before = live.copy();
        String context = id + (grafted ? " grafted" : " native");
        try (var trace = new Trace(diner, source, id)) {
            var use = diner.gameMode.useItem(diner, s.level(), live, MAIN_HAND);
            int duration = diner.getUseItemRemainingTicks();
            var animation = diner.getUseItem().getUseAnimation();
            h.assertTrue(use.consumesAction() && diner.isUsingItem() && duration > 1 && duration <= 128
                    && trace.starts == 1 && trace.startDuration == duration, "Wrong start " + context);
            for (int i = 1; i < duration; i++) diner.step(direct);
            h.assertTrue(diner.getUseItemRemainingTicks() == 1 && trace.finishes == 0 && trace.doses == 0
                    && diner.getFoodData().getFoodLevel() == (MILK.equals(id) ? 20 : 3)
                    && diner.getInventory().countItem(Items.BOWL) == 0 && ItemStack.matches(before, live),
                    "Premature application " + context);
            diner.step(direct);
            h.assertTrue(!diner.isUsingItem() && trace.finishes == 1 && trace.ticks.size() == duration
                    && trace.badIdentity == null, "Wrong event stream " + context + " starts=" + trace.starts
                    + " ticks=" + trace.ticks.size() + " finishes=" + trace.finishes + " identity=" + trace.badIdentity);
            int bowls = diner.getInventory().countItem(Items.BOWL);
            h.assertTrue(bowls == (MILK.equals(id) ? 0 : 1) && diner.getInventory().countItem(source) == 0,
                    "Lost or duplicated a serving/container " + context + " bowls=" + bowls);
            if (PASTA.equals(id)) h.assertTrue(diner.getInventory().items.stream()
                            .anyMatch(stack -> stack.is(Items.BOWL) && stack.hasTag() && stack.getTag().getBoolean(STAMP))
                            && (!grafted || !live.getOrCreateTag().contains(STAMP)),
                    "Lost the event's replacement bowl or wrote it onto the host " + context);
            if (grafted) {
                h.assertTrue(diner.getMainHandItem() == live && live.is(Items.STICK) && live.getCount() == 1
                        && "host".equals(live.getOrCreateTag().getString(MARK)) && NativeMeal.preview(live).isEmpty()
                        && diner.getInventory().countItem(Items.STICK) == 1, "Lost carrier or reusable meal " + context);
            }
            var all = new HashMap<MobEffect,CompoundTag>();
            for (var effect : diner.getActiveEffects()) all.put(effect.getEffect(), effect.save(new CompoundTag()));
            h.assertTrue(!diner.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Spore Finish failed to cleanse " + context);
            h.assertTrue(trace.doses == (poison ? 1 : 0) && trace.afterFinish, "Wrong dose count/order " + context
                    + " count=" + trace.doses + " after=" + trace.afterFinish);
            if (poison) {
                var expected = Potions.STRONG_POISON.getEffects().get(0);
                h.assertTrue(expected.save(new CompoundTag()).equals(all.remove(MobEffects.POISON)),
                        "Poison changed after meal " + context);
            }
            return new Outcome(animation, duration, trace.ticks, trace.finishDuration, diner.getFoodData().getFoodLevel(),
                    diner.getFoodData().getSaturationLevel(), diner.getAbsorptionAmount(), all, bowls,
                    trace.result.save(new CompoundTag()), diner.uses);
        }
    }

    private static void compare(GameTestHelper h, String mod, String id, boolean poison, boolean direct) {
        if (!ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=native_meal missing={}", mod);
            h.succeed();
            return;
        }
        arena(h, s -> {
            var baseline = eat(s, id, meal(id), false, false, direct);
            if (id.equals("iceandfire:ambrosia")) h.assertTrue(baseline.effects.size() == 4,
                    "Expected four onFoodEaten callback buffs");
            if (id.equals("minecraft:rabbit_stew")) h.assertTrue(baseline.effects.containsKey(MobEffects.JUMP),
                    "Missing Farmer's Delight rabbit stew Finish listener");
            if (id.startsWith("kaleidoscope_cookery:") || id.equals("farmersdelight:chicken_soup"))
                h.assertTrue(!baseline.effects.isEmpty(), "Native pack effect missing " + id);
            var original = meal(id);
            var sheet = s.cut(original, "native_meal:" + id);
            refused(s, original, false, "after cut " + id);
            var carrier = attach(s, sheet, poison);
            var preview = NativeMeal.preview(carrier);
            h.assertTrue(preview.is(meal(id).getItem()) && preview.hasTag() && id.equals(preview.getTag().getString(MARK)),
                    "Reloaded carrier lost its original meal " + id);
            if (id.equals("farmersdelight:chicken_soup")) refused(s, carrier, true, "while full " + id);
            var translated = eat(s, id, carrier, true, poison, direct);
            h.assertTrue(baseline.equals(translated), "Native and borrowed meals differ " + id
                    + " expected=" + baseline + " got=" + translated);
            refused(s, carrier, false, "after spending " + id);
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_EVENT_PASS id={} ticks={} animation={} effects={} bowls={} poison={} direct={} sourceStats={}",
                    id, baseline.duration, baseline.animation, baseline.effects.size(), baseline.bowls,
                    poison ? 1 : 0, direct, baseline.stats);
        });
    }

    @GameTest(template = "arena", batch = "knife_meal_events", timeoutTicks = 150)
    public static void farmersChickenSoupRetainsFullnessGateComfortAndBowl(GameTestHelper h) {
        compare(h, "farmersdelight", "farmersdelight:chicken_soup", false, false);
    }

    @GameTest(template = "arena", batch = "knife_meal_events", timeoutTicks = 150)
    public static void farmersFinishListenerRecognizesBorrowedRabbitStew(GameTestHelper h) {
        compare(h, "farmersdelight", "minecraft:rabbit_stew", false, false);
    }

    @GameTest(template = "arena", batch = "knife_meal_events", timeoutTicks = 150)
    public static void pastaReturnsTheExactBowlProvidedByTheFinishListener(GameTestHelper h) {
        compare(h, "farmersdelight", PASTA, false, false);
    }

    @GameTest(template = "arena", batch = "knife_meal_events", timeoutTicks = 150)
    public static void kaleidoscopeBowlKeepsWarmthWhileDirectlyUpdatingUse(GameTestHelper h) {
        compare(h, "kaleidoscope_cookery", "kaleidoscope_cookery:beef_meatball_soup", false, true);
    }

    @GameTest(template = "arena", batch = "knife_meal_events", timeoutTicks = 150)
    public static void ambrosiaKeepsAllFourCallbackEffectsAndOneExtraDose(GameTestHelper h) {
        compare(h, "iceandfire", "iceandfire:ambrosia", true, false);
    }

    @GameTest(template = "arena", batch = "knife_meal_events", timeoutTicks = 150)
    public static void milkySackCleansesOldDebuffBeforeAddingExactlyOneNewDose(GameTestHelper h) {
        compare(h, "spore", MILK, true, false);
    }
}

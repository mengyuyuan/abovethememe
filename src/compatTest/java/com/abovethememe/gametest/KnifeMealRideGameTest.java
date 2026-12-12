package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** One transferable serving, including refusal, early release and hotbar replacement. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMealRideGameTest {
    private static final String STEW = "native_meal:minecraft:mushroom_stew";
    private enum Cancel { NONE, START, STOP }

    public static final class Watch implements AutoCloseable {
        private final ServerPlayer player;
        private final Cancel cancel;
        int starts, stops, finishes;
        boolean original = true;

        Watch(ServerPlayer player, Cancel cancel) {
            this.player = player;
            this.cancel = cancel;
            MinecraftForge.EVENT_BUS.register(this);
        }

        private void seen(LivingEntityUseItemEvent event) {
            var stack = event.getItem();
            original &= stack.is(Items.MUSHROOM_STEW) && stack.hasTag() && stack.getTag().getInt("serving") == 905;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void start(LivingEntityUseItemEvent.Start event) {
            if (event.getEntity() != player) return;
            starts++;
            seen(event);
            if (cancel == Cancel.START) event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void stop(LivingEntityUseItemEvent.Stop event) {
            if (event.getEntity() != player) return;
            stops++;
            seen(event);
            if (cancel == Cancel.STOP) event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void finish(LivingEntityUseItemEvent.Finish event) {
            if (event.getEntity() != player) return;
            finishes++;
            seen(event);
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static ItemStack sheet(Site s, Item item) {
        var donor = new ItemStack(item);
        donor.getOrCreateTag().putInt("serving", 905);
        return s.cut(donor, "native_meal:" + ForgeRegistries.ITEMS.getKey(item));
    }

    private static ItemStack stick(Site s, Item item) {
        var stack = new ItemStack(Items.STICK);
        var paper = sheet(s, item);
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(stack, paper), "Rejected serving " + item);
        paper.shrink(1);
        return stack;
    }

    private static ServerPlayer hungry(Site s) {
        var p = s.miner();
        p.getFoodData().setFoodLevel(3);
        p.getFoodData().setSaturation(0);
        p.setItemInHand(OFF_HAND, new ItemStack(Items.FEATHER));
        return p;
    }

    private static void untouched(Site s, String reason) {
        var p = s.miner();
        s.h().assertTrue(!p.isUsingItem() && p.getFoodData().getFoodLevel() == 3
                && p.getFoodData().getSaturationLevel() == 0 && p.getActiveEffects().isEmpty()
                && p.getInventory().countItem(Items.BOWL) == 0 && p.getInventory().countItem(Items.GLASS_BOTTLE) == 0
                && p.getOffhandItem().is(Items.FEATHER), "Interrupted meal changed the player " + reason);
    }

    private static void fed(Site s) {
        var p = s.miner();
        var food = new ItemStack(Items.MUSHROOM_STEW).getFoodProperties(p);
        s.h().assertTrue(!p.isUsingItem() && p.getFoodData().getFoodLevel() == 3 + food.getNutrition()
                && p.getInventory().countItem(Items.BOWL) == 1 && p.getInventory().countItem(Items.MUSHROOM_STEW) == 0
                && p.getOffhandItem().is(Items.FEATHER), "Wrong serving or container count");
    }

    private static void serveOnBoat(Site s, Boat boat) {
        var owner = s.owner();
        var paper = sheet(s, Items.MUSHROOM_STEW);
        owner.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND, paper);
        s.h().assertTrue(owner.interactOn(boat, MAIN_HAND).consumesAction() && paper.isEmpty()
                && !owner.isPassenger(), "Boat rejected meal or mounted the owner");
    }

    private static void boat(GameTestHelper h, boolean cancel) {
        arena(h, s -> {
            var p = hungry(s);
            var owner = s.owner();
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(s.floor().getX() + .5, s.floor().getY() + 1, s.floor().getZ() + 1.5);
            h.assertTrue(s.level().addFreshEntity(boat), "Boat did not spawn");
            try {
                serveOnBoat(s, boat);
                p.setShiftKeyDown(true);
                try (var watch = new Watch(p, cancel ? Cancel.START : Cancel.NONE)) {
                    h.assertTrue(p.getMainHandItem().isEmpty() && p.interactOn(boat, MAIN_HAND).consumesAction()
                                    && watch.original && watch.starts == 1 && watch.finishes == (cancel ? 0 : 1),
                            "Unexpected boat use or missing source event");
                }
                if (cancel) untouched(s, "boat Start veto");
                else fed(s);
                h.assertTrue(!p.isPassenger() && boat.isAlive() && s.level().getEntity(boat.getId()) == boat
                        && owner.getInventory().countItem(Items.BOWL) == 0, "Replaced boat or paid the wrong player");
                owner.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                owner.interactOn(boat, MAIN_HAND);
                owner.interactOn(boat, MAIN_HAND);
                h.assertTrue(boat.isAlive() && owner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())
                        == (cancel ? 1 : 0), "Duplicated or lost the serving on recovery");
                if (cancel) {
                    var paper = owner.getInventory().items.stream().filter(it -> it.is(ModItems.JSON_TRAIT_PAPER.get()))
                            .findFirst().orElseThrow();
                    var tag = paper.getOrCreateTag();
                    h.assertTrue(STEW.equals(tag.getString(TAG_KEY_ID))
                            && tag.getCompound(TAG_SOURCE_ITEM_NBT).getInt("serving") == 905,
                            "Recovered a different meal");
                }
                AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_BOAT_PASS canceled={} bowls={} recovered={} boat=retained",
                        cancel, cancel ? 0 : 1, cancel ? 1 : 0);
            } finally {
                boat.discard();
            }
        });
    }

    private static void tick(ServerPlayer p) {
        ++p.tickCount;
        p.doTick();
    }

    private static void partial(Site s, ItemStack host) {
        var p = s.miner();
        var result = p.gameMode.useItem(p, s.level(), host, MAIN_HAND);
        int ticks = p.getUseItemRemainingTicks();
        s.h().assertTrue(result.consumesAction() && p.isUsingItem() && ticks > 4 && ticks <= 100, "Meal not started");
        for (int i = 0; i < ticks / 2; i++) tick(p);
        s.h().assertTrue(p.isUsingItem() && p.getUseItemRemainingTicks() == ticks - ticks / 2, "Meal ended early");
    }

    private static void retry(Site s, ItemStack host) {
        var p = s.miner();
        try (var trace = new Watch(p, Cancel.NONE)) {
            partial(s, host);
            for (int i = 0; i < 100 && p.isUsingItem(); i++) tick(p);
            fed(s);
            s.h().assertTrue(trace.starts == 1 && trace.finishes == 1 && trace.original
                    && p.getMainHandItem() == host && host.is(Items.STICK) && NativeMeal.preview(host).isEmpty(),
                    "Retry lost the host or left a reusable serving");
        }
    }

    @GameTest(template = "arena", batch = "knife_meal_ride", timeoutTicks = 150)
    public static void boatServesTheSneakingVisitorExactlyOnce(GameTestHelper h) { boat(h, false); }

    @GameTest(template = "arena", batch = "knife_meal_ride", timeoutTicks = 150)
    public static void canceledBoatServingCanBeCutBackExactlyOnce(GameTestHelper h) { boat(h, true); }

    @GameTest(template = "arena", batch = "knife_meal_ride", timeoutTicks = 150)
    public static void startAndReleaseVetoLeaveCarrierAndServingIntact(GameTestHelper h) {
        arena(h, s -> {
            var p = hungry(s);
            var host = stick(s, Items.MUSHROOM_STEW);
            var before = host.copy();
            p.setItemInHand(MAIN_HAND, host);
            for (var cancel : new Cancel[]{Cancel.START, Cancel.STOP}) {
                try (var watch = new Watch(p, cancel)) {
                    if (cancel == Cancel.START) p.gameMode.useItem(p, s.level(), host, MAIN_HAND);
                    else {
                        partial(s, host);
                        p.releaseUsingItem();
                    }
                    h.assertTrue(watch.original && watch.starts == 1 && watch.stops == (cancel == Cancel.STOP ? 1 : 0)
                            && watch.finishes == 0 && p.getMainHandItem() == host && ItemStack.matches(host, before),
                            "Canceled " + cancel + " changed the source or saw the host instead");
                }
                untouched(s, cancel.name());
            }
            retry(s, host);
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_VETO_PASS start=kept stop=kept retry=once");
        });
    }

    @GameTest(template = "arena", batch = "knife_meal_ride", timeoutTicks = 150)
    public static void changingToAnotherStickOrServingCannotCompleteTheOldBite(GameTestHelper h) {
        arena(h, s -> {
            var p = hungry(s);
            var host = stick(s, Items.MUSHROOM_STEW);
            var before = host.copy();
            var inventory = p.getInventory();
            inventory.selected = 0;
            inventory.setItem(0, host);
            inventory.setItem(1, new ItemStack(Items.STICK));
            inventory.setItem(2, stick(s, Items.HONEY_BOTTLE));
            var twin = stick(s, Items.MUSHROOM_STEW);
            twin.getOrCreateTag().putBoolean("different_carrier", true);
            inventory.setItem(3, twin);
            h.assertTrue(ItemStack.matches(NativeMeal.preview(twin), NativeMeal.preview(host))
                    && !ItemStack.matches(host, twin), "Need identical servings on different carriers");
            for (int other = 1; other <= 3; other++) {
                var replacement = inventory.getItem(other);
                var previous = replacement.copy();
                try (var watch = new Watch(p, Cancel.NONE)) {
                    partial(s, host);
                    inventory.selected = other;
                    tick(p);
                    h.assertTrue(watch.original && watch.starts == 1 && watch.finishes == 0 && !p.isUsingItem()
                            && inventory.getItem(0) == host && ItemStack.matches(before, host)
                            && p.getMainHandItem() == replacement && ItemStack.matches(previous, replacement),
                            "Held-stack replacement finished a stale meal or modified the new carrier " + other);
                }
                untouched(s, "hotbar " + other);
                inventory.selected = 0;
            }
            retry(s, host);
            h.assertTrue(NativeMeal.preview(inventory.getItem(2)).is(Items.HONEY_BOTTLE)
                    && NativeMeal.preview(inventory.getItem(3)).is(Items.MUSHROOM_STEW), "Spent an unrelated meal");
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_HOTBAR_PASS sameItem=kept otherMeal=kept sameMealDifferentHost=kept retry=once");
        });
    }
}

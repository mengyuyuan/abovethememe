package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Execute a pair of real survival use loops for each default food in these two packs only.
 * Do not infer eating, containers or active effects from the public food properties. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMealDiningGameTest {
    private static final Set<String> PACKS = Set.of("farmersdelight", "kaleidoscope_cookery");
    private static final Path REPORT = Path.of("knife-meal-dining.tsv");
    private static final String MARK = "dining_host";
    private static final List<String> COLUMNS = List.of("result", "animation", "duration", "elapsed", "starts",
            "start_duration", "ticks", "finishes", "finish_duration", "identity", "consumed", "food", "saturation",
            "health", "absorption", "finish_result", "inventory", "effects");

    private static final class Diner extends FakePlayer {
        Diner(Site s) {
            super(s.level(), new GameProfile(UUID.randomUUID(), "DiningQA"));
            setGameMode(GameType.SURVIVAL);
            moveTo(s.floor().getX() + .5, s.floor().getY() + 1, s.floor().getZ() + .5, 0, 0);
            setOnGround(true);
            getFoodData().setFoodLevel(1);
            getFoodData().setSaturation(0);
        }

        void step() { updateUsingItem(getUseItem()); }
    }

    private static String stackText(ItemStack stack) {
        return stack.isEmpty() ? "" : stack.save(new CompoundTag()).toString();
    }

    public static final class Probe implements AutoCloseable {
        private Diner diner;
        private Item expected;
        private Serving current;

        Probe() { MinecraftForge.EVENT_BUS.register(this); }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void use(LivingEntityUseItemEvent event) {
            if (event.getEntity() != diner || current == null) return;
            if (!event.getItem().is(expected) || event.getItem().getCount() != 1)
                current.identity = event.getClass().getSimpleName() + "=" + stackText(event.getItem());
            if (event instanceof LivingEntityUseItemEvent.Start) {
                current.starts++;
                current.startDuration = event.getDuration();
            } else if (event instanceof LivingEntityUseItemEvent.Tick) {
                current.remaining.add(event.getDuration());
            } else if (event instanceof LivingEntityUseItemEvent.Finish finish) {
                current.finishes++;
                current.finishDuration = event.getDuration();
                current.result = stackText(finish.getResultStack());
            }
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static final class Serving {
        String action = "", animation = "", identity = "ok", result = "";
        int duration, elapsed, starts, startDuration, finishes, finishDuration, food;
        float saturation, health, absorption;
        boolean consumed, retained;
        final List<Integer> remaining = new ArrayList<>();
        final List<String> inventory = new ArrayList<>();
        final Map<String, String> effects = new TreeMap<>();

        void eat(Site s, Probe probe, ResourceLocation id, Item source, ItemStack live, boolean grafted) {
            var diner = new Diner(s);
            diner.setItemInHand(MAIN_HAND, live);
            probe.expected = source;
            probe.diner = diner;
            probe.current = this;
            try {
                var use = diner.gameMode.useItem(diner, s.level(), live, MAIN_HAND);
                action = use.name();
                animation = diner.getUseItem().getUseAnimation().name();
                duration = diner.getUseItemRemainingTicks();
                // The tick loop, including completeUsingItem, is the game's. Bound a stuck use.
                while (diner.isUsingItem() && elapsed < 512) {
                    diner.step();
                    elapsed++;
                }
                var inv = diner.getInventory();
                retained = diner.getMainHandItem() == live && live.is(Items.STICK) && live.getCount() == 1
                        && live.hasTag() && id.toString().equals(live.getTag().getString(MARK))
                        && inv.countItem(Items.STICK) == 1;
                consumed = !diner.isUsingItem() && use.consumesAction() && finishes == 1
                        && inv.countItem(source) == 0 && (!grafted || NativeMeal.preview(live).isEmpty()
                        && !ConceptItemGrafting.hasAnyGraft(live) && !live.isEdible());
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    var stack = inv.getItem(i);
                    if (!stack.isEmpty() && !(grafted && stack == live)) inventory.add(stackText(stack));
                }
                Collections.sort(inventory);
                food = diner.getFoodData().getFoodLevel();
                saturation = diner.getFoodData().getSaturationLevel();
                health = diner.getHealth();
                absorption = diner.getAbsorptionAmount();
                for (var effect : diner.getActiveEffects())
                    effects.put(ForgeRegistries.MOB_EFFECTS.getKey(effect.getEffect()).toString(),
                            effect.save(new CompoundTag()).toString());
            } finally {
                probe.current = null;
                if (diner.isUsingItem()) diner.stopUsingItem();
                probe.diner = null;
            }
        }

        boolean finished() {
            return consumed && starts == 1 && duration > 0 && elapsed > 0 && !remaining.isEmpty()
                    && "ok".equals(identity);
        }

        boolean sameTime(Serving other) {
            return duration == other.duration && elapsed == other.elapsed && startDuration == other.startDuration
                    && remaining.equals(other.remaining) && finishDuration == other.finishDuration;
        }

        String fields() {
            return String.join("\t", action, animation, "" + duration, "" + elapsed, "" + starts,
                    "" + startDuration, "" + remaining.size(), "" + finishes, "" + finishDuration, identity,
                    "" + consumed, "" + food, "" + saturation, "" + health, "" + absorption, result,
                    inventory.toString(), effects.toString());
        }
    }

    private static final class Trial {
        final ResourceLocation id;
        final Serving original = new Serving(), moved = new Serving();
        final Map<String, Float> probabilities = new TreeMap<>();
        final List<String> differences = new ArrayList<>();
        String stage = "default", status = "";

        Trial(ResourceLocation id) { this.id = id; }

        void check(Site s, Probe probe) {
            var item = Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id));
            if (!item.isEnabled(s.level().enabledFeatures())) return;
            var base = item.getDefaultInstance();
            if (base.isEmpty() || !base.is(item) || !base.isEdible()) return;
            var food = base.getFoodProperties(null);
            if (food == null) return;
            for (var effect : food.getEffects()) {
                float chance = effect.getSecond();
                if (chance > 0 && chance < 1)
                    probabilities.put(ForgeRegistries.MOB_EFFECTS.getKey(effect.getFirst().getEffect()).toString(), chance);
            }
            stage = "native";
            original.eat(s, probe, id, item, base.copyWithCount(1), false);
            stage = "graft";
            var paper = s.cut(base.copyWithCount(1), "native_meal:" + id);
            var host = new ItemStack(Items.STICK);
            host.getOrCreateTag().putString(MARK, id.toString());
            if (!ConceptItemGrafting.graftTraitOntoItem(host, paper)) throw new AssertionError("graft refused");
            paper.shrink(1);
            host = ItemStack.of(host.save(new CompoundTag()));
            if (!NativeMeal.preview(host).is(item)) throw new AssertionError("missing meal after reload");
            stage = "borrowed";
            moved.eat(s, probe, id, item, host, true);
            stage = "compare";
            if (!original.finished()) differences.add("native_use");
            if (!moved.finished()) differences.add("borrowed_use");
            if (!moved.retained) differences.add("host");
            if (!original.action.equals(moved.action)) differences.add("action");
            if (!original.animation.equals(moved.animation)) differences.add("animation");
            if (!original.sameTime(moved)) differences.add("duration " + original.remaining + " vs " + moved.remaining);
            if (original.food != moved.food) differences.add("food");
            if (Float.compare(original.saturation, moved.saturation) != 0) differences.add("saturation");
            if (original.health != moved.health || original.absorption != moved.absorption) differences.add("health");
            if (!original.result.equals(moved.result)) differences.add("finish_stack");
            if (!original.inventory.equals(moved.inventory)) differences.add("inventory");
            var keys = new java.util.TreeSet<>(original.effects.keySet());
            keys.addAll(moved.effects.keySet());
            for (var key : keys) {
                String before = original.effects.get(key), after = moved.effects.get(key);
                if (!Objects.equals(before, after) && (!probabilities.containsKey(key) || before != null && after != null))
                    differences.add("effect " + key);
            }
            status = !differences.isEmpty() ? "MISMATCH" : original.effects.equals(moved.effects) ? "PASS" : "CHANCE";
        }

        String row() {
            return String.join("\t", id.getNamespace(), id.toString(), status, stage,
                    String.join("; ", differences).replace('\t', ' ').replace('\n', ' ').replace('\r', ' '),
                    probabilities.toString(), "" + moved.retained, original.fields(), moved.fields());
        }
    }

    @GameTest(template = "arena", batch = "knife_meal_dining", timeoutTicks = 1200)
    public static void survivalMealsMatchTheirActualOriginalUse(GameTestHelper h) {
        if (PACKS.stream().noneMatch(ModList.get()::isLoaded)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=meal_dining missing={}", PACKS);
            h.succeed();
            return;
        }
        arena(h, s -> {
            var lines = new ArrayList<String>();
            lines.add("namespace\titem\tstatus\tstage\treason\tprobabilities\thost_retained\tnative_"
                    + String.join("\tnative_", COLUMNS) + "\tborrowed_" + String.join("\tborrowed_", COLUMNS));
            Map<String, Integer> packs = new TreeMap<>(), counts = new TreeMap<>();
            Map<Integer, Integer> durations = new TreeMap<>();
            List<String> failures = new ArrayList<>();
            var ids = ForgeRegistries.ITEMS.getKeys().stream().filter(id -> PACKS.contains(id.getNamespace())
                    && ModList.get().isLoaded(id.getNamespace())).sorted().toList();
            int consumed = 0, returns = 0, random = 0;
            try (var probe = new Probe()) {
                for (var id : ids) {
                    var trial = new Trial(id);
                    try {
                        trial.check(s, probe);
                    } catch (RuntimeException | LinkageError | AssertionError error) {
                        trial.status = "ERROR";
                        trial.differences.add(error.toString());
                        AboveTheMemeMod.LOGGER.error("MEAL_DINING_ERROR item={} stage={}", id, trial.stage, error);
                    }
                    if (trial.status.isEmpty()) continue;
                    lines.add(trial.row());
                    packs.merge(id.getNamespace(), 1, Integer::sum);
                    counts.merge(trial.status, 1, Integer::sum);
                    durations.merge(trial.original.elapsed, 1, Integer::sum);
                    if (!trial.probabilities.isEmpty()) random++;
                    if (trial.original.consumed && trial.moved.consumed) consumed++;
                    if (!trial.original.inventory.isEmpty() && trial.original.inventory.equals(trial.moved.inventory)) returns++;
                    if ("ERROR".equals(trial.status) || "MISMATCH".equals(trial.status))
                        failures.add(id + " " + trial.stage + " " + trial.differences);
                }
            }
            try {
                Files.write(REPORT, lines, StandardCharsets.UTF_8);
            } catch (IOException error) {
                h.fail("Could not export meal dining report " + error);
                return;
            }
            AboveTheMemeMod.LOGGER.info("MEAL_DINING_COVERAGE meals={} packs={} consumed_pairs={} matching_returns={} "
                            + "chance_meals={} native_elapsed={} result={} report={}", lines.size() - 1, packs, consumed,
                    returns, random, durations, counts, REPORT.toAbsolutePath());
            h.assertTrue(failures.isEmpty(), "Dining failures " + failures.stream().limit(3).toList() + " see " + REPORT);
            for (String pack : PACKS) if (ModList.get().isLoaded(pack))
                h.assertTrue(packs.containsKey(pack), "No edible controls for " + pack);
        });
    }
}

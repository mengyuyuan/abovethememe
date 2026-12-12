package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_FOOD;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Compare a plain default stack against the public ItemStack queries on a
 * grafted stick. No sampled item is eaten and no effect is rolled here. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeNativeMealCoverageGameTest {
    private static final Path REPORT = Path.of("knife-meal-coverage.tsv");
    private static final String PREFIX = "native_meal:";

    @GameTest(template = "arena", batch = "knife_meal_coverage", timeoutTicks = 1800)
    public static void nativeMealsRetainTheirPublicFoodProperties(GameTestHelper h) {
        new Scan().batch(h);
    }

    private record Effect(ResourceLocation id, int amplifier, int duration, float probability,
                          MobEffectCategory category, boolean ambient, boolean visible, boolean icon,
                          CompoundTag serialized) {
        String encode() {
            return id + "|" + amplifier + "|" + duration + "|" + probability + "|" + category.name()
                    + "|" + bit(ambient) + "|" + bit(visible) + "|" + bit(icon);
        }
    }

    // Compare ordered lists rather than a map keyed by effect ID. Recipes may
    // contain multiple instances of one effect with different chances.
    private record Profile(int nutrition, float saturation, boolean always, boolean fast, boolean meat,
                           UseAnim animation, int duration, List<Effect> effects) {
        static Profile read(ItemStack stack, FoodProperties food) {
            require(stack.isEdible() && food != null, "not_edible");
            require(Float.isFinite(food.getSaturationModifier()), "invalid_saturation");
            List<Effect> effects = new ArrayList<>();
            for (var pair : food.getEffects()) {
                require(pair != null && pair.getFirst() != null && pair.getSecond() != null, "null_effect");
                var effect = pair.getFirst();
                float probability = pair.getSecond();
                require(Float.isFinite(probability), "invalid_effect_probability");
                var type = effect.getEffect();
                effects.add(new Effect(Objects.requireNonNull(ForgeRegistries.MOB_EFFECTS.getKey(type)),
                        effect.getAmplifier(), effect.getDuration(), probability, type.getCategory(),
                        effect.isAmbient(), effect.isVisible(), effect.showIcon(), effect.save(new CompoundTag())));
            }
            return new Profile(food.getNutrition(), food.getSaturationModifier(), food.canAlwaysEat(),
                    food.isFastFood(), food.isMeat(), stack.getUseAnimation(), stack.getUseDuration(), List.copyOf(effects));
        }

        void compare(ItemStack stack) {
            var actual = read(stack, stack.getFoodProperties(null));
            require(nutrition == actual.nutrition, "changed_nutrition");
            require(Float.compare(saturation, actual.saturation) == 0, "changed_saturation");
            require(always == actual.always, "changed_always_eat");
            require(fast == actual.fast, "changed_fast_food");
            require(meat == actual.meat, "changed_meat");
            require(animation == actual.animation, "changed_animation");
            require(duration == actual.duration, "changed_use_duration");
            require(effects.equals(actual.effects), "changed_effects_or_chances");
        }

        boolean harmful() { return effects.stream().anyMatch(e -> e.category == MobEffectCategory.HARMFUL); }
    }

    private static String bit(boolean value) { return value ? "1" : "0"; }

    private static final class Broken extends RuntimeException {
        Broken(String message) { super(message); }
    }

    private static void require(boolean ok, String failure) {
        if (!ok) throw new Broken(failure);
    }

    private static ItemStack saved(ItemStack stack) { return ItemStack.of(stack.save(new CompoundTag())); }

    private static ItemStack cut(ItemStack stack, TraitEntry row) {
        return ItemMechanicInspector.severItemTrait(stack, row.kind(), row.traitBit(), row.keyId());
    }

    private static boolean nativeRow(TraitEntry row) {
        return row.kind() == KIND_ITEM_SPECIAL && row.keyId().startsWith(PREFIX);
    }

    private static boolean component(TraitEntry row) {
        return row.kind() == KIND_ITEM_FOOD && "food".equals(row.keyId())
                || row.kind() == KIND_ITEM_SPECIAL && (row.keyId().startsWith("food_effect:")
                || row.keyId().equals("food_always_eat"));
    }

    private static CompoundTag nbt(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().copy() : new CompoundTag();
    }

    private static CompoundTag caps(ItemStack stack) {
        return stack.serializeNBT().getCompound("ForgeCaps");
    }

    private static final class Row {
        final ResourceLocation id;
        final String key;
        String itemClass = "", stage = "default_stack", status = "", reason = "", rejection = "";
        boolean available, edible, candidate, tagged, forgeCaps, entry, legacy, componentsLocked, severed,
                disabled, oldBlocked, duplicateBlocked, grafted, direct, reloaded, source, hostLocked, returned, noSecondReturn;
        int componentCount;
        Profile profile;

        Row(ResourceLocation id) {
            this.id = id;
            key = PREFIX + id;
        }

        void stop(String result, String why) {
            status = result;
            reason = why;
        }

        void sample(GameTestHelper h) {
            try {
                var item = Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id));
                itemClass = item.getClass().getName();
                if (!item.isEnabled(h.getLevel().enabledFeatures())) { stop("NO_CONTROL", "disabled"); return; }
                var base = item.getDefaultInstance();
                if (base.isEmpty()) { stop("NO_CONTROL", "empty_default"); return; }
                if (!base.is(item)) { stop("NO_CONTROL", "substituted_default"); return; }
                available = true;
                inspect(base.copy());
            } catch (Broken failure) {
                stop("INVARIANT", failure.getMessage());
            } catch (RuntimeException | LinkageError | AssertionError failure) {
                String text = failure.toString().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
                stop("ERROR", text.substring(0, Math.min(240, text.length())));
                AboveTheMemeMod.LOGGER.error("MEAL_SCAN_ERROR item={} stage={}", id, stage, failure);
            }
        }

        private void identity(CompoundTag data) {
            require(data != null && JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(data.getString(JsonTraitPaperItem.TAG_PAPER_KIND)),
                    "wrong_paper_kind");
            require(key.equals(data.getString(JsonTraitPaperItem.TAG_KEY_ID)), "wrong_native_meal_key");
            require(id.toString().equals(data.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)), "wrong_source_item");
        }

        private void same(CompoundTag data, CompoundTag expected) {
            identity(data);
            for (String field : List.of(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, "source_item_caps"))
                require(Objects.equals(data.get(field), expected.get(field)), "changed_" + field);
        }

        private void preview(ItemStack host, ItemStack original) {
            var proxy = NativeMeal.preview(host);
            require(proxy.is(original.getItem()) && proxy.getCount() == 1, "wrong_preview");
            require(nbt(proxy).equals(nbt(original)), "changed_source_nbt");
            require(caps(proxy).equals(caps(original)), "changed_source_caps");
            profile.compare(proxy);
        }

        // Test the server-side entry points as well as the UI. Each trial uses
        // an independent donor to avoid a later refusal masking an earlier bug.
        private void componentsFirst(ItemStack original, List<TraitEntry> parts, TraitEntry meal) {
            for (var part : parts) {
                var copy = original.copy();
                require(!cut(copy, part).isEmpty(), "legacy_component_refused_" + part.keyId());
                var after = saved(copy);
                require(ItemMechanicInspector.collectItemEntries(after).stream()
                        .noneMatch(e -> nativeRow(e) && !e.severed()), "whole_still_listed_after_" + part.keyId());
                require(cut(after, meal).isEmpty(), "whole_after_" + part.keyId());
            }
        }

        private void noFurtherCuts(ItemStack target, List<TraitEntry> parts, TraitEntry meal) {
            require(ItemMechanicInspector.collectItemEntries(target).stream()
                    .noneMatch(e -> !e.severed() && (nativeRow(e) || component(e))), "meal_still_listed");
            for (var part : parts)
                require(cut(target.copy(), part).isEmpty(), "recut_" + part.keyId());
            require(cut(target.copy(), meal).isEmpty(), "duplicate_native_meal");
        }

        private void inspect(ItemStack original) {
            stage = "native_properties";
            edible = original.isEdible();
            var food = edible ? original.getFoodProperties(null) : null;
            candidate = edible && food != null;
            if (candidate) {
                tagged = original.hasTag();
                forgeCaps = !caps(original).isEmpty();
                profile = Profile.read(original, food);
            }
            stage = "collect";
            var rows = ItemMechanicInspector.collectItemEntries(original);
            var whole = rows.stream().filter(KnifeNativeMealCoverageGameTest::nativeRow).toList();
            require(whole.size() <= 1, "duplicate_meal_rows");
            if (!whole.isEmpty()) require(key.equals(whole.get(0).keyId()), "wrong_meal_row");
            entry = !whole.isEmpty() && !whole.get(0).severed();
            if (!candidate) {
                require(!entry, "meal_entry_without_food");
                stop(edible ? "NO_CONTROL" : "NOT_FOOD", edible ? "missing_food_properties" : "not_edible");
                return;
            }
            var parts = rows.stream().filter(e -> component(e) && !e.severed()).toList();
            legacy = parts.stream().anyMatch(e -> e.kind() == KIND_ITEM_FOOD);
            componentCount = parts.size();
            stage = "protection";
            rejection = Objects.requireNonNull(NativeMeal.rejection(original));
            if (!rejection.isEmpty()) {
                require(!entry, "unsafe_entry_enabled");
                var donor = original.copy();
                require(ItemMechanicInspector.severItemTrait(donor, KIND_ITEM_SPECIAL, 0, key).isEmpty(),
                        "unsafe_cut_accepted");
                require(donor.is(original.getItem()) && donor.getCount() == original.getCount() && donor.isEdible(),
                        "rejection_changed_item");
                stop("REJECTED", "rejected_by_policy");
                return;
            }
            if (!entry) { stop("UNSUPPORTED", "no_native_meal_row"); return; }
            if (!legacy) { stop("NO_CONTROL", "missing_legacy_row"); return; }
            var meal = whole.get(0);
            stage = "native_repeat";
            var baseline = original.copy();
            if (!profile.equals(Profile.read(baseline, baseline.getFoodProperties(null)))) {
                stop("NO_CONTROL", "unstable_native_properties");
                return;
            }
            stage = "components_first";
            componentsFirst(original, parts, meal);
            componentsLocked = true;

            stage = "sever";
            var donor = original.copy();
            var paper = cut(donor, meal);
            require(donor.is(original.getItem()) && donor.getCount() == original.getCount(), "changed_donor");
            if (paper.isEmpty()) {
                require(donor.isEdible(), "rejection_disabled_item");
                stop("UNSUPPORTED", "sever_rejected");
                return;
            }
            require(paper.getCount() == 1 && paper.getItem() instanceof JsonTraitPaperItem, "bad_paper");
            identity(paper.getTag());
            var expected = paper.getTag().copy();
            severed = true;
            stage = "source_lock";
            var savedDonor = saved(donor);
            require(!donor.isEdible() && !savedDonor.isEdible(), "original_still_edible");
            disabled = true;
            noFurtherCuts(savedDonor, parts, meal);
            oldBlocked = true;
            require(cut(donor, meal).isEmpty(), "duplicate_meal_cut");
            duplicateBlocked = true;

            stage = "graft";
            var host = new ItemStack(Items.STICK);
            require(!host.isEdible() && NativeMeal.preview(host).isEmpty(), "stick_already_edible");
            var sheet = saved(paper);
            same(sheet.getTag(), expected);
            if (!ConceptItemGrafting.graftTraitOntoItem(host, sheet)) {
                require(!host.isEdible() && !ConceptItemGrafting.hasAnyGraft(host), "partial_graft");
                stop("UNSUPPORTED", "graft_rejected");
                return;
            }
            grafted = true;
            stage = "direct_queries";
            profile.compare(host);
            direct = true;
            stage = "host_reload";
            var loaded = saved(host);
            require(loaded.is(Items.STICK) && loaded.getCount() == 1, "lost_stick");
            var list = ConceptItemGrafting.getGraftedTraitsTag(loaded);
            require(list.size() == 1 && key.equals(list.getCompound(0).getString("keyId")), "wrong_host_record");
            same(list.getCompound(0).getCompound("paperTag"), expected);
            profile.compare(loaded);
            reloaded = true;
            stage = "preview";
            preview(host, original);
            preview(loaded, original);
            source = true;
            stage = "host_lock";
            noFurtherCuts(loaded, parts, meal);
            require(ItemMechanicInspector.severItemTrait(loaded.copy(), KIND_ITEM_SPECIAL, 0,
                    PREFIX + "minecraft:stick").isEmpty(), "stick_as_new_donor");
            hostLocked = true;

            stage = "ungraft";
            var removable = ItemMechanicInspector.collectItemEntries(loaded).stream()
                    .filter(e -> e.kind() == KIND_ITEM_SPECIAL && "ungraft:0".equals(e.keyId()) && !e.severed()).toList();
            require(removable.size() == 1, "bad_cutback_row");
            var back = cut(loaded, removable.get(0));
            require(back.getCount() == 1 && back.getItem() instanceof JsonTraitPaperItem, "bad_cutback_paper");
            same(saved(back).getTag(), expected);
            var restored = saved(loaded);
            require(loaded.is(Items.STICK) && loaded.getCount() == 1 && !ConceptItemGrafting.hasAnyGraft(loaded),
                    "changed_or_still_grafted");
            require(!loaded.isEdible() && !restored.isEdible() && NativeMeal.preview(loaded).isEmpty()
                    && NativeMeal.preview(restored).isEmpty(), "stick_still_edible");
            returned = true;
            stage = "duplicate_return";
            require(cut(restored, removable.get(0)).isEmpty(), "duplicate_cutback");
            noSecondReturn = true;
            stage = "complete";
            stop("PASS", "");
        }

        String detail() {
            var p = profile;
            return String.join("\t", id.getNamespace(), id.toString(), itemClass, bit(available), bit(edible), bit(candidate),
                    p == null ? "" : Integer.toString(p.nutrition), p == null ? "" : Float.toString(p.saturation),
                    bit(p != null && p.always), bit(p != null && p.fast), bit(p != null && p.meat),
                    p == null ? "" : p.animation.name(), p == null ? "" : Integer.toString(p.duration),
                    p == null ? "" : p.effects.stream().map(Effect::encode).collect(Collectors.joining(",")),
                    bit(p != null && p.harmful()), bit(tagged), bit(forgeCaps), bit(entry), bit(legacy),
                    Integer.toString(componentCount), bit(componentsLocked), bit(severed), bit(disabled), bit(oldBlocked),
                    bit(duplicateBlocked), bit(grafted), bit(direct), bit(reloaded), bit(source), bit(hostLocked),
                    bit(returned), bit(noSecondReturn), status, stage, reason, rejection);
        }
    }

    private static final class Scan {
        final List<ResourceLocation> ids = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getValue() != Items.AIR).map(e -> e.getKey().location())
                .filter(id -> !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID))
                .sorted().toList();
        final List<String> lines = new ArrayList<>();
        final Map<String, Integer> counts = new TreeMap<>(), rejections = new TreeMap<>(), animations = new TreeMap<>();
        String firstFailure = "";
        int next, candidates, offered, passed, withEffects, harmful, components;

        Scan() {
            lines.add("namespace\titem\titem_class\tavailable\tedible\tcandidate\tnutrition\tsaturation"
                    + "\talways_eat\tfast_food\tmeat\tanimation\tuse_ticks\teffects\tharmful\tnbt\tforge_caps"
                    + "\tmeal_row\tfood_row\tcomponents\tcomponents_locked\tsevered\toriginal_disabled"
                    + "\tfood_blocked\tno_duplicate_cut\tgrafted\tdirect_match\treloaded_match\tpreview_match"
                    + "\thost_locked\treturned\tno_duplicate_return\tstatus\tstage\treason\trejection");
        }

        void control(GameTestHelper h, ItemStack stack, String expected) {
            Row row = new Row(ForgeRegistries.ITEMS.getKey(stack.getItem()));
            row.sample(h);
            if (!expected.equals(row.status) && firstFailure.isEmpty())
                firstFailure = "Control " + row.id + " " + row.status + " " + row.stage + " " + row.reason + " " + row.rejection;
        }

        void batch(GameTestHelper h) {
            if (next == 0) {
                for (var item : List.of(Items.APPLE, Items.GOLDEN_APPLE, Items.ROTTEN_FLESH, Items.DRIED_KELP))
                    control(h, new ItemStack(item), "PASS");
                control(h, new ItemStack(Items.STICK), "NOT_FOOD");
            }
            int end = Math.min(next + 96, ids.size());
            long deadline = System.nanoTime() + 12_000_000L;
            while (next < end) {
                Row row = new Row(ids.get(next++));
                row.sample(h);
                lines.add(row.detail());
                counts.merge(row.status, 1, Integer::sum);
                if (row.candidate) candidates++;
                if (row.entry) offered++;
                if ("REJECTED".equals(row.status)) rejections.merge(row.rejection, 1, Integer::sum);
                if ("PASS".equals(row.status)) {
                    passed++;
                    animations.merge(row.profile.animation.name(), 1, Integer::sum);
                    if (!row.profile.effects.isEmpty()) withEffects++;
                    if (row.profile.harmful()) harmful++;
                    components += row.componentCount;
                }
                if (firstFailure.isEmpty() && ("INVARIANT".equals(row.status) || "ERROR".equals(row.status)))
                    firstFailure = row.id + " " + row.stage + " " + row.reason;
                if (System.nanoTime() >= deadline) break;
            }
            if (next < ids.size()) h.runAfterDelay(1, () -> batch(h));
            else finish(h);
        }

        void finish(GameTestHelper h) {
            try {
                Files.write(REPORT, lines, StandardCharsets.UTF_8);
            } catch (IOException failure) {
                h.fail("Cannot export native meal census " + failure);
                return;
            }
            AboveTheMemeMod.LOGGER.info("MEAL_COVERAGE scanned={} candidates={} rows={} passed={} with_effects={} "
                            + "harmful={} component_checks={} animations={} rejections={} result={} report={}",
                    ids.size(), candidates, offered, passed, withEffects, harmful, components, animations, rejections,
                    counts, REPORT.toAbsolutePath());
            h.assertTrue(lines.size() == ids.size() + 1, "Incomplete native meal census");
            h.assertTrue(firstFailure.isEmpty(), "Meal coverage failure " + firstFailure + " (see " + REPORT + ")");
            h.succeed();
        }
    }
}

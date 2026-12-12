package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Independent recipe census. A PASS proves the sampled Ingredient predicates,
 * not recipe assembly, machine admission or ingredient consumption. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeIngredientCoverageGameTest {
    private static final Path REPORT = Path.of("knife-ingredient-coverage.tsv");
    private static final List<Item> CARRIERS = List.of(Items.STICK, Items.PAPER, Items.FLINT,
            Items.GLASS, Items.BOWL, Items.APPLE, Items.STRING, Items.FEATHER);

    @GameTest(template = "arena", batch = "knife_ingredient_coverage", timeoutTicks = 1800)
    public static void testLoadedRecipeIngredientTransfers(GameTestHelper h) {
        new Scan(h).batch(h);
    }

    private static boolean external(ResourceLocation id) {
        return !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID);
    }

    private static String bit(boolean value) { return value ? "1" : "0"; }

    private static String reason(Throwable failure) {
        String text = failure.toString().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
        return text.substring(0, Math.min(240, text.length()));
    }

    private static ItemStack reload(ItemStack stack) {
        return ItemStack.of(stack.save(new CompoundTag()));
    }

    private static ItemStack cut(ItemStack stack, TraitEntry row) {
        return ItemMechanicInspector.severItemTrait(stack, row.kind(), row.traitBit(), row.keyId());
    }

    private static List<TraitEntry> ingredients(ItemStack stack) {
        return ItemMechanicInspector.collectItemEntries(stack).stream()
                .filter(e -> e.kind() == KIND_ITEM_SPECIAL && e.keyId().startsWith("ingredient:")).toList();
    }

    private static final class Broken extends RuntimeException {
        Broken(String message) { super(message); }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new Broken(message);
    }

    // Prefixes cannot occur in registered ResourceLocations. A serializer is
    // useful for grouping but must never masquerade as a registered recipe type.
    private record Reference(ResourceLocation recipe, String type, int slot, Ingredient predicate) {}

    private static final class Row {
        final ResourceLocation id;
        final List<Reference> refs;
        final String key;
        final Set<ResourceLocation> recipes = new HashSet<>();
        final Set<String> types = new TreeSet<>(), checked = new TreeSet<>(), passed = new TreeSet<>();
        final Set<String> carriers = new TreeSet<>();
        Reference example, active, failed;
        String status = "", stage = "default_stack", reason = "";
        boolean available, material, entry;
        int matches, controls, custom, severed, blocked, grafted, inherited, returned, released, successful;

        Row(ResourceLocation id, List<Reference> refs) {
            this.id = id;
            this.refs = refs;
            this.key = "ingredient:" + id;
            for (Reference ref : refs) recipes.add(ref.recipe());
            if (!refs.isEmpty()) example = refs.get(0);
        }

        private void stop(String result, String why) {
            status = result;
            reason = why;
        }

        void sample(GameTestHelper h, Item item) {
            try {
                if (!item.isEnabled(h.getLevel().enabledFeatures())) { stop("NO_CONTROL", "disabled"); return; }
                var original = item.getDefaultInstance();
                if (original.isEmpty()) { stop("NO_CONTROL", "empty_default"); return; }
                if (!original.is(item)) { stop("NO_CONTROL", "substituted_default"); return; }
                available = true;
                inspect(original.copy());
            } catch (Broken violation) {
                stop("INVARIANT", violation.getMessage());
            } catch (RuntimeException | LinkageError | AssertionError error) {
                stop("ERROR", reason(error));
                AboveTheMemeMod.LOGGER.error("INGREDIENT_TEST_ERROR item={} stage={} recipe={} slot={}",
                        id, stage, active == null ? "" : active.recipe(), active == null ? -1 : active.slot(), error);
            }
        }

        private void inspect(ItemStack original) {
            stage = "collect";
            var rows = ingredients(original);
            require(rows.size() <= 1, "duplicate_ingredient_rows");
            entry = !rows.isEmpty();
            if (entry) require(key.equals(rows.get(0).keyId()), "wrong_ingredient_row");
            if (refs.isEmpty()) {
                stop("NO_REFERENCE", entry ? "row_without_listed_input" : "not_listed");
                return;
            }

            // A tag may already accept the stick. Group by the first carrier rejected
            // by each original predicate and reuse one independent transfer per group.
            stage = "native_test";
            Map<Item, List<Reference>> groups = new LinkedHashMap<>();
            for (Reference ref : refs) {
                active = ref;
                if (!ref.predicate().test(original.copy())) continue;
                if (matches++ == 0) example = ref;
                material = true;
                types.add(ref.type());
                for (Item carrier : CARRIERS) {
                    if (original.is(carrier) || ref.predicate().test(new ItemStack(carrier))) continue;
                    if (controls++ == 0) example = ref;
                    if (!ref.predicate().isVanilla()) custom++;
                    checked.add(ref.type());
                    carriers.add(Objects.requireNonNull(ForgeRegistries.ITEMS.getKey(carrier)).toString());
                    groups.computeIfAbsent(carrier, k -> new ArrayList<>()).add(ref);
                    break;
                }
            }
            active = null;
            if (!material) { stop("NO_CONTROL", "default_did_not_match"); return; }
            if (groups.isEmpty()) { stop("NO_CONTROL", "no_negative_carrier"); return; }
            stage = "collect";
            if (!entry) { stop("UNSUPPORTED", "no_ingredient_row"); return; }
            var row = rows.get(0);
            if (row.severed()) { stop("UNSUPPORTED", "already_severed_default"); return; }
            for (var group : groups.entrySet()) {
                if (!transfer(original.copy(), row, group.getKey(), group.getValue())) return;
            }
            active = null;
            stage = "predicate_check";
            require(failed == null && successful == controls, blocked < controls ? "source_still_matches"
                    : inherited < controls ? "graft_no_match" : "removed_still_matches");
            stage = "complete";
            if (controls < matches) stop("PARTIAL", "some_inputs_lack_negative_carrier");
            else stop("PASS", "");
        }

        private void identity(CompoundTag tag) {
            require(tag != null && JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND)),
                    "wrong_paper_kind");
            require(key.equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID)), "wrong_ingredient_key");
            require(id.toString().equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)), "wrong_source_item");
        }

        private void same(CompoundTag actual, CompoundTag original) {
            identity(actual);
            for (String key : List.of(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, "source_item_caps"))
                require(Objects.equals(actual.get(key), original.get(key)), "changed_" + key);
        }

        private boolean transfer(ItemStack donor, TraitEntry row, Item carrier, List<Reference> tests) {
            stage = "sever";
            active = tests.get(0);
            var item = donor.getItem();
            int count = donor.getCount();
            boolean power = ItemMechanicInspector.isSpecialSevered(donor);
            var paper = cut(donor, row);
            require(donor.is(item) && donor.getCount() == count, "changed_donor");
            require(power == ItemMechanicInspector.isSpecialSevered(donor), "changed_item_power");
            if (paper.isEmpty()) {
                for (Reference ref : tests) {
                    active = ref;
                    require(ref.predicate().test(donor), "rejected_but_disabled");
                }
                stop("UNSUPPORTED", "sever_rejected");
                return false;
            }
            require(paper.getCount() == 1 && paper.getItem() instanceof JsonTraitPaperItem, "bad_paper");
            var saved = reload(paper);
            identity(saved.getTag());
            var expected = saved.getTag().copy();
            var savedDonor = reload(donor);
            require(savedDonor.is(item) && savedDonor.getCount() == count, "lost_donor_after_save");
            require(ingredients(savedDonor).stream().noneMatch(e -> !e.severed()), "duplicate_ingredient_row");
            require(cut(savedDonor, row).isEmpty(), "duplicate_source_cut");
            severed += tests.size();

            stage = "graft";
            var host = new ItemStack(carrier);
            if (!ConceptItemGrafting.graftTraitOntoItem(host, saved)) {
                require(!ConceptItemGrafting.hasAnyGraft(host), "partial_graft");
                stop("UNSUPPORTED", "graft_rejected");
                return false;
            }
            var savedHost = reload(host);
            var list = ConceptItemGrafting.getGraftedTraitsTag(savedHost);
            require(list.size() == 1 && key.equals(list.getCompound(0).getString("keyId")), "wrong_host_record");
            same(list.getCompound(0).getCompound("paperTag"), expected);
            grafted += tests.size();

            stage = "test_graft";
            boolean[] both = new boolean[tests.size()];
            for (int i = 0; i < tests.size(); i++) {
                active = tests.get(i);
                var predicate = active.predicate();
                boolean off = !predicate.test(donor) && !predicate.test(savedDonor);
                boolean on = predicate.test(host) && predicate.test(savedHost);
                if (off) blocked++;
                if (on) inherited++;
                both[i] = off && on;
                if (!both[i] && failed == null) failed = active;
            }

            stage = "ungraft";
            var removable = ItemMechanicInspector.collectItemEntries(savedHost).stream()
                    .filter(e -> e.kind() == KIND_ITEM_SPECIAL && "ungraft:0".equals(e.keyId()) && !e.severed()).toList();
            require(removable.size() == 1, "bad_cutback_row");
            var back = cut(savedHost, removable.get(0));
            require(back.getCount() == 1 && back.getItem() instanceof JsonTraitPaperItem, "bad_cutback_paper");
            same(reload(back).getTag(), expected);
            require(savedHost.is(carrier) && savedHost.getCount() == 1 && !ConceptItemGrafting.hasAnyGraft(savedHost),
                    "changed_or_still_grafted");
            var restored = reload(savedHost);
            require(cut(restored, removable.get(0)).isEmpty(), "duplicate_cutback");
            returned += tests.size();

            stage = "test_cutback";
            for (int i = 0; i < tests.size(); i++) {
                active = tests.get(i);
                var predicate = active.predicate();
                if (predicate.test(savedHost) || predicate.test(restored)) {
                    if (failed == null) failed = active;
                    continue;
                }
                released++;
                if (both[i]) {
                    successful++;
                    passed.add(active.type());
                }
            }
            return true;
        }

        private String complete(int count) { return bit(controls > 0 && controls == count); }

        String detail() {
            var ref = failed != null ? failed : active != null ? active : example;
            return String.join("\t", id.getNamespace(), id.toString(), bit(available), bit(!refs.isEmpty()), bit(material),
                    Integer.toString(recipes.size()), String.join(",", types), ref == null ? "" : ref.recipe().toString(),
                    ref == null ? "" : ref.type(), ref == null ? "" : Integer.toString(ref.slot()),
                    ref == null ? "" : ref.predicate().getClass().getName(), String.join(",", carriers),
                    String.join(",", checked), String.join(",", passed), bit(entry), complete(severed), complete(blocked),
                    complete(grafted), complete(inherited), complete(returned), complete(released), status, stage, reason,
                    Integer.toString(refs.size()), Integer.toString(matches), Integer.toString(controls), Integer.toString(custom),
                    Integer.toString(blocked), Integer.toString(inherited), Integer.toString(released), Integer.toString(successful));
        }
    }

    private static final class Scan {
        private final List<ResourceLocation> ids = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getValue() != Items.AIR).map(e -> e.getKey().location())
                .filter(KnifeIngredientCoverageGameTest::external).sorted().toList();
        private final List<Recipe<?>> recipes;
        private final Map<Item, List<Reference>> references = new HashMap<>();
        private final Map<String, Integer> counters = new TreeMap<>();
        private final Map<String, Integer> fallbackTypes = new TreeMap<>();
        private int registeredTypes, serializerTypes, unnamedTypes;
        private final List<String> lines = new ArrayList<>();
        private String firstFailure = "";
        private int read, emptyRecipes, emptyPredicates, indexErrors, next, listed, materials, offered;
        private long matches, controls, successful, custom;
        private boolean controlReady;

        Scan(GameTestHelper h) {
            recipes = new ArrayList<>(h.getLevel().getRecipeManager().getRecipes());
            recipes.sort(Comparator.comparing(Recipe::getId));
            lines.add("namespace\titem\tavailable\tlisted\tmaterial\trecipe_count\trecipe_types"
                    + "\texample_recipe\texample_type\tslot\tingredient_class\tcarrier\tchecked_types"
                    + "\tpassed_types\tingredient_row\tsevered\toriginal_blocked\tgrafted\tinherited_match"
                    + "\treturned\tcarrier_rejected\tstatus\tstage\treason\tlisted_inputs\tnative_matches\tcontrols"
                    + "\tcustom_inputs\tblocked_inputs\tinherited_inputs\treleased_inputs\tpassed_inputs");
        }

        private void recordError(Recipe<?> recipe, String step, int slot, Throwable error) {
            indexErrors++;
            if (firstFailure.isEmpty())
                firstFailure = recipe.getId() + " " + step + " slot " + slot + " " + reason(error);
            AboveTheMemeMod.LOGGER.error("INGREDIENT_SCAN_ERROR recipe={} step={} slot={}", recipe.getId(), step, slot, error);
        }

        private String typeLabel(Recipe<?> recipe) {
            try {
                var type = recipe.getType();
                var id = type == null ? null : ForgeRegistries.RECIPE_TYPES.getKey(type);
                if (id != null) {
                    registeredTypes++;
                    return id.toString();
                }
            } catch (RuntimeException | LinkageError | AssertionError error) {
                recordError(recipe, "recipe_type", -1, error);
            }
            try {
                var serializer = recipe.getSerializer();
                var id = serializer == null ? null : ForgeRegistries.RECIPE_SERIALIZERS.getKey(serializer);
                if (id != null) {
                    serializerTypes++;
                    String name = "@serializer:" + id;
                    fallbackTypes.merge(name, 1, Integer::sum);
                    return name;
                }
            } catch (RuntimeException | LinkageError | AssertionError error) {
                recordError(recipe, "serializer", -1, error);
            }
            unnamedTypes++;
            String name = "@unregistered:" + recipe.getId().getNamespace();
            fallbackTypes.merge(name, 1, Integer::sum);
            return name;
        }

        // Use the live recipe ingredients themselves as the oracle. No call to the
        // mod's material index or registration hooks belongs in this test.
        private void readRecipe(Recipe<?> recipe) {
            int slot = -1;
            try {
                var ingredients = recipe.getIngredients();
                if (ingredients.isEmpty()) { emptyRecipes++; return; }
                String type = typeLabel(recipe);
                for (Ingredient ingredient : ingredients) {
                    slot++;
                    if (ingredient.isEmpty()) continue;
                    var values = ingredient.getItems();
                    if (values.length == 0) { emptyPredicates++; continue; }
                    var ref = new Reference(recipe.getId(), type, slot, ingredient);
                    Set<Item> seen = new HashSet<>();
                    for (var stack : values) {
                        if (stack.isEmpty() || !seen.add(stack.getItem())) continue;
                        var item = stack.getItem();
                        var id = Objects.requireNonNull(ForgeRegistries.ITEMS.getKey(item));
                        if (item == Items.IRON_INGOT || external(id))
                            references.computeIfAbsent(item, key -> new ArrayList<>()).add(ref);
                    }
                }
            } catch (RuntimeException | LinkageError | AssertionError error) {
                recordError(recipe, "ingredients", slot, error);
            }
        }

        private Row sample(GameTestHelper h, ResourceLocation id) {
            var item = ForgeRegistries.ITEMS.getValue(id);
            var row = new Row(id, references.getOrDefault(item, List.of()));
            row.sample(h, item);
            return row;
        }

        void batch(GameTestHelper h) {
            long deadline = System.nanoTime() + 12_000_000L;
            while (read < recipes.size()) {
                readRecipe(recipes.get(read++));
                if (System.nanoTime() >= deadline) {
                    h.runAfterDelay(1, () -> batch(h));
                    return;
                }
            }
            if (!controlReady) {
                controlReady = true;
                Row control = sample(h, ForgeRegistries.ITEMS.getKey(Items.IRON_INGOT));
                if (!"PASS".equals(control.status) && firstFailure.isEmpty())
                    firstFailure = "Iron ingot control " + control.status + " " + control.stage + " " + control.reason;
            }
            int end = Math.min(next + 96, ids.size());
            while (next < end) {
                Row row = sample(h, ids.get(next++));
                lines.add(row.detail());
                counters.merge(row.status, 1, Integer::sum);
                if (!row.refs.isEmpty()) listed++;
                if (row.material) materials++;
                if (row.entry) offered++;
                matches += row.matches;
                controls += row.controls;
                successful += row.successful;
                custom += row.custom;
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
            } catch (IOException error) {
                h.fail("Could not export ingredient census " + error);
                return;
            }
            AboveTheMemeMod.LOGGER.info("INGREDIENT_RECIPE_TYPES registered={} serializer_fallback={} unregistered={} "
                            + "empty_recipes={} fallback_recipes_by_label={}",
                    registeredTypes, serializerTypes, unnamedTypes, emptyRecipes, fallbackTypes);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_COVERAGE recipes={} empty_recipes={} empty_predicates={} index_errors={} "
                            + "scanned={} listed={} materials={} rows={} native_matches={} controls={} custom_inputs={} passed_inputs={} result={} report={}",
                    recipes.size(), emptyRecipes, emptyPredicates, indexErrors, ids.size(), listed, materials, offered,
                    matches, controls, custom, successful, counters, REPORT.toAbsolutePath());
            h.assertTrue(lines.size() == ids.size() + 1, "Incomplete ingredient census");
            h.assertTrue(firstFailure.isEmpty(), "Ingredient coverage failure " + firstFailure + " (see " + REPORT + ")");
            h.assertTrue(registeredTypes + serializerTypes + unnamedTypes + emptyRecipes == recipes.size(),
                    "Incomplete recipe type accounting");
            h.succeed();
        }
    }
}

package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.InheritanceEngine;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ItemPowerActivation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_PAPER_KIND;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Registry census plus a storage round trip. Never equips, uses, ticks, or attacks with a sampled item. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemCoverageGameTest {
    private static final String CAPS = "source_item_caps";
    private static final String DETAIL = "knife-item-coverage.tsv";
    private static final String SUMMARY = "knife-item-coverage-summary.tsv";

    @GameTest(template = "arena", batch = "knife_item_coverage", timeoutTicks = 1800)
    public static void externalItemPowerRoundTrips(GameTestHelper h) {
        var scan = new Scan();
        // Keep a nonempty, nested material control even on packs containing no custom items.
        var control = new Row(ForgeRegistries.ITEMS.getKey(Items.ELYTRA));
        var wings = new ItemStack(Items.ELYTRA);
        wings.setDamageValue(29);
        var probe = new CompoundTag();
        probe.putIntArray("charge", new int[]{3, 7, 19});
        probe.putString("skin", "样本");
        wings.getOrCreateTag().put("coverage_probe", probe);
        control.inspect(wings);
        h.assertTrue(control.returned && control.nbt, "Control lost tagged wings material: " + control.reason);
        var plain = new Row(ForgeRegistries.ITEMS.getKey(Items.STICK));
        plain.inspect(new ItemStack(Items.STICK));
        h.assertTrue(!plain.power, "Physical or decorative traits counted as an item power");
        scan.batch(h);
    }

    private static boolean external(String ns) {
        return !ns.equals("minecraft") && !ns.equals(AboveTheMemeMod.MOD_ID);
    }

    private record Hooks(List<String> all, List<String> custom) {}

    private static final class Scan {
        final List<ResourceLocation> ids = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getValue() != Items.AIR).map(e -> e.getKey().location())
                .filter(id -> external(id.getNamespace())).sorted().toList();
        final Map<Class<?>, Hooks> profiles = new HashMap<>();
        final Map<String, Map<String, Counts>> totals = new TreeMap<>();
        final List<String> details = new ArrayList<>();
        Method capability, slots;
        String curioError = "";
        int next;
        String broken = "";

        Scan() {
            details.add("namespace\titem\tavailable\thooks\tcustom_hooks\twearable\tcurio_identified\tcurio_capability\tcurio_slots\tcurio_tags\tcurio_error"
                    + "\tmechanism\tpower_row\tsevered\tgrafted\treturned\tnbt\tforge_caps\tstatus\treason");
            for (var mod : ModList.get().getMods()) {
                String id = mod.getModId();
                if (external(id) && !"forge".equals(id)) count(id, "ALL");
            }
            count("*", "ALL");
            if (ModList.get().isLoaded("curios")) {
                try {
                    var api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                    capability = api.getMethod("getCurio", ItemStack.class);
                    slots = api.getMethod("getItemStackSlots", ItemStack.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError error) {
                    curioError = reason(error);
                }
            }
        }

        private Hooks hooks(Item item) {
            return profiles.computeIfAbsent(item.getClass(), type -> new Hooks(
                    ItemCallbacks.hookNames(item).stream().sorted().toList(),
                    ItemCallbacks.customHookNames(item).stream().sorted().toList()));
        }

        // Ask Curios itself on the unmodified default stack. Tags and declared slots
        // alone are not evidence of a working capability.
        private void curio(Row row, ItemStack source) {
            row.curioError = curioError;
            if (capability == null) return;
            try {
                row.curio = ((LazyOptional<?>) capability.invoke(null, source)).resolve().isPresent();
                row.tags = source.getTags().map(t -> t.location()).filter(id -> id.getNamespace().equals("curios"))
                        .map(ResourceLocation::getPath).sorted().toList();
                if (slots != null) row.slots = ((Map<?, ?>) slots.invoke(null, source, false)).keySet().stream()
                        .map(Object::toString).filter(s -> !s.isBlank()).sorted().toList();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError | AssertionError error) {
                row.curioError = reason(error);
            }
        }

        private Row sample(GameTestHelper h, ResourceLocation id) {
            Row row = new Row(id);
            try {
                var item = ForgeRegistries.ITEMS.getValue(id);
                if (item == null || !item.isEnabled(h.getLevel().enabledFeatures())) return row.stop("SKIP", "disabled");
                row.stage = "default_stack";
                var source = item.getDefaultInstance();
                if (source.isEmpty()) return row.stop("SKIP", "empty_default");
                if (!source.is(item)) return row.stop("SKIP", "substituted_default");
                row.available = true;
                row.stage = "curio";
                curio(row, source);
                row.stage = "hooks";
                row.hooks = hooks(item);
                row.equipOnly = row.hooks.all.equals(List.of("USE")) && ItemCallbacks.defaultArmorUse(item);
                row.stage = "engine";
                var plan = InheritanceEngine.inspect(source);
                row.wearable = plan.wearable();
                row.accessory = !plan.accessory().isEmpty();
                row.inspect(source.copy());
            } catch (Broken failure) {
                row.stop("INVARIANT", row.stage + ":" + failure.getMessage());
                if (broken.isEmpty()) broken = id + " " + row.reason;
            } catch (RuntimeException | LinkageError | AssertionError error) {
                row.stop("ERROR", row.stage + ":" + reason(error));
            }
            return row;
        }

        Counts count(String ns, String group) {
            return totals.computeIfAbsent(ns, k -> new TreeMap<>()).computeIfAbsent(group, k -> new Counts());
        }

        void add(Row row) {
            details.add(row.detail());
            Set<String> groups = new TreeSet<>(row.hooks.all);
            groups.add("ALL");
            if (row.mechanism()) groups.add("MECHANISM");
            if (!row.hooks.all.isEmpty()) groups.add("ANY_HOOK");
            if (!row.hooks.custom.isEmpty()) groups.add("CUSTOM_HOOK");
            if (row.equipOnly && !row.mechanism()) groups.add("EQUIP_ONLY");
            if (!row.wearable.isEmpty()) groups.add("WEARABLE");
            if (row.accessory) groups.add("CURIO_IDENTIFIED");
            if (row.curio && !row.slots.isEmpty() && !row.accessory) groups.add("CURIO_MISSED");
            if (row.curio) groups.add("CURIO_CAPABILITY");
            if (row.curio && !row.slots.isEmpty()) groups.add("CURIO_SLOT");
            if (!row.curio && !row.tags.isEmpty()) groups.add("CURIO_TAG_ONLY");
            if (!row.curioError.isEmpty()) groups.add("CURIO_ERROR");
            for (var group : groups) {
                count(row.id.getNamespace(), group).add(row);
                count("*", group).add(row);
            }
        }

        void batch(GameTestHelper h) {
            int end = Math.min(next + 96, ids.size());
            long deadline = System.nanoTime() + 12_000_000L;
            while (next < end) {
                add(sample(h, ids.get(next++)));
                if (System.nanoTime() >= deadline) break;
            }
            if (next < ids.size()) h.runAfterDelay(1, () -> batch(h));
            else finish(h);
        }

        void finish(GameTestHelper h) {
            var summary = new ArrayList<String>();
            summary.add("namespace\tgroup\tregistered\tavailable\tmechanisms\tpower_rows\tsevered\tgrafted\treturned"
                    + "\tmechanisms_returned\tnbt_returned\tcaps_returned\tunsupported\terrors\tinvariants");
            totals.forEach((ns, groups) -> groups.forEach((key, c) -> summary.add(ns + "\t" + key + "\t" + c)));
            try {
                Files.write(Path.of(DETAIL), details, StandardCharsets.UTF_8);
                Files.write(Path.of(SUMMARY), summary, StandardCharsets.UTF_8);
            } catch (IOException error) {
                h.fail("Failed writing registry coverage: " + error);
                return;
            }
            var all = count("*", "ALL");
            AboveTheMemeMod.LOGGER.info("ITEM_COVERAGE scanned={} mechanisms={} rows={} returned={} eligibleReturned={} errors={} invariants={} report={}",
                    all.total, all.mechanisms, all.power, all.returned, all.verified, all.errors, all.broken, Path.of(SUMMARY).toAbsolutePath());
            h.assertTrue(all.total == ids.size() && details.size() == ids.size() + 1, "Incomplete item registry census");
            h.assertTrue(broken.isEmpty(), "Item transfer invariant failed: " + broken + " (see " + DETAIL + ")");
            h.succeed();
        }
    }

    private static final class Broken extends RuntimeException {
        Broken(String reason) { super(reason); }
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new Broken(reason);
    }

    private static final class Row {
        final ResourceLocation id;
        final String key;
        Hooks hooks = new Hooks(List.of(), List.of());
        List<String> tags = List.of(), slots = List.of();
        boolean available, curio, accessory, equipOnly, power, severed, grafted, returned, nbt, caps;
        String status = "", reason = "", curioError = "", wearable = "", stage = "registry";

        Row(ResourceLocation id) {
            this.id = id;
            key = "item_power:" + id;
        }

        boolean mechanism() {
            return (!hooks.all.isEmpty() && !equipOnly) || !wearable.isEmpty() || (curio && !slots.isEmpty());
        }

        Row stop(String status, String reason) {
            this.status = status;
            this.reason = reason;
            return this;
        }

        // The paper format reserves this mod's own bookkeeping and transfers attribute
        // modifiers separately. Compare all other native material, including ForgeCaps.
        CompoundTag expected(ItemStack source) {
            var state = new CompoundTag();
            state.putString(TAG_PAPER_KIND, com.abovethememe.item.JsonTraitPaperItem.KIND_ITEM_SPECIAL);
            state.putString(TAG_KEY_ID, key);
            state.putString(TAG_SOURCE_ITEM_ID, id.toString());
            var tag = source.getTag() == null ? new CompoundTag() : source.getTag().copy();
            for (var k : List.copyOf(tag.getAllKeys())) {
                if (k.startsWith("abovethememe:") || k.equals("AttributeModifiers")) tag.remove(k);
            }
            var forge = source.serializeNBT().getCompound("ForgeCaps");
            nbt = !tag.isEmpty();
            caps = !forge.isEmpty();
            if (nbt) state.put(TAG_SOURCE_ITEM_NBT, tag);
            if (caps) state.put(CAPS, forge.copy());
            return state;
        }

        void same(CompoundTag actual, CompoundTag expected) {
            require(actual != null, "missing_paper_tag");
            for (var field : List.of(TAG_PAPER_KIND, TAG_KEY_ID, TAG_SOURCE_ITEM_ID, TAG_SOURCE_ITEM_NBT, CAPS)) {
                require(java.util.Objects.equals(actual.get(field), expected.get(field)), "changed_" + field);
            }
        }

        private static ItemStack cut(ItemStack source, String key) {
            return ItemMechanicInspector.severItemTrait(source, KIND_ITEM_SPECIAL, 0, key);
        }

        void inspect(ItemStack source) {
            stage = "collect";
            var entries = ItemMechanicInspector.collectItemEntries(source);
            var rows = entries.stream().filter(e -> e.kind() == KIND_ITEM_SPECIAL && key.equals(e.keyId())).toList();
            if (rows.isEmpty()) {
                String why = mechanism() ? "missing_item_power" : curio ? "capability_without_slot"
                        : !tags.isEmpty() ? "tag_without_capability" : !slots.isEmpty() ? "slot_without_capability"
                        : entries.isEmpty() ? "no_entries" : "other_traits_only";
                stop(mechanism() || curio ? "UNSUPPORTED" : "OTHER", why);
                return;
            }
            if (rows.get(0).severed()) {
                stop("SKIP", "default_already_severed");
                return;
            }
            power = true;
            require(rows.size() == 1, "duplicate_power_rows");
            stage = "material";
            var state = expected(source);
            boolean portable = !ItemPowerActivation.sanitize(state).isEmpty();
            stage = "sever";
            var paper = cut(source, key);
            if (paper.isEmpty()) {
                require(!ItemMechanicInspector.isSpecialSevered(source), "rejected_but_severed");
                stop("UNSUPPORTED", portable ? "sever_rejected" : "protected_material");
                return;
            }
            severed = true;
            require(ItemMechanicInspector.isSpecialSevered(source), "source_still_active");
            require(cut(source, key).isEmpty(), "duplicate_source_cut");
            same(paper.getTag(), state);

            stage = "graft";
            var host = new ItemStack(Items.STICK);
            if (!ConceptItemGrafting.graftTraitOntoItem(host, paper)) {
                require(ConceptItemGrafting.getGraftedTraitsTag(host).isEmpty(), "partial_graft");
                stop("UNSUPPORTED", "graft_rejected");
                return;
            }
            grafted = true;
            var installed = ConceptItemGrafting.getGraftedTraitsTag(host);
            require(installed.size() == 1, "wrong_count");
            same(installed.getCompound(0).getCompound("paperTag"), state);
            stage = "ungraft";
            require(ItemMechanicInspector.collectItemEntries(host).stream().anyMatch(e ->
                    e.kind() == KIND_ITEM_SPECIAL && "ungraft:0".equals(e.keyId()) && !e.severed()), "missing_cutback_row");
            var back = cut(host, "ungraft:0");
            require(!back.isEmpty() && back.getItem() == paper.getItem(), "cutback_item");
            same(back.getTag(), state);
            require(host.is(Items.STICK) && host.getCount() == 1, "host_changed");
            require(ConceptItemGrafting.getGraftedTraitsTag(host).isEmpty(), "still_grafted");
            require(cut(host, "ungraft:0").isEmpty(), "duplicate_cutback");
            returned = true;
            if (mechanism()) stop("PASS", "");
            else stop("STORAGE_ONLY", equipOnly ? "default_armor_swap" : "no_runtime_hook_evidence");
        }

        String detail() {
            return String.join("\t", id.getNamespace(), id.toString(), bit(available), String.join(",", hooks.all),
                    String.join(",", hooks.custom), wearable, bit(accessory), bit(curio), String.join(",", slots), String.join(",", tags),
                    curioError, bit(mechanism()), bit(power), bit(severed), bit(grafted), bit(returned), bit(nbt),
                    bit(caps), status, reason);
        }
    }

    private static final class Counts {
        int total, available, mechanisms, power, severed, grafted, returned, verified, nbt, caps, unsupported, errors, broken;

        void add(Row row) {
            total++;
            if (row.available) available++;
            if (row.mechanism()) mechanisms++;
            if (row.power) power++;
            if (row.severed) severed++;
            if (row.grafted) grafted++;
            if (row.returned) {
                returned++;
                if (row.mechanism()) verified++;
                if (row.nbt) nbt++;
                if (row.caps) caps++;
            }
            if (row.status.equals("UNSUPPORTED")) unsupported++;
            if (row.status.equals("ERROR")) errors++;
            if (row.status.equals("INVARIANT")) broken++;
        }

        @Override public String toString() {
            return total + "\t" + available + "\t" + mechanisms + "\t" + power + "\t" + severed + "\t" + grafted
                    + "\t" + returned + "\t" + verified + "\t" + nbt + "\t" + caps + "\t" + unsupported + "\t" + errors + "\t" + broken;
        }
    }

    private static String bit(boolean flag) { return flag ? "1" : "0"; }

    private static String reason(Throwable failure) {
        if (failure instanceof InvocationTargetException wrapped && wrapped.getCause() != null) failure = wrapped.getCause();
        String text = failure.toString().replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
        return text.substring(0, Math.min(240, text.length()));
    }
}

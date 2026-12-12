package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ArmorShell;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Compare independent Forge attribute snapshots with the source recovered by
 * ArmorShell.preview. This census neither equips a wearer nor inflicts damage. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeArmorCoverageGameTest {
    private static final Path REPORT = Path.of("knife-armor-coverage.tsv");
    private static final Set<Attribute> DEFENSIVE = Set.of(Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS,
            Attributes.KNOCKBACK_RESISTANCE, Attributes.MAX_HEALTH);

    @GameTest(template = "arena", batch = "knife_armor_coverage", timeoutTicks = 1800)
    public static void armorItemsTransferTheirNaturalSlotModifiers(GameTestHelper h) {
        new Scan().batch(h);
    }

    private record Equipped(double armor, double toughness, double resistance, double maxHealth) {
        static Equipped of(LivingEntity target) {
            for (var attribute : ForgeRegistries.ATTRIBUTES.getValues()) {
                if (target.getAttributes().hasAttribute(attribute))
                    require(Double.isFinite(target.getAttributeValue(attribute)),
                            "nonfinite_effective_" + ForgeRegistries.ATTRIBUTES.getKey(attribute));
            }
            return new Equipped(target.getAttributeValue(Attributes.ARMOR), target.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                    target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), target.getAttributeValue(Attributes.MAX_HEALTH));
        }

        String encode() { return armor + "," + toughness + "," + resistance + "," + maxHealth; }
    }

    private static Equipped tickAndRead(LivingEntity entity) {
        for (int i = 0; i < 2; i++) {
            ++entity.tickCount;
            entity.tick();
        }
        require(entity.isAlive(), "wearer_lost");
        return Equipped.of(entity);
    }

    private static void naked(LivingEntity target) {
        for (var slot : EquipmentSlot.values())
            require(target.getItemBySlot(slot).isEmpty(), "occupied_" + slot.getName());
    }

    // Use two different freshly spawned entities per piece. Raw +Infinity on the
    // item and a finite effective attribute value on the wearer are separate claims.
    private static void compareLimits(GameTestHelper h, String id, List<String> lines) {
        Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        require(item instanceof ArmorItem, "missing_armor");
        var slot = ((ArmorItem) item).getEquipmentSlot();
        var original = item.getDefaultInstance().copy();
        var raw = read(original, slot);
        for (Attribute attr : List.of(Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE))
            require(raw.contains(new Stat(ForgeRegistries.ATTRIBUTES.getKey(attr), AttributeModifier.Operation.ADDITION,
                    Double.POSITIVE_INFINITY)), "expected_positive_infinity_" + ForgeRegistries.ATTRIBUTES.getKey(attr));
        var donor = original.copy();
        var rows = shells(donor);
        require(rows.size() == 1 && !rows.get(0).severed() && ("armor_shell:" + id).equals(rows.get(0).keyId()),
                "missing_shell_entry");
        var paper = cut(donor, rows.get(0));
        var host = new ItemStack(Items.STICK);
        require(!paper.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(host, reload(paper)), "cannot_attach");
        var carrier = reload(host);
        require(read(ArmorShell.preview(carrier), slot).equals(raw), "changed_raw_modifiers");

        var direct = h.spawnWithNoFreeWill(EntityType.COW, 3, 4, 5);
        try {
            var held = h.spawnWithNoFreeWill(EntityType.COW, 5, 4, 5);
            try {
                direct.setNoGravity(true);
                held.setNoGravity(true);
                var bare = tickAndRead(direct);
                require(bare.equals(tickAndRead(held)), "different_baseline");
                naked(direct);
                naked(held);
                direct.setItemSlot(slot, original);
                held.setItemSlot(EquipmentSlot.MAINHAND, carrier);
                Equipped worn = tickAndRead(direct), borrowed = tickAndRead(held);
                AboveTheMemeMod.LOGGER.info("ARMOR_INFINITE_CONTROL item={} raw={} bare={} worn={} held={}",
                        id, raw, bare, worn, borrowed);
                require(direct.getItemBySlot(slot).is(item) && held.getItemBySlot(slot).isEmpty()
                        && held.getMainHandItem().is(Items.STICK), "changed_equipment");
                require(worn.armor > bare.armor && worn.toughness > bare.toughness && worn.resistance > bare.resistance,
                        "native_modifiers_inactive");
                require(worn.equals(borrowed), "effective_attributes_differ");
                direct.setItemSlot(slot, ItemStack.EMPTY);
                held.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                require(bare.equals(tickAndRead(direct)) && bare.equals(tickAndRead(held)), "lingering_attributes");
                naked(direct);
                naked(held);
                lines.add(String.join("\t", id, slot.getName(), bare.encode(), worn.encode(), borrowed.encode(),
                        "PASS", ""));
            } finally {
                held.discard();
            }
        } finally {
            direct.discard();
        }
    }

    @GameTest(template = "arena", batch = "knife_armor_limits", timeoutTicks = 300)
    public static void arcaneVortexInfiniteModifiersKeepFiniteNativeLimits(GameTestHelper h) {
        if (!ModList.get().isLoaded("arcanevortex")) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=armor_limits missing=arcanevortex");
            h.succeed();
            return;
        }
        var lines = new ArrayList<String>();
        lines.add("item\tslot\tbare\tworn\theld\tstatus\treason");
        String first = "";
        int passed = 0;
        for (String set : List.of("apocalypse", "myriad_abyss", "van_sh")) {
            for (String piece : List.of("boots", "leggings", "chestplate", "helmet")) {
                String id = "arcanevortex:" + set + "_" + piece;
                try {
                    compareLimits(h, id, lines);
                    passed++;
                } catch (RuntimeException | LinkageError | AssertionError failure) {
                    String why = failure instanceof Broken ? failure.getMessage() : failure.getClass().getSimpleName();
                    if (first.isEmpty()) first = id + " " + why;
                    lines.add(id + "\t\t\t\t\tFAIL\t" + why);
                    AboveTheMemeMod.LOGGER.error("ARMOR_INFINITE_FAILURE item={}", id, failure);
                }
            }
        }
        try {
            Files.write(Path.of("knife-armor-limits.tsv"), lines, StandardCharsets.UTF_8);
        } catch (IOException failure) {
            h.fail("Cannot write armor limit comparisons " + failure);
            return;
        }
        AboveTheMemeMod.LOGGER.info("ARMOR_INFINITE_COVERAGE tested={} passed={} failed={}", lines.size()-1, passed, 12-passed);
        h.assertTrue(passed == 12, "Armor limit mismatch " + first);
        h.succeed();
    }

    private static String bit(boolean value) { return value ? "1" : "0"; }

    private static final class Broken extends RuntimeException {
        Broken(String message) { super(message); }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new Broken(message);
    }

    private static ItemStack reload(ItemStack stack) {
        return ItemStack.of(stack.save(new CompoundTag()));
    }

    private static ItemStack cut(ItemStack stack, TraitEntry row) {
        return ItemMechanicInspector.severItemTrait(stack, row.kind(), row.traitBit(), row.keyId());
    }

    private static List<TraitEntry> shells(ItemStack stack) {
        return ItemMechanicInspector.collectItemEntries(stack).stream()
                .filter(e -> e.kind() == KIND_ITEM_SPECIAL && e.keyId().startsWith("armor_shell:")).toList();
    }

    // Some mods construct new UUIDs on every query. Preserve operation, sign and
    // multiplicity instead of mistaking a fresh UUID for an attribute change.
    private record Stat(ResourceLocation id, AttributeModifier.Operation operation, double amount) {
        String encode() { return id + "|" + operation.name() + "|" + amount; }
    }

    private static List<Stat> read(ItemStack stack, EquipmentSlot slot) {
        List<Stat> values = new ArrayList<>();
        for (var entry : stack.getAttributeModifiers(slot).entries()) {
            var modifier = entry.getValue();
            double amount = modifier.getAmount();
            // Signed infinities have a defined order and are compared exactly
            // in the multiset. A NaN can never justify a successful transfer.
            require(!Double.isNaN(amount), "nan_attribute");
            if (amount == 0) continue;
            var id = Objects.requireNonNull(ForgeRegistries.ATTRIBUTES.getKey(entry.getKey()), "Unknown attribute");
            values.add(new Stat(id, modifier.getOperation(), amount));
        }
        values.sort(Comparator.comparing(Stat::id).thenComparing(Stat::operation).thenComparingDouble(Stat::amount));
        return List.copyOf(values);
    }

    private static Map<EquipmentSlot, List<Stat>> snapshot(ItemStack stack) {
        Map<EquipmentSlot, List<Stat>> values = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : EquipmentSlot.values()) values.put(slot, read(stack, slot));
        return values;
    }

    private static final class Row {
        final ResourceLocation id;
        final String key;
        String itemClass = "", variant = "", status = "", stage = "default_stack", reason = "";
        EquipmentSlot slot;
        List<Stat> stats = List.of();
        String otherSlots = "";
        boolean available, armor, candidate, extra, negative, modded, scaled, tagged, caps;
        boolean entry, severed, disabled, preserved, noDuplicateCut, paperReload, grafted, preview, savedPreview,
                returned, noDuplicateReturn;

        Row(ResourceLocation id) {
            this.id = id;
            key = "armor_shell:" + id;
        }

        void stop(String result, String why) {
            status = result;
            reason = why;
        }

        void sample(GameTestHelper h) {
            try {
                var item = Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id));
                itemClass = item.getClass().getName();
                armor = item instanceof ArmorItem;
                if (!item.isEnabled(h.getLevel().enabledFeatures())) { stop("NO_CONTROL", "disabled"); return; }
                var original = item.getDefaultInstance();
                if (original.isEmpty()) { stop("NO_CONTROL", "empty_default"); return; }
                if (!original.is(item)) { stop("NO_CONTROL", "substituted_default"); return; }
                available = true;
                inspect(original.copy());
            } catch (Broken failure) {
                stop("INVARIANT", failure.getMessage());
            } catch (RuntimeException | LinkageError | AssertionError failure) {
                String text = failure.toString().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
                stop("ERROR", text.substring(0, Math.min(240, text.length())));
                AboveTheMemeMod.LOGGER.error("ARMOR_SCAN_ERROR item={} stage={}", id, stage, failure);
            }
        }

        private void classify(ItemStack original, Map<EquipmentSlot, List<Stat>> all) {
            stats = all.get(slot);
            otherSlots = all.entrySet().stream().filter(e -> e.getKey() != slot && !e.getValue().isEmpty())
                    .map(e -> e.getKey().getName()).collect(Collectors.joining(","));
            tagged = original.hasTag();
            caps = !original.serializeNBT().getCompound("ForgeCaps").isEmpty();
            for (Stat stat : stats) {
                Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(stat.id());
                if (DEFENSIVE.contains(attribute) && stat.amount() > 0) candidate = true;
                if (!DEFENSIVE.contains(attribute)) extra = true;
                if (!stat.id().getNamespace().equals("minecraft")) modded = true;
                if (stat.amount() < 0) negative = true;
                if (stat.operation() != AttributeModifier.Operation.ADDITION) scaled = true;
            }
            variant = stats.isEmpty() ? "identity_only" : !candidate ? "other_only" : modded ? "modded"
                    : extra ? "extra" : "defense";
        }

        private void identity(CompoundTag tag) {
            require(tag != null && JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND)),
                    "wrong_paper_kind");
            require(key.equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID)), "wrong_armor_key");
            require(id.toString().equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)), "wrong_source_item");
        }

        private void same(CompoundTag actual, CompoundTag expected) {
            identity(actual);
            for (String field : List.of(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT, "source_item_caps"))
                require(Objects.equals(actual.get(field), expected.get(field)), "changed_" + field);
        }

        private void compare(ItemStack host, Item item) {
            var source = ArmorShell.preview(host);
            require(source.is(item) && source.getCount() == 1, "wrong_preview_item");
            require(!ArmorShell.cut(source), "preview_already_cut");
            require(((ArmorItem) source.getItem()).getEquipmentSlot() == slot, "wrong_preview_slot");
            require(read(source, slot).equals(stats), "changed_preview_modifiers");
        }

        private void inspect(ItemStack original) {
            stage = "attributes";
            Map<EquipmentSlot, List<Stat>> all = Map.of();
            if (original.getItem() instanceof ArmorItem piece) {
                slot = piece.getEquipmentSlot();
                if (slot == null || !slot.isArmor()) { stop("NO_CONTROL", "no_armor_slot"); return; }
                all = snapshot(original);
                classify(original, all);
            }

            stage = "collect";
            var rows = shells(original);
            entry = !rows.isEmpty();
            require(rows.size() <= 1, "duplicate_armor_rows");
            if (entry) require(key.equals(rows.get(0).keyId()), "wrong_armor_row");
            boolean identityOnly = "identity_only".equals(variant);
            if (!armor || !candidate && !identityOnly) {
                require(!entry, "unexpected_armor_row");
                stop(armor ? "NO_DEFENSE" : "NOT_ARMOR", armor ? "no_positive_defense" : "not_armor");
                return;
            }
            if (!entry) { stop("UNSUPPORTED", "no_armor_row"); return; }
            var row = rows.get(0);
            if (row.severed()) { stop("UNSUPPORTED", "already_severed_default"); return; }
            stage = "baseline";
            if (!snapshot(original.copy()).equals(all)) { stop("NO_CONTROL", "unstable_attributes"); return; }

            stage = "sever";
            var item = original.getItem();
            int count = original.getCount();
            var donor = original.copy();
            boolean power = ItemMechanicInspector.isSpecialSevered(donor);
            require(!ArmorShell.cut(donor), "preexisting_cut_marker");
            var paper = cut(donor, row);
            require(donor.is(item) && donor.getCount() == count, "changed_donor");
            require(ItemMechanicInspector.isSpecialSevered(donor) == power, "changed_item_power");
            if (paper.isEmpty()) {
                require(!ArmorShell.cut(donor) && all.equals(snapshot(donor)), "rejected_but_changed");
                stop("UNSUPPORTED", "sever_rejected");
                return;
            }
            require(paper.getCount() == 1 && paper.getItem() instanceof JsonTraitPaperItem, "bad_paper");
            identity(paper.getTag());
            severed = true;

            stage = "check_source";
            var savedDonor = reload(donor);
            require(savedDonor.is(item) && savedDonor.getCount() == count, "lost_donor_after_save");
            require(ArmorShell.cut(donor) && ArmorShell.cut(savedDonor), "missing_cut_marker");
            require(read(donor, slot).isEmpty() && read(savedDonor, slot).isEmpty(), "natural_slot_still_active");
            disabled = true;
            for (var other : EquipmentSlot.values()) {
                if (other == slot) continue;
                require(all.get(other).equals(read(donor, other)) && all.get(other).equals(read(savedDonor, other)),
                        "changed_other_slot_" + other.getName());
            }
            preserved = true;
            require(shells(savedDonor).stream().noneMatch(e -> !e.severed()), "armor_row_still_active");
            require(cut(savedDonor, row).isEmpty(), "duplicate_source_cut");
            noDuplicateCut = true;

            stage = "paper_reload";
            var expected = paper.getTag().copy();
            var saved = reload(paper);
            same(saved.getTag(), expected);
            paperReload = true;
            stage = "graft";
            var host = new ItemStack(Items.STICK);
            require(ArmorShell.preview(host).isEmpty(), "preexisting_preview");
            if (!ConceptItemGrafting.graftTraitOntoItem(host, saved)) {
                require(!ConceptItemGrafting.hasAnyGraft(host) && ArmorShell.preview(host).isEmpty(), "partial_graft");
                stop("UNSUPPORTED", "graft_rejected");
                return;
            }
            grafted = true;
            stage = "preview";
            compare(host, item);
            preview = true;
            stage = "host_reload";
            var savedHost = reload(host);
            var list = ConceptItemGrafting.getGraftedTraitsTag(savedHost);
            require(list.size() == 1 && key.equals(list.getCompound(0).getString("keyId")), "wrong_host_record");
            same(list.getCompound(0).getCompound("paperTag"), expected);
            compare(savedHost, item);
            savedPreview = true;

            stage = "ungraft";
            var removable = ItemMechanicInspector.collectItemEntries(savedHost).stream()
                    .filter(e -> e.kind() == KIND_ITEM_SPECIAL && "ungraft:0".equals(e.keyId()) && !e.severed()).toList();
            require(removable.size() == 1, "bad_cutback_row");
            var back = cut(savedHost, removable.get(0));
            require(back.getCount() == 1 && back.getItem() instanceof JsonTraitPaperItem, "bad_cutback_paper");
            same(reload(back).getTag(), expected);
            require(savedHost.is(Items.STICK) && savedHost.getCount() == 1 && !ConceptItemGrafting.hasAnyGraft(savedHost),
                    "changed_or_still_grafted");
            var restored = reload(savedHost);
            require(ArmorShell.preview(savedHost).isEmpty() && ArmorShell.preview(restored).isEmpty(), "preview_still_active");
            returned = true;
            stage = "duplicate_return";
            require(cut(restored, removable.get(0)).isEmpty(), "duplicate_cutback");
            noDuplicateReturn = true;
            stage = "complete";
            stop(identityOnly ? "IDENTITY_ONLY" : "PASS", "");
        }

        private String additive(Attribute attribute) {
            if (!armor || slot == null) return "";
            var id = ForgeRegistries.ATTRIBUTES.getKey(attribute);
            return Double.toString(stats.stream().filter(s -> s.id().equals(id)
                    && s.operation() == AttributeModifier.Operation.ADDITION).mapToDouble(Stat::amount).sum());
        }

        String detail() {
            return String.join("\t", id.getNamespace(), id.toString(), itemClass, bit(available), bit(armor), bit(candidate),
                    slot == null ? "" : slot.getName(), variant, additive(Attributes.ARMOR), additive(Attributes.ARMOR_TOUGHNESS),
                    additive(Attributes.KNOCKBACK_RESISTANCE), additive(Attributes.MAX_HEALTH), bit(extra), bit(modded),
                    bit(negative), bit(scaled), otherSlots, bit(tagged), bit(caps),
                    stats.stream().map(Stat::encode).collect(Collectors.joining(",")), bit(entry), bit(severed),
                    bit(disabled), bit(preserved), bit(noDuplicateCut), bit(paperReload), bit(grafted), bit(preview),
                    bit(savedPreview), bit(returned), bit(noDuplicateReturn), status, stage, reason);
        }
    }

    private static final class Scan {
        private final List<ResourceLocation> ids = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getValue() != Items.AIR).map(e -> e.getKey().location())
                .filter(id -> !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID))
                .sorted().toList();
        private final List<String> lines = new ArrayList<>();
        private final Map<String, Integer> status = new TreeMap<>(), candidatesBySlot = new TreeMap<>(),
                passedBySlot = new TreeMap<>(), variants = new TreeMap<>();
        private String firstFailure = "";
        private int next, armor, candidates, entries, disabled, previews, passed;
        private int infiniteItems, infiniteModifiers;
        private int identityCandidates, identityPassed;

        Scan() {
            lines.add("namespace\titem\titem_class\tavailable\tarmor_item\tcandidate\tslot\tvariant"
                    + "\tarmor\ttoughness\tknockback_resistance\tmax_health\textra\tmodded\tnegative\tscaled"
                    + "\tother_slots\tnbt\tforge_caps\tmodifiers\tarmor_row\tsevered\toriginal_disabled"
                    + "\tother_slots_preserved\tno_duplicate_cut\tpaper_reload\tgrafted\tpreview_match"
                    + "\tsaved_preview_match\treturned\tno_duplicate_return\tstatus\tstage\treason");
        }

        private void control(GameTestHelper h, Item item, String expected) {
            Row row = new Row(ForgeRegistries.ITEMS.getKey(item));
            row.sample(h);
            if (!expected.equals(row.status) && firstFailure.isEmpty())
                firstFailure = "Control " + row.id + " " + row.status + " " + row.stage + " " + row.reason;
        }

        void batch(GameTestHelper h) {
            if (next == 0) {
                control(h, Items.NETHERITE_CHESTPLATE, "PASS");
                control(h, Items.STICK, "NOT_ARMOR");
            }
            int end = Math.min(next + 96, ids.size());
            long deadline = System.nanoTime() + 12_000_000L;
            while (next < end) {
                Row row = new Row(ids.get(next++));
                row.sample(h);
                lines.add(row.detail());
                status.merge(row.status, 1, Integer::sum);
                int infinite = (int) row.stats.stream().filter(s -> Double.isInfinite(s.amount())).count();
                if (infinite > 0) {
                    infiniteItems++;
                    infiniteModifiers += infinite;
                    AboveTheMemeMod.LOGGER.info("ARMOR_RAW_INFINITY item={} slot={} attributes={} status={}",
                            row.id, row.slot, row.stats, row.status);
                }
                if (row.armor) armor++;
                if (row.candidate) {
                    candidates++;
                    candidatesBySlot.merge(row.slot.getName(), 1, Integer::sum);
                    variants.merge(row.variant, 1, Integer::sum);
                }
                if ("identity_only".equals(row.variant)) identityCandidates++;
                if ("IDENTITY_ONLY".equals(row.status)) {
                    identityPassed++;
                    AboveTheMemeMod.LOGGER.info("ARMOR_IDENTITY_ONLY item={} slot={} modifiers={} cut_and_reload=passed",
                            row.id, row.slot, row.stats.size());
                }
                if (row.entry) entries++;
                if (row.disabled) disabled++;
                if (row.savedPreview) previews++;
                if ("PASS".equals(row.status)) {
                    passed++;
                    passedBySlot.merge(row.slot.getName(), 1, Integer::sum);
                }
                if (firstFailure.isEmpty() && ("ERROR".equals(row.status) || "INVARIANT".equals(row.status)))
                    firstFailure = row.id + " " + row.stage + " " + row.reason;
                if (System.nanoTime() >= deadline) break;
            }
            if (next < ids.size()) h.runAfterDelay(1, () -> batch(h));
            else finish(h);
        }

        private void finish(GameTestHelper h) {
            try {
                Files.write(REPORT, lines, StandardCharsets.UTF_8);
            } catch (IOException failure) {
                h.fail("Could not export armor census " + failure);
                return;
            }
            AboveTheMemeMod.LOGGER.info("ARMOR_COVERAGE scanned={} armor_items={} candidates={} entries={} "
                            + "disabled={} preview_matches={} passed={} candidates_by_slot={} passed_by_slot={} "
                            + "identity_candidates={} identity_passed={} raw_infinite_items={} raw_infinite_modifiers={} "
                            + "variants={} result={} report={}",
                    ids.size(), armor, candidates, entries, disabled, previews, passed, candidatesBySlot, passedBySlot,
                    identityCandidates, identityPassed, infiniteItems, infiniteModifiers, variants, status, REPORT.toAbsolutePath());
            h.assertTrue(lines.size() == ids.size() + 1, "Incomplete armor census");
            h.assertTrue(firstFailure.isEmpty(), "Armor coverage failure " + firstFailure + " (see " + REPORT + ")");
            h.succeed();
        }
    }
}

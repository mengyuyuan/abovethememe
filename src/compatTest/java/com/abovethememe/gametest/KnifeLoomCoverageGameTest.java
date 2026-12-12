package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BannerPatternItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayer;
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
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** Compare each third-party pattern's own loom menu and taken banners with those of a reloaded stick. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLoomCoverageGameTest {
    private static final String PREFIX = "loom_pattern:";
    private static final Path REPORT = Path.of("knife-loom-coverage.tsv");

    @GameTest(template = "arena", batch = "knife_loom_coverage", timeoutTicks = 1800)
    public static void compareAllBannerPatternItemsOnTheLoom(GameTestHelper h) {
        new Scan(h).batch(h);
    }

    private static final class Broken extends RuntimeException {
        Broken(String why) { super(why); }
    }

    private static void require(boolean condition, String why) {
        if (!condition) throw new Broken(why);
    }

    private static String bit(boolean flag) { return flag ? "1" : "0"; }

    private static ItemStack saved(ItemStack stack) { return ItemStack.of(stack.serializeNBT()); }

    private static boolean patternRow(TraitEntry row) {
        return row.kind() == KIND_ITEM_SPECIAL && row.keyId().startsWith(PREFIX) && !row.severed();
    }

    private static ItemStack cut(ItemStack stack, TraitEntry row) {
        return ItemMechanicInspector.severItemTrait(stack, row.kind(), row.traitBit(), row.keyId());
    }

    private record Workstation(FakePlayer player, ContainerLevelAccess access) {
        LoomMenu open() {
            var menu = new LoomMenu(1, player.getInventory(), access);
            require(menu.stillValid(player), "invalid_loom");
            return menu;
        }

        void insert(LoomMenu menu, Slot slot, ItemStack input) {
            require(menu.getCarried().isEmpty() && !slot.hasItem() && slot.mayPlace(input), "slot_refused_" + slot.index);
            var expected = input.copy();
            menu.setCarried(input);
            menu.clicked(slot.index, 0, ClickType.PICKUP, player);
            require(menu.getCarried().isEmpty() && ItemStack.matches(slot.getItem(), expected),
                    "slot_did_not_accept_" + slot.index);
        }

        void materials(LoomMenu menu) {
            insert(menu, menu.getBannerSlot(), new ItemStack(Items.WHITE_BANNER));
            insert(menu, menu.getDyeSlot(), new ItemStack(Items.RED_DYE));
        }

        LoomMenu prepare(ItemStack pattern) {
            var menu = open();
            insert(menu, menu.getPatternSlot(), pattern.copy());
            materials(menu);
            return menu;
        }

        void disabled(ItemStack stack) {
            var menu = open();
            var slot = menu.getPatternSlot();
            require(!slot.mayPlace(stack), "disabled_template_still_accepted");
            // Simulate an old menu whose template was already in the input slot when it was severed.
            slot.set(stack.copy());
            materials(menu);
            require(menu.getSelectablePatterns().isEmpty() && !menu.getResultSlot().hasItem()
                    && !menu.clickMenuButton(player, 0), "disabled_template_still_produces_patterns");
        }

        List<String> names(LoomMenu menu) {
            return menu.getSelectablePatterns().stream()
                    .map(holder -> holder.unwrapKey().orElseThrow().location().toString()).toList();
        }

        // Reuse the very same template for every available design. Pick up the real output before reading its NBT.
        ItemStack weave(LoomMenu menu, List<String> ids, List<String> results) {
            var expected = menu.getPatternSlot().getItem().copy();
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) materials(menu);
                require(names(menu).equals(ids), "changed_order_" + i);
                var hash = menu.getSelectablePatterns().get(i).value().getHashname();
                require(menu.clickMenuButton(player, i) && menu.getSelectedBannerPatternIndex() == i,
                        "selection_failed_" + i);
                var result = menu.getResultSlot();
                require(result.hasItem(), "empty_output_" + i);
                menu.clicked(result.index, 0, ClickType.PICKUP, player);
                var banner = menu.getCarried();
                require(banner.is(Items.WHITE_BANNER) && banner.getCount() == 1, "wrong_output_" + i);
                var data = BlockItem.getBlockEntityData(banner);
                require(data != null && data.getList("Patterns", Tag.TAG_COMPOUND).size() == 1, "missing_design_" + i);
                var layer = data.getList("Patterns", Tag.TAG_COMPOUND).getCompound(0);
                results.add(layer.toString());
                require(hash.equals(layer.getString("Pattern")) && layer.getInt("Color") == DyeColor.RED.getId(),
                        "wrong_design_or_color_" + i);
                require(!menu.getBannerSlot().hasItem() && !menu.getDyeSlot().hasItem() && !result.hasItem(),
                        "wrong_consumption_" + i);
                require(ItemStack.matches(expected, menu.getPatternSlot().getItem()), "lost_template_" + i);
                menu.setCarried(ItemStack.EMPTY);
            }
            menu.clicked(menu.getPatternSlot().index, 0, ClickType.PICKUP, player);
            require(!menu.getPatternSlot().hasItem() && ItemStack.matches(expected, menu.getCarried()),
                    "cannot_retrieve_template");
            return menu.getCarried();
        }
    }

    private static final class Row {
        final ResourceLocation id;
        final String key;
        String itemClass = "", tag = "", status = "", stage = "default_stack", reason = "";
        boolean available, candidate, entry, severed, disabled, duplicateBlocked, grafted, reloaded, hostLocked,
                retained, returned, noSecondReturn;
        List<String> nativeIds = List.of(), graftedIds = List.of();
        final List<String> nativeOutput = new ArrayList<>(), graftedOutput = new ArrayList<>();

        Row(ResourceLocation id) {
            this.id = id;
            key = PREFIX + id;
        }

        void stop(String result, String why) {
            status = result;
            reason = why;
        }

        void sample(Workstation loom) {
            try {
                var item = Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id));
                itemClass = item.getClass().getName();
                candidate = item instanceof BannerPatternItem;
                if (!item.isEnabled(loom.player.level().enabledFeatures())) { stop("NO_CONTROL", "disabled"); return; }
                var base = item.getDefaultInstance();
                if (base.isEmpty()) { stop("NO_CONTROL", "empty_default"); return; }
                if (!base.is(item)) { stop("NO_CONTROL", "substituted_default"); return; }
                available = true;
                inspect(loom, base.copy());
            } catch (Broken e) {
                stop("INVARIANT", e.getMessage());
            } catch (RuntimeException | LinkageError | AssertionError e) {
                String text = e.toString().replace('\n', ' ').replace('\t', ' ').replace('\r', ' ');
                stop("ERROR", text.substring(0, Math.min(240, text.length())));
                AboveTheMemeMod.LOGGER.error("LOOM_SCAN_ERROR item={} stage={}", id, stage, e);
            }
        }

        void identity(ItemStack paper) {
            require(paper.getCount() == 1 && paper.getItem() instanceof JsonTraitPaperItem && paper.hasTag(),
                    "bad_pattern_paper");
            var data = paper.getTag();
            require(JsonTraitPaperItem.KIND_ITEM_SPECIAL.equals(data.getString(JsonTraitPaperItem.TAG_PAPER_KIND))
                    && key.equals(data.getString(JsonTraitPaperItem.TAG_KEY_ID))
                    && id.toString().equals(data.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)), "wrong_identity");
        }

        void locked(ItemStack stack, TraitEntry pattern) {
            require(ItemMechanicInspector.collectItemEntries(stack).stream().noneMatch(KnifeLoomCoverageGameTest::patternRow),
                    "active_pattern_entry_remains");
            require(cut(stack.copy(), pattern).isEmpty(), "duplicate_template_cut");
        }

        void inspect(Workstation loom, ItemStack original) {
            stage = "collect";
            var rows = ItemMechanicInspector.collectItemEntries(original).stream()
                    .filter(KnifeLoomCoverageGameTest::patternRow).toList();
            entry = !rows.isEmpty();
            require(!entry || rows.size() == 1 && key.equals(rows.get(0).keyId()), "wrong_pattern_entry");
            if (!candidate) {
                require(!entry, "entry_without_banner_pattern_item");
                stop("NOT_PATTERN", "not_banner_pattern_item");
                return;
            }

            stage = "native_loom";
            tag = ((BannerPatternItem) original.getItem()).getBannerPattern().location().toString();
            if (!loom.open().getPatternSlot().mayPlace(original)) { stop("NO_CONTROL", "native_slot_refused"); return; }
            var baseline = loom.prepare(original);
            nativeIds = loom.names(baseline);
            if (nativeIds.isEmpty()) { stop("NO_CONTROL", "empty_pattern_tag"); return; }
            var donor = loom.weave(baseline, nativeIds, nativeOutput);
            if (!entry) { stop("UNSUPPORTED", "no_pattern_entry"); return; }

            stage = "sever";
            var pattern = rows.get(0);
            var paper = cut(donor, pattern);
            require(donor.is(original.getItem()) && donor.getCount() == original.getCount(), "changed_donor");
            if (paper.isEmpty()) {
                require(loom.names(loom.prepare(donor)).equals(nativeIds), "refusal_changed_pattern");
                stop("UNSUPPORTED", "sever_rejected");
                return;
            }
            identity(paper);
            severed = true;

            stage = "source_lock";
            loom.disabled(donor);
            var reloadedDonor = saved(donor);
            loom.disabled(reloadedDonor);
            disabled = true;
            locked(donor, pattern);
            locked(reloadedDonor, pattern);
            duplicateBlocked = true;

            stage = "graft";
            var stick = new ItemStack(Items.STICK);
            loom.disabled(stick);
            var sheet = saved(paper);
            identity(sheet);
            if (!ConceptItemGrafting.graftTraitOntoItem(stick, sheet)) {
                require(!ConceptItemGrafting.hasAnyGraft(stick), "partial_graft");
                stop("UNSUPPORTED", "graft_rejected");
                return;
            }
            grafted = true;
            require(ItemStack.matches(original, LoomPattern.preview(stick)), "wrong_source");
            require(loom.names(loom.prepare(stick)).equals(nativeIds), "wrong_initial_patterns");

            stage = "reload";
            var loaded = saved(stick);
            require(loaded.is(Items.STICK) && loaded.getCount() == 1 && ItemStack.matches(original, LoomPattern.preview(loaded)),
                    "wrong_reloaded_stick");
            var rowsOnStick = ConceptItemGrafting.getGraftedTraitsTag(loaded);
            require(rowsOnStick.size() == 1 && key.equals(rowsOnStick.getCompound(0).getString("keyId")), "wrong_record");
            reloaded = true;
            stage = "host_lock";
            locked(loaded, pattern);
            require(ItemMechanicInspector.severItemTrait(loaded.copy(), KIND_ITEM_SPECIAL, 0, PREFIX + "minecraft:stick")
                    .isEmpty(), "stick_as_new_donor");
            require(!ConceptItemGrafting.graftTraitOntoItem(loaded, saved(paper)) && ItemStack.matches(loaded, stick),
                    "second_pattern_graft");
            hostLocked = true;

            stage = "grafted_loom";
            var menu = loom.prepare(loaded);
            graftedIds = loom.names(menu);
            require(nativeIds.equals(graftedIds), "changed_pattern_list");
            var used = loom.weave(menu, graftedIds, graftedOutput);
            require(nativeOutput.equals(graftedOutput), "changed_pattern_nbt");
            require(used.is(Items.STICK) && ItemStack.matches(original, LoomPattern.preview(used)), "lost_graft_after_use");
            retained = true;

            stage = "ungraft";
            var finalStick = saved(used);
            var removable = ItemMechanicInspector.collectItemEntries(finalStick).stream()
                    .filter(e -> e.kind() == KIND_ITEM_SPECIAL && !e.severed() && "ungraft:0".equals(e.keyId())).toList();
            require(removable.size() == 1, "bad_cutback_row");
            var back = saved(cut(finalStick, removable.get(0)));
            identity(back);
            require(Objects.equals(back.getTag().get(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT),
                    paper.getTag().get(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT)), "wrong_source_nbt");
            var restored = saved(finalStick);
            require(restored.is(Items.STICK) && restored.getCount() == 1 && !ConceptItemGrafting.hasAnyGraft(restored)
                    && LoomPattern.preview(restored).isEmpty(), "stick_not_restored");
            loom.disabled(restored);
            returned = true;
            stage = "duplicate_return";
            require(cut(finalStick, removable.get(0)).isEmpty() && cut(restored, removable.get(0)).isEmpty(),
                    "duplicate_cutback");
            noSecondReturn = true;
            stage = "complete";
            stop("PASS", "");
        }

        String detail() {
            return String.join("\t", id.getNamespace(), id.toString(), itemClass, bit(available), bit(candidate),
                    tag, String.join(",", nativeIds), String.join(",", graftedIds), String.join(";", nativeOutput),
                    String.join(";", graftedOutput), Integer.toString(nativeOutput.size()), Integer.toString(graftedOutput.size()),
                    bit(entry), bit(severed), bit(disabled), bit(duplicateBlocked), bit(grafted), bit(reloaded),
                    bit(hostLocked), bit(retained), bit(returned), bit(noSecondReturn), status, stage, reason);
        }
    }

    private static final class Scan {
        final List<ResourceLocation> ids = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getValue() != Items.AIR).map(e -> e.getKey().location())
                .filter(id -> !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID))
                .sorted().toList();
        final Workstation loom;
        final List<String> lines = new ArrayList<>();
        final Map<String, Integer> counts = new TreeMap<>(), gaps = new TreeMap<>();
        String firstFailure = "";
        int next, candidates, offered, passed, patterns;

        Scan(GameTestHelper h) {
            var pos = h.absolutePos(new BlockPos(4, 3, 4));
            h.getLevel().setBlockAndUpdate(pos, Blocks.LOOM.defaultBlockState());
            var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "LoomQA"));
            player.setGameMode(GameType.SURVIVAL);
            player.moveTo(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 0, 0);
            loom = new Workstation(player, ContainerLevelAccess.create(h.getLevel(), pos));
            lines.add("namespace\titem\titem_class\tavailable\tcandidate\tpattern_tag\tnative_patterns\tgrafted_patterns"
                    + "\tnative_nbt\tgrafted_nbt\tnative_count\tgrafted_count\tpattern_row\tsevered\toriginal_disabled"
                    + "\tno_duplicate_cut\tgrafted\treloaded_match\thost_locked\thost_retained\treturned\tno_duplicate_return"
                    + "\tstatus\tstage\treason");
        }

        void control(ItemStack stack, String expected) {
            var row = new Row(ForgeRegistries.ITEMS.getKey(stack.getItem()));
            row.sample(loom);
            if (!expected.equals(row.status) && firstFailure.isEmpty())
                firstFailure = "Control " + row.id + " " + row.status + " " + row.stage + " " + row.reason;
        }

        void batch(GameTestHelper h) {
            if (next == 0) {
                control(new ItemStack(Items.CREEPER_BANNER_PATTERN), "PASS");
                control(new ItemStack(Items.FLOWER_BANNER_PATTERN), "PASS");
                control(new ItemStack(Items.STICK), "NOT_PATTERN");
            }
            int end = Math.min(next + 96, ids.size());
            long deadline = System.nanoTime() + 12_000_000L;
            while (next < end) {
                var row = new Row(ids.get(next++));
                row.sample(loom);
                lines.add(row.detail());
                counts.merge(row.status, 1, Integer::sum);
                if (row.candidate) {
                    candidates++;
                    if (!"PASS".equals(row.status)) gaps.merge(row.reason, 1, Integer::sum);
                }
                if (row.entry) offered++;
                if ("PASS".equals(row.status)) {
                    passed++;
                    patterns += row.nativeOutput.size();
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
            } catch (IOException e) {
                h.fail("Cannot export loom census " + e);
                return;
            }
            AboveTheMemeMod.LOGGER.info("LOOM_COVERAGE scanned={} candidates={} rows={} passed={} banner_pairs={} "
                            + "gaps={} result={} report={}", ids.size(), candidates, offered, passed, patterns,
                    gaps, counts, REPORT.toAbsolutePath());
            h.assertTrue(lines.size() == ids.size() + 1, "Incomplete loom census");
            h.assertTrue(firstFailure.isEmpty(), "Loom coverage failure " + firstFailure + " (see " + REPORT + ")");
            h.succeed();
        }
    }
}

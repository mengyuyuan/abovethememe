package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptRecipeSplitter;
import com.abovethememe.core.conceptknife.ItemEnchantments;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemEnchantmentGameTest {
    private static final String ABSENT = "missing_knife_test:future";
    private static final String SHARP = "minecraft:sharpness";

    private static CompoundTag entry(String id, int level) {
        CompoundTag row = EnchantmentHelper.storeEnchantment(ResourceLocation.tryParse(id), level);
        var details = new CompoundTag();
        details.putIntArray("history", new int[]{3, 2, 1});
        details.putString("school", id);
        row.put("mod:extra", details);
        return row;
    }

    private static ItemStack store(ItemStack stack, CompoundTag... entries) {
        var list = new ListTag();
        for (var row : entries) list.add(row.copy());
        stack.getOrCreateTag().put(stack.is(Items.ENCHANTED_BOOK) ? "StoredEnchantments" : "Enchantments", list);
        return stack;
    }

    private static List<Tag> entries(ItemStack stack) {
        return stack.hasTag() ? List.copyOf(stack.getTag().getList(
                stack.is(Items.ENCHANTED_BOOK) ? "StoredEnchantments" : "Enchantments", Tag.TAG_COMPOUND)) : List.of();
    }

    private static ItemStack cut(ItemStack stack, String id, int level) {
        return ItemMechanicInspector.severItemTrait(stack, OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT, level, id);
    }

    @GameTest(template = "arena", batch = "knife_item_enchant", timeoutTicks = 100)
    public static void moddedBookToItemAndBack(GameTestHelper h) {
        var foreign = ForgeRegistries.ENCHANTMENTS.getKeys().stream()
                .filter(id -> !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID))
                .toList();
        h.assertTrue(!foreign.isEmpty(), "Expected third-party enchantments from the compat pack");
        for (var id : foreign) {
            String name = id.toString();
            var original = entry(name, 3);
            var other = entry(SHARP, 4);
            var unknown = entry(ABSENT, 2);
            var book = store(new ItemStack(Items.ENCHANTED_BOOK), other, original, unknown);
            var paper = cut(book, name, 3);
            h.assertTrue(!paper.isEmpty() && cut(book, name, 3).isEmpty()
                            && entries(book).equals(List.of(other, unknown)), "Bad book extraction " + id);
            h.assertTrue(original.equals(ItemEnchantments.sanitize(paper.getTag()).getCompound(ItemEnchantments.ENTRY)),
                    "Missing metadata on sheet " + id);

            var host = store(new ItemStack(Items.STICK), other, unknown);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, paper), "Cannot attach " + id);
            paper.getTag().getCompound(ItemEnchantments.ENTRY).getCompound("mod:extra").remove("history");
            h.assertTrue(entries(host).equals(List.of(other, unknown, original))
                            && EnchantmentHelper.getItemEnchantmentLevel(ForgeRegistries.ENCHANTMENTS.getValue(id), host) == 3,
                    "Native Forge query or deep copy failed " + id);
            var back = cut(ItemStack.of(host.save(new CompoundTag())), name, 3);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(book, back)
                            && entries(book).equals(List.of(other, unknown, original)) && !book.getTag().contains("Enchantments"),
                    "Book write duplicated a row or lost payload " + id);
        }
        AboveTheMemeMod.LOGGER.info("ITEM_ENCHANTMENT_PASS tested {} third-party IDs: {}", foreign.size(), foreign);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_enchant", timeoutTicks = 100)
    public static void levelAndPlacementProvenance(GameTestHelper h) {
        var block = new ItemStack(Items.STONE);
        block.enchant(Enchantments.UNBREAKING, 2);
        h.assertTrue(ItemEnchantments.placementPapers(block).isEmpty(), "Copied a native enchantment");
        var raw = entry(SHARP, 41);
        var paper = cut(store(new ItemStack(Items.ENCHANTED_BOOK), raw), SHARP, 41);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(block, paper)
                        && ConceptItemGrafting.hasAnyGraft(block) && ConceptItemGrafting.getGraftedTraitsTag(block).isEmpty(),
                "Expected one physical enchantment, no descriptor");
        var saved = block.save(new CompoundTag());
        h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(block, createItemEnchantPaper(SHARP, 1, "weak"))
                        && saved.equals(block.save(new CompoundTag())), "Weaker sheet changed or downgraded the target");
        var migrated = ItemEnchantments.placementPapers(ItemStack.of(saved));
        h.assertTrue(migrated.size() == 1 && raw.equals(migrated.get(0).getTag().getCompound(ItemEnchantments.ENTRY)),
                "Placed item lost its source row");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(block, paper)
                        && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SHARPNESS, block) == 42,
                "High-level merge was clamped or duplicated");
        h.assertTrue(cut(block, SHARP, 41).isEmpty() && !cut(block, SHARP, 42).isEmpty()
                        && ItemEnchantments.placementPapers(block).isEmpty() && !ConceptItemGrafting.hasAnyGraft(block),
                "Stale selection or removed enchantment migrated");

        block.enchant(Enchantments.BLOCK_EFFICIENCY, 2);
        h.assertTrue(ItemEnchantments.placementPapers(block).isEmpty(), "Copied a later anvil enchantment");

        var legacy = new ItemStack(Items.OAK_PLANKS);
        legacy.enchant(Enchantments.UNBREAKING, 2);
        ItemMechanicInspector.snapshotOriginalEnchsIfAbsent(legacy);
        legacy.enchant(Enchantments.BLOCK_EFFICIENCY, 5);
        var old = ItemEnchantments.placementPapers(legacy);
        h.assertTrue(old.size() == 1 && "minecraft:efficiency".equals(old.get(0).getTag().getString(TAG_ITEM_ENCH_ID)),
                "Incorrect migration from pre-edit snapshot");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(legacy, paper)
                        && ItemEnchantments.placementPapers(legacy).size() == 2,
                "Editing a legacy stack lost a previous graft");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_enchant", timeoutTicks = 100)
    public static void duplicateAndUnloadedRows(GameTestHelper h) {
        var unknown = entry(ABSENT, 2);
        var higher = entry(SHARP, 57);
        var stack = store(new ItemStack(Items.APPLE), entry(SHARP, 1), unknown, higher);
        h.assertTrue(cut(stack, ABSENT, 2).isEmpty(), "Cut an unresolved enchantment");
        var paper = cut(stack, SHARP, 57);
        h.assertTrue(!paper.isEmpty() && cut(stack, SHARP, 1).isEmpty() && entries(stack).equals(List.of(unknown)),
                "Duplicate yielded multiple sheets or deleted an unloaded mod row");
        var invalid = paper.copy();
        invalid.getTag().putInt(TAG_ITEM_ENCH_LVL, 58);
        h.assertTrue(ItemEnchantments.sanitize(invalid.getTag()).isEmpty()
                        && !ConceptItemGrafting.graftTraitOntoItem(stack, invalid), "Accepted a mismatched payload");
        var unloaded = createItemEnchantPaper(ABSENT, 2, "saved");
        unloaded.getTag().put(ItemEnchantments.ENTRY, unknown.copy());
        var before = unloaded.save(new CompoundTag());
        h.assertTrue(unknown.equals(ItemEnchantments.sanitize(unloaded.getTag()).getCompound(ItemEnchantments.ENTRY))
                        && !ConceptItemGrafting.graftTraitOntoItem(stack, unloaded)
                        && before.equals(unloaded.save(new CompoundTag())), "Missing mod paper was consumed or altered");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_enchant", timeoutTicks = 100)
    public static void droppedEnchantedBook(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var pos = h.absolutePos(new BlockPos(5, 3, 5));
            var curse = entry("minecraft:vanishing_curse", 1);
            var keep = entry(SHARP, 35);
            var unknown = entry(ABSENT, 6);
            var book = store(new ItemStack(Items.ENCHANTED_BOOK), curse, keep, unknown);
            book.getTag().putString("mod:binding", "retained");
            var dropped = new ItemEntity(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, book);
            h.assertTrue(level.addFreshEntity(dropped) && ConceptRecipeSplitter.trySplitItemEntity(level, dropped)
                            && dropped.isRemoved() && !ConceptRecipeSplitter.trySplitItemEntity(level, dropped),
                    "Dropped book was not split exactly once");
            var out = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1), e -> !e.isRemoved())
                    .stream().map(ItemEntity::getItem).toList();
            h.assertTrue(out.size() == 2 && out.stream().allMatch(s -> s.is(Items.ENCHANTED_BOOK))
                            && out.stream().anyMatch(s -> entries(s).equals(List.of(keep, unknown))
                                    && "retained".equals(s.getTag().getString("mod:binding")))
                            && out.stream().anyMatch(s -> entries(s).equals(List.of(curse))
                                    && !s.getTag().contains("mod:binding")), "Split lost or duplicated book rows " + out);
            h.succeed();
        });
    }
}

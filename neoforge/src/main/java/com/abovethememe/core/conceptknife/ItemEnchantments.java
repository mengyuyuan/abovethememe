package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/**
 * Edit the physical entries. EnchantmentHelper.setEnchantments appends to an enchanted
 * book, and rebuilding a whole list from a map discards unregistered rows and custom NBT.
 * Dynamic levels supplied by equipment, another mod or the floor are never extractable here.
 */
public final class ItemEnchantments {
    public static final String ENTRY = "abovethememe:enchantment_entry";
    private static final String ORIGINS = "abovethememe:enchantment_sources";

    private ItemEnchantments() {}

    static boolean isPaper(CompoundTag tag) {
        return KIND_ITEM_ENCH.equals(tag.getString(TAG_PAPER_KIND))
                || !tag.contains(TAG_PAPER_KIND) && tag.contains(TAG_ITEM_ENCH_ID);
    }

    @Nullable
    private static ResourceLocation id(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        return id != null && !id.getPath().isEmpty() ? id : null;
    }

    /** A temporarily missing mod must not make a saved sheet disappear. Resolve only at use. */
    public static CompoundTag sanitize(@Nullable CompoundTag tag) {
        var copy = new CompoundTag();
        if (tag == null || !isPaper(tag)) return copy;
        ResourceLocation id = id(tag.getString(TAG_ITEM_ENCH_ID));
        int level = tag.getInt(TAG_ITEM_ENCH_LVL);
        if (id == null || level <= 0) return copy;
        if (tag.contains(ENTRY)) {
            var row = tag.getCompound(ENTRY);
            if (!id.equals(id(row.getString("id"))) || level != row.getInt("lvl")) return copy;
            copy.put(ENTRY,row.copy());
        }
        copy.putString(TAG_PAPER_KIND,KIND_ITEM_ENCH);
        copy.putString(TAG_ITEM_ENCH_ID,id.toString());
        copy.putInt(TAG_ITEM_ENCH_LVL,level);
        copy.putString(TAG_SOURCE_NAME,tag.getString(TAG_SOURCE_NAME));
        if (tag.contains(TAG_DISPLAY_LABEL,Tag.TAG_STRING))
            copy.putString(TAG_DISPLAY_LABEL,tag.getString(TAG_DISPLAY_LABEL));
        return copy;
    }

    @Nullable
    public static Enchantment resolve(@Nullable CompoundTag tag) {
        if (tag == null || !isPaper(tag) || tag.getInt(TAG_ITEM_ENCH_LVL) <= 0) return null;
        return registered(id(tag.getString(TAG_ITEM_ENCH_ID)));
    }

    @Nullable
    private static Enchantment registered(@Nullable ResourceLocation id) {
        return id != null && Port.enchantments().containsKey(id)
                ? Port.enchantments().get(id) : null;
    }

    static boolean isBook(ItemStack stack) {
        return stack.getItem() instanceof EnchantedBookItem;
    }

    private static String listKey(ItemStack stack) {
        return isBook(stack) ? "StoredEnchantments" : "Enchantments";
    }

    private static net.minecraft.core.component.DataComponentType<net.minecraft.world.item.enchantment.ItemEnchantments>
    component(ItemStack stack) {
        return isBook(stack) ? net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS
                : net.minecraft.core.component.DataComponents.ENCHANTMENTS;
    }

    /** Vanilla components are authoritative. Preserve extra paper metadata only when the native id/level matches. */
    static ListTag rows(ItemStack stack) {
        var extra = StackData.hasTag(stack) ? StackData.getTag(stack).getList(listKey(stack),Tag.TAG_COMPOUND) : new ListTag();
        var nativeRows = stack.get(component(stack));
        if (nativeRows == null) return extra.copy();
        var metadata = index(extra);
        var result = new ListTag();
        for (var entry : nativeRows.entrySet()) {
            var id = Port.enchantments().getKey(entry.getKey().value());
            if (id == null) continue;
            var row = metadata.remove(id);
            if (row == null || row.getInt("lvl") != entry.getIntValue()) {
                row = new CompoundTag();
                row.putString("id",id.toString());
                row.putShort("lvl",(short)entry.getIntValue());
            }
            result.add(row.copy());
        }
        metadata.forEach((id,row) -> { if (registered(id) == null) result.add(row.copy()); });
        return result;
    }

    static void writeRows(ItemStack stack, ListTag rows) {
        var type = component(stack);
        var current = stack.getOrDefault(type, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        var updated = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(current);
        updated.removeIf(holder -> true);
        var metadata = new ListTag();
        index(rows).forEach((id,row) -> {
            var enchant = registered(id);
            if (enchant != null) updated.set(Port.enchantments().wrapAsHolder(enchant), row.getInt("lvl"));
            if (enchant == null || row.size() > 2) metadata.add(row.copy());
        });
        stack.set(type, updated.toImmutable());
        var root = StackData.getTag(stack);
        if (!metadata.isEmpty()) StackData.getOrCreateTag(stack).put(listKey(stack), metadata);
        else if (root != null) root.remove(listKey(stack));
    }

    /** Group duplicates under a single registry ID, never issue a sheet per duplicate row. */
    private static Map<ResourceLocation, CompoundTag> index(ListTag rows) {
        var entries = new LinkedHashMap<ResourceLocation, CompoundTag>();
        for (int i=0; i<rows.size(); i++) {
            var row = rows.getCompound(i);
            var id = id(row.getString("id"));
            if (id != null && row.getInt("lvl") > 0)
                entries.merge(id,row,(a,b) -> a.getInt("lvl") >= b.getInt("lvl") ? a : b);
        }
        return entries;
    }

    static boolean hasRows(ItemStack stack) {
        return !rows(stack).isEmpty();
    }

    /** Split only the known rows. Metadata on the source (including a named book) stays on
     * the retained half. The other half is a new, ordinary book with the selected rows. */
    static ItemStack splitBook(ItemStack retained) {
        var available = index(rows(retained));
        available.keySet().removeIf(id -> registered(id) == null);
        if (available.isEmpty() || isBook(retained) && available.size() == 1) return ItemStack.EMPTY;
        var curses = available.keySet().stream().filter(id -> com.abovethememe.port.Port.curse(registered(id))).toList();
        List<ResourceLocation> moving = !curses.isEmpty() && curses.size() < available.size()
                ? curses : available.keySet().stream().skip(available.size()/2).toList();
        var taken = new ListTag();
        var source = rows(retained);
        var origins = sources(retained);
        for (var id : moving) {
            taken.add(available.get(id).copy());
            remove(source,id);
            origins.remove(id.toString());
        }
        saveSources(retained,origins);
        writeRows(retained, source);
        var out = new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK);
        writeRows(out, taken);
        return out;
    }

    static void describe(ItemStack stack, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        index(rows(stack)).forEach((id,row) -> {
            Enchantment enchantment = registered(id);
            if (enchantment == null) return;
            int level = row.getInt("lvl");
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT,
                    level,id.toString(),"[附魔剥离] " + net.minecraft.world.item.enchantment.Enchantment.getFullname(com.abovethememe.port.Port.enchantments().wrapAsHolder(enchantment), level).getString(),
                    "切下保留原等级和附魔数据，可贴给物品、方块或生物。",false));
        });
    }

    private static ItemStack paper(ResourceLocation id, CompoundTag row, String source) {
        var paper = createItemEnchantPaper(id.toString(),row.getInt("lvl"),source);
        if (row.size() > 2 || !row.contains("lvl",Tag.TAG_SHORT) || !id.toString().equals(row.getString("id")))
            StackData.getOrCreateTag(paper).put(ENTRY,row.copy());
        return paper;
    }

    private static void remove(ListTag list, ResourceLocation id) {
        for (int i=list.size()-1; i>=0; i--)
            if (id.equals(id(list.getCompound(i).getString("id")))) list.remove(i);
    }

    static ItemStack cut(ItemStack stack, String key, int expectedLevel, String source) {
        if (stack.getCount() != 1 || key == null) return ItemStack.EMPTY;
        var id = id(key);
        if (registered(id) == null) return ItemStack.EMPTY;
        var list = rows(stack);
        var row = index(list).get(id);
        if (row == null || expectedLevel > 0 && expectedLevel != row.getInt("lvl")) return ItemStack.EMPTY;
        var origins = sources(stack);
        if (origins.contains(id.toString(),Tag.TAG_STRING)) source = origins.getString(id.toString());
        var paper = paper(id,row,source);
        ItemMechanicInspector.snapshotOriginalEnchsIfAbsent(stack);
        remove(list,id);
        writeRows(stack, list);
        origins.remove(id.toString());
        saveSources(stack,origins);
        return paper;
    }

    /** Prepare the destination before changing any state. Never consume a weaker sheet or
     * truncate a modded enchantment to the old hard-coded level 20 merge limit. */
    @Nullable
    private static CompoundTag prepare(ItemStack target, CompoundTag paper) {
        if (resolve(paper) == null || paper.getInt(TAG_ITEM_ENCH_LVL) > 255) return null;
        var clean = sanitize(paper);
        if (clean.isEmpty()) return null;
        var root = StackData.getTag(target);
        if (root != null && root.contains(listKey(target))) {
            if (!(root.get(listKey(target)) instanceof ListTag list)
                    || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) return null;
        }
        var id = id(clean.getString(TAG_ITEM_ENCH_ID));
        int level = clean.getInt(TAG_ITEM_ENCH_LVL);
        var row = clean.getCompound(ENTRY);
        if (row.isEmpty()) {
            row.putString("id",id.toString());
            setLevel(row,level);
        }
        var existing = index(rows(target)).get(id);
        if (existing == null) return row;
        int previous = existing.getInt("lvl");
        if (level < previous || level == previous && previous >= 255) return null;
        if (level == previous) setLevel(row,level+1);
        for (String key : existing.getAllKeys()) {
            if ("id".equals(key) || "lvl".equals(key)) continue;
            if (row.contains(key) && !existing.get(key).equals(row.get(key))) return null;
            row.put(key,existing.get(key).copy());
        }
        return row;
    }

    private static void setLevel(CompoundTag row, int level) {
        if (level <= Short.MAX_VALUE && !row.contains("lvl",Tag.TAG_INT)) row.putShort("lvl",(short)level);
        else row.putInt("lvl",level);
    }

    static boolean canApply(ItemStack target, CompoundTag paper) {
        return prepare(target,paper) != null;
    }

    static boolean apply(ItemStack target, CompoundTag paper) {
        if (target.getCount() != 1) return false;
        var row = prepare(target,paper);
        if (row == null) return false;
        var id = id(row.getString("id"));
        var origins = sources(target);
        ItemMechanicInspector.snapshotOriginalEnchsIfAbsent(target);
        var list = rows(target);
        remove(list,id);
        list.add(row);
        writeRows(target, list);
        // Keep just provenance. The current enchantment row remains the only source of power.
        origins.putString(id.toString(),paper.getString(TAG_SOURCE_NAME));
        saveSources(target,origins);
        return true;
    }

    static boolean hasAttached(ItemStack stack) {
        return StackData.hasTag(stack) && StackData.getTag(stack).contains(ORIGINS,Tag.TAG_COMPOUND)
                && !StackData.getTag(stack).getCompound(ORIGINS).isEmpty();
    }

    /** Upgrade old block stacks before their next edit. Only old saves need the snapshot
     * comparison. Later anvil or mod changes must not be mistaken for a new graft. */
    private static CompoundTag sources(ItemStack stack) {
        var root = StackData.getTag(stack);
        if (root == null) return new CompoundTag();
        if (root.contains(ORIGINS,Tag.TAG_COMPOUND)) return root.getCompound(ORIGINS);
        var result = new CompoundTag();
        if (stack.getItem() instanceof BlockItem && root.getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED)) {
            var prior = index(root.getList(ItemMechanicInspector.TAG_ORIG_ENCHS,Tag.TAG_COMPOUND));
            index(rows(stack)).forEach((id,row) -> {
                if (!prior.containsKey(id) || prior.get(id).getInt("lvl") < row.getInt("lvl"))
                    result.putString(id.toString(),stack.getHoverName().getString());
            });
        }
        return result;
    }

    private static void saveSources(ItemStack stack, CompoundTag origins) {
        var root = StackData.getTag(stack);
        // An empty marker distinguishes a fully re-cut block from a legacy snapshot.
        if (!origins.isEmpty() || stack.getItem() instanceof BlockItem
                && root.getBoolean(ItemMechanicInspector.TAG_ORIG_ENCHS_SAVED))
            root.put(ORIGINS,origins);
        else root.remove(ORIGINS);
    }

    /** Native enchantments live outside the ordinary graft descriptor list. */
    public static List<ItemStack> placementPapers(ItemStack block) {
        if (!(block.getItem() instanceof BlockItem) || !StackData.hasTag(block)) return List.of();
        var origins = sources(block);
        if (origins.isEmpty()) return List.of();
        var result = new ArrayList<ItemStack>();
        index(rows(block)).forEach((id,row) -> {
            String key = id.toString();
            if (origins.contains(key,Tag.TAG_STRING))
                result.add(paper(id,row,origins.getString(key)));
        });
        return result;
    }
}

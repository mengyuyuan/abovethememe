package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.ItemMechanicInspector.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Match the particular stack, including while a block moves between inventory and world. */
final class ItemReturn {
    static final String CUTS = "abovethememe:missing_traits";
    private static final String COOLING = "abovethememe:restored_ready";

    static boolean cooling(ItemStack stack,net.minecraft.world.level.Level level) {
        var tag=ConceptRules.data(stack);
        if (tag==null || !tag.contains(COOLING)) return false;
        if (tag.getLong(COOLING)>level.getGameTime()) return true;
        if (!level.isClientSide) ConceptRules.clear(stack,COOLING);
        return false;
    }
    private static final Set<String> FLAGS = Set.of(
            TAG_SEVERED_FOOD, TAG_SEVERED_ALWAYS_EAT, TAG_SEVERED_FOIL, TAG_SEVERED_FIRE_RESIST,
            TAG_SEVERED_MAX_STACK, TAG_SEVERED_FUEL, TAG_SEVERED_PEARL_TP, TAG_SEVERED_PEARL_RECOIL,
            TAG_SEVERED_FLOW, TAG_SEVERED_SPECIAL, TAG_SEVERED_DURABILITY, OobFrameConcept.TAG_SEVERED_FRAME,
            ArmorShell.CUT, NativeMeal.CUT, PlacementPower.CUT, IngredientPower.CUT, UpgradePart.CUT,
            LoomPattern.CUT, MountArmor.CUT);
    private ItemReturn() {}

    static CompoundTag before(ItemStack item) {
        CompoundTag tag = ConceptRules.data(item);
        CompoundTag saved = new CompoundTag();
        if (tag != null) {
            for (String flag : FLAGS) if (tag.getBoolean(flag)) saved.putBoolean(flag, true);
            saved.putInt("mask", placementLosses(tag));
            saved.putBoolean("unbreakable", tag.getBoolean("Unbreakable"));
        }
        return saved;
    }

    private static CompoundTag register(ItemStack item, ItemStack paper, int bits) {
        long id = ThreadLocalRandom.current().nextLong();
        var mark = CutOrigin.stamp(paper);
        mark.putLong("cut", id);
        mark.putString("item", BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
        mark.putInt("flag", bits);
        var entry = new CompoundTag();
        entry.putLong("id", id);
        entry.putInt("bits", bits);
        var target = ConceptRules.write(item);
        var list = target.getList(CUTS, Tag.TAG_COMPOUND);
        list.add(entry);
        target.put(CUTS, list);
        return entry;
    }

    static ItemStack finish(ItemStack item, ItemStack paper, CompoundTag saved, String action) {
        if (paper.isEmpty() || item.isEmpty()) return paper;
        var tag = ConceptRules.data(item);
        if (tag == null || !(paper.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem)) return paper;
        int bits = placementLosses(tag) & ~saved.getInt("mask");
        for (String flag : FLAGS) if (!saved.getBoolean(flag) && tag.getBoolean(flag)) {
            var record = register(item, paper, bits);
            record.putString("field", flag);
            if (TAG_SEVERED_SPECIAL.equals(flag)) {
                var power=ConceptRules.data(paper);
                if (power!=null && ItemPowerActivation.isPower(power) && tag.contains(COOLING)) {
                    power.putLong(ItemPowerActivation.READY,Math.max(power.getLong(ItemPowerActivation.READY),tag.getLong(COOLING)));
                    tag.remove(COOLING);
                }
                rememberPower(record,power);
            }
            if (TAG_SEVERED_DURABILITY.equals(flag)) record.putBoolean("unbreakable", saved.getBoolean("unbreakable"));
            return paper;
        }
        if (bits != 0) register(item, paper, bits);
        else if (action != null && action.startsWith("food_effect:")) {
            int index = Integer.parseInt(action.substring("food_effect:".length()));
            if (getSeveredFoodEffectIndices(item).contains(index)) register(item, paper, 0).putInt("effect", index);
        }
        return paper;
    }

    static void placed(ServerLevel level, BlockPos at, ItemStack source, int mask) {
        var tag = ConceptRules.data(source);
        if (tag == null) return;
        var cuts = tag.getList(CUTS, Tag.TAG_COMPOUND);
        var data = BlockSeverSavedData.get(level);
        for (int i = 0; i < cuts.size(); i++) {
            var entry = cuts.getCompound(i);
            data.returns.add(at.asLong(), entry.getLong("id"), mask & entry.getInt("bits"));
        }
    }

    static void carry(ItemStack target, CompoundTag saved) {
        if (!target.isEmpty() && saved.contains("cuts", Tag.TAG_LIST))
            ConceptRules.write(target).put(CUTS, saved.get("cuts").copy());
    }

    // The portable payload is rebuilt for each host. Keep the precise cut, never
    // an arbitrary nested tag supplied by another paper or a different skill.
    /** Keep only the origin of the exact item trait that survived sanitization. */
    static void copySpecialOrigin(CompoundTag paper, CompoundTag clean) {
        var mark = CutOrigin.read(paper);
        if (mark == null || !mark.contains("cut", Tag.TAG_LONG) || mark.getInt("bit") != 0) return;
        String item = paper.getString(TAG_SOURCE_ITEM_ID);
        String id = paper.getString(TAG_KEY_ID);
        if (item.isEmpty() || !item.equals(mark.getString("item"))
                || !KIND_ITEM_SPECIAL.equals(paper.getString(TAG_PAPER_KIND))
                || !KIND_ITEM_SPECIAL.equals(clean.getString(TAG_PAPER_KIND))
                || !item.equals(clean.getString(TAG_SOURCE_ITEM_ID))
                || id.isEmpty() || !id.equals(clean.getString(TAG_KEY_ID))) return;
        var copy = new CompoundTag();
        copy.putString("kind", KIND_ITEM_SPECIAL);
        copy.putString("id", id);
        copy.putInt("bit", 0);
        copy.putString("item", item);
        copy.putInt("flag", mark.getInt("flag"));
        copy.putLong("cut", mark.getLong("cut"));
        clean.put(CutOrigin.ROOT, copy);
    }

    private static CompoundTag match(ItemStack target, CompoundTag paper) {
        var tag = ConceptRules.data(target);
        if (tag == null || paper == null || target.isEmpty()) return null;
        int mask = placementLosses(tag);
        var cuts = tag.getList(CUTS, Tag.TAG_COMPOUND);
        var mark = CutOrigin.read(paper);
        if (mark != null && mark.contains("cut")) {
            for (int i = 0; i < cuts.size(); i++) {
                var entry = cuts.getCompound(i);
                if (entry.getLong("id") != mark.getLong("cut")) continue;
                var field = entry.getString("field");
                if (FLAGS.contains(field) && tag.getBoolean(field)
                        || (mask & entry.getInt("bits")) != 0
                        || entry.contains("effect") && getSeveredFoodEffectIndices(target).contains(entry.getInt("effect")))
                    return entry;
            }
        } else if (!paper.contains(CutOrigin.ROOT) && tag.getBoolean(TAG_SEVERED_SPECIAL)
                && ActionCustody.legacyMatch(target, paper)) {
            // Earlier use-on-block powers kept the per-stack UUID but lost the cut stamp.
            for (int i = 0; i < cuts.size(); i++) {
                var row = cuts.getCompound(i);
                if (TAG_SEVERED_SPECIAL.equals(row.getString("field"))) return row;
            }
        } else if (!paper.contains(CutOrigin.ROOT) && mask != 0 && cuts.isEmpty()
                && target.getHoverName().getString().equals(paper.getString(TAG_SOURCE_NAME))) {
            int missing = BlockReturn.legacyBits(paper, mask);
            if (missing != 0) {
                var old = new CompoundTag();
                old.putInt("bits", missing);
                return old;
            }
        }
        return null;
    }

    static boolean matches(ItemStack target, CompoundTag paper) {
        return match(target, paper) != null;
    }

    // Track just the keys owned by this cut. If a configuration was cleared by
    // the borrower it must not silently come back from the disabled original.
    private static void rememberPower(CompoundTag row, CompoundTag paper) {
        if (paper==null || !ItemPowerActivation.isPower(paper)) return;
        var data=paper.getCompound(TAG_SOURCE_ITEM_NBT);
        var keys=new CompoundTag();
        for (String key:data.getAllKeys()) if (powerField(key)) keys.putBoolean(key,true);
        if (!keys.isEmpty()) row.put("powerKeys",keys);
        ItemPowerActivation.rememberComponents(row,data);
    }

    private static boolean powerField(String key) {
        if (key.startsWith("abovethememe:") || key.startsWith("above$")) return false;
        return switch (key) {
            case "AttributeModifiers","Damage","display","Enchantments","StoredEnchantments",
                    "Unbreakable","RepairCost","HideFlags","CustomModelData","CanDestroy","CanPlaceOn" -> false;
            default -> true;
        };
    }

    private static boolean rejoinPower(ItemStack target,CompoundTag row,CompoundTag paper) {
        if (!ItemPowerActivation.isPower(paper)) return true;
        var state=paper.getCompound(TAG_SOURCE_ITEM_NBT);
        if (ItemPowerActivation.source(paper)!=target.getItem() || !ItemPowerActivation.portable(state)
                || !ItemPowerActivation.rejoinComponents(target,row,state)) return false;
        var tag=ConceptRules.write(target);
        for (String key:row.getCompound("powerKeys").getAllKeys())
            if (!state.contains(key) && powerField(key)) tag.remove(key);
        for (String key:state.getAllKeys()) if (powerField(key)) tag.put(key,state.get(key).copy());
        // Restore the native ability with its remaining cooldown and only its own missing tracks.
        // The source paper may have traversed several other hosts before coming back.
        if (paper.getLong(ItemPowerActivation.READY)>0)
            tag.putLong(COOLING,paper.getLong(ItemPowerActivation.READY));
        WaveCues.restore(target,state);
        return true;
    }

    static boolean restore(ItemStack target, CompoundTag paper) {
        var row = match(target, paper);
        if (row == null) return false;
        if (TAG_SEVERED_SPECIAL.equals(row.getString("field")) && !rejoinPower(target,row,paper)) return false;
        var tag = ConceptRules.write(target);
        int bits = row.getInt("bits");
        if ((bits & BLOCK_UI) != 0 && paper.contains(TAG_UI_BE_NBT)) {
            if (tag.contains("BlockEntityTag")) return false;
            tag.put("BlockEntityTag", paper.getCompound(TAG_UI_BE_NBT).copy());
        }
        if (bits != 0) {
            var removed = new CompoundTag();
            writeSevered(removed, bits);
            for (String key : removed.getAllKeys()) {
                if (key.equals(SEVERED_MASK) || key.equals(BlockEssence.LOST)) {
                    int left = tag.getInt(key) & ~bits;
                    if (left != 0) {
                        tag.putInt(key, left);
                        continue;
                    }
                }
                tag.remove(key);
            }
        }
        String field = row.getString("field");
        if (FLAGS.contains(field)) tag.remove(field);
        if (TAG_SEVERED_SPECIAL.equals(field)) ActionCustody.restored(tag);
        if (TAG_SEVERED_DURABILITY.equals(field)) {
            if (row.getBoolean("unbreakable")) tag.putBoolean("Unbreakable", true);
            else tag.remove("Unbreakable");
            tag.remove(TAG_ORIG_UNBREAKABLE_SAVED);
            tag.remove(TAG_ORIG_UNBREAKABLE);
        }
        if (row.contains("effect")) {
            int[] rest = getSeveredFoodEffectIndices(target).stream().filter(i -> i != row.getInt("effect"))
                    .mapToInt(Integer::intValue).toArray();
            if (rest.length == 0) tag.remove(TAG_SEVERED_FOOD_EFFECTS);
            else tag.putIntArray(TAG_SEVERED_FOOD_EFFECTS, rest);
        }
        var cuts = tag.getList(CUTS, Tag.TAG_COMPOUND);
        cuts.remove(row);
        if (cuts.isEmpty()) tag.remove(CUTS);
        if (tag.isEmpty()) ConceptRules.replace(target, null);
        return true;
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/**
 * Provenance belongs to the sheet, not to whoever picked it up. A paper may
 * change hands, but a different trait assembled on that paper is not the cut.
 */
final class CutOrigin {
    static final String ROOT = "abovethememe:cut";
    private CutOrigin() {}

    static CompoundTag stamp(ItemStack sheet) {
        return bind(sheet, new CompoundTag());
    }

    private static CompoundTag bind(ItemStack sheet, CompoundTag mark) {
        CompoundTag tag = ConceptRules.write(sheet);
        mark.putString("kind", tag.getString(TAG_PAPER_KIND));
        mark.putString("id", tag.getString(TAG_KEY_ID));
        mark.putInt("bit", tag.getInt(TAG_TRAIT_BIT));
        tag.put(ROOT, mark);
        return mark;
    }

    /** Rebuilt sheets have a new local display name and sometimes a different
     * paper kind. Rebind the source to that exact reconstructed representation. */
    static void passOn(ItemStack sheet, CompoundTag mark) {
        if (sheet.isEmpty() || mark == null || mark.isEmpty()) return;
        bind(sheet, mark.copy());
    }

    static CompoundTag read(CompoundTag tag) {
        if (tag == null || !tag.contains(ROOT, Tag.TAG_COMPOUND)) return null;
        var mark = tag.getCompound(ROOT);
        return mark.getString("kind").equals(tag.getString(TAG_PAPER_KIND))
                && mark.getString("id").equals(tag.getString(TAG_KEY_ID))
                && mark.getInt("bit") == tag.getInt(TAG_TRAIT_BIT) ? mark : null;
    }
}

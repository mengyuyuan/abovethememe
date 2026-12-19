package com.abovethememe.fabric;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/** Preserve the typed checks used by the older photo, trait and entity codecs. */
public interface TagTypes {
    default boolean oob$contains(String key,int type) {
        Tag value = ((CompoundTag)this).get(key);
        return type == 99 ? value instanceof NumericTag : value != null && value.getId() == type;
    }

    default ListTag oob$list(String key,int elementType) {
        ListTag values = ((CompoundTag)this).getListOrEmpty(key);
        // 26.3 permits heterogeneous lists, but old callers can cast every entry.
        for (Tag tag : values) if (tag.getId() != elementType) return new ListTag();
        return values;
    }
}

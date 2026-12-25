package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.Locale;
import java.util.Set;

/** A reusable recipe identity can remember variants and modes, never the donor's stored energy. */
final class MaterialState {
    private MaterialState() {}

    /** Only called on bounded, validated material components and capabilities. */
    static CompoundTag identity(CompoundTag source) {
        var copy = source.copy();
        stripCharge(copy);
        return copy;
    }

    private static void stripCharge(Tag value) {
        if (value instanceof CompoundTag node) {
            for (String key : Set.copyOf(node.getAllKeys())) {
                String path = key.substring(key.indexOf(':') + 1).toLowerCase(Locale.ROOT).replace("_", "");
                // A machine's "energy" side configuration is a compound, not its charge.
                if (node.contains(key, Tag.TAG_ANY_NUMERIC) && switch (path) {
                    case "energy", "energystorage", "energystored", "storedenergy", "storedfe", "storedrf" -> true;
                    default -> false;
                }) node.remove(key);
                else stripCharge(node.get(key));
            }
        } else if (value instanceof ListTag list) {
            for (Tag child : list) stripCharge(child);
        }
    }
}

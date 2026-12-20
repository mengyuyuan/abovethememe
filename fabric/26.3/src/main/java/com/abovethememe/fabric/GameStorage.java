package com.abovethememe.fabric;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Keep the mod's payload keys and loaders. Fabric permits a null vanilla data fixer. */
public abstract class GameStorage extends SavedData {
    public abstract CompoundTag save(CompoundTag output);

    public static <T extends GameStorage> SavedDataType<T> dataType(String path, Supplier<T> create,
                                                                  Function<CompoundTag,T> load) {
        return new SavedDataType<>(Identifier.fromNamespaceAndPath("abovethememe", path), create,
                CompoundTag.CODEC.xmap(load, value -> value.save(new CompoundTag())), null);
    }
}

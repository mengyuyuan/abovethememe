package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Keep ticket validity in the overworld, including when a paper crosses dimensions. */
final class BladeLedger extends SavedData {
    private static final String ID="abovethememe_blade_parts";
    final BladeBook book=new BladeBook(this::setDirty);

    static BladeBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(BladeLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static BladeLedger load(CompoundTag tag) {
        var data=new BladeLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }
}

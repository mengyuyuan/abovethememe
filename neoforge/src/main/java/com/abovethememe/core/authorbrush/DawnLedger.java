package com.abovethememe.core.authorbrush;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** One book per server, independent of loaded dimensions. */
final class DawnLedger extends SavedData {
    private static final String ID="abovethememe_dawn_pages";
    final DawnBook book=new DawnBook(this::setDirty);

    static DawnBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(DawnLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static DawnLedger load(CompoundTag tag) {
        var data=new DawnLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }
}

package com.abovethememe.core.authorbrush;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** One book per server, independent of loaded dimensions. */
final class InkLedger extends SavedData {
    private static final String ID="abovethememe_ink_history";
    final InkArchive book=new InkArchive(this::setDirty);

    static InkArchive get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(InkLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static InkLedger load(CompoundTag tag) {
        var data=new InkLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Keep ticket validity in the overworld, including when a paper crosses dimensions. */
final class BreathLedger extends SavedData {
    private static final String ID="abovethememe_last_breath";
    final BreathBook book=new BreathBook(this::setDirty);

    static BreathBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(BreathLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static BreathLedger load(CompoundTag tag) {
        var data=new BreathLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Keep ticket validity in the overworld, including when a paper crosses dimensions. */
final class ActionLedger extends SavedData {
    private static final String ID="abovethememe_action_routes";
    final ActionBook book=new ActionBook(this::setDirty);

    static ActionBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ActionLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static ActionLedger load(CompoundTag tag) {
        var data=new ActionLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import com.abovethememe.port.StackData;

/** Keep ticket validity in the overworld, including when a paper crosses dimensions. */
final class WaitLedger extends SavedData {
    private static final String ID="abovethememe_machine_waits";
    final WaitBook book=new WaitBook(this::setDirty);

    static WaitBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WaitLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static WaitLedger load(CompoundTag tag) {
        var data=new WaitLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }

    static void reshape(ItemStack existing, ItemStack replacement) {
        StackData.getOrCreateTag(existing).merge(StackData.getTag(replacement));
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Keep ticket validity in the overworld, including when a paper crosses dimensions. */
final class SkillLedger extends SavedData {
    private static final String ID="abovethememe_skill_pairs";
    final SkillPairBook book=new SkillPairBook(this::setDirty);

    static SkillPairBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SkillLedger::new,(tag,provider) -> load(tag)),ID).book;
    }

    static boolean valid(String key) {
        if (!key.contains("!") || !(key.startsWith(SkillChannels.FORM+"|") || key.startsWith(SkillChannels.EFFECT+"|"))) return true;
        var server=net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server==null || !server.isSameThread() || server.overworld()==null || get(server).valid(key);
    }

    static SkillLedger load(CompoundTag tag) {
        var data=new SkillLedger();
        data.book.read(tag);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider registries) {
        return book.write(tag);
    }
}

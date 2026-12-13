package com.abovethememe.core.resonance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** Observations are transient. Only a retained, non-empty recording is written to the save. */
final class ActionLibrary extends SavedData {
    static final int MAX_RECENT = 2048;
    static final int MAX_RETAINED = 4096;
    private final LinkedHashMap<String, ActionClip> recent = new LinkedHashMap<>();
    private final LinkedHashMap<String, ActionClip> retained = new LinkedHashMap<>();

    static ActionLibrary get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(ActionLibrary::new, (tag, provider) -> ActionLibrary.load(tag)), "abovethememe_action_media");
    }

    static boolean validId(@Nullable String id) {
        if (id == null || id.length() != 16 || id.equals("0000000000000000")) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'f')) return false;
        }
        return true;
    }

    String open(ActionClip clip) {
        String id;
        do {
            id = HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextLong());
        } while (!validId(id) || retained.containsKey(id) || recent.containsKey(id));
        if (recent.size() >= MAX_RECENT) recent.remove(recent.keySet().iterator().next());
        recent.put(id, clip);
        return id;
    }

    void retain(String id) {
        if (!validId(id) || retained.containsKey(id) || retained.size() >= MAX_RETAINED) return;
        ActionClip clip = recent.get(id);
        if (clip == null) return;
        clip.requested = true;
        // A paper can be made before the shot sound arrives later in the same tick.
        // Defer promotion until the first emission in this case.
        if (clip.empty()) return;
        recent.remove(id);
        retained.put(id, clip);
        setDirty();
    }

    void changed(String id, ActionClip clip) {
        if (retained.get(id) == clip) setDirty();
        else if (clip.requested) retain(id);
    }

    @Nullable ActionClip find(String id, ResourceLocation ability) {
        if (!validId(id)) return null;
        ActionClip clip = retained.get(id);
        if (clip == null) clip = recent.get(id);
        return clip != null && !clip.empty() && clip.ability.equals(ability) ? clip : null;
    }

    static ActionLibrary load(CompoundTag tag) {
        var out = new ActionLibrary();
        ListTag entries = tag.getList("clips", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(entries.size(), MAX_RETAINED); i++) {
            CompoundTag data = entries.getCompound(i);
            String id = data.getString("id");
            if (!validId(id)) continue;
            ActionClip clip = ActionClip.load(data);
            if (clip != null) out.retained.putIfAbsent(id, clip);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag out, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        retained.forEach((id, clip) -> {
            CompoundTag data = clip.save();
            data.putString("id", id);
            entries.add(data);
        });
        out.put("clips", entries);
        return out;
    }
}

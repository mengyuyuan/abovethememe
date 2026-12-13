package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Authority for severed relations. The paper is a revocable ticket, never an
 * inventory snapshot or a client-provided list of coordinates. Every re-cut
 * rotates its id, so an old sheet cannot take over a newer endpoint.
 */
final class RelationBook extends SavedData {
    static final String STAMP = "abovethememe:relation";
    static final String PAIR = "chest", MAGNET = "xp", SHOT = "shot";
    private static final String STORE = "abovethememe_knife_relations";

    record Edge(UUID id, UUID owner, String kind, CompoundTag data) {
        boolean live() { return data.getBoolean("Live"); }
        boolean signed(UUID actor, String type) { return kind.equals(type) && owner.equals(actor); }
        boolean in(ServerLevel level) { return level.dimension().location().toString().equals(data.getString("Dim")); }
    }

    // Except for chests, a player has one loose end of each kind. It is always
    // recoverable via X, even after a paper or its item carrier burns up.
    private final Map<UUID, Edge> tickets = new HashMap<>();
    private final Map<String, Map<UUID,Edge>> byKind = new HashMap<>();

    static RelationBook get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(RelationBook::new, (tag, provider) -> RelationBook.load(tag)), STORE);
    }

    Edge stamped(CompoundTag tag) {
        return tag != null && tag.hasUUID(STAMP) ? tickets.get(tag.getUUID(STAMP)) : null;
    }

    Edge current(UUID owner, String kind) {
        return forKind(kind).get(owner);
    }

    Map<UUID,Edge> forKind(String kind) { return byKind.getOrDefault(kind, Map.of()); }

    private void index(Edge edge) {
        tickets.put(edge.id,edge);
        if (!edge.kind.equals(PAIR)) {
            byKind.computeIfAbsent(edge.kind,k -> new HashMap<>()).put(edge.owner,edge);
        }
    }

    Edge issue(UUID owner, String kind, CompoundTag data) {
        Edge prior = current(owner,kind);
        if (prior != null) retire(prior);
        Edge fresh = new Edge(UUID.randomUUID(),owner,kind,data);
        index(fresh);
        setDirty();
        return fresh;
    }

    void retire(Edge edge) {
        tickets.remove(edge.id,edge);
        if (byKind.containsKey(edge.kind)) byKind.get(edge.kind).remove(edge.owner,edge);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag out, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        for (Edge edge : tickets.values()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("Id",edge.id);
            row.putUUID("Owner",edge.owner);
            row.putString("Kind",edge.kind);
            row.put("Endpoints",edge.data.copy());
            entries.add(row);
        }
        out.put("Links",entries);
        return out;
    }

    static RelationBook load(CompoundTag in) {
        RelationBook book = new RelationBook();
        ListTag entries = in.getList("Links",Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag row = entries.getCompound(i);
            if (!row.hasUUID("Id") || !row.hasUUID("Owner") || !row.contains("Endpoints",Tag.TAG_COMPOUND)) continue;
            Edge edge = new Edge(row.getUUID("Id"),row.getUUID("Owner"),row.getString("Kind"),row.getCompound("Endpoints"));
            if (!edge.kind.isBlank() && book.current(edge.owner,edge.kind) == null) book.index(edge);
        }
        return book;
    }
}

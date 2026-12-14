package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Per-save index. A portal has exactly one end in circulation, either a bearer paper or a host. */
final class GateLinks {
    static final int MAX_CELLS = 21 * 21;
    private record Cell(String dimension, BlockPos pos) {}
    private final Set<Link> pending = new LinkedHashSet<>();
    private final Map<Cell, Link> byCell = new HashMap<>();
    private final Map<UUID, Link> byTicket = new HashMap<>(), byHost = new HashMap<>();

    static final class Link {
        final String dimension;
        final int kind;
        final List<BlockPos> cells;
        final BlockPos base;
        CompoundTag gateway = new CompoundTag();
        boolean legacy;
        UUID ticket = UUID.randomUUID(), owner, host;
        // Transient. Never keep a player or world alive across reload.
        int shown, entityId;

        Link(String dimension, int kind, List<BlockPos> cells, UUID owner) {
            this.dimension = dimension;
            this.kind = kind;
            this.cells = List.copyOf(cells);
            this.owner = owner;
            AABB box = new AABB(cells.get(0));
            for (BlockPos pos : cells) box = box.minmax(new AABB(pos));
            var center = box.getCenter();
            base = cells.stream().min(Comparator.comparingInt((BlockPos p) -> p.getY())
                    .thenComparingDouble(p -> p.distToCenterSqr(center))).orElseThrow();
        }
    }

    Link host(UUID who) { return byHost.get(who); }
    Link ticket(UUID id) { return byTicket.get(id); }
    Link at(ServerLevel level, BlockPos pos) {
        String dim = level.dimension().location().toString();
        Link exact = byCell.get(new Cell(dim, pos));
        if (exact != null) return exact;
        for (Direction d : Direction.values()) {
            Link link = byCell.get(new Cell(dim, pos.relative(d)));
            // Adjacent access only rescues a ticket after destruction of its original surface.
            if (link != null && level.hasChunkAt(pos.relative(d))
                    && LivingGate.kind(level.getBlockState(pos.relative(d))) != link.kind) return link;
        }
        return null;
    }

    boolean occupied(String dim, BlockPos pos) { return byCell.containsKey(new Cell(dim, pos)); }

    void register(Link link) {
        if (link.legacy) pending.add(link);
        byTicket.put(link.ticket, link);
        if (link.host != null) byHost.put(link.host, link);
        for (var pos : link.cells) byCell.put(new Cell(link.dimension, pos), link);
    }

    void remove(Link link) {
        pending.remove(link);
        byTicket.remove(link.ticket);
        if (link.host != null) byHost.remove(link.host);
        for (var pos : link.cells) byCell.remove(new Cell(link.dimension, pos));
    }

    // Old saves left a disabled surface in the source dimension. Retire it once
    // its chunks load naturally, independently of the bearer's position or login.
    boolean migrate(net.minecraft.server.MinecraftServer server) {
        return pending.removeIf(link -> {
            var level = server.getLevel(WorldConceptSavedData.resolveDimKey(link.dimension));
            if (level == null || !link.cells.stream().allMatch(level::hasChunkAt)) return false;
            LivingGate.withdraw(level, link);
            link.legacy = false;
            return true;
        });
    }

    void bind(Link link, UUID host) {
        link.host = host;
        link.owner = host;
        byHost.put(host, link);
    }

    void reissue(Link link) {
        if (link.host != null) byHost.remove(link.host);
        link.host = null;
        link.shown = 0;
        byTicket.remove(link.ticket);
        link.ticket = UUID.randomUUID();
        byTicket.put(link.ticket, link);
    }

    CompoundTag write(CompoundTag data) {
        var list = new ListTag();
        for (var link : byTicket.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Ticket",link.ticket);
            t.putUUID("Owner",link.owner);
            if (link.host != null) t.putUUID("Host",link.host);
            t.putString("Dim",link.dimension);
            t.putInt("Kind",link.kind);
            t.putBoolean("Moved",!link.legacy);
            if (!link.gateway.isEmpty()) t.put("Gateway",link.gateway.copy());
            t.putLongArray("Cells",link.cells.stream().mapToLong(BlockPos::asLong).toArray());
            list.add(t);
        }
        data.put("Gates",list);
        return data;
    }

    void read(CompoundTag data) {
        for (var tag : data.getList("Gates", Tag.TAG_COMPOUND)) {
            var t = (CompoundTag) tag;
            long[] cells = t.getLongArray("Cells");
            int kind = t.getInt("Kind");
            if (!t.hasUUID("Ticket") || !t.hasUUID("Owner") || cells.length == 0 || cells.length > MAX_CELLS
                    || kind < 1 || kind > 4 || WorldConceptSavedData.resolveDimKey(t.getString("Dim")) == null) continue;
            Link link = new Link(t.getString("Dim"),kind,Arrays.stream(cells).mapToObj(BlockPos::of).toList(),t.getUUID("Owner"));
            link.legacy = !t.getBoolean("Moved");
            link.gateway = t.getCompound("Gateway").copy();
            link.ticket = t.getUUID("Ticket");
            if (t.hasUUID("Host")) link.host = t.getUUID("Host");
            if (byTicket.containsKey(link.ticket) || byHost.containsKey(link.host)
                    || link.cells.stream().anyMatch(p -> occupied(link.dimension,p))) continue;
            register(link);
        }
    }
}

package com.abovethememe.core.authorbrush;

import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** One server-confirmed stroke, visible to its writer only. No text, item or entity snapshots. */
public record AuthorInk(Kind kind, int target, int count, int revived, List<BlockPos> sites) {
    public enum Kind { STUDY, REPLAY, ITEM, SUBJECT, BLOCK, CAPTURE, ZONE, UNDO, ERASE, REDACT, EDIT, FAILED }
    public static final int MAX_SITES = 18;

    public AuthorInk {
        if (sites.size() > MAX_SITES) throw new IllegalArgumentException("Too many ink marks");
        sites = List.copyOf(sites);
    }

    public static void mark(ServerPlayer actor, Kind kind, int target, int count, BlockPos pos) {
        if (actor == null || actor.connection == null) return;
        if (kind==Kind.EDIT || kind==Kind.REDACT)
            com.abovethememe.yulong.FieldLog.incident(actor,"author_brush",kind==Kind.EDIT ?
                    "现场的一行经过被重新写入。" : "一段曾经发生的事被划掉了。");
        ModNetwork.sendToPlayer(actor, new AuthorInk(kind, target, count, 0,
                pos == null ? List.of() : List.of(pos.immutable())));
    }

    public static void undo(ServerPlayer actor, int blocks, int revived, List<BlockPos> sites) {
        if (actor == null || actor.connection == null || (blocks == 0 && revived == 0)) return;
        com.abovethememe.yulong.FieldLog.incident(actor,"author_brush",
                "复原了 "+blocks+" 格方块，带回 "+revived+" 个生命。");
        ModNetwork.sendToPlayer(actor, new AuthorInk(Kind.UNDO, -1, blocks, revived, sites));
    }

    public static void encode(AuthorInk msg, FriendlyByteBuf out) {
        out.writeByte(msg.kind.ordinal());
        out.writeVarInt(msg.target);
        out.writeVarInt(msg.count);
        out.writeVarInt(msg.revived);
        out.writeByte(msg.sites.size());
        for (BlockPos site : msg.sites) out.writeLong(site.asLong());
    }

    public static AuthorInk decode(FriendlyByteBuf in) {
        int type = in.readUnsignedByte();
        int target = in.readVarInt(), count = in.readVarInt(), revived = in.readVarInt();
        int size = in.readUnsignedByte();
        if (type >= Kind.values().length || size > MAX_SITES)
            throw new IllegalArgumentException("Invalid brush receipt");
        var marks = new ArrayList<BlockPos>(size);
        for (int i = 0; i < size; i++) marks.add(BlockPos.of(in.readLong()));
        return new AuthorInk(Kind.values()[type], target, count, revived, marks);
    }
}

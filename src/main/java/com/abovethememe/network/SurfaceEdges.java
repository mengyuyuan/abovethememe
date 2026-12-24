package com.abovethememe.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Nearby visible banks only. No owner identifiers, tickets, or remote destinations. */
public record SurfaceEdges(List<Stroke> edges) {
    public static final int LIMIT=128;
    public static final SurfaceEdges EMPTY=new SurfaceEdges(List.of());
    public record Stroke(BlockPos block,Direction face,Direction out,int dye) {}

    public static void encode(SurfaceEdges value,FriendlyByteBuf buf) {
        buf.writeVarInt(value.edges.size());
        for (var edge:value.edges) {
            buf.writeBlockPos(edge.block);
            buf.writeByte(edge.face.get3DDataValue()*6+edge.out.get3DDataValue());
            buf.writeByte(edge.dye);
        }
    }

    public static SurfaceEdges decode(FriendlyByteBuf buf) {
        int count=buf.readVarInt();
        if (count<0 || count>LIMIT) throw new IllegalArgumentException("Invalid surface edge count");
        var edges=new ArrayList<Stroke>(count);
        for (int i=0;i<count;i++) {
            var pos=buf.readBlockPos();
            int sides=buf.readUnsignedByte(), dye=buf.readUnsignedByte();
            if (sides>=36) throw new IllegalArgumentException("Invalid surface edge orientation");
            var face=Direction.from3DDataValue(sides/6);
            var out=Direction.from3DDataValue(sides%6);
            if (face.getAxis()!=out.getAxis()) edges.add(new Stroke(pos,face,out,dye));
        }
        return new SurfaceEdges(List.copyOf(edges));
    }
}

package com.abovethememe.network;

import com.abovethememe.core.conceptknife.Adhesion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Only the state substitutions for the following piston block event. */
public record AdhesionStrokePacket(BlockPos base, Map<BlockPos,BlockState> states) {
    public AdhesionStrokePacket {
        base=base.immutable();
        states=Map.copyOf(states);
    }

    public static void encode(AdhesionStrokePacket p, FriendlyByteBuf out) {
        out.writeBlockPos(p.base);
        out.writeVarInt(p.states.size());
        p.states.forEach((pos,state)->{
            out.writeBlockPos(pos);
            out.writeVarInt(Block.getId(state));
        });
    }

    public static AdhesionStrokePacket decode(FriendlyByteBuf in) {
        var base=in.readBlockPos();
        int size=in.readVarInt();
        if (size<0 || size>in.readableBytes()/(Long.BYTES+1))
            throw new IllegalArgumentException("Invalid piston state count");
        var states=new HashMap<BlockPos,BlockState>();
        for (int i=0;i<size;i++) states.put(in.readBlockPos(),Block.stateById(in.readVarInt()));
        return new AdhesionStrokePacket(base,states);
    }

    public static void handle(AdhesionStrokePacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.handle(p)));
        ctx.get().setPacketHandled(true);
    }

    private static final class ClientHandler {
        private static void handle(AdhesionStrokePacket p) {
            var level=net.minecraft.client.Minecraft.getInstance().level;
            if (level!=null) Adhesion.receive(level,p.base,p.states);
        }
    }
}

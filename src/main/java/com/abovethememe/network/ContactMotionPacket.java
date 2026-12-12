package com.abovethememe.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/** A single movement step for the affected player. No persistent client-side
 * flag, no state sent to spectators and no client-authoritative counterpart. */
public record ContactMotionPacket(int playerId, ResourceLocation dimension, BlockPos pos,
                                  int stateId, @Nullable Vec3 stuck) {
    public static void encode(ContactMotionPacket msg, FriendlyByteBuf out) {
        out.writeVarInt(msg.playerId);
        out.writeResourceLocation(msg.dimension);
        out.writeBlockPos(msg.pos);
        out.writeVarInt(msg.stateId);
        out.writeBoolean(msg.stuck != null);
        if (msg.stuck != null) {
            out.writeFloat((float)msg.stuck.x);
            out.writeFloat((float)msg.stuck.y);
            out.writeFloat((float)msg.stuck.z);
        }
    }

    public static ContactMotionPacket decode(FriendlyByteBuf in) {
        return new ContactMotionPacket(in.readVarInt(),in.readResourceLocation(),in.readBlockPos(),in.readVarInt(),
                in.readBoolean() ? new Vec3(in.readFloat(),in.readFloat(),in.readFloat()) : null);
    }

    public boolean matches(@Nullable Player player) {
        return player != null && player.getId()==playerId && player.isAlive() && !player.isSpectator()
                && player.level().dimension().location().equals(dimension)
                && player.distanceToSqr(Vec3.atCenterOf(pos))<=64 && player.level().isLoaded(pos);
    }

    public static void handle(ContactMotionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT)
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.abovethememe.client.ClientContactMotion.receive(msg)));
        context.setPacketHandled(true);
    }
}

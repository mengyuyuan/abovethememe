package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ConceptSlashPacket {
    private final double x, y, z;
    private final float dirX, dirY, dirZ;
    private final float nx, ny, nz;
    private final float radius;
    private final int colorArgb;

    public ConceptSlashPacket(double x, double y, double z,
                              float dirX, float dirY, float dirZ,
                              float nx, float ny, float nz,
                              float radius, int colorArgb) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dirX = dirX;
        this.dirY = dirY;
        this.dirZ = dirZ;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.radius = radius;
        this.colorArgb = colorArgb;
    }

    public static void encode(ConceptSlashPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.dirX);
        buf.writeFloat(msg.dirY);
        buf.writeFloat(msg.dirZ);
        buf.writeFloat(msg.nx);
        buf.writeFloat(msg.ny);
        buf.writeFloat(msg.nz);
        buf.writeFloat(msg.radius);
        buf.writeInt(msg.colorArgb);
    }

    public static ConceptSlashPacket decode(FriendlyByteBuf buf) {
        return new ConceptSlashPacket(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readInt()
        );
    }

    public static void handle(ConceptSlashPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.spawnConceptSlash(msg.x, msg.y, msg.z, msg.dirX, msg.dirY, msg.dirZ,
                        msg.nx, msg.ny, msg.nz, msg.radius, msg.colorArgb)
        ));
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.network;

import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.client.ClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncFlat2dPacket {
    // Only the moving player's unicast carries a contact position. Ordinary snapshots keep
    // their previous byte layout. Local coordinates retain precision near the world border.
    private static final int CONTACT = 0x40;
    private Vec3 feet;

    public static SyncFlat2dPacket motion(LivingEntity entity, IFlat2dCapability cap) {
        var snapshot = from(entity,cap);
        snapshot.feet = entity.position();
        return snapshot;
    }

    public Vec3 feet() { return feet; }

    private final int entityId;
    private final boolean is2d;
    private final int surfaceModeOrdinal;
    private final int attachedFace3d;
    private final BlockPos attachedBlockPos;
    private final int wetTicks;
    private final int splatTicks;
    private final int charTicks;
    private final float facingPlaneYaw;
    private final boolean flattenedByMech;

    public SyncFlat2dPacket(int entityId, boolean is2d, int surfaceModeOrdinal, int attachedFace3d,
                            BlockPos attachedBlockPos, int wetTicks, int splatTicks, int charTicks,
                            float facingPlaneYaw, boolean flattenedByMech) {
        this.entityId = entityId;
        this.is2d = is2d;
        // Preserve the old wire limits for invalid data. Only the exact new value can enter a book.
        this.surfaceModeOrdinal = surfaceModeOrdinal == IFlat2dCapability.SurfaceMode.BOUND_BOOK.ordinal()
                ? surfaceModeOrdinal : Math.max(0, Math.min(IFlat2dCapability.SurfaceMode.WALL_SPLAT.ordinal(), surfaceModeOrdinal));
        this.attachedFace3d = Math.max(0, Math.min(5, attachedFace3d));
        this.attachedBlockPos = attachedBlockPos != null ? attachedBlockPos.immutable() : BlockPos.ZERO;
        this.wetTicks = Math.max(0, Math.min(6000, wetTicks));
        this.splatTicks = Math.max(0, Math.min(200, splatTicks));
        this.charTicks = Math.max(0, Math.min(200, charTicks));
        this.facingPlaneYaw = Float.isFinite(facingPlaneYaw) ? facingPlaneYaw : 0.0f;
        this.flattenedByMech = flattenedByMech;
    }

    public static SyncFlat2dPacket from(LivingEntity entity, IFlat2dCapability cap) {
        return new SyncFlat2dPacket(
                entity.getId(),
                cap.is2d(),
                cap.getSurfaceMode().ordinal(),
                cap.getAttachedFace().get3DDataValue(),
                cap.getAttachedBlockPos(),
                cap.getWetTicks(),
                cap.getSplatTicks(),
                cap.getCharTicks(),
                cap.getFacingPlaneYaw(),
                cap.isFlattenedByMech()
        );
    }

    public int entityId() {
        return entityId;
    }

    public boolean is2d() {
        return is2d;
    }

    public int surfaceModeOrdinal() {
        return surfaceModeOrdinal;
    }

    public int attachedFace3d() {
        return attachedFace3d;
    }

    public BlockPos attachedBlockPos() {
        return attachedBlockPos;
    }

    public int wetTicks() {
        return wetTicks;
    }

    public int splatTicks() {
        return splatTicks;
    }

    public int charTicks() {
        return charTicks;
    }

    public float facingPlaneYaw() {
        return facingPlaneYaw;
    }

    public boolean flattenedByMech() {
        return flattenedByMech;
    }

    public Direction attachedFace() {
        return Direction.from3DDataValue(attachedFace3d);
    }

    public static void encode(SyncFlat2dPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeBoolean(msg.is2d);
        buf.writeByte(msg.surfaceModeOrdinal | (msg.feet == null ? 0 : CONTACT));
        buf.writeByte(msg.attachedFace3d);
        buf.writeBlockPos(msg.attachedBlockPos);
        buf.writeVarInt(msg.wetTicks);
        buf.writeVarInt(msg.splatTicks);
        buf.writeVarInt(msg.charTicks);
        buf.writeFloat(msg.facingPlaneYaw);
        buf.writeBoolean(msg.flattenedByMech);
        if (msg.feet != null) {
            Vec3 offset = msg.feet.subtract(Vec3.atCenterOf(msg.attachedBlockPos));
            buf.writeFloat((float)offset.x);
            buf.writeFloat((float)offset.y);
            buf.writeFloat((float)offset.z);
        }
    }

    public static SyncFlat2dPacket decode(FriendlyByteBuf buf) {
        int entity = buf.readVarInt();
        boolean flat = buf.readBoolean();
        int mode = buf.readUnsignedByte();
        var packet = new SyncFlat2dPacket(
                entity,
                flat,
                mode & ~CONTACT,
                buf.readByte(),
                buf.readBlockPos(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readFloat(),
                buf.readBoolean()
        );
        if ((mode & CONTACT) != 0) {
            packet.feet = Vec3.atCenterOf(packet.attachedBlockPos).add(buf.readFloat(),buf.readFloat(),buf.readFloat());
        }
        return packet;
    }

    public static void handle(SyncFlat2dPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.syncFlat2d(msg)
        ));
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.network;

import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class Flat2dInputPacket {

    public enum Action {
        TOGGLE_CLING,
        DETACH_JUMP,
        SURFACE_MOVE,
        RODEO_STEADY_PULSE,
        PAPER_GLIDE_TICK,
        SQUEEZE_GAP,
        PAPER_DIVE_TICK,
        WRAP_BLOCK,
        TOGGLE_SECTION,
        SECTION_MOVE,
        PLANE_MOVE,
        TOGGLE_FREE_ROAM,
        TOUCH;

        public static Action fromOrdinal(int ord) {
            Action[] vals = values();
            if (ord < 0 || ord >= vals.length) {
                return SURFACE_MOVE;
            }
            return vals[ord];
        }
    }

    // Existing action ordinals and payloads stay unchanged.
    private int targetId=-1;
    public static Flat2dInputPacket touch(int id) {
        var packet=new Flat2dInputPacket(Action.TOUCH,0,BlockPos.ZERO,0,0,0,0,0,0);
        packet.targetId=id;
        return packet;
    }
    public int targetId() { return targetId; }
    private final Action action;
    private final int face3d;
    private final BlockPos supportPos;
    private final float forwardX;
    private final float forwardY;
    private final float forwardZ;
    private final float strafe;
    private final float forward;
    private final float planeYaw;

    public Flat2dInputPacket(Action action, int face3d, BlockPos supportPos,
                             float forwardX, float forwardY, float forwardZ,
                             float strafe, float forward, float planeYaw) {
        this.action = action != null ? action : Action.SURFACE_MOVE;
        this.face3d = Math.max(0, Math.min(5, face3d));
        this.supportPos = supportPos != null ? supportPos.immutable() : BlockPos.ZERO;
        this.forwardX = finiteClamp(forwardX, 1.0f);
        this.forwardY = finiteClamp(forwardY, 1.0f);
        this.forwardZ = finiteClamp(forwardZ, 1.0f);
        this.strafe = finiteClamp(strafe, 1.0f);
        this.forward = finiteClamp(forward, 1.0f);
        this.planeYaw = Float.isFinite(planeYaw) ? planeYaw : 0.0f;
    }

    private static float finiteClamp(float v, float maxAbs) {
        if (!Float.isFinite(v)) {
            return 0.0f;
        }
        return Math.max(-maxAbs, Math.min(maxAbs, v));
    }

    public Action action() {
        return action;
    }

    public Direction face() {
        return Direction.from3DDataValue(face3d);
    }

    public BlockPos supportPos() {
        return supportPos;
    }

    public float forwardX() {
        return forwardX;
    }

    public float forwardY() {
        return forwardY;
    }

    public float forwardZ() {
        return forwardZ;
    }

    public float strafe() {
        return strafe;
    }

    public float forward() {
        return forward;
    }

    public float planeYaw() {
        return planeYaw;
    }

    public static void encode(Flat2dInputPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.action.ordinal());
        buf.writeByte(msg.face3d);
        buf.writeBlockPos(msg.supportPos);
        buf.writeFloat(msg.forwardX);
        buf.writeFloat(msg.forwardY);
        buf.writeFloat(msg.forwardZ);
        buf.writeFloat(msg.strafe);
        buf.writeFloat(msg.forward);
        buf.writeFloat(msg.planeYaw);
        if (msg.action==Action.TOUCH) buf.writeVarInt(msg.targetId);
    }

    public static Flat2dInputPacket decode(FriendlyByteBuf buf) {
        var result=new Flat2dInputPacket(
                Action.fromOrdinal(buf.readByte()),
                buf.readByte(),
                buf.readBlockPos(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat()
        );
        if (result.action==Action.TOUCH) result.targetId=buf.readVarInt();
        return result;
    }

    public static void handle(Flat2dInputPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer sp = context.getSender();
            if (sp != null) {
                Flat2dPhysicsHandler.handleClientInput(sp, msg);
            }
        });
        context.setPacketHandled(true);
    }
}

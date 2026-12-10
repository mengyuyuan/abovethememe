package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import com.abovethememe.core.conceptknife.SharedDesktopRoomManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class DesktopLayoutSyncPacket {
    public record WindowRect(float left, float right, float top, float bottom, String label) {
    }

    private final float taskbarRatio;
    private final boolean snapshotSharingEnabled;
    private final List<WindowRect> windows;

    public DesktopLayoutSyncPacket(float taskbarRatio, boolean snapshotSharingEnabled, List<WindowRect> windows) {
        this.taskbarRatio = taskbarRatio;
        this.snapshotSharingEnabled = snapshotSharingEnabled;
        this.windows = windows == null ? List.of() : List.copyOf(windows);
    }

    public float taskbarRatio() {
        return taskbarRatio;
    }

    public boolean snapshotSharingEnabled() {
        return snapshotSharingEnabled;
    }

    public List<WindowRect> windows() {
        return windows;
    }

    public static void encode(DesktopLayoutSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.taskbarRatio);
        buf.writeBoolean(msg.snapshotSharingEnabled);
        int count = Math.min(10, msg.windows.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            WindowRect w = msg.windows.get(i);
            buf.writeFloat(w.left());
            buf.writeFloat(w.right());
            buf.writeFloat(w.top());
            buf.writeFloat(w.bottom());
            buf.writeUtf(PacketWireUtil.clampUtf(w.label(), 32), 32);
        }
    }

    private static float sanitizeFloat(float raw, float min, float max, float fallback) {
        return Float.isFinite(raw) ? Mth.clamp(raw, min, max) : fallback;
    }

    public static DesktopLayoutSyncPacket decode(FriendlyByteBuf buf) {
        float taskbar = sanitizeFloat(buf.readFloat(), 0.02f, 0.16f, 0.052f);
        boolean snap = buf.readBoolean();
        int rawCount = Math.max(0, Math.min(10, buf.readVarInt()));
        List<WindowRect> list = new ArrayList<>(rawCount);
        for (int i = 0; i < rawCount; i++) {
            list.add(new WindowRect(
                    sanitizeFloat(buf.readFloat(), 0.0f, 1.0f, 0.0f),
                    sanitizeFloat(buf.readFloat(), 0.0f, 1.0f, 1.0f),
                    sanitizeFloat(buf.readFloat(), 0.0f, 1.0f, 0.0f),
                    sanitizeFloat(buf.readFloat(), 0.0f, 1.0f, 1.0f),
                    buf.readUtf(32)
            ));
        }
        return new DesktopLayoutSyncPacket(taskbar, snap, list);
    }

    public static void handle(DesktopLayoutSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                ServerPlayer sender = ctx.get().getSender();
                if (sender != null) {
                    SharedDesktopRoomManager.relayLayout(sender, msg);
                }
            } else {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientHooks.syncRemoteDesktopLayout(msg)
                );
            }
        });
        ctx.get().setPacketHandled(true);
    }
}

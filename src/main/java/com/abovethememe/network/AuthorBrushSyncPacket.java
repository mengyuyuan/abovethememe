package com.abovethememe.network;

import com.abovethememe.core.authorbrush.AuthorWorldLawManager;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public record AuthorBrushSyncPacket(
        String envLine,
        Map<String, String> worldLaws,
        List<AuthorWorldLawManager.GameRuleEntry> gameRules,
        List<RealityLogEntry.ClientView> logEntries,
        List<ZoneView> zones,
        int tension,
        int cooldownSeconds,
        int openMode,
        int focusEntryId,
        boolean canOpenLocalLog,
        String realityLogPath
) {
    public record ZoneView(String id, String ruleType, String label, int x, int y, int z) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(id, 48);
            buf.writeUtf(ruleType, 32);
            buf.writeUtf(label, 96);
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
        }

        public static ZoneView read(FriendlyByteBuf buf) {
            return new ZoneView(buf.readUtf(48), buf.readUtf(32), buf.readUtf(96), buf.readInt(), buf.readInt(), buf.readInt());
        }
    }

    public static void encode(AuthorBrushSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.envLine, 256);
        buf.writeVarInt(msg.worldLaws.size());
        for (var e : msg.worldLaws.entrySet()) {
            buf.writeUtf(e.getKey(), 96);
            buf.writeUtf(e.getValue(), 64);
        }
        buf.writeVarInt(msg.gameRules.size());
        for (var gr : msg.gameRules) {
            gr.write(buf);
        }
        buf.writeVarInt(msg.logEntries.size());
        for (var le : msg.logEntries) {
            le.write(buf);
        }
        buf.writeVarInt(msg.zones.size());
        for (var z : msg.zones) {
            z.write(buf);
        }
        buf.writeInt(msg.tension);
        buf.writeInt(msg.cooldownSeconds);
        buf.writeByte(msg.openMode);
        buf.writeInt(msg.focusEntryId);
        buf.writeBoolean(msg.canOpenLocalLog);
        buf.writeUtf(msg.realityLogPath, 512);
    }

    public static AuthorBrushSyncPacket decode(FriendlyByteBuf buf) {
        String env = buf.readUtf(256);
        int lawCnt = buf.readVarInt();
        Map<String, String> laws = new LinkedHashMap<>();
        for (int i = 0; i < lawCnt; i++) {
            laws.put(buf.readUtf(96), buf.readUtf(64));
        }
        int grCnt = buf.readVarInt();
        List<AuthorWorldLawManager.GameRuleEntry> rules = new ArrayList<>(grCnt);
        for (int i = 0; i < grCnt; i++) {
            rules.add(AuthorWorldLawManager.GameRuleEntry.read(buf));
        }
        int logCnt = buf.readVarInt();
        List<RealityLogEntry.ClientView> logs = new ArrayList<>(logCnt);
        for (int i = 0; i < logCnt; i++) {
            logs.add(RealityLogEntry.ClientView.read(buf));
        }
        int zoneCnt = buf.readVarInt();
        List<ZoneView> zones = new ArrayList<>(zoneCnt);
        for (int i = 0; i < zoneCnt; i++) {
            zones.add(ZoneView.read(buf));
        }
        int tension = buf.readInt();
        int cd = buf.readInt();
        int openMode = buf.readByte();
        int focusId = buf.readInt();
        boolean canOpen = buf.readBoolean();
        String path = buf.readUtf(512);
        return new AuthorBrushSyncPacket(env, laws, rules, logs, zones, tension, cd, openMode, focusId, canOpen, path);
    }

    public static void handle(AuthorBrushSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () ->
                () -> com.abovethememe.client.gui.AuthorBrushClientHooks.handleSync(msg)));
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.network;

import com.abovethememe.core.authorbrush.AuthorWorldLawManager;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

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
        String realityLogPath,
        boolean hasBrushForDeath
) {
    public static final int MAX_WIRE_BYTES = 950 * 1024;
    public static final int MAX_DECOMPRESS_BYTES = 2 * 1024 * 1024;

    public AuthorBrushSyncPacket(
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
            String realityLogPath) {
        this(envLine, worldLaws, gameRules, logEntries, zones, tension, cooldownSeconds,
                openMode, focusEntryId, canOpenLocalLog, realityLogPath, false);
    }

    public static AuthorBrushSyncPacket forDeathBrushState(boolean hasBrushForDeath) {
        return new AuthorBrushSyncPacket(
                "", Map.of(), List.of(), List.of(), List.of(),
                0, 0, -2, -1, false, "", hasBrushForDeath);
    }

    public record ZoneView(String id, String ruleType, String label, int x, int y, int z) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(PacketWireUtil.clampUtf(id, 48), 48);
            buf.writeUtf(PacketWireUtil.clampUtf(ruleType, 32), 32);
            buf.writeUtf(PacketWireUtil.clampUtf(label, 96), 96);
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
        }

        public static ZoneView read(FriendlyByteBuf buf) {
            return new ZoneView(buf.readUtf(48), buf.readUtf(32), buf.readUtf(96), buf.readInt(), buf.readInt(), buf.readInt());
        }
    }

    static byte[] gzipBuffer(FriendlyByteBuf inner) {
        byte[] raw = new byte[inner.readableBytes()];
        inner.readBytes(raw);
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(8192, raw.length / 2 + 32));
             GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
            gzos.write(raw);
            gzos.finish();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to GZIP network packet payload", e);
        }
    }

    static byte[] gunzipBuffer(byte[] compressed) {
        if (compressed == null || compressed.length == 0) {
            return new byte[0];
        }
        try (GZIPInputStream gzis = new GZIPInputStream(new ByteArrayInputStream(compressed));
             ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(65536, compressed.length * 4))) {
            byte[] chunk = new byte[8192];
            int total = 0;
            int n;
            while ((n = gzis.read(chunk)) >= 0) {
                total += n;
                if (total > MAX_DECOMPRESS_BYTES) {
                    throw new IllegalArgumentException("Compressed packet exceeded 2 MiB decompression cap");
                }
                baos.write(chunk, 0, n);
            }
            return baos.toByteArray();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to gunzip network packet payload", e);
        }
    }

    public static void encode(AuthorBrushSyncPacket msg, FriendlyByteBuf buf) {
        int cap = 512;
        for (int attempt = 0; attempt < 6; attempt++) {
            FriendlyByteBuf inner = new FriendlyByteBuf(Unpooled.buffer());
            try {
                writeRaw(msg, inner, cap);
                byte[] gz = gzipBuffer(inner);
                if (gz.length <= MAX_WIRE_BYTES || attempt == 5) {
                    if (gz.length > MAX_WIRE_BYTES) {
                        FriendlyByteBuf minBuf = new FriendlyByteBuf(Unpooled.buffer());
                        try {
                            writeRaw(msg, minBuf, 0);
                            gz = gzipBuffer(minBuf);
                        } finally {
                            minBuf.release();
                        }
                    }
                    buf.writeByteArray(gz);
                    return;
                }
            } finally {
                inner.release();
            }
            cap = cap / 2;
        }
    }

    private static void writeRaw(AuthorBrushSyncPacket msg, FriendlyByteBuf buf, int listCap) {
        buf.writeUtf(PacketWireUtil.clampUtf(msg.envLine, 256), 256);
        int lawLimit = PacketWireUtil.clampCount(msg.worldLaws.size(), listCap);
        buf.writeVarInt(lawLimit);
        int writtenLaws = 0;
        for (var e : msg.worldLaws.entrySet()) {
            if (writtenLaws++ >= lawLimit) break;
            buf.writeUtf(PacketWireUtil.clampUtf(e.getKey(), 96), 96);
            buf.writeUtf(PacketWireUtil.clampUtf(e.getValue(), 64), 64);
        }
        int grLimit = PacketWireUtil.clampCount(msg.gameRules.size(), listCap);
        buf.writeVarInt(grLimit);
        for (int i = 0; i < grLimit; i++) {
            msg.gameRules.get(i).write(buf);
        }
        int logLimit = PacketWireUtil.clampCount(msg.logEntries.size(), listCap);
        buf.writeVarInt(logLimit);
        for (int i = 0; i < logLimit; i++) {
            msg.logEntries.get(i).write(buf);
        }
        int zoneLimit = PacketWireUtil.clampCount(msg.zones.size(), listCap);
        buf.writeVarInt(zoneLimit);
        for (int i = 0; i < zoneLimit; i++) {
            msg.zones.get(i).write(buf);
        }
        buf.writeInt(msg.tension);
        buf.writeInt(msg.cooldownSeconds);
        buf.writeByte(msg.openMode);
        buf.writeInt(msg.focusEntryId);
        buf.writeBoolean(msg.canOpenLocalLog);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.realityLogPath, 512), 512);
        buf.writeBoolean(msg.hasBrushForDeath);
    }

    public static AuthorBrushSyncPacket decode(FriendlyByteBuf buf) {
        byte[] gz = buf.readByteArray(MAX_WIRE_BYTES);
        byte[] raw = gunzipBuffer(gz);
        FriendlyByteBuf inner = new FriendlyByteBuf(Unpooled.wrappedBuffer(raw));
        try {
            return readRaw(inner);
        } finally {
            inner.release();
        }
    }

    private static AuthorBrushSyncPacket readRaw(FriendlyByteBuf buf) {
        String env = buf.readUtf(256);
        int lawCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        Map<String, String> laws = new LinkedHashMap<>();
        for (int i = 0; i < lawCnt; i++) {
            laws.put(buf.readUtf(96), buf.readUtf(64));
        }
        int grCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<AuthorWorldLawManager.GameRuleEntry> rules = new ArrayList<>(Math.min(grCnt, 64));
        for (int i = 0; i < grCnt; i++) {
            rules.add(AuthorWorldLawManager.GameRuleEntry.read(buf));
        }
        int logCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<RealityLogEntry.ClientView> logs = new ArrayList<>(Math.min(logCnt, 64));
        for (int i = 0; i < logCnt; i++) {
            logs.add(RealityLogEntry.ClientView.read(buf));
        }
        int zoneCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<ZoneView> zones = new ArrayList<>(Math.min(zoneCnt, 64));
        for (int i = 0; i < zoneCnt; i++) {
            zones.add(ZoneView.read(buf));
        }
        int tension = buf.readInt();
        int cd = buf.readInt();
        int openMode = buf.readByte();
        int focusId = buf.readInt();
        boolean canOpen = buf.readBoolean();
        String path = buf.readUtf(512);
        boolean hasBrushForDeath = buf.isReadable() && buf.readBoolean();
        return new AuthorBrushSyncPacket(env, laws, rules, logs, zones, tension, cd, openMode, focusId, canOpen, path, hasBrushForDeath);
    }

    public static void handle(AuthorBrushSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () ->
                () -> com.abovethememe.client.gui.AuthorBrushClientHooks.handleSync(msg)));
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.network;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Pure Java / Netty-safe wire helpers with zero Forge FML static initialization,
 * safe to invoke in headless unit tests, client, and dedicated server.
 */
public final class PacketWireUtil {
    public static final int MAX_C2S_COMPRESSED_BYTES = 28_000;
    public static final int MAX_UNCOMPRESSED_BYTES = 256 * 1024;

    private PacketWireUtil() {
    }

    public static String clampUtf(@Nullable String s, int max) {
        if (s == null || max <= 0) {
            return "";
        }
        if (s.length() <= max) {
            return s;
        }
        int end = max;
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(0, end);
    }

    public static int clampCount(int raw, int max) {
        return Math.max(0, Math.min(max, raw));
    }

    public static byte[] encodeCompressedPair(@Nullable String rawA, @Nullable String rawB) {
        String a = rawA == null ? "" : rawA;
        String b = rawB == null ? "" : rawB;
        int cap = 128_000;
        for (int attempt = 0; attempt < 8; attempt++) {
            String sa = clampUtf(a, cap);
            String sb = clampUtf(b, cap);
            byte[] gz = gzipPair(sa, sb);
            if (gz.length <= MAX_C2S_COMPRESSED_BYTES) {
                return gz;
            }
            cap = Math.max(256, cap / 2);
        }
        return gzipPair("", "");
    }

    private static byte[] gzipPair(String a, String b) {
        try {
            byte[] ba = a.getBytes(StandardCharsets.UTF_8);
            byte[] bb = b.getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(4096, ba.length + bb.length + 16));
            try (GZIPOutputStream gzos = new GZIPOutputStream(baos);
                 DataOutputStream dos = new DataOutputStream(gzos)) {
                dos.writeInt(ba.length);
                dos.write(ba);
                dos.writeInt(bb.length);
                dos.write(bb);
            }
            return baos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        }
    }

    public static String[] decodeCompressedPair(@Nullable byte[] compressed) {
        if (compressed == null || compressed.length == 0) {
            return new String[]{"", ""};
        }
        try (GZIPInputStream gzis = new GZIPInputStream(new ByteArrayInputStream(compressed));
             DataInputStream dis = new DataInputStream(gzis)) {
            int lenA = dis.readInt();
            if (lenA < 0 || lenA > MAX_UNCOMPRESSED_BYTES) {
                return new String[]{"", ""};
            }
            byte[] ba = dis.readNBytes(lenA);
            int lenB = dis.readInt();
            if (lenB < 0 || lenA + lenB > MAX_UNCOMPRESSED_BYTES) {
                return new String[]{new String(ba, StandardCharsets.UTF_8), ""};
            }
            byte[] bb = dis.readNBytes(lenB);
            return new String[]{new String(ba, StandardCharsets.UTF_8), new String(bb, StandardCharsets.UTF_8)};
        } catch (Throwable ignored) {
            return new String[]{"", ""};
        }
    }
}

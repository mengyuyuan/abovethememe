package com.abovethememe.core.egg;

import net.minecraft.network.FriendlyByteBuf;

/** Bounded, independent frames. Baseline JPEG or lossless zlib BGR. The upload is split to fit the Forge serverbound limit. */
public record EggPhoto(int session, boolean menu, byte[] bytes) {
    public static final int WIDTH = 1280, HEIGHT = 720, CHUNK = 30000, MAX_BYTES = 8 * CHUNK;
    public static final int MAX_WIDTH = 1920, MAX_HEIGHT = 1080;
    public static final int RGB = 0x45474731; // EGG1, two big-endian dimensions, zlib data

    public static final int DELTA = 0x45474732; // EGG2 adds the checksum of an exact reference

    public boolean differential() {
        return bytes.length > 12 && word(0) == (DELTA >>> 16) && word(2) == (DELTA & 65535);
    }

    public boolean reference() {
        return bytes.length > 8 && word(0) == (RGB >>> 16) && word(2) == (RGB & 65535);
    }

    public static boolean dimensions(int width, int height) {
        return width >= 4 && width <= MAX_WIDTH && width % 4 == 0 && height >= 2 && height <= MAX_HEIGHT;
    }

    public boolean lossless() { return reference() || differential(); }

    /** One in-order upload at a time per seat. Never allocate from an unchecked length. */
    public static final class Assembly {
        private byte[] data;
        private int next;
        private boolean menu;
        private long expires;

        public void clear() { data = null; next = 0; }

        public EggPhoto accept(int session, boolean inventory, int length, int offset, byte[] chunk, long now) {
            if (length < 16 || length > MAX_BYTES || offset < 0 || offset >= length ||
                    chunk.length != Math.min(CHUNK,length-offset)) {
                clear();
                return null;
            }
            if (offset == 0) {
                data = new byte[length];
                menu = inventory;
                next = 0;
                expires = now + 20;
            }
            if (data == null || data.length != length || menu != inventory || next != offset || now > expires) {
                clear();
                return null;
            }
            System.arraycopy(chunk,0,data,offset,chunk.length);
            next += chunk.length;
            if (next < length) return null;
            var frame = new EggPhoto(session,menu,data);
            clear();
            return frame.valid() ? frame : null;
        }
    }

    public void write(FriendlyByteBuf buf) {
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Oversized egg frame");
        buf.writeInt(session).writeBoolean(menu);
        buf.writeByteArray(bytes);
    }

    public static EggPhoto read(FriendlyByteBuf buf) {
        return new EggPhoto(buf.readInt(),buf.readBoolean(),buf.readByteArray(MAX_BYTES));
    }

    private int word(int i) { return (bytes[i] & 255) << 8 | (bytes[i+1] & 255); }

    // Validate the format and dimensions without decompressing any pixels on the server.
    public boolean valid() {
        int n = bytes.length;
        if (n < 16 || n > MAX_BYTES) return false;
        if (lossless()) return dimensions(word(4),word(6)) && (bytes[differential() ? 12 : 8] & 255) == 0x78;
        if (n < 64 || word(0) != 0xffd8 || word(n-2) != 0xffd9) return false;
        boolean size = false;
        int pos = 2;
        for (int segment = 0; segment < 20 && pos+4 < n; segment++) {
            int marker = word(pos), len = word(pos+2);
            if (len < 2 || pos+2+len > n-2) return false;
            switch (marker) {
                case 0xffe0 -> {
                    if (pos != 2 || len != 16 || word(pos+16) != 0) return false;
                }
                case 0xffdb, 0xffc4 -> { if (len > 512) return false; }
                case 0xffc0 -> {
                    if (size || len != 17 || bytes[pos+4] != 8 || !dimensions(word(pos+7),word(pos+5)) || bytes[pos+9] != 3) return false;
                    size = true;
                }
                case 0xffda -> {
                    if (!size || len != 12 || bytes[pos+4] != 3) return false;
                    for (int k=pos+2+len; k<n-2; k++)
                        if ((bytes[k]&255)==255 && bytes[k+1]!=0) return false;
                    return true;
                }
                default -> { return false; }
            }
            pos += 2 + len;
        }
        return false;
    }
}

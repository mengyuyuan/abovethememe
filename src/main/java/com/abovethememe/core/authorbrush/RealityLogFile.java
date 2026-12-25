package com.abovethememe.core.authorbrush;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.List;

/** Bounded input for the optional editor mirror. The ledger normally holds 120 entries. */
final class RealityLogFile {
    static final int MAX_BYTES = 4 << 20;
    private static final int MAX_LINES = 16_384;
    private static final long RECHECK_NANOS = 5_000_000_000L;

    private FileTime modified;
    private long size, checked;

    void reset() {
        modified = null;
    }

    void remember(Path path, int length) throws IOException {
        modified = Files.getLastModifiedTime(path);
        size = length;
        checked = System.nanoTime();
    }

    static boolean writable(Path path) throws IOException {
        return !Files.exists(path) || Files.isRegularFile(path) && Files.size(path) <= MAX_BYTES;
    }

    byte[] read(Path path, boolean force) throws IOException {
        var attrs = Files.readAttributes(path, BasicFileAttributes.class);
        if (!attrs.isRegularFile() || attrs.size() > MAX_BYTES) return null;
        // Editors on coarse-grained filesystems can preserve both size and timestamp.
        if (!force && attrs.lastModifiedTime().equals(modified) && attrs.size() == size
                && System.nanoTime() - checked < RECHECK_NANOS) return null;
        try (var in = Files.newInputStream(path)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length != attrs.size() || !attrs.lastModifiedTime().equals(Files.getLastModifiedTime(path))) return null;
            return bytes;
        }
    }

    static List<String> lines(byte[] bytes) throws IOException {
        // Reject incomplete UTF-8 and excessive line counts before applying edits or deletions.
        var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        var lines = text.lines().limit(MAX_LINES + 1L).toList();
        if (lines.size() > MAX_LINES) throw new IOException("Reality log line budget exceeded");
        return lines;
    }
}

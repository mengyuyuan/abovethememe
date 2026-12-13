package com.abovethememe.core.authorbrush;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** A live codex is a destructive diff. Never diff against a different export. */
record CodexSnapshot(String body, String header, String footer) {
    private static final String START = "# 请保留首尾两行 · OOB BEGIN ";
    private static final String END = "# OOB END ";

    static CodexSnapshot create(String body) {
        UUID id = UUID.randomUUID();
        return new CodexSnapshot(body, START + id, END + id);
    }

    String text() {
        return header + "\n" + body + "\n" + footer + "\n";
    }

    /** Accept editor line endings and a BOM, but not a partial save or stale buffer. */
    String editedBody(String file) {
        String text = file.replace("\r\n", "\n");
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        text = text.stripTrailing();
        if (!text.startsWith(header + "\n") || !text.endsWith("\n" + footer)) return null;
        if (text.length() < header.length() + footer.length() + 2) return null;
        String edit = text.substring(header.length() + 1, text.length() - footer.length() - 1);
        if (!edit.contains("OOB-宇宙法典") || edit.contains(START) || edit.contains(END) || edit.equals(body)) return null;
        return edit;
    }

    // Hold a separate OS lease, never the editor's file. Other integrated
    // servers fall back to their own game directory. The OS also releases
    // the lease on a crash. Deleting the lock file would race new owners.
    static FileChannel claimDesktop(Path desktopFile) {
        FileChannel channel = null;
        try {
            var key = UUID.nameUUIDFromBytes(desktopFile.toAbsolutePath().normalize().toString().getBytes(StandardCharsets.UTF_8));
            Path lock = Path.of(System.getProperty("java.io.tmpdir"), "abovethememe-codex-" + key + ".lock");
            channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (channel.tryLock() != null) return channel;
        } catch (IOException | OverlappingFileLockException | SecurityException ignored) {
            // The per-instance file remains available.
        }
        release(channel);
        return null;
    }

    static void release(FileChannel channel) {
        if (channel != null) {
            try { channel.close(); } catch (IOException ignored) {}
        }
    }
}

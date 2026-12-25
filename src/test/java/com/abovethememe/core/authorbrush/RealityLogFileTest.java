package com.abovethememe.core.authorbrush;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RealityLogFileTest {
    @TempDir Path dir;

    @Test void unchangedFileIsSkippedButManualReadSeesSameSizeEdit() throws IOException {
        var file = new RealityLogFile();
        var path = Files.writeString(dir.resolve("world.log"), "下雨\r\n晴天");
        var time = Files.getLastModifiedTime(path);
        var bytes = file.read(path, false);
        assertEquals(List.of("下雨", "晴天"), RealityLogFile.lines(bytes));
        file.remember(path, bytes.length);
        assertNull(file.read(path, false));
        Files.writeString(path, "下雪\r\n晴天");
        Files.setLastModifiedTime(path, time);
        assertEquals("下雪", RealityLogFile.lines(file.read(path, true)).get(0));
        file.reset();
        assertNotNull(file.read(path, false));
    }

    @Test void oversizedMirrorIsNeitherImportedNorTruncated() throws IOException {
        var file = new RealityLogFile();
        var path = Files.write(dir.resolve("world.log"), new byte[RealityLogFile.MAX_BYTES]);
        assertEquals(RealityLogFile.MAX_BYTES, file.read(path, false).length);
        Files.write(path, new byte[]{42}, java.nio.file.StandardOpenOption.APPEND);
        assertNull(file.read(path, true));
        assertFalse(RealityLogFile.writable(path));
        assertEquals(RealityLogFile.MAX_BYTES + 1, Files.size(path));
    }

    @Test void neverApplyHalfDecodedText() {
        assertThrows(CharacterCodingException.class, () -> RealityLogFile.lines(new byte[]{65, (byte) 0xe4}));
        assertThrows(IOException.class, () -> RealityLogFile.lines("\n".repeat(16_385).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test void oldClipboardReadsWithinBudgetAndRejectsOversizedDecodedData() throws IOException {
        var path = dir.resolve("manuscript.nbt");
        var root = new CompoundTag();
        root.putString("kind", "ITEM");
        root.putString("display", "原稿");
        NbtIo.writeCompressed(root, path.toFile());
        assertEquals(root, AuthorFourthWallManager.readClipboard(path));
        root.putByteArray("large", new byte[33 << 20]);
        NbtIo.writeCompressed(root, path.toFile());
        var bytes = Files.readAllBytes(path);
        assertTrue(bytes.length < 1 << 20);
        assertThrows(RuntimeException.class, () -> AuthorFourthWallManager.readClipboard(path));
        assertArrayEquals(bytes, Files.readAllBytes(path));
    }
}

package com.abovethememe.core.authorbrush;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class CodexSnapshotTest {
    private static final String BODY = "# OOB-宇宙法典\n=== 记录 ===\n[#1] 村民\n\n";

    @Test void importsOnlyDeliberateEditsToTheCurrentExport() {
        var current = CodexSnapshot.create(BODY);
        var deletion = current.text().replace("[#1] 村民\n", "");
        assertEquals(BODY.replace("[#1] 村民\n", ""), current.editedBody("\uFEFF" + deletion.replace("\n", "\r\n")));
        assertNull(current.editedBody(current.text().replace("\n", "\r\n")));
        assertNull(CodexSnapshot.create(BODY).editedBody(deletion));
        assertNull(current.editedBody(BODY));
    }

    @Test void noPrefixOrSplicedExportCanRedactEvents() {
        var current = CodexSnapshot.create(BODY);
        String text = current.text().stripTrailing();
        for (int end=0;end<text.length();end++) assertNull(current.editedBody(text.substring(0,end)));
        assertNull(current.editedBody(current.header()+"\n"+current.footer()));
        assertNull(current.editedBody(text + "\n" + CodexSnapshot.create(BODY).text() + "\n" + current.footer()));
    }

    @Test void oneDesktopOwnerUntilExit(@TempDir Path home) {
        Path desktop = home.resolve("OOB_宇宙法典.txt");
        var first = CodexSnapshot.claimDesktop(desktop);
        try {
            assertNotNull(first);
            assertNull(CodexSnapshot.claimDesktop(desktop));
        } finally {
            CodexSnapshot.release(first);
        }
        var next = CodexSnapshot.claimDesktop(desktop);
        try { assertNotNull(next); } finally { CodexSnapshot.release(next); }
    }
}

package com.abovethememe.desktop;

import com.abovethememe.client.desktop.Win32DesktopCapture;
import com.abovethememe.client.desktop.WindowTransparencyHelper;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class Win32DesktopCaptureTest {

    @Test
    void testDownsampleArgbToRgbDimensionsAndValues() {
        int[] src = new int[]{
                0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF,
                0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF,
                0xFF102030, 0xFF405060, 0xFF708090, 0xFFA0B0C0,
                0xFF102030, 0xFF405060, 0xFF708090, 0xFFA0B0C0
        };
        int[] out = Win32DesktopCapture.downsampleArgbToRgb(src, 4, 4, 2, 2);
        assertEquals(4, out.length);
        // Top-left quadrant blends red and green -> bright yellow-olive with zero blue
        int tl = out[0];
        assertTrue(((tl >>> 16) & 0xFF) > 100);
        assertTrue(((tl >>> 8) & 0xFF) > 100);
        assertEquals(0, tl & 0xFF);
        // Identity copy masks alpha byte cleanly
        int[] id = Win32DesktopCapture.downsampleArgbToRgb(src, 4, 4, 4, 4);
        assertEquals(0x00FF0000, id[0]);
        assertEquals(0x00FFFFFF, id[3]);
    }

    @Test
    void testComputeFrameSignatureDetectsPixelChange() {
        BufferedImage img = new BufferedImage(160, 90, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 90; y++) {
            for (int x = 0; x < 160; x++) {
                img.setRGB(x, y, ((x * 3) << 16) | ((y * 2) << 8) | 0x44);
            }
        }
        long sig1 = Win32DesktopCapture.computeFrameSignature(img);
        long sig2 = Win32DesktopCapture.computeFrameSignature(img);
        assertNotEquals(0L, sig1);
        assertEquals(sig1, sig2);

        // Mutate a sampled grid pixel at (85, 45)
        img.setRGB(85, 45, 0x00FF11CC);
        long sig3 = Win32DesktopCapture.computeFrameSignature(img);
        assertNotEquals(sig1, sig3);
    }

    @Test
    void testWin32GdiCaptureWorksUnderHeadlessJvm() {
        if (!Win32DesktopCapture.isWindows()) {
            return;
        }
        String prevHeadless = System.getProperty("java.awt.headless");
        System.setProperty("java.awt.headless", "true");
        try {
            assertEquals("Win32 GDI", Win32DesktopCapture.getBackendName());
            int[] rect = Win32DesktopCapture.resolveActiveMonitorGdiRect(0L);
            assertEquals(4, rect.length);
            assertTrue(rect[2] >= 64, "Monitor width must be positive");
            assertTrue(rect[3] >= 64, "Monitor height must be positive");

            BufferedImage shot = Win32DesktopCapture.captureScaledRgb(rect[0], rect[1], rect[2], rect[3], 320, 180);
            assertNotNull(shot, "Win32 GDI capture must succeed even when java.awt.headless=true");
            assertTrue(shot.getWidth() >= 64 && shot.getWidth() <= 320);
            assertTrue(shot.getHeight() >= 64 && shot.getHeight() <= 180);
        } finally {
            if (prevHeadless != null) {
                System.setProperty("java.awt.headless", prevHeadless);
            } else {
                System.clearProperty("java.awt.headless");
            }
        }
    }

    @Test
    void testWin32DwmStructLayoutOnWindows() {
        if (!Win32DesktopCapture.isWindows()) {
            return;
        }
        int sz = WindowTransparencyHelper.dwmBlurBehindStructSizeForTest();
        // On 64-bit Windows: DWORD(4) + BOOL(4) + HRGN(8) + BOOL(4) + 4-byte struct padding = 24 bytes
        assertTrue(sz == 16 || sz == 24, "Unexpected DWM_BLURBEHIND JNA struct size: " + sz);
    }
}

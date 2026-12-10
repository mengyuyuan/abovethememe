package com.abovethememe.client.desktop;

import com.mojang.blaze3d.platform.NativeImage;
import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.GDI32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinGDI;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.platform.win32.WinUser;
import org.lwjgl.glfw.GLFWNativeWin32;

import javax.annotation.Nullable;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Locale;

/**
 * Headless-safe native desktop screen capturer for Windows (Win32 GDI32 + User32 via JNA),
 * with AWT Robot fallback on non-Windows graphical sessions.
 */
public final class Win32DesktopCapture {

    private static final Object SCRATCH_LOCK = new Object();
    @Nullable
    private static Memory scratchMemory = null;
    private static long scratchBytes = 0L;

    private Win32DesktopCapture() {
    }

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public static String getBackendName() {
        if (isWindows()) {
            return "Win32 GDI";
        }
        return !GraphicsEnvironment.isHeadless() ? "AWT Robot" : "Unavailable";
    }

    public static int[] resolveActiveMonitorGdiRect(long glfwHandle) {
        if (isWindows()) {
            try {
                if (glfwHandle != 0L) {
                    long hwndPtr = GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
                    if (hwndPtr != 0L) {
                        WinDef.HWND hwnd = new WinDef.HWND(Pointer.createConstant(hwndPtr));
                        WinUser.HMONITOR hMon = User32.INSTANCE.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST);
                        if (hMon != null) {
                            WinUser.MONITORINFO info = new WinUser.MONITORINFO();
                            info.cbSize = info.size();
                            if (User32.INSTANCE.GetMonitorInfo(hMon, info).booleanValue()) {
                                int w = info.rcMonitor.right - info.rcMonitor.left;
                                int h = info.rcMonitor.bottom - info.rcMonitor.top;
                                if (w > 0 && h > 0) {
                                    return new int[]{info.rcMonitor.left, info.rcMonitor.top, w, h};
                                }
                            }
                        }
                    }
                }
                int sw = User32.INSTANCE.GetSystemMetrics(WinUser.SM_CXSCREEN);
                int sh = User32.INSTANCE.GetSystemMetrics(WinUser.SM_CYSCREEN);
                if (sw > 0 && sh > 0) {
                    return new int[]{0, 0, sw, sh};
                }
            } catch (Throwable ignored) {
            }
        }
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                Dimension d = Toolkit.getDefaultToolkit().getScreenSize();
                if (d != null && d.width > 0 && d.height > 0) {
                    return new int[]{0, 0, d.width, d.height};
                }
            } catch (Throwable ignored) {
            }
        }
        return new int[]{0, 0, 1920, 1080};
    }

    public static int[] downsampleArgbToRgb(int[] srcPixels, int srcW, int srcH, int dstW, int dstH) {
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0 || srcPixels == null || srcPixels.length < srcW * srcH) {
            return new int[Math.max(0, dstW * dstH)];
        }
        int[] out = new int[dstW * dstH];
        if (srcW == dstW && srcH == dstH) {
            for (int i = 0; i < out.length; i++) {
                out[i] = srcPixels[i] & 0x00FFFFFF;
            }
            return out;
        }
        float scaleX = srcW / (float) dstW;
        float scaleY = srcH / (float) dstH;
        for (int dy = 0; dy < dstH; dy++) {
            float fy = (dy + 0.5f) * scaleY - 0.5f;
            int y0 = Math.max(0, Math.min(srcH - 1, (int) Math.floor(fy)));
            int y1 = Math.min(srcH - 1, y0 + 1);
            float wy = Math.max(0.0f, Math.min(1.0f, fy - y0));
            float iwy = 1.0f - wy;
            int row0 = y0 * srcW;
            int row1 = y1 * srcW;
            int outRow = dy * dstW;

            for (int dx = 0; dx < dstW; dx++) {
                float fx = (dx + 0.5f) * scaleX - 0.5f;
                int x0 = Math.max(0, Math.min(srcW - 1, (int) Math.floor(fx)));
                int x1 = Math.min(srcW - 1, x0 + 1);
                float wx = Math.max(0.0f, Math.min(1.0f, fx - x0));
                float iwx = 1.0f - wx;

                int c00 = srcPixels[row0 + x0];
                int c10 = srcPixels[row0 + x1];
                int c01 = srcPixels[row1 + x0];
                int c11 = srcPixels[row1 + x1];

                float w00 = iwx * iwy;
                float w10 = wx * iwy;
                float w01 = iwx * wy;
                float w11 = wx * wy;

                int r = Math.round(((c00 >>> 16) & 0xFF) * w00
                        + ((c10 >>> 16) & 0xFF) * w10
                        + ((c01 >>> 16) & 0xFF) * w01
                        + ((c11 >>> 16) & 0xFF) * w11);
                int g = Math.round(((c00 >>> 8) & 0xFF) * w00
                        + ((c10 >>> 8) & 0xFF) * w10
                        + ((c01 >>> 8) & 0xFF) * w01
                        + ((c11 >>> 8) & 0xFF) * w11);
                int b = Math.round((c00 & 0xFF) * w00
                        + (c10 & 0xFF) * w10
                        + (c01 & 0xFF) * w01
                        + (c11 & 0xFF) * w11);

                r = Math.max(0, Math.min(255, r));
                g = Math.max(0, Math.min(255, g));
                b = Math.max(0, Math.min(255, b));
                out[outRow + dx] = (r << 16) | (g << 8) | b;
            }
        }
        return out;
    }

    public static long computeFrameSignature(@Nullable BufferedImage img) {
        if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
            return 0L;
        }
        int w = img.getWidth();
        int h = img.getHeight();
        long hash = 0xcbf29ce484222325L;
        hash ^= w;
        hash *= 0x100000001b3L;
        hash ^= h;
        hash *= 0x100000001b3L;

        int cols = 16;
        int rows = 9;
        for (int ry = 0; ry < rows; ry++) {
            int y = Math.min(h - 1, (int) (((ry + 0.5) / rows) * h));
            for (int cx = 0; cx < cols; cx++) {
                int x = Math.min(w - 1, (int) (((cx + 0.5) / cols) * w));
                int rgb = img.getRGB(x, y) & 0x00FFFFFF;
                hash ^= rgb;
                hash *= 0x100000001b3L;
            }
        }
        return hash == 0L ? 1L : hash;
    }

    @Nullable
    public static BufferedImage captureScaledRgb(int monX, int monY, int srcW, int srcH, int maxDstW, int maxDstH) {
        if (srcW <= 0 || srcH <= 0 || maxDstW <= 0 || maxDstH <= 0) {
            return null;
        }
        float scale = Math.min(1.0f, Math.min(maxDstW / (float) srcW, maxDstH / (float) srcH));
        int dstW = Math.max(64, Math.round(srcW * scale));
        int dstH = Math.max(64, Math.round(srcH * scale));

        if (isWindows()) {
            BufferedImage winImg = captureWindowsGdiScaled(monX, monY, srcW, srcH, dstW, dstH);
            if (winImg != null) {
                return winImg;
            }
        }
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                Robot robot = new Robot();
                BufferedImage raw = robot.createScreenCapture(new Rectangle(monX, monY, srcW, srcH));
                BufferedImage scaled = new BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_RGB);
                Graphics2D g2 = scaled.createGraphics();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(raw, 0, 0, dstW, dstH, null);
                g2.dispose();
                return scaled;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Nullable
    private static BufferedImage captureWindowsGdiScaled(int monX, int monY, int srcW, int srcH, int dstW, int dstH) {
        WinDef.HDC screenDC = null;
        WinDef.HDC memDC = null;
        WinDef.HBITMAP hBitmap = null;
        WinNT.HANDLE oldObj = null;
        try {
            screenDC = User32.INSTANCE.GetDC(null);
            if (screenDC == null) {
                return null;
            }
            memDC = GDI32.INSTANCE.CreateCompatibleDC(screenDC);
            if (memDC == null) {
                return null;
            }
            hBitmap = GDI32.INSTANCE.CreateCompatibleBitmap(screenDC, srcW, srcH);
            if (hBitmap == null) {
                return null;
            }
            oldObj = GDI32.INSTANCE.SelectObject(memDC, hBitmap);
            if (!GDI32.INSTANCE.BitBlt(memDC, 0, 0, srcW, srcH, screenDC, monX, monY, GDI32.SRCCOPY)) {
                return null;
            }

            WinGDI.BITMAPINFO bmi = new WinGDI.BITMAPINFO();
            bmi.bmiHeader.biSize = bmi.bmiHeader.size();
            bmi.bmiHeader.biWidth = srcW;
            bmi.bmiHeader.biHeight = -srcH;
            bmi.bmiHeader.biPlanes = 1;
            bmi.bmiHeader.biBitCount = 32;
            bmi.bmiHeader.biCompression = WinGDI.BI_RGB;
            bmi.bmiHeader.biSizeImage = srcW * srcH * 4;

            int[] srcPixels;
            synchronized (SCRATCH_LOCK) {
                long needed = (long) srcW * srcH * 4L;
                if (scratchMemory == null || scratchBytes < needed) {
                    scratchMemory = new Memory(needed);
                    scratchBytes = needed;
                }
                int scanLines = GDI32.INSTANCE.GetDIBits(
                        memDC, hBitmap, 0, srcH, scratchMemory, bmi, WinGDI.DIB_RGB_COLORS);
                if (scanLines <= 0) {
                    return null;
                }
                srcPixels = scratchMemory.getIntArray(0, srcW * srcH);
            }

            int[] rgbOut = downsampleArgbToRgb(srcPixels, srcW, srcH, dstW, dstH);
            BufferedImage out = new BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_RGB);
            int[] dstData = ((DataBufferInt) out.getRaster().getDataBuffer()).getData();
            System.arraycopy(rgbOut, 0, dstData, 0, Math.min(rgbOut.length, dstData.length));
            return out;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (memDC != null && oldObj != null) {
                try {
                    GDI32.INSTANCE.SelectObject(memDC, oldObj);
                } catch (Throwable ignored) {
                }
            }
            if (hBitmap != null) {
                try {
                    GDI32.INSTANCE.DeleteObject(hBitmap);
                } catch (Throwable ignored) {
                }
            }
            if (memDC != null) {
                try {
                    GDI32.INSTANCE.DeleteDC(memDC);
                } catch (Throwable ignored) {
                }
            }
            if (screenDC != null) {
                try {
                    User32.INSTANCE.ReleaseDC(null, screenDC);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @Nullable
    public static NativeImage captureFullNativeImage(long glfwHandle) {
        int[] mon = resolveActiveMonitorGdiRect(glfwHandle);
        BufferedImage img = captureScaledRgb(mon[0], mon[1], mon[2], mon[3], 1920, 1080);
        if (img == null) {
            return null;
        }
        int w = img.getWidth();
        int h = img.getHeight();
        NativeImage nativeImg = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        try {
            int[] pixels = new int[w * h];
            img.getRGB(0, 0, w, h, pixels, 0, w);
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    int rgb = pixels[row + x];
                    int r = (rgb >>> 16) & 0xFF;
                    int g = (rgb >>> 8) & 0xFF;
                    int b = rgb & 0xFF;
                    nativeImg.setPixelRGBA(x, y, (0xFF << 24) | (b << 16) | (g << 8) | r);
                }
            }
            return nativeImg;
        } catch (Throwable ignored) {
            nativeImg.close();
            return null;
        }
    }
}

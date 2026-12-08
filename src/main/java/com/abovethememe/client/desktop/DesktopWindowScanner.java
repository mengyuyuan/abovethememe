package com.abovethememe.client.desktop;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import org.lwjgl.glfw.GLFWNativeWin32;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Read-only Windows desktop window bounds scanner using JNA User32.
 * Only inspects visible non-minimized window geometry to create parkour rails —
 * never reads external window contents or mutates external windows.
 */
public final class DesktopWindowScanner {
    public record WindowPlatform(float left, float right, float topY, float bottomY, String label) {
    }

    private static final Set<String> IGNORED_CLASSES = Set.of(
            "Progman",
            "WorkerW",
            "Shell_TrayWnd",
            "Shell_SecondaryTrayWnd",
            "Windows.UI.Core.CoreWindow",
            "EdgeUiInputTopWndClass",
            "DummyDWMListenerWindow",
            "ForegroundStaging",
            "ApplicationFrameWindow"
    );

    private DesktopWindowScanner() {
    }

    public static List<WindowPlatform> scanPlatforms(long glfwHandle,
                                                     int monX, int monY, int screenW, int screenH,
                                                     int guiW, int guiH) {
        List<WindowPlatform> result = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win") || glfwHandle == 0L || screenW <= 0 || screenH <= 0 || guiW <= 0 || guiH <= 0) {
            return result;
        }

        try {
            long selfHwndPtr = GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
            float scaleX = guiW / (float) screenW;
            float scaleY = guiH / (float) screenH;

            User32.INSTANCE.EnumWindows((hwnd, data) -> {
                if (result.size() >= 10) {
                    return false;
                }
                if (hwnd == null || Pointer.nativeValue(hwnd.getPointer()) == selfHwndPtr) {
                    return true;
                }
                if (!User32.INSTANCE.IsWindowVisible(hwnd)) {
                    return true;
                }

                char[] clsBuf = new char[128];
                int clsLen = User32.INSTANCE.GetClassName(hwnd, clsBuf, clsBuf.length);
                String clsName = clsLen > 0 ? new String(clsBuf, 0, clsLen) : "";
                if (IGNORED_CLASSES.contains(clsName)) {
                    return true;
                }

                WinDef.RECT rect = new WinDef.RECT();
                if (!User32.INSTANCE.GetWindowRect(hwnd, rect)) {
                    return true;
                }
                int w = rect.right - rect.left;
                int h = rect.bottom - rect.top;
                // Skip minimized, tiny tool windows, or maximized full-screen windows
                if (rect.left < monX - 200 || rect.top < monY - 200 || w < 140 || h < 80) {
                    return true;
                }
                if (w >= screenW - 14 && h >= screenH - 52) {
                    return true;
                }

                int relTop = rect.top - monY;
                if (relTop < 32 || relTop > screenH - 72) {
                    return true;
                }

                int relLeft = Math.max(0, rect.left - monX);
                int relRight = Math.min(screenW, rect.right - monX);
                if (relRight - relLeft < 90) {
                    return true;
                }

                int titleLen = User32.INSTANCE.GetWindowTextLength(hwnd);
                if (titleLen <= 0) {
                    return true;
                }
                char[] titleBuf = new char[Math.min(64, titleLen + 1)];
                User32.INSTANCE.GetWindowText(hwnd, titleBuf, titleBuf.length);
                String rawTitle = Native.toString(titleBuf).trim();
                if (rawTitle.isEmpty()) {
                    return true;
                }
                String label = rawTitle.length() > 22 ? rawTitle.substring(0, 21) + "…" : rawTitle;

                result.add(new WindowPlatform(
                        relLeft * scaleX,
                        relRight * scaleX,
                        relTop * scaleY,
                        Math.min(guiH, (rect.bottom - monY) * scaleY),
                        label
                ));
                return true;
            }, Pointer.NULL);
        } catch (Throwable ignored) {
            return List.of();
        }
        return result;
    }
}

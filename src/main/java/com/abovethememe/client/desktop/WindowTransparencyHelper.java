package com.abovethememe.client.desktop;

import com.abovethememe.config.ClientConfig;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.Locale;

public final class WindowTransparencyHelper {
    private static boolean overlayActive = false;
    private static int savedX = 100;
    private static int savedY = 100;
    private static int savedW = 854;
    private static int savedH = 480;
    private static boolean wasMaximized = false;
    private static int monitorOriginX = 0;
    private static int monitorOriginY = 0;
    private static int monitorScreenW = 1920;
    private static int monitorScreenH = 1080;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (overlayActive) {
                overlayActive = false;
            }
        }));
    }

    private WindowTransparencyHelper() {
    }

    public static boolean isTransparentFramebufferSupported() {
        if (ClientConfig.SPEC.isLoaded() && !ClientConfig.ENABLE_TRANSPARENT_WINDOW.get()) {
            return false;
        }
        return hasActualTransparentFramebuffer();
    }

    /**
     * Checks the actual OS/GLFW window framebuffer transparency state regardless of ClientConfig,
     * so opaque alpha clearing still runs if transparent framebuffer was created before config disable.
     */
    public static boolean hasActualTransparentFramebuffer() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long handle = mc.getWindow().getWindow();
        if (handle == 0L) {
            return false;
        }
        return GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_TRANSPARENT_FRAMEBUFFER) == GLFW.GLFW_TRUE;
    }

    public static void ensureWindowedForRealityBreak() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() != null && mc.getWindow().isFullscreen()
                && (!ClientConfig.SPEC.isLoaded() || ClientConfig.ENABLE_TRANSPARENT_WINDOW.get())) {
            mc.getWindow().toggleFullScreen();
        }
    }

    public static void enterFullDesktopOverlay() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return;
        }
        ensureWindowedForRealityBreak();
        long handle = mc.getWindow().getWindow();
        if (handle == 0L) {
            return;
        }
        if (!overlayActive) {
            int[] wx = new int[1];
            int[] wy = new int[1];
            int[] ww = new int[1];
            int[] wh = new int[1];
            GLFW.glfwGetWindowPos(handle, wx, wy);
            GLFW.glfwGetWindowSize(handle, ww, wh);
            savedX = wx[0];
            savedY = wy[0];
            savedW = Math.max(320, ww[0]);
            savedH = Math.max(240, wh[0]);
            wasMaximized = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE;
            overlayActive = true;
        }

        if (wasMaximized) {
            GLFW.glfwRestoreWindow(handle);
        }

        long monitor = GLFW.glfwGetWindowMonitor(handle);
        if (monitor == 0L) {
            monitor = GLFW.glfwGetPrimaryMonitor();
        }
        if (monitor != 0L) {
            int[] mx = new int[1];
            int[] my = new int[1];
            GLFW.glfwGetMonitorPos(monitor, mx, my);
            GLFWVidMode mode = GLFW.glfwGetVideoMode(monitor);
            if (mode != null) {
                monitorOriginX = mx[0];
                monitorOriginY = my[0];
                monitorScreenW = mode.width();
                monitorScreenH = mode.height();
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_FLOATING, GLFW.GLFW_TRUE);
                GLFW.glfwSetWindowPos(handle, mx[0], my[0]);
                // 1px inset avoids triggering exclusive-fullscreen FSE DWM bypass while spanning taskbar
                GLFW.glfwSetWindowSize(handle, mode.width(), Math.max(240, mode.height() - 1));
                GLFW.glfwFocusWindow(handle);
            }
        }
    }

    public static void exitFullDesktopOverlay() {
        if (!overlayActive) {
            return;
        }
        overlayActive = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return;
        }
        long handle = mc.getWindow().getWindow();
        if (handle == 0L) {
            return;
        }
        GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_FLOATING, GLFW.GLFW_FALSE);
        GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
        GLFW.glfwSetWindowPos(handle, savedX, savedY);
        GLFW.glfwSetWindowSize(handle, savedW, savedH);
        if (wasMaximized) {
            GLFW.glfwMaximizeWindow(handle);
        }
        GLFW.glfwFocusWindow(handle);
    }

    public static int getMonitorOriginX() {
        return monitorOriginX;
    }

    public static int getMonitorOriginY() {
        return monitorOriginY;
    }

    public static int getMonitorScreenW() {
        return monitorScreenW;
    }

    public static int getMonitorScreenH() {
        return monitorScreenH;
    }

    public static float getTaskbarHeightRatio() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getWindow() != null && mc.getWindow().getWindow() != 0L) {
                long monitor = GLFW.glfwGetPrimaryMonitor();
                if (monitor != 0L) {
                    int[] wx = new int[1], wy = new int[1], ww = new int[1], wh = new int[1];
                    GLFW.glfwGetMonitorWorkarea(monitor, wx, wy, ww, wh);
                    GLFWVidMode mode = GLFW.glfwGetVideoMode(monitor);
                    if (mode != null && mode.height() > 0 && wh[0] > 0 && wh[0] < mode.height()) {
                        return Math.max(0.03f, Math.min(0.12f, (mode.height() - wh[0]) / (float) mode.height()));
                    }
                }
            }
            if (!GraphicsEnvironment.isHeadless()) {
                Toolkit tk = Toolkit.getDefaultToolkit();
                java.awt.GraphicsConfiguration gc = GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getDefaultScreenDevice().getDefaultConfiguration();
                Rectangle bounds = gc.getBounds();
                java.awt.Insets insets = tk.getScreenInsets(gc);
                if (insets != null && insets.bottom > 0 && bounds.height > 0) {
                    return Math.max(0.03f, Math.min(0.12f, insets.bottom / (float) bounds.height));
                }
            }
        } catch (Throwable ignored) {
        }
        return 0.052f;
    }
}

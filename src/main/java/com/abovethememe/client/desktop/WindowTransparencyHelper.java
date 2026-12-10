package com.abovethememe.client.desktop;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ClientConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.GDI32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.ptr.IntByReference;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.Locale;

public final class WindowTransparencyHelper {
    private interface Dwmapi extends com.sun.jna.Library {
        @Nullable
        Dwmapi INSTANCE = loadSafe();
        int DWM_BB_ENABLE = 0x00000001;
        int DWM_BB_BLURREGION = 0x00000002;

        @Structure.FieldOrder({"dwFlags", "fEnable", "hRgnBlur", "fTransitionOnMaximized"})
        class DWM_BLURBEHIND extends Structure {
            public int dwFlags;
            public int fEnable;
            public WinDef.HRGN hRgnBlur;
            public int fTransitionOnMaximized;
        }

        int DwmIsCompositionEnabled(IntByReference pfEnabled);

        int DwmEnableBlurBehindWindow(WinDef.HWND hWnd, DWM_BLURBEHIND pBlurBehind);

        @Nullable
        private static Dwmapi loadSafe() {
            try {
                if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                    return Native.load("dwmapi", Dwmapi.class);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    private interface User32Ext extends com.sun.jna.Library {
        @Nullable
        User32Ext INSTANCE = loadSafe();
        int WDA_NONE = 0x00000000;
        int WDA_EXCLUDEFROMCAPTURE = 0x00000011;

        boolean SetWindowDisplayAffinity(WinDef.HWND hWnd, int dwAffinity);

        @Nullable
        private static User32Ext loadSafe() {
            try {
                if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                    return Native.load("user32", User32Ext.class);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    public static final int WDA_NONE = User32Ext.WDA_NONE;
    public static final int WDA_EXCLUDEFROMCAPTURE = User32Ext.WDA_EXCLUDEFROMCAPTURE;

    private static boolean overlayActive = false;
    private static long runtimeDwmCheckedHandle = 0L;
    private static boolean runtimeDwmTransparentActive = false;
    private static long displayAffinityHandle = 0L;
    private static boolean displayAffinityExcluded = false;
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

    public static boolean isDwmCompositionEnabled() {
        try {
            if (Dwmapi.INSTANCE == null) {
                return false;
            }
            IntByReference enabled = new IntByReference(0);
            int hr = Dwmapi.INSTANCE.DwmIsCompositionEnabled(enabled);
            return hr == 0 && enabled.getValue() != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int dwmBlurBehindStructSizeForTest() {
        return new Dwmapi.DWM_BLURBEHIND().size();
    }

    public static boolean isTransparentFramebufferSupported() {
        if (ClientConfig.SPEC.isLoaded() && !ClientConfig.ENABLE_TRANSPARENT_WINDOW.get()) {
            return false;
        }
        if (hasActualTransparentFramebuffer()) {
            return true;
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win") || !RenderSystem.isOnRenderThread()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null || mc.getWindow().getWindow() == 0L) {
            return false;
        }
        return tryEnableRuntimeDwmTransparency(mc.getWindow().getWindow(), false);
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
        if (!RenderSystem.isOnRenderThread()) {
            return runtimeDwmCheckedHandle == handle && runtimeDwmTransparentActive;
        }
        return GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_TRANSPARENT_FRAMEBUFFER) == GLFW.GLFW_TRUE
                || (runtimeDwmCheckedHandle == handle && runtimeDwmTransparentActive);
    }

    private static int queryDefaultFramebufferAlphaBits() {
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            // Drain any stale GL error before querying
            while (GL11.glGetError() != GL11.GL_NO_ERROR) {
            }
            int alpha = GL30.glGetFramebufferAttachmentParameteri(
                    GL30.GL_FRAMEBUFFER, GL30.GL_BACK_LEFT, GL30.GL_FRAMEBUFFER_ATTACHMENT_ALPHA_SIZE);
            if (GL11.glGetError() == GL11.GL_NO_ERROR && alpha > 0) {
                return alpha;
            }
            while (GL11.glGetError() != GL11.GL_NO_ERROR) {
            }
            int legacyAlpha = GL11.glGetInteger(GL11.GL_ALPHA_BITS);
            return GL11.glGetError() == GL11.GL_NO_ERROR ? legacyAlpha : 0;
        } catch (Throwable ignored) {
            return 0;
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevDrawFbo);
        }
    }

    private static boolean tryEnableRuntimeDwmTransparency(long glfwHandle, boolean forceReapply) {
        if (glfwHandle == 0L || Dwmapi.INSTANCE == null || !RenderSystem.isOnRenderThread()) {
            return false;
        }
        if (!forceReapply && runtimeDwmCheckedHandle == glfwHandle) {
            return runtimeDwmTransparentActive;
        }
        int alphaBits = queryDefaultFramebufferAlphaBits();
        if (alphaBits <= 0) {
            runtimeDwmCheckedHandle = glfwHandle;
            runtimeDwmTransparentActive = false;
            return false;
        }
        if (!isDwmCompositionEnabled()) {
            runtimeDwmCheckedHandle = glfwHandle;
            runtimeDwmTransparentActive = false;
            return false;
        }
        WinDef.HRGN rgn = null;
        try {
            long hwndPtr = GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
            if (hwndPtr == 0L) {
                runtimeDwmCheckedHandle = glfwHandle;
                runtimeDwmTransparentActive = false;
                return false;
            }
            WinDef.HWND hwnd = new WinDef.HWND(Pointer.createConstant(hwndPtr));
            rgn = GDI32.INSTANCE.CreateRectRgn(0, 0, -1, -1);
            if (rgn == null) {
                runtimeDwmCheckedHandle = glfwHandle;
                runtimeDwmTransparentActive = false;
                return false;
            }
            Dwmapi.DWM_BLURBEHIND bb = new Dwmapi.DWM_BLURBEHIND();
            bb.dwFlags = Dwmapi.DWM_BB_ENABLE | Dwmapi.DWM_BB_BLURREGION;
            bb.fEnable = 1;
            bb.hRgnBlur = rgn;
            bb.fTransitionOnMaximized = 0;
            int hr = Dwmapi.INSTANCE.DwmEnableBlurBehindWindow(hwnd, bb);
            boolean ok = hr == 0;
            boolean firstEnable = runtimeDwmCheckedHandle != glfwHandle || !runtimeDwmTransparentActive;
            runtimeDwmCheckedHandle = glfwHandle;
            runtimeDwmTransparentActive = ok;
            if (ok && firstEnable) {
                AboveTheMemeMod.LOGGER.info("Enabled runtime Win32 DWM transparent framebuffer (alphaBits={})", alphaBits);
            }
            return ok;
        } catch (Throwable t) {
            runtimeDwmCheckedHandle = glfwHandle;
            runtimeDwmTransparentActive = false;
            return false;
        } finally {
            if (rgn != null) {
                try {
                    GDI32.INSTANCE.DeleteObject(rgn);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static void setExcludeFromCapture(long glfwHandle, boolean exclude) {
        try {
            if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
                    || glfwHandle == 0L || User32Ext.INSTANCE == null) {
                return;
            }
            if (!RenderSystem.isOnRenderThread()) {
                RenderSystem.recordRenderCall(() -> setExcludeFromCapture(glfwHandle, exclude));
                return;
            }
            if (displayAffinityHandle == glfwHandle && displayAffinityExcluded == exclude) {
                return;
            }
            long hwndPtr = GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
            if (hwndPtr == 0L) {
                return;
            }
            WinDef.HWND hwnd = new WinDef.HWND(Pointer.createConstant(hwndPtr));
            if (User32Ext.INSTANCE.SetWindowDisplayAffinity(hwnd, exclude ? WDA_EXCLUDEFROMCAPTURE : WDA_NONE)) {
                displayAffinityHandle = glfwHandle;
                displayAffinityExcluded = exclude;
            }
        } catch (Throwable ignored) {
        }
    }

    public static void disableRuntimeDwmTransparency(long glfwHandle) {
        if (glfwHandle == 0L) {
            return;
        }
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(() -> disableRuntimeDwmTransparency(glfwHandle));
            return;
        }
        try {
            if (Dwmapi.INSTANCE != null && System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                long hwndPtr = GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
                if (hwndPtr != 0L) {
                    WinDef.HWND hwnd = new WinDef.HWND(Pointer.createConstant(hwndPtr));
                    Dwmapi.DWM_BLURBEHIND bb = new Dwmapi.DWM_BLURBEHIND();
                    bb.dwFlags = Dwmapi.DWM_BB_ENABLE;
                    bb.fEnable = 0;
                    bb.hRgnBlur = null;
                    bb.fTransitionOnMaximized = 0;
                    Dwmapi.INSTANCE.DwmEnableBlurBehindWindow(hwnd, bb);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            runtimeDwmCheckedHandle = glfwHandle;
            runtimeDwmTransparentActive = false;
        }
    }

    public static void ensureWindowedForRealityBreak() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(WindowTransparencyHelper::ensureWindowedForRealityBreak);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() != null && mc.getWindow().isFullscreen()
                && (!ClientConfig.SPEC.isLoaded() || ClientConfig.ENABLE_TRANSPARENT_WINDOW.get())) {
            mc.getWindow().toggleFullScreen();
            mc.getWindow().changeFullscreenVideoMode();
        }
    }

    public static void enterFullDesktopOverlay() {
        enterFullDesktopOverlay(false);
    }

    public static void enterFullDesktopOverlay(boolean visitingRemote) {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(() -> enterFullDesktopOverlay(visitingRemote));
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return;
        }
        long handle = mc.getWindow().getWindow();
        if (handle == 0L) {
            return;
        }
        long resolvedMonitor = resolveActiveMonitorForHandle(handle);
        ensureWindowedForRealityBreak();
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

        long monitor = resolvedMonitor != 0L ? resolvedMonitor : GLFW.glfwGetWindowMonitor(handle);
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
                if (visitingRemote) {
                    disableRuntimeDwmTransparency(handle);
                } else if (!ClientConfig.SPEC.isLoaded() || ClientConfig.ENABLE_TRANSPARENT_WINDOW.get()) {
                    tryEnableRuntimeDwmTransparency(handle, true);
                }
                return;
            }
        }
        if (visitingRemote) {
            disableRuntimeDwmTransparency(handle);
        }
    }

    private static long resolveActiveMonitorForHandle(long handle) {
        long direct = GLFW.glfwGetWindowMonitor(handle);
        if (direct != 0L) {
            return direct;
        }
        int[] wx = new int[1], wy = new int[1], ww = new int[1], wh = new int[1];
        GLFW.glfwGetWindowPos(handle, wx, wy);
        GLFW.glfwGetWindowSize(handle, ww, wh);
        int winL = wx[0], winT = wy[0], winR = wx[0] + Math.max(1, ww[0]), winB = wy[0] + Math.max(1, wh[0]);
        int cx = winL + Math.max(1, ww[0]) / 2;
        int cy = winT + Math.max(1, wh[0]) / 2;
        org.lwjgl.PointerBuffer monitors = GLFW.glfwGetMonitors();
        if (monitors == null || monitors.limit() <= 0) {
            return GLFW.glfwGetPrimaryMonitor();
        }
        long best = 0L;
        long bestArea = -1L;
        for (int i = 0; i < monitors.limit(); i++) {
            long m = monitors.get(i);
            if (m == 0L) continue;
            int[] mx = new int[1], my = new int[1];
            GLFW.glfwGetMonitorPos(m, mx, my);
            GLFWVidMode mode = GLFW.glfwGetVideoMode(m);
            if (mode == null) continue;
            int mL = mx[0], mT = my[0], mR = mL + mode.width(), mB = mT + mode.height();
            if (cx >= mL && cx < mR && cy >= mT && cy < mB) {
                return m;
            }
            long overlapW = Math.max(0L, Math.min(winR, mR) - Math.max(winL, mL));
            long overlapH = Math.max(0L, Math.min(winB, mB) - Math.max(winT, mT));
            long area = overlapW * overlapH;
            if (area > bestArea) {
                bestArea = area;
                best = m;
            }
        }
        return best != 0L ? best : GLFW.glfwGetPrimaryMonitor();
    }

    public static void exitFullDesktopOverlay() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(WindowTransparencyHelper::exitFullDesktopOverlay);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long handle = mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
        if (handle != 0L) {
            setExcludeFromCapture(handle, false);
        }
        if (!overlayActive) {
            return;
        }
        overlayActive = false;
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
        if (!ClientConfig.SPEC.isLoaded() || ClientConfig.ENABLE_TRANSPARENT_WINDOW.get()) {
            tryEnableRuntimeDwmTransparency(handle, true);
        }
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
            if (RenderSystem.isOnRenderThread() && mc.getWindow() != null && mc.getWindow().getWindow() != 0L) {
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

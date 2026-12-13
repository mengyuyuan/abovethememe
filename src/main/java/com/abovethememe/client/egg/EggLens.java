package com.abovethememe.client.egg;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.desktop.ClientSharedDesktopState;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.gui.OobArchiveScreen;
import com.abovethememe.client.gui.TraitSeverScreen;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.core.egg.EggPhoto;
import com.abovethememe.network.EggUpload;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.abovethememe.core.egg.EggPhoto.*;

/** The only source is Minecraft's main render target. All GL operations stay on the render thread. */
public final class EggLens {
    private static final Executor WORKER = Executors.newSingleThreadExecutor(job -> {
        var t = new Thread(job,"ATM egg pictures");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean encoding = new AtomicBoolean(), decoding = new AtomicBoolean();
    private static final ArrayList<Mask> inputs = new ArrayList<>();
    private static final int BYTES = WIDTH * HEIGHT * 3;
    private static ByteBuffer pixels;
    private static TextureTarget small;
    private static DynamicTexture remote;
    private static int generation;
    private static long lastRead, lastImage;
    private static boolean menu, warned;
    private static Screen guarded;
    private record Mask(int left, int top, int right, int bottom) {}

    private EggLens() {}

    static void clear() {
        generation++;
        guarded = null;
        inputs.clear();
        menu = false;
        lastRead = lastImage = 0;
        if (small != null) { small.destroyBuffers(); small = null; }
        if (remote != null) { remote.close(); remote = null; }
    }

    static boolean live() {
        return remote != null && System.nanoTime()-lastImage < 1_400_000_000L;
    }

    static boolean menu() { return menu; }

    static void show(GuiGraphics g, int x, int y, int w, int h) {
        EggSurface.blit(g,remote.getId(),0,1,x,y,w,h);
    }

    private static boolean safe(Minecraft mc) {
        return EggHud.sharing() && mc.level != null && mc.player != null && mc.player.isAlive()
                && mc.getOverlay() == null && !mc.options.hideGui && !DesktopWalkController.isActive()
                && !DesktopTearPass.isActive() && !DesktopTearPass.eggViewBlocked()
                && !ClientSharedDesktopState.isVisitingRemote();
    }

    private static boolean menuAllowed(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> || screen instanceof OobArchiveScreen
                || screen instanceof TraitSeverScreen;
    }

    static void beginFrame() {
        guarded = null;
        inputs.clear();
    }

    /** Sample the HUD before chat, tab list and our own picture-in-picture.
     * During a container, keep the chat underlay out of the rendered menu on every frame. */
    static boolean beforeChat(GuiGraphics g, boolean debug) {
        var mc = Minecraft.getInstance();
        if (debug || !safe(mc)) return false;
        if (mc.screen == null) capture(g, null);
        else if (menuAllowed(mc.screen)) {
            guarded = mc.screen;
            return true;
        }
        return false;
    }

    /** Text boxes are sometimes children of a recipe book rather than of the container screen. */
    public static void input(GuiGraphics g, EditBox field) {
        if (guarded == null || !field.isVisible()) return;
        var matrix = g.pose().last().pose();
        var a = matrix.transformPosition(new org.joml.Vector3f(field.getX(),field.getY(),0));
        var b = matrix.transformPosition(new org.joml.Vector3f(field.getX()+field.getWidth(),field.getY()+field.getHeight(),0));
        inputs.add(new Mask((int)Math.min(a.x,b.x)-5,(int)Math.min(a.y,b.y)-5,
                (int)Math.max(a.x,b.x)+6,(int)Math.max(a.y,b.y)+6));
    }

    static void afterMenu(GuiGraphics g, Screen screen) {
        var mc = Minecraft.getInstance();
        if (screen != guarded || screen != mc.screen || !safe(mc)) return;
        capture(g,screen);
        guarded = null;
        String label = "共感 · 正在共享游戏界面";
        int top = g.guiHeight()-15;
        g.fill(3,top,mc.font.width(label)+11,top+12,0xc0171b20);
        g.drawString(mc.font,label,7,top+2,0xffedd5a4);
    }

    private static void capture(GuiGraphics g, Screen screen) {
        long now = System.nanoTime();
        if (now-lastRead < 128_000_000L || !encoding.compareAndSet(false,true)) return;
        lastRead = now;
        int epoch = EggHud.session(), stamp = generation;
        var mc = Minecraft.getInstance();
        boolean inventory = screen != null;
        try {
            g.flush();
            byte[] raw = read(mc);
            WORKER.execute(() -> {
                try {
                    var encoded = EggCodec.compress(epoch,inventory,raw);
                    mc.execute(() -> {
                        try {
                            if (encoded != null && generation == stamp && EggHud.session() == epoch
                                    && mc.screen == screen && safe(mc)) EggUpload.send(encoded);
                        } finally { encoding.set(false); }
                    });
                } catch (RuntimeException | IOException ex) {
                    encoding.set(false);
                    failed(ex);
                }
            });
        } catch (RuntimeException ex) {
            encoding.set(false);
            failed(ex);
        }
    }

    static void receive(EggPhoto photo) {
        if (!decoding.compareAndSet(false,true)) return;
        int stamp = generation;
        var mc = Minecraft.getInstance();
        WORKER.execute(() -> {
            try {
                byte[] bgr = EggCodec.expand(photo);
                mc.execute(() -> {
                    try {
                        if (bgr == null || generation != stamp || !EggHud.sharing() || EggHud.session()!=photo.session()) return;
                        upload(bgr);
                        menu = photo.menu();
                        lastImage = System.nanoTime();
                    } catch (RuntimeException ex) { failed(ex); }
                    finally { decoding.set(false); }
                });
            } catch (RuntimeException | IOException ex) {
                decoding.set(false);
                failed(ex);
            }
        });
    }

    private static synchronized void failed(Exception ex) {
        if (!warned) AboveTheMemeMod.LOGGER.warn("Egg picture unavailable, keeping world view",ex);
        warned = true;
    }

    private static ByteBuffer buffer() {
        if (pixels == null) pixels = BufferUtils.createByteBuffer(BYTES);
        return pixels.clear();
    }

    private static byte[] read(Minecraft mc) {
        var target = mc.getMainRenderTarget();
        int srcW = target.viewWidth, srcH = target.viewHeight;
        // With a low GUI scale on a 4K monitor a whole inventory can occupy less than
        // a tenth of the width. Centre a stable crop on the slots, not the moving mouse.
        int fromX = 0, fromY = 0, areaW = srcW, areaH = srcH;
        if (guarded instanceof AbstractContainerScreen<?> container) {
            double guiScale = mc.getWindow().getGuiScale();
            int desiredH = Math.max(234, Math.max(container.getYSize()+46,(container.getXSize()+224)*9/16));
            areaH = Math.min(srcH,(int)Math.ceil(desiredH*guiScale));
            areaW = Math.min(srcW,areaH*16/9);
            int cx = (int)((container.getGuiLeft()+container.getXSize()*.5)*guiScale);
            int cy = srcH-(int)((container.getGuiTop()+container.getYSize()*.5)*guiScale);
            fromX = Math.max(0,Math.min(srcW-areaW,cx-areaW/2));
            fromY = Math.max(0,Math.min(srcH-areaH,cy-areaH/2));
        }
        float scale = Math.min((float)WIDTH/areaW,(float)HEIGHT/areaH);
        int w = Math.round(areaW*scale), h = Math.round(areaH*scale);
        int x = (WIDTH-w)/2, y = (HEIGHT-h)/2;
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int stride = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
        int skipX = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
        int skipY = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
        var raw = new byte[BYTES];
        try {
            if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (small == null) small = new TextureTarget(WIDTH,HEIGHT,false,Minecraft.ON_OSX);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,target.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,small.frameBufferId);
            if (w != WIDTH || h != HEIGHT)
                GL30.glClearBufferfv(GL11.GL_COLOR,0,new float[]{0,0,0,1});
            GL30.glBlitFramebuffer(fromX,fromY,fromX+areaW,fromY+areaH,x,y,x+w,y+h,
                    GL11.GL_COLOR_BUFFER_BIT,GL11.GL_LINEAR);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,small.frameBufferId);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH,0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS,0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS,0);
            ByteBuffer tmp = buffer();
            GL11.glReadPixels(0,0,WIDTH,HEIGHT,GL12.GL_BGR,GL11.GL_UNSIGNED_BYTE,tmp);
            tmp.get(raw);
        } finally {
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH,stride);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS,skipX);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS,skipY);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,prevRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,prevDraw);
            GL11.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }
        double guiScale = mc.getWindow().getGuiScale();
        for (Mask box : inputs) {
            int l = Math.max(0,x+(int)((box.left*guiScale-fromX)*w/areaW)-2);
            int r = Math.min(WIDTH,x+(int)((box.right*guiScale-fromX)*w/areaW)+2);
            if (r <= l) continue;
            int bottom = y+(int)((srcH-box.bottom*guiScale-fromY)*h/areaH);
            int top = y+(int)((srcH-box.top*guiScale-fromY)*h/areaH);
            for (int row=Math.max(0,bottom-2);row<Math.min(HEIGHT,top+2);row++) {
                Arrays.fill(raw,(row*WIDTH+l)*3,(row*WIDTH+r)*3,(byte)23);
            }
        }
        return raw;
    }

    private static void upload(byte[] bgr) {
        if (remote == null) remote = new DynamicTexture(WIDTH,HEIGHT,false);
        int stride = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipX = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipY = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,remote.getId());
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D,org.lwjgl.opengl.GL14.GL_TEXTURE_LOD_BIAS,-.35f);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL12.GL_TEXTURE_MAX_LEVEL,3);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL12.GL_TEXTURE_MAX_LOD,3);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,WIDTH,HEIGHT,GL12.GL_BGR,
                    GL11.GL_UNSIGNED_BYTE,buffer().put(bgr).flip());
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,stride);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,skipX);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,skipY);
        }
    }
}

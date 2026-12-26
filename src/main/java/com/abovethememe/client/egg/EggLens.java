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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.List;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL32;


/** The only source is Minecraft's main render target. All GL operations stay on the render thread. */
public final class EggLens {
    private static Executor worker(String name) {
        return Executors.newSingleThreadExecutor(job -> {
            var t = new Thread(job,name);
            t.setDaemon(true);
            return t;
        });
    }

    // One active encode plus the freshest unread capture. Never block a frame on compression.
    private static final ThreadPoolExecutor ENCODE = new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1), job -> {
                var t = new Thread(job,"ATM egg sender");
                t.setDaemon(true);
                return t;
            },new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final Executor DECODE = worker("ATM egg viewer");
    private static final ArrayList<Mask> inputs = new ArrayList<>();
    private static final EggFlow flow = new EggFlow();
    private static EggCodec.Encoder codec = new EggCodec.Encoder();
    private static EggCodec.Decoder decoder = new EggCodec.Decoder();
    private static EggStream stream = new EggStream();
    // A busy GPU may finish a read two or three frames later. Keep submitting newer
    // captures without waiting on an earlier fence or reusing a buffer still in flight.
    private static final class Readback {
        int buffer, size;
        long fence;
        Capture area;
        void close() {
            if (fence != 0) GL32.glDeleteSync(fence);
            if (buffer != 0) GL15.glDeleteBuffers(buffer);
            fence = buffer = size = 0;
            area = null;
        }
    }
    private static final Readback[] reads = {new Readback(),new Readback(),new Readback()};
    private static int head, queued, remoteW, remoteH;
    private static ByteBuffer pixels;
    private static TextureTarget small;
    private static DynamicTexture remote;
    private static int sendGeneration, receiveGeneration;
    private static long lastImage;
    private static boolean menu, warned;
    private static Screen guarded;
    private record Mask(int left, int top, int right, int bottom) {}

    private EggLens() {}

    static void clear() {
        stopSending();
        stopReceiving();
        pixels = null;
    }

    // Keep the other direction's reference image and acknowledgements live during a switch.
    static void stopSending() {
        sendGeneration++;
        guarded = null;
        inputs.clear();
        codec = new EggCodec.Encoder();
        ENCODE.getQueue().clear();
        flow.reset();
        for (var read : reads) read.close();
        head = queued = 0;
        if (small != null) { small.destroyBuffers(); small = null; }
    }

    static void stopReceiving() {
        receiveGeneration++;
        menu = false;
        lastImage = 0;
        decoder = new EggCodec.Decoder();
        stream.clear();
        stream = new EggStream();
        if (remote != null) { remote.close(); remote = null; }
    }

    static boolean live() {
        return remote != null && System.nanoTime()-lastImage < 1_400_000_000L;
    }

    static int height(int w) { return Math.max(1,Math.round((float)w*remoteH/remoteW)); }

    static boolean menu() { return menu; }

    static void show(GuiGraphics g, int x, int y, int w, int h) {
        EggSurface.blit(g,remote.getId(),-1,1,x,y,w,h);
    }

    private static boolean safe(Minecraft mc) {
        return EggHud.sending() && mc.level != null && mc.player != null && mc.player.isAlive()
                && mc.getOverlay() == null && !mc.options.hideGui && !DesktopWalkController.isActive()
                && !DesktopTearPass.isActive() && !DesktopTearPass.eggViewBlocked()
                && !ClientSharedDesktopState.isVisitingRemote();
    }

    private static boolean menuAllowed(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> || screen instanceof OobArchiveScreen
                || screen instanceof TraitSeverScreen || com.abovethememe.photo.Viewer.viewingPrint(screen);
    }

    static void beginFrame() {
        if (EggHud.receiving()) {
            long now = System.nanoTime();
            var picture = stream.present(now);
            if (picture != null) try {
                upload(picture.pixels());
                menu = picture.menu();
                lastImage = now;
            } catch (RuntimeException ex) { failed(ex); }
            finally { decoder.release(picture.pixels()); }
        }
        if (queued != 0) poll();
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
        if (screen != mc.screen) return;
        boolean share=screen==guarded && safe(mc);
        if (share) capture(g,screen);
        guarded = null;
        // Local responses are drawn after capture, otherwise two open prints form an infinite mirror.
        if (com.abovethememe.photo.Viewer.viewingPrint(screen)) {
            EggHud.besidePrint(g,share);
            return;
        }
        if (!share) return;
        String label = "共感 · 正在共享游戏界面";
        int top = g.guiHeight()-15;
        g.fill(3,top,mc.font.width(label)+11,top+12,0xc0171b20);
        g.drawString(mc.font,label,7,top+2,0xffedd5a4);
    }

    private static void capture(GuiGraphics g, Screen screen) {
        long now = System.nanoTime();
        var mc = Minecraft.getInstance();
        if (queued == reads.length || !flow.ready(now)) return;
        try {
            g.flush();
            var target = mc.getMainRenderTarget();
            int srcW = target.viewWidth, srcH = target.viewHeight;
            if (srcW < 4 || srcH < 2) return;
            int limit = flow.width(screen != null);
            double scale = Math.min(1,Math.min((double)limit/srcW,limit*9.0/16/srcH));
            int w = Math.max(4,(int)(scale*srcW)&~3);
            int h = Math.max(2,(int)Math.round(scale*srcH));
            if (small != null && (small.width != w || small.height != h)) {
                small.destroyBuffers();
                small = null;
            }
            if (small == null) {
                small = new TextureTarget(w,h,false,Minecraft.ON_OSX);
                target.bindWrite(true);
            }
            var area = new Capture(screen,w,h,srcW,srcH,mc.getWindow().getGuiScale(),List.copyOf(inputs));
            read(mc,area);
            flow.sampled(now);
        } catch (RuntimeException ex) { failed(ex); }
    }

    private record Capture(Screen screen,int width,int height,int srcW,int srcH,double scale,List<Mask> masks) {
        int size() { return width*height*3; }

        void mask(byte[] raw) {
            for (Mask box : masks) {
                int l = Math.max(0,(int)(box.left*scale*width/srcW)-2);
                int r = Math.min(width,(int)(box.right*scale*width/srcW)+2);
                if (r <= l) continue;
                int bottom = (int)((srcH-box.bottom*scale)*height/srcH);
                int top = (int)((srcH-box.top*scale)*height/srcH);
                for (int row=Math.max(0,bottom-2);row<Math.min(height,top+2);row++)
                    Arrays.fill(raw,(row*width+l)*3,(row*width+r)*3,(byte)23);
            }
        }
    }

    // Queue the GPU copy. Poll its fence on a later render frame, never wait for a busy GPU.
    private static void read(Minecraft mc,Capture area) {
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int stride = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
        int skipX = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
        int skipY = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
        int alignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        try {
            if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,mc.getMainRenderTarget().frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,small.frameBufferId);
            GL30.glBlitFramebuffer(0,0,area.srcW,area.srcH,0,0,area.width,area.height,
                    GL11.GL_COLOR_BUFFER_BIT,GL11.GL_LINEAR);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,small.frameBufferId);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH,0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS,0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS,0);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT,1);
            var slot = reads[(head+queued)%reads.length];
            if (slot.buffer == 0) slot.buffer = GL15.glGenBuffers();
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,slot.buffer);
            if (slot.size < area.size()) {
                GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER,area.size(),GL15.GL_STREAM_READ);
                slot.size = area.size();
            }
            GL11.glReadPixels(0,0,area.width,area.height,GL12.GL_BGR,GL11.GL_UNSIGNED_BYTE,0L);
            slot.fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE,0);
            if (slot.fence == 0) { slot.close(); return; }
            slot.area = area;
            queued++;
        } finally {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,pack);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT,alignment);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH,stride);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS,skipX);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS,skipY);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,prevRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,prevDraw);
            if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }
    }

    private static void poll() {
        var mc = Minecraft.getInstance();
        while (queued > 0) {
            var slot = reads[head];
            int status = GL32.glClientWaitSync(slot.fence,0,0);
            if (status == GL32.GL_TIMEOUT_EXPIRED) return;
            GL32.glDeleteSync(slot.fence);
            slot.fence = 0;
            var area = slot.area;
            slot.area = null;
            head = (head+1)%reads.length;
            queued--;
            if (status == GL32.GL_WAIT_FAILED) { slot.close(); continue; }
            if (safe(mc) && mc.screen == area.screen) copy(mc,area,slot.buffer);
        }
    }

    private static void copy(Minecraft mc,Capture area,int pbo) {
        var data = buffer(area.size());
        int pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        try {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,pbo);
            GL15.glGetBufferSubData(GL21.GL_PIXEL_PACK_BUFFER,0,data);
        } finally { GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,pack); }
        byte[] raw = codec.borrow(area.size());
        data.get(raw);
        encode(mc,area,raw);
    }

    private static void encode(Minecraft mc,Capture area,byte[] raw) {
        area.mask(raw);
        int epoch = EggHud.session(), stamp = sendGeneration;
        var current = codec;
        int targetBytes = flow.targetBytes(area.screen != null);
        ENCODE.execute(() -> {
            long start = System.nanoTime();
            EggPhoto photo = null;
            try {
                photo = current.next(epoch,area.screen != null,
                        new EggCodec.Pixels(area.width,area.height,raw),System.nanoTime(),targetBytes);
            } catch (RuntimeException | IOException ex) { failed(ex); }
            EggPhoto result = photo;
            long elapsed = System.nanoTime()-start;
            mc.execute(() -> {
                if (stamp != sendGeneration) return;
                flow.encoded(area.screen != null,area.width,elapsed,result == null ? 0 : result.bytes().length);
                if (result != null && safe(mc) && mc.screen == area.screen && EggHud.session() == epoch)
                    EggUpload.send(result,flow.sent(System.nanoTime(),result.bytes().length));
            });
        });
    }

    static void acknowledge(int serial) {
        flow.acknowledge(serial,System.nanoTime());
    }

    static void receive(EggPhoto photo) {
        var queue = stream;
        if (!queue.offer(photo)) return;
        var current = decoder;
        int stamp = receiveGeneration;
        var mc = Minecraft.getInstance();
        DECODE.execute(() -> {
            // Decode the next pending image immediately, even if the render thread is between frames.
            EggPhoto frame;
            while ((frame = queue.take()) != null) {
                try {
                    var pixels = current.next(frame);
                    if (pixels == null) continue;
                    int session = frame.session();
                    boolean panel = frame.menu();
                    mc.execute(() -> {
                        if (stamp == receiveGeneration && EggHud.receiving() && EggHud.session() == session)
                            queue.decoded(pixels,panel);
                    });
                } catch (RuntimeException | IOException ex) { failed(ex); }
            }
        });
    }

    private static synchronized void failed(Exception ex) {
        if (!warned) AboveTheMemeMod.LOGGER.warn("Egg picture unavailable, keeping world view",ex);
        warned = true;
    }

    private static ByteBuffer buffer(int size) {
        if (pixels == null || pixels.capacity() < size) pixels = BufferUtils.createByteBuffer(size);
        return pixels.clear().limit(size);
    }

    private static void upload(EggCodec.Pixels frame) {
        int w = frame.width(), h = frame.height();
        if (remote == null || remoteW != w || remoteH != h) {
            if (remote != null) remote.close();
            remote = new DynamicTexture(w,h,false);
            remoteW = w;
            remoteH = h;
        }
        int stride = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipX = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipY = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int unpack = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        try {
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT,1);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,remote.getId());
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D,org.lwjgl.opengl.GL14.GL_TEXTURE_LOD_BIAS,-.35f);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL12.GL_TEXTURE_MAX_LEVEL,3);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL12.GL_TEXTURE_MAX_LOD,3);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,w,h,GL12.GL_BGR,
                    GL11.GL_UNSIGNED_BYTE,buffer(frame.bgr().length).put(frame.bgr()).flip());
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,unpack);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT,alignment);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,stride);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,skipX);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,skipY);
        }
    }
}

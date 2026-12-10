package com.abovethememe.client.desktop;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.network.DesktopLayoutSyncPacket;
import com.abovethememe.network.DesktopPeerSyncPacket;
import com.abovethememe.network.DesktopSnapshotChunkPacket;
import com.abovethememe.network.ModNetwork;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class ClientSharedDesktopState {

    public static final class RemotePeer {
        public final UUID uuid;
        public String name;
        public float targetNx, targetNy;
        public float renderNx, renderNy;
        public float nvx, nvy;
        public boolean facingRight = true;
        public boolean flying = false;
        public float slashProgress = 0.0f;
        public long lastUpdateMs;

        public RemotePeer(UUID uuid, String name, float nx, float ny) {
            this.uuid = uuid;
            this.name = name;
            this.targetNx = nx;
            this.targetNy = ny;
            this.renderNx = nx;
            this.renderNy = ny;
            this.lastUpdateMs = System.currentTimeMillis();
        }
    }

    private static final ExecutorService SHARE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OOB-DesktopShare");
        t.setDaemon(true);
        return t;
    });

    private static volatile boolean inDesktopSession = false;
    private static volatile boolean visitingRemote = false;
    @Nullable
    private static volatile UUID currentHostUuid = null;
    private static volatile String currentHostName = "";
    private static volatile boolean hostSnapshotActive = false;
    private static volatile float remoteTaskbarRatio = 0.052f;
    private static volatile int remoteVisitorCountOnMyDesktop = 0;

    private static final CopyOnWriteArrayList<DesktopLayoutSyncPacket.WindowRect> REMOTE_WINDOWS = new CopyOnWriteArrayList<>();
    private static final ConcurrentHashMap<UUID, RemotePeer> REMOTE_PEERS = new ConcurrentHashMap<>();

    // Chunk reassembly on visitor client
    private static boolean hasAssemblingFrame = false;
    private static int assemblingFrameId = -1;
    private static int assemblingTotalChunks = 0;
    private static byte[][] assemblingChunks = null;
    private static int assemblingReceivedCount = 0;
    private static boolean hasCompletedFrame = false;
    private static int lastCompletedFrameId = 0;
    private static boolean hasUploadedFrame = false;
    private static int lastUploadedFrameId = 0;

    private record PendingFrame(int frameId, NativeImage image) {}

    // Off-thread decoded snapshot waiting to be uploaded on GL render thread
    private static final AtomicReference<PendingFrame> PENDING_DECODED_IMAGE = new AtomicReference<>(null);
    private static final AtomicBoolean CLEAR_TEXTURE_PENDING = new AtomicBoolean(false);
    @Nullable
    private static DynamicTexture remoteDesktopTexture = null;

    // Host capture throttling & consent
    private static final AtomicBoolean CAPTURE_IN_FLIGHT = new AtomicBoolean(false);
    private static final AtomicInteger HOST_FRAME_ID = new AtomicInteger(1);
    private static long lastHostCaptureMs = 0L;
    private static long lastPeerStepMs = 0L;
    private static boolean prevHostSnapConfig = false;
    private static int layoutTickCounter = 0;

    private static volatile boolean sessionShareAllowed = false;
    private static volatile boolean consentPromptSentForVisit = false;
    private static volatile boolean forceNextCapture = false;
    private static volatile long lastFrameSignature = 0L;
    private static volatile long lastFrameSentMs = 0L;
    private static volatile int lastCapturedW = 0;
    private static volatile int lastCapturedH = 0;
    private static volatile int lastCapturedBytes = 0;

    private ClientSharedDesktopState() {
    }

    public static boolean isVisitingRemote() {
        return visitingRemote;
    }

    @Nullable
    public static UUID getCurrentHostUuid() {
        return currentHostUuid;
    }

    public static void syncHostCaptureExclusion() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return;
        }
        long glfwHandle = mc.getWindow().getWindow();
        if (glfwHandle == 0L) {
            return;
        }
        boolean shouldExcludeHostOverlay = DesktopWalkController.isActive()
                && !visitingRemote
                && remoteVisitorCountOnMyDesktop > 0
                && isRealDesktopSharingActive();
        WindowTransparencyHelper.setExcludeFromCapture(glfwHandle, shouldExcludeHostOverlay);
    }

    public static String getCurrentHostName() {
        return currentHostName;
    }

    public static boolean isHostSnapshotActive() {
        return hostSnapshotActive;
    }

    public static boolean hasRenderableRemoteSnapshot() {
        return hostSnapshotActive && remoteDesktopTexture != null;
    }

    public static float getRemoteTaskbarRatio() {
        return remoteTaskbarRatio;
    }

    public static int getRemoteVisitorCountOnMyDesktop() {
        return remoteVisitorCountOnMyDesktop;
    }

    public static boolean isPersistentSharingEnabled() {
        return ClientConfig.SPEC.isLoaded() && ClientConfig.SHARE_REAL_DESKTOP_SNAPSHOT.get();
    }

    public static boolean isSessionSharingEnabled() {
        return sessionShareAllowed;
    }

    public static boolean isRealDesktopSharingActive() {
        return isPersistentSharingEnabled() || sessionShareAllowed;
    }

    public static int getLastCapturedWidth() {
        return lastCapturedW;
    }

    public static int getLastCapturedHeight() {
        return lastCapturedH;
    }

    public static int getLastCapturedBytes() {
        return lastCapturedBytes;
    }

    public static void enableSessionSharing() {
        sessionShareAllowed = true;
        lastHostCaptureMs = 0L;
        lastFrameSignature = 0L;
        forceNextCapture = true;
        syncHostCaptureExclusion();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && remoteVisitorCountOnMyDesktop > 0) {
            sendLocalLayoutToServer(mc, true);
        }
    }

    public static void setPersistentSharing(boolean enabled) {
        if (ClientConfig.SPEC.isLoaded()) {
            ClientConfig.SHARE_REAL_DESKTOP_SNAPSHOT.set(enabled);
            try {
                ClientConfig.SPEC.save();
            } catch (Throwable ignored) {
            }
        }
        if (enabled) {
            lastHostCaptureMs = 0L;
            lastFrameSignature = 0L;
            forceNextCapture = true;
            syncHostCaptureExclusion();
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && remoteVisitorCountOnMyDesktop > 0) {
                sendLocalLayoutToServer(mc, true);
            }
        } else {
            sessionShareAllowed = false;
            lastFrameSignature = 0L;
            forceNextCapture = false;
            syncHostCaptureExclusion();
            notifySnapshotSharingDisabled();
        }
    }

    public static void disableAllSharing() {
        setPersistentSharing(false);
        syncHostCaptureExclusion();
    }

    public static boolean toggleEffectiveSharing() {
        if (isRealDesktopSharingActive()) {
            disableAllSharing();
            return false;
        }
        enableSessionSharing();
        return true;
    }

    public static Collection<RemotePeer> getRemotePeers() {
        long now = System.currentTimeMillis();
        float dt = lastPeerStepMs == 0L ? 0.016f : Mth.clamp((now - lastPeerStepMs) / 1000.0f, 0.001f, 0.1f);
        lastPeerStepMs = now;
        float alpha = 1.0f - (float) Math.exp(-16.0 * dt);
        Iterator<Map.Entry<UUID, RemotePeer>> it = REMOTE_PEERS.entrySet().iterator();
        while (it.hasNext()) {
            RemotePeer peer = it.next().getValue();
            if (now - peer.lastUpdateMs > 3500L) {
                it.remove();
            } else {
                peer.renderNx = Mth.lerp(alpha, peer.renderNx, peer.targetNx);
                peer.renderNy = Mth.lerp(alpha, peer.renderNy, peer.targetNy);
            }
        }
        return REMOTE_PEERS.values();
    }

    public static List<DesktopWindowScanner.WindowPlatform> buildScaledRemotePlatforms(int guiW, int guiH) {
        List<DesktopWindowScanner.WindowPlatform> list = new ArrayList<>();
        for (DesktopLayoutSyncPacket.WindowRect r : REMOTE_WINDOWS) {
            list.add(new DesktopWindowScanner.WindowPlatform(
                    r.left() * guiW,
                    r.right() * guiW,
                    r.top() * guiH,
                    r.bottom() * guiH,
                    r.label()
            ));
        }
        return list;
    }

    public static void onEnterDesktopSession(@Nullable UUID hostUuid, String hostName, boolean isRemote) {
        if (inDesktopSession && visitingRemote == isRemote && Objects.equals(currentHostUuid, hostUuid)) {
            if (hostName != null && !hostName.isEmpty()) {
                currentHostName = hostName;
            }
            return;
        }
        inDesktopSession = true;
        visitingRemote = isRemote;
        currentHostUuid = hostUuid;
        currentHostName = hostName == null ? "" : hostName;
        lastPeerStepMs = 0L;
        REMOTE_PEERS.clear();
        hostSnapshotActive = false;
        REMOTE_WINDOWS.clear();
        clearSnapshotBuffers();
        syncHostCaptureExclusion();
    }

    public static void onExitDesktopWalk() {
        inDesktopSession = false;
        visitingRemote = false;
        currentHostUuid = null;
        currentHostName = "";
        hostSnapshotActive = false;
        lastPeerStepMs = 0L;
        REMOTE_PEERS.clear();
        REMOTE_WINDOWS.clear();
        clearSnapshotBuffers();
        Minecraft mc = Minecraft.getInstance();
        long handle = mc != null && mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
        if (handle != 0L) {
            WindowTransparencyHelper.setExcludeFromCapture(handle, false);
        }
    }

    public static void onRoomPresenceSync(@Nullable UUID hostUuid, int visitorCount, String hostName, boolean snapshotActive) {
        onRoomPresenceSync(hostUuid, visitorCount, hostName, snapshotActive, "");
    }

    public static void onRoomPresenceSync(@Nullable UUID hostUuid, int visitorCount, String hostName,
                                          boolean snapshotActive, String lastVisitorName) {
        Minecraft mc = Minecraft.getInstance();
        UUID selfUuid = mc.player != null ? mc.player.getUUID() : null;
        if (selfUuid != null && hostUuid != null && selfUuid.equals(hostUuid)) {
            int prevCount = remoteVisitorCountOnMyDesktop;
            int nextCount = Math.max(0, visitorCount);
            remoteVisitorCountOnMyDesktop = nextCount;
            if (nextCount == 0) {
                sessionShareAllowed = false;
                consentPromptSentForVisit = false;
                forceNextCapture = false;
                lastFrameSignature = 0L;
                syncHostCaptureExclusion();
            } else if (nextCount > prevCount) {
                lastHostCaptureMs = 0L;
                lastFrameSignature = 0L;
                forceNextCapture = true;
                if (!isRealDesktopSharingActive() && !consentPromptSentForVisit) {
                    consentPromptSentForVisit = true;
                    sendHostConsentPrompt(mc, lastVisitorName);
                }
            }
            return;
        }
        if (visitingRemote && (currentHostUuid == null || hostUuid == null || currentHostUuid.equals(hostUuid))) {
            if (hostName != null && !hostName.isEmpty()) {
                currentHostName = hostName;
            }
            if (hostSnapshotActive && !snapshotActive) {
                clearSnapshotBuffers();
            }
            hostSnapshotActive = snapshotActive;
        }
    }

    private static void sendHostConsentPrompt(Minecraft mc, String lastVisitorName) {
        if (mc.player == null) {
            return;
        }
        String who = (lastVisitorName != null && !lastVisitorName.isBlank()) ? lastVisitorName : "访客玩家";
        mc.player.displayClientMessage(
                Component.literal("✦ [OOB 桌面裂隙] ")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                        .append(Component.literal(who + " 已进入你的桌面空间（当前仅显示脱敏布局）。")
                                .withStyle(ChatFormatting.WHITE)),
                false
        );
        MutableComponent btnSession = Component.literal("[✓ 本次允许共享真实桌面]")
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/oobdesktop share session"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("仅本次访客期间向进入你裂缝的玩家实时传输真实桌面画面；访客全部离开后自动关闭。"))));
        MutableComponent btnPermanent = Component.literal("[★ 永久开启共享]")
                .withStyle(style -> style.withColor(ChatFormatting.GOLD)
                        .withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/oobdesktop share on"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("写入客户端配置，后续访客进入你裂缝时自动看到你的真实桌面（可随时用 /oobdesktop share off 关闭）。"))));
        MutableComponent btnDeny = Component.literal("[✕ 保持脱敏]")
                .withStyle(style -> style.withColor(ChatFormatting.GRAY)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/oobdesktop share off"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("不共享真实屏幕，仅让对方看到脱敏窗口轮廓。"))));
        mc.player.displayClientMessage(
                Component.literal("  ")
                        .append(btnSession)
                        .append(Component.literal("  "))
                        .append(btnPermanent)
                        .append(Component.literal("  "))
                        .append(btnDeny),
                false
        );
    }

    public static void notifySnapshotSharingDisabled() {
        if (remoteVisitorCountOnMyDesktop > 0) {
            int frameId = HOST_FRAME_ID.incrementAndGet();
            ModNetwork.sendToServer(new DesktopSnapshotChunkPacket(frameId, 0, 0, new byte[0]));
        }
    }

    public static void applyRemoteLayout(DesktopLayoutSyncPacket msg) {
        remoteTaskbarRatio = Mth.clamp(msg.taskbarRatio(), 0.02f, 0.16f);
        if (hostSnapshotActive && !msg.snapshotSharingEnabled()) {
            clearSnapshotBuffers();
        }
        hostSnapshotActive = msg.snapshotSharingEnabled();
        REMOTE_WINDOWS.clear();
        if (msg.windows() != null) {
            REMOTE_WINDOWS.addAll(msg.windows());
        }
    }

    public static void applyRemotePeer(DesktopPeerSyncPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(msg.peerUuid())) {
            return;
        }
        if (msg.leaving()) {
            REMOTE_PEERS.remove(msg.peerUuid());
            return;
        }
        RemotePeer peer = REMOTE_PEERS.computeIfAbsent(msg.peerUuid(),
                id -> new RemotePeer(id, msg.peerName(), msg.nx(), msg.ny()));
        peer.name = msg.peerName();
        peer.targetNx = msg.nx();
        peer.targetNy = msg.ny();
        peer.nvx = msg.nvx();
        peer.nvy = msg.nvy();
        peer.facingRight = msg.facingRight();
        peer.flying = msg.flying();
        peer.slashProgress = msg.slashProgress();
        peer.lastUpdateMs = System.currentTimeMillis();
    }

    public static void receiveSnapshotChunk(DesktopSnapshotChunkPacket pkt) {
        if (!visitingRemote) {
            return;
        }
        if (pkt.totalChunks() <= 0 || pkt.totalChunks() > DesktopSnapshotChunkPacket.MAX_CHUNKS) {
            if (pkt.totalChunks() <= 0 && (!hasCompletedFrame || (pkt.frameId() - lastCompletedFrameId) > 0)) {
                hostSnapshotActive = false;
                clearSnapshotBuffers();
            }
            return;
        }
        if (hasCompletedFrame && (pkt.frameId() - lastCompletedFrameId) <= 0) {
            return;
        }
        if (hasAssemblingFrame && (pkt.frameId() - assemblingFrameId) < 0) {
            return;
        }
        if (!hasAssemblingFrame || pkt.frameId() != assemblingFrameId
                || pkt.totalChunks() != assemblingTotalChunks || assemblingChunks == null) {
            hasAssemblingFrame = true;
            assemblingFrameId = pkt.frameId();
            assemblingTotalChunks = pkt.totalChunks();
            assemblingChunks = new byte[assemblingTotalChunks][];
            assemblingReceivedCount = 0;
        }
        int idx = pkt.chunkIndex();
        if (idx < 0 || idx >= assemblingTotalChunks) {
            return;
        }
        if (assemblingChunks[idx] == null) {
            assemblingReceivedCount++;
        }
        assemblingChunks[idx] = pkt.data();

        if (assemblingReceivedCount >= assemblingTotalChunks) {
            int totalBytes = 0;
            for (byte[] chunk : assemblingChunks) {
                if (chunk == null) {
                    return;
                }
                totalBytes += chunk.length;
                if (totalBytes > 4 * 1024 * 1024) {
                    hasAssemblingFrame = false;
                    assemblingChunks = null;
                    assemblingReceivedCount = 0;
                    return;
                }
            }
            if (totalBytes <= 0) {
                hasAssemblingFrame = false;
                assemblingChunks = null;
                assemblingReceivedCount = 0;
                return;
            }
            byte[] fullBytes = new byte[totalBytes];
            int offset = 0;
            for (byte[] chunk : assemblingChunks) {
                System.arraycopy(chunk, 0, fullBytes, offset, chunk.length);
                offset += chunk.length;
            }
            final int completedFrameId = assemblingFrameId;
            lastCompletedFrameId = completedFrameId;
            hasCompletedFrame = true;
            hasAssemblingFrame = false;
            assemblingChunks = null;
            assemblingReceivedCount = 0;
            hostSnapshotActive = true;

            SHARE_EXECUTOR.submit(() -> {
                NativeImage decoded = decodeJpegToNativeImage(fullBytes);
                if (decoded != null && visitingRemote) {
                    PendingFrame next = new PendingFrame(completedFrameId, decoded);
                    PendingFrame prev = PENDING_DECODED_IMAGE.getAndSet(next);
                    if (prev != null) {
                        if ((prev.frameId() - completedFrameId) > 0) {
                            if (PENDING_DECODED_IMAGE.compareAndSet(next, prev)) {
                                next.image().close();
                            } else {
                                prev.image().close();
                            }
                        } else {
                            prev.image().close();
                        }
                    }
                } else if (decoded != null) {
                    decoded.close();
                }
            });
        }
    }

    @Nullable
    private static NativeImage decodeJpegToNativeImage(byte[] jpegBytes) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpegBytes));
            if (img == null) {
                return null;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            if (w <= 0 || h <= 0 || w > 2560 || h > 2560) {
                return null;
            }
            int[] pixels = new int[w * h];
            img.getRGB(0, 0, w, h, pixels, 0, w);
            NativeImage nativeImg = new NativeImage(NativeImage.Format.RGBA, w, h, false);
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
            return null;
        }
    }

    private static void clearSnapshotBuffers() {
        hasAssemblingFrame = false;
        assemblingFrameId = -1;
        assemblingTotalChunks = 0;
        assemblingChunks = null;
        assemblingReceivedCount = 0;
        hasCompletedFrame = false;
        lastCompletedFrameId = 0;
        hasUploadedFrame = false;
        lastUploadedFrameId = 0;
        PendingFrame pending = PENDING_DECODED_IMAGE.getAndSet(null);
        if (pending != null) {
            pending.image().close();
        }
        CLEAR_TEXTURE_PENDING.set(true);
        releaseRemoteTextureNow();
    }

    private static void releaseRemoteTextureNow() {
        if (RenderSystem.isOnRenderThread()) {
            if (remoteDesktopTexture != null) {
                remoteDesktopTexture.close();
                remoteDesktopTexture = null;
            }
            CLEAR_TEXTURE_PENDING.set(false);
        } else {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    if (CLEAR_TEXTURE_PENDING.getAndSet(false) && remoteDesktopTexture != null) {
                        remoteDesktopTexture.close();
                        remoteDesktopTexture = null;
                    }
                });
            }
        }
    }

    public static void renderRemoteBackdrop(int fbW, int fbH) {
        if (CLEAR_TEXTURE_PENDING.getAndSet(false) && remoteDesktopTexture != null) {
            remoteDesktopTexture.close();
            remoteDesktopTexture = null;
        }
        PendingFrame pending = PENDING_DECODED_IMAGE.getAndSet(null);
        if (pending != null) {
            if (hasUploadedFrame && (pending.frameId() - lastUploadedFrameId) <= 0) {
                pending.image().close();
            } else {
                lastUploadedFrameId = pending.frameId();
                hasUploadedFrame = true;
                if (remoteDesktopTexture != null) {
                    remoteDesktopTexture.close();
                }
                remoteDesktopTexture = new DynamicTexture(pending.image());
                remoteDesktopTexture.setFilter(true, false);
            }
        }

        // Solid dark terminal background so visitor's own Windows desktop never bleeds through
        drawQuadColor(0.0f, 0.0f, fbW, fbH, 8, 12, 22, 255);

        if (hostSnapshotActive && remoteDesktopTexture != null) {
            RenderSystem.disableBlend();
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, remoteDesktopTexture.getId());
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            bb.vertex(0.0f, fbH, 0.0f).uv(0.0f, 1.0f).endVertex();
            bb.vertex(fbW, fbH, 0.0f).uv(1.0f, 1.0f).endVertex();
            bb.vertex(fbW, 0.0f, 0.0f).uv(1.0f, 0.0f).endVertex();
            bb.vertex(0.0f, 0.0f, 0.0f).uv(0.0f, 0.0f).endVertex();
            BufferUploader.drawWithShader(bb.end());

            // Subtle contrast glaze keeping destination alpha strictly 1.0
            drawQuadColor(0.0f, 0.0f, fbW, fbH, 6, 10, 18, 12, true);
            return;
        }

        // Privacy-safe OOB Holographic Layout Mirror Backdrop
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // Subtle vertical gradient tint
        bb.vertex(0.0f, fbH, 0.0f).color(14, 22, 38, 255).endVertex();
        bb.vertex(fbW, fbH, 0.0f).color(14, 22, 38, 255).endVertex();
        bb.vertex(fbW, 0.0f, 0.0f).color(7, 11, 20, 255).endVertex();
        bb.vertex(0.0f, 0.0f, 0.0f).color(7, 11, 20, 255).endVertex();

        int gridStep = Math.max(36, fbW / 24);
        for (int gx = gridStep; gx < fbW; gx += gridStep) {
            bb.vertex(gx, fbH, 0.0f).color(60, 185, 225, 22).endVertex();
            bb.vertex(gx + 1.0f, fbH, 0.0f).color(60, 185, 225, 22).endVertex();
            bb.vertex(gx + 1.0f, 0.0f, 0.0f).color(60, 185, 225, 22).endVertex();
            bb.vertex(gx, 0.0f, 0.0f).color(60, 185, 225, 22).endVertex();
        }
        for (int gy = gridStep; gy < fbH; gy += gridStep) {
            bb.vertex(0.0f, gy + 1.0f, 0.0f).color(60, 185, 225, 22).endVertex();
            bb.vertex(fbW, gy + 1.0f, 0.0f).color(60, 185, 225, 22).endVertex();
            bb.vertex(fbW, gy, 0.0f).color(60, 185, 225, 22).endVertex();
            bb.vertex(0.0f, gy, 0.0f).color(60, 185, 225, 22).endVertex();
        }

        // Mirrored host desktop window silhouettes
        for (DesktopLayoutSyncPacket.WindowRect w : REMOTE_WINDOWS) {
            float x0 = w.left() * fbW;
            float x1 = w.right() * fbW;
            float y0 = w.top() * fbH;
            float y1 = w.bottom() * fbH;
            float titleH = Math.min(26.0f, Math.max(14.0f, (y1 - y0) * 0.10f));
            // Frosted window body
            addRect(bb, x0, y0, x1, y1, 18, 30, 50, 185);
            // Title strip
            addRect(bb, x0, y0, x1, y0 + titleH, 28, 48, 78, 225);
            // Top cyan highlight rail
            addRect(bb, x0, y0, x1, y0 + 2.0f, 105, 238, 255, 235);
            // Left/right/bottom hairline borders
            addRect(bb, x0, y0, x0 + 1.5f, y1, 90, 210, 240, 140);
            addRect(bb, x1 - 1.5f, y0, x1, y1, 90, 210, 240, 140);
            addRect(bb, x0, y1 - 1.5f, x1, y1, 90, 210, 240, 140);
        }

        // Mirrored taskbar strip at bottom
        float barTop = fbH * (1.0f - remoteTaskbarRatio);
        addRect(bb, 0.0f, barTop, fbW, fbH, 12, 18, 30, 235);
        addRect(bb, 0.0f, barTop, fbW, barTop + 2.0f, 102, 238, 255, 200);
        BufferUploader.drawWithShader(bb.end());
    }

    private static void addRect(BufferBuilder bb, float x0, float y0, float x1, float y1, int r, int g, int b, int a) {
        bb.vertex(x0, y1, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(x1, y1, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(x1, y0, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(x0, y0, 0.0f).color(r, g, b, a).endVertex();
    }

    private static void drawQuadColor(float x0, float y0, float x1, float y1, int r, int g, int b, int a) {
        drawQuadColor(x0, y0, x1, y1, r, g, b, a, false);
    }

    private static void drawQuadColor(float x0, float y0, float x1, float y1, int r, int g, int b, int a, boolean preserveDestAlpha) {
        RenderSystem.enableBlend();
        if (preserveDestAlpha) {
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ZERO,
                    GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        addRect(bb, x0, y1 > y0 ? y0 : y1, x1, y1 > y0 ? y1 : y0, r, g, b, a);
        BufferUploader.drawWithShader(bb.end());
        if (preserveDestAlpha) {
            RenderSystem.defaultBlendFunc();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        syncHostCaptureExclusion();
        if (remoteVisitorCountOnMyDesktop <= 0) {
            prevHostSnapConfig = isRealDesktopSharingActive();
            layoutTickCounter = 0;
            return;
        }

        boolean snapEnabled = isRealDesktopSharingActive();
        if (prevHostSnapConfig && !snapEnabled) {
            notifySnapshotSharingDisabled();
        }
        prevHostSnapConfig = snapEnabled;

        if (layoutTickCounter++ % 20 == 0) {
            sendLocalLayoutToServer(mc, snapEnabled);
        }

        if (snapEnabled) {
            long now = System.currentTimeMillis();
            if ((forceNextCapture || now - lastHostCaptureMs >= 280L) && !CAPTURE_IN_FLIGHT.getAndSet(true)) {
                lastHostCaptureMs = now;
                scheduleSnapshotCapture(mc);
            }
        }
    }

    private static void sendLocalLayoutToServer(Minecraft mc, boolean snapEnabled) {
        if (mc.getWindow() == null) {
            return;
        }
        int guiW = Math.max(1, mc.getWindow().getGuiScaledWidth());
        int guiH = Math.max(1, mc.getWindow().getGuiScaledHeight());
        int[] mon = Win32DesktopCapture.resolveActiveMonitorGdiRect(mc.getWindow().getWindow());
        int monX = mon[0];
        int monY = mon[1];
        int screenW = mon[2];
        int screenH = mon[3];

        boolean showTitles = ClientConfig.SPEC.isLoaded() && ClientConfig.SHARE_DESKTOP_WINDOW_TITLES.get();
        List<DesktopWindowScanner.WindowPlatform> platforms = DesktopWindowScanner.scanPlatforms(
                mc.getWindow().getWindow(), monX, monY, screenW, screenH, guiW, guiH);
        List<DesktopLayoutSyncPacket.WindowRect> rects = new ArrayList<>();
        int idx = 1;
        for (DesktopWindowScanner.WindowPlatform wp : platforms) {
            String lbl = showTitles ? wp.label()
                    : net.minecraft.network.chat.Component.translatable(
                            "hud." + AboveTheMemeMod.MOD_ID + ".desktop_window_slot", idx).getString();
            idx++;
            rects.add(new DesktopLayoutSyncPacket.WindowRect(
                    Mth.clamp(wp.left() / guiW, 0.0f, 1.0f),
                    Mth.clamp(wp.right() / guiW, 0.0f, 1.0f),
                    Mth.clamp(wp.topY() / guiH, 0.0f, 1.0f),
                    Mth.clamp(wp.bottomY() / guiH, 0.0f, 1.0f),
                    lbl
            ));
        }
        float taskbarRatio = WindowTransparencyHelper.getTaskbarHeightRatio();
        ModNetwork.sendToServer(new DesktopLayoutSyncPacket(taskbarRatio, snapEnabled, rects));
    }

    private static void scheduleSnapshotCapture(Minecraft mc) {
        syncHostCaptureExclusion();
        long glfwHandle = mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
        int[] mon = Win32DesktopCapture.resolveActiveMonitorGdiRect(glfwHandle);
        final int monX = mon[0];
        final int monY = mon[1];
        final int srcW = mon[2];
        final int srcH = mon[3];
        final boolean forceSend = forceNextCapture;

        SHARE_EXECUTOR.submit(() -> {
            try {
                if (remoteVisitorCountOnMyDesktop <= 0) {
                    return;
                }
                BufferedImage scaled = Win32DesktopCapture.captureScaledRgb(monX, monY, srcW, srcH, 1280, 720);
                if (scaled == null) {
                    return;
                }
                long now = System.currentTimeMillis();
                long sig = Win32DesktopCapture.computeFrameSignature(scaled);
                if (!forceSend && sig == lastFrameSignature && (now - lastFrameSentMs) < 2500L) {
                    return;
                }

                int maxPayloadBytes = DesktopSnapshotChunkPacket.MAX_CHUNKS * DesktopSnapshotChunkPacket.MAX_CHUNK_BYTES;
                byte[] jpegBytes = encodeJpeg(scaled, 0.68f);
                if (jpegBytes != null && jpegBytes.length > maxPayloadBytes) {
                    jpegBytes = encodeJpeg(scaled, 0.52f);
                }
                if (jpegBytes != null && jpegBytes.length > maxPayloadBytes) {
                    jpegBytes = encodeJpeg(scaled, 0.38f);
                }
                if (jpegBytes == null || jpegBytes.length == 0 || jpegBytes.length > maxPayloadBytes) {
                    return;
                }

                lastFrameSignature = sig;
                lastFrameSentMs = now;
                forceNextCapture = false;
                lastCapturedW = scaled.getWidth();
                lastCapturedH = scaled.getHeight();
                lastCapturedBytes = jpegBytes.length;

                final byte[] payload = jpegBytes;
                final int frameId = HOST_FRAME_ID.incrementAndGet();
                final int chunkSize = DesktopSnapshotChunkPacket.MAX_CHUNK_BYTES;
                final int total = (payload.length + chunkSize - 1) / chunkSize;
                mc.execute(() -> {
                    if (mc.player == null || remoteVisitorCountOnMyDesktop <= 0 || !isRealDesktopSharingActive()) {
                        return;
                    }
                    for (int i = 0; i < total; i++) {
                        int start = i * chunkSize;
                        int len = Math.min(chunkSize, payload.length - start);
                        byte[] part = new byte[len];
                        System.arraycopy(payload, start, part, 0, len);
                        ModNetwork.sendToServer(new DesktopSnapshotChunkPacket(frameId, i, total, part));
                    }
                });
            } catch (Throwable ignored) {
            } finally {
                CAPTURE_IN_FLIGHT.set(false);
            }
        });
    }

    @Nullable
    private static byte[] encodeJpeg(BufferedImage img, float quality) {
        ImageWriter writer = null;
        try {
            var writers = ImageIO.getImageWritersByFormatName("jpg");
            if (!writers.hasNext()) {
                return null;
            }
            writer = writers.next();
            ByteArrayOutputStream baos = new ByteArrayOutputStream(32768);
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                ImageWriteParam param = writer.getDefaultWriteParam();
                if (param.canWriteCompressed()) {
                    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    param.setCompressionQuality(quality);
                }
                writer.write(null, new IIOImage(img, null, null), param);
            }
            return baos.toByteArray();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (writer != null) {
                writer.dispose();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        inDesktopSession = false;
        visitingRemote = false;
        currentHostUuid = null;
        currentHostName = "";
        hostSnapshotActive = false;
        remoteVisitorCountOnMyDesktop = 0;
        remoteTaskbarRatio = 0.052f;
        lastPeerStepMs = 0L;
        sessionShareAllowed = false;
        consentPromptSentForVisit = false;
        forceNextCapture = false;
        lastFrameSignature = 0L;
        lastFrameSentMs = 0L;
        lastCapturedW = 0;
        lastCapturedH = 0;
        lastCapturedBytes = 0;
        REMOTE_PEERS.clear();
        REMOTE_WINDOWS.clear();
        clearSnapshotBuffers();
        Minecraft mc = Minecraft.getInstance();
        long handle = mc != null && mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
        if (handle != 0L) {
            WindowTransparencyHelper.setExcludeFromCapture(handle, false);
        }
    }
}

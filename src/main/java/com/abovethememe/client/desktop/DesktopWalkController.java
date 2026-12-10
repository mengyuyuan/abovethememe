package com.abovethememe.client.desktop;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.network.DesktopActionPacket;
import com.abovethememe.network.DesktopPeerSyncPacket;
import com.abovethememe.network.DesktopWalkStatePacket;
import com.abovethememe.network.ModNetwork;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class DesktopWalkController {
    private static boolean active = false;
    private static boolean unlimitedStay = false;
    private static int remainingTicks = 0;
    private static int maxTicks = 700;
    private static long enterStartMs = 0L;
    private static int ticksSinceEnter = 0;
    private static boolean wasMouseGrabbed = true;

    // 2.5D coordinates in GUI-scaled pixels
    private static float playerX = 120.0f;
    private static float playerY = 200.0f;
    private static float velX = 0.0f;
    private static float velY = 0.0f;
    private static float walkCycle = 0.0f;
    private static boolean facingRight = true;
    private static boolean onSurface = true;
    private static boolean onIce = false;
    private static int jumpsRemaining = 2;
    private static boolean jumpKeyWasDown = false;
    private static long lastSpaceTapMs = 0L;
    private static int attackCooldown = 0;

    // Cursor position in GUI-scaled pixels
    private static float mouseGuiX = 240.0f;
    private static float mouseGuiY = 180.0f;

    private record AttackBeam(float x0, float y0, float x1, float y1, boolean explosion, long spawnMs) {
    }

    private static final List<AttackBeam> BEAMS = new CopyOnWriteArrayList<>();

    public static boolean isActive() {
        return active;
    }

    public static float getEnterEase() {
        float t = Math.min(1.0f, (System.currentTimeMillis() - enterStartMs) / 380.0f);
        return 1.0f - (float) Math.pow(1.0 - t, 3.0);
    }

    public static float[] getMiniWindowRectPx(int fbW, int fbH) {
        Minecraft mc = Minecraft.getInstance();
        int guiW = Math.max(1, mc.getWindow().getGuiScaledWidth());
        int guiH = Math.max(1, mc.getWindow().getGuiScaledHeight());
        float ease = getEnterEase();
        float targetX0 = (DesktopSandboxState.miniX + DesktopSandboxState.wobbleX) * fbW / (float) guiW;
        float targetY0 = (DesktopSandboxState.miniY + DesktopSandboxState.wobbleY) * fbH / (float) guiH;
        float targetW = DesktopSandboxState.miniW * fbW / (float) guiW;
        float targetH = DesktopSandboxState.miniH * fbH / (float) guiH;

        float x0 = Mth.lerp(ease, 0.0f, targetX0);
        float y0 = Mth.lerp(ease, 0.0f, targetY0);
        float w = Mth.lerp(ease, fbW, targetW);
        float h = Mth.lerp(ease, fbH, targetH);
        return new float[]{x0, y0, x0 + w, y0 + h};
    }

    public static float[] getDesktopPortalRectPx(int fbW, int fbH) {
        Minecraft mc = Minecraft.getInstance();
        int guiW = Math.max(1, mc.getWindow().getGuiScaledWidth());
        int guiH = Math.max(1, mc.getWindow().getGuiScaledHeight());
        float cx = (DesktopSandboxState.portalX + DesktopSandboxState.wobbleX) * fbW / (float) guiW;
        float botY = (DesktopSandboxState.portalBottomY + DesktopSandboxState.wobbleY) * fbH / (float) guiH;
        float w = DesktopSandboxState.portalW * fbW / (float) guiW;
        float h = DesktopSandboxState.portalH * fbH / (float) guiH;
        return new float[]{cx - w * 0.5f, botY - h, cx + w * 0.5f, botY};
    }

    public static float getPortalHoverGlow() {
        return DesktopSandboxState.portalHoverGlow;
    }

    public static float[] getPortalShaderParallax() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return new float[]{0.0f, 0.0f};
        }
        float guiW = Math.max(1.0f, mc.getWindow().getGuiScaledWidth());
        float guiH = Math.max(1.0f, mc.getWindow().getGuiScaledHeight());
        float pCX = DesktopSandboxState.portalX;
        float pCY = DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH * 0.5f;
        float normX = Mth.clamp(((playerX - pCX) * 0.65f + (mouseGuiX - pCX) * 0.35f) / (guiW * 0.45f), -1.0f, 1.0f);
        float normY = Mth.clamp(((playerY - pCY) * 0.65f + (mouseGuiY - pCY) * 0.35f) / (guiH * 0.45f), -1.0f, 1.0f);
        return new float[]{-normX * 0.025f, normY * 0.020f};
    }

    private static void playDesktopSound(SoundEvent sound, float vol, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    sound, SoundSource.PLAYERS, vol, pitch, false);
        }
    }

    @SubscribeEvent
    public static void onRenderGuiOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (active) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (active) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active || (!DesktopSandboxState.isPortalMode() && !DesktopSandboxState.isWindowMode())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return;
        }
        float guiW = Math.max(1.0f, mc.getWindow().getGuiScaledWidth());
        float guiH = Math.max(1.0f, mc.getWindow().getGuiScaledHeight());
        float refCX = DesktopSandboxState.isPortalMode()
                ? DesktopSandboxState.portalX
                : (DesktopSandboxState.miniX + DesktopSandboxState.miniW * 0.5f);
        float refCY = DesktopSandboxState.isPortalMode()
                ? (DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH * 0.5f)
                : (DesktopSandboxState.miniY + DesktopSandboxState.miniH * 0.5f);

        float normX = Mth.clamp(((playerX - refCX) * 0.65f + (mouseGuiX - refCX) * 0.35f) / (guiW * 0.45f), -1.0f, 1.0f);
        float normY = Mth.clamp(((playerY - refCY) * 0.65f + (mouseGuiY - refCY) * 0.35f) / (guiH * 0.45f), -1.0f, 1.0f);

        DesktopSandboxState.camParallaxYaw = Mth.lerp(0.14f, DesktopSandboxState.camParallaxYaw, -normX * 22.0f);
        DesktopSandboxState.camParallaxPitch = Mth.lerp(0.14f, DesktopSandboxState.camParallaxPitch, normY * 12.0f);

        float shake = DesktopSandboxState.camShakeIntensity;
        float t = System.currentTimeMillis() * 0.055f;
        float shakeYaw = shake * Mth.sin(t * 2.1f);
        float shakePitch = shake * Mth.cos(t * 2.7f);
        float shakeRoll = shake * Mth.sin(t * 3.3f) * 0.7f;

        event.setYaw(event.getYaw() + DesktopSandboxState.camParallaxYaw + shakeYaw);
        event.setPitch(Mth.clamp(event.getPitch() + DesktopSandboxState.camParallaxPitch + shakePitch, -89.0f, 89.0f));
        event.setRoll(event.getRoll() + shakeRoll);
    }

    public static void addYankedMob(int entityId) {
        if (!active) {
            return;
        }
        for (DesktopSandboxState.DesktopMob m : DesktopSandboxState.MOBS) {
            if (m.entityId == entityId) {
                return;
            }
        }
        if (DesktopSandboxState.MOBS.size() >= DesktopSandboxState.MAX_MOBS) {
            DesktopSandboxState.MOBS.remove(0);
        }
        float mx = DesktopSandboxState.isPortalMode()
                ? DesktopSandboxState.portalX
                : (DesktopSandboxState.miniX + DesktopSandboxState.miniW * 0.5f);
        float my = DesktopSandboxState.isPortalMode()
                ? DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH * 0.48f
                : (DesktopSandboxState.miniY + DesktopSandboxState.miniH * 0.5f);
        float dir = Math.random() < 0.5 ? -1.0f : 1.0f;
        DesktopSandboxState.MOBS.add(new DesktopSandboxState.DesktopMob(entityId, mx, my, dir * 5.2f, -6.5f));
        DesktopSandboxState.spawnBurst(mx, my, 16, 0xFFFF77FF, true);
    }

    public static void enterDesktopWalk(int durationTicks) {
        enterDesktopWalk(durationTicks, null, "", false);
    }

    public static void enterDesktopWalk(int durationTicks, @javax.annotation.Nullable UUID hostUuid,
                                        String hostName, boolean visitingRemote) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        ClientSharedDesktopState.onEnterDesktopSession(hostUuid, hostName, visitingRemote);
        if (!visitingRemote) {
            DesktopTearPass.captureLocalWalkFallbackIfNeeded();
        } else {
            DesktopTearPass.releaseLocalWalkFallbackTexture();
        }
        WindowTransparencyHelper.enterFullDesktopOverlay(visitingRemote);
        active = true;
        unlimitedStay = durationTicks <= 0;
        maxTicks = unlimitedStay ? 72000 : Math.max(60, durationTicks);
        remainingTicks = maxTicks;
        enterStartMs = System.currentTimeMillis();
        ticksSinceEnter = 0;
        jumpsRemaining = 2;
        jumpKeyWasDown = false;
        lastSpaceTapMs = 0L;
        BEAMS.clear();

        wasMouseGrabbed = mc.mouseHandler.isMouseGrabbed();
        mc.mouseHandler.releaseMouse();

        int guiW = mc.getWindow().getGuiScaledWidth();
        int guiH = mc.getWindow().getGuiScaledHeight();
        DesktopSandboxState.reset(guiW, guiH);
        rescanExternalWindows(mc);

        playerX = Math.min(guiW - 24.0f, DesktopSandboxState.portalX + 42.0f);
        playerY = DesktopSandboxState.portalBottomY;
        velX = 2.6f;
        velY = -3.8f;
        onSurface = false;
    }

    public static void exitDesktopWalk(boolean notifyServer) {
        Minecraft mc = Minecraft.getInstance();
        long handle = mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
        if (handle != 0L) {
            WindowTransparencyHelper.setExcludeFromCapture(handle, false);
        }
        WindowTransparencyHelper.exitFullDesktopOverlay();
        DesktopTearPass.releaseLocalWalkFallbackTexture();
        if (mc.player != null) {
            mc.player.walkAnimation.setSpeed(0.0f);
        }
        ClientSharedDesktopState.onExitDesktopWalk();
        if (!active) {
            return;
        }
        active = false;
        remainingTicks = 0;
        BEAMS.clear();
        DesktopSandboxState.reset(854, 480);
        if (mc.screen == null && wasMouseGrabbed) {
            mc.mouseHandler.grabMouse();
        }
        if (notifyServer) {
            ModNetwork.sendToServer(new DesktopWalkStatePacket(false, 0));
        }
    }

    public static void setFromServerSync(boolean isActive, int ticks) {
        setFromServerSync(isActive, ticks, null, "", false);
    }

    public static void setFromServerSync(boolean isActive, int ticks, @javax.annotation.Nullable UUID hostUuid,
                                         String hostName, boolean visitingRemote) {
        if (isActive && !active) {
            enterDesktopWalk(ticks, hostUuid, hostName, visitingRemote);
        } else if (!isActive && active) {
            exitDesktopWalk(false);
        } else {
            remainingTicks = ticks;
            if (isActive) {
                boolean sameSession = ClientSharedDesktopState.isVisitingRemote() == visitingRemote
                        && java.util.Objects.equals(ClientSharedDesktopState.getCurrentHostUuid(), hostUuid);
                if (!sameSession) {
                    ClientSharedDesktopState.onEnterDesktopSession(hostUuid, hostName, visitingRemote);
                    WindowTransparencyHelper.enterFullDesktopOverlay(visitingRemote);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        exitDesktopWalk(false);
        Minecraft mc = Minecraft.getInstance();
        long handle = mc.getWindow() != null ? mc.getWindow().getWindow() : 0L;
        if (handle != 0L) {
            WindowTransparencyHelper.setExcludeFromCapture(handle, false);
        }
        DesktopTearPass.clear();
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            double delta = event.getScrollDelta();
            if (delta != 0.0) {
                int step = delta > 0 ? -1 : 1;
                int next = (mc.player.getInventory().selected + step + 9) % 9;
                mc.player.getInventory().selected = next;
                DesktopSandboxState.lastActiveHudMs = System.currentTimeMillis();
            }
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        if (!active) {
            Minecraft mc = Minecraft.getInstance();
            if (event.getKey() == GLFW.GLFW_KEY_SPACE && mc.screen == null && DesktopTearPass.isInGameSplit()) {
                int ticks = ServerConfig.SPEC.isLoaded()
                        ? (ServerConfig.DESKTOP_WALK_MAX_SEC.get() <= 0 ? 0 : ServerConfig.DESKTOP_WALK_MAX_SEC.get() * 20)
                        : 0;
                enterDesktopWalk(ticks);
                ModNetwork.sendToServer(new DesktopWalkStatePacket(true, ticks));
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        int key = event.getKey();

        // 1..9 Hotbar slot switching directly on the Windows desktop
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 && mc.player != null) {
            mc.player.getInventory().selected = key - GLFW.GLFW_KEY_1;
            DesktopSandboxState.lastActiveHudMs = System.currentTimeMillis();
            return;
        }

        // Double-tap SPACE toggles 360-degree Creative Desktop Flight!
        if (key == GLFW.GLFW_KEY_SPACE) {
            long now = System.currentTimeMillis();
            if (now - lastSpaceTapMs <= 280L) {
                DesktopSandboxState.flying = !DesktopSandboxState.flying;
                velY = DesktopSandboxState.flying ? -1.8f : 0.0f;
                DesktopSandboxState.spawnBurst(playerX, playerY - 12.0f, 12,
                        DesktopSandboxState.flying ? 0xFF66EEFF : 0xFFFFAA55, true);
                playDesktopSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.55f, DesktopSandboxState.flying ? 1.45f : 0.9f);
                lastSpaceTapMs = 0L;
            } else {
                lastSpaceTapMs = now;
            }
            return;
        }

        // Left Shift -> Horizontal Speed Dash (no longer exits desktop!)
        if (key == GLFW.GLFW_KEY_LEFT_SHIFT && DesktopSandboxState.dashCooldown <= 0) {
            DesktopSandboxState.dashTicks = 5;
            DesktopSandboxState.dashCooldown = 16;
            velX = facingRight ? 15.0f : -15.0f;
            velY = DesktopSandboxState.flying ? velY : Math.min(velY, 0.2f);
            DesktopSandboxState.spawnBurst(playerX, playerY - 12.0f, 10, 0xFF77EEFF, true);
            playDesktopSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.6f);
            return;
        }

        if (key == GLFW.GLFW_KEY_H) {
            DesktopSandboxState.cycleViewMode();
            DesktopSandboxState.slashing = false;
            DesktopSandboxState.lastActiveHudMs = System.currentTimeMillis();
            playDesktopSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45f, 1.25f);
        } else if (key == GLFW.GLFW_KEY_TAB) {
            DesktopSandboxState.hudCompact = !DesktopSandboxState.hudCompact;
            DesktopSandboxState.lastActiveHudMs = System.currentTimeMillis();
        } else if (key == GLFW.GLFW_KEY_X) {
            DesktopSandboxState.removeBlockAt(mouseGuiX, mouseGuiY);
        } else if (key == GLFW.GLFW_KEY_C) {
            DesktopSandboxState.clearBlocks();
        } else if (key == GLFW.GLFW_KEY_P && !ClientSharedDesktopState.isVisitingRemote()) {
            com.abovethememe.client.ConceptBladeClientHandler.suppressSocialScreenForDesktopShare();
            boolean nowOn = ClientSharedDesktopState.toggleEffectiveSharing();
            playDesktopSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.55f, nowOn ? 1.4f : 0.8f);
        } else if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_R) {
            triggerReturnToGame();
        }
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (active) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().up = false;
            event.getInput().down = false;
            event.getInput().left = false;
            event.getInput().right = false;
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
        }
    }

    private static float getEffectiveTaskbarRatio() {
        return ClientSharedDesktopState.isVisitingRemote()
                ? ClientSharedDesktopState.getRemoteTaskbarRatio()
                : WindowTransparencyHelper.getTaskbarHeightRatio();
    }

    private static void triggerReturnToGame() {
        Minecraft mc = Minecraft.getInstance();
        int guiH = mc.getWindow().getGuiScaledHeight();
        int taskbarGuiH = Math.max(16, Math.round(guiH * getEffectiveTaskbarRatio()));
        float floorY = guiH - taskbarGuiH;
        boolean elevated = playerY < floorY - 48.0f;
        if (elevated) {
            ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.RETURN_SKY_DROP));
            exitDesktopWalk(false);
        } else {
            exitDesktopWalk(true);
        }
    }

    private static void rescanExternalWindows(Minecraft mc) {
        if (mc.getWindow() == null) {
            return;
        }
        if (ClientSharedDesktopState.isVisitingRemote()) {
            DesktopSandboxState.APP_PLATFORMS.clear();
            DesktopSandboxState.APP_PLATFORMS.addAll(ClientSharedDesktopState.buildScaledRemotePlatforms(
                    mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight()));
            return;
        }
        List<DesktopWindowScanner.WindowPlatform> scanned = DesktopWindowScanner.scanPlatforms(
                mc.getWindow().getWindow(),
                WindowTransparencyHelper.getMonitorOriginX(),
                WindowTransparencyHelper.getMonitorOriginY(),
                WindowTransparencyHelper.getMonitorScreenW(),
                WindowTransparencyHelper.getMonitorScreenH(),
                mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight()
        );
        DesktopSandboxState.APP_PLATFORMS.clear();
        DesktopSandboxState.APP_PLATFORMS.addAll(scanned);
    }

    private static void updateCursorGui(Window win) {
        DesktopSandboxState.prevMouseGuiX = mouseGuiX;
        DesktopSandboxState.prevMouseGuiY = mouseGuiY;
        double[] mx = new double[1];
        double[] my = new double[1];
        GLFW.glfwGetCursorPos(win.getWindow(), mx, my);
        int winW = Math.max(1, win.getScreenWidth());
        int winH = Math.max(1, win.getScreenHeight());
        mouseGuiX = (float) (mx[0] * win.getGuiScaledWidth() / winW);
        mouseGuiY = (float) (my[0] * win.getGuiScaledHeight() / winH);
        DesktopSandboxState.CURSOR_TRAIL.add(new DesktopSandboxState.CursorTrailPoint(mouseGuiX, mouseGuiY, System.currentTimeMillis()));
        if (DesktopSandboxState.CURSOR_TRAIL.size() > 14) {
            DesktopSandboxState.CURSOR_TRAIL.remove(0);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!active) {
            if (mc.screen == null && DesktopTearPass.isInGameSplit() && mc.getWindow() != null
                    && GLFW.glfwGetKey(mc.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS) {
                int ticks = ServerConfig.SPEC.isLoaded()
                        ? (ServerConfig.DESKTOP_WALK_MAX_SEC.get() <= 0 ? 0 : ServerConfig.DESKTOP_WALK_MAX_SEC.get() * 20)
                        : 0;
                enterDesktopWalk(ticks);
                ModNetwork.sendToServer(new DesktopWalkStatePacket(true, ticks));
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            exitDesktopWalk(false);
            return;
        }
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (DesktopSandboxState.shakeCooldownTicks > 0) {
            DesktopSandboxState.shakeCooldownTicks--;
        }
        if (DesktopSandboxState.portalShakeCooldownTicks > 0) {
            DesktopSandboxState.portalShakeCooldownTicks--;
        }
        if (DesktopSandboxState.portalReenterGraceTicks > 0) {
            DesktopSandboxState.portalReenterGraceTicks--;
        }
        if (DesktopSandboxState.dashCooldown > 0) {
            DesktopSandboxState.dashCooldown--;
        }
        if (DesktopSandboxState.dropThroughTicks > 0) {
            DesktopSandboxState.dropThroughTicks--;
        }
        if (!unlimitedStay && --remainingTicks <= 0) {
            triggerReturnToGame();
            return;
        }

        Window win = mc.getWindow();
        long handle = win.getWindow();
        int guiW = win.getGuiScaledWidth();
        int guiH = win.getGuiScaledHeight();
        float taskbarRatio = getEffectiveTaskbarRatio();
        int taskbarGuiH = Math.max(16, Math.round(guiH * taskbarRatio));
        float floorY = guiH - taskbarGuiH;

        updateCursorGui(win);

        // Smooth animation & feedback decays every tick
        float targetYaw = facingRight ? 104.0f : 256.0f;
        DesktopSandboxState.smoothBodyYaw = Mth.lerp(0.28f, DesktopSandboxState.smoothBodyYaw, targetYaw);
        if (DesktopSandboxState.slashSwingProgress > 0.0f) {
            DesktopSandboxState.slashSwingProgress = Math.max(0.0f, DesktopSandboxState.slashSwingProgress - 0.16f);
        }
        if (DesktopSandboxState.spinAngle > 0.0f) {
            DesktopSandboxState.spinAngle = Math.max(0.0f, DesktopSandboxState.spinAngle - 36.0f);
        }
        DesktopSandboxState.camShakeIntensity *= 0.78f;

        if (DesktopSandboxState.isPortalMode()) {
            float pHalf = DesktopSandboxState.portalW * 0.48f;
            float pTop = DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH - 18.0f;
            boolean nearPortal = mouseGuiX >= DesktopSandboxState.portalX - pHalf
                    && mouseGuiX <= DesktopSandboxState.portalX + pHalf
                    && mouseGuiY >= pTop
                    && mouseGuiY <= DesktopSandboxState.portalBottomY + 8.0f;
            DesktopSandboxState.portalHoverGlow = Mth.lerp(0.22f, DesktopSandboxState.portalHoverGlow,
                    (nearPortal || DesktopSandboxState.draggingPortal) ? 1.0f : 0.0f);
        } else {
            DesktopSandboxState.portalHoverGlow = 0.0f;
        }

        if (DesktopSandboxState.grabbedMob != null) {
            if (!DesktopSandboxState.MOBS.contains(DesktopSandboxState.grabbedMob)) {
                DesktopSandboxState.grabbedMob = null;
            } else {
                DesktopSandboxState.grabbedMob.x = mouseGuiX;
                DesktopSandboxState.grabbedMob.y = mouseGuiY + 18.0f;
                DesktopSandboxState.grabbedMob.vx = Mth.clamp((mouseGuiX - DesktopSandboxState.prevMouseGuiX) * 1.15f, -24.0f, 24.0f);
                DesktopSandboxState.grabbedMob.vy = Mth.clamp((mouseGuiY - DesktopSandboxState.prevMouseGuiY) * 1.15f, -22.0f, 22.0f);
                DesktopSandboxState.grabbedMob.facingRight = DesktopSandboxState.grabbedMob.vx >= 0.0f;
                DesktopSandboxState.grabbedMob.kicked = false;
            }
        }

        if (System.currentTimeMillis() < DesktopSandboxState.hitStopUntilMs) {
            DesktopSandboxState.tickParticles();
            return;
        }

        ticksSinceEnter++;
        if (ticksSinceEnter <= 2) {
            DesktopSandboxState.miniW = guiW * 0.38f;
            DesktopSandboxState.miniH = guiH * 0.38f;
            DesktopSandboxState.miniX = (guiW - DesktopSandboxState.miniW) * 0.5f;
            DesktopSandboxState.miniY = guiH * 0.12f;
            DesktopSandboxState.prevMiniX = DesktopSandboxState.miniX;
            DesktopSandboxState.prevMiniY = DesktopSandboxState.miniY;
            DesktopSandboxState.portalW = Math.max(96.0f, guiW * 0.18f);
            DesktopSandboxState.portalH = Math.max(132.0f, guiH * 0.44f);
            DesktopSandboxState.portalX = guiW * 0.5f;
            DesktopSandboxState.portalBottomY = floorY;
            DesktopSandboxState.prevPortalX = DesktopSandboxState.portalX;
            DesktopSandboxState.prevPortalBottomY = DesktopSandboxState.portalBottomY;
            playerX = Math.min(guiW - 24.0f, DesktopSandboxState.portalX + 42.0f);
            playerY = Math.min(playerY, floorY);
            rescanExternalWindows(mc);
        } else if (ticksSinceEnter % (ClientSharedDesktopState.isVisitingRemote() ? 10 : 25) == 0) {
            rescanExternalWindows(mc);
        }

        // Interactive Mini-Window or Desktop Spatial Rift dragging / resizing & rapid-shake physics
        if (DesktopSandboxState.resizingWindow && DesktopSandboxState.isWindowMode()) {
            DesktopSandboxState.miniW = Mth.clamp(mouseGuiX - DesktopSandboxState.miniX, guiW * 0.20f, guiW * 0.85f);
            DesktopSandboxState.miniH = Mth.clamp(mouseGuiY - DesktopSandboxState.miniY, guiH * 0.20f, guiH * 0.85f);
        } else if (DesktopSandboxState.draggingWindow && DesktopSandboxState.isWindowMode()) {
            float nx = Math.max(12.0f, Math.min(guiW - DesktopSandboxState.miniW - 12.0f, mouseGuiX - DesktopSandboxState.dragOffsetX));
            float ny = Math.max(24.0f, Math.min(floorY - DesktopSandboxState.miniH - 8.0f, mouseGuiY - DesktopSandboxState.dragOffsetY));
            float dx = nx - DesktopSandboxState.prevMiniX;
            float dy = ny - DesktopSandboxState.prevMiniY;
            DesktopSandboxState.prevMiniX = DesktopSandboxState.miniX;
            DesktopSandboxState.prevMiniY = DesktopSandboxState.miniY;
            DesktopSandboxState.miniX = nx;
            DesktopSandboxState.miniY = ny;

            float speed = (float) Math.hypot(dx, dy);
            DesktopSandboxState.shakeAccum = DesktopSandboxState.shakeAccum * 0.72f + speed;
            if (DesktopSandboxState.shakeAccum >= 72.0f && DesktopSandboxState.shakeCooldownTicks <= 0) {
                DesktopSandboxState.shakeCooldownTicks = 10;
                DesktopSandboxState.shakeAccum = 0.0f;
                DesktopSandboxState.hitFlashMs = System.currentTimeMillis();
                DesktopSandboxState.wobbleX = (float) ((Math.random() - 0.5) * 14.0);
                DesktopSandboxState.wobbleY = (float) ((Math.random() - 0.5) * 14.0);
                ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SHAKE_WINDOW, -1, 1.4f));
            }
        } else if (DesktopSandboxState.draggingPortal && DesktopSandboxState.isPortalMode()) {
            float halfPW = DesktopSandboxState.portalW * 0.5f;
            float nx = Mth.clamp(mouseGuiX - DesktopSandboxState.portalDragOffsetX, halfPW + 10.0f, guiW - halfPW - 10.0f);
            float ny = Mth.clamp(mouseGuiY - DesktopSandboxState.portalDragOffsetY, DesktopSandboxState.portalH + 14.0f, floorY + 6.0f);
            float dx = nx - DesktopSandboxState.prevPortalX;
            float dy = ny - DesktopSandboxState.prevPortalBottomY;
            DesktopSandboxState.prevPortalX = DesktopSandboxState.portalX;
            DesktopSandboxState.prevPortalBottomY = DesktopSandboxState.portalBottomY;
            DesktopSandboxState.portalX = nx;
            DesktopSandboxState.portalBottomY = ny;

            float speed = (float) Math.hypot(dx, dy);
            DesktopSandboxState.portalShakeAccum = DesktopSandboxState.portalShakeAccum * 0.72f + speed;
            if (DesktopSandboxState.portalShakeAccum >= 72.0f && DesktopSandboxState.portalShakeCooldownTicks <= 0) {
                DesktopSandboxState.portalShakeCooldownTicks = 10;
                DesktopSandboxState.portalShakeAccum = 0.0f;
                DesktopSandboxState.portalHitFlashMs = System.currentTimeMillis();
                DesktopSandboxState.wobbleX = (float) ((Math.random() - 0.5) * 14.0);
                DesktopSandboxState.wobbleY = (float) ((Math.random() - 0.5) * 14.0);
                DesktopSandboxState.camShakeIntensity = Math.min(4.5f, DesktopSandboxState.camShakeIntensity + 2.5f);
                playDesktopSound(SoundEvents.GLASS_HIT, 0.5f, 1.3f);
                ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SHAKE_WINDOW, -1, 1.4f));
            }
        } else {
            DesktopSandboxState.shakeAccum *= 0.6f;
            DesktopSandboxState.portalShakeAccum *= 0.6f;
        }
        DesktopSandboxState.wobbleX *= 0.65f;
        DesktopSandboxState.wobbleY *= 0.65f;

        if (DesktopSandboxState.slashing) {
            DesktopSandboxState.slashEndX = mouseGuiX;
            DesktopSandboxState.slashEndY = mouseGuiY;
        }

        // Player Movement, Creative Flight, Ladders, Slime Bounce, Ice Slide & Double-Jump Parkour
        boolean moveLeft = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_A) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT) == GLFW.GLFW_PRESS;
        boolean moveRight = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_D) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT) == GLFW.GLFW_PRESS;
        boolean upDown = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_W) == GLFW.GLFW_PRESS;
        boolean downHeld = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_S) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_DOWN) == GLFW.GLFW_PRESS;

        boolean onLadder = false;
        boolean inWeb = false;
        for (DesktopSandboxState.DesktopBlock b : DesktopSandboxState.BLOCKS) {
            if (playerX >= b.gx - 4 && playerX <= b.gx + DesktopSandboxState.BLOCK_SIZE + 4
                    && playerY >= b.gy && playerY <= b.gy + DesktopSandboxState.BLOCK_SIZE + 8) {
                if (b.kind == DesktopSandboxState.BlockKind.LADDER) {
                    onLadder = true;
                } else if (b.kind == DesktopSandboxState.BlockKind.WEB) {
                    inWeb = true;
                }
            }
        }

        if (DesktopSandboxState.dashTicks > 0) {
            DesktopSandboxState.dashTicks--;
            DesktopSandboxState.AFTERIMAGES.add(new DesktopSandboxState.Afterimage(playerX, playerY, facingRight, System.currentTimeMillis()));
        } else if (DesktopSandboxState.flying) {
            float flySpeed = 7.2f;
            velX = moveLeft ? -flySpeed : (moveRight ? flySpeed : velX * 0.72f);
            velY = upDown ? -flySpeed : (downHeld ? flySpeed : velY * 0.72f);
            if (moveLeft) {
                facingRight = false;
            }
            if (moveRight) {
                facingRight = true;
            }
            if (ticksSinceEnter % 4 == 0 && (Math.abs(velX) > 1.0f || Math.abs(velY) > 1.0f)) {
                DesktopSandboxState.spawnBurst(playerX, playerY - 10.0f, 2, 0xFF66EEFF, true);
            }
        } else {
            float accel = onIce ? 1.2f : 6.6f;
            if (moveLeft) {
                velX = onIce ? Math.max(-9.5f, velX - accel) : -accel;
                facingRight = false;
            } else if (moveRight) {
                velX = onIce ? Math.min(9.5f, velX + accel) : accel;
                facingRight = true;
            } else {
                velX = onIce ? velX * 0.94f : 0.0f;
            }
            if (inWeb) {
                velX *= 0.45f;
            }

            if (downHeld && onSurface && playerY < floorY - 4.0f) {
                DesktopSandboxState.dropThroughTicks = 8;
                onSurface = false;
            }

            if (onLadder) {
                jumpsRemaining = 2;
                velY = upDown ? -4.2f : (downHeld ? 4.2f : 0.0f);
            } else {
                if (upDown && !jumpKeyWasDown && jumpsRemaining > 0) {
                    boolean isSecondJump = !onSurface && jumpsRemaining == 1;
                    velY = isSecondJump ? -9.8f : -10.8f;
                    onSurface = false;
                    jumpsRemaining--;
                    DesktopSandboxState.spawnBurst(playerX, playerY, isSecondJump ? 12 : 6,
                            isSecondJump ? 0xFF77EEFF : 0xFFFFFFFF, true);
                    if (isSecondJump) {
                        DesktopSandboxState.spinAngle = 360.0f;
                        DesktopSandboxState.AFTERIMAGES.add(new DesktopSandboxState.Afterimage(playerX, playerY, facingRight, System.currentTimeMillis()));
                        playDesktopSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.35f, 1.85f);
                    } else {
                        playDesktopSound(SoundEvents.SLIME_JUMP_SMALL, 0.35f, 1.5f);
                    }
                }
                velY = Math.min(inWeb ? 1.8f : 12.5f, velY + (inWeb ? 0.25f : 0.72f));
            }
        }
        jumpKeyWasDown = upDown;

        boolean moving = Math.abs(velX) > 0.35f;
        if (moving) {
            walkCycle += 0.45f;
            if (ticksSinceEnter % 4 == 0) {
                DesktopSandboxState.AFTERIMAGES.add(new DesktopSandboxState.Afterimage(playerX, playerY, facingRight, System.currentTimeMillis()));
            }
        }

        float prevY = playerY;
        playerX = Math.max(16.0f, Math.min(guiW - 16.0f, playerX + velX));
        playerY = Math.max(24.0f, playerY + velY);
        boolean wasOnSurface = onSurface;
        onSurface = false;
        onIce = false;

        if (!DesktopSandboxState.flying && !onLadder && DesktopSandboxState.dropThroughTicks <= 0) {
            float titleBarGuiH = Math.max(10.0f, guiH * 0.026f);
            float miniLeft = DesktopSandboxState.miniX;
            float miniRight = miniLeft + DesktopSandboxState.miniW;
            float miniTopPlatform = DesktopSandboxState.miniY - titleBarGuiH;

            // 1. Floating Mini-Minecraft Window top bar
            if (DesktopSandboxState.isWindowMode() && velY >= 0.0f && playerX >= miniLeft && playerX <= miniRight
                    && prevY <= miniTopPlatform + 4.0f && playerY >= miniTopPlatform) {
                playerY = miniTopPlatform;
                velY = 0.0f;
                onSurface = true;
            }

            // 2. Real open Windows application top-bar platforms
            if (!onSurface && velY >= 0.0f) {
                for (DesktopWindowScanner.WindowPlatform wp : DesktopSandboxState.APP_PLATFORMS) {
                    if (playerX >= wp.left() && playerX <= wp.right() && prevY <= wp.topY() + 4.0f && playerY >= wp.topY()) {
                        playerY = wp.topY();
                        velY = 0.0f;
                        onSurface = true;
                        break;
                    }
                }
            }

            // 3. Player-placed real Minecraft blocks (Slime bounce / Ice slide / Solid support)
            if (!onSurface && velY >= 0.0f) {
                for (DesktopSandboxState.DesktopBlock b : DesktopSandboxState.BLOCKS) {
                    if (b.kind == DesktopSandboxState.BlockKind.LADDER || b.kind == DesktopSandboxState.BlockKind.WEB) {
                        continue;
                    }
                    if (playerX >= b.gx - 5 && playerX <= b.gx + DesktopSandboxState.BLOCK_SIZE + 5
                            && prevY <= b.gy + 4.0f && playerY >= b.gy) {
                        playerY = b.gy;
                        if (b.kind == DesktopSandboxState.BlockKind.SLIME) {
                            velY = -14.8f;
                            jumpsRemaining = 2;
                            DesktopSandboxState.spawnBurst(playerX, playerY, 10, 0xFF77FF77, true);
                        } else {
                            velY = 0.0f;
                            onSurface = true;
                            onIce = (b.kind == DesktopSandboxState.BlockKind.ICE);
                        }
                        break;
                    }
                }
            }
        }

        // 4. Windows Taskbar baseline
        if (playerY >= floorY) {
            playerY = floorY;
            velY = 0.0f;
            onSurface = true;
            DesktopSandboxState.flying = false;
        }

        if (onSurface) {
            jumpsRemaining = 2;
            if (!wasOnSurface) {
                DesktopSandboxState.spawnBurst(playerX, playerY, 6, 0xFFBBFFFF, true);
            }
        }

        // Walk or sky-dive straight back into the Desktop Spatial Rift!
        if (DesktopSandboxState.isPortalMode()
                && DesktopSandboxState.portalReenterGraceTicks <= 0
                && !DesktopSandboxState.draggingPortal) {
            float portalCoreHalfW = DesktopSandboxState.portalW * 0.24f;
            float portalTop = DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH * 0.85f;
            if (Math.abs(playerX - DesktopSandboxState.portalX) <= portalCoreHalfW
                    && playerY >= portalTop && playerY <= DesktopSandboxState.portalBottomY + 6.0f) {
                DesktopSandboxState.spawnBurst(playerX, playerY - 12.0f, 20, 0xFF88FFFF, true);
                triggerReturnToGame();
                return;
            }
        }

        tickDesktopTntAndProjectiles(guiW, guiH, floorY);
        tickDesktopMobs(mc, guiW, floorY);
        DesktopSandboxState.tickParticles();

        boolean movingOrAction = Math.abs(velX) > 0.05f || Math.abs(velY) > 0.05f || DesktopSandboxState.slashSwingProgress > 0.01f;
        int sendInterval = movingOrAction ? 2 : 10;
        if (ticksSinceEnter % sendInterval == 0 && mc.player != null) {
            ModNetwork.sendToServer(new DesktopPeerSyncPacket(
                    mc.player.getUUID(),
                    mc.player.getName().getString(),
                    false,
                    playerX / Math.max(1.0f, guiW),
                    playerY / Math.max(1.0f, guiH),
                    velX / Math.max(1.0f, guiW),
                    velY / Math.max(1.0f, guiH),
                    facingRight,
                    DesktopSandboxState.flying,
                    DesktopSandboxState.slashSwingProgress
            ));
        }
    }

    private static void tickDesktopTntAndProjectiles(int guiW, int guiH, float floorY) {
        // Tick TNT fuses
        for (DesktopSandboxState.DesktopBlock b : DesktopSandboxState.BLOCKS) {
            if (b.kind == DesktopSandboxState.BlockKind.TNT && b.fuseTicks >= 0) {
                if (b.fuseTicks % 6 == 0) {
                    DesktopSandboxState.spawnBurst(b.gx + 8.0f, b.gy + 8.0f, 3, 0xFFFFDD66, true);
                }
                if (--b.fuseTicks <= 0) {
                    DesktopSandboxState.detonateTnt(b);
                    DesktopSandboxState.camShakeIntensity = Math.min(5.0f, DesktopSandboxState.camShakeIntensity + 3.2f);
                    playDesktopSound(SoundEvents.GENERIC_EXPLODE, 0.55f, 1.25f);
                    ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SHAKE_WINDOW, -1, 1.5f));
                }
            }
        }

        // Tick Desktop Projectiles (Ender Pearl, Snowball, Arrow, Trident)
        Iterator<DesktopSandboxState.DesktopProjectile> pit = DesktopSandboxState.PROJECTILES.iterator();
        while (pit.hasNext()) {
            DesktopSandboxState.DesktopProjectile p = pit.next();
            float grav = (p.kind == DesktopSandboxState.DesktopProjectile.Kind.ARROW
                    || p.kind == DesktopSandboxState.DesktopProjectile.Kind.TRIDENT) ? 0.24f : 0.44f;
            p.vy += grav;
            p.x += p.vx;
            p.y += p.vy;
            p.life--;

            if (p.life <= 0 || p.x < 0 || p.x > guiW || p.y > floorY) {
                if (p.kind == DesktopSandboxState.DesktopProjectile.Kind.ENDER_PEARL && p.y >= floorY) {
                    teleportPlayerDesktop(p.x, floorY);
                } else {
                    DesktopSandboxState.spawnBurst(p.x, Math.min(floorY, p.y), 8, 0xFFAAEEFF, true);
                }
                DesktopSandboxState.PROJECTILES.remove(p);
                continue;
            }

            // Hit placed desktop block?
            DesktopSandboxState.DesktopBlock hitBlock = DesktopSandboxState.findBlockAt(p.x, p.y);
            if (hitBlock != null && hitBlock.kind != DesktopSandboxState.BlockKind.LADDER) {
                if (hitBlock.kind == DesktopSandboxState.BlockKind.TNT) {
                    hitBlock.fuseTicks = 10;
                }
                if (p.kind == DesktopSandboxState.DesktopProjectile.Kind.ENDER_PEARL) {
                    teleportPlayerDesktop(p.x, hitBlock.gy);
                } else {
                    DesktopSandboxState.spawnBurst(p.x, p.y, 10, 0xFFFFFFFF, true);
                }
                DesktopSandboxState.PROJECTILES.remove(p);
                continue;
            }

            // Hit Yanked Desktop Mob?
            DesktopSandboxState.DesktopMob hitMob = findNearestDesktopMob(p.x, p.y, 26.0f);
            if (hitMob != null) {
                float dir = p.vx >= 0.0f ? 1.0f : -1.0f;
                hitMob.vx = dir * 13.5f;
                hitMob.vy = -8.5f;
                hitMob.kicked = true;
                DesktopSandboxState.spawnBurst(hitMob.x, hitMob.y - 14.0f, 12, 0xFFFF6677, true);
                DesktopSandboxState.PROJECTILES.remove(p);
                continue;
            }

            // Pierce into Floating Mini-MC Window!
            if (DesktopSandboxState.isWindowMode()
                    && p.x >= DesktopSandboxState.miniX && p.x <= DesktopSandboxState.miniX + DesktopSandboxState.miniW
                    && p.y >= DesktopSandboxState.miniY && p.y <= DesktopSandboxState.miniY + DesktopSandboxState.miniH) {
                if (p.kind == DesktopSandboxState.DesktopProjectile.Kind.ENDER_PEARL) {
                    teleportPlayerDesktop(p.x, DesktopSandboxState.miniY - 12.0f);
                } else {
                    DesktopSandboxState.hitFlashMs = System.currentTimeMillis();
                    DesktopSandboxState.wobbleX = (float) ((Math.random() - 0.5) * 10.0);
                    DesktopSandboxState.wobbleY = (float) ((Math.random() - 0.5) * 10.0);
                    ModNetwork.sendToServer(new DesktopActionPacket(
                            p.kind == DesktopSandboxState.DesktopProjectile.Kind.ARROW
                                    || p.kind == DesktopSandboxState.DesktopProjectile.Kind.TRIDENT
                                    ? DesktopActionPacket.Action.SLASH_WINDOW
                                    : DesktopActionPacket.Action.EXPLODE_WINDOW
                    ));
                    DesktopSandboxState.spawnBurst(p.x, p.y, 12, 0xFF77EEFF, true);
                }
                DesktopSandboxState.PROJECTILES.remove(p);
                continue;
            }

            // Pierce into Desktop Spatial Rift!
            if (DesktopSandboxState.isPortalMode()) {
                float prHalf = DesktopSandboxState.portalW * 0.36f;
                float prTop = DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH * 0.92f;
                if (p.x >= DesktopSandboxState.portalX - prHalf && p.x <= DesktopSandboxState.portalX + prHalf
                        && p.y >= prTop && p.y <= DesktopSandboxState.portalBottomY) {
                    DesktopSandboxState.PROJECTILES.remove(p);
                    if (p.kind == DesktopSandboxState.DesktopProjectile.Kind.ENDER_PEARL) {
                        DesktopSandboxState.spawnBurst(p.x, p.y, 20, 0xFFCC55FF, true);
                        triggerReturnToGame();
                        return;
                    } else {
                        DesktopSandboxState.portalHitFlashMs = System.currentTimeMillis();
                        DesktopSandboxState.wobbleX = (float) ((Math.random() - 0.5) * 10.0);
                        DesktopSandboxState.wobbleY = (float) ((Math.random() - 0.5) * 10.0);
                        DesktopSandboxState.camShakeIntensity = Math.min(4.0f, DesktopSandboxState.camShakeIntensity + 2.2f);
                        playDesktopSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.5f, 1.45f);
                        ModNetwork.sendToServer(new DesktopActionPacket(
                                p.kind == DesktopSandboxState.DesktopProjectile.Kind.ARROW
                                        || p.kind == DesktopSandboxState.DesktopProjectile.Kind.TRIDENT
                                        ? DesktopActionPacket.Action.SLASH_WINDOW
                                        : DesktopActionPacket.Action.EXPLODE_WINDOW
                        ));
                        DesktopSandboxState.spawnBurst(p.x, p.y, 14, 0xFF99EEFF, true);
                    }
                }
            }
        }
    }

    private static void teleportPlayerDesktop(float tx, float ty) {
        DesktopSandboxState.spawnBurst(playerX, playerY - 12.0f, 14, 0xFFCC55FF, true);
        playerX = Mth.clamp(tx, 18.0f, Minecraft.getInstance().getWindow().getGuiScaledWidth() - 18.0f);
        playerY = Math.max(24.0f, ty);
        velX = 0.0f;
        velY = 0.0f;
        jumpsRemaining = 2;
        DesktopSandboxState.spawnBurst(playerX, playerY - 12.0f, 18, 0xFF88FFFF, true);
    }

    private static void tickDesktopMobs(Minecraft mc, int guiW, float floorY) {
        if (DesktopSandboxState.MOBS.isEmpty()) {
            return;
        }
        float binLeft = 14.0f;
        float binTop = floorY - 46.0f;
        float binRight = 56.0f;

        Iterator<DesktopSandboxState.DesktopMob> it = DesktopSandboxState.MOBS.iterator();
        while (it.hasNext()) {
            DesktopSandboxState.DesktopMob mob = it.next();
            if (mob == DesktopSandboxState.grabbedMob) {
                continue;
            }
            mob.vy = Math.min(12.0f, mob.vy + 0.68f);
            mob.x += mob.vx;
            mob.y += mob.vy;
            if (Math.abs(mob.vx) > 0.2f) {
                mob.facingRight = mob.vx > 0.0f;
            }
            mob.panicTicks++;

            mob.onGround = false;
            for (DesktopSandboxState.DesktopBlock b : DesktopSandboxState.BLOCKS) {
                if (b.kind == DesktopSandboxState.BlockKind.SLIME
                        && Math.abs(mob.x - (b.gx + DesktopSandboxState.BLOCK_SIZE * 0.5f)) <= 18.0f
                        && Math.abs(mob.y - b.gy) <= 12.0f && mob.vy >= 0.0f) {
                    mob.vy = -14.0f;
                    DesktopSandboxState.spawnBurst(mob.x, mob.y, 8, 0xFF77FF77, true);
                }
            }

            if (mob.y >= floorY) {
                mob.y = floorY;
                mob.vy = 0.0f;
                mob.onGround = true;
                mob.vx *= mob.kicked ? 0.96f : 0.88f;
                if (!mob.kicked && mob.panicTicks % 24 == 0) {
                    mob.vy = -5.5f;
                    mob.vx = (playerX < mob.x ? 1.0f : -1.0f) * 3.8f;
                }
            }

            if (Math.abs(mob.x - playerX) < 22.0f && Math.abs(mob.y - playerY) < 34.0f && !mob.kicked) {
                float dir = mob.x >= playerX ? 1.0f : -1.0f;
                mob.vx = dir * 11.5f;
                mob.vy = -7.5f;
                mob.kicked = true;
                DesktopSandboxState.spawnBurst(mob.x, mob.y - 16.0f, 10, 0xFFFFAA55, true);
            }

            boolean offEdge = mob.x < 10.0f || mob.x > guiW - 10.0f;
            boolean inVoidVortex = mob.x >= binLeft && mob.x <= binRight + 12.0f && mob.y >= binTop - 10.0f;
            boolean flungIntoPortal = mob.kicked && DesktopSandboxState.isPortalMode()
                    && Math.abs(mob.x - DesktopSandboxState.portalX) < DesktopSandboxState.portalW * 0.28f
                    && mob.y >= DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH * 0.9f
                    && Math.hypot(mob.vx, mob.vy) >= 8.0;
            if (offEdge || inVoidVortex || flungIntoPortal) {
                ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.DELETE_MOB, mob.entityId, 1.0f));
                DesktopSandboxState.spawnBurst(mob.x, mob.y - 16.0f, 20, inVoidVortex ? 0xFF66EEFF : 0xFFFF5577, true);
                if (inVoidVortex) {
                    DesktopSandboxState.binPulseMs = System.currentTimeMillis();
                    playDesktopSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 1.6f);
                } else if (flungIntoPortal) {
                    DesktopSandboxState.portalHitFlashMs = System.currentTimeMillis();
                    DesktopSandboxState.camShakeIntensity = Math.min(4.0f, DesktopSandboxState.camShakeIntensity + 2.0f);
                    playDesktopSound(SoundEvents.ENDERMAN_TELEPORT, 0.55f, 1.3f);
                }
                DesktopSandboxState.MOBS.remove(mob);
            }
        }
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null || mc.player == null) {
            return;
        }
        updateCursorGui(mc.getWindow());

        int guiW = mc.getWindow().getGuiScaledWidth();
        int guiH = mc.getWindow().getGuiScaledHeight();
        int taskbarGuiH = Math.max(16, Math.round(guiH * getEffectiveTaskbarRatio()));
        float floorY = guiH - taskbarGuiH;
        float titleBarGuiH = Math.max(10.0f, guiH * 0.026f);

        float mx = DesktopSandboxState.miniX;
        float my = DesktopSandboxState.miniY;
        float mw = DesktopSandboxState.miniW;
        float mh = DesktopSandboxState.miniH;
        boolean onCollapsedPill = DesktopSandboxState.isCollapsedMode()
                && mouseGuiX >= guiW * 0.5f - 105.0f && mouseGuiX <= guiW * 0.5f + 105.0f
                && mouseGuiY >= 6.0f && mouseGuiY <= 28.0f;

        boolean inTitleBarY = DesktopSandboxState.isWindowMode()
                && mouseGuiY >= my - titleBarGuiH - 4.0f && mouseGuiY <= my + 4.0f;
        float dotStep = Math.max(9.0f, titleBarGuiH * 0.65f);
        boolean onRedBtn = inTitleBarY && mouseGuiX >= mx + 2 && mouseGuiX <= mx + 2 + dotStep;
        boolean onYellowBtn = inTitleBarY && mouseGuiX > mx + 2 + dotStep && mouseGuiX <= mx + 2 + dotStep * 2.0f;
        boolean onCyanBtn = inTitleBarY && mouseGuiX > mx + 2 + dotStep * 2.0f && mouseGuiX <= mx + 6 + dotStep * 3.0f;
        boolean onTitleBar = inTitleBarY && mouseGuiX >= mx && mouseGuiX <= mx + mw;
        boolean onResizeGrip = DesktopSandboxState.isWindowMode()
                && mouseGuiX >= mx + mw - 14.0f && mouseGuiX <= mx + mw + 6.0f
                && mouseGuiY >= my + mh - 14.0f && mouseGuiY <= my + mh + 6.0f;
        boolean insideMini = DesktopSandboxState.isWindowMode()
                && mouseGuiX >= mx && mouseGuiX <= mx + mw && mouseGuiY >= my && mouseGuiY <= my + mh;

        float px0 = DesktopSandboxState.portalX - DesktopSandboxState.portalW * 0.42f;
        float px1 = DesktopSandboxState.portalX + DesktopSandboxState.portalW * 0.42f;
        float py0 = DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH;
        float py1 = DesktopSandboxState.portalBottomY;
        boolean onPortalCrown = DesktopSandboxState.isPortalMode()
                && mouseGuiX >= px0 - 16.0f && mouseGuiX <= px1 + 16.0f
                && mouseGuiY >= py0 - 20.0f && mouseGuiY <= py0 + 18.0f;
        boolean insidePortal = DesktopSandboxState.isPortalMode()
                && mouseGuiX >= px0 && mouseGuiX <= px1 && mouseGuiY >= py0 && mouseGuiY <= py1;

        boolean onVoidVortex = mouseGuiX >= 10.0f && mouseGuiX <= 62.0f
                && mouseGuiY >= floorY - 52.0f && mouseGuiY <= floorY;

        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && event.getAction() == GLFW.GLFW_PRESS) {
            DesktopSandboxState.removeBlockAt(mouseGuiX, mouseGuiY);
            event.setCanceled(true);
            return;
        }

        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                DesktopSandboxState.lastActiveHudMs = System.currentTimeMillis();
                if (onCollapsedPill) {
                    DesktopSandboxState.cycleViewMode();
                } else if (onRedBtn) {
                    triggerReturnToGame();
                } else if (onYellowBtn) {
                    DesktopSandboxState.viewMode = DesktopSandboxState.DesktopViewMode.COLLAPSED;
                } else if (onCyanBtn) {
                    DesktopSandboxState.triggerMiniWindowSplit(6000L);
                    ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SPLIT_WINDOW));
                } else if (onResizeGrip) {
                    DesktopSandboxState.resizingWindow = true;
                } else if (onTitleBar) {
                    DesktopSandboxState.draggingWindow = true;
                    DesktopSandboxState.dragOffsetX = mouseGuiX - mx;
                    DesktopSandboxState.dragOffsetY = mouseGuiY - my;
                } else if (onPortalCrown) {
                    DesktopSandboxState.draggingPortal = true;
                    DesktopSandboxState.portalDragOffsetX = mouseGuiX - DesktopSandboxState.portalX;
                    DesktopSandboxState.portalDragOffsetY = mouseGuiY - DesktopSandboxState.portalBottomY;
                } else if (onVoidVortex) {
                    DesktopSandboxState.binPulseMs = System.currentTimeMillis();
                    DesktopSandboxState.spawnBurst(36.0f, floorY - 26.0f, 16, 0xFF66EEFF, true);
                    playDesktopSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.55f, 1.5f);
                    ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.RECYCLE_BIN));
                } else {
                    DesktopSandboxState.DesktopMob hitMob = findNearestDesktopMob(mouseGuiX, mouseGuiY, 36.0f);
                    DesktopSandboxState.DesktopBlock clickedBlk = DesktopSandboxState.findBlockAt(mouseGuiX, mouseGuiY);
                    if (hitMob != null) {
                        DesktopSandboxState.grabbedMob = hitMob;
                        playDesktopSound(SoundEvents.ITEM_PICKUP, 0.45f, 1.3f);
                    } else if (clickedBlk != null && clickedBlk.kind == DesktopSandboxState.BlockKind.TNT && clickedBlk.fuseTicks < 0) {
                        clickedBlk.fuseTicks = 35;
                        DesktopSandboxState.spawnBurst(clickedBlk.gx + DesktopSandboxState.BLOCK_SIZE * 0.5f,
                                clickedBlk.gy + DesktopSandboxState.BLOCK_SIZE * 0.5f, 8, 0xFFFF7744, true);
                    } else {
                        DesktopSandboxState.slashing = true;
                        DesktopSandboxState.slashStartX = mouseGuiX;
                        DesktopSandboxState.slashStartY = mouseGuiY;
                        DesktopSandboxState.slashEndX = mouseGuiX;
                        DesktopSandboxState.slashEndY = mouseGuiY;
                    }
                }
            } else if (event.getAction() == GLFW.GLFW_RELEASE) {
                DesktopSandboxState.draggingWindow = false;
                DesktopSandboxState.resizingWindow = false;
                DesktopSandboxState.draggingPortal = false;
                if (DesktopSandboxState.grabbedMob != null) {
                    DesktopSandboxState.DesktopMob m = DesktopSandboxState.grabbedMob;
                    DesktopSandboxState.grabbedMob = null;
                    if (Math.hypot(m.vx, m.vy) < 2.2) {
                        float dir = m.x >= playerX ? 1.0f : -1.0f;
                        m.vx = dir * 14.0f;
                        m.vy = -8.5f;
                    }
                    m.kicked = true;
                    DesktopSandboxState.spawnBurst(m.x, m.y - 16.0f, 10, 0xFFFF8866, true);
                }
                if (DesktopSandboxState.slashing) {
                    DesktopSandboxState.slashing = false;
                    finalizeMouseSlash(mx, my, mw, mh);
                }
            }
            event.setCanceled(true);
        } else if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && event.getAction() == GLFW.GLFW_PRESS) {
            DesktopSandboxState.lastActiveHudMs = System.currentTimeMillis();
            if (insideMini || insidePortal) {
                if (attackCooldown <= 0) {
                    ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.YANK_MOB));
                    BEAMS.add(new AttackBeam(mouseGuiX, mouseGuiY, playerX, playerY - 20.0f, true, System.currentTimeMillis()));
                    playDesktopSound(SoundEvents.ENDERMAN_TELEPORT, 0.5f, 1.4f);
                    attackCooldown = 8;
                }
            } else {
                ItemStack held = mc.player.getMainHandItem();
                if (!launchDesktopProjectileIfApplicable(held)) {
                    DesktopSandboxState.placeBlockAt(mouseGuiX, mouseGuiY, held);
                    playDesktopSound(SoundEvents.AMETHYST_BLOCK_PLACE, 0.45f, 1.35f);
                } else {
                    playDesktopSound(SoundEvents.ENDER_PEARL_THROW, 0.45f, 1.15f);
                }
            }
            event.setCanceled(true);
        }
    }

    private static boolean launchDesktopProjectileIfApplicable(ItemStack held) {
        if (held == null || held.isEmpty()) {
            return false;
        }
        DesktopSandboxState.DesktopProjectile.Kind pKind = null;
        ItemStack icon = held.copyWithCount(1);
        float speed = 13.0f;
        if (held.is(Items.ENDER_PEARL)) {
            pKind = DesktopSandboxState.DesktopProjectile.Kind.ENDER_PEARL;
            speed = 11.5f;
        } else if (held.is(Items.SNOWBALL) || held.is(Items.EGG)) {
            pKind = DesktopSandboxState.DesktopProjectile.Kind.SNOWBALL;
        } else if (held.is(Items.ARROW) || held.getItem() instanceof BowItem) {
            pKind = DesktopSandboxState.DesktopProjectile.Kind.ARROW;
            icon = new ItemStack(Items.ARROW);
            speed = 15.0f;
        } else if (held.getItem() instanceof TridentItem) {
            pKind = DesktopSandboxState.DesktopProjectile.Kind.TRIDENT;
            speed = 14.5f;
        }
        if (pKind == null) {
            return false;
        }

        float sx = playerX;
        float sy = playerY - 20.0f;
        float dx = mouseGuiX - sx;
        float dy = mouseGuiY - sy;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0f) {
            dx = facingRight ? 1.0f : -1.0f;
            dy = -0.3f;
            len = (float) Math.hypot(dx, dy);
        }
        DesktopSandboxState.PROJECTILES.add(new DesktopSandboxState.DesktopProjectile(
                pKind, sx, sy, (dx / len) * speed, (dy / len) * speed, icon
        ));
        return true;
    }

    private static DesktopSandboxState.DesktopMob findNearestDesktopMob(float x, float y, float radius) {
        DesktopSandboxState.DesktopMob best = null;
        float bestD = radius * radius;
        for (DesktopSandboxState.DesktopMob m : DesktopSandboxState.MOBS) {
            float dx = m.x - x;
            float dy = (m.y - 18.0f) - y;
            float d2 = dx * dx + dy * dy;
            if (d2 <= bestD) {
                bestD = d2;
                best = m;
            }
        }
        return best;
    }

    private static void finalizeMouseSlash(float mx, float my, float mw, float mh) {
        float x0 = DesktopSandboxState.slashStartX;
        float y0 = DesktopSandboxState.slashStartY;
        float x1 = DesktopSandboxState.slashEndX;
        float y1 = DesktopSandboxState.slashEndY;
        DesktopSandboxState.SLASH_TRAILS.add(new DesktopSandboxState.SlashTrail(x0, y0, x1, y1, System.currentTimeMillis(), 0xFF77EEFF));

        float dx = Math.abs(x1 - x0);
        float dy = Math.abs(y1 - y0);
        double slashLen = Math.hypot(dx, dy);
        long now = System.currentTimeMillis();
        if (slashLen >= 44.0) {
            if (DesktopSandboxState.DESKTOP_SCARS.size() >= 12) {
                DesktopSandboxState.DESKTOP_SCARS.remove(0);
            }
            DesktopSandboxState.DESKTOP_SCARS.add(new DesktopSandboxState.DesktopScar(x0, y0, x1, y1, now));
            DesktopSandboxState.slashSwingProgress = 1.0f;
            playDesktopSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.25f);
        }

        boolean crossesMini = DesktopSandboxState.isWindowMode()
                && Math.max(x0, x1) >= mx && Math.min(x0, x1) <= mx + mw
                && Math.max(y0, y1) >= my - 10.0f && Math.min(y0, y1) <= my + mh + 10.0f;
        boolean clickedMini = DesktopSandboxState.isWindowMode()
                && x1 >= mx && x1 <= mx + mw && y1 >= my && y1 <= my + mh;

        float px0 = DesktopSandboxState.portalX - DesktopSandboxState.portalW * 0.42f;
        float px1 = DesktopSandboxState.portalX + DesktopSandboxState.portalW * 0.42f;
        float py0 = DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH;
        float py1 = DesktopSandboxState.portalBottomY;
        boolean crossesPortal = DesktopSandboxState.isPortalMode()
                && Math.max(x0, x1) >= px0 && Math.min(x0, x1) <= px1
                && Math.max(y0, y1) >= py0 && Math.min(y0, y1) <= py1;

        if (crossesMini && dy >= mh * 0.60f && dx <= mw * 0.45f) {
            DesktopSandboxState.triggerMiniWindowSplit(6000L);
            DesktopSandboxState.hitStopUntilMs = now + 42L;
            DesktopSandboxState.camShakeIntensity = Math.min(5.0f, DesktopSandboxState.camShakeIntensity + 3.2f);
            ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SPLIT_WINDOW));
            DesktopSandboxState.spawnBurst(mx + mw * 0.5f, my + mh * 0.5f, 20, 0xFF77EEFF, true);
        } else if ((crossesMini && slashLen >= 24.0) || clickedMini) {
            if (attackCooldown <= 0) {
                DesktopSandboxState.hitFlashMs = now;
                DesktopSandboxState.crackCount = Math.min(5, DesktopSandboxState.crackCount + 1);
                DesktopSandboxState.wobbleX = (float) ((Math.random() - 0.5) * 10.0);
                DesktopSandboxState.wobbleY = (float) ((Math.random() - 0.5) * 10.0);
                DesktopSandboxState.hitStopUntilMs = now + 35L;
                DesktopSandboxState.camShakeIntensity = Math.min(4.0f, DesktopSandboxState.camShakeIntensity + 2.4f);
                ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SLASH_WINDOW));
                BEAMS.add(new AttackBeam(playerX, playerY - 22.0f, mx + mw * 0.5f, my + mh * 0.5f, false, now));
                attackCooldown = 6;
            }
        } else if (crossesPortal && attackCooldown <= 0) {
            DesktopSandboxState.portalHitFlashMs = now;
            DesktopSandboxState.wobbleX = (float) ((Math.random() - 0.5) * 12.0);
            DesktopSandboxState.wobbleY = (float) ((Math.random() - 0.5) * 12.0);
            DesktopSandboxState.hitStopUntilMs = now + 38L;
            DesktopSandboxState.camShakeIntensity = Math.min(4.5f, DesktopSandboxState.camShakeIntensity + 2.8f);
            ModNetwork.sendToServer(new DesktopActionPacket(DesktopActionPacket.Action.SLASH_WINDOW));
            float pMidY = py0 + DesktopSandboxState.portalH * 0.5f;
            DesktopSandboxState.spawnBurst(DesktopSandboxState.portalX, pMidY, 18, 0xFF88FFFF, true);
            BEAMS.add(new AttackBeam(playerX, playerY - 22.0f, DesktopSandboxState.portalX, pMidY, false, now));
            attackCooldown = 6;
        }
    }

    public static void renderOverlay(GuiGraphics g, int guiW, int guiH) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.level == null) {
            return;
        }
        long now = System.currentTimeMillis();

        float taskbarRatio = getEffectiveTaskbarRatio();
        int taskbarGuiH = Math.max(16, Math.round(guiH * taskbarRatio));
        int floorY = guiH - taskbarGuiH;
        g.fill(0, floorY, guiW, floorY + 1, 0x9966EEFF);

        // 1. Proximity-reactive glowing parkour rails on every real Windows application window
        for (DesktopWindowScanner.WindowPlatform wp : DesktopSandboxState.APP_PLATFORMS) {
            float dist = (float) Math.hypot(Math.max(wp.left() - playerX, Math.max(0.0f, playerX - wp.right())), playerY - wp.topY());
            float prox = Mth.clamp(1.0f - dist / 140.0f, 0.28f, 1.0f);
            int railA = Math.round(prox * 230.0f);
            int l = Math.round(wp.left());
            int r = Math.round(wp.right());
            int t = Math.round(wp.topY());
            g.fill(l, t - 2, r, t + 1, (railA << 24) | 0x66EEFF);
            g.fill(l, t - 2, l + 4, t + 3, (railA << 24) | 0xFFFFFF);
            g.fill(r - 4, t - 2, r, t + 3, (railA << 24) | 0xFFFFFF);
            if (!wp.label().isEmpty() && r - l > 100 && prox > 0.45f) {
                g.drawString(mc.font, "[" + wp.label() + "]", l + 6, Math.max(2, t - 11), (railA << 24) | 0xAAEEFF);
            }
        }

        // 2. Real textured 24x24 Minecraft blocks placed on the desktop (squash-and-stretch pop-in + soft shadow!)
        for (DesktopSandboxState.DesktopBlock b : DesktopSandboxState.BLOCKS) {
            int s = DesktopSandboxState.BLOCK_SIZE;
            float ageMs = Math.max(0.0f, now - b.spawnMs);
            float pop = ageMs < 240.0f ? (0.4f + 0.72f * Mth.sin((ageMs / 240.0f) * Mth.HALF_PI * 1.18f)) : 1.0f;
            float drawScale = (s / 16.0f) * pop;
            g.fill(b.gx + 2, b.gy + s - 1, b.gx + s + 3, b.gy + s + 2, 0x44040710);

            PoseStack bp = g.pose();
            bp.pushPose();
            bp.translate(b.gx + s * 0.5f, b.gy + s * 0.5f, 0.0f);
            bp.scale(drawScale, drawScale, 1.0f);
            g.renderItem(b.renderStack, -8, -8);
            bp.popPose();

            if (b.kind == DesktopSandboxState.BlockKind.TNT && b.fuseTicks >= 0 && (b.fuseTicks / 4) % 2 == 0) {
                g.fill(b.gx, b.gy, b.gx + s, b.gy + s, 0xAAFFFFFF);
            }
        }

        // 2b. Persistent Desktop Dimensional Scars
        Iterator<DesktopSandboxState.DesktopScar> scIt = DesktopSandboxState.DESKTOP_SCARS.iterator();
        while (scIt.hasNext()) {
            DesktopSandboxState.DesktopScar sc = scIt.next();
            long age = now - sc.spawnMs();
            if (age > 1200L) {
                DesktopSandboxState.DESKTOP_SCARS.remove(sc);
                continue;
            }
            DesktopVfxRenderer.drawDimensionalScar(g, sc.x0(), sc.y0(), sc.x1(), sc.y1(), 1.0f - age / 1200.0f);
        }

        // 3. Smooth Circular Radial Explosion Shockwaves
        Iterator<DesktopSandboxState.DesktopExplosion> expIt = DesktopSandboxState.EXPLOSIONS.iterator();
        while (expIt.hasNext()) {
            DesktopSandboxState.DesktopExplosion exp = expIt.next();
            long age = now - exp.spawnMs();
            if (age > 420L) {
                DesktopSandboxState.EXPLOSIONS.remove(exp);
                continue;
            }
            float t = age / 420.0f;
            float r = exp.maxRadius() * (0.20f + 0.85f * (float) Math.sqrt(t));
            DesktopVfxRenderer.drawShockwaveRing(g, exp.x(), exp.y(), r, 4.5f * (1.0f - t * 0.6f), 0xFF8844, 1.0f - t);
            DesktopVfxRenderer.drawShockwaveRing(g, exp.x(), exp.y(), r * 0.72f, 2.2f, 0xFFFFFF, (1.0f - t) * 0.8f);
        }

        // 4. Flying Real Item Projectiles on Desktop
        for (DesktopSandboxState.DesktopProjectile proj : DesktopSandboxState.PROJECTILES) {
            g.renderItem(proj.icon, Math.round(proj.x) - 8, Math.round(proj.y) - 8);
        }

        // 5. Sleek Void Vortex in bottom-left corner (always visible & clickable)
        {
            float vx = 36.0f;
            float vy = floorY - 26.0f;
            boolean pulse = now - DesktopSandboxState.binPulseMs < 350L;
            boolean hovered = mouseGuiX >= 10.0f && mouseGuiX <= 62.0f && mouseGuiY >= floorY - 52.0f && mouseGuiY <= floorY;
            DesktopVfxRenderer.drawVoidVortex(g, vx, vy, 21.0f, hovered, pulse, now);
            g.drawCenteredString(mc.font, Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".void_vortex"),
                    Math.round(vx), Math.round(vy + 16.0f), hovered || pulse ? 0xFFAAFFFF : 0xAA88DDEE);
        }

        // 6. Smooth Anti-Aliased Dust & Diamond Particles
        DesktopVfxRenderer.drawDustParticles(g, DesktopSandboxState.PARTICLES);

        // 7. Sleek Diamond Speed / Double-Jump Afterimages
        Iterator<DesktopSandboxState.Afterimage> aiIt = DesktopSandboxState.AFTERIMAGES.iterator();
        while (aiIt.hasNext()) {
            DesktopSandboxState.Afterimage ai = aiIt.next();
            long age = now - ai.spawnMs();
            if (age > 240L) {
                DesktopSandboxState.AFTERIMAGES.remove(ai);
                continue;
            }
            float t = age / 240.0f;
            int a = Math.max(0, Math.round((1.0f - t) * 145.0f));
            int ax = Math.round(ai.x());
            int ay = Math.round(ai.y()) - 18;
            int streak = ai.facingRight() ? -14 : 14;
            g.fill(Math.min(ax, ax + streak), ay - 5, Math.max(ax, ax + streak), ay - 4, (a << 24) | 0x77EEFF);
            g.fill(Math.min(ax, ax + streak / 2), ay + 2, Math.max(ax, ax + streak / 2), ay + 3, (a << 24) | 0xBB77FF);
        }

        // 8. True 3D Yanked Desktop Mobs standing & hopping on Windows Taskbar
        for (DesktopSandboxState.DesktopMob mob : DesktopSandboxState.MOBS) {
            Entity raw = mc.level.getEntity(mob.entityId);
            if (raw instanceof LivingEntity liv) {
                int mobScale = Math.max(22, Math.round(guiH * 0.085f));
                DesktopEntityRenderer.renderDesktopMob(g, liv, mob, mobScale, floorY);
                if (Math.hypot(mob.x - mouseGuiX, (mob.y - 16.0f) - mouseGuiY) < 36.0f) {
                    g.drawCenteredString(mc.font, Component.literal(liv.getDisplayName().getString()),
                            Math.round(mob.x), Math.round(mob.y - guiH * 0.19f), 0xCCFF8899);
                }
            }
        }

        // 9. Remote multiplayer peers in this Shared Desktop Room + Local Player
        int scale = Math.max(28, Math.round(guiH * 0.11f));
        for (ClientSharedDesktopState.RemotePeer peer : ClientSharedDesktopState.getRemotePeers()) {
            float ppx = peer.renderNx * guiW;
            float ppy = peer.renderNy * guiH;
            float peerGround = findNearestSurfaceBelow(ppx, ppy, floorY);
            var rawPeerPlayer = mc.level.getPlayerByUUID(peer.uuid);
            DesktopEntityRenderer.renderRemoteDesktopPlayer(
                    g, rawPeerPlayer, peer.name, ppx, ppy, scale,
                    peer.nvx * guiW, peer.facingRight, peer.flying, peer.slashProgress,
                    Math.max(0.0f, peerGround - ppy)
            );
        }

        // True 3D Animated Side-Profile Desktop Player
        float groundBeneath = findNearestSurfaceBelow(playerX, playerY, floorY);
        DesktopEntityRenderer.renderDesktopPlayer(g, mc.player, playerX, playerY, scale,
                mouseGuiX, mouseGuiY, velX, velY, Math.max(0.0f, groundBeneath - playerY));

        // 10. Hover-Only Portal Crown Label OR Collapsed Portal Pill
        if (DesktopSandboxState.isPortalMode()) {
            float crownAlpha = DesktopSandboxState.portalHoverGlow;
            if (crownAlpha > 0.08f) {
                Component label = Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".desktop_portal_label");
                int lw = Math.max(150, mc.font.width(label) + 16);
                int lx0 = Math.round(DesktopSandboxState.portalX + DesktopSandboxState.wobbleX) - lw / 2;
                int ly0 = Math.max(4, Math.round(DesktopSandboxState.portalBottomY - DesktopSandboxState.portalH + DesktopSandboxState.wobbleY) - 18);
                int bgA = Math.round(crownAlpha * 175.0f);
                int txtA = Math.round(crownAlpha * 245.0f);
                g.fill(lx0, ly0, lx0 + lw, ly0 + 13, (bgA << 24) | 0x070B14);
                g.fill(lx0, ly0, lx0 + lw, ly0 + 1, (txtA << 24) | 0x66EEFF);
                g.drawCenteredString(mc.font, label, lx0 + lw / 2, ly0 + 3, (txtA << 24) | 0xE6FAFF);
            }
        } else if (DesktopSandboxState.isCollapsedMode()) {
            Component pill = Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".mini_collapsed");
            int pw = Math.max(196, mc.font.width(pill) + 20);
            int px0 = (guiW - pw) / 2;
            int py0 = 8;
            g.fill(px0, py0, px0 + pw, py0 + 16, 0x88070B14);
            g.fill(px0, py0, px0 + pw, py0 + 1, 0xAA66EEFF);
            g.drawCenteredString(mc.font, pill, guiW / 2, py0 + 4, 0xFF99EEFF);
        }

        // 11. Sleek Auto-Dimming 9-Slot Desktop Hotbar
        renderDesktopHotbar(g, mc, guiW, floorY, now);

        // 12. Smooth Tapered Slash Ribbons & Real Pixel-Art Concept Knife Cursor
        renderBeamsAndSlashes(g, now);
        DesktopVfxRenderer.drawConceptKnifeCursor(g, mouseGuiX, mouseGuiY,
                DesktopSandboxState.CURSOR_TRAIL, DesktopSandboxState.slashSwingProgress, now);

        // 13. Minimalist Auto-Fading Top Whisper Hint & Room Status Badge
        renderWhisperHint(g, mc, guiW, now);
        renderSharedRoomBadge(g, mc, guiW);
    }

    private static void renderSharedRoomBadge(GuiGraphics g, Minecraft mc, int guiW) {
        if (ClientSharedDesktopState.isVisitingRemote()) {
            String hostName = ClientSharedDesktopState.getCurrentHostName();
            boolean realSnap = ClientSharedDesktopState.isHostSnapshotActive();
            boolean hasTex = ClientSharedDesktopState.hasRenderableRemoteSnapshot();
            String key;
            if (hasTex) {
                key = "hud." + AboveTheMemeMod.MOD_ID + ".desktop_room.visiting_live";
            } else if (realSnap) {
                key = "hud." + AboveTheMemeMod.MOD_ID + ".desktop_room.visiting_syncing";
            } else {
                key = "hud." + AboveTheMemeMod.MOD_ID + ".desktop_room.visiting_layout";
            }
            Component badge = Component.translatable(key, hostName);
            int bw = mc.font.width(badge) + 14;
            int by = DesktopSandboxState.isCollapsedMode() ? 28 : 8;
            g.fill(8, by, 8 + bw, by + 14, 0x99081020);
            g.fill(8, by, 8 + bw, by + 1, hasTex ? 0xDDFFAA44 : 0xDD66EEFF);
            g.drawString(mc.font, badge, 15, by + 3, hasTex ? 0xFFFFDD88 : 0xFFAAEFFF, false);

            if (!realSnap) {
                Component tip = Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".desktop_room.visiting_layout_tip", hostName);
                int tw = mc.font.width(tip) + 16;
                int tx = (guiW - tw) / 2;
                int ty = by + 18;
                g.fill(tx, ty, tx + tw, ty + 14, 0x99081224);
                g.fill(tx, ty, tx + tw, ty + 1, 0xAA66EEFF);
                g.drawCenteredString(mc.font, tip, guiW / 2, ty + 3, 0xFFBBEFFF);
            }
        } else if (ClientSharedDesktopState.getRemoteVisitorCountOnMyDesktop() > 0) {
            int count = ClientSharedDesktopState.getRemoteVisitorCountOnMyDesktop();
            boolean snapOn = ClientSharedDesktopState.isRealDesktopSharingActive();
            Component badge = Component.translatable(
                    "hud." + AboveTheMemeMod.MOD_ID + (snapOn ? ".desktop_room.hosting_live" : ".desktop_room.hosting_layout"),
                    count);
            int bw = mc.font.width(badge) + 14;
            int by = DesktopSandboxState.isCollapsedMode() ? 28 : 8;
            g.fill(8, by, 8 + bw, by + 14, snapOn ? 0xBB2A0810 : 0x99081020);
            g.fill(8, by, 8 + bw, by + 1, snapOn ? 0xFFFF5566 : 0xDD66EEFF);
            g.drawString(mc.font, badge, 15, by + 3, snapOn ? 0xFFFFB8B8 : 0xFFAAEFFF, false);
        }
    }

    private static float findNearestSurfaceBelow(float x, float y, float floorY) {
        float best = floorY;
        for (DesktopWindowScanner.WindowPlatform wp : DesktopSandboxState.APP_PLATFORMS) {
            if (x >= wp.left() && x <= wp.right() && wp.topY() >= y - 4.0f && wp.topY() < best) {
                best = wp.topY();
            }
        }
        for (DesktopSandboxState.DesktopBlock b : DesktopSandboxState.BLOCKS) {
            if (b.kind == DesktopSandboxState.BlockKind.LADDER || b.kind == DesktopSandboxState.BlockKind.WEB) {
                continue;
            }
            if (x >= b.gx - 5 && x <= b.gx + DesktopSandboxState.BLOCK_SIZE + 5
                    && b.gy >= y - 4.0f && b.gy < best) {
                best = b.gy;
            }
        }
        return best;
    }

    private static void renderDesktopHotbar(GuiGraphics g, Minecraft mc, int guiW, int floorY, long now) {
        int slotSize = 18;
        int totalW = 9 * slotSize + 4;
        int hx = (guiW - totalW) / 2;
        int hy = floorY - 23;

        boolean hovered = mouseGuiX >= hx - 8 && mouseGuiX <= hx + totalW + 8 && mouseGuiY >= hy - 12 && mouseGuiY <= floorY;
        boolean recentlyUsed = (now - DesktopSandboxState.lastActiveHudMs) < 4000L;
        float barAlpha = (hovered || recentlyUsed) ? 1.0f : 0.48f;
        int bgA = Math.round(barAlpha * 140.0f);

        g.fill(hx - 1, hy - 1, hx + totalW + 1, hy + slotSize + 2, (bgA << 24) | 0x070A12);
        g.fill(hx, hy - 1, hx + totalW, hy, (Math.round(barAlpha * 110.0f) << 24) | 0x66EEFF);

        int selected = mc.player.getInventory().selected;
        for (int i = 0; i < 9; i++) {
            int sx = hx + 2 + i * slotSize;
            int sy = hy + 1;
            if (i == selected) {
                int selA = Math.round(barAlpha * 245.0f);
                g.fill(sx - 1, sy - 1, sx + slotSize - 1, sy + slotSize - 2, (Math.round(barAlpha * 60.0f) << 24) | 0x55EEFF);
                g.fill(sx - 1, sy + slotSize - 2, sx + slotSize - 1, sy + slotSize - 1, (selA << 24) | 0xFFFFFF);
            }
            ItemStack st = mc.player.getInventory().getItem(i);
            if (!st.isEmpty()) {
                g.renderItem(st, sx, sy);
            }
        }

        if (hovered || recentlyUsed) {
            ItemStack held = mc.player.getMainHandItem();
            String hintKey = "hud.abovethememe.desktop_hint.concept_block";
            if (held.is(Items.ENDER_PEARL)) {
                hintKey = "hud.abovethememe.desktop_hint.ender_pearl";
            } else if (held.is(Items.SNOWBALL) || held.is(Items.EGG) || held.is(Items.ARROW)
                    || held.getItem() instanceof BowItem || held.getItem() instanceof TridentItem) {
                hintKey = "hud.abovethememe.desktop_hint.projectile";
            } else if (held.getItem() instanceof BlockItem bi) {
                if (bi.getBlock() == Blocks.TNT) {
                    hintKey = "hud.abovethememe.desktop_hint.tnt";
                } else if (bi.getBlock() == Blocks.SLIME_BLOCK) {
                    hintKey = "hud.abovethememe.desktop_hint.slime";
                } else {
                    hintKey = "hud.abovethememe.desktop_hint.block";
                }
            }
            g.drawCenteredString(mc.font, Component.translatable(hintKey), guiW / 2, hy - 12, 0xCC99EEFF);
        }
    }

    private static void renderBeamsAndSlashes(GuiGraphics g, long now) {
        Iterator<AttackBeam> it = BEAMS.iterator();
        while (it.hasNext()) {
            AttackBeam beam = it.next();
            long age = now - beam.spawnMs();
            if (age > 280L) {
                BEAMS.remove(beam);
                continue;
            }
            float fade = 1.0f - age / 280.0f;
            int col = beam.explosion() ? 0xFF77EE : 0x66EEFF;
            DesktopVfxRenderer.drawSlashRibbon(g, beam.x0(), beam.y0(), beam.x1(), beam.y1(), fade, col, 4.5f);
        }

        Iterator<DesktopSandboxState.SlashTrail> stIt = DesktopSandboxState.SLASH_TRAILS.iterator();
        while (stIt.hasNext()) {
            DesktopSandboxState.SlashTrail st = stIt.next();
            long age = now - st.spawnMs();
            if (age > 340L) {
                DesktopSandboxState.SLASH_TRAILS.remove(st);
                continue;
            }
            float fade = 1.0f - age / 340.0f;
            DesktopVfxRenderer.drawSlashRibbon(g, st.x0(), st.y0(), st.x1(), st.y1(), fade, st.color() & 0x00FFFFFF, 7.5f);
        }
        if (DesktopSandboxState.slashing) {
            DesktopVfxRenderer.drawSlashRibbon(g, DesktopSandboxState.slashStartX, DesktopSandboxState.slashStartY,
                    DesktopSandboxState.slashEndX, DesktopSandboxState.slashEndY, 1.0f, 0x66EEFF, 6.5f);
        }
    }

    private static void renderWhisperHint(GuiGraphics g, Minecraft mc, int guiW, long now) {
        if (DesktopSandboxState.hudCompact) {
            return;
        }
        boolean recent = (now - DesktopSandboxState.lastActiveHudMs) < 3500L;
        int alpha = recent ? 205 : 70;
        Component whisper = Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".desktop_whisper");
        g.drawCenteredString(mc.font, whisper, guiW / 2, DesktopSandboxState.isCollapsedMode() ? 28 : 8,
                (alpha << 24) | 0xA8EEFF);
    }
}

package com.abovethememe.client.impostor;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.mimicry.IMimicryCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.ImpostorFakeUiPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/**
 * High-craft safe client-only fourth-wall UI layer for MEME-007 OOB-Impostor.
 * Renders textured screen-edge peeking silhouettes, vanilla-styled fake TAB glitch entries,
 * fake chats, and Stage 3-4 peripheral vignette without ever blocking clicks or executing commands.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class ImpostorClientOverlayHandler {

    private static final ResourceLocation PEEK_TEX =
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/gui/impostor_peek.png");

    private static String fakeTabName = "";
    private static long fakeTabExpireMs = 0L;
    private static boolean screenPeekArmed = false;
    private static boolean screenPeekRetreating = false;
    private static boolean screenPeekShown = false;
    private static long screenPeekStartMs = 0L;
    private static long screenPeekRetreatStartMs = 0L;
    private static int screenPeekSide = 0; // 0=left, 1=right
    private static int silentRuleProgress = 0;
    private static long silentRuleUpdateMs = 0L;

    public static void resetAll() {
        fakeTabName = "";
        fakeTabExpireMs = 0L;
        screenPeekArmed = false;
        screenPeekRetreating = false;
        screenPeekShown = false;
        silentRuleProgress = 0;
        silentRuleUpdateMs = 0L;
    }

    public static void handlePacket(ImpostorFakeUiPacket pkt) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        switch (pkt.kind()) {
            case CLEAR_ALL -> resetAll();
            case FAKE_JOIN_LEFT -> {
                if (mc.gui != null) {
                    String key = pkt.valueInt() == 1 ? "multiplayer.player.joined" : "multiplayer.player.left";
                    mc.gui.getChat().addMessage(Component.translatable(key, pkt.actorName()).withStyle(ChatFormatting.YELLOW));
                }
            }
            case FAKE_CHAT -> {
                if (mc.gui != null && !pkt.message().isEmpty()) {
                    if (pkt.actorName().isEmpty()) {
                        mc.gui.getChat().addMessage(Component.literal(pkt.message())
                                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                    } else {
                        mc.gui.getChat().addMessage(Component.literal("<" + pkt.actorName() + "> " + pkt.message()));
                    }
                }
            }
            case FAKE_TAB_ENTRY -> {
                fakeTabName = pkt.actorName().isEmpty() ? "Player" : pkt.actorName();
                fakeTabExpireMs = now + 24000L;
            }
            case SCREEN_PEEK_PULSE -> {
                screenPeekArmed = true;
                screenPeekRetreating = false;
                screenPeekShown = false;
                screenPeekStartMs = now;
                screenPeekSide = (int) (now % 2L);
            }
            case SILENT_RULE_PROGRESS -> {
                silentRuleProgress = Mth.clamp(pkt.valueInt(), 0, 100);
                silentRuleUpdateMs = now;
            }
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        resetAll();
    }

    @SubscribeEvent
    public static void onScreenClose(ScreenEvent.Closing event) {
        screenPeekArmed = false;
        screenPeekRetreating = false;
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!screenPeekArmed || !(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (!screenPeekShown) {
            if (now - screenPeekStartMs > 15000L) {
                screenPeekArmed = false;
                return;
            }
            screenPeekStartMs = now;
            screenPeekShown = true;
        }
        int w = event.getScreen().width;
        int h = event.getScreen().height;

        float t;
        if (screenPeekRetreating) {
            float elapsed = (now - screenPeekRetreatStartMs) / 150.0f;
            if (elapsed >= 1.0f) {
                screenPeekArmed = false;
                screenPeekRetreating = false;
                return;
            }
            t = 1.0f - elapsed * elapsed;
        } else {
            float raw = Mth.clamp((now - screenPeekStartMs) / 650.0f, 0.0f, 1.0f);
            t = 1.0f - (1.0f - raw) * (1.0f - raw);
            int headX = screenPeekSide == 0 ? (int) (36 * t) : w - (int) (36 * t);
            int headY = h / 2 - 20;
            if (Math.abs(event.getMouseX() - headX) < 56 && Math.abs(event.getMouseY() - headY) < 62) {
                screenPeekRetreating = true;
                screenPeekRetreatStartMs = now;
                if (mc.player != null) {
                    mc.player.playSound(SoundEvents.AZALEA_LEAVES_STEP, 0.35f, 0.55f);
                }
            }
        }

        int drawW = 48;
        int drawH = 72;
        float bob = (float) (Math.sin(now * 0.003) * 2.5);
        int slidePx = (int) (drawW * t);
        int topY = (int) (h / 2.0f - 48 + bob);

        GuiGraphics gg = event.getGuiGraphics();
        RenderSystem.enableBlend();
        gg.pose().pushPose();
        try {
            gg.pose().translate(0.0f, 0.0f, 450.0f);
            if (screenPeekSide == 0) {
                int x = -drawW + slidePx;
                gg.blit(PEEK_TEX, x, topY, drawW, drawH, 0.0f, 0.0f, 64, 96, 64, 96);
            } else {
                // Mirror UVs horizontally without negative scale so OpenGL backface culling does not hide it
                gg.blit(PEEK_TEX, w - slidePx, topY, drawW, drawH, 64.0f, 0.0f, -64, 96, 64, 96);
            }
        } finally {
            gg.pose().popPose();
        }
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiLayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics gg = event.getGuiGraphics();
        int w = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int h = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        long now = System.currentTimeMillis();

        if (VanillaGuiLayers.TAB_LIST.equals(event.getName())) {
            // Fake TAB injection entry styled seamlessly like a vanilla player list row
            if (!fakeTabName.isEmpty() && now < fakeTabExpireMs && mc.options.keyPlayerList.isDown()) {
                int boxW = 152;
                int x0 = (w - boxW) / 2;
                int onlineCount = mc.getConnection() != null ? mc.getConnection().getListedOnlinePlayers().size() : 1;
                int y0 = 12 + Math.min(20, onlineCount) * 9;
                int jitterX = ((now / 120L) % 21 == 0) ? 1 : 0;
                gg.fill(x0 - 1, y0 - 1, x0 + boxW + 1, y0 + 13, 0xCC000000);
                gg.fill(x0, y0, x0 + boxW, y0 + 12, 0xBB24242A);
                // Muted vanilla-like player skin icon silhouette
                gg.fill(x0 + 2, y0 + 2, x0 + 10, y0 + 10, 0xFF7B5B4A);
                gg.fill(x0 + 2, y0 + 2, x0 + 10, y0 + 5, 0xFF3E2920);
                gg.fill(x0 + 3, y0 + 6, x0 + 5, y0 + 7, 0xFF28201E);
                gg.fill(x0 + 7, y0 + 6, x0 + 9, y0 + 7, 0xFF28201E);
                gg.drawString(mc.font, fakeTabName, x0 + 13 + jitterX, y0 + 2, 0xFFE8E8EE);

                // Realistic green ping bars (5 bars, occasionally dipping to 4 bars)
                int bars = ((now / 700L) % 7 == 0) ? 4 : 5;
                int barCol = 0xFF55FF55;
                for (int b = 0; b < 5; b++) {
                    int bx = x0 + boxW - 13 + b * 2;
                    int bh = 2 + b;
                    gg.fill(bx, y0 + 10 - bh, bx + 1, y0 + 10, b < bars ? barCol : 0xFF45454A);
                }
            }
            return;
        }
        if (!VanillaGuiLayers.HOTBAR.equals(event.getName())) {
            return;
        }

        // Silent Rule-Horror progress bar
        if (silentRuleProgress > 0 && now - silentRuleUpdateMs < 4000L) {
            String line = "✦ [MEME-007 守则收敛] 不回头 · 不动手 · 不回应 — " + silentRuleProgress + "%";
            gg.drawCenteredString(mc.font, Component.literal(line), w / 2, 24, 0x66EEFF);
            int bw = 160;
            int bx = (w - bw) / 2;
            gg.fill(bx, 35, bx + bw, 38, 0x88101820);
            gg.fill(bx, 35, bx + (bw * silentRuleProgress / 100), 38, 0xFF66EEFF);
        }

        // Pulsing crimson horror vignette only when looking directly at a viscerally ruptured/exposed Impostor (or Stage 3-4 assimilation)
        float horrorIntensity = 0.0f;
        if (mc.level != null) {
            Vec3 playerEye = mc.player.getEyePosition();
            Vec3 playerLook = mc.player.getLookAngle().normalize();
            for (ImpostorEntity imp : mc.level.getEntitiesOfClass(
                    ImpostorEntity.class, mc.player.getBoundingBox().inflate(10.0))) {
                if (!imp.isViscerallyRuptured()) {
                    continue;
                }
                Vec3 toImp = imp.getEyePosition().subtract(playerEye);
                if (toImp.lengthSqr() > 1e-4
                        && playerLook.dot(toImp.normalize()) > 0.45
                        && mc.player.hasLineOfSight(imp)) {
                    double d = Math.sqrt(imp.distanceToSqr(mc.player));
                    float local = Mth.clamp((float) ((10.0 - d) / 7.5), 0.0f, 1.0f);
                    if (imp.isExposed()) {
                        local = Math.min(1.0f, local * 1.15f);
                    }
                    horrorIntensity = Math.max(horrorIntensity, local);
                }
            }
        }
        IMimicryCapability cap = MimicryCapabilityProvider.get(mc.player).orElse(null);
        if (cap != null && cap.isAfflicted() && cap.getStage() >= 3) {
            horrorIntensity = Math.max(horrorIntensity, cap.getStage() >= 4 ? 0.85f : 0.45f);
        }
        if (horrorIntensity > 0.05f) {
            float hbT = ((now % 1150L) / 1150.0f);
            float d1 = (hbT - 0.14f) * 14.0f;
            float d2 = (hbT - 0.32f) * 14.0f;
            float pulse = 0.65f + 0.35f * (float) (Math.exp(-(d1 * d1)) + 0.65 * Math.exp(-(d2 * d2)));
            int maxAlpha = Mth.clamp((int) (0x7A * horrorIntensity * pulse), 8, 0x7A);
            int[] bandWidths = {36, 24, 14, 7};
            float[] bandWeights = {0.25f, 0.45f, 0.72f, 1.0f};
            for (int i = 0; i < bandWidths.length; i++) {
                int band = bandWidths[i];
                int a = Mth.clamp((int) (maxAlpha * bandWeights[i]), 4, 0x7A);
                int col = (a << 24) | 0x3C0307;
                gg.fill(0, 0, w, band, col);
                gg.fill(0, h - band, w, h, col);
                gg.fill(0, band, band, h - band, col);
                gg.fill(w - band, band, w, h - band, col);
            }
            if (horrorIntensity > 0.55f) {
                int dripAlpha = Mth.clamp((int) (0x90 * (horrorIntensity - 0.45f) / 0.55f), 20, 0x90);
                int dripCol = (dripAlpha << 24) | 0x52050A;
                float[] xsFrac = {0.07f, 0.19f, 0.34f, 0.63f, 0.81f, 0.93f};
                for (int i = 0; i < xsFrac.length; i++) {
                    float cyc = ((now * 0.00018f + i * 0.23f) % 1.0f);
                    int dx = (int) (w * xsFrac[i]);
                    int len = (int) (10 + cyc * 34);
                    gg.fill(dx, 0, dx + 2, len, dripCol);
                    gg.fill(dx, len, dx + 3, len + 3, (Math.min(255, dripAlpha + 24) << 24) | 0x6A070D);
                }
            }
        }
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.ConceptActionPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SeverDeathPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class DeathScreenSlashHandler {
    private static boolean dragging = false;
    private static double startX, startY, endX, endY;
    private static long flashStartMs = 0L;
    private static volatile boolean hasKnifeForDeath = false;

    public static void setHasKnifeForDeath(boolean available) {
        hasKnifeForDeath = available;
    }

    @SubscribeEvent
    public static void onClientLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        dragging = false;
        startX = 0.0;
        startY = 0.0;
        endX = 0.0;
        endY = 0.0;
        flashStartMs = 0L;
        hasKnifeForDeath = false;
    }

    @SubscribeEvent
    public static void onClientPlayerClone(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone event) {
        dragging = false;
        flashStartMs = 0L;
        hasKnifeForDeath = false;
    }

    @SubscribeEvent
    public static void onClientLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide) {
            return;
        }
        if (player.getMainHandItem().getItem() instanceof AuthorBrushItem
                && !ConceptBladeAttachment.isAttached(player.getMainHandItem())) {
            ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.LEFT_SWEEP, 0, "", ""));
            return;
        }
        if (ConceptKnifeDispatcher.isUsingConceptKnife(player)) {
            ModNetwork.sendToServer(new ConceptActionPacket(ConceptActionPacket.Action.LEFT_AIR));
        }
    }

    @SubscribeEvent
    public static void onClientRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        Player player = event.getEntity();
        if (player.level().isClientSide && ConceptKnifeDispatcher.isUsingConceptKnife(player)
                && !(player.getMainHandItem().getItem() instanceof com.abovethememe.item.ConceptKnifeItem)
                && !ConceptBladeAttachment.isAttached(player.getMainHandItem())) {
            ModNetwork.sendToServer(new ConceptActionPacket(ConceptActionPacket.Action.RIGHT_AIR));
        }
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof DeathScreen screen) || event.getButton() != 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (AuthorBrushItem.hasAuthorBrushInInventory(mc.player) || AuthorBrushClientCache.hasBrushForDeath()) {
            int midX = screen.width / 2;
            int btnW = 196, btnH = 20;
            int bx = midX - btnW / 2, by = screen.height / 4 + 122;
            if (event.getMouseX() >= bx && event.getMouseX() <= bx + btnW
                    && event.getMouseY() >= by && event.getMouseY() <= by + btnH) {
                ModNetwork.sendToServer(new AuthorBrushActionPacket(
                        AuthorBrushActionPacket.Action.REWRITE_DEATH_REVIVE, 0, "", ""));
                event.setCanceled(true);
                return;
            }
        }
        if (!ConceptKnifeDispatcher.hasDeathBladeInInventory(mc.player) && !hasKnifeForDeath) {
            return;
        }
        dragging = true;
        startX = event.getMouseX();
        startY = event.getMouseY();
        endX = startX;
        endY = startY;
    }

    @SubscribeEvent
    public static void onMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (!(event.getScreen() instanceof DeathScreen) || !dragging) {
            return;
        }
        endX = event.getMouseX();
        endY = event.getMouseY();
    }

    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (!(event.getScreen() instanceof DeathScreen) || !dragging || event.getButton() != 0) {
            return;
        }
        dragging = false;
        endX = event.getMouseX();
        endY = event.getMouseY();

        double dist = Math.hypot(endX - startX, endY - startY);
        int midX = event.getScreen().width / 2;
        boolean crossesTitle = Math.min(startX, endX) <= midX + 95 && Math.max(startX, endX) >= midX - 95
                && Math.min(startY, endY) <= 106 && Math.max(startY, endY) >= 28;

        if (dist >= 36.0 && crossesTitle) {
            flashStartMs = System.currentTimeMillis();
            ModNetwork.sendToServer(new SeverDeathPacket());
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof DeathScreen screen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        long now = System.currentTimeMillis();
        int midX = screen.width / 2;

        if (AuthorBrushItem.hasAuthorBrushInInventory(mc.player) || AuthorBrushClientCache.hasBrushForDeath()) {
            // Animated vermilion brush redaction stroke across death cause text
            float sweep = Math.min(1.0f, ((now % 2400L) / 900.0f));
            int strikeX0 = midX - 96;
            int strikeX1 = strikeX0 + Math.round(192 * sweep);
            if (strikeX1 > strikeX0) {
                g.fill(strikeX0, 95, strikeX1, 98, 0xDDA82E26);
                g.fill(strikeX0, 96, strikeX1, 97, 0xFFFF6655);
            }
            g.fill(midX + 86, 86, midX + 104, 102, 0xAA9C221A);
            g.drawCenteredString(mc.font, "驳", midX + 95, 90, 0xFFF5ECD8);

            int btnW = 196, btnH = 20;
            int bx = midX - btnW / 2, by = screen.height / 4 + 122;
            boolean hov = event.getMouseX() >= bx && event.getMouseX() <= bx + btnW
                    && event.getMouseY() >= by && event.getMouseY() <= by + btnH;
            g.fill(bx - 1, by - 1, bx + btnW + 1, by + btnH + 1, 0xEE14110F);
            g.fillGradient(bx, by, bx + btnW, by + btnH, hov ? 0xFFF5EBD6 : 0xFFECE1CA, 0xFFDFD0B2);
            g.fill(bx + 2, by + 2, bx + btnW - 2, by + 3, 0xFFA82E26);
            g.fill(bx + 2, by + btnH - 3, bx + btnW - 2, by + btnH - 2, 0xFFA82E26);
            g.fill(bx + 2, by + 2, bx + 3, by + btnH - 2, 0xFFA82E26);
            g.fill(bx + btnW - 3, by + 2, bx + btnW - 2, by + btnH - 2, 0xFFA82E26);
            Component btnTxt = Component.translatable("gui." + AboveTheMemeMod.MOD_ID + ".death_screen.author_revive");
            g.drawCenteredString(mc.font, btnTxt, midX, by + 6, 0xFFA82E26);
        }

        if (!ConceptKnifeDispatcher.hasDeathBladeInInventory(mc.player) && !hasKnifeForDeath) {
            return;
        }

        // Sleek dark-glass top banner
        Component hint = Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".death_screen.slash_hint");
        int bw = Math.min(screen.width - 20, mc.font.width(hint) + 26);
        int bx = midX - bw / 2;
        int by = 8;
        g.fill(bx, by, bx + bw, by + 20, 0xD80A0D16);
        g.fill(bx, by, bx + bw, by + 1, 0xFF66EEFF);
        g.fill(bx, by + 19, bx + bw, by + 20, 0xFFCC55FF);
        g.fill(bx, by, bx + 2, by + 20, 0xFF66EEFF);
        g.fill(bx + bw - 2, by, bx + bw, by + 20, 0xFFCC55FF);
        g.drawCenteredString(mc.font, hint, midX, by + 6, 0xFFAAFFFF);

        // Animated dashed cut guide across the "You Died!" title
        int dashOffset = (int) ((now / 45L) % 16L);
        for (int dx = -88 + dashOffset; dx < 84; dx += 16) {
            g.fill(midX + dx, 68, midX + dx + 8, 70, 0x6677EEFF);
        }

        // Tapered multi-layer glowing katana stroke
        if (dragging || (now - flashStartMs < 350L)) {
            int steps = 42;
            float fade = dragging ? 1.0f : Math.max(0.0f, 1.0f - (now - flashStartMs) / 350.0f);
            for (int i = 0; i <= steps; i++) {
                double u = i / (double) steps;
                int px = (int) Mth.lerp(u, startX, endX);
                int py = (int) Mth.lerp(u, startY, endY);
                float taper = Mth.sin((float) (u * Math.PI));
                int outerR = Math.max(1, Math.round(5.0f * taper));
                int coreR = Math.max(1, Math.round(2.0f * taper));
                int glowCol = (Math.round(fade * 140) << 24) | 0xBB55FF;
                int midCol = (Math.round(fade * 210) << 24) | 0x66EEFF;
                int coreCol = (Math.round(fade * 255) << 24) | 0xFFFFFF;
                g.fill(px - outerR, py - outerR, px + outerR, py + outerR, glowCol);
                g.fill(px - outerR + 1, py - outerR + 1, px + outerR - 1, py + outerR - 1, midCol);
                g.fill(px - coreR, py - coreR, px + coreR, py + coreR, coreCol);
            }
        }
    }
}

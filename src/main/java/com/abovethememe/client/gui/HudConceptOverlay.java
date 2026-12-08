package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-only overlay for #14 HUD / Mode / Inventory physicalization:
 * hides severed Hunger/Air/XP/Hotbar overlays, renders void locks & mode warnings, and skips severed slots.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class HudConceptOverlay {

    private HudConceptOverlay() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(mc.player).orElse(null);
        if (cap == null) {
            return;
        }
        if (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)) {
            mc.player.noPhysics = true;
            mc.player.setDeltaMovement(Vec3.ZERO);
        }
        if (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL)) {
            return;
        }
        int sel = mc.player.getInventory().selected;
        if (HudConceptHandler.isSlotSevered(cap, sel)) {
            for (int off = 1; off < 9; off++) {
                int cand = (sel + off) % 9;
                if (!HudConceptHandler.isSlotSevered(cap, cand)) {
                    mc.player.getInventory().selected = cand;
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGuiOverlayPre(RenderGuiOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(mc.player).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) {
            return;
        }
        if (event.getOverlay() == VanillaGuiOverlay.FOOD_LEVEL.type()
                && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HUNGER)) {
            event.setCanceled(true);
        } else if (event.getOverlay() == VanillaGuiOverlay.AIR_LEVEL.type()
                && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_AIR)) {
            event.setCanceled(true);
        } else if (event.getOverlay() == VanillaGuiOverlay.EXPERIENCE_BAR.type()
                && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_XP)) {
            event.setCanceled(true);
        } else if (event.getOverlay() == VanillaGuiOverlay.HOTBAR.type()
                && (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL)
                || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK))) {
            event.setCanceled(true);
        } else if (event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type()
                && cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && PlayerBlockCaptivityManager.isPlayerBlockified(mc.player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (PlayerBlockCaptivityManager.isPlayerBlockified(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderGuiOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(mc.player).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) {
            return;
        }
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int cy = sh - 19;
        GuiGraphics g = event.getGuiGraphics();

        if (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)) {
            int t = 6;
            int borderColor = 0xAA3B3F46;
            int lineColor = 0xEE8FA3B8;
            g.fill(0, 0, sw, t, borderColor);
            g.fill(0, sh - t, sw, sh, borderColor);
            g.fill(0, t, t, sh - t, borderColor);
            g.fill(sw - t, t, sw, sh - t, borderColor);
            g.fill(t, t, sw - t, t + 1, lineColor);
            g.fill(t, sh - t - 1, sw - t, sh - t, lineColor);
            g.fill(t, t, t + 1, sh - t, lineColor);
            g.fill(sw - t - 1, t, sw - t, sh - t, lineColor);

            String blockBadge = "⛏ [方块化态] 你已被挖成实体方块 · 长按 [Shift] 从内部震碎挣脱";
            int bbw = mc.font.width(blockBadge) + 18;
            int bbx = cx - bbw / 2;
            g.fill(bbx, 8, bbx + bbw, 22, 0xCC121418);
            g.fill(bbx, 8, bbx + bbw, 9, 0xEE7BE8FF);
            g.fill(bbx, 21, bbx + bbw, 22, 0xEE7BE8FF);
            g.drawCenteredString(mc.font, blockBadge, cx, 11, 0xFFD0F4FF);
        }

        if (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE)) {
            String badge = "⚠ [无模式态] 游戏模式已被概念刀剥离 (冒险封锁)";
            int bw = mc.font.width(badge) + 18;
            int bx = cx - bw / 2;
            g.fill(bx, 24, bx + bw, 38, 0xCC160820);
            g.fill(bx, 24, bx + bw, 25, 0xEEFF55BB);
            g.fill(bx, 37, bx + bw, 38, 0xEE66EEFF);
            g.drawCenteredString(mc.font, badge, cx, 27, 0xFFFF99DD);
        }

        if (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL)) {
            int x0 = cx - 91, x1 = cx + 91, y0 = sh - 22, y1 = sh;
            g.fill(x0, y0, x1, y1, 0xD00B0512);
            g.fill(x0, y0, x1, y0 + 1, 0xEEBB55FF);
            g.fill(x0, y1 - 1, x1, y1, 0xEE66EEFF);
            g.drawCenteredString(mc.font, "✦ [整条快捷物品栏已切离 · 副手右键缝回]", cx, sh - 15, 0xFFCC99FF);
            return;
        }

        for (int slot = 0; slot < 9; slot++) {
            if (HudConceptHandler.isSlotSevered(cap, slot)) {
                int sx = cx - 90 + slot * 20 + 2;
                int sy = cy;
                g.fill(sx, sy, sx + 16, sy + 16, 0xCC120618);
                g.fill(sx, sy, sx + 16, sy + 1, 0xEECC66FF);
                g.fill(sx, sy + 15, sx + 16, sy + 16, 0xEECC66FF);
                for (int k = 0; k < 14; k++) {
                    g.fill(sx + 1 + k, sy + 1 + k, sx + 2 + k, sy + 2 + k, 0xFFFF4466);
                    g.fill(sx + 14 - k, sy + 1 + k, sx + 15 - k, sy + 2 + k, 0xFF55EEFF);
                }
            }
        }
    }
}

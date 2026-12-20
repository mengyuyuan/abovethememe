package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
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
        if (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)
                || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID)) {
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
    public static void onPlayerTickClient(TickEvent.PlayerTickEvent event) {
        if (!event.player.level().isClientSide) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (event.player != mc.player) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(event.player).orElse(null);
        if (cap != null && (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)
                || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID))) {
            event.player.noPhysics = true;
            event.player.setDeltaMovement(Vec3.ZERO);
        }
    }

    @SubscribeEvent
    public static void onRenderGuiOverlayPre(RenderGuiOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        // Suspend drawing only. The chat history and action-bar timers stay intact.
        if (TraitSeverScreen.readingWorld() && (event.getOverlay() == VanillaGuiOverlay.RECORD_OVERLAY.type()
                || event.getOverlay() == VanillaGuiOverlay.CHAT_PANEL.type()
                || event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type())) {
            event.setCanceled(true);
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
                || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)
                || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID))) {
            event.setCanceled(true);
        } else if (event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type()
                && (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)
                || cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && (PlayerBlockCaptivityManager.isPlayerCaptive(mc.player)
                || SeveredCapabilityProvider.get(mc.player).map(LivingLiquefactionHandler::isActivelyLiquefied).orElse(false))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (PlayerBlockCaptivityManager.isPlayerCaptive(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        AnomalyHud.draw(event.getGuiGraphics());
        if (mc.player == null || mc.options.hideGui || mc.screen != null || mc.player.isSpectator() || !ConceptSight.canSee(mc.player)) {
            return;
        }
        com.abovethememe.client.slice.SteamMist.inspect(mc,event.getGuiGraphics());
        ISeveredCapability cap = SeveredCapabilityProvider.get(mc.player).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) {
            return;
        }
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int cy = sh - 19;
        GuiGraphics g = event.getGuiGraphics();

        if (!AnomalyHud.full()) {
            boolean bucket = cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID);
            boolean block = cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK);
            boolean locked = cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_CAPTIVE_LOCKED);
            if ((bucket || block) && AnomalyHud.Hint.CAPTIVE.show(bucket ? 1 : locked ? 2 : 3)) {
                AnomalyHud.hint(g, bucket ? "桶沿在晃  ·  等待被倒出" : locked ? "你正被人携带" :
                        "按住 " + mc.options.keyShift.getTranslatedKeyMessage().getString() + "  震碎外壳", 13, 0xd8ebef, AnomalyHud.Hint.CAPTIVE.opacity());
            }
        } else if (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID)) {
            boolean isLava = LivingLiquefactionHandler.getLiquidForm(cap) == LivingLiquefactionHandler.LIQUID_LAVA;
            int t = 6;
            int borderColor = isLava ? 0xAA6A2508 : 0xAA0C4B68;
            int lineColor = isLava ? 0xEEFF9A33 : 0xEE5CE1FF;
            g.fill(0, 0, sw, t, borderColor);
            g.fill(0, sh - t, sw, sh, borderColor);
            g.fill(0, t, t, sh - t, borderColor);
            g.fill(sw - t, t, sw, sh - t, borderColor);
            g.fill(t, t, sw - t, t + 1, lineColor);
            g.fill(t, sh - t - 1, sw - t, sh - t, lineColor);
            g.fill(t, t, t + 1, sh - t, lineColor);
            g.fill(sw - t - 1, t, sw - t, sh - t, lineColor);

            String bucketBadge = "🪣 [桶装液态] 你已被其他玩家用桶装走 · 无法自行挣脱，等待被倒出";
            int bbw = mc.font.width(bucketBadge) + 18;
            int bbx = cx - bbw / 2;
            g.fill(bbx, 8, bbx + bbw, 22, isLava ? 0xCC241008 : 0xCC0A1B24);
            g.fill(bbx, 8, bbx + bbw, 9, lineColor);
            g.fill(bbx, 21, bbx + bbw, 22, lineColor);
            g.drawCenteredString(mc.font, bucketBadge, cx, 11, isLava ? 0xFFFFD8A8 : 0xFFD0F8FF);
        } else if (cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK)) {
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

            boolean locked = cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_CAPTIVE_LOCKED);
            String blockBadge = locked
                    ? "⛏ [方块化态] 正被其他玩家拿在手里/背包中 · 无法自行挣脱"
                    : "⛏ [方块化态] 你已被挖成实体方块 · 长按 [Shift] 从内部震碎挣脱";
            int bbw = mc.font.width(blockBadge) + 18;
            int bbx = cx - bbw / 2;
            g.fill(bbx, 8, bbx + bbw, 22, 0xCC121418);
            g.fill(bbx, 8, bbx + bbw, 9, locked ? 0xEEFFCC55 : 0xEE7BE8FF);
            g.fill(bbx, 21, bbx + bbw, 22, locked ? 0xEEFFCC55 : 0xEE7BE8FF);
            g.drawCenteredString(mc.font, blockBadge, cx, 11, locked ? 0xFFFFE599 : 0xFFD0F4FF);
        }

        if (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE) && AnomalyHud.Hint.MODE.show(1)) {
            if (!AnomalyHud.full()) {
                AnomalyHud.hint(g,"游戏模式已切下   ·   贴回核心恢复",29,0xe6d9f4,AnomalyHud.Hint.MODE.opacity());
            } else {
                String badge = "✦ 游戏模式已切下 · 贴回核心可恢复";
                int bw = mc.font.width(badge) + 18;
                int bx = cx - bw / 2;
                g.fill(bx, 24, bx + bw, 38, 0xCC160820);
                g.fill(bx, 24, bx + bw, 25, 0xEEFF55BB);
                g.fill(bx, 37, bx + bw, 38, 0xEE66EEFF);
                g.drawCenteredString(mc.font, badge, cx, 27, 0xFFFF99DD);
            }
        }

        if (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL)) {
            int x0 = cx - 91, x1 = cx + 91, y0 = sh - 22, y1 = sh;
            g.fill(x0, y0, x1, y1, 0xD00B0512);
            g.fill(x0, y0, x1, y0 + 1, 0xEEBB55FF);
            g.fill(x0, y1 - 1, x1, y1, 0xEE66EEFF);
            if (AnomalyHud.Hint.HOTBAR.show(1))
                g.drawCenteredString(mc.font, "快捷栏已切离   ·   副手右键缝回", cx, sh - 15, 0xFFCC99FF);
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

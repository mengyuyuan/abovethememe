package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.client.ConceptBladeClientHandler;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


/**
 * Renders top-center narrator subtitle ribbon for multi-act stories,
 * ink-wash edge vignette when Narrative Tension >= 75,
 * and unobtrusive brush controls alongside the nearby narrative.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class StorySubtitleOverlay {

    private StorySubtitleOverlay() {
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())
                || DesktopWalkController.isActive() || DesktopTearPass.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui
                || !com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(mc.player)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        if (mc.screen == null) {
            StoryProofScreen.aimInk(g, sw, sh);
            InkEcho.draw(g, sw, sh);
        }

        // 0. Context-aware held quick-reference HUD when Author's Brush owns active keybindings
        if (mc.screen == null && ConceptBladeClientHandler.resolveActiveAnomaly(mc.player)
                == ConceptBladeClientHandler.ActiveAnomaly.AUTHOR_BRUSH) {
            ItemStack main = mc.player.getMainHandItem();
            ItemStack off = mc.player.getOffhandItem();
            boolean mainBrush = main.getItem() instanceof AuthorBrushItem;
            ItemStack brush = mainBrush ? main : off;
            ItemStack other = mainBrush ? off : main;
            if (brush.getItem() instanceof AuthorBrushItem) {
                WorldWriting.draw(g, sw, sh);
                renderHeldBrushQuickHud(mc, g, sw, brush, other);
            }
        }

        // 1. High Narrative Tension ink-wash edge vignette (>= 75)
        int tension = AuthorBrushClientCache.getTension();
        if (tension >= 75) {
            float pulse = 0.5f + 0.5f * Mth.sin(System.currentTimeMillis() * 0.004f);
            int alpha = Math.round(((tension - 75) / 25.0f) * (70 + 35 * pulse));
            int col = (alpha << 24) | 0x0A0808;
            int band = 14;
            g.fillGradient(0, 0, sw, band, col, 0x00000000);
            g.fillGradient(0, sh - band, sw, sh, 0x00000000, col);
        }

        // 2. Active Story Act Narrator Ribbon
        long now = System.currentTimeMillis();
        long expire = AuthorBrushClientCache.getSubtitleExpireMs();
        String sub = AuthorBrushClientCache.getActiveSubtitle();
        if (sub.isEmpty() || now >= expire) {
            return;
        }
        long elapsed = Math.max(0L, now - AuthorBrushClientCache.getSubtitleStartMs());
        int visibleChars = Math.min(sub.length(), Math.max(1, (int) (elapsed / 32L) + 2));
        String shown = "「" + sub.substring(0, visibleChars) + "」";

        long rem = expire - now;
        float alphaF = rem < 350L ? (rem / 350.0f) : Math.min(1.0f, elapsed / 180.0f);
        int bgAlpha = Math.round(alphaF * 224) << 24;
        int fgAlpha = Math.round(alphaF * 255) << 24;

        int tw = mc.font.width(shown);
        int pw = Math.min(sw - 32, Math.max(168, tw + 52));
        int px = (sw - pw) / 2;
        int py = 12;
        int ph = 24;

        g.fill(px, py, px + pw, py + ph, bgAlpha | 0x0F0E0D);
        AuthorUiStyle.drawBorder(g, px, py, px + pw, py + ph, fgAlpha | 0xC9A853);
        AuthorUiStyle.drawCornerAccents(g, px, py, px + pw, py + ph, 6, fgAlpha | 0xC83A30);

        g.fill(px + 6, py + 5, px + 20, py + 19, fgAlpha | 0xC83A30);
        g.drawString(mc.font, "墨", px + 9, py + 8, fgAlpha | 0xFFF6E6, false);
        g.drawCenteredString(mc.font, shown, sw / 2 + 6, py + 8, fgAlpha | 0xEAE4D7);
    }

    private static void renderHeldBrushQuickHud(Minecraft mc, GuiGraphics g, int sw,
                                                ItemStack brushStack, ItemStack otherHandStack) {
        InkHeadings.warm();
        AuthorCalligraphySpell activeSpell = AuthorCalligraphySpell.getSelected(brushStack);
        int tension = AuthorBrushClientCache.getTension();
        int cd = AuthorBrushClientCache.getCooldownSeconds();
        String cycle = ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        String read = ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        String aim = ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
        String undo = ClientSetup.KEY_TIME_CUT.getTranslatedKeyMessage().getString();
        boolean shift = mc.player.isShiftKeyDown();
        String status = "张力 " + tension + (cd > 0 ? "   冷却 " + cd + "s" : "/100");
        String title = activeSpell.glyph() + "  " + activeSpell.title();
        String keys = "右键落笔   " + cycle + " 换字   " + read + " 原文   " + aim + " 改写";
        if (shift) {
            LivingEntity target = EntityUtils.unwrapLiving(mc.crosshairPickEntity);
            String action = "对空读原文";
            if (target != null && target != mc.player && target.isAlive()) {
                action = "改写" + target.getDisplayName().getString();
            } else if (otherHandStack.getItem() instanceof JsonTraitPaperItem) {
                action = "立下法则区";
            } else if (!otherHandStack.isEmpty() && !(otherHandStack.getItem() instanceof AuthorBrushItem)) {
                action = "批注" + otherHandStack.getHoverName().getString();
            }
            keys = "右键" + action + "   " + undo + " 撤地形   " + aim + " 涂掉";
        }
        var c = new ThreadCanvas(g, mc.font, ThreadCanvas.clock() % 600000);
        float guide=AnomalyHud.Hint.BRUSH.strength(31*title.hashCode()+keys.hashCode());
        int len = Math.min(sw-22, Math.max(Math.round(mc.font.width(keys)*guide), mc.font.width(title)+mc.font.width(status)+16));
        InkArt.veil(c,12+len*.38f,14+6*guide,len*.93f,18+11*guide,InkArt.BLACK,.68f);
        InkArt.brush(c,8,10,7,18+14*guide,1.6f,InkArt.GOLDLIGHT,.9f);
        c.text(title,14,10,InkArt.PALE,1);
        c.text(status,mc.font.width(title)+30,10,tension>74 ? InkArt.RED : InkArt.GOLDLIGHT,.94f);
        if(guide>0) c.text(c.fit(keys,sw-23),14,24,InkArt.WORD,.9f*guide);
        c.submit();
    }
}

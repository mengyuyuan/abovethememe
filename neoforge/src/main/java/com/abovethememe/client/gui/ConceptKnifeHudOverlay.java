package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.ConceptBladeClientHandler;
import com.abovethememe.client.desktop.ClientSharedDesktopState;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Map;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class ConceptKnifeHudOverlay {

    @SubscribeEvent
    public static void hideFixedReticle(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)
                && (com.abovethememe.client.dayun.SurfaceCursor.replacesReticle()
                    || Minecraft.getInstance().screen instanceof TraitSeverScreen view && view.weaving())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiLayerEvent.Post event) {
        if (com.abovethememe.photo.Viewer.lost()) return;
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)
                || DesktopWalkController.isActive()
                || DesktopTearPass.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || mc.screen != null) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        int sw = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int sh = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int nextRightY = 10;
        boolean canInspect = ConceptSight.canSee(player);
        PaperThreads.world(g,sw,sh,canInspect);
        boolean full = AnomalyHud.full();

        // 0. First-person self-mining block crack vignette when player is being mined into a block
        ISeveredCapability selfMineCap = SeveredCapabilityProvider.get(player).orElse(null);
        if (ClientConfig.hudStyle() == 3 && selfMineCap != null && selfMineCap.getEntityMineProgress() > 0.01f) {
            float selfProg = selfMineCap.getEntityMineProgress();
            int stage = Mth.clamp((int) (selfProg * 10.0f), 0, 9);
            ResourceLocation crackTex = ResourceLocation.tryBuild("minecraft", "textures/block/destroy_stage_" + stage + ".png");
            if (crackTex != null) {
                float alpha = Mth.clamp(0.25f + selfProg * 0.55f, 0.0f, 0.85f);
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
                int tileSize = 48;
                g.blit(crackTex, 4, 4, tileSize, tileSize, 0.0f, 0.0f, 16, 16, 16, 16);
                g.blit(crackTex, sw - tileSize - 4, 4, tileSize, tileSize, 0.0f, 0.0f, 16, 16, 16, 16);
                g.blit(crackTex, 4, sh - tileSize - 4, tileSize, tileSize, 0.0f, 0.0f, 16, 16, 16, 16);
                g.blit(crackTex, sw - tileSize - 4, sh - tileSize - 4, tileSize, tileSize, 0.0f, 0.0f, 16, 16, 16, 16);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.disableBlend();
            }
        }

        if (canInspect && ConceptKnifeDispatcher.isUsingConceptKnife(player)) {
            // 1. Sleek 2px Frameless Crosshair Charge Bar when charging 「刀」 or an attached carrier
            int used = 0;
            if (player.isUsingItem() && player.getUseItem().getItem() instanceof ConceptKnifeItem) {
                used = player.getTicksUsingItem();
            } else if (ConceptBladeAttachment.isAttached(player.getMainHandItem())) {
                used = ConceptBladeClientHandler.getAttachedChargeTicks();
            }
            if (used > 0) {
                float p = Math.min(1.0f, used / (float) ConceptKnifeItem.REALITY_BREAK_CHARGE_TICKS);
                boolean ready = used >= ConceptKnifeItem.REALITY_BREAK_CHARGE_TICKS;
                int barW = 68;
                int barH = 2;
                int bx = (sw - barW) / 2;
                int by = sh / 2 + 13;

                g.fill(bx - 2, by - 1, bx + barW + 2, by + barH + 1, 0x529CE4FF);
                g.fill(bx - 2, by - 1, bx + barW + 2, by, 0x88FFFFFF);
                int fillW = Math.round(barW * p);
                int col = ready ? 0xFFFFFFFF : lerpColor(0xFF7BE8FF, 0xFFD09CFF, p);
                g.fill(bx, by, bx + fillW, by + barH, col);
                if (ready) {
                    float pulse = 0.65f + 0.35f * Mth.sin(System.currentTimeMillis() * 0.015f);
                    int a = ((int) (pulse * 255) << 24) | 0xA8FFFF;
                    g.drawCenteredString(mc.font,
                            Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".reality_break_ready"),
                            sw / 2, by + 6, a);
                } else if (used >= 4) {
                    g.drawCenteredString(mc.font,
                            Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".reality_break_charging"),
                            sw / 2, by + 6, 0xAA9CE4FF);
                }
            }

            // 2. Whisper-Clean Top-Right Frameless Translucent Capsule
            ConceptKnifeDispatcher.BorrowedForm form = ConceptKnifeDispatcher.detectForm(player);
            if (!full) {
                if (AnomalyHud.Hint.KNIFE.show(form.ordinal()) && used == 0) {
                    String panel = com.abovethememe.client.ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
                    AnomalyHud.hint(g, "右键  展开丝线     " + panel + "  自身     Alt  更多", sh - 73, 0xeadffb, AnomalyHud.Hint.KNIFE.opacity());
                }
            } else {
                boolean overrideOn = SeveredCapabilityProvider.get(player)
                        .map(ISeveredCapability::isConceptOverrideActive)
                        .orElse(false);

                String formKey = switch (form) {
                    case LONG_REACH -> "hud.abovethememe.form.long_reach";
                    case PAPER_WIDE -> "hud.abovethememe.form.paper_wide";
                    case PROJECTILE_RAY -> "hud.abovethememe.form.projectile_ray";
                    case SHEARS_PRECISE -> "hud.abovethememe.form.shears_precise";
                    case BARE_HAND -> "hud.abovethememe.form.bare_hand";
                    default -> "hud.abovethememe.form.default";
                };

                ItemStack main = player.getMainHandItem();
                Component formText = ConceptBladeAttachment.isAttached(main)
                        ? main.getHoverName().copy().append(" ·「刀」")
                        : Component.translatable(formKey);
                Component line = Component.literal("✦ ").append(formText);
                int w = Math.max(98, mc.font.width(line) + 22);
                int h = 16;
                int x = sw - w - 10;
                int y = 10;

                g.fill(x, y, x + w, y + h, 0x52122238);
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x389CE4FF);
                g.fill(x, y, x + w, y + 1, 0xAAFFFFFF);
                g.fill(x, y + 1, x + 1, y + h, 0x99FFFFFF);
                g.fill(x, y + h - 1, x + w, y + h, 0xAA9A82FF);
                g.drawString(mc.font, line, x + 7, y + 4, 0xFFF2FBFF);
                int dotCol = overrideOn ? 0xFF55FF99 : 0xFF7888A4;
                g.fill(x + w - 8, y + 6, x + w - 4, y + 10, dotCol);
                nextRightY = 30;

                // 2b. Compact Bottom-Left Rebindable Keybind Hint Bar
                String kPanel = com.abovethememe.client.ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
                String kTime = com.abovethememe.client.ClientSetup.KEY_TIME_CUT.getTranslatedKeyMessage().getString();
                String kSpace = com.abovethememe.client.ClientSetup.KEY_SPACE_CUT.getTranslatedKeyMessage().getString();
                String kUtil = com.abovethememe.client.ClientSetup.KEY_CONCEPT_UTILITY.getTranslatedKeyMessage().getString();
                String hint1 = "[右键目标]解构  [空副手潜行长按1.5s]破界  [" + kPanel + "]自身/+Shift副手";
                String hint2 = "[" + kTime + "]时停/+Shift倒流  [" + kSpace + "]瞬移/+Shift盾·看天撕裂  [" + kUtil + "]覆写/+Shift净化";
                int hw = Math.max(mc.font.width(hint1), mc.font.width(hint2)) + 10;
                float scale = Math.min(1F, (sw - 12F) / hw);
                int margin = 6 + hw < sw / 2 - 99 ? 4 : player.isCreative() ? 29 : 56;
                if (com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(player)
                        .map(com.abovethememe.capability.flat2d.IFlat2dCapability::is2d).orElse(false)) {
                    margin = HudSpace.surfaceMargin(mc) + 5;
                }
                margin = Math.max(margin, HudSpace.chatMargin(mc));
                float top = sh - margin - 24 * scale;
                if (top <= sh / 2F + 10) top = 52;
                g.pose().pushPose();
                g.pose().translate(6, top, 0);
                g.pose().scale(scale, scale, 1);
                g.fill(0, 0, hw, 24, 0x62101A2C);
                g.fill(0, 0, hw, 1, 0x887BE8FF);
                g.drawString(mc.font, hint1, 4, 3, 0xFFE6F7FF);
                g.drawString(mc.font, hint2, 4, 13, 0xFFB8DAFF);
                g.pose().popPose();
            }
        }

        // 5b. MEME-004 Bitter Potato Melancholy Vignette (always subtle atmosphere) & Status Capsule (tool holders only)
        var bCap = com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(player).orElse(null);
        boolean bAfflicted = bCap != null && (bCap.isAfflicted() || bCap.isFullyTransformed() || bCap.getProgress() > 0.0f);
        if (ClientConfig.hudStyle() == 3 && bAfflicted && bCap.getStage() >= 2) {
            int alpha = bCap.isFullyTransformed() ? 0x52 : 0x26;
            int vigCol = (alpha << 24) | 0x00182230;
            g.fill(0, 0, sw, 14, vigCol);
            g.fill(0, sh - 14, sw, sh, vigCol);
        }

        boolean topHudDrawn = false;
        if (canInspect) {
            // 3. Borrowed Concept Traits Countdown / Permanent HUD
            ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
            if (full && cap != null && !cap.getBorrowedTraits().isEmpty()) {
                int durationSec = ServerConfig.SPEC.isLoaded() ? ServerConfig.ENTITY_BORROWED_JSON_DURATION_SEC.get() : 30;
                int maxDuration = Math.max(100, durationSec * 20);
                int shown = 0;
                int total = 0;
                for (Map.Entry<Integer, Integer> entry : cap.getBorrowedTraits().entrySet()) {
                    int bit = entry.getKey();
                    int remTicks = entry.getValue();
                    if (remTicks <= 0) {
                        continue;
                    }
                    total++;
                    if (shown >= 5) {
                        continue;
                    }
                    shown++;
                    boolean perm = remTicks >= 1_000_000_000;
                    int secs = Math.max(1, (remTicks + 19) / 20);
                    Component label = bit == ISeveredCapability.TRAIT_MODEL_TEXTURE && !cap.getBorrowedDisguiseEntityId().isEmpty()
                            ? Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".borrowed.skin", cap.getBorrowedDisguiseEntityId())
                            : JsonTraitPaperItem.getTraitDisplayKey(bit);
                    String secText = perm ? "∞" : (secs + "s");
                    int cw = Math.max(118, mc.font.width(label) + mc.font.width(secText) + 18);
                    int ch = 15;
                    int cx = sw - cw - 10;

                    g.fill(cx, nextRightY, cx + cw, nextRightY + ch, 0x62141E34);
                    g.fill(cx, nextRightY, cx + cw, nextRightY + 1, 0x99FFFFFF);
                    g.drawString(mc.font, label, cx + 5, nextRightY + 3, 0xFFF2FBFF);
                    int secCol = perm ? 0xFFFF88EE
                            : (remTicks < 100 ? (((System.currentTimeMillis() / 180L) % 2L == 0L) ? 0xFFFF66AA : 0xFFFFFFFF) : 0xFF7BE8FF);
                    g.drawString(mc.font, secText, cx + cw - mc.font.width(secText) - 5, nextRightY + 3, secCol);

                    float frac = perm ? 1.0f : Mth.clamp(remTicks / (float) maxDuration, 0.0f, 1.0f);
                    int progW = Math.round((cw - 2) * frac);
                    g.fill(cx + 1, nextRightY + ch - 2, cx + 1 + progW, nextRightY + ch - 1,
                            perm ? 0xFFFF66DD : (bit == ISeveredCapability.TRAIT_MODEL_TEXTURE ? 0xFFEE77FF : 0xFF66EEFF));
                    nextRightY += ch + 3;
                }
                if (total > shown) {
                    Component more = Component.literal("+" + (total - shown) + " 项永久概念附体");
                    int mw = mc.font.width(more) + 14;
                    g.fill(sw - mw - 10, nextRightY, sw - 10, nextRightY + 13, 0x62141E34);
                    g.drawString(mc.font, more, sw - mw - 3, nextRightY + 2, 0xFFBBAAFF);
                    nextRightY += 16;
                }
            }

            // 4. Active Stolen Mob Skill Capsule [G] Cast / [V] Cycle (hidden while Author's Brush owns G/V)
            var activeSkills = ConceptBladeClientHandler.resolveActiveAnomaly(player)
                    == ConceptBladeClientHandler.ActiveAnomaly.AUTHOR_BRUSH
                    ? java.util.List.<String>of()
                    : NativeMobMechanicEngine.collectAllAvailableActiveSkills(player);
            if (!activeSkills.isEmpty()) {
                int idx = cap != null ? cap.getActiveSkillIndex() : 0;
                if (idx < 0 || idx >= activeSkills.size()) {
                    idx = 0;
                }
                String label = NativeMobMechanicEngine.extractSkillLabel(activeSkills.get(idx));
                float cdFrac = ConceptBladeClientHandler.getSkillCooldownFraction();
                if (full || AnomalyHud.Hint.SKILL.show(label.hashCode()) || cdFrac > 0.01f) {
                    String kCast = com.abovethememe.client.ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
                    String kCycle = com.abovethememe.client.ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();
                    String cdSuffix = cdFrac > 0.01f ? String.format(java.util.Locale.ROOT, " [冷却 %.1fs]", cdFrac) : "";
                    String skillText = "[" + kCast + "] " + label
                            + (activeSkills.size() > 1 ? " (" + (idx + 1) + "/" + activeSkills.size() + ")" : "")
                            + cdSuffix;
                    boolean hasMulti = full && activeSkills.size() > 1;
                    String nextLine = hasMulti
                            ? ("下一项: " + NativeMobMechanicEngine.extractSkillLabel(activeSkills.get((idx + 1) % activeSkills.size()))
                                + " · [" + kCycle + "]切换")
                            : "";
                    int kw = Math.max(mc.font.width(skillText), mc.font.width(nextLine)) + 14;
                    int kh = hasMulti ? 26 : 16;
                    int kx = sw - kw - 10;
                    g.fill(kx, nextRightY, kx + kw, nextRightY + kh, cdFrac > 0.01f ? 0x77161022 : 0x771E1230);
                    g.fill(kx, nextRightY, kx + kw, nextRightY + 1, cdFrac > 0.01f ? 0xCC7BE8FF : 0xCCFFAA33);
                    if (cdFrac > 0.01f) {
                        int fillW = Math.round((kw - 2) * (1.0f - cdFrac));
                        g.fill(kx + 1, nextRightY + kh - 2, kx + 1 + fillW, nextRightY + kh - 1, 0xFF7BE8FF);
                    }
                    g.drawString(mc.font, skillText, kx + 7, nextRightY + 3, cdFrac > 0.01f ? 0xFFAAD8EE : 0xFFFFDD66);
                    if (hasMulti) {
                        g.drawString(mc.font, nextLine, kx + 7, nextRightY + 14, 0xFFE8B870);
                    }
                    nextRightY += kh + 3;
                }
            }

            if (full) {
                // 5. MEME-001 Kindness Meme Status Capsule
                var kCap = com.abovethememe.capability.kindness.KindnessCapabilityProvider.get(player).orElse(null);
                boolean kInfected = kCap != null && (kCap.isInfected() || kCap.isSwordHost());
                boolean kBorrowed = NativeMobMechanicEngine.hasBioPassiveOrGrafted(player, NativeMobMechanicEngine.BIO_KINDNESS_MEME);
                if (kInfected || kBorrowed) {
                    String kText = kInfected
                            ? (kCap.isFullyTransformed()
                                ? "♥ MEME-001 善良模因 · 完全异化 (100%)"
                                : ("♥ MEME-001 善良模因 · Stage " + kCap.getStage() + " (" + Math.round(kCap.getKindnessProgress()) + "%)"))
                            : "♥ MEME-001 善良模因附体";
                    int mw = mc.font.width(kText) + 14;
                    int mx = sw - mw - 10;
                    g.fill(mx, nextRightY, mx + mw, nextRightY + 15, 0x77361224);
                    g.fill(mx, nextRightY, mx + mw, nextRightY + 1, 0xCCFF88BB);
                    g.drawString(mc.font, kText, mx + 7, nextRightY + 3, 0xFFFFB8DA);
                    nextRightY += 18;
                }

                // 5b. MEME-004 Bitter Potato Melancholy Status Capsule
                if (bAfflicted) {
                    String bText = bCap.isFullyTransformed()
                            ? "💧 MEME-004 苦闷抑郁 · 完全异化 (100%)"
                            : ("💧 MEME-004 苦闷抑郁 · Stage " + bCap.getStage() + " (" + Math.round(bCap.getProgress()) + "%)");
                    int bw = mc.font.width(bText) + 14;
                    int bx = sw - bw - 10;
                    g.fill(bx, nextRightY, bx + bw, nextRightY + 15, 0x77161B24);
                    g.fill(bx, nextRightY, bx + bw, nextRightY + 1, 0xCC7B96B5);
                    g.drawString(mc.font, bText, bx + 7, nextRightY + 3, 0xFFC5D8EC);
                    nextRightY += 18;
                }

                // 5c. MEME-003 Madubiao Stage 3 Status Capsule (strictly Stage 3 only so Stage 1-2 blindspot stays intact)
                var mCap = com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(player).orElse(null);
                if (mCap != null && mCap.isFullyTransformed()) {
                    String mText = "🐴 MEME-003 马騳骉 · 彻底化马 (100%)";
                    int mw = mc.font.width(mText) + 14;
                    int mx = sw - mw - 10;
                    g.fill(mx, nextRightY, mx + mw, nextRightY + 15, 0x7724150C);
                    g.fill(mx, nextRightY, mx + mw, nextRightY + 1, 0xCCB87A3D);
                    g.drawString(mc.font, mText, mx + 7, nextRightY + 3, 0xFFE6BE6A);
                    nextRightY += 18;
                }

                // 5d. MEME-006 Flat 2D Morphology Status Capsule
                var flatCap = com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(player).orElse(null);
                if (flatCap != null && flatCap.is2d()) {
                    String fText = flatCap.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING
                            ? ("◇ MEME-006 二维 · 贴面 (" + flatCap.getAttachedFace().getName() + ")")
                            : (flatCap.getSurfaceMode() == com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.WALL_SPLAT
                            ? "◇ MEME-006 二维 · 撞扁贴墙"
                            : "◇ MEME-006 二维态");
                    int fw2 = mc.font.width(fText) + 14;
                    int fx2 = sw - fw2 - 10;
                    g.fill(fx2, nextRightY, fx2 + fw2, nextRightY + 15, 0x77201014);
                    g.fill(fx2, nextRightY, fx2 + fw2, nextRightY + 1, 0xCCFF5252);
                    g.drawString(mc.font, fText, fx2 + 7, nextRightY + 3, 0xFFFFB2B2);
                    nextRightY += 18;
                }

                // 5e. MEME-007 Impostor Cognitive Assimilation Capsule
                var impCap = com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(player).orElse(null);
                if (impCap != null && (impCap.isAfflicted() || impCap.isFullyTransformed() || impCap.getProgress() > 0.0f)) {
                    String iText = impCap.isFullyTransformed()
                            ? "👁 MEME-007 伪人 · 身份替代 (100%)"
                            : ("👁 MEME-007 认知同化 · Stage " + impCap.getStage() + " (" + Math.round(impCap.getProgress()) + "%)");
                    int iw = mc.font.width(iText) + 14;
                    int ix = sw - iw - 10;
                    g.fill(ix, nextRightY, ix + iw, nextRightY + 15, 0x77121218);
                    g.fill(ix, nextRightY, ix + iw, nextRightY + 1, 0xCC9A84C8);
                    g.drawString(mc.font, iText, ix + 7, nextRightY + 3, 0xFFD9C8FF);
                    nextRightY += 18;
                }

                // 6. FE Power Generator Capsule
                if (cap != null && (cap.getBorrowedEnergyPerTick() > 0 || cap.getBorrowedEnergyStored() > 0)) {
                    String feText = "⚡ " + cap.getBorrowedEnergyStored() + " / 200000 FE (+" + cap.getBorrowedEnergyPerTick() + "/t)";
                    int fw = mc.font.width(feText) + 14;
                    int fx = sw - fw - 10;
                    g.fill(fx, nextRightY, fx + fw, nextRightY + 15, 0x77101E28);
                    g.fill(fx, nextRightY, fx + fw, nextRightY + 1, 0xCCC9A853);
                    g.drawString(mc.font, feText, fx + 7, nextRightY + 3, 0xFFFFE082);
                    nextRightY += 18;
                }

                // 6b. Player Self Block Hardness State & Mine Progress Capsule
                if (cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)) {
                    String mimicName = EntityBlockMiningHandler.resolveMimicState(cap.getBorrowedBlockId()).getBlock().getName().getString();
                    float h = cap.getBorrowedBlockHardness();
                    String hStr = h < 0.0f ? "不可破坏" : String.format(java.util.Locale.ROOT, "%.1f", h);
                    float prog = cap.getEntityMineProgress();
                    String hardText = prog > 0.01f
                            ? String.format(java.util.Locale.ROOT, "⛏ 自挖进度 %d%% [%s]", Math.round(prog * 100.0f), mimicName)
                            : ("⛏ 实体硬度 [" + mimicName + " " + hStr + "] · 潜行低头长按左键自挖");
                    int hw = mc.font.width(hardText) + 14;
                    int hx = sw - hw - 10;
                    g.fill(hx, nextRightY, hx + hw, nextRightY + 16, 0x801A140C);
                    g.fill(hx, nextRightY, hx + hw, nextRightY + 1, 0xCCC9A853);
                    if (prog > 0.01f) {
                        g.fill(hx + 1, nextRightY + 14, hx + 1 + Math.round((hw - 2) * Mth.clamp(prog, 0.0f, 1.0f)),
                                nextRightY + 15, 0xFFFFB74D);
                    }
                    g.drawString(mc.font, hardText, hx + 7, nextRightY + 3, 0xFFFFDF8E);
                }

            }

            // 7. Grafted Block UI & Virtual BlockEntity Look-At OOB HUD (Top-Center)
            if (mc.crosshairPickEntity instanceof LivingEntity pickedTarget) {
                ISeveredCapability tCap = SeveredCapabilityProvider.get(pickedTarget).orElse(null);
                if (tCap != null && tCap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)
                        && (tCap.getEntityMineProgress() > 0.01f || AnomalyHud.Hint.TARGET.show(pickedTarget.getId()))) {
                    String mimicName = EntityBlockMiningHandler.resolveMimicState(tCap.getBorrowedBlockId()).getBlock().getName().getString();
                    float h = tCap.getBorrowedBlockHardness();
                    String hStr = h < 0.0f ? "不可破坏" : String.format(java.util.Locale.ROOT, "%.1f", h);
                    float prog = tCap.getEntityMineProgress();
                    if (!full) {
                        String action=prog>.01f ? "挖掘  "+Math.round(100*prog)+"%" : "可挖掘";
                        AnomalyHud.focus(g,action+"   "+mimicName,0xfce5bb,prog>.01f?1:AnomalyHud.Hint.TARGET.opacity());
                    } else {
                        String title = "⛏ [可挖掘为 3D 模型] " + pickedTarget.getDisplayName().getString() + " · " + mimicName + " (硬度 " + hStr + ")";
                        String sub = prog > 0.01f
                                ? String.format(java.util.Locale.ROOT, "挖掘进度 %d%% · 挖满即掉落实体模型方块", Math.round(prog * 100.0f))
                                : "长按左键持续挖掘（工具 / 空手皆可）";
                        int bw = Math.max(170, Math.max(mc.font.width(title), mc.font.width(sub)) + 20);
                        int bh = 28;
                        int bx = (sw - bw) / 2;
                        int by = 14;
                        g.fill(bx, by, bx + bw, by + bh, 0x9216120B);
                        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0x30362814);
                        g.fill(bx, by, bx + bw, by + 1, 0xCCC9A853);
                        if (prog > 0.01f) {
                            g.fill(bx + 1, by + bh - 2, bx + 1 + Math.round((bw - 2) * Mth.clamp(prog, 0.0f, 1.0f)),
                                    by + bh - 1, 0xFFFFC14D);
                        } else {
                            g.fill(bx, by + bh - 1, bx + bw, by + bh, 0x99705828);
                        }
                        g.drawCenteredString(mc.font, title, sw / 2, by + 4, 0xFFFFF3CC);
                        g.drawCenteredString(mc.font, sub, sw / 2, by + 15, 0xFFE6C875);
                    }
                    topHudDrawn = true;
                }
            }
            if (!topHudDrawn && mc.level != null && mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                BlockUiGraftManager.ClientUiGraftInfo uiInfo = BlockUiGraftManager.getClientGraft(bhr.getBlockPos());
                BlockMechanicManager.GraftEntry physInfo = BlockMechanicManager.getClientGraft(bhr.getBlockPos());
                if ((uiInfo != null || (physInfo != null && physInfo.graftMask() != 0))
                        && AnomalyHud.Hint.BLOCK.show(bhr.getBlockPos().hashCode())) {
                    BlockState hostState = mc.level.getBlockState(bhr.getBlockPos());
                    String hostName = hostState.getBlock().getName().getString();
                    String physSummary = formatPhysGraftSummary(physInfo);
                    if (!full) {
                        String action=uiInfo!=null ? "右键   "+uiInfo.sourceDisplayName() :
                                physSummary.isBlank()?hostName:physSummary;
                        AnomalyHud.focus(g,action,0xe3d9fa,AnomalyHud.Hint.BLOCK.opacity());
                    } else {
                        String title;
                        String sub;
                        int borderCol;
                        int accentCol;
                        if (uiInfo != null) {
                            String modeTag = uiInfo.remoteLink() ? "[远程]" : "[虚拟]";
                            title = "✦ " + hostName + " ⇄ [UI: " + uiInfo.sourceDisplayName() + "] " + modeTag;
                            String uiSub = uiInfo.hudSummary().isEmpty() ? "右键直接打开嫁接界面" : uiInfo.hudSummary();
                            sub = physSummary.isEmpty() ? uiSub : (uiSub + " · " + physSummary);
                            borderCol = uiInfo.remoteLink() ? 0xCCAA77FF : 0xCC55EEFF;
                            accentCol = uiInfo.remoteLink() ? 0xFFD9B8FF : 0xFF9CE4FF;
                        } else {
                            title = "✦ " + hostName + " · [法则嫁接]";
                            sub = physSummary;
                            borderCol = 0xCCFFCC44;
                            accentCol = 0xFFFFDF88;
                        }
                        int bw = Math.max(150, Math.max(mc.font.width(title), mc.font.width(sub)) + 20);
                        int bh = 28;
                        int bx = (sw - bw) / 2;
                        int by = 14;
                        g.fill(bx, by, bx + bw, by + bh, 0x920E1624);
                        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0x301B3250);
                        g.fill(bx, by, bx + bw, by + 1, borderCol);
                        g.fill(bx, by + bh - 1, bx + bw, by + bh, 0x99305880);
                        g.drawCenteredString(mc.font, title, sw / 2, by + 4, 0xFFF2FBFF);
                        g.drawCenteredString(mc.font, sub, sw / 2, by + 15, accentCol);
                    }
                    topHudDrawn = true;
                }
            }
        }

        // 8. Host notification pill when remote players are inside your opened Desktop Rift
        int remoteVisitors = ClientSharedDesktopState.getRemoteVisitorCountOnMyDesktop();
        if (remoteVisitors > 0) {
            boolean snapOn = ClientSharedDesktopState.isRealDesktopSharingActive();
            String alert = snapOn
                    ? ("● [共享真实桌面中] 当前有 " + remoteVisitors + " 位访客 · /oobdesktop share off 或砍毁裂缝立即停止")
                    : ("✦ [桌面投影开放中] 当前有 " + remoteVisitors + " 位访客 · 聊天点同意或 /oobdesktop share on 共享真实屏幕");
            int aw = mc.font.width(alert) + 18;
            int ax = (sw - aw) / 2;
            int ay = topHudDrawn ? 46 : 10;
            g.fill(ax, ay, ax + aw, ay + 15, snapOn ? 0xCC2A0810 : 0x990D182C);
            g.fill(ax, ay, ax + aw, ay + 1, snapOn ? 0xFFFF5566 : 0xCC66EEFF);
            g.drawCenteredString(mc.font, alert, sw / 2, ay + 4, snapOn ? 0xFFFFC0C0 : 0xFFBBEFFF);
        }
    }

    private static String formatPhysGraftSummary(@javax.annotation.Nullable BlockMechanicManager.GraftEntry ge) {
        if (ge == null || ge.graftMask() == 0) {
            return "";
        }
        java.util.List<String> tags = new java.util.ArrayList<>();
        int m = ge.graftMask();
        if ((m & BlockMechanicManager.GRAFT_LAST_BREATH) != 0) tags.add("最后一息 · 下一口致死");
        if ((m & BlockMechanicManager.GRAFT_HARDNESS) != 0) {
            tags.add(ge.hardness() < 0 ? "基岩硬度" : String.format(java.util.Locale.ROOT, "硬度%.1f", ge.hardness()));
        }
        if ((m & BlockMechanicManager.GRAFT_LIGHT) != 0) {
            tags.add("光照" + ge.light());
        }
        if ((m & BlockMechanicManager.GRAFT_BLAST) != 0) {
            tags.add("防爆");
        }
        if ((m & BlockMechanicManager.GRAFT_REDSTONE) != 0) {
            tags.add("红石15");
        }
        if ((m & BlockMechanicManager.GRAFT_NO_COLLISION) != 0) {
            tags.add("无碰撞");
        }
        if ((m & BlockMechanicManager.GRAFT_PLANT_GROWTH) != 0) {
            tags.add("作物催化");
        }
        if ((m & BlockMechanicManager.GRAFT_ABILITY) != 0) {
            if ((m & BlockSkillGrafts.CLIENT_LOAN) != 0) tags.add("站上借用 · 离开解除");
            if ((m & BlockSkillGrafts.CLIENT_BITE) != 0) tags.add("每口结算药效");
            if ((m & BlockSkillGrafts.CLIENT_NO_MANUAL_USE) == 0) tags.add("潜行空手右键或红石通电");
        }
        if ((m & BlockMechanicManager.GRAFT_EDIBLE) != 0) {
            tags.add("可啃食(右键开吃)");
        }
        return String.join(" / ", tags);
    }

    private static int lerpColor(int c0, int c1, float t) {
        int a0 = (c0 >>> 24) & 0xFF, r0 = (c0 >>> 16) & 0xFF, g0 = (c0 >>> 8) & 0xFF, b0 = c0 & 0xFF;
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a = Math.round(Mth.lerp(t, a0, a1));
        int r = Math.round(Mth.lerp(t, r0, r1));
        int g = Math.round(Mth.lerp(t, g0, g1));
        int b = Math.round(Mth.lerp(t, b0, b1));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.item.ManuscriptPageItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.item.OobArchiveBookItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Objects;

/**
 * OOB Terminal Custom Tooltip Border, Header Badge, Complete Usage Guides, and Scrollable Long Tooltips.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class OobTooltipRenderer {

    private static final Style OOB_AMBER = Style.EMPTY.withColor(TextColor.fromRgb(0xC9A853));
    private static final Style OOB_SECTION = Style.EMPTY.withColor(TextColor.fromRgb(0xC9A853)).withBold(true);
    private static final Style OOB_BODY = Style.EMPTY.withColor(TextColor.fromRgb(0xE4E0D6));
    private static final Style OOB_MUTED = Style.EMPTY.withColor(TextColor.fromRgb(0x8A8478));
    private static final Style OOB_CONCEPT = Style.EMPTY.withColor(TextColor.fromRgb(0x9B8ABF));
    private static final Style OOB_DANGER = Style.EMPTY.withColor(TextColor.fromRgb(0xC06056));

    private static String lastItemKey = "";
    private static int scrollOffsetPx = 0;
    private static boolean lastWasOverflowing = false;
    private static boolean scrollOverrideActive = false;
    private static int activeScrolledY = 0;
    private static long lastRenderMs = 0L;
    private static long lastCaptureMs = 0L;
    private static ItemStack activeTooltipStack = ItemStack.EMPTY;

    private OobTooltipRenderer() {
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        activeTooltipStack = ItemStack.EMPTY;
        lastItemKey = "";
        scrollOffsetPx = 0;
        lastWasOverflowing = false;
        scrollOverrideActive = false;
        activeScrolledY = 0;
        lastRenderMs = 0L;
        lastCaptureMs = 0L;
        OobFancyTooltipFrameRenderer.clearCaches();
    }

    public static boolean hasScrolledOverrideY() {
        return scrollOverrideActive;
    }

    public static int consumeScrolledY(int fallbackY) {
        if (!scrollOverrideActive) {
            return fallbackY;
        }
        scrollOverrideActive = false;
        return activeScrolledY;
    }

    public static ItemStack getActiveTooltipStack() {
        if ((System.currentTimeMillis() - lastCaptureMs) > 150L) {
            return ItemStack.EMPTY;
        }
        return activeTooltipStack;
    }

    public static boolean canClientSeeItemModifications() {
        Minecraft mc = Minecraft.getInstance();
        return ConceptSight.canSee(mc.player);
    }

    public static boolean isOobStyled(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return frameForViewer(stack, canClientSeeItemModifications()) != null;
    }

    // A genuine archive or sealed box still has its own frame. Hide modifications even on these items.
    static OobFrameConcept.FrameStyle frameForViewer(ItemStack stack, boolean canInspect) {
        if (canInspect) return OobFrameConcept.resolveFrameStyle(stack);
        if (!OobFrameConcept.isNativeOobItem(stack)) return null;
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY))
            return OobFrameConcept.FrameStyle.AUTHOR_MANUSCRIPT;
        return OobFrameConcept.resolveFrameStyle(new ItemStack(stack.getItem()));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onTooltipColor(RenderTooltipEvent.Color event) {
        ItemStack stack = event.getItemStack();
        if (!isOobStyled(stack)) {
            return;
        }
        // OOB dark charcoal terminal canvas (#070707 -> #0f0f0f)
        event.setBackgroundStart(0xF5070707);
        event.setBackgroundEnd(0xF7101010);

        float pulse = 0.5f + 0.5f * Mth.sin(System.currentTimeMillis() * 0.0022f);
        Item item = stack.getItem();
        if (item instanceof ConceptKnifeItem || (canClientSeeItemModifications() && ConceptBladeAttachment.isAttached(stack))) {
            int c1 = lerpArgb(0xFF9B8ABF, 0xFFC9A853, pulse * 0.45f);
            int c2 = lerpArgb(0xFF5D4E80, 0xFF9B8ABF, pulse * 0.65f);
            event.setBorderStart(c1);
            event.setBorderEnd(c2);
        } else if (item instanceof KindnessSwordItem) {
            Player player = Minecraft.getInstance().player;
            boolean memeInfected = player != null && KindnessCapabilityProvider.get(player)
                    .map(c -> c.isInfected() || c.isSwordHost()).orElse(false);
            if (memeInfected) {
                event.setBorderStart(lerpArgb(0xFFE58BB2, 0xFFC9A853, pulse));
                event.setBorderEnd(0xFFA04868);
            } else {
                event.setBorderStart(lerpArgb(0xFFC06056, 0xFFC9A853, pulse * 0.4f));
                event.setBorderEnd(0xFF6E2D28);
            }
        } else if (item instanceof ContainmentBoxItem) {
            boolean sealed = ContainmentBoxItem.isSealed(stack);
            if (sealed) {
                event.setBorderStart(lerpArgb(0xFFC9A853, 0xFFB8923C, pulse));
                event.setBorderEnd(0xFF6B5320);
            } else {
                event.setBorderStart(0xFF7DAB7A);
                event.setBorderEnd(0xFF395238);
            }
        } else if (item instanceof com.abovethememe.item.AimuTattooItem) {
            event.setBorderStart(lerpArgb(0xFFBA535C, 0xFFF7C580, pulse));
            event.setBorderEnd(0xFF691D31);
        } else if (item instanceof MadubiaoBadgeItem) {
            event.setBorderStart(lerpArgb(0xFFB87A3D, 0xFF8E241C, pulse * 0.5f));
            event.setBorderEnd(0xFF5A381D);
        } else if (item instanceof BitterPotatoItem) {
            event.setBorderStart(lerpArgb(0xFF7A6F5D, 0xFF52657A, pulse * 0.45f));
            event.setBorderEnd(0xFF36322C);
        } else if (item instanceof AuthorBrushItem) {
            event.setBorderStart(lerpArgb(0xFFC83E37, 0xFFE4C994, pulse * 0.35f));
            event.setBorderEnd(0xFF5A1C18);
        } else if (item instanceof OobArchiveBookItem) {
            event.setBorderStart(lerpArgb(0xFFC9A853, 0xFFE4E0D6, pulse * 0.25f));
            event.setBorderEnd(0xFF5A4823);
        } else if (item instanceof SeveredHealthBarItem) {
            event.setBorderStart(0xFFC06056);
            event.setBorderEnd(0xFF642220);
        } else {
            // JsonTraitPaperItem or any Grafted item
            event.setBorderStart(0xFF9B8ABF);
            event.setBorderEnd(0xFF7B682E);
        }
    }

    @SubscribeEvent
    public static void onGatherTooltipComponents(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        var elements = event.getTooltipElements();
        boolean hasTool = com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(
                Minecraft.getInstance().player);
        if (hasTool && AuthorAnnotationManager.hasAnnotation(stack)) {
            String noteText = AuthorAnnotationManager.getAnnotationText(stack);
            var traits = AuthorAnnotationManager.describeFlags(AuthorAnnotationManager.getAnnotationFlags(stack));
            String noteLine = "✦ 【作者朱批】《" + noteText + "》"
                    + (traits.isEmpty() ? "" : " (" + String.join("/", traits) + ")");
            elements.add(Math.min(1, elements.size()), Either.left(
                    Component.literal(noteLine).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xD84840)))));
        }
        boolean showDissectPrompt = ConceptBladeSlotOverlay.isShowingDissectPromptFor(stack);
        if (!isOobStyled(stack)) {
            if (showDissectPrompt) {
                String kSelf = ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
                elements.add(Math.min(1, elements.size()), Either.right(new ConceptDissectPromptComponent.Data(
                        kSelf,
                        ConceptBladeSlotOverlay.getDissectHoldProgress(),
                        ConceptBladeSlotOverlay.isDissectKeyCurrentlyDown()
                )));
            }
            return;
        }
        Font font = Minecraft.getInstance().font;
        int wrapW = Math.min(285, Math.max(200, event.getMaxWidth() > 0 ? event.getMaxWidth() : 270));

        OobTooltipHeaderComponent.Data header = buildHeaderData(stack);
        if (!elements.isEmpty()) {
            elements.add(1, Either.right(header));
        } else {
            elements.add(Either.right(header));
        }

        if (showDissectPrompt) {
            String kSelf = ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
            elements.add(Math.min(2, elements.size()), Either.right(new ConceptDissectPromptComponent.Data(
                    kSelf,
                    ConceptBladeSlotOverlay.getDissectHoldProgress(),
                    ConceptBladeSlotOverlay.isDissectKeyCurrentlyDown()
            )));
        }

        boolean isConceptBlade = stack.getItem() instanceof ConceptKnifeItem || (canClientSeeItemModifications() && ConceptBladeAttachment.isAttached(stack));
        boolean shiftDown = Screen.hasShiftDown();
        boolean ctrlDown = Screen.hasControlDown();

        addWrapped(elements, font, wrapW, " ", OOB_MUTED);
        elements.add(Either.right(new ConceptDissectPromptComponent.ModifierBarData(shiftDown, ctrlDown, isConceptBlade)));

        if (isConceptBlade && ctrlDown && !shiftDown) {
            appendConceptControlsCard(elements, font, wrapW);
            addWrapped(elements, font, wrapW, " ", OOB_MUTED);
            addWrapped(elements, font, wrapW, "▸ 改键位置：ESC → 选项 → 控制 → 按键绑定【模因之上】", OOB_MUTED);
            return;
        }

        if (!shiftDown) {
            if (!(stack.getItem() instanceof OobArchiveBookItem)
                    && (hasTool || stack.getItem() instanceof ContainmentBoxItem)) {
                addWrapped(elements, font, wrapW, "▸ 完整设定与密级档案请查阅【OOB—异常项目收容书】", OOB_MUTED);
            }
            return;
        }

        appendCompleteUsageGuide(stack, elements, font, wrapW);
        addWrapped(elements, font, wrapW, " ", OOB_MUTED);
        addWrapped(elements, font, wrapW, "▸ 若文案超出屏幕，直接滚动 [鼠标滚轮] 上下翻阅 · 档案正文见【OOB—收容书】", OOB_MUTED);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTooltipPreCapture(RenderTooltipEvent.Pre event) {
        activeTooltipStack = event.getItemStack();
        lastCaptureMs = System.currentTimeMillis();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltipPre(RenderTooltipEvent.Pre event) {
        ItemStack stack = event.getItemStack();
        activeTooltipStack = stack;
        String key = stack.isEmpty() ? "" : (stack.getItem().toString() + ":" + Objects.hashCode(StackData.getTag(stack)));
        long now = System.currentTimeMillis();
        if (!key.equals(lastItemKey) || now - lastRenderMs > 300L) {
            lastItemKey = key;
            scrollOffsetPx = 0;
        }
        lastRenderMs = now;

        int totalH = 12;
        for (ClientTooltipComponent c : event.getComponents()) {
            totalH += c.getHeight();
        }
        int availH = Math.max(40, event.getScreenHeight() - 24);
        scrollOverrideActive = false;
        if (totalH > availH) {
            lastWasOverflowing = true;
            int minOffset = -(totalH - availH);
            scrollOffsetPx = Mth.clamp(scrollOffsetPx, minOffset, 0);
            activeScrolledY = 12 + scrollOffsetPx;
            scrollOverrideActive = true;
            event.setY(activeScrolledY);
        } else {
            lastWasOverflowing = false;
            scrollOffsetPx = 0;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onScreenMouseScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (lastWasOverflowing && (System.currentTimeMillis() - lastRenderMs) <= 150L) {
            scrollOffsetPx += (int) Math.round(event.getScrollDeltaY() * 24.0);
            event.setCanceled(true);
        }
    }

    private static OobTooltipHeaderComponent.Data buildHeaderData(ItemStack stack) {
        boolean canInspect = canClientSeeItemModifications();
        OobFrameConcept.FrameStyle resolved = frameForViewer(stack, canInspect);
        OobFrameConcept.FrameStyle graftedFrame = canInspect ? OobFrameConcept.resolveGraftedFrameStyle(stack) : null;
        if (graftedFrame != null) {
            return new OobTooltipHeaderComponent.Data(
                    "OOB-" + graftedFrame.displayName(),
                    graftedFrame == OobFrameConcept.FrameStyle.SHATTERED_CONCEPT ? "残缺" : "框体附形",
                    graftedFrame.displayName(),
                    graftedFrame.accentRgb(),
                    graftedFrame == OobFrameConcept.FrameStyle.RIFT_META
            );
        }
        if (resolved == OobFrameConcept.FrameStyle.SHATTERED_CONCEPT) {
            return new OobTooltipHeaderComponent.Data("OOB-概念残缺体", "概念损毁", "部分法则已剥离", 0xC06056, false);
        }
        Item item = stack.getItem();
        if (item instanceof ConceptKnifeItem) {
            return new OobTooltipHeaderComponent.Data("OOB-概念刀", "元理/概念", "信息深度 10+级", 0x9B8ABF, true);
        }
        if (canInspect && ConceptBladeAttachment.isAttached(stack)) {
            return new OobTooltipHeaderComponent.Data("OOB-概念刀·附形", "元理/概念", "信息深度 10+级", 0x9B8ABF, true);
        }
        if (item instanceof KindnessSwordItem) {
            return new OobTooltipHeaderComponent.Data("OOB-善良之剑", "定律/凶险", "信息深度 6级", 0xC06056, false);
        }
        if (item instanceof ContainmentBoxItem) {
            String sealedType = ContainmentBoxItem.getSealedType(stack);
            if (ContainmentBoxItem.SEALED_AIMU.equals(sealedType)) {
                return new OobTooltipHeaderComponent.Data("OOB-异常收容盒", "封存·爱慕纹身贴", "信息深度 3级", 0xDB826A, false);
            }
            if (ContainmentBoxItem.SEALED_MADUBIAO.equals(sealedType)) {
                return new OobTooltipHeaderComponent.Data("OOB-异常收容盒", "封存·马騳骉", "信息深度 5级", 0xC9A853, false);
            }
            if (ContainmentBoxItem.SEALED_BITTER_POTATO.equals(sealedType)) {
                return new OobTooltipHeaderComponent.Data("OOB-异常收容盒", "封存·苦闷马铃薯", "信息深度 4级", 0xC9A853, false);
            }
            if (ContainmentBoxItem.SEALED_DAYUN.equals(sealedType)) {
                return new OobTooltipHeaderComponent.Data("OOB-异常收容盒", "封存·OOB-大运", "信息深度 5级", 0xC9A853, false);
            }
            if (ContainmentBoxItem.SEALED_IMPOSTOR.equals(sealedType)) {
                int cnt = ContainmentBoxItem.getSealedImpostorCount(stack);
                return new OobTooltipHeaderComponent.Data("OOB-异常收容盒", "封存·OOB-伪人 (×" + cnt + ")", "信息深度 5级", 0xC9A853, false);
            }
            boolean sealed = !sealedType.isEmpty();
            return new OobTooltipHeaderComponent.Data("OOB-异常收容盒", sealed ? "封存运转" : "安稳", "信息深度 3级",
                    sealed ? 0xC9A853 : 0x7DAB7A, false);
        }
        if (item instanceof com.abovethememe.item.AimuTattooItem) {
            return new OobTooltipHeaderComponent.Data("OOB-爱慕纹身贴", "凶险/感知反转", "信息深度 3级", 0xEB9674, false);
        }
        if (item instanceof MadubiaoBadgeItem) {
            return new OobTooltipHeaderComponent.Data("OOB-马騳骉", "异能/模因", "信息深度 5级", 0xB87A3D, false);
        }
        if (item instanceof BitterPotatoItem) {
            return new OobTooltipHeaderComponent.Data("OOB-苦闷马铃薯", "凶险/根系再生", "信息深度 4级", 0x7A6F5D, false);
        }
        if (StackData.hasTag(stack) && StackData.getTag(stack).contains(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY)) {
            var ca = StackData.getTag(stack).getCompound(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY);
            return new OobTooltipHeaderComponent.Data(
                    ca.getString("code") + " " + ca.getString("title"),
                    ca.getString("tier"),
                    "执笔自创收容物",
                    0xC83E37,
                    false
            );
        }
        if (item instanceof ManuscriptPageItem) {
            return new OobTooltipHeaderComponent.Data("OOB-作者手稿页", "活体草稿", "完整实体档案", 0xC83E37, false);
        }
        if (item instanceof AuthorBrushItem) {
            return new OobTooltipHeaderComponent.Data("OOB-作者之笔", "元理/叙事编写", "信息深度 10+级", 0xC83E37, true);
        }
        if (item instanceof OobArchiveBookItem) {
            return new OobTooltipHeaderComponent.Data("OOB-CN 档案终端", "内部终端", "四柱总纲", 0xC9A853, false);
        }
        if (item instanceof SeveredHealthBarItem) {
            return new OobTooltipHeaderComponent.Data("OOB-概念切片", "概念残片", "生命上限样本", 0xC06056, false);
        }
        if (item instanceof MinedEntityBlockItem) {
            return new OobTooltipHeaderComponent.Data("OOB-实体方块", "物理固化", "实体形态标本", 0x9B8ABF, false);
        }
        if (item instanceof JsonTraitPaperItem) {
            return new OobTooltipHeaderComponent.Data("OOB-特性样本纸", "解构切片", "拿纸右键物品", 0x9B8ABF, false);
        }
        return new OobTooltipHeaderComponent.Data("OOB-概念嫁接体", "异变载体", "已铭刻概念", 0x9B8ABF, false);
    }

    private static void appendConceptControlsCard(
            java.util.List<Either<FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>> elements,
            Font font, int wrapW) {
        String kSelf = ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
        String kTime = ClientSetup.KEY_TIME_CUT.getTranslatedKeyMessage().getString();
        String kSpace = ClientSetup.KEY_SPACE_CUT.getTranslatedKeyMessage().getString();
        String kUtil = ClientSetup.KEY_CONCEPT_UTILITY.getTranslatedKeyMessage().getString();
        String kCast = ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        String kCycle = ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();

        addWrapped(elements, font, wrapW, "────────── OOB-概念刀 · 快捷键总览 ──────────", OOB_AMBER);
        addWrapped(elements, font, wrapW, "• 悬停背包/容器物品长按 [" + kSelf + "]：直接解构该槽位物品", OOB_CONCEPT);
        addWrapped(elements, font, wrapW, "• 背包内右键他物 / 合成格单放：附着「刀」概念 / 无损拆出", OOB_BODY);
        addWrapped(elements, font, wrapW, "• [" + kSelf + "] / [Shift+" + kSelf + "]：自身面板 / 解构副手物品", OOB_BODY);
        addWrapped(elements, font, wrapW, "• [" + kTime + "] / [Shift+" + kTime + "]：时间冻结目标 / 切除 2 秒受伤回溯", OOB_BODY);
        addWrapped(elements, font, wrapW, "• [" + kSpace + "] / [Shift+" + kSpace + "]：空间瞬移 24 格 / 反弹盾（看天撕裂昼夜）", OOB_BODY);
        addWrapped(elements, font, wrapW, "• [" + kUtil + "] / [Shift+" + kUtil + "]：概念覆写+寂静领域 / 切除负面与冷却", OOB_BODY);
        addWrapped(elements, font, wrapW, "• [" + kCast + "] / [" + kCycle + "]：释放 / 切换已窃取生物绝技", OOB_BODY);
        addWrapped(elements, font, wrapW, "• 等生物出招后右键解构，搜索「实战」切下弹幕、伤害法则或命中状态。", OOB_AMBER);
        addWrapped(elements, font, wrapW, "• [Shift + 空副手 + 长按右键 1.5s]：破壁斩切开桌面裂缝", OOB_DANGER);
    }

    private static void appendCompleteUsageGuide(ItemStack stack,
                                                 java.util.List<Either<FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>> elements,
                                                 Font font, int wrapW) {
        Item item = stack.getItem();
        addWrapped(elements, font, wrapW, "────────── 完整使用与特性指南 ──────────", OOB_AMBER);

        if (item instanceof ConceptKnifeItem || (canClientSeeItemModifications() && ConceptBladeAttachment.isAttached(stack))) {
            String kSelf = ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
            String kTime = ClientSetup.KEY_TIME_CUT.getTranslatedKeyMessage().getString();
            String kSpace = ClientSetup.KEY_SPACE_CUT.getTranslatedKeyMessage().getString();
            String kUtil = ClientSetup.KEY_CONCEPT_UTILITY.getTranslatedKeyMessage().getString();
            String kCast = ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
            String kCycle = ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();

            addWrapped(elements, font, wrapW, "■ 1. 概念附着与无损拆解", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 与任意武器/工具/物品合成、或在背包中右键点击目标物品、或在铁砧将其改名含“刀”字，即可把「刀」的概念附着过去。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 将已附着的物品单独放入工作台或 2×2 合成格，可无损把「OOB-概念刀」与原物品重新一分为二。", OOB_BODY);

            addWrapped(elements, font, wrapW, "■ 2. 左键斩切法则", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 左键生物：直接按比例腰斩最大生命上限并掉落真实血条、剥离 JSON 特性，并可劈开敌方弹幕、末影水晶与物理方块切片。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 左键地上掉落物：将附魔拆分为独立附魔书、或把复合道具反向拆解回合成原料。", OOB_BODY);

            addWrapped(elements, font, wrapW, "■ 3. 右键解构与破壁斩", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 短按右键（纯粹解构）：对准生物/方块/流体/刷怪笼/地上掉落物短按右键打开特性解构面板（附形物品同样直接右键解构）；自身面板统一按 [" + kSelf + "] 打开。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 破壁斩（空副手时潜行 Shift + 长按右键 1.5 秒）：在前方切开与 Windows 桌面互通的空间裂缝，步入裂缝踏上任务栏并对桌面怪与迷你窗口实施斩击！", OOB_BODY);

            addWrapped(elements, font, wrapW, "■ 4. 全套独立快捷键（当前键位）", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• [" + kSelf + "] 打开自身特性面板（可把永久贴上的特性无损剥回纸片）；[Shift+" + kSelf + "] 直接解构副手物品；背包/容器内悬停任意物品并长按 [" + kSelf + "] 可直接解构该槽位物品。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• [" + kTime + "] 时间冻结准星生物（期间伤害延迟并发）；[Shift+" + kTime + "] 切除过去 2 秒受伤时间回溯。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• [" + kSpace + "] 空间瞬移 24 格；[Shift+" + kSpace + "] 展开裂缝反弹盾（抬头看天按可撕裂昼夜天象）。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• [" + kUtil + "] 切换万物借形「概念覆写」并释放寂静领域；[Shift+" + kUtil + "] 一刀切除负面药水与冷却条。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• [" + kCast + "] 释放窃取的生物主动绝技；[" + kCycle + "] 循环切换已窃取的绝技。", OOB_BODY);

            addWrapped(elements, font, wrapW, "■ 5. 跨模组机制与续命规则", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 可切穿寄群/真菌/幽匿/泰坦等 Mod 的锁伤、保底真伤、感染光环、复生、AI 与原生技能；对模因异化（善良之剑/马騳骉/苦闷马铃薯）仅在 100% 完全异化前可一刀切除。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 死亡界面持有本刀时，按住左键横划劈开“你死了！”可强行概念续命。", OOB_CONCEPT);
        }

        if (item instanceof KindnessSwordItem) {
            addWrapped(elements, font, wrapW, "■ 1. 表象伪装与零伤感化", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 面板显示 +99999 攻击，但对所有生物实际造成 0.0 伤害；每次攻击会改为为目标回血，并强制传染「善良模因」。", OOB_BODY);
            addWrapped(elements, font, wrapW, "■ 2. 自主镇守与罪恶吸引", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 右键地面插地镇守，周围存在高罪恶/敌对目标时会自行拔剑升空飞击；再次右键剑体可温和召回。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 被感化生物停止攻击友好单位、获得极强自愈与三阶段奉献掉落，并自发传教周围敌怪。", OOB_BODY);
            addWrapped(elements, font, wrapW, "■ 3. 安全收容与模因解除", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 用【异常收容盒】右键即可安全封存；100% 完全异化前可用【OOB-概念刀】切出「善良模因」词条救回，满值后默认仍可用【作者之笔】改回。", OOB_DANGER);
        }

        if (item instanceof ContainmentBoxItem) {
            addWrapped(elements, font, wrapW, "■ 操作规程", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 空置状态：直接右键封存 5.5 格内的插地【善良之剑】、地面游离【苦闷马铃薯】或游离【OOB-马騳骉】（均支持远距离无接触封存），或收容背包内已携带的异常体。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 封存状态：右键取出对应收容物（封存马騳骉或苦闷马铃薯时，潜行右键直接放归野生/根系轮回态）。", OOB_BODY);
        }

        if (item instanceof MadubiaoBadgeItem) {
            boolean loaded = com.abovethememe.config.ServerConfig.SPEC.isLoaded();
            int pTicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_PLAYER_TRANSFORM_TICKS.get() : 300;
            int mTicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_MOB_TRANSFORM_TICKS.get() : 300;
            int bTicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_BARE_HAND_EMBED_TICKS.get() : 40;
            String pDur = (pTicks >= 1200 && pTicks % 1200 == 0) ? ((pTicks / 1200) + " 分钟") : (Math.max(1, (pTicks + 19) / 20) + " 秒");
            String mDur = (mTicks >= 1200 && mTicks % 1200 == 0) ? ((mTicks / 1200) + " 分钟") : (Math.max(1, (mTicks + 19) / 20) + " 秒");
            int bareSec = Math.max(1, (bTicks + 19) / 20);
            addWrapped(elements, font, wrapW, "■ 模因异化规程", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 认知盲区：融入皮肉后佩戴者自身无法看到胸前徽章、耳朵、蹄爪与马嘶幻听，旁观者清晰可见。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 野生跃迁：未收容时会自动生长在其他生物身上；将一名宿主彻底化马（玩家 " + pDur + " / 生物 " + mDur + "）后，徽章脱离并随机跳向附近下一个目标。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 拔出与收容：旁观玩家连续快速徒手右键宿主的身体（默认 7 下）可将其从皮肉强行拔出；切勿久握空手（" + bareSec + " 秒后将直接融入掌心），请立刻右键【异常收容盒】封存！", OOB_DANGER);
        }

        if (item instanceof BitterPotatoItem) {
            addWrapped(elements, font, wrapW, "■ 物理异象与根系再生", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 不吃水 / 煮不烂：掉入水中恒定漂浮保持完全干燥；可送入熔炉/烟熏炉/营火烤熟甚至碳烤，但无论销毁、燃灰还是被吃掉，都会立即转移至附近马铃薯作物根系中重新生长。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 别碰那个土豆：手持会诱发莫名心酸迟缓，夜间还会发出极轻的呜咽哭声；可用空置【异常收容盒】远距离右键地面实体直接无接触封存。", OOB_CONCEPT);
            addWrapped(elements, font, wrapW, "■ 食用致死警告", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 切勿食用！食用者将陷入持续推进的苦闷抑郁；100% 完全异化前尚可用【OOB-概念刀】切除救回，满值后默认仍可用【作者之笔】改回。", OOB_DANGER);
        }

        if (item instanceof AuthorBrushItem) {
            addWrapped(elements, font, wrapW, "■ 宇宙法典 · 规则文本化双向引擎", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 左键收录生物，副手放普通白纸后右键复写招式。取下纸恢复书道。法典列有摹本和状态 ID。", OOB_AMBER);
            addWrapped(elements, font, wrapW, "• 左键挥毫「收录入志」：将生物/Boss/掉落物写入实时实录，并浓墨涂销 ████ 前方敌方弹幕（聊天栏死亡/爆炸可点击涂黑直接回溯）。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• [G] 或潜行+右键展开【OOB-宇宙法典终端】（右键挥毫施法）：将物理重力、全服生物族群规则、合成/掉落/物品方块、全Mod规则、因果律与事件实录全部转为可编辑中文法典，支持实时差分改写与一键撤回。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 电脑文件热同步：单人模式下自动把法典同步至桌面 OOB_宇宙法典.txt 与游戏目录 oob_world_codex.txt，用记事本/VSCode Ctrl+S 即可热修改整个游戏规则。", OOB_CONCEPT);
            addWrapped(elements, font, wrapW, "• 对准人、物、地形或一行往事，按 [X] 就地改写。[Tab] 换目标，[Ctrl+F] 寻词，[Enter] 落笔。对着天空能写天气和时间。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• [G] 实录与法则 ｜ [Shift+Z] 局部撤回 ｜ [C] 收录手稿 ｜ [Shift+X] 涂掉眼前的经过。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 作者之笔默认可改回已完成的异化。若世界设置禁用此能力，终局记录会显示已锁定。普通【异常收容盒】无法封存本笔。", OOB_DANGER);
        }

        if (item instanceof OobArchiveBookItem) {
            addWrapped(elements, font, wrapW, "■ 终端用法", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 右键打开【OOB-CN 异常项目档案终端】，左侧切换档案条目，顶部切换「表象层 / 认知层 / 解构层 / 真相层」。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 点击右上权限核验按钮可通过档案系统 AI【小时】解密 `██████████` 涂黑删节记录。", OOB_BODY);
        }

        if (item instanceof SeveredHealthBarItem) {
            addWrapped(elements, font, wrapW, "■ 血条用法", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 右键自己：永久吸收等额最大生命上限（无上限，死亡保留）。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 潜行 + 右键生物：将该截真实血量上限永久贴附嫁接给目标生物！", OOB_BODY);
        }

        if (item instanceof JsonTraitPaperItem) {
            addWrapped(elements, font, wrapW, "■ 特性纸用法", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 右键空气/自己：将该特性、生物被动、主动绝技或 Mod 法则【永久】铭刻到自己身上（死亡重进保留，按 X 随时剥回）。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 直接右键生物或其他玩家，把这张特性纸贴到目标身上。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 方块特性纸与 [方块UI] 纸：潜行右键世界任意方块，即可把硬度/光照/防爆/红石/完整功能UI与HUD嫁接上去；[方块UI] 纸对空气普通右键可装备到自身，潜行+右键空气切换远程链接模式。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 背包里左键拿起纸，右键目标物品。一张纸只贴一件。也可以直接右键地上的物品。", OOB_CONCEPT);
        }

        if (item instanceof MinedEntityBlockItem) {
            addWrapped(elements, font, wrapW, "■ 实体方块用法", OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 右键摆放在地面即变为对应生物/玩家外形的 3D 实体方块雕塑；摆好后右键打开外观设置面板（缩放、隐藏底座、45° 旋转）。", OOB_BODY);
            addWrapped(elements, font, wrapW, "• 对已摆放的怪物方块【潜行+右键】或用【OOB-概念刀】剥离，可将其重新释放回世界。", OOB_CONCEPT);
        }

        if (!canClientSeeItemModifications()) return;
        if (ConceptItemGrafting.hasAnyGraft(stack)) {
            addWrapped(elements, font, wrapW, "■ 嫁接载体机制", OOB_SECTION);
            if (!ConceptItemGrafting.getGraftedEffectSpecs(stack).isEmpty()) {
                String meal = com.abovethememe.core.conceptknife.FoodEffectTransfer.instructions(stack);
                if (!meal.isEmpty()) addWrapped(elements,font,wrapW,"• " + meal,OOB_SECTION);
                addWrapped(elements, font, wrapW, "• 手持或穿戴后按 " + ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString()
                        + " 选择，按 " + ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString()
                        + " 释放。增益作用于自身，其他效果请瞄准目标。", OOB_CONCEPT);
            } else {
                addWrapped(elements, font, wrapW, "• 握持或穿戴时生效。带主动技能的普通物品还可右键施法。", OOB_CONCEPT);
            }
            addWrapped(elements, font, wrapW, "• 用【OOB-概念刀】解构本物品可将这些嫁接概念重新剥回成特性纸。", OOB_BODY);
        }

        OobFrameConcept.FrameStyle graftedFrame = OobFrameConcept.resolveGraftedFrameStyle(stack);
        if (graftedFrame != null) {
            addWrapped(elements, font, wrapW, "■ 框体与动态背景概念：" + graftedFrame.displayName(), OOB_SECTION);
            addWrapped(elements, font, wrapW, "• 被动效果：" + graftedFrame.passiveSummary() + "（或贴在自身永久生效）", OOB_CONCEPT);
        } else if (StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(OobFrameConcept.TAG_SEVERED_FRAME)) {
            addWrapped(elements, font, wrapW, "■ 概念残缺状态", OOB_DANGER);
            addWrapped(elements, font, wrapW, "• 本物品的【框体与背景概念】已被概念刀剥离，外框已进入残缺形态。", OOB_BODY);
        }
    }

    private static void addWrapped(java.util.List<Either<FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>> elements,
                                   Font font, int wrapW, String text, Style style) {
        Component comp = Component.literal(text).withStyle(style);
        for (FormattedText line : font.getSplitter().splitLines(comp, wrapW, Style.EMPTY)) {
            elements.add(Either.left(line));
        }
    }

    private static int lerpArgb(int c0, int c1, float t) {
        int a0 = (c0 >>> 24) & 0xFF, r0 = (c0 >>> 16) & 0xFF, g0 = (c0 >>> 8) & 0xFF, b0 = c0 & 0xFF;
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        return (Math.round(Mth.lerp(t, a0, a1)) << 24)
                | (Math.round(Mth.lerp(t, r0, r1)) << 16)
                | (Math.round(Mth.lerp(t, g0, g1)) << 8)
                | Math.round(Mth.lerp(t, b0, b1));
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TraitSeverScreen extends Screen {
    private static final int ROW_HEIGHT = 25;

    private enum FilterTab {
        ALL("全部"),
        ATTR("属性"),
        SKILL("技能/生态"),
        BLOCK("方块/UI"),
        MOD("模组/其他");

        final String label;

        FilterTab(String label) {
            this.label = label;
        }
    }

    private OpenTraitSeverScreenPacket data;
    private Screen returnScreen;
    private int panelX, panelY, panelW, panelH;
    private int cardX, cardY, cardW, cardH;
    private int cfgBtnX, cfgBtnY, cfgBtnW, cfgBtnH;
    private int selfBtnX, selfBtnY, selfBtnW, selfBtnH;
    private int barX, barY, barW, barH;
    private int tabY, tabH;
    private int listX, listY, listW, listH;
    private int scrollOffset = 0;

    private FilterTab activeTab = FilterTab.ALL;
    private String searchQuery = "";
    private EditBox searchBox;

    private boolean draggingSlash = false;
    private double slashStartX, slashStartY;
    private final List<float[]> slashHistory = new ArrayList<>();
    private long lastSlashFlashMs = 0L;
    private float flashX0, flashY0, flashX1, flashY1;

    private TraitSeverScreen(OpenTraitSeverScreenPacket data, Screen returnScreen) {
        super(Component.translatable("gui.abovethememe.trait_sever.title", data.entityName()));
        this.data = data;
        this.returnScreen = returnScreen;
    }

    public static void open(OpenTraitSeverScreenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_ENTITY && packet.entityId() < 0) {
            if (mc.screen instanceof TraitSeverScreen) {
                mc.setScreen(null);
            }
            return;
        }
        if (mc.screen instanceof TraitSeverScreen existing) {
            boolean sameTarget = existing.data.targetMode() == packet.targetMode()
                    && (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_WORLD
                        || (existing.data.entityId() == packet.entityId()
                            && existing.data.targetPos().equals(packet.targetPos())));
            existing.data = packet;
            existing.initLayout();
            if (!sameTarget) {
                existing.scrollOffset = 0;
                existing.activeTab = FilterTab.ALL;
                existing.searchQuery = "";
                if (existing.searchBox != null) {
                    existing.searchBox.setValue("");
                }
            }
            existing.clampScroll();
            return;
        }
        Screen ret = (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT
                && (mc.screen instanceof InventoryScreen || mc.screen instanceof CreativeModeInventoryScreen))
                ? mc.screen : null;
        mc.setScreen(new TraitSeverScreen(packet, ret));
    }

    @Override
    public void onClose() {
        if (returnScreen != null && Minecraft.getInstance().player != null) {
            Minecraft.getInstance().setScreen(returnScreen);
            return;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        initLayout();
        int searchW = Math.min(126, Math.max(82, listW / 3));
        int searchX = panelX + panelW - searchW - 12;
        int searchY = panelY + 7;
        searchBox = new EditBox(font, searchX, searchY, searchW, 13, Component.literal("搜索特性"));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("搜索特性..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(s -> {
            this.searchQuery = s == null ? "" : s;
            this.scrollOffset = 0;
            this.clampScroll();
        });
        addRenderableWidget(searchBox);
        clampScroll();
    }

    private void initLayout() {
        panelW = Math.max(240, Math.min(480, width - 16));
        panelH = Math.max(160, Math.min(312, height - 12));
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        cardX = panelX + 12;
        cardY = panelY + 36;
        cardW = 108;
        cardH = panelH - 48;

        selfBtnW = cardW - 12;
        selfBtnH = 16;
        selfBtnX = cardX + 6;
        selfBtnY = cardY + cardH - selfBtnH - 6;

        cfgBtnW = selfBtnW;
        cfgBtnH = 14;
        cfgBtnX = selfBtnX;
        cfgBtnY = selfBtnY - cfgBtnH - 4;

        int rightColX = panelX + 130;
        int rightColW = Math.max(80, panelW - 142);
        barX = rightColX;
        barY = panelY + 38;
        barW = Math.max(40, rightColW);
        barH = 20;

        boolean hasHealthBar = data.targetMode() == OpenTraitSeverScreenPacket.MODE_ENTITY
                || data.targetMode() == OpenTraitSeverScreenPacket.MODE_SELF;
        tabH = 14;
        tabY = hasHealthBar ? (barY + 25) : (panelY + 36);
        listX = rightColX;
        listY = tabY + tabH + 4;
        listW = rightColW;
        listH = Math.max(40, panelY + panelH - listY - 10);

        if (searchBox != null) {
            int searchW = Math.min(126, Math.max(82, listW / 3));
            searchBox.setX(panelX + panelW - searchW - 12);
            searchBox.setY(panelY + 7);
            searchBox.setWidth(searchW);
        }
    }

    private static boolean matchesTab(OpenTraitSeverScreenPacket.TraitEntry entry, FilterTab tab) {
        if (tab == FilterTab.ALL) {
            return true;
        }
        int kind = entry.kind();
        return switch (tab) {
            case ATTR -> kind == OpenTraitSeverScreenPacket.KIND_MOD_ATTRIBUTE
                    || kind == OpenTraitSeverScreenPacket.KIND_ITEM_ATTR
                    || kind == OpenTraitSeverScreenPacket.KIND_EQUIPMENT
                    || kind == OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT
                    || kind == OpenTraitSeverScreenPacket.KIND_ITEM_DURABILITY
                    || (kind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && entry.keyId() != null && entry.keyId().startsWith("item_prop:"))
                    || (kind == OpenTraitSeverScreenPacket.KIND_CORE_JSON
                        && (entry.traitBit() == ISeveredCapability.TRAIT_ATTRIBUTES
                            || entry.traitBit() == ISeveredCapability.TRAIT_IMMUNITIES
                            || entry.traitBit() == ISeveredCapability.TRAIT_PHYSICS));
            case SKILL -> kind == OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL
                    || kind == OpenTraitSeverScreenPacket.KIND_NATIVE_ON_HIT
                    || kind == OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE
                    || kind == OpenTraitSeverScreenPacket.KIND_FACTION_AFFINITY
                    || kind == OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT
                    || kind == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL
                    || kind == OpenTraitSeverScreenPacket.KIND_ITEM_FOOD
                    || (kind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && entry.keyId() != null
                        && (entry.keyId().startsWith("food_")
                            || entry.keyId().startsWith("pearl:")
                            || entry.keyId().startsWith("skill:")
                            || entry.keyId().startsWith("potion:")));
            case BLOCK -> kind == OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT
                    || kind == OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT
                    || kind == OpenTraitSeverScreenPacket.KIND_HUD_TRAIT
                    || (kind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && entry.keyId() != null && entry.keyId().startsWith("block_"));
            case MOD -> kind == OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC
                    || kind == OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT
                    || kind == OpenTraitSeverScreenPacket.KIND_SELF_BORROWED
                    || (kind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && entry.keyId() != null
                        && (entry.keyId().startsWith("item_power:")
                            || entry.keyId().startsWith("frame:")
                            || entry.keyId().startsWith("ungraft:")))
                    || (kind == OpenTraitSeverScreenPacket.KIND_CORE_JSON
                        && entry.traitBit() != ISeveredCapability.TRAIT_ATTRIBUTES
                        && entry.traitBit() != ISeveredCapability.TRAIT_IMMUNITIES
                        && entry.traitBit() != ISeveredCapability.TRAIT_PHYSICS);
            default -> true;
        };
    }

    private List<OpenTraitSeverScreenPacket.TraitEntry> getFilteredEntries() {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        for (OpenTraitSeverScreenPacket.TraitEntry entry : data.entries()) {
            if (!matchesTab(entry, activeTab)) {
                continue;
            }
            if (!q.isEmpty()) {
                String t = entry.title() == null ? "" : entry.title().toLowerCase(Locale.ROOT);
                String d = entry.detail() == null ? "" : entry.detail().toLowerCase(Locale.ROOT);
                String k = entry.keyId() == null ? "" : entry.keyId().toLowerCase(Locale.ROOT);
                if (!t.contains(q) && !d.contains(q) && !k.contains(q)) {
                    continue;
                }
            }
            out.add(entry);
        }
        return out;
    }

    private void clampScroll() {
        int maxScroll = Math.max(0, getFilteredEntries().size() * ROW_HEIGHT - listH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x55080D18);

        // Main Frosted Pixel-Glass Panel
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xCC0E172A);
        g.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + panelH - 1, 0x2292D8FF);
        g.fill(panelX, panelY, panelX + panelW, panelY + 1, 0xDDFFFFFF);
        g.fill(panelX, panelY + 1, panelX + 1, panelY + panelH, 0xBBFFFFFF);
        g.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, 0xBB8C75FF);

        // Header
        String modeTag = switch (data.targetMode()) {
            case OpenTraitSeverScreenPacket.MODE_BLOCK -> "方块机制";
            case OpenTraitSeverScreenPacket.MODE_ITEM_ENTITY,
                    OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,
                    OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT -> "物品机制";
            case OpenTraitSeverScreenPacket.MODE_SELF -> "自身已贴特性";
            case OpenTraitSeverScreenPacket.MODE_WORLD -> "世界与时空法则";
            default -> "实体解构";
        };
        String headerStr = Component.translatable("gui.abovethememe.trait_sever.header",
                modeTag + " · " + data.entityName(), data.modNamespace()).getString();
        int maxHeaderW = Math.max(40, (searchBox != null ? searchBox.getX() : (panelX + panelW - 94)) - (panelX + 12) - 6);
        String clippedHeader = font.plainSubstrByWidth(headerStr, maxHeaderW);
        g.drawString(font, clippedHeader, panelX + 12, panelY + 10, 0xFFF2FBFF);

        List<OpenTraitSeverScreenPacket.TraitEntry> entries = getFilteredEntries();
        String countHint = "显示 " + entries.size() + " / " + data.entries().size() + " 项 · 滚轮翻页 / 划砍或点 [切下]";
        g.drawString(font, countHint, panelX + 12, panelY + 22, 0xFF8BE5FF);

        // Left column preview card
        g.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0x8808101E);
        g.fill(cardX, cardY, cardX + cardW, cardY + 1, 0x7799E8FF);
        renderLeftPreviewCard(g, mouseX, mouseY);

        if (data.targetMode() == OpenTraitSeverScreenPacket.MODE_ENTITY
                || data.targetMode() == OpenTraitSeverScreenPacket.MODE_SELF) {
            renderSliceableHealthBar(g, mouseX, mouseY);
        }

        // Category Filter Tabs
        FilterTab[] tabs = FilterTab.values();
        int gap = 3;
        int tabW = (listW - gap * (tabs.length - 1)) / tabs.length;
        for (int ti = 0; ti < tabs.length; ti++) {
            int tx = listX + ti * (tabW + gap);
            boolean selected = tabs[ti] == activeTab;
            boolean hover = mouseX >= tx && mouseX <= tx + tabW && mouseY >= tabY && mouseY <= tabY + tabH;
            int fill = selected ? 0xBB254A78 : (hover ? 0x881A3352 : 0x660C1628);
            g.fill(tx, tabY, tx + tabW, tabY + tabH, fill);
            g.fill(tx, tabY, tx + tabW, tabY + 1, selected ? 0xFF7BE8FF : 0x5599D8FF);
            g.drawCenteredString(font, tabs[ti].label, tx + tabW / 2, tabY + 3,
                    selected ? 0xFFFFFFFF : 0xFF9AC8E8);
        }

        // Scrollable Trait List
        g.fill(listX, listY, listX + listW, listY + listH, 0x77091120);
        boolean needsScroll = entries.size() * ROW_HEIGHT > listH;
        int btnW = 42;
        int btnX = listX + listW - btnW - (needsScroll ? 10 : 6);
        int maxTextW = Math.max(40, btnX - (listX + 10) - 8);

        OpenTraitSeverScreenPacket.TraitEntry hoveredRow = null;
        boolean hoveringCutBtn = false;

        g.enableScissor(listX, listY, listX + listW, listY + listH);
        try {
            if (entries.isEmpty()) {
                g.drawCenteredString(font, "暂无可剥离的机制或特性", listX + listW / 2, listY + listH / 2 - 4, 0xFF7D859B);
            }

            for (int i = 0; i < entries.size(); i++) {
                int ry = listY + i * ROW_HEIGHT - scrollOffset;
                if (ry + ROW_HEIGHT < listY || ry > listY + listH) {
                    continue;
                }
                OpenTraitSeverScreenPacket.TraitEntry entry = entries.get(i);
                boolean rowHover = mouseX >= listX && mouseX <= listX + listW && mouseY >= Math.max(listY, ry) && mouseY < Math.min(listY + listH, ry + ROW_HEIGHT - 2);
                if (rowHover) {
                    hoveredRow = entry;
                }
                int bgCol = entry.severed() ? 0x661C1226 : (rowHover ? 0x881A3254 : 0x66122038);
                g.fill(listX + 2, ry + 1, listX + listW - (needsScroll ? 6 : 2), ry + ROW_HEIGHT - 2, bgCol);
                int accentCol = switch (entry.kind()) {
                    case OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT -> 0xFF66FFAA;
                    case OpenTraitSeverScreenPacket.KIND_EQUIPMENT -> 0xFFFFCC66;
                    case OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC -> 0xFFFF55AA;
                    case OpenTraitSeverScreenPacket.KIND_MOD_ATTRIBUTE -> 0xFFBB88FF;
                    case OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL -> 0xFFFF9944;
                    case OpenTraitSeverScreenPacket.KIND_MOD_NBT_TRAIT -> 0xFF44FFCC;
                    case OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT,
                            OpenTraitSeverScreenPacket.KIND_ITEM_ATTR,
                            OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT,
                            OpenTraitSeverScreenPacket.KIND_ITEM_DURABILITY,
                            OpenTraitSeverScreenPacket.KIND_ITEM_FOOD,
                            OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL -> 0xFFFFDD55;
                    case OpenTraitSeverScreenPacket.KIND_SELF_BORROWED -> 0xFFFF77EE;
                    case OpenTraitSeverScreenPacket.KIND_NATIVE_ON_HIT -> 0xFFFF4466;
                    case OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL -> 0xFFFFAA22;
                    case OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE -> 0xFF44EE99;
                    case OpenTraitSeverScreenPacket.KIND_FACTION_AFFINITY -> 0xFF55DDFF;
                    case OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT -> 0xFF66CCFF;
                    case OpenTraitSeverScreenPacket.KIND_HUD_TRAIT -> 0xFFFF8866;
                    default -> 0xFF66EEFF;
                };
                g.fill(listX + 2, ry + 1, listX + 5, ry + ROW_HEIGHT - 2, entry.severed() ? 0xFF554466 : accentCol);

                int titleCol = entry.severed() ? 0xFF7D859B : 0xFFF2FBFF;
                g.drawString(font, fitText(entry.title(), maxTextW), listX + 10, ry + 4, titleCol);
                if (!entry.detail().isEmpty()) {
                    g.drawString(font, fitText(entry.detail(), maxTextW), listX + 10, ry + 14,
                            entry.severed() ? 0xFF5D657A : 0xFF9AC8E8);
                }

                int btnY = ry + 4;
                int btnH = 15;
                if (entry.severed()) {
                    boolean locked = entry.keyId() != null && entry.keyId().startsWith("locked:");
                    g.drawCenteredString(font,
                            locked ? Component.translatable("gui.abovethememe.trait_sever.irreversible")
                                    : Component.translatable("gui.abovethememe.trait_sever.cut_done"),
                            btnX + btnW / 2, btnY + 3, locked ? 0xFFCC5555 : 0xFF887799);
                } else {
                    boolean btnHover = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
                    if (rowHover && btnHover) {
                        hoveringCutBtn = true;
                    }
                    g.fill(btnX, btnY, btnX + btnW, btnY + btnH, btnHover ? 0xCCF43F7A : 0x9935183C);
                    g.fill(btnX, btnY, btnX + btnW, btnY + 1, 0xEEFFFFFF);
                    g.drawCenteredString(font, Component.translatable("gui.abovethememe.trait_sever.cut_btn"),
                            btnX + btnW / 2, btnY + 3, 0xFFFFFFFF);
                }
            }
        } finally {
            g.disableScissor();
        }

        // Vertical scrollbar
        if (needsScroll) {
            int trackX = listX + listW - 4;
            int totalH = entries.size() * ROW_HEIGHT;
            int thumbH = Math.max(18, Math.round(listH * (listH / (float) totalH)));
            int maxScroll = Math.max(1, totalH - listH);
            int thumbY = listY + Math.round((listH - thumbH) * (scrollOffset / (float) maxScroll));
            g.fill(trackX, listY + 2, trackX + 2, listY + listH - 2, 0x55223344);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xDD7BE8FF);
        }

        renderSlashEffects(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);
        if (hoveredRow != null && !hoveringCutBtn) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(hoveredRow.title()).withStyle(ChatFormatting.AQUA));
            if (!hoveredRow.detail().isEmpty()) {
                tip.add(Component.literal(hoveredRow.detail()).withStyle(ChatFormatting.GRAY));
            }
            if (hoveredRow.severed()) {
                boolean locked = hoveredRow.keyId() != null && hoveredRow.keyId().startsWith("locked:");
                if (locked) {
                    tip.add(Component.literal("已达 100% 完全异化，彻底不可逆").withStyle(ChatFormatting.RED));
                }
            } else {
                tip.add(Component.literal("左键点击 [切下] 或按住左键在列表划砍剥离").withStyle(ChatFormatting.DARK_GRAY));
            }
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    private void renderLeftPreviewCard(GuiGraphics g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int mode = data.targetMode();
        if (mode == OpenTraitSeverScreenPacket.MODE_ENTITY || mode == OpenTraitSeverScreenPacket.MODE_SELF) {
            LivingEntity previewEntity = null;
            if (mode == OpenTraitSeverScreenPacket.MODE_SELF) {
                previewEntity = mc.player;
            } else if (mc.level != null) {
                Entity ent = mc.level.getEntity(data.entityId());
                if (ent instanceof LivingEntity l && l.isAlive()) {
                    previewEntity = l;
                }
            }
            if (previewEntity != null) {
                float prevBody = previewEntity.yBodyRot;
                float prevBodyO = previewEntity.yBodyRotO;
                float prevYaw = previewEntity.getYRot();
                float prevYawO = previewEntity.yRotO;
                float prevPitch = previewEntity.getXRot();
                float prevPitchO = previewEntity.xRotO;
                float prevHead = previewEntity.yHeadRot;
                float prevHeadO = previewEntity.yHeadRotO;
                g.flush();
                GuiGraphics isolatedG = new GuiGraphics(mc, g.bufferSource());
                isolatedG.pose().last().pose().set(g.pose().last().pose());
                isolatedG.pose().last().normal().set(g.pose().last().normal());
                try {
                    float scale = Mth.clamp(48.0f / Math.max(0.85f, previewEntity.getBbHeight()), 14.0f, 50.0f);
                    InventoryScreen.renderEntityInInventoryFollowsMouse(
                            isolatedG, cardX + cardW / 2, cardY + Math.round(cardH * 0.62f), Math.round(scale),
                            (cardX + cardW / 2.0f) - mouseX,
                            (cardY + cardH * 0.42f) - mouseY,
                            previewEntity
                    );
                } catch (Throwable ignored) {
                } finally {
                    try {
                        isolatedG.flush();
                    } catch (Throwable ignoredFlush) {
                    }
                    mc.getEntityRenderDispatcher().setRenderShadow(true);
                    Lighting.setupFor3DItems();
                    previewEntity.yBodyRot = prevBody;
                    previewEntity.yBodyRotO = prevBodyO;
                    previewEntity.setYRot(prevYaw);
                    previewEntity.yRotO = prevYawO;
                    previewEntity.setXRot(prevPitch);
                    previewEntity.xRotO = prevPitchO;
                    previewEntity.yHeadRot = prevHead;
                    previewEntity.yHeadRotO = prevHeadO;
                }
            }
            if (mode == OpenTraitSeverScreenPacket.MODE_ENTITY || mode == OpenTraitSeverScreenPacket.MODE_SELF) {
                String hpLine = String.format(Locale.ROOT, "%.1f / %.1f HP", data.currentHp(), data.maxHp());
                g.drawCenteredString(font, hpLine, cardX + cardW / 2, cfgBtnY - 22, 0xFFFFFFFF);
                if (data.maxHealthCutFactor() < 0.995) {
                    String cutInfo = String.format(Locale.ROOT, "剩余上限 %.0f%%", data.maxHealthCutFactor() * 100.0);
                    g.drawCenteredString(font, cutInfo, cardX + cardW / 2, cfgBtnY - 12, 0xFFFF88DD);
                } else if (mode == OpenTraitSeverScreenPacket.MODE_SELF) {
                    g.drawCenteredString(font, "自身面板 · 可切血条/模式/背包", cardX + cardW / 2, cfgBtnY - 12, 0xFFFF88EE);
                }
            }
        } else {
            ItemStack preview = data.previewItem();
            if (!preview.isEmpty()) {
                g.pose().pushPose();
                try {
                    float cx = cardX + cardW / 2.0f;
                    float cy = cardY + cardH * 0.36f;
                    g.pose().translate(cx - 24.0f, cy - 24.0f, 100.0f);
                    g.pose().scale(3.0f, 3.0f, 1.0f);
                    g.renderItem(preview, 0, 0);
                } finally {
                    g.pose().popPose();
                }
            }
            if (mode == OpenTraitSeverScreenPacket.MODE_BLOCK) {
                BlockPos p = data.targetPos();
                g.drawCenteredString(font, p.getX() + "," + p.getY() + "," + p.getZ(),
                        cardX + cardW / 2, cfgBtnY - 12, 0xFFFFDD66);
            } else {
                String slotLbl = switch (mode) {
                    case OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM -> "副手物品";
                    case OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT -> "背包物品";
                    case OpenTraitSeverScreenPacket.MODE_WORLD -> "世界与时空规则";
                    default -> "掉落物品";
                };
                g.drawCenteredString(font, slotLbl, cardX + cardW / 2, cfgBtnY - 12, 0xFF8BE5FF);
            }
        }

        boolean cfgHover = mouseX >= cfgBtnX && mouseX <= cfgBtnX + cfgBtnW
                && mouseY >= cfgBtnY && mouseY <= cfgBtnY + cfgBtnH;
        g.fill(cfgBtnX, cfgBtnY, cfgBtnX + cfgBtnW, cfgBtnY + cfgBtnH, cfgHover ? 0xCC224A72 : 0x9916243E);
        g.fill(cfgBtnX, cfgBtnY, cfgBtnX + cfgBtnW, cfgBtnY + 1, 0xCC7BE8FF);
        g.drawCenteredString(font, "客户端设置", cfgBtnX + cfgBtnW / 2, cfgBtnY + 3, 0xFF9CE4FF);

        if (mode != OpenTraitSeverScreenPacket.MODE_SELF) {
            boolean btnHover = mouseX >= selfBtnX && mouseX <= selfBtnX + selfBtnW
                    && mouseY >= selfBtnY && mouseY <= selfBtnY + selfBtnH;
            g.fill(selfBtnX, selfBtnY, selfBtnX + selfBtnW, selfBtnY + selfBtnH, btnHover ? 0xCC7B3FE4 : 0x99252E4A);
            g.fill(selfBtnX, selfBtnY, selfBtnX + selfBtnW, selfBtnY + 1, 0xCC99E8FF);
            g.drawCenteredString(font, "管理/切回自身特性", selfBtnX + selfBtnW / 2, selfBtnY + 4, 0xFFFFFFFF);
        } else if (hasPeelableSelfEntry()) {
            boolean btnHover = mouseX >= selfBtnX && mouseX <= selfBtnX + selfBtnW
                    && mouseY >= selfBtnY && mouseY <= selfBtnY + selfBtnH;
            g.fill(selfBtnX, selfBtnY, selfBtnX + selfBtnW, selfBtnY + selfBtnH, btnHover ? 0xCCF43F7A : 0x994A193A);
            g.fill(selfBtnX, selfBtnY, selfBtnX + selfBtnW, selfBtnY + 1, 0xEEFF99CC);
            g.drawCenteredString(font, "一键取回全部", selfBtnX + selfBtnW / 2, selfBtnY + 4, 0xFFFFFFFF);
        }
    }

    private void renderSliceableHealthBar(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(barX, barY, barX + barW, barY + barH, 0xDD0A101E);
        g.fill(barX, barY, barX + barW, barY + 1, 0xAAFFFFFF);
        g.fill(barX, barY + barH - 1, barX + barW, barY + barH, 0xAAFFFFFF);

        float ratio = Mth.clamp(data.currentHp() / Math.max(1.0f, data.maxHp()), 0.0f, 1.0f);
        int fillW = Math.round((barW - 4) * ratio);
        g.fill(barX + 2, barY + 2, barX + 2 + fillW, barY + barH - 2, 0xFF000000 | data.barColor());
        g.fill(barX + 2, barY + 2, barX + 2 + fillW, barY + 5, 0x55FFFFFF);

        if (mouseX >= barX && mouseX <= barX + barW && mouseY >= barY && mouseY <= barY + barH) {
            float cutFrac = Mth.clamp((barX + barW - mouseX) / (float) barW, 0.05f, 1.0f);
            float cutHp = Math.max(1.0f, data.currentHp() * cutFrac);
            g.fill(mouseX - 1, barY - 4, mouseX + 1, barY + barH + 4, 0xFFFFFFFF);
            g.fill(mouseX - 2, barY - 3, mouseX + 2, barY + barH + 3, 0x8866EEFF);
            String preview = String.format(Locale.ROOT, "切下 %.1f HP (%d%%)", cutHp, Math.round(cutFrac * 100.0f));
            g.drawCenteredString(font, preview, barX + barW / 2, barY - 11, 0xFF77EEFF);
        } else {
            g.drawCenteredString(font, Component.translatable("gui.abovethememe.trait_sever.hp_hint"),
                    barX + barW / 2, barY + 6, 0xFFFFFFFF);
        }
    }

    private void renderSlashEffects(GuiGraphics g, int mouseX, int mouseY) {
        if (draggingSlash) {
            drawSimpleLine(g, (float) slashStartX, (float) slashStartY, mouseX, mouseY, 0xEE77EEFF);
        }
        long elapsed = System.currentTimeMillis() - lastSlashFlashMs;
        if (elapsed >= 0 && elapsed < 320L) {
            int a = Math.round((1.0f - elapsed / 320.0f) * 240.0f);
            drawSimpleLine(g, flashX0, flashY0, flashX1, flashY1, (a << 24) | 0xFFFFFF);
        }
    }

    private static void drawSimpleLine(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        float dist = (float) Math.hypot(x1 - x0, y1 - y0);
        int steps = Math.max(1, Math.min(80, Math.round(dist / 3.0f)));
        for (int i = 0; i <= steps; i++) {
            float u = i / (float) steps;
            int px = Math.round(Mth.lerp(u, x0, x1));
            int py = Math.round(Mth.lerp(u, y0, y1));
            g.fill(px - 1, py - 1, px + 2, py + 2, color);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (mouseY >= tabY && mouseY <= tabY + tabH && mouseX >= listX && mouseX <= listX + listW) {
            FilterTab[] tabs = FilterTab.values();
            int gap = 3;
            int tabW = (listW - gap * (tabs.length - 1)) / tabs.length;
            for (int ti = 0; ti < tabs.length; ti++) {
                int tx = listX + ti * (tabW + gap);
                if (mouseX >= tx && mouseX <= tx + tabW) {
                    activeTab = tabs[ti];
                    scrollOffset = 0;
                    clampScroll();
                    return true;
                }
            }
        }
        if (mouseX >= cfgBtnX && mouseX <= cfgBtnX + cfgBtnW
                && mouseY >= cfgBtnY && mouseY <= cfgBtnY + cfgBtnH) {
            Minecraft.getInstance().setScreen(new OobClientConfigScreen(this));
            return true;
        }
        if (data.targetMode() != OpenTraitSeverScreenPacket.MODE_SELF
                && mouseX >= selfBtnX && mouseX <= selfBtnX + selfBtnW
                && mouseY >= selfBtnY && mouseY <= selfBtnY + selfBtnH) {
            playSlashFeedback(selfBtnX, selfBtnY + selfBtnH * 0.5f, selfBtnX + selfBtnW, selfBtnY + selfBtnH * 0.5f);
            ModNetwork.sendToServer(new SeverTraitRequestPacket(
                    data.targetMode(), data.entityId(), data.targetPos(),
                    SeverTraitRequestPacket.ACTION_SWITCH_SELF, 0, "", 0.0f
            ));
            return true;
        }
        if (data.targetMode() == OpenTraitSeverScreenPacket.MODE_SELF
                && hasPeelableSelfEntry()
                && mouseX >= selfBtnX && mouseX <= selfBtnX + selfBtnW
                && mouseY >= selfBtnY && mouseY <= selfBtnY + selfBtnH) {
            playSlashFeedback(selfBtnX, selfBtnY + selfBtnH * 0.5f, selfBtnX + selfBtnW, selfBtnY + selfBtnH * 0.5f);
            ModNetwork.sendToServer(new SeverTraitRequestPacket(
                    data.targetMode(), data.entityId(), data.targetPos(),
                    SeverTraitRequestPacket.ACTION_PEEL_ALL_SELF, 0, "", 0.0f
            ));
            return true;
        }
        if ((data.targetMode() == OpenTraitSeverScreenPacket.MODE_ENTITY
                || data.targetMode() == OpenTraitSeverScreenPacket.MODE_SELF)
                && mouseX >= barX && mouseX <= barX + barW && mouseY >= barY && mouseY <= barY + barH) {
            float cutFrac = Mth.clamp((float) ((barX + barW - mouseX) / barW), 0.05f, 1.0f);
            fireCutHealthBar(cutFrac, (float) mouseX, (float) (barY - 6), (float) mouseX, (float) (barY + barH + 6));
            return true;
        }

        if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listY && mouseY <= listY + listH) {
            int relY = (int) (mouseY - listY + scrollOffset);
            int idx = relY / ROW_HEIGHT;
            List<OpenTraitSeverScreenPacket.TraitEntry> entries = getFilteredEntries();
            if (idx >= 0 && idx < entries.size()) {
                OpenTraitSeverScreenPacket.TraitEntry entry = entries.get(idx);
                boolean needsScroll = entries.size() * ROW_HEIGHT > listH;
                int btnW = 42;
                int btnX = listX + listW - btnW - (needsScroll ? 10 : 6);
                if (!entry.severed() && mouseX >= btnX && mouseX <= btnX + btnW) {
                    int ry = listY + idx * ROW_HEIGHT - scrollOffset;
                    fireCutEntry(entry, listX + 4, ry + 12, listX + listW - 4, ry + 12);
                    return true;
                }
            }
            draggingSlash = true;
            slashStartX = mouseX;
            slashStartY = mouseY;
            slashHistory.clear();
            slashHistory.add(new float[]{(float) mouseX, (float) mouseY});
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingSlash && button == 0) {
            slashHistory.add(new float[]{(float) mouseX, (float) mouseY});
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingSlash && button == 0) {
            draggingSlash = false;
            double len = Math.hypot(mouseX - slashStartX, mouseY - slashStartY);
            if (len >= 22.0) {
                double minY = Math.min(slashStartY, mouseY);
                double maxY = Math.max(slashStartY, mouseY);
                double minX = Math.min(slashStartX, mouseX);
                double maxX = Math.max(slashStartX, mouseX);
                if (maxY >= listY && minY <= listY + listH && maxX >= listX && minX <= listX + listW) {
                    List<OpenTraitSeverScreenPacket.TraitEntry> entries = getFilteredEntries();
                    int maxCut = data.targetMode() == OpenTraitSeverScreenPacket.MODE_WORLD ? 1 : 6;
                    List<OpenTraitSeverScreenPacket.TraitEntry> toCut = new ArrayList<>();
                    for (int idx = 0; idx < entries.size() && toCut.size() < maxCut; idx++) {
                        int ry = listY + idx * ROW_HEIGHT - scrollOffset;
                        int rowTop = Math.max(listY, ry);
                        int rowBot = Math.min(listY + listH, ry + ROW_HEIGHT - 2);
                        if (rowBot > rowTop && rowBot >= minY && rowTop <= maxY && !entries.get(idx).severed()) {
                            toCut.add(entries.get(idx));
                        }
                    }
                    // Send ungraft:<idx> from highest index to lowest so earlier removals don't shift later indices
                    toCut.sort((a, b) -> Integer.compare(parseUngraftOrder(b.keyId()), parseUngraftOrder(a.keyId())));
                    for (OpenTraitSeverScreenPacket.TraitEntry cut : toCut) {
                        fireCutEntry(cut, (float) slashStartX, (float) slashStartY, (float) mouseX, (float) mouseY);
                    }
                    if (!toCut.isEmpty()) {
                        return true;
                    }
                }
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private static int parseUngraftOrder(String keyId) {
        if (keyId != null && keyId.startsWith("ungraft:")) {
            try {
                return Integer.parseInt(keyId.substring("ungraft:".length()));
            } catch (NumberFormatException ignored) {
            }
        }
        return -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scrollOffset -= (int) (delta * 20.0);
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                searchBox.setFocused(false);
                return true;
            }
            if (searchBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean hasPeelableSelfEntry() {
        return data.entries().stream().anyMatch(e -> !e.severed() && e.kind() == OpenTraitSeverScreenPacket.KIND_SELF_BORROWED);
    }

    private String fitText(String text, int maxWidth) {
        if (text == null || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        return font.plainSubstrByWidth(text, Math.max(12, maxWidth - font.width("..."))) + "...";
    }

    private void fireCutHealthBar(float cutFrac, float x0, float y0, float x1, float y1) {
        playSlashFeedback(x0, y0, x1, y1);
        ModNetwork.sendToServer(new SeverTraitRequestPacket(
                data.targetMode(), data.entityId(), data.targetPos(),
                SeverTraitRequestPacket.ACTION_HEALTH_BAR, 0, "", cutFrac
        ));
    }

    private void fireCutEntry(OpenTraitSeverScreenPacket.TraitEntry entry, float x0, float y0, float x1, float y1) {
        playSlashFeedback(x0, y0, x1, y1);
        ModNetwork.sendToServer(new SeverTraitRequestPacket(
                data.targetMode(), data.entityId(), data.targetPos(),
                entry.kind(), entry.traitBit(), entry.keyId(), 0.0f
        ));
    }

    private void playSlashFeedback(float x0, float y0, float x1, float y1) {
        lastSlashFlashMs = System.currentTimeMillis();
        flashX0 = x0;
        flashY0 = y0;
        flashX1 = x1;
        flashY1 = y1;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.GLASS_BREAK, 0.8f, 1.45f);
            mc.player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.55f);
        }
    }
}

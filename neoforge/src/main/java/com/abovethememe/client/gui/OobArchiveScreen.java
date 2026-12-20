package com.abovethememe.client.gui;

import com.abovethememe.client.gui.OobArchiveRepository.ArchiveBlock;
import com.abovethememe.client.gui.OobArchiveRepository.ArchiveEntry;
import com.abovethememe.client.gui.OobArchiveRepository.BlockKind;
import com.abovethememe.client.gui.OobArchiveRepository.TruthLayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * OOB-CN Headquarters Anomaly Archive Terminal GUI.
 */
public class OobArchiveScreen extends Screen {

    private static final int COL_BG = 0xD308141A;
    private static final int COL_NAVY = 0xF20B1D23;
    private static final int COL_PANEL = 0xBA0C1B22;
    private static final int COL_SURFACE = 0xA5142A30;
    private static final int COL_BORDER = 0xBC28505A;
    private static final int COL_TEXT = 0xFFE0EFEE;
    private static final int COL_MUTED = 0xFF9CB4B8;
    private static final int COL_ACCENT = 0xFF8CE6D2;
    private static final int COL_CONCEPT = 0xFF9B8ABF;
    private static final int COL_DANGER = 0xFFC06056;
    private static final int COL_SUCCESS = 0xFF7DAB7A;

    private final FieldDesk desk = new FieldDesk();
    private boolean field;

    public static void deliver(net.minecraft.nbt.CompoundTag data) {
        var screen=Minecraft.getInstance().screen;
        if(screen instanceof OobArchiveScreen archive) archive.receive(data);
        if(screen instanceof HandoverScreen handover) handover.receive(data);
    }

    void receive(net.minecraft.nbt.CompoundTag data) {
        desk.receive(data);
    }

    @Override protected void init() {
        computeLayout();
        desk.pictures();
        if(!entries.isEmpty()) desk.select(entries.get(Mth.clamp(selectedIndex,0,entries.size()-1)).id());
    }

    private List<ArchiveEntry> entries = OobArchiveRepository.getEntries();
    private int selectedIndex = 1; // Default directly to OOB-概念刀
    private TruthLayer activeLayer = TruthLayer.SURFACE;
    private int scrollPx = 0;
    private int maxScrollPx = 0;
    private int sidebarScrollPx = 0;
    private int maxSidebarScrollPx = 0;

    private boolean clearanceUnlocked = false;
    private long decryptStartMs = 0L;

    // Layout rects cached each frame for accurate mouse hit-testing
    private int frameL, frameT, frameR, frameB;
    private int sideL, sideT, sideR, sideB;
    private int mainL, mainR, tabT, tabB, viewT, viewB;
    private int verifyBtnX, verifyBtnY, verifyBtnW, verifyBtnH;
    private int closeBtnX, closeBtnY, closeBtnW, closeBtnH;

    private Screen parent;

    public OobArchiveScreen(String firstEntry, Screen parent) {
        this();
        this.parent=parent;
        for (int i=0; i<entries.size(); i++) {
            if (entries.get(i).id().equals(firstEntry)) {
                selectedIndex=i;
                sidebarScrollPx=Math.max(0,(i-2)*31);
                break;
            }
        }
    }

    public OobArchiveScreen() {
        super(Component.translatable("gui.abovethememe.oob_archive.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    private void computeLayout() {
        int pad = Math.max(4, Math.min(22, Math.min(width, height) / 20));
        frameL = pad;
        frameT = pad;
        frameR = width - pad;
        frameB = height - pad;

        int sideW = Math.max(78, Math.min(156, (frameR - frameL) / 4));
        sideL = frameL + 8;
        sideT = frameT + 30;
        sideR = sideL + sideW;
        sideB = frameB - 20;

        mainL = sideR + 8;
        mainR = frameR - 8;
        tabT = frameT + 78;
        tabB = tabT + 18;
        viewT = tabB + 4;
        viewB = frameB - 20;

        closeBtnW = 40;
        closeBtnH = 16;
        closeBtnX = frameR - closeBtnW - 8;
        closeBtnY = frameT + 5;

        verifyBtnW = Math.min(108,Math.max(78,width / 4));
        verifyBtnH = 16;
        verifyBtnX = closeBtnX - verifyBtnW - 6;
        verifyBtnY = frameT + 5;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        this.entries = OobArchiveRepository.getEntries();
        computeLayout();

        if (entries.isEmpty()) {
            return;
        }
        selectedIndex = Mth.clamp(selectedIndex, 0, entries.size() - 1);
        ArchiveEntry entry = entries.get(selectedIndex);
        desk.select(entry.id());
        if(!desk.available()) field=false;
        long now = System.currentTimeMillis();
        float decryptProgress = 1.0f;
        if (clearanceUnlocked && decryptStartMs > 0L) {
            decryptProgress = Mth.clamp((now - decryptStartMs) / 450.0f, 0.0f, 1.0f);
        }

        // Outer OOB Terminal Shell
        g.fill(frameL, frameT, frameR, frameB, COL_BG);
        drawBorder(g, frameL, frameT, frameR, frameB, COL_BORDER);
        g.fill(frameL + 1, frameT + 1, frameR - 1, frameT + 2, 0x338CE6D2);

        // Top Bar
        g.fill(frameL + 1, frameT + 1, frameR - 1, frameT + 25, COL_NAVY);
        g.fill(frameL + 1, frameT + 25, frameR - 1, frameT + 26, COL_BORDER);
        g.drawString(font, "OOB-CN   /   现场档案", frameL + 10, frameT + 9, COL_ACCENT, false);

        int titleEnd = frameL + 14 + font.width("OOB-CN   /   现场档案");
        if (verifyBtnX - titleEnd > 110) {
            float breath = 0.65f + 0.35f * Mth.sin(now * 0.0018f);
            int dotCol = ((int) (breath * 255) << 24) | (clearanceUnlocked ? 0x9B8ABF : 0x7DAB7A);
            g.fill(titleEnd + 6, frameT + 11, titleEnd + 10, frameT + 15, dotCol);
            g.drawString(font, "小时  ·  在线", titleEnd + 14, frameT + 9, COL_MUTED, false);
        }

        // Verify Clearance / Close buttons
        boolean hoverVerify = inRect(mouseX, mouseY, verifyBtnX, verifyBtnY, verifyBtnW, verifyBtnH);
        int vBg = clearanceUnlocked ? 0x339B8ABF : (hoverVerify ? 0x338CE6D2 : COL_SURFACE);
        int vBorder = clearanceUnlocked ? COL_CONCEPT : COL_ACCENT;
        g.fill(verifyBtnX, verifyBtnY, verifyBtnX + verifyBtnW, verifyBtnY + verifyBtnH, vBg);
        drawBorder(g, verifyBtnX, verifyBtnY, verifyBtnX + verifyBtnW, verifyBtnY + verifyBtnH, vBorder);
        String vLabel = clearanceUnlocked
                ? (decryptProgress < 1.0f ? "核验解密中 " + Math.round(decryptProgress * 100) + "%" : "O4  核验完成")
                : "核验权限";
        g.drawCenteredString(font, vLabel, verifyBtnX + verifyBtnW / 2, verifyBtnY + 4, clearanceUnlocked ? COL_CONCEPT : COL_ACCENT);

        boolean hoverClose = inRect(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH);
        g.fill(closeBtnX, closeBtnY, closeBtnX + closeBtnW, closeBtnY + closeBtnH, hoverClose ? 0x44C06056 : COL_SURFACE);
        drawBorder(g, closeBtnX, closeBtnY, closeBtnX + closeBtnW, closeBtnY + closeBtnH, hoverClose ? COL_DANGER : COL_BORDER);
        g.drawCenteredString(font, parent==null ? "关闭" : "返回", closeBtnX + closeBtnW / 2, closeBtnY + 4, COL_TEXT);

        // Left Sidebar (Archive List)
        g.fill(sideL, sideT, sideR, sideB, COL_PANEL);
        drawBorder(g, sideL, sideT, sideR, sideB, COL_BORDER);
        int rowH = 28;
        int totalSideH = Math.max(0, entries.size() * (rowH + 3) + 7);
        int sideVisH = Math.max(1, sideB - sideT - 2);
        maxSidebarScrollPx = Math.max(0, totalSideH - sideVisH);
        sidebarScrollPx = Mth.clamp(sidebarScrollPx, 0, maxSidebarScrollPx);

        boolean cursorInSidebar = inRect(mouseX, mouseY, sideL + 1, sideT + 1, sideR - sideL - 2, sideB - sideT - 2);
        g.enableScissor(sideL + 1, sideT + 1, sideR - 1, sideB - 1);
        try {
            int sy = sideT + 5 - sidebarScrollPx;
            for (int i = 0; i < entries.size(); i++) {
                ArchiveEntry item = entries.get(i);
                boolean sel = i == selectedIndex;
                boolean hov = cursorInSidebar && inRect(mouseX, mouseY, sideL + 2, sy, sideR - sideL - 4, rowH);
                if (sel) {
                    g.fill(sideL + 2, sy, sideR - 2, sy + rowH, 0x228CE6D2);
                    g.fill(sideL + 2, sy, sideL + 4, sy + rowH, COL_ACCENT);
                } else if (hov) {
                    g.fill(sideL + 2, sy, sideR - 2, sy + rowH, 0x148CE6D2);
                }
                if (desk.known(item.id())) g.fill(sideR-9,sy+5,sideR-6,sy+8,COL_ACCENT);
            g.fill(sideL + 6, sy + 5, sideL + 8, sy + rowH - 5, 0xFF000000 | item.tierColorRgb());
                g.drawString(font, font.plainSubstrByWidth(item.code(), sideR - sideL - 18), sideL + 12, sy + 4,
                        sel ? COL_ACCENT : COL_TEXT, false);
                g.drawString(font, font.plainSubstrByWidth(item.title(), sideR - sideL - 18), sideL + 12, sy + 15,
                        COL_MUTED, false);
                sy += rowH + 3;
            }
        } finally {
            g.disableScissor();
        }
        if (maxSidebarScrollPx > 0) {
            int barH = Math.max(12, sideVisH * sideVisH / Math.max(1, totalSideH));
            int barY = sideT + 1 + (int) ((sideVisH - barH) * (sidebarScrollPx / (float) maxSidebarScrollPx));
            g.fill(sideR - 4, sideT + 2, sideR - 2, sideB - 2, 0x338CE6D2);
            g.fill(sideR - 4, barY, sideR - 2, barY + barH, COL_ACCENT);
        }

        // Right Classification Header Card
        int headT = frameT + 30;
        int headB = headT + 44;
        g.fill(mainL, headT, mainR, headB, COL_PANEL);
        drawBorder(g, mainL, headT, mainR, headB, COL_BORDER);
        int tierCol = 0xFF000000 | entry.tierColorRgb();
        String badgeTxt = " " + entry.tierLabel() + " ";
        int badgeW = font.width(badgeTxt) + 4;
        g.fill(mainR - badgeW - 6, headT + 5, mainR - 6, headT + 17, 0x33000000 | entry.tierColorRgb());
        drawBorder(g, mainR - badgeW - 6, headT + 5, mainR - 6, headT + 17, tierCol);
        g.drawString(font, badgeTxt, mainR - badgeW - 4, headT + 7, COL_TEXT, false);

        boolean wide = mainR-mainL > 242;
        if (wide) desk.specimen(g,mainL+23,headT+22);
        int headerX = mainL+(wide?44:8);
        String fullTitle = entry.code().contains(entry.title()) ? entry.code() : entry.code() + "    " + entry.title();
        g.drawString(font, font.plainSubstrByWidth(fullTitle, mainR - headerX - badgeW - 10), headerX, headT + 7, COL_TEXT, false);
        String meta = "信息深度：" + entry.infoDepth() + "   |   密级：" + entry.clearanceLabel();
        g.drawString(font, font.plainSubstrByWidth(meta, mainR - headerX - 8), headerX, headT + 20, COL_ACCENT, false);
        g.drawString(font, font.plainSubstrByWidth("判定依据：" + entry.judgeBasis(), mainR - headerX - 8), headerX, headT + 32, COL_MUTED, false);

        // All four source layers remain accessible alongside the field notes.
        TruthLayer[] layers = TruthLayer.values();
        int totalTabW = mainR - mainL;
        int tabs = layers.length+(desk.available()?1:0);
        int oneTabW = totalTabW / tabs;
        for (int i = 0; i < tabs; i++) {
            int tx0 = mainL + i * oneTabW;
            int tx1 = (i == tabs - 1) ? mainR : (tx0 + oneTabW);
            boolean active = i==layers.length ? field : !field && layers[i] == activeLayer;
            boolean hov = inRect(mouseX, mouseY, tx0, tabT, tx1 - tx0, tabB - tabT);
            g.fill(tx0, tabT, tx1, tabB, active ? 0x1B8CE6D2 : (hov ? 0x108CE6D2 : COL_SURFACE));
            g.fill(tx0, tabB - (active ? 2 : 1), tx1, tabB, active ? COL_ACCENT : COL_BORDER);
            g.drawCenteredString(font, i==layers.length ? "现场" : layers[i].label(), (tx0 + tx1) / 2, tabT + 5,
                    active ? COL_ACCENT : (hov ? COL_TEXT : COL_MUTED));
        }

        // The field book shares the same scissor, scrolling and font scale as the text.
        g.fill(mainL, viewT, mainR, viewB, COL_PANEL);
        drawBorder(g, mainL, viewT, mainR, viewB, COL_BORDER);
        renderReadingContent(g, entry.getLayerBlocks(activeLayer), decryptProgress);

        g.fill(frameL + 1, frameB - 17, frameR - 1, frameB - 1, COL_NAVY);
        g.fill(frameL + 1, frameB - 18, frameR - 1, frameB - 17, COL_BORDER);
        String status=field?"个人记录   /   点击相片翻看":"滚轮翻阅   ·   Esc 返回";
        if(!desk.receipt().isEmpty()) status=desk.receipt();
        int end=field ? frameR-198 : frameR-16;
        g.drawString(font,font.plainSubstrByWidth(status,Math.max(32,end-frameL-12)),frameL+10,frameB-13,COL_MUTED,false);
        if(field) {
            g.drawString(font,"投影",frameR-185,frameB-13,COL_ACCENT,false);
            g.drawString(font,desk.mimic()?(desk.original()?"返回":"核对原文"):"刷新",frameR-136,frameB-13,COL_MUTED,false);
            g.drawString(font,"写交接笔记",frameR-66,frameB-13,COL_ACCENT,false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderReadingContent(GuiGraphics g, List<ArchiveBlock> blocks, float decryptProgress) {
        int textLeft = mainL + 10;
        int textWidth = Math.max(80, mainR - mainL - 26);
        int viewH = Math.max(20, viewB - viewT - 8);

        g.enableScissor(mainL + 2, viewT + 2, mainR - 8, viewB - 2);
        int y = viewT + 8 - scrollPx;
        int contentStart = y;
        try {
            if (field) y=desk.draw(g,textLeft,y,textWidth);
            else for (ArchiveBlock block : blocks) {
                if (block.kind() == BlockKind.DIVIDER) {
                    g.fill(textLeft, y + 3, textLeft + textWidth, y + 4, COL_BORDER);
                    y += 10;
                    continue;
                }

                if (block.redacted() && (!clearanceUnlocked || decryptProgress < 0.99f)) {
                    int boxH = 22;
                    g.fill(textLeft, y, textLeft + textWidth, y + boxH, 0xFF050505);
                    drawBorder(g, textLeft, y, textLeft + textWidth, y + boxH, COL_DANGER);
                    if (!clearanceUnlocked) {
                        g.fill(textLeft + 6, y + 6, textLeft + Math.min(textWidth - 10, 140), y + 15, 0xFF000000);
                        g.drawString(font, font.plainSubstrByWidth("未核验    ·    点击上方核验权限",textWidth-15), textLeft + 8, y + 7, COL_DANGER, false);
                    } else {
                        int barW = Math.round((textWidth - 4) * decryptProgress);
                        g.fill(textLeft + 2, y + 2, textLeft + 2 + barW, y + boxH - 2, 0x449B8ABF);
                        g.drawString(font, "小时  ·  核验中 " + Math.round(decryptProgress * 100) + "%", textLeft + 8, y + 7, COL_CONCEPT, false);
                    }
                    y += boxH + 6;
                    continue;
                }

                switch (block.kind()) {
                    case HEADING -> {
                        g.drawString(font, block.text(), textLeft, y, COL_ACCENT, false);
                        g.fill(textLeft, y + 10, textLeft + Math.min(textWidth, font.width(block.text()) + 16), y + 11, 0x668CE6D2);
                        y += 16;
                    }
                    case NOTE -> {
                        int borderCol = block.redacted() ? COL_CONCEPT : COL_BORDER;
                        int txtCol = block.redacted() ? COL_CONCEPT : COL_MUTED;
                        List<FormattedCharSequence> lines = font.split(Component.literal(block.text()), textWidth - 10);
                        int blockH = lines.size() * 11;
                        g.fill(textLeft + 1, y, textLeft + 3, y + blockH, borderCol);
                        for (FormattedCharSequence line : lines) {
                            g.drawString(font, line, textLeft + 9, y, txtCol, false);
                            y += 11;
                        }
                        y += 5;
                    }
                    case BULLET -> {
                        List<FormattedCharSequence> lines = font.split(Component.literal("· " + block.text()), textWidth);
                        int txtCol = block.redacted() ? 0xFFD9C7FF : COL_TEXT;
                        for (FormattedCharSequence line : lines) {
                            g.drawString(font, line, textLeft, y, txtCol, false);
                            y += 11;
                        }
                        y += 3;
                    }
                    case PARAGRAPH -> {
                        int wrapW = block.redacted() ? Math.max(40, textWidth - 8) : textWidth;
                        List<FormattedCharSequence> lines = font.split(Component.literal(block.text()), wrapW);
                        if (block.redacted()) {
                            g.fill(textLeft + 1, y, textLeft + 3, y + lines.size() * 11, COL_CONCEPT);
                        }
                        int xOff = block.redacted() ? textLeft + 8 : textLeft;
                        int txtCol = block.redacted() ? 0xFFE5DCFF : COL_TEXT;
                        for (FormattedCharSequence line : lines) {
                            g.drawString(font, line, xOff, y, txtCol, false);
                            y += 11;
                        }
                        y += 5;
                    }
                }
            }
        } finally {
            g.disableScissor();
        }

        int totalHeight = y - contentStart;
        maxScrollPx = Math.max(0, totalHeight - viewH);
        scrollPx = Mth.clamp(scrollPx, 0, maxScrollPx);

        if (maxScrollPx > 0) {
            int barX0 = mainR - 6;
            int barX1 = mainR - 3;
            int trackT = viewT + 4;
            int trackB = viewB - 4;
            int trackH = Math.max(10, trackB - trackT);
            g.fill(barX0, trackT, barX1, trackB, 0x442C2C2C);
            int thumbH = Math.max(16, (int) (trackH * (viewH / (float) totalHeight)));
            int thumbY = trackT + Math.round((trackH - thumbH) * (scrollPx / (float) maxScrollPx));
            g.fill(barX0, thumbY, barX1, thumbY + thumbH, COL_ACCENT);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button==1 && field && mouseY>=viewT+2 && desk.turn(mouseX,mouseY,viewB-2,true)) return true;
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (inRect(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH)) {
            onClose();
            return true;
        }
        if (inRect(mouseX, mouseY, verifyBtnX, verifyBtnY, verifyBtnW, verifyBtnH)) {
            if (!clearanceUnlocked) {
                clearanceUnlocked = true;
                decryptStartMs = System.currentTimeMillis();
                if (Minecraft.getInstance().player != null) {
                    Minecraft.getInstance().player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
                }
            }
            return true;
        }

        // Sidebar clicks
        if (inRect(mouseX, mouseY, sideL + 1, sideT + 1, sideR - sideL - 2, sideB - sideT - 2)) {
            int sy = sideT + 5 - sidebarScrollPx;
            int rowH = 28;
            for (int i = 0; i < entries.size(); i++) {
                if (inRect(mouseX, mouseY, sideL + 2, sy, sideR - sideL - 4, rowH)) {
                    selectedIndex = i;
                    desk.select(entries.get(i).id());
                    scrollPx = 0;
                    if (Minecraft.getInstance().player != null) {
                        Minecraft.getInstance().player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.65f, 1.1f);
                    }
                    return true;
                }
                sy += rowH + 3;
            }
        }

        if(desk.available() && (inRect(mouseX,mouseY,mainL,frameT+30,mainR-mainL,44) ||
                field && inRect(mouseX,mouseY,frameR-192,frameB-17,48,16))) {
            desk.project(entries.get(selectedIndex).title());
            return true;
        }

        // Layer tab clicks
        if(field) {
            if(inRect(mouseX,mouseY,frameR-74,frameB-17,72,16)) {
                Minecraft.getInstance().setScreen(new HandoverScreen(this, entries.get(selectedIndex)));
                return true;
            }
            if(inRect(mouseX,mouseY,frameR-142,frameB-17,62,16)) {
                if(desk.mimic()) desk.verify();
                desk.request();
                return true;
            }
            if(mouseY>=viewT+2 && desk.turn(mouseX,mouseY,viewB-2,false)) return true;
        }

        TruthLayer[] layers = TruthLayer.values();
        int tabs = layers.length+(desk.available()?1:0);
        int oneTabW = (mainR - mainL) / tabs;
        for (int i = 0; i < tabs; i++) {
            int tx0 = mainL + i * oneTabW;
            int tx1 = (i == tabs - 1) ? mainR : (tx0 + oneTabW);
            if (inRect(mouseX, mouseY, tx0, tabT, tx1 - tx0, tabB - tabT)) {
                field = i==layers.length;
                if (field) {
                    desk.pictures();
                    desk.request();
                } else activeLayer = layers[i];
                scrollPx = 0;
                if (Minecraft.getInstance().player != null) {
                    Minecraft.getInstance().player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.5f, 1.25f);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if (inRect(mouseX, mouseY, sideL, sideT, sideR - sideL, sideB - sideT) && maxSidebarScrollPx > 0) {
            sidebarScrollPx = Mth.clamp(sidebarScrollPx - (int) Math.round(delta * 20.0), 0, maxSidebarScrollPx);
            return true;
        }
        if (maxScrollPx > 0) {
            scrollPx = Mth.clamp(scrollPx - (int) Math.round(delta * 20.0), 0, maxScrollPx);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, delta);
    }

    private static void drawBorder(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}

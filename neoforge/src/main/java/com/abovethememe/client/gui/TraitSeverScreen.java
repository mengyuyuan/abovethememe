package com.abovethememe.client.gui;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.WavePicker;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.core.conceptknife.TraitOrder;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class TraitSeverScreen extends Screen {
    private static final int ROW_HEIGHT = 25;
    private final Map<TraitEntry, TraitGuide> guides = new IdentityHashMap<>();
    private List<TraitEntry> filteredEntries;
    private TraitEntry tipEntry;
    private final List<FormattedCharSequence> tipLines = new ArrayList<>();
    private boolean tipExpanded;
    private int tipPage, tipPages, tipWidth, linesPerPage;
    private String castKey, cycleKey;
    private final java.util.Map<String,ItemStack> sourceIcons = new java.util.HashMap<>();
    // Presentation only. Reflow the existing wire text without requesting item NBT.
    private static final java.util.regex.Pattern WEAR = java.util.regex.Pattern.compile(
            "(?:^| · )(耐久 ([0-9]{1,10})/([0-9]{1,10}))$");

    // Resolve the original model from the client's registry. No donor inventory or private
    // stack data needs to be sent to viewers to identify a callback.
    private ItemStack sourceIcon(OpenTraitSeverScreenPacket.TraitEntry entry) {
        if (entry.sourceItem().isEmpty()) return ItemStack.EMPTY;
        return sourceIcons.computeIfAbsent(entry.sourceItem(), name -> {
            var id = net.minecraft.resources.ResourceLocation.tryParse(name);
            var item = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        });
    }

    TraitGuide guide(TraitEntry entry) {
        return guides.computeIfAbsent(entry, row -> {
            Set<String> hooks = Set.of();
            if (!row.severed() && row.kind() == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                    && row.keyId().startsWith("item_power:") && !sourceIcon(row).isEmpty()) {
                var item = sourceIcon(row).getItem();
                hooks = new HashSet<>(ItemCallbacks.hookNames(item));
                if (ItemCallbacks.defaultArmorUse(item)) hooks.remove("USE");
            }
            return TraitGuide.describe(row, hooks);
        });
    }

    String mappedKeys(String text) {
        return TraitGuide.mappedKeys(text, castKey, cycleKey);
    }

    String entryTitle(OpenTraitSeverScreenPacket.TraitEntry entry) {
        String text=com.abovethememe.core.conceptknife.HitStatuses.localTitle(
                entry.keyId(),entry.title()==null ? "" : entry.title());
        if (entry.keyId()!=null && text.startsWith("[流体化身]")) {
            String key=entry.keyId().replaceFirst("^block_sp:","");
            if (com.abovethememe.core.conceptknife.FluidBody.matches(key))
                return "[流体化身] "+com.abovethememe.core.conceptknife.FluidBody.name(key);
        }
        if (text.contains("升级组件") && !entry.sourceItem().isEmpty()) {
            var icon=sourceIcon(entry);
            if (!icon.isEmpty()) return (text.startsWith("[已赋予") ? "[已赋予概念] " : "[升级组件] ")
                    +com.abovethememe.core.conceptknife.UpgradePart.name(icon).getString()
                    +(text.startsWith("[已赋予") ? " · 升级组件" : "");
        }
        if (text.contains("坐骑护甲") && !entry.sourceItem().isEmpty()) {
            var icon=sourceIcon(entry);
            if (!icon.isEmpty()) return (text.startsWith("[已赋予") ? "[已赋予概念] " : "[坐骑护甲] ")
                    +icon.getHoverName().getString()+(text.startsWith("[已赋予") ? " · 坐骑护甲" : "");
        }
        if (!text.contains("织布图案") || entry.sourceItem().isEmpty())
            return entry.kind() == OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL ? mappedKeys(text) : text;
        int prefix=text.indexOf(']');
        String name=com.abovethememe.core.conceptknife.LoomPattern.name(entry.sourceItem()).getString();
        return (prefix<0 ? "[织布图案]" : text.substring(0,prefix+1))+" "+name
                +(text.startsWith("[已赋予") ? " · 织布图案" : "");
    }

    private final java.util.Map<String,ItemStack> templatePreviews=new java.util.HashMap<>();
    private ItemStack previewIcon(OpenTraitSeverScreenPacket.TraitEntry entry) {
        var icon=sourceIcon(entry);
        if (!(icon.getItem() instanceof net.minecraft.world.item.BannerPatternItem template)
                || !entry.title().contains("织布图案")) return icon;
        return templatePreviews.computeIfAbsent(entry.sourceItem(),name->{
            var patterns=com.abovethememe.port.Port.registries().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN).getTag(template.getBannerPattern());
            if (patterns.isEmpty() || patterns.get().size()==0) return icon;
            var banner=new ItemStack(net.minecraft.world.item.Items.WHITE_BANNER);
            banner.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS,
                    new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
                            .add(patterns.get().get(0),net.minecraft.world.item.DyeColor.RED).build());
            return banner;
        });
    }

    private enum FilterTab {
        ALL("全部", "全部"),
        ATTR("属性", "属性"),
        SKILL("技能/生态", "技能"),
        BLOCK("方块/UI", "方块"),
        MOD("模组/其他", "模组");

        final String label, compact;

        FilterTab(String label, String compact) {
            this.label = label;
            this.compact = compact;
        }
    }

    private OpenTraitSeverScreenPacket data;
    private ConceptThreads threads;
    private boolean weaving;
    private boolean searchShortcut;

    boolean weaving() { return weaving; }

    /** Only replace the local echo for a pending swipe on this target. */
    public static boolean showsCutAt(double x, double y, double z) {
        return Minecraft.getInstance().screen instanceof TraitSeverScreen view && view.weaving
                && view.threads.hasLocalCutAt(x, y, z);
    }

    boolean focusedOn(int id) {
        return weaving && (data.targetMode()==OpenTraitSeverScreenPacket.MODE_ENTITY
                || data.targetMode()==OpenTraitSeverScreenPacket.MODE_SELF) && data.entityId()==id;
    }

    void expandWaves(List<TraitEntry> rows) { wavePicker.expand(rows); }

    void precision(boolean search) {
        if (threads!=null) threads.release();
        weaving = false;
        searchBox.visible = true;
        if (search) {
            setFocused(searchBox);
            searchBox.setFocused(true);
        }
    }

    private void showThreads() {
        if (threads == null) return;
        draggingSlash = false;
        slashHistory.clear();
        directory.open = false;
        tipEntry = null;
        setFocused(null);
        searchBox.setFocused(false);
        searchBox.visible = false;
        threads.resetPointer();
        weaving = true;
    }

    private Screen returnScreen;
    private int panelX, panelY, panelW, panelH;
    private int cardX, cardY, cardW, cardH;
    private int cfgBtnX, cfgBtnY, cfgBtnW, cfgBtnH;
    private int selfBtnX, selfBtnY, selfBtnW, selfBtnH;
    private int barX, barY, barW, barH;
    private int tabY, tabH;
    private int listX, listY, listW, listH;
    private int scrollOffset = 0;

    private final DirectoryMenu directory;
    private FilterTab activeTab = FilterTab.ALL;
    private String searchQuery = "";
    private EditBox searchBox;

    private boolean draggingSlash = false;
    private double slashStartX, slashStartY;
    private final List<float[]> slashHistory = new ArrayList<>();
    private long lastSlashFlashMs = 0L;
    private float flashX0, flashY0, flashX1, flashY1;
    private static boolean renderingEntityPreview = false;

    public static boolean isRenderingEntityPreview() {
        return renderingEntityPreview;
    }

    private TraitSeverScreen(OpenTraitSeverScreenPacket data, Screen returnScreen) {
        super(Component.translatable("gui.abovethememe.trait_sever.title", data.entityName()));
        this.data = data;
        directory = new DirectoryMenu(data.entries());
        if (ConceptThreads.supports(data)) {
            threads = new ConceptThreads(this,data);
            weaving = true;
        }
        this.returnScreen = returnScreen;
    }

    public static void open(OpenTraitSeverScreenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (packet.targetMode()==OpenTraitSeverScreenPacket.MODE_CLICK_CHOICE) {
            RightClickScreen.open(mc,packet);
            return;
        }
        if (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_ENTITY && packet.entityId() < 0) {
            if (mc.screen instanceof TraitSeverScreen) {
                mc.setScreen(null);
            }
            return;
        }
        if (!ConceptSight.canSee(mc.player)) return;
        if (mc.screen instanceof TraitSeverScreen existing) {
            boolean sameTarget = existing.data.targetMode() == packet.targetMode()
                    && (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_WORLD
                        || (existing.data.entityId() == packet.entityId()
                            && existing.data.targetPos().equals(packet.targetPos())));
            existing.data = packet;
            existing.directory.refresh(packet.entries(),sameTarget);
            existing.guides.clear();
            existing.filteredEntries = null;
            existing.tipEntry = null;
            if (!ConceptThreads.supports(packet)) {
                if (existing.threads != null) existing.threads.release();
                existing.threads = null;
                existing.precision(false);
            } else if (existing.threads == null) {
                existing.threads = new ConceptThreads(existing,packet);
                existing.showThreads();
            } else {
                existing.threads.refresh(packet,sameTarget);
            }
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

    @Override public void removed() {
        if (threads != null) threads.release();
        super.removed();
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
    public void tick() {
        super.tick();
        if (!ConceptSight.canSee(Minecraft.getInstance().player)) onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        castKey = ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        cycleKey = ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        filteredEntries = null;
        tipEntry = null;
        initLayout();
        int searchW = Math.min(126, Math.max(82, listW / 3));
        int searchX = panelX + panelW - searchW - 12;
        int searchY = panelY + 7;
        searchBox = new EditBox(font, searchX, searchY, searchW, 13, Component.literal("搜索特性"));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("搜索原件/实战"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(s -> {
            this.searchQuery = s == null ? "" : s;
            this.filteredEntries = null;
            this.scrollOffset = 0;
            this.clampScroll();
        });
        searchBox.visible = !weaving;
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
        cardW = Mth.clamp(panelW - 218, 76, 108);
        cardH = panelH - 48;

        selfBtnW = cardW - 12;
        selfBtnH = 16;
        selfBtnX = cardX + 6;
        selfBtnY = cardY + cardH - selfBtnH - 6;

        cfgBtnW = selfBtnW;
        cfgBtnH = 14;
        cfgBtnX = selfBtnX;
        cfgBtnY = selfBtnY - cfgBtnH - 4;

        int rightColX = cardX + cardW + 10;
        int rightColW = panelX + panelW - 12 - rightColX;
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
        directory.layout(panelX + panelW - Math.min(126, Math.max(82, listW / 3)) - 18,
                panelY + 6, listX,listY,listW,listH);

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
        if ((tab == FilterTab.SKILL || tab == FilterTab.BLOCK || tab == FilterTab.MOD)
                && entry.keyId() != null && entry.keyId().startsWith("fluid_body:")) return true;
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
            case SKILL -> !entry.sourceItem().isEmpty() || kind == OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL
                    || (kind == OpenTraitSeverScreenPacket.KIND_SELF_BORROWED && entry.keyId() != null
                    && (entry.keyId().startsWith("active_skill:") || entry.keyId().startsWith("transfer_skill|")))
                    || kind == OpenTraitSeverScreenPacket.KIND_NATIVE_ON_HIT
                    || kind == OpenTraitSeverScreenPacket.KIND_BIO_PASSIVE
                    || kind == OpenTraitSeverScreenPacket.KIND_FACTION_AFFINITY
                    || kind == OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT
                    || kind == OpenTraitSeverScreenPacket.KIND_MOD_AI_GOAL
                    || kind == OpenTraitSeverScreenPacket.KIND_ITEM_FOOD
                    || (kind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && entry.keyId() != null
                        && (entry.keyId().startsWith("food_")
                            || entry.keyId().startsWith("native_meal:")
                            || entry.keyId().startsWith("upgrade_part:")
                            || entry.keyId().startsWith("mount_armor:")
                            || entry.keyId().startsWith("loom_pattern:")
                            || entry.keyId().startsWith("pearl:")
                            || entry.keyId().startsWith("skill:")
                            || entry.keyId().startsWith("potion:")));
            case BLOCK -> kind == OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT
                    || kind == OpenTraitSeverScreenPacket.KIND_WORLD_TRAIT
                    || kind == OpenTraitSeverScreenPacket.KIND_HUD_TRAIT
                    || (kind == OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL
                        && entry.keyId() != null && (entry.keyId().startsWith("block_")
                            || entry.keyId().startsWith("native_block:") || entry.keyId().startsWith("placement:")));
            case MOD -> kind == OpenTraitSeverScreenPacket.KIND_RULE || kind == OpenTraitSeverScreenPacket.KIND_MOD_MECHANIC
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

    private final WavePicker wavePicker=new WavePicker();

    private List<OpenTraitSeverScreenPacket.TraitEntry> getFilteredEntries() {
        if (filteredEntries != null) return filteredEntries;
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        for (OpenTraitSeverScreenPacket.TraitEntry entry : data.entries()) {
            if (!directory.includes(entry) || !matchesTab(entry, activeTab)) {
                continue;
            }
            if (!q.isEmpty()) {
                String t = entryTitle(entry).toLowerCase(Locale.ROOT);
                String d = entry.detail() == null ? "" : mappedKeys(entry.detail()).toLowerCase(Locale.ROOT);
                String k = entry.keyId() == null ? "" : entry.keyId().toLowerCase(Locale.ROOT);
                if (!t.contains(q) && !d.contains(q) && !k.contains(q) && !entry.sourceItem().contains(q)
                        && !directory.matches(entry,q) && !guide(entry).matches(q)
                        && (entry.sourceItem().isEmpty() || !sourceIcon(entry).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q))) {
                    continue;
                }
            }
            out.add(entry);
        }
        TraitOrder.sort(data.targetMode(),out,activeTab == FilterTab.SKILL ? TraitGuide::sampled : null);
        wavePicker.expand(out);
        return filteredEntries = out;
    }

    private void clampScroll() {
        int maxScroll = Math.max(0, getFilteredEntries().size() * ROW_HEIGHT - listH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    // Screen.render draws its background before the search widget. The
    // panel and list have already been drawn by then, so skip that blur.
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!ConceptSight.canSee(Minecraft.getInstance().player)) return;
        if (weaving) {
            threads.draw(g,width,height,mouseX,mouseY);
            return;
        }
        g.fill(0, 0, width, height, 0x55080D18);
        if (threads != null && panelY >= 11)
            g.drawCenteredString(font,"Tab  返回丝线",width/2,panelY-10,0xFFC1EEFF);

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
            case OpenTraitSeverScreenPacket.MODE_SELF -> "自身技能与已贴特性";
            case OpenTraitSeverScreenPacket.MODE_WORLD -> "世界与时空法则";
            default -> "实体解构";
        };
        String headerStr = Component.translatable("gui.abovethememe.trait_sever.header",
                modeTag + " · " + data.entityName(), "player".equals(data.modNamespace())
                        ? Component.translatable("entity.minecraft.player") : data.modNamespace()).getString();
        int maxHeaderW = Math.max(40, directory.headerEnd() - panelX - 12);
        int suffix=headerStr.lastIndexOf("  [");
        if (suffix>0 && headerStr.endsWith("]") && font.width(headerStr)>maxHeaderW)
            headerStr=headerStr.substring(0,suffix);
        String clippedHeader = fitText(headerStr,maxHeaderW);
        g.drawString(font, clippedHeader, panelX + 12, panelY + 10, 0xFFF2FBFF);

        List<OpenTraitSeverScreenPacket.TraitEntry> entries = getFilteredEntries();
        String countHint = entries.size() + "/" + data.entries().size();
        int observed = 0;
        for (var e : entries) if (TraitGuide.sampled(e) && !e.severed()) observed++;
        if (observed > 0) countHint += " · 实战 " + observed;
        countHint += " · 悬停预览 · Shift 详情";
        if (font.width(countHint + " · 划砍或点切下") <= panelW - 24) countHint += " · 划砍或点切下";
        g.drawString(font, fitText(countHint, panelW - 24), panelX + 12, panelY + 22,
                observed > 0 ? 0xFFFAD992 : 0xFF8BE5FF);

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
            String label = font.width(tabs[ti].label) <= tabW - 2 ? tabs[ti].label : tabs[ti].compact;
            g.drawCenteredString(font, fitText(label, tabW - 2), tx + tabW / 2, tabY + 3,
                    selected ? 0xFFFFFFFF : 0xFF9AC8E8);
        }

        // The directory replaces the rows. Text from the list can otherwise
        // pass the depth test even through an opaque menu background.
        if (directory.open) {
            super.render(g, mouseX, mouseY, partialTick);
            directory.draw(g, font, mouseX, mouseY);
            return;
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
                boolean statusRow = "arrow_rule:status".equals(entry.keyId()) || "relay:status".equals(entry.keyId());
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
                    case OpenTraitSeverScreenPacket.KIND_RULE -> 0xFF69E5D8;
                    default -> 0xFF66EEFF;
                };
                g.fill(listX + 2, ry + 1, listX + 5, ry + ROW_HEIGHT - 2, entry.severed() ? 0xFF554466 : accentCol);

                int titleCol = statusRow ? 0xFFFFD28D : entry.severed() ? 0xFF7D859B : TraitGuide.sampled(entry) ? 0xFFFFDA93 : 0xFFF2FBFF;
                ItemStack icon = previewIcon(entry);
                int indent = icon.isEmpty() || maxTextW < 95 ? 0 : 21;
                if (indent > 0) g.renderItem(icon,listX + 9,ry + 4);
                int textX = listX + 10 + indent;
                int textWidth = maxTextW - indent;
                int titleWidth = textWidth;
                int lineEnd = entry.detail().indexOf('\n');
                String summary = mappedKeys(lineEnd < 0 ? entry.detail() : entry.detail().substring(0, lineEnd));
                if (!entry.sourceItem().isEmpty() && !entry.severed()) {
                    var wear = WEAR.matcher(summary);
                    if (wear.find()) {
                        String meter = wear.group(1);
                        int size = font.width(meter);
                        if (size + 55 <= textWidth) {
                            long left = Long.parseLong(wear.group(2));
                            long max = Math.max(1L,Long.parseLong(wear.group(3)));
                            int color = left*10 <= max ? 0xFFFF8A82 : left*4 <= max ? 0xFFFFCA70 : 0xFF8EE4CC;
                            g.drawString(font,meter,textX+textWidth-size,ry+4,color);
                            titleWidth -= size+8;
                            summary = summary.substring(0,wear.start());
                            if (indent > 0) {
                                int x = listX + 11;
                                g.fill(x,ry+20,x+13,ry+22,0xEE08151C);
                                g.fill(x,ry+20,x+(int)Math.min(13,(13*left+max-1)/max),ry+21,color);
                            }
                        }
                    }
                }
                g.drawString(font, fitText(entryTitle(entry),titleWidth),textX,ry+4,titleCol);
                TraitGuide hint = guide(entry);
                if (hint != TraitGuide.NONE) {
                    int labelW = font.width(hint.route().label);
                    g.drawString(font, hint.route().label, textX, ry + 14, hint.route().color);
                    g.fill(textX + labelW + 3, ry + 14, textX + labelW + 4, ry + 22, 0x886C90AF);
                    textX += labelW + 8;
                    textWidth -= labelW + 8;
                    summary = hint.use();
                }
                if (!summary.isEmpty()) g.drawString(font,fitText(summary,textWidth),textX,ry+14,
                        entry.severed() && !statusRow ? 0xFF5D657A : 0xFF9AC8E8);

                int btnY = ry + 4;
                int btnH = 15;
                if (entry.severed()) {
                    boolean locked = entry.keyId() != null && entry.keyId().startsWith("locked:");
                    String caption = statusRow ? "当前状态" : Component.translatable(locked ? "gui.abovethememe.trait_sever.irreversible"
                            : "gui.abovethememe.trait_sever.cut_done").getString();
                    g.drawCenteredString(font, fitText(caption, btnW),
                            btnX + btnW / 2, btnY + 3, statusRow ? 0xFFFFD28D : locked ? 0xFFCC5555 : 0xFF887799);
                } else {
                    boolean btnHover = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
                    if (rowHover && btnHover) {
                        hoveringCutBtn = true;
                    }
                    g.fill(btnX, btnY, btnX + btnW, btnY + btnH, WavePicker.page(entry) || WavePicker.cadence(entry) || ItemLooks.switchRow(entry) || ActionRouteScreen.editable(entry)
                            ? (btnHover ? 0xFF218170 : 0xFF15554F) : (btnHover ? 0xCCF43F7A : 0x9935183C));
                    g.fill(btnX, btnY, btnX + btnW, btnY + 1, 0xEEFFFFFF);
                    g.drawCenteredString(font, WavePicker.page(entry) ? Component.literal(wavePicker.caption(entry))
                            : WavePicker.cadence(entry) ? Component.literal(WavePicker.nextMode(entry))
                            : ItemLooks.switchRow(entry) ? Component.literal(ItemLooks.switchLabel(entry))
                            : ActionRouteScreen.editable(entry) ? Component.literal("接法")
                            : Component.translatable("gui.abovethememe.trait_sever.cut_btn"),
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
        directory.draw(g,font,mouseX,mouseY);
        if (hoveredRow != null && !hoveringCutBtn && !draggingSlash) renderTip(g, hoveredRow, mouseX, mouseY);
        else tipEntry = null;
    }

    private void tipLine(String text, int color) {
        if (!text.isBlank()) tipLines.addAll(font.split(Component.literal(text).withStyle(s -> s.withColor(color)), tipWidth));
    }

    private void prepareTip(TraitEntry row, TraitGuide guide) {
        tipEntry = row;
        tipExpanded = hasShiftDown();
        tipPage = 0;
        tipLines.clear();
        // Keep the cursor and its row accessible on either side, even at a large GUI scale.
        tipWidth = Math.max(52, Math.min(268, width / 2 - 26));
        tipLine(entryTitle(row), 0xF1F9FF);
        if (tipExpanded) tipLine("目录 · " + directory.labels(row), 0x8EDBCB);
        boolean skill = row.kind() == OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL;
        if (row.severed() && row.keyId().startsWith("locked:")) {
            tipLine("已完全异化，可尝试用作者之笔改写", 0xFF8987);
        } else if (guide != TraitGuide.NONE) {
            tipLine(guide.route().label + " · " + guide.use(), guide.route().color);
            if (skill) tipLine("自身或装备 · " + cycleKey + " 切换 · " + castKey + " 施放", 0xC5E4FF);
            tipLine(guide.limit(), 0xFFCF9D);
        }
        if (tipExpanded || guide == TraitGuide.NONE || skill
                || row.kind() == OpenTraitSeverScreenPacket.KIND_ACTIVE_EFFECT
                || row.keyId().startsWith("upgrade_part:") || row.keyId().startsWith("food_effect:")) {
            String detail = mappedKeys(row.detail());
            // Older servers still advertise unlimited snowballs and eggs.
            if (row.keyId().startsWith("item_power:") && detail.contains("无限发射"))
                detail = "手持右键投掷。一次性权能用尽后无法再取回。";
            if ((row.keyId().startsWith("item_power:") || row.keyId().startsWith("observe_use:"))
                    && (detail.contains("实测×") || detail.contains("声明 · "))) {
                if (tipExpanded) {
                    tipLine("当前使用键 · " + Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage().getString(), 0x8EDBCB);
                } else if (detail.contains("\n")) {
                    detail = detail.substring(0,detail.indexOf('\n')) + "\nShift 查看其他用法和命中记录";
                }
            }
            tipLine(detail, 0xBCCDE1);
        }
        if (tipExpanded) {
            if (skill && !row.severed()) {
                tipLine("持纸右键空气赋给自己，或在背包里用纸右键单件物品。", 0xB6EADB);
            }
            if (!row.sourceItem().isEmpty() && !row.keyId().contains(row.sourceItem()))
                tipLine("来源 · " + row.sourceItem(), 0x9ABAD6);
            tipLine(row.keyId(), 0x9ABAD6);
        }
        linesPerPage = Math.max(1, (height - 36) / (font.lineHeight + 2));
        tipPages = Math.max(1, (tipLines.size() + linesPerPage - 1) / linesPerPage);
    }

    private void renderTip(GuiGraphics g, TraitEntry row, int mouseX, int mouseY) {
        TraitGuide hint = guide(row);
        if (tipEntry != row || tipExpanded != hasShiftDown()) prepareTip(row, hint);
        int lineH = font.lineHeight + 2;
        int start = tipPage * linesPerPage;
        int end = Math.min(start + linesPerPage, tipLines.size());
        int w = tipWidth + 12;
        int h = (end - start) * lineH + 26;
        int x = mouseX >= width / 2 ? mouseX - w - 10 : mouseX + 10;
        int y = Mth.clamp(mouseY - 12, 4, height - h - 4);
        int accent = hint.route().color;
        g.pose().pushPose();
        try {
            g.pose().translate(0, 0, 410);
            g.fill(x, y, x + w, y + h, 0xF80A1526);
            g.fill(x, y, x + w, y + 1, accent);
            for (int i = start; i < end; i++)
                g.drawString(font, tipLines.get(i), x + 6, y + 6 + (i - start) * lineH, 0xFFFFFFFF);
            g.fill(x + 6, y + h - 17, x + w - 6, y + h - 16, 0x66467591);
            String footer = tipExpanded ? "松开 Shift 返回预览" : "按住 Shift 查看详情";
            if (tipPages > 1) footer = (tipPage + 1) + "/" + tipPages + " · Shift+滚轮翻页";
            g.drawString(font, fitText(footer, tipWidth), x + 6, y + h - 12, 0xFF91C0DA);
        } finally {
            g.pose().popPose();
        }
    }

    // The inspector and the floating self view use the same live model, equipment and
    // render hooks. Restore the actual player orientation even if a custom layer fails.
    static void drawPortrait(GuiGraphics g, LivingEntity previewEntity, int center, int bottom,
                             int scale, float turn, float tilt) {
        Minecraft mc = Minecraft.getInstance();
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
            renderingEntityPreview = true;
            com.abovethememe.port.Meshes.preview(
                    isolatedG, center, bottom, scale, turn, tilt, previewEntity);
        } catch (Throwable ignored) {
        } finally {
            renderingEntityPreview = false;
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
                int previewBottom = Math.min(cardY + Math.round(cardH * .62f), cfgBtnY - 26);
                float previewHeight = Math.min(Mth.clamp(cardH * .42f, 32f, 94f), previewBottom - cardY - 5f);
                float scale = Mth.clamp(Math.min(previewHeight / Math.max(.85f, previewEntity.getBbHeight()),
                        (cardW - 20f) / Math.max(.75f, previewEntity.getBbWidth())), 1f, 62f);
                drawPortrait(g,previewEntity,cardX+cardW/2,previewBottom,Math.round(scale),
                        cardX+cardW/2f-mouseX,cardY+cardH*.42f-mouseY);
            }
            if (mode == OpenTraitSeverScreenPacket.MODE_ENTITY || mode == OpenTraitSeverScreenPacket.MODE_SELF) {
                String hpLine = String.format(Locale.ROOT, "%.1f / %.1f HP", data.currentHp(), data.maxHp());
                g.drawCenteredString(font, fitText(hpLine,cardW - 4), cardX + cardW / 2, cfgBtnY - 22, 0xFFFFFFFF);
                if (data.maxHealthCutFactor() < 0.995) {
                    String cutInfo = String.format(Locale.ROOT, "剩余上限 %.0f%%", data.maxHealthCutFactor() * 100.0);
                    g.drawCenteredString(font, fitText(cutInfo,cardW - 4), cardX + cardW / 2, cfgBtnY - 12, 0xFFFF88DD);
                } else if (mode == OpenTraitSeverScreenPacket.MODE_SELF) {
                    g.drawCenteredString(font, fitText("血条 · 模式 · 背包", cardW - 4), cardX + cardW / 2, cfgBtnY - 12, 0xFFFF88EE);
                }
            }
        } else {
            ItemStack preview = data.previewItem();
            if (!preview.isEmpty()) {
                g.pose().pushPose();
                try {
                    float cx = cardX + cardW / 2.0f;
                    float cy = Math.min(cardY + cardH * 0.36f, cfgBtnY - 39f);
                    g.pose().translate(cx - 24.0f, cy - 24.0f, 100.0f);
                    g.pose().scale(3.0f, 3.0f, 1.0f);
                    g.renderItem(preview, 0, 0);
                } finally {
                    g.pose().popPose();
                }
            }
            if (mode == OpenTraitSeverScreenPacket.MODE_BLOCK) {
                BlockPos p = data.targetPos();
                g.drawCenteredString(font, fitText(p.getX() + "," + p.getY() + "," + p.getZ(), cardW - 4),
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
            String caption = font.width("管理/切回自身特性") <= selfBtnW - 4 ? "管理/切回自身特性" : "自身特性";
            g.drawCenteredString(font, caption, selfBtnX + selfBtnW / 2, selfBtnY + 4, 0xFFFFFFFF);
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
            float cutHp = SeveredHealthBarItem.previewCut(data.currentHp(), cutFrac);
            g.fill(mouseX - 1, barY - 4, mouseX + 1, barY + barH + 4, 0xFFFFFFFF);
            g.fill(mouseX - 2, barY - 3, mouseX + 2, barY + barH + 3, 0x8866EEFF);
            String preview = String.format(Locale.ROOT, "切下 %.1f HP (%d%%)", cutHp, Math.round(cutFrac * 100.0f));
            g.drawCenteredString(font, fitText(preview, barW - 6), barX + barW / 2, barY + 6, 0xFF77EEFF);
        } else {
            String hint = Component.translatable("gui.abovethememe.trait_sever.hp_hint").getString();
            g.drawCenteredString(font, font.width(hint) <= barW - 6 ? hint : "点击切下生命值",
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
    public void mouseMoved(double mouseX, double mouseY) {
        if (weaving) threads.move(mouseX,mouseY);
        else super.mouseMoved(mouseX,mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (weaving) return threads.click(mouseX,mouseY,button);
        if (button == 0 && directory.button(mouseX,mouseY)) {
            searchBox.setFocused(false);
            directory.open=!directory.open;
            tipEntry=null;
            return true;
        }
        if (directory.open) {
            if (button == 0 && directory.select(mouseX,mouseY)) {
                activeTab=FilterTab.ALL;
                filteredEntries=null;
                scrollOffset=0;
                clampScroll();
            }
            directory.open=false;
            return true;
        }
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
                    directory.reset();
                    activeTab = tabs[ti];
                    filteredEntries = null;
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
            float cutFrac = Mth.clamp((barX + barW - (int) mouseX) / (float) barW, 0.05f, 1.0f);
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
        if (weaving) return true;
        if (draggingSlash && button == 0) {
            slashHistory.add(new float[]{(float) mouseX, (float) mouseY});
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (weaving) return true;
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
                        if (rowBot > rowTop && rowBot >= minY && rowTop <= maxY && !entries.get(idx).severed()
                                && !WavePicker.page(entries.get(idx)) && !WavePicker.cadence(entries.get(idx))
                                && !ItemLooks.switchRow(entries.get(idx)) && !ActionRouteScreen.editable(entries.get(idx))) {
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
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if (weaving) return threads.scroll(delta);
        if (directory.open) {
            directory.scroll(delta);
            return true;
        }
        if (tipEntry != null && hasShiftDown() && !draggingSlash
                && mouseY >= listY && mouseY < listY + listH && mouseX >= listX && mouseX < listX + listW) {
            if (!tipExpanded) prepareTip(tipEntry, guide(tipEntry));
            if (tipPages > 1) {
                tipPage = Mth.clamp(tipPage - (int) Math.signum(delta), 0, tipPages - 1);
                return true;
            }
        }
        scrollOffset -= (int) (delta * 20.0);
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        searchShortcut=false;
        if (threads != null && keyCode == GLFW.GLFW_KEY_TAB) {
            if (weaving) precision(false);
            else showThreads();
            return true;
        }
        if (weaving) {
            if (keyCode == GLFW.GLFW_KEY_F) {
                searchShortcut=true;
                precision(true);
                return true;
            }
            return super.keyPressed(keyCode,scanCode,modifiers);
        }
        if (directory.open && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            directory.open=false;
            return true;
        }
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

    @Override
    public boolean charTyped(char typed, int modifiers) {
        boolean opening=searchShortcut;
        searchShortcut=false;
        if (opening && (typed=='f' || typed=='F')) return true;
        return super.charTyped(typed,modifiers);
    }

    private boolean hasPeelableSelfEntry() {
        return data.entries().stream().anyMatch(e -> !e.severed() && e.kind() == OpenTraitSeverScreenPacket.KIND_SELF_BORROWED);
    }

    private String fitText(String text, int maxWidth) {
        if (text == null || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        int room = maxWidth - font.width("...");
        return room <= 0 ? font.plainSubstrByWidth(text, Math.max(0, maxWidth))
                : font.plainSubstrByWidth(text, room) + "...";
    }

    void fireCutHealthBar(float cutFrac, float x0, float y0, float x1, float y1) {
        playSlashFeedback(x0, y0, x1, y1);
        ModNetwork.sendToServer(new SeverTraitRequestPacket(
                data.targetMode(), data.entityId(), data.targetPos(),
                SeverTraitRequestPacket.ACTION_HEALTH_BAR, 0, "", cutFrac
        ));
    }

    void fireCutEntry(OpenTraitSeverScreenPacket.TraitEntry entry, float x0, float y0, float x1, float y1) {
        if (wavePicker.toggle(entry)) {
            filteredEntries=null;
            tipEntry=null;
            clampScroll();
            return;
        }
        if (ActionRouteScreen.editable(entry)) {
            Minecraft.getInstance().setScreen(new ActionRouteScreen(this,data,entry));
            return;
        }
        if (!ItemLooks.switchRow(entry)) playSlashFeedback(x0, y0, x1, y1);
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
            if (weaving) {
                mc.player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP,.43f,1.62f);
                mc.player.playSound(SoundEvents.AMETHYST_BLOCK_BREAK,.31f,1.58f);
                return;
            }
            mc.player.playSound(SoundEvents.GLASS_BREAK, 0.8f, 1.45f);
            mc.player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.55f);
        }
    }
}

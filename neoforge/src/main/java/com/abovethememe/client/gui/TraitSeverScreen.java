package com.abovethememe.client.gui;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.WavePicker;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.core.conceptknife.TraitOrder;
import com.abovethememe.core.conceptknife.ConceptDirectory;
import com.abovethememe.core.conceptknife.ConceptBranch;
import static com.abovethememe.client.gui.ThreadCanvas.*;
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
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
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
    private final Map<TraitEntry, TraitGuide> guides = new IdentityHashMap<>();
    private final java.util.Map<String,ItemStack> sourceIcons = new java.util.HashMap<>();
    private final WavePicker wavePicker = new WavePicker();
    private final Screen returnScreen;
    private final ConceptThreads threads;
    private static boolean renderingEntityPreview;
    private OpenTraitSeverScreenPacket data;
    private ConceptDirectory directory;
    private ConceptDirectory.Group group;
    private EditBox searchBox;
    private String searchQuery = "", castKey, cycleKey;
    private boolean searching, searchShortcut, precise;
    private TraitEntry tipEntry;
    private final List<FormattedCharSequence> tipLines = new ArrayList<>();
    private int tipPage, tipPages, tipWidth, linesPerPage;

    private TraitSeverScreen(OpenTraitSeverScreenPacket data, Screen returnScreen) {
        super(Component.translatable("gui.abovethememe.trait_sever.title", data.entityName()));
        this.data = data;
        this.returnScreen = returnScreen;
        directory = new ConceptDirectory(data.entries());
        threads = new ConceptThreads(this,data);
    }

    public static boolean readingWorld() {
        var screen=Minecraft.getInstance().screen;
        return screen instanceof TraitSeverScreen || screen instanceof AuthorManuscriptScreen
                || screen instanceof AuthorItemAnnotationScreen || screen instanceof StoryProofScreen
                || screen instanceof ActionRouteScreen || screen instanceof RightClickScreen
                || screen instanceof OobClientConfigScreen || screen instanceof MinedEntityConfigScreen;
    }

    boolean weaving() { return threads != null; }
    boolean pointing() { return searching || precise; }
    boolean searching() { return searching; }
    boolean focusedOn(int id) {
        return (data.targetMode()==OpenTraitSeverScreenPacket.MODE_ENTITY
                || data.targetMode()==OpenTraitSeverScreenPacket.MODE_SELF) && data.entityId()==id;
    }

    public static boolean isRenderingEntityPreview() { return renderingEntityPreview; }

    /** Deferred renderers submit the portrait after drawPortrait has returned. */
    public static void submitPortrait(Runnable submit) {
        boolean previous = renderingEntityPreview;
        renderingEntityPreview = true;
        try {
            submit.run();
        } finally {
            renderingEntityPreview = previous;
        }
    }

    public static boolean showsCutAt(double x, double y, double z) {
        return Minecraft.getInstance().screen instanceof TraitSeverScreen view && view.threads.hasLocalCutAt(x,y,z);
    }

    public static void open(OpenTraitSeverScreenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (!ConceptSight.canSee(mc.player) && packet.targetMode()!=OpenTraitSeverScreenPacket.MODE_CLICK_CHOICE) return;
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
        if (mc.screen instanceof TraitSeverScreen existing) {
            boolean sameTarget = existing.data.targetMode() == packet.targetMode()
                    && (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_WORLD
                        || (existing.data.entityId() == packet.entityId()
                            && existing.data.targetPos().equals(packet.targetPos())));
            existing.data = packet;
            existing.directory = new ConceptDirectory(packet.entries());
            existing.guides.clear();
            existing.tipEntry = null;
            if (!sameTarget || existing.directory.count(existing.group)==0) existing.group=null;
            if (!sameTarget) {
                existing.searchQuery="";
                existing.searching=false;
                existing.precise=false;
                existing.bindSearch();
            }
            existing.threads.refresh(packet,sameTarget);
            return;
        }
        Screen ret = (packet.targetMode() == OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT
                && (mc.screen instanceof InventoryScreen || mc.screen instanceof CreativeModeInventoryScreen))
                ? mc.screen : null;
        mc.setScreen(new TraitSeverScreen(packet, ret));
    }

    @Override public void removed() {
        threads.release();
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

    @Override protected void init() {
        castKey=ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        cycleKey=ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        tipEntry=null;
        int size=Math.min(194,width-184);
        searchBox=new EditBox(font,(width-size)/2,10,size,12,Component.literal("搜索特性"));
        searchBox.setMaxLength(80);
        searchBox.setBordered(false);
        searchBox.setTextColor(PEARL);
        searchBox.setHint(Component.literal("特性、来源、用法…"));
        searchBox.setResponder(word -> {
            if (!searchQuery.equals(word)) {
                searchQuery=word;
                threads.filterChanged();
            }
        });
        addRenderableWidget(searchBox);
        bindSearch();
    }

    private void bindSearch() {
        if (searchBox==null) return;
        searchBox.visible=searching;
        searchBox.setValue(searchQuery);
        setFocused(searching ? searchBox : null);
        searchBox.setFocused(searching);
        threads.resetPointer();
    }

    void toggleSearch() {
        searching=!searching;
        if (!searching) { searchQuery=""; group=null; }
        bindSearch();
        threads.filterChanged();
    }

    void togglePointing() {
        precise=!pointing();
        if (searching) toggleSearch();
        threads.resetPointer();
    }

    ConceptBranch searchBranch() {
        return switch (searchQuery.trim()) {
            case "嫁接" -> ConceptBranch.GRAFT;
            case "法则","规则","嫁接法则","嫁接的法则" -> ConceptBranch.LAW;
            case "感染","模因感染" -> ConceptBranch.INFECTION;
            default -> null;
        };
    }

    List<TraitEntry> strands() {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        ConceptBranch branch=searchBranch();
        boolean onlyLaws=q.equals("嫁接法则") || q.equals("嫁接的法则");
        List<OpenTraitSeverScreenPacket.TraitEntry> out = new ArrayList<>();
        for (OpenTraitSeverScreenPacket.TraitEntry entry : data.entries()) {
            if (!directory.includes(entry, group)) {
                continue;
            }
            if (onlyLaws) {
                if (!ConceptBranch.graftedLaw(ConceptBranch.classify(entry,data.targetMode()))) continue;
            } else if (!q.isEmpty() && (branch==null || (ConceptBranch.classify(entry,data.targetMode()) & branch.bit())==0)) {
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
        TraitOrder.sort(data.targetMode(),out,group == ConceptDirectory.Group.SKILL ? TraitGuide::sampled : null);
        wavePicker.expand(out);
        return out;
    }

    private void stepGroup(int direction) {
        var groups=directory.available();
        int next=Math.floorMod((group==null ? 0 : groups.indexOf(group)+1)+direction,groups.size()+1);
        group=next==0 ? null : groups.get(next-1);
        threads.filterChanged();
    }

    private boolean self() { return data.targetMode()==OpenTraitSeverScreenPacket.MODE_SELF; }
    private boolean peelable() {
        return data.entries().stream().anyMatch(e -> !e.severed() && e.kind()==OpenTraitSeverScreenPacket.KIND_SELF_BORROWED);
    }

    void margins(ThreadCanvas c,int mx,int my,float t) {
        if (searching) {
            float x=searchBox.getX(),y=22;
            c.glow(width*.5f,y-8,86,INK,.44f);
            c.fade(x,y,width*.5f,y,.7f,SILVER,.12f,.9f);
            c.fade(width*.5f,y,width-x,y,.7f,SILVER,.9f,.12f);
            c.center("‹ "+(group==null ? "全类" : group.label)+" ›",42,31,mx<85 && my<=39?WARM:SILVER,t);
        }
        float show=smooth((my-height+65)/38f)*t;
        if (show<=.02f) return;
        c.center("偏好",28,height-15,mx<53?WARM:SILVER,show);
        if (!self() || peelable())
            c.center(self()?"全部剥离":"解构自己",width-38,height-15,mx>=width-73?WARM:SILVER,show);
    }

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

    private void tipLine(String text, int color) {
        if (!text.isBlank()) tipLines.addAll(font.split(Component.literal(text).withStyle(s -> s.withColor(color)), tipWidth));
    }

    private void prepareTip(TraitEntry row, TraitGuide guide) {
        tipEntry = row;
        tipPage = 0;
        tipLines.clear();
        // Keep the cursor and its row accessible on either side, even at a large GUI scale.
        tipWidth = Math.max(52, Math.min(260, width * 2 / 5 - 20));
        tipLine(entryTitle(row), 0xF1F9FF);
        tipLine("目录 · " + directory.labels(row), 0x8EDBCB);
        boolean skill = row.kind() == OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL;
        if (row.severed() && row.keyId().startsWith("locked:")) {
            tipLine("已完全异化，可尝试用作者之笔改写", 0xFF8987);
        } else if (guide != TraitGuide.NONE) {
            tipLine(guide.route().label + " · " + guide.use(), guide.route().color);
            if (skill) tipLine("自身或装备 · " + cycleKey + " 切换 · " + castKey + " 施放", 0xC5E4FF);
            tipLine(guide.limit(), 0xFFCF9D);
        }
        String detail = mappedKeys(row.detail());
        if (row.keyId().startsWith("item_power:") && detail.contains("无限发射"))
            detail = "手持右键投掷。一次性权能用尽后无法再取回。";
        if ((row.keyId().startsWith("item_power:") || row.keyId().startsWith("observe_use:"))
                && (detail.contains("实测×") || detail.contains("声明 · "))) {
            tipLine("当前使用键 · " + Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage().getString(), 0x8EDBCB);
        }
        tipLine(detail, 0xBCCDE1);
        if (skill && !row.severed())
            tipLine("持纸右键空气赋给自己，或在背包里用纸右键单件物品。", 0xB6EADB);
        if (!row.sourceItem().isEmpty() && !row.keyId().contains(row.sourceItem()))
            tipLine("来源 · " + row.sourceItem(), 0x9ABAD6);
        tipLine(row.keyId(), 0x9ABAD6);
        linesPerPage = Math.max(1, (height - 130) / (font.lineHeight + 2));
        tipPages = Math.max(1, (tipLines.size() + linesPerPage - 1) / linesPerPage);
    }

    private void details(GuiGraphics g, TraitEntry row, boolean right) {
        if (tipEntry!=row) prepareTip(row,guide(row));
        int start=tipPage*linesPerPage, end=Math.min(tipLines.size(), start+linesPerPage);
        int x=right ? width-16-tipWidth : 16, y=(height-(end-start)*(font.lineHeight+2))/2-6;
        var c=new ThreadCanvas(g,font,0);
        int mid=x+tipWidth/2;
        for (int i=y;i<height-y+8;i+=24) c.glow(mid,i,tipWidth*.88f,INK,.77f);
        c.fade(x,y-7,x+tipWidth,y-7,.8f,WARM,.86f,.04f);
        if (tipPages>1) c.center("滚轮   "+(tipPage+1)+" / "+tipPages,mid,height-y+4,SILVER,1);
        c.submit();
        for (int i=start;i<end;i++) g.drawString(font,tipLines.get(i),x,y+(i-start)*(font.lineHeight+2),0xFFFFFFFF);
    }

    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        threads.draw(g,width,height,mouseX,mouseY);
        if (searching) super.render(g,mouseX,mouseY,partialTick);
        var hover=threads.hover();
        if (hover!=null && hasShiftDown()) details(g,hover,mouseX<width*.5);
        else tipEntry=null;
    }

    @Override public void mouseMoved(double mouseX,double mouseY) {
        threads.move(mouseX,mouseY);
    }

    @Override public boolean mouseClicked(double mouseX,double mouseY,int button) {
        if (searching && mouseY<=23 && mouseX>=63 && mouseX<width-80) {
            super.mouseClicked(mouseX,mouseY,button);
            return true;
        }
        if (searching && mouseX<85 && mouseY>23 && mouseY<40) {
            stepGroup(button==1 || mouseX<42 ? -1 : 1);
            return true;
        }
        if (button==0 && mouseY>=height-27) {
            if (mouseX<53) {
                Minecraft.getInstance().setScreen(new OobClientConfigScreen(this));
                return true;
            }
            if (mouseX>=width-73 && (!self() || peelable())) {
                ModNetwork.sendToServer(new SeverTraitRequestPacket(data.targetMode(),data.entityId(),data.targetPos(),
                        self()?SeverTraitRequestPacket.ACTION_PEEL_ALL_SELF:SeverTraitRequestPacket.ACTION_SWITCH_SELF,0,"",0));
                return true;
            }
        }
        return threads.click(mouseX,mouseY,button);
    }

    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontal,double delta) {
        if (tipEntry!=null && tipPages>1) {
            tipPage=Math.floorMod(tipPage-(int)Math.signum(delta),tipPages);
            return true;
        }
        if (searching && mouseY<40 && mouseX<85) { stepGroup(delta<0?1:-1); return true; }
        return threads.scroll(delta);
    }

    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers) {
        searchShortcut=false;
        if (keyCode==GLFW.GLFW_KEY_TAB) { togglePointing(); return true; }
        if (searching) {
            if (keyCode==GLFW.GLFW_KEY_ESCAPE) { toggleSearch(); return true; }
            if (keyCode==GLFW.GLFW_KEY_ENTER || keyCode==GLFW.GLFW_KEY_KP_ENTER) {
                threads.pointFirst();
                return true;
            }
            if (keyCode==GLFW.GLFW_KEY_UP || keyCode==GLFW.GLFW_KEY_DOWN) {
                stepGroup(keyCode==GLFW.GLFW_KEY_UP?-1:1);
                return true;
            }
            return super.keyPressed(keyCode,scanCode,modifiers);
        }
        if (keyCode==GLFW.GLFW_KEY_F) {
            searchShortcut=true;
            toggleSearch();
            return true;
        }
        return super.keyPressed(keyCode,scanCode,modifiers);
    }

    @Override public boolean charTyped(char typed, int modifiers) {
        boolean opening=searchShortcut;
        searchShortcut=false;
        if (opening && (typed=='f' || typed=='F')) return true;
        return searching && super.charTyped(typed,modifiers);
    }

    void fireCutHealthBar(float cutFrac, float x0, float y0, float x1, float y1) {
        playSlashFeedback(x0, y0, x1, y1);
        ModNetwork.sendToServer(new SeverTraitRequestPacket(
                data.targetMode(), data.entityId(), data.targetPos(),
                SeverTraitRequestPacket.ACTION_HEALTH_BAR, 0, "", cutFrac
        ));
    }

    void fireCutEntry(OpenTraitSeverScreenPacket.TraitEntry entry, float x0, float y0, float x1, float y1) {
        if (wavePicker.toggle(entry)) return;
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

    private void playSlashFeedback(float x0,float y0,float x1,float y1) {
        var player=Minecraft.getInstance().player;
        if (player!=null) {
            player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP,.43f,1.62f);
            player.playSound(SoundEvents.AMETHYST_BLOCK_BREAK,.31f,1.58f);
        }
    }
}
